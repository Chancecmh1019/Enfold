"""Use the production grant flow with built-in exclusive creation on the requested path."""
import argparse
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "desktop"))
from enfold import grant


class ScopeTarget:
    def __init__(self, path: Path):
        self.path = path

    def open(self, mode, *, encoding, opener):
        if mode != "x":
            raise ValueError("Only exclusive scope creation is supported")
        return open(self.path, mode, encoding=encoding, opener=opener)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("scope", type=Path)
    parser.add_argument("source", type=Path)
    parser.add_argument("collection")
    args = parser.parse_args()
    grant(ScopeTarget(args.scope), args.source, args.collection)


if __name__ == "__main__":
    main()
