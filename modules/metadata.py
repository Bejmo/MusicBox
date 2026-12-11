from mutagen.easyid3 import EasyID3 # type: ignore

from download_thumnails import *
from download_lyrics import download_lyrics
import os

class MetadataError(Exception):
    pass

"""
Modifica la metadata de un archivo de audio.
Modificar el título, artista, álbum y fecha de lanzamiento.
Raises: FileNotFoundError, MetadataError
"""
def modificar_metadata(archivo, info):
    if not os.path.isfile(archivo):
        raise FileNotFoundError(f"El archivo {archivo} no existe.")

    titulo = "NO HAY TITULO"
    try:
        titulo = info.get('title', 'Desconocido')
    except: pass
    try:
        artista = info.get('artist', 'Desconocido')
    except: pass
    try:
        album = info.get('album', 'Desconocido')
    except: pass
    try:
        año = info.get('release_date', 'Desconocida')[:4]
    except: pass

    # Modificar metadata
    try:
        audio = EasyID3(archivo)
    except: # TODO NO ESTA TESTEADO ESTA PARTE
        with open("error_logs_not_saved.txt", 'a') as f:
            f.write(f"No se ha guardado: {titulo} \n")
        raise MetadataError("Error al guardar los metadatos.")
    
    try:
        audio['title'] = titulo
    except: pass
    try:
        audio['artist'] = artista
    except: pass
    try:
        audio['album'] = album
    except: pass
    try:
        audio['date'] = año
    except: pass

    try:
        audio.save()
    except: # TODO NO ESTA TESTEADO ESTA PARTE
        with open("error_logs_not_saved.txt", 'a') as f:
            f.write(f"No se ha guardado (.save): {titulo} \n")
        raise MetadataError("Error al guardar los metadatos.")


    # Añadir carátula
    download_thumnail(info['id'], archivo)

    # Añadir letra (USLT + .lrc)
    download_lyrics(info, archivo)