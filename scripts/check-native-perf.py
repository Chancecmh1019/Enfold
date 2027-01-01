#!/usr/bin/env python3
"""Verify actual Release optimization and ARM feature flags for the preview."""
import json
from pathlib import Path
import re
import shlex
import sys


def verify(cache):
    config = cache.read_text()
    for value in ("CMAKE_BUILD_TYPE:STRING=Release", "HAVE_DOTPROD:INTERNAL=1",
                  "HAVE_FP16_VECTOR_ARITHMETIC:INTERNAL=1", "GGML_LLAMAFILE:BOOL=ON"):
        if value not in config.splitlines() and not any(
            entry.split(":", 1)[0] == value.split(":", 1)[0]
            and entry.partition("=")[2] == value.partition("=")[2]
            for entry in config.splitlines() if "=" in entry
        ):
            raise SystemExit(f"Missing required CMake setting: {value}")
    entries = json.loads(cache.with_name("compile_commands.json").read_text())
    cpu_count = 0
    jni_count = 0
    required = {"ggml-cpu.c", "vec.cpp", "sgemm.cpp"}
    for entry in entries:
        argv = entry.get("arguments") or shlex.split(entry["command"])
        name = Path(entry["file"]).name
        cpu = "/ggml/src/ggml-cpu/" in entry["file"]
        jni = name == "local_ai.cpp"
        if not cpu and not jni:
            continue
        options = [arg for arg in argv if re.fullmatch(r"-O(?:[0-3szg]|fast)?", arg)]
        if not options or options[-1] != "-O3":
            raise SystemExit(f"{name}: expected effective -O3, got {options}")
        if cpu:
            cpu_count += 1
            arch = [arg for arg in argv if arg.startswith("-march=")]
            if not arch or arch[-1] != "-march=armv8.2-a+dotprod+fp16":
                raise SystemExit(f"{name}: missing effective ARM architecture flag: {arch}")
            required.discard(name)
        else:
            jni_count += 1
        if not any(arg.startswith("--target=aarch64") and "android" in arg for arg in argv):
            raise SystemExit(f"{name}: missing Android arm64 compiler target")
        if jni or name in {"ggml-cpu.c", "vec.cpp", "sgemm.cpp"}:
            print(f"{name}: {options[-1]} {' '.join(arg for arg in argv if arg.startswith('-march='))}".rstrip())
    if required or jni_count < 1:
        raise SystemExit(f"Missing JNI or required ggml units: {sorted(required)}")
    print(f"Verified {cpu_count} ggml CPU translation units and {jni_count} JNI unit(s): "
          "Release, DOTPROD, FP16 vector arithmetic, llamafile")


if __name__ == "__main__":
    root = Path(sys.argv[1])
    caches = [root] if root.is_file() else sorted(root.rglob("arm64-v8a/CMakeCache.txt"))
    if not caches:
        raise SystemExit(f"No arm64 CMake cache under {root}")
    for item in caches:
        verify(item)
