#!/usr/bin/env bash
set -euo pipefail
[[ $# == 3 ]] || { echo "Usage: $0 REPO_ROOT PINNED_LLAMA_CPP GRADLE_LIB" >&2; exit 2; }
linux_java_home="${JAVA_HOME:?Set JAVA_HOME to the host JDK}"
repo="$(realpath "$1")"
llama="$(realpath "$2")"
gradle="$(realpath "$3")"
harness="$(cd "$(dirname "$0")" && pwd)"
cd "$harness"
mkdir -p build deps generated
deps=(
  org/json/json/20250517/json-20250517
  com/github/houbb/opencc4j/1.14.0/opencc4j-1.14.0
  com/github/houbb/heaven/0.13.0/heaven-0.13.0
  com/github/houbb/nlp-common/0.0.5/nlp-common-0.0.5
)
for artifact in "${deps[@]}"; do
  jar="deps/${artifact##*/}.jar"
  if [[ ! -s "$jar" ]]; then
    curl --retry 2 --max-time 60 -fsSL "https://repo.maven.apache.org/maven2/$artifact.jar" -o "$jar.part"
    mv "$jar.part" "$jar"
  fi
done
app="$repo/androidApp/src/main"
kotlin="$app/java/com/enfold/studio"
sources=(RecoveredOrganizer.kt OrganizedDoc.kt OrganizerSignals.kt OrganizerOcrLayout.kt OrganizerMemory.kt GeneratedChineseText.kt LocaleParser.kt)
java_sources=()
for name in "${sources[@]}"; do java_sources+=("$kotlin/$name"); done
# Local labels are Android resource IDs not read by this headless benchmark.
{
  printf 'package com.enfold.studio\nobject R { object string {\n'
  grep -oE 'R.string.[a-z_0-9]+' "$kotlin/OrganizedDoc.kt" | cut -d. -f3 | sort -u |
    awk '{ print "const val " $1 " = " NR }'
  printf '} }\n'
} >generated/R.kt
sha256sum "${java_sources[@]}" "$app/cpp/local_ai.cpp" >generated/source-sha256.txt
cmake -S "$llama" -B build -G Ninja -DCMAKE_BUILD_TYPE=Release -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF \
  -DGGML_LLAMAFILE=ON -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_SERVER=OFF \
  -DLLAMA_BUILD_TOOLS=OFF -DLLAMA_BUILD_COMMON=OFF -DLLAMA_BUILD_MTMD=OFF -DLLAMA_OPENSSL=OFF \
  -DCMAKE_EXPORT_COMPILE_COMMANDS=ON
cmake --build build --target llama --parallel "${BUILD_JOBS:-4}"
# Store actual CPU compiler flags as part of the JNI diagnostics.
python3 - build/compile_commands.json >generated/ggml_build_info.h <<'PY'
import json, shlex, sys
with open(sys.argv[1]) as f:
    commands = json.load(f)
cmd = next(entry["command"] for entry in commands if entry["file"].endswith("/ggml-cpu/ggml-cpu.cpp"))
flags = [arg for arg in shlex.split(cmd) if arg.startswith(("-O", "-m", "-f"))]
assert any(arg in {"-O2", "-O3"} for arg in flags), flags
print("static constexpr const char *kGgmlBuildFlags = " + json.dumps(" ".join(flags)) + ";")
PY
c++ -std=c++17 -O3 -fPIC -shared -I"$linux_java_home/include" -I"$linux_java_home/include/linux" \
  -I"$llama/include" -I"$llama/ggml/include" -Igenerated "$app/cpp/local_ai.cpp" \
  -Lbuild/bin -Wl,-rpath,'$ORIGIN/build/bin' -lllama -lggml -o organizer-jni.so
stdlib="$(find "$gradle" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' -print -quit)"
[[ -n "$stdlib" ]]
classpath="$stdlib:$(printf '%s:' deps/*.jar)"
"$linux_java_home/bin/java" -cp "$gradle/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
  -classpath "$classpath" -d organizer-benchmark.jar OrganizerBenchmark.kt generated/R.kt "${java_sources[@]}"
printf '%s\n' "$classpath" >generated/classpath.txt
