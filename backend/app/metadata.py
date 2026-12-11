import os
from typing import Optional
from mutagen.id3 import ID3, APIC, TIT2, TPE1, TALB, TYER, TDRC, COMM, ID3NoHeaderError

def embed_metadata(
    mp3_path: str,
    title: str,
    artist: str,
    album: Optional[str] = None,
    year: Optional[str] = None,
    cover_path: Optional[str] = None,
    comment: Optional[str] = "Downloaded via MusicBox"
) -> bool:
    """
    Embed ID3v2 metadata tags and album artwork (APIC tag) into an MP3 file using mutagen.
    """
    if not os.path.exists(mp3_path):
        return False

    try:
        try:
            audio = ID3(mp3_path)
        except ID3NoHeaderError:
            audio = ID3()

        # Delete old tags for clean embed
        audio.delete(mp3_path)

        # Basic ID3 tags
        if title:
            audio.add(TIT2(encoding=3, text=title))
        if artist:
            audio.add(TPE1(encoding=3, text=artist))
        if album:
            audio.add(TALB(encoding=3, text=album))
        if year:
            year_str = str(year).strip()
            if year_str:
                audio.add(TYER(encoding=3, text=year_str))
                audio.add(TDRC(encoding=3, text=year_str))
        if comment:
            audio.add(COMM(encoding=3, lang='eng', desc='', text=comment))

        # Embed high-res cover image (APIC tag)
        if cover_path and os.path.exists(cover_path):
            mime = 'image/jpeg'
            if cover_path.lower().endswith('.png'):
                mime = 'image/png'
            elif cover_path.lower().endswith('.webp'):
                mime = 'image/webp'

            with open(cover_path, 'rb') as img_file:
                img_data = img_file.read()
                audio.add(APIC(
                    encoding=3,
                    mime=mime,
                    type=3,  # Front Cover
                    desc='Cover Artwork',
                    data=img_data
                ))

        audio.save(mp3_path, v2_version=3)
        return True
    except Exception as e:
        print(f"Error embedding metadata into {mp3_path}: {e}")
        return False
