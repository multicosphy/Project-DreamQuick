"""Fetch missing DreamQuick model files from fixed Hugging Face revisions."""

import argparse
from http.client import HTTPException
import os
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
from urllib.request import HTTPRedirectHandler, build_opener

from build_offline_packs import PACKS, ROOT, digest


# Keep revisions in sync with model_notices/Models.txt and sizes with ModelArchive.kt.
SOURCES = {
    "speech": (
        "https://huggingface.co/csukuangfj/sherpa-onnx-paraformer-zh-2023-09-14"
        "/resolve/def027084691107096b5ebba69785756d63de6c5",
        {
            "model.int8.onnx": ("model.int8.onnx", 243371218),
            "tokens.txt": ("tokens.txt", 75756),
        },
    ),
    "semantics": (
        "https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"
        "/resolve/e8f8c211226b894fcb81acc59f3b34ba3efd5f42",
        {
            "model_qint8_arm64.onnx": ("onnx/model_qint8_arm64.onnx", 118412398),
            "tokenizer.json": ("tokenizer.json", 9081518),
        },
    ),
}


class HttpsRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if not newurl.startswith("https://"):
            raise ValueError("Refusing a non-HTTPS redirect")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def open_https(url):
    return build_opener(HttpsRedirect).open(url, timeout=60)


def verify(path: Path, size: int, expected: str):
    if path.is_symlink() or not path.is_file() or path.stat().st_size != size:
        raise ValueError(f"Unexpected file type or length for {path}")
    with path.open("rb") as stream:
        if digest(stream) != expected:
            raise ValueError(f"SHA-256 mismatch for {path}")


def fetch_file(path: Path, url: str, size: int, expected: str):
    if path.exists() or path.is_symlink():
        verify(path, size, expected)
        print(f"Verified {path.name}")
        return

    path.parent.mkdir(parents=True, exist_ok=True)
    print(f"Fetching {path.name} ({size:,} bytes)", flush=True)
    with TemporaryDirectory(dir=path.parent, prefix=".download-") as folder:
        staging = Path(folder) / path.name
        with open_https(url) as response, staging.open("xb") as output:
            advertised = response.headers.get("Content-Length")
            if advertised is not None and int(advertised) != size:
                raise ValueError(f"Unexpected Content-Length for {path.name}")
            remaining = size
            while chunk := response.read(min(1024 * 1024, remaining + 1)):
                remaining -= len(chunk)
                if remaining < 0:
                    raise ValueError(f"Download exceeds size limit for {path.name}")
                output.write(chunk)
        verify(staging, size, expected)
        # Atomic publication without replacing an existing file, even after a race.
        os.link(staging, path)
    print(f"Verified {path.name}")


def main(args=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pack", nargs="?", choices=[*PACKS, "all"])
    pack = parser.parse_args(args).pack
    if pack is None:
        parser.print_help()
        return
    for name in PACKS if pack == "all" else [pack]:
        directory, checksums = PACKS[name]
        if directory.resolve() != directory or not directory.is_relative_to(ROOT):
            raise ValueError(f"Unexpected model directory {directory}")
        base, files = SOURCES[name]
        for filename, checksum in checksums.items():
            remote, size = files[filename]
            fetch_file(directory / filename, f"{base}/{remote}", size, checksum)


if __name__ == "__main__":
    try:
        main()
    except (OSError, HTTPException, ValueError) as error:
        sys.exit(f"Cannot prepare models: {error}. Existing files were left intact.")
