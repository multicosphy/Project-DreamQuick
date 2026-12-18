"""Build reproducible, digest-pinned offline ZIPs from the same assets as the Play packs."""

import argparse
import hashlib
from pathlib import Path
import shutil
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PACKS = {
    "speech": (
        ROOT / "app/src/main/assets/sherpa-onnx/sherpa-onnx-paraformer-zh-2023-09-14",
        {
            "model.int8.onnx": "f36a0433bcf096bd6d6f11b80a3ac8bed110bdca632fe0d731df8d1a84475945",
            "tokens.txt": "59aba8873a2ed1e122c25fee421e25f283b63290efbde85c1f01a853d83cb6e6",
        },
    ),
    "semantics": (
        ROOT / "dream_semantics/src/main/assets",
        {
            "model_qint8_arm64.onnx": "783fea82d71a58179b830a4dbd2d58447e640609e98eedf9ffa12622d375a672",
            "tokenizer.json": "2c3387be76557bd40970cec13153b3bbf80407865484b209e655e5e4729076b8",
        },
    ),
}


def digest(stream):
    sha = hashlib.sha256()
    for chunk in iter(lambda: stream.read(1024 * 1024), b""):
        sha.update(chunk)
    return sha.hexdigest()


def verify_zip(files, archive):
    with zipfile.ZipFile(archive) as bundle:
        if sorted(bundle.namelist()) != sorted(files):
            raise ValueError(f"Unexpected file set in {archive}")
        for name, expected in files.items():
            with bundle.open(name) as stream:
                if digest(stream) != expected:
                    raise ValueError(f"Bad checksum for {archive} / {name}")


def build(destination, only="all"):
    destination.mkdir(parents=True, exist_ok=True)
    for kind, (base, files) in PACKS.items():
        if only not in ("all", kind):
            continue
        output = destination / f"DreamQuick-{kind}.zip"
        for name, expected in files.items():
            path = base / name
            if not path.is_file():
                raise FileNotFoundError(f"Missing {name}. Run python tools/fetch_models.py {kind}")
            with path.open("rb") as source:
                if digest(source) != expected:
                    raise ValueError(f"Incorrect model version or damaged file: {name}")
        if not output.exists():
            # Stored entries with precomputed CRC are readable by Android's ZipInputStream.
            with zipfile.ZipFile(output, mode="x") as bundle:
                for name in files:
                    with (base / name).open("rb") as source:
                        with bundle.open(zipfile.ZipInfo(name), "w") as target:
                            shutil.copyfileobj(source, target, length=1024 * 1024)
        verify_zip(files, output)
        with output.open("rb") as payload:
            print(f"{output.name}: {output.stat().st_size} bytes sha256={digest(payload)}")


def check_artifact(path):
    """Reject duplicated, swapped, corrupt or base-installed model weights."""
    is_bundle = path.suffix.lower() == ".aab"
    if not is_bundle and path.suffix.lower() != ".apk":
        raise ValueError(f"Expected an APK or AAB, got {path}")
    with zipfile.ZipFile(path) as archive:
        for kind, (_, files) in PACKS.items():
            folder = f"dream_{kind}"
            if is_bundle and f"{folder}/manifest/AndroidManifest.xml" not in archive.namelist():
                raise ValueError(f"Missing Play pack {folder}")
            for name, expected in files.items():
                matches = [entry for entry in archive.namelist() if entry.endswith("/" + name)]
                if not is_bundle and not matches:
                    continue
                if not is_bundle or matches != [f"{folder}/assets/{name}"]:
                    raise ValueError(f"Wrong location or number of copies for {name}: {matches}")
                with archive.open(matches[0]) as payload:
                    if digest(payload) != expected:
                        raise ValueError(f"Repackaged model is corrupt: {name}")
    print(f"{path.name}: model layout and digests OK")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path)
    parser.add_argument("--only", choices=["all", *PACKS], default="all", help="Select which ZIPs to build")
    parser.add_argument("--check", nargs="+", type=Path, default=[], metavar="APK_OR_AAB")
    args = parser.parse_args()
    build(args.destination, args.only)
    for artifact in args.check:
        check_artifact(artifact)
