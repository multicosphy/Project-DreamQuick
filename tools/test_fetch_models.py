import hashlib
import io
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import fetch_models as models


class Response(io.BytesIO):
    def __init__(self, body, size=None):
        super().__init__(body)
        self.headers = {} if size is None else {"Content-Length": str(size)}


class FetchTests(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.path = Path(work.name) / "new" / "tokens.txt"
        self.body = b"fake tokens"
        self.sha = hashlib.sha256(self.body).hexdigest()
        mock = patch.object(models, "open_https")
        self.open_https = mock.start()
        self.addCleanup(mock.stop)

    def fetch(self):
        models.fetch_file(self.path, "https://example.org/test", len(self.body), self.sha)

    def test_no_arguments_just_print_help(self):
        with patch("sys.stdout", new_callable=io.StringIO) as output:
            models.main([])
        self.assertIn("speech", output.getvalue())
        self.open_https.assert_not_called()

    def test_verified_file_is_reused(self):
        self.open_https.return_value = Response(self.body)
        self.fetch()
        self.fetch()
        self.assertEqual(self.path.read_bytes(), self.body)
        self.assertEqual(list(self.path.parent.iterdir()), [self.path])
        self.open_https.assert_called_once()

    def test_never_overwrites_a_conflicting_local_file(self):
        self.path.parent.mkdir()
        for value in (b"mine", b"x" * len(self.body)):
            self.path.write_bytes(value)
            with self.assertRaises(ValueError):
                self.fetch()
            self.assertEqual(self.path.read_bytes(), value)
        self.open_https.assert_not_called()

    def test_never_overwrites_a_file_created_during_download(self):
        def concurrent_download(url):
            self.path.write_bytes(b"another process")
            return Response(self.body)
        self.open_https.side_effect = concurrent_download
        with self.assertRaises(FileExistsError):
            self.fetch()
        self.assertEqual(self.path.read_bytes(), b"another process")
        self.assertEqual(list(self.path.parent.iterdir()), [self.path])

    def test_rejects_incomplete_oversized_or_corrupt_data(self):
        for response in (Response(self.body[:-1]), Response(self.body + b"x"),
                         Response(self.body, 100000), Response(b"x" * len(self.body))):
            self.open_https.return_value = response
            with self.assertRaises(ValueError):
                self.fetch()
            self.assertEqual(list(self.path.parent.iterdir()), [])

    def test_interruption_does_not_publish_partial_file(self):
        class Disconnect(Response):
            def read(self, n):
                if self.tell():
                    raise ConnectionResetError()
                return super().read(2)
        self.open_https.return_value = Disconnect(self.body)
        with self.assertRaises(ConnectionResetError):
            self.fetch()
        self.assertEqual(list(self.path.parent.iterdir()), [])

    def test_all_sources_are_pinned_to_the_notices(self):
        notice = (models.ROOT / "app/src/base/assets/model_notices/Models.txt").read_text("utf-8")
        for pack, (_, files) in models.PACKS.items():
            base, manifest = models.SOURCES[pack]
            self.assertEqual(set(files), set(manifest))
            self.assertIn(base.replace("/resolve/", "/tree/"), notice)
            self.assertRegex(base, r"^https://huggingface\.co/.+/resolve/[a-f0-9]{40}$")

    def test_rejects_plain_http_redirects(self):
        with self.assertRaises(ValueError):
            models.HttpsRedirect().redirect_request(None, None, 302, "", {}, "http://example.org")


if __name__ == "__main__":
    unittest.main()
