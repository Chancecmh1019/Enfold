#!/usr/bin/env python3
"""Check interface locale coverage and format compatibility."""
from collections import Counter
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1] / "androidApp/src/main/res"
FORMAT = re.compile(r"%(?:[1-9]\d*\$)?[-#+ 0,(<]*\d*(?:\.\d+)?[a-zA-Z%]")

def tokens(element):
    return Counter(token for token in FORMAT.findall("".join(element.itertext())) if token != "%%")

def table(directory):
    entries = {}
    for path in sorted((ROOT / directory).glob("*.xml")):
        for element in ET.parse(path).getroot():
            if element.tag not in {"string", "plurals"}:
                continue
            key = element.attrib["name"]
            assert key not in entries, (directory, key)
            entries[key] = element
    return entries

expected = table("values")
expected = {k: v for k, v in expected.items() if v.get("translatable") != "false"}
for locale in ("values-zh-rTW", "values-ja", "values-ko"):
    localized = table(locale)
    assert set(localized) == set(expected), (locale, sorted(set(expected) - set(localized)),
                                              sorted(set(localized) - set(expected)))
    for key, entry in localized.items():
        base = expected[key]
        assert entry.tag == base.tag, (locale, key)
        if entry.tag == "plurals":
            base_formats = {i.get("quantity"): tokens(i) for i in base}
            actual_formats = {i.get("quantity"): tokens(i) for i in entry}
            assert "other" in actual_formats, (locale, key)
            assert all(t == base_formats.get(q, base_formats["other"]) for q, t in actual_formats.items()), (locale, key)
        else:
            assert tokens(entry) == tokens(base), (locale, key, tokens(entry), tokens(base))
    # These checks catch clear register regressions, not all tone or translation issues.
    for key, entry in localized.items():
        value = "".join(entry.itertext())
        if locale == "values-zh-rTW":
            assert not re.search(r"你", value), (locale, key, "Use the formal pronoun.")
        if locale == "values-ko":
            assert not re.search(r"[가-힣](?:세요|어요|아요|해요|예요|이에요|돼요|나요)(?=[.?!]|\\n|$)", value), (
                locale, key, "Use the formal Korean sentence ending."
            )
    print(f"{locale}: {len(localized)} keys validated")

locales = ET.parse(ROOT / "xml/locales_config.xml").getroot()
ANDROID_NAME = "{http://schemas.android.com/apk/res/android}name"
assert [e.attrib[ANDROID_NAME] for e in locales] == ["en", "zh-TW", "ja", "ko"]
