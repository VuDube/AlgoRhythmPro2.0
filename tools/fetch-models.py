#!/usr/bin/env python3
"""Fetch the on-device intelligence bundles into app assets.

Downloads the three .cact model bundles from Hugging Face at pinned
revisions, verifies SHA-256 digests, and writes them into
app/src/main/assets/models/ under neutral runtime names.

Usage:
    python3 tools/fetch-models.py
"""

import hashlib
import sys
import urllib.request
from pathlib import Path

HF_BASE = "https://huggingface.co/Cactus-Compute"

BUNDLES = {
    "assistant.cact": (
        f"{HF_BASE}/needle3/resolve/main/needle3.cact?download=true",
        "c9d915eca282ed42d1a09b143b592adb4cc6744ffe2d294adf5cfc5548170c38",
    ),
    "listener.cact": (
        f"{HF_BASE}/whistle/resolve/main/whistle.cact?download=true",
        "b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb",
    ),
    "vision.cact": (
        f"{HF_BASE}/mirage/resolve/main/mirage.cact?download=true",
        "4249a0f7515272ff76b9414bec17d7e7daf84b15b66c7fb4f17fce1e66f9f237",
    ),
}

DEST = Path(__file__).resolve().parent.parent / "app/src/main/assets/models"
UA = "AlgoRhythmPro-CI/2.2 (github-actions)"


def sha256_of(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def fetch(name: str, url: str, expected: str) -> bool:
    dest = DEST / name
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    try:
        with urllib.request.urlopen(request, timeout=300) as response:
            data = response.read()
    except Exception as exc:
        print(f"[models] {name}: download failed: {exc}", file=sys.stderr)
        return False
    actual = sha256_of(data)
    if actual != expected:
        print(
            f"[models] {name}: checksum mismatch (got {actual}, want {expected})",
            file=sys.stderr,
        )
        return False
    dest.write_bytes(data)
    print(f"[models] {name}: verified {len(data)} bytes")
    return True


def main(argv: list[str]) -> int:
    only = None
    if "--only" in argv:
        index = argv.index("--only")
        only = argv[index + 1] if index + 1 < len(argv) else None
        if only not in BUNDLES:
            print(f"[models] unknown bundle for --only: {only}", file=sys.stderr)
            return 2
    DEST.mkdir(parents=True, exist_ok=True)
    ok = True
    selected = {only: BUNDLES[only]} if only else BUNDLES
    for name, (url, expected) in selected.items():
        existing = DEST / name
        if existing.exists() and sha256_of(existing.read_bytes()) == expected:
            print(f"[models] {name}: already present and verified")
            continue
        ok = fetch(name, url, expected) and ok
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))


if __name__ == "__main__":
    sys.exit(main())
