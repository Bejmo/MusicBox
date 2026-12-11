import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from fastapi import HTTPException

from app.routes.tracks import download_track


class StoredTrackDownloadTests(unittest.TestCase):
    def test_serves_audio_file_when_database_record_is_missing(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            audio_path = Path(temp_dir) / "C9MrqH-4IVc.mp3"
            audio_path.write_bytes(b"audio")
            with patch("app.routes.tracks.get_track_by_id", return_value=None), patch(
                "app.routes.tracks.AUDIO_DIR", Path(temp_dir), create=True
            ):
                response = download_track("C9MrqH-4IVc")
            self.assertEqual(Path(response.path), audio_path)

    def test_returns_404_when_neither_record_nor_audio_file_exists(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            with patch("app.routes.tracks.get_track_by_id", return_value=None), patch(
                "app.routes.tracks.AUDIO_DIR", Path(temp_dir), create=True
            ):
                with self.assertRaises(HTTPException) as error:
                    download_track("missing-track")
            self.assertEqual(error.exception.status_code, 404)


if __name__ == "__main__":
    unittest.main()
