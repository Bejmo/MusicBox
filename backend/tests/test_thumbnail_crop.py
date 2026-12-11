import tempfile
import unittest
from pathlib import Path

from PIL import Image

from app.downloader import crop_image_to_square


class ThumbnailCropTests(unittest.TestCase):
    def test_crops_fixed_center_square_and_discards_outer_mattes(self):
        # Source thumbnail has a centered 75% square artwork area.
        image = Image.new("RGB", (320, 320), "#444444")
        image.paste(Image.new("RGB", (240, 240), "#eeeeee"), (40, 40))
        with tempfile.TemporaryDirectory() as temp_dir:
            path = Path(temp_dir) / "thumbnail.jpg"
            image.save(path, quality=100, subsampling=0)
            crop_image_to_square(str(path))
            with Image.open(path) as result:
                self.assertEqual(result.size, (240, 240))
                self.assertGreater(min(result.getpixel((0, 0))), 220)

    def test_crops_fixed_center_square_from_landscape_video_thumbnail(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            path = Path(temp_dir) / "video.jpg"
            Image.new("RGB", (320, 180), "#eeeeee").save(path)
            crop_image_to_square(str(path))
            with Image.open(path) as result:
                self.assertEqual(result.size, (135, 135))


if __name__ == "__main__":
    unittest.main()
