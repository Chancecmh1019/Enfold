#!/usr/bin/env python3
"""Compare all bundled policy text and links with four official HTML pages."""

import argparse
from html.parser import HTMLParser
import json
from pathlib import Path
from urllib.request import urlopen

ROOT = Path(__file__).resolve().parents[1]
ASSET = ROOT / "androidApp/src/main/assets/privacy.json"
URL = "https://enfoldone-official.pages.dev"
LOCALES = ("en", "zh-TW", "ja", "ko")


class PolicyPage(HTMLParser):
    """Capture the text and links the site renders, excluding navigation chrome."""

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.section = None
        self.pending = None
        self.tokens = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "section":
            self.section = attrs.get("id")
        if tag in ("h1", "h2", "p", "a") and (
            self.section or tag == "h1" or attrs.get("class") in ("lead", "date")
        ):
            self.pending = tag, self.section, attrs.get("href"), []

    def handle_data(self, data):
        if self.pending:
            self.pending[3].append(data)

    def handle_endtag(self, tag):
        if self.pending and tag == self.pending[0]:
            name, section, url, chunks = self.pending
            self.tokens.append((name, section, url, "".join(chunks)))
            self.pending = None
        if tag == "section":
            self.section = None


def expected_tokens(document):
    yield "h1", None, None, document["title"]
    yield "p", None, None, document["lead"]
    yield "p", None, None, document["revised"]
    for section in document["sections"]:
        section_id = section["id"]
        yield "h2", section_id, None, section["title"]
        for paragraph in section["paragraphs"]:
            yield "p", section_id, None, paragraph
        for label, url in section.get("links", []):
            yield "a", section_id, url, label


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--site-directory", type=Path, help="Generated website files; if omitted, check the live site.")
    parser.add_argument("--canonical-json", type=Path, help="Optionally check bytes against a website source checkout.")
    args = parser.parse_args()
    asset = ASSET.read_bytes()
    if args.canonical_json is not None and args.canonical_json.read_bytes() != asset:
        raise SystemExit("Android privacy asset does not exactly match the canonical website JSON.")
    policy = json.loads(asset)
    if set(policy) != set(LOCALES):
        raise SystemExit("The bundled policy must include exactly the four supported languages.")
    for locale in LOCALES:
        if args.site_directory:
            html = (args.site_directory / locale / "privacy/index.html").read_text(encoding="utf-8")
        else:
            with urlopen(f"{URL}/{locale}/privacy/", timeout=25) as response:
                html = response.read().decode("utf-8")
        page = PolicyPage()
        page.feed(html)
        expected = list(expected_tokens(policy[locale]))
        if page.tokens != expected:
            raise SystemExit(f"{locale}: website privacy text, order or links differ from the Android asset.")
        print(f"{locale}: {len(expected)} policy headings, paragraphs, and links match.")


if __name__ == "__main__":
    main()
