"""Check 64-bit ELF LOAD/RELRO alignment in APK/AAB/AAR; not a runtime test."""
import argparse
import json
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

PAGE = 16384
ABIS = {"arm64-v8a", "x86_64"}


def load_alignments(header, table):
    if len(header) != 64 or header[:6] != b"\x7fELF\x02\x01":
        raise ValueError("Expected ELF64 little-endian header")
    entry_size, count = struct.unpack_from("<HH", header, 54)
    if entry_size < 56 or not count or len(table) != entry_size * count:
        raise ValueError("Invalid or truncated ELF program table")
    alignments = []
    for index in range(count):
        entry = index * entry_size
        kind, _, offset, address, _, _, memory_size, alignment = struct.unpack_from("<II6Q", table, entry)
        if kind == 1:  # PT_LOAD
            if alignment < PAGE or alignment & (alignment - 1) or offset % PAGE != address % PAGE:
                raise ValueError(f"LOAD is not 16 KB compatible: align={alignment}, offset={offset}, vaddr={address}")
            alignments.append(alignment)
        elif kind == 0x6474E552 and (address + memory_size) % PAGE:  # PT_GNU_RELRO
            raise ValueError(f"RELRO end is not 16 KB aligned: vaddr={address}, memsz={memory_size}")
    if not alignments:
        raise ValueError("No LOAD segments")
    return alignments


def check_archive(path):
    results = []
    with zipfile.ZipFile(path) as archive:
        for entry in archive.infolist():
            parts = entry.filename.split("/")
            if not entry.filename.endswith(".so") or not ABIS.intersection(parts):
                continue
            with archive.open(entry) as stream:
                header = stream.read(64)
                if len(header) != 64 or header[:6] != b"\x7fELF\x02\x01":
                    raise ValueError(f"{entry.filename}: expected ELF64 little-endian")
                offset = struct.unpack_from("<Q", header, 32)[0]
                size, count = struct.unpack_from("<HH", header, 54)
                if offset < 64 or size < 56 or not count or size * count > 1024 * 1024 or offset + size * count > entry.file_size:
                    raise ValueError(f"{entry.filename}: invalid program table bounds")
                stream.seek(offset)
                try:
                    alignments = load_alignments(header, stream.read(size * count))
                except ValueError as error:
                    raise ValueError(f"{entry.filename}: {error}") from error
                results.append({"library": entry.filename, "loadAlignments": alignments})
    if not results:
        raise ValueError("Archive has no supported 64-bit native libraries; refusing an empty PASS")
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--zipalign", type=Path, help="Also check APK ZIP alignment with Android build-tools")
    args = parser.parse_args()
    try:
        results = check_archive(args.archive)
        if args.zipalign:
            if args.archive.suffix.lower() != ".apk":
                raise ValueError("ZIP alignment applies to APK, not AAB/AAR")
            subprocess.run([str(args.zipalign), "-c", "-P", "16", "4", str(args.archive)], check=True)
        print(json.dumps({"status": "PASS", "archive": str(args.archive), "elf": results,
                          "zipAlignment": "PASS" if args.zipalign else "NOT_RUN",
                          "runtime": "NOT_RUN"}, indent=2))
        return 0
    except (ValueError, OSError, zipfile.BadZipFile, subprocess.CalledProcessError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
