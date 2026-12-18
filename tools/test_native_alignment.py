import io
import struct
import unittest
import zipfile

from check_native_alignment import check_archive, load_alignments


def elf(alignment=16384, offset=0, address=0, kind=1):
    header = bytearray(64)
    header[:6] = b"\x7fELF\x02\x01"
    struct.pack_into("<Q", header, 32, 64)
    struct.pack_into("<HH", header, 54, 56, 1)
    table = struct.pack("<II6Q", kind, 5, offset, address, 0, 64, 64, alignment)
    return bytes(header), table


class NativeAlignmentTest(unittest.TestCase):
    def test_rejects_relro_end_that_shares_a_16kb_page_with_writable_data(self):
        header, load = elf()
        header = bytearray(header)
        struct.pack_into("<H", header, 56, 2)
        for size, valid in ((16384, True), (4096, False)):
            relro = struct.pack("<II6Q", 0x6474E552, 4, 0, 16384, 0, size, size, 1)
            if valid:
                self.assertEqual(load_alignments(bytes(header), load + relro), [16384])
            else:
                with self.assertRaisesRegex(ValueError, "RELRO"):
                    load_alignments(bytes(header), load + relro)

    def test_accepts_aligned_load_and_rejects_false_passes(self):
        self.assertEqual(load_alignments(*elf()), [16384])
        self.assertEqual(load_alignments(*elf(65536)), [65536])
        for kwargs in ({"alignment": 4096}, {"alignment": 24576}, {"offset": 4}, {"kind": 2}):
            with self.subTest(kwargs=kwargs), self.assertRaises(ValueError):
                load_alignments(*elf(**kwargs))

    def test_rejects_truncated_headers_and_tables(self):
        header, table = elf()
        for h, t in ((header[:20], table), (header, table[:10]), (b"x" * 64, table)):
            with self.assertRaises(ValueError):
                load_alignments(h, t)

    def test_archive_requires_a_real_compatible_64_bit_library(self):
        for name, contents, success in (
            ("lib/arm64-v8a/a.so", b"".join(elf()), True),
            ("jni/x86_64/a.so", b"".join(elf(4096)), False),
            ("base/lib/arm64-v8a/a.so", b"".join(elf()), True),
            ("lib/armeabi-v7a/a.so", b"".join(elf()), False),
            ("jni/arm64-v8a/a.so", b"broken", False),
            ("jni/arm64-v8a/a.so", elf()[0], False),
        ):
            with self.subTest(name=name, success=success):
                buffer = io.BytesIO()
                with zipfile.ZipFile(buffer, "w") as archive:
                    archive.writestr(name, contents)
                buffer.seek(0)
                if success:
                    self.assertEqual(len(check_archive(buffer)), 1)
                else:
                    with self.assertRaises(ValueError):
                        check_archive(buffer)


if __name__ == "__main__":
    unittest.main()
