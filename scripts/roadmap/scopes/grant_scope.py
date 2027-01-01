"""Compatibility command for a search-only desktop scope."""
import argparse
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "desktop"))
from enfold import grant


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("scope", type=Path)
    parser.add_argument("source", type=Path)
    parser.add_argument("collection")
    args = parser.parse_args()
    grant(args.scope, args.source, args.collection)


if __name__ == "__main__":
    main()
