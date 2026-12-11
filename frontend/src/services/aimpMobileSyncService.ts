import { Filesystem, Directory, Encoding } from '@capacitor/filesystem';
import { Capacitor } from '@capacitor/core';
import { Track, Playlist } from '../types';
import {
  getPlaylists,
  getPlaylist,
  getPlaylistTracks,
  getTracks,
  createPlaylist,
  updatePlaylist,
  addTrackToPlaylist,
  removeTrackFromPlaylist,
  getFolderConfig,
  FolderConfig,
} from './localStorageService';

const AIMP_MOBILE_FOLDER_KEY = 'musicbox_aimp_mobile_folder_config';

export interface AimpMobileFolderConfig {
  directoryType: 'Documents' | 'Data' | 'ExternalStorage';
  subFolder: string;
  autoSyncEnabled: boolean;
}

export const getAimpMobileFolderConfig = (): AimpMobileFolderConfig => {
  const stored = localStorage.getItem(AIMP_MOBILE_FOLDER_KEY);
  if (stored) {
    try {
      return JSON.parse(stored);
    } catch (e) {}
  }
  // Default to Documents/MusicBox/Playlists or user storage folder
  const baseConfig = getFolderConfig();
  return {
    directoryType: baseConfig.directoryType || 'Documents',
    subFolder: baseConfig.subFolder ? `${baseConfig.subFolder}/Playlists` : 'MusicBox/Playlists',
    autoSyncEnabled: true,
  };
};

export const setAimpMobileFolderConfig = (config: Partial<AimpMobileFolderConfig>): AimpMobileFolderConfig => {
  const current = getAimpMobileFolderConfig();
  const updated: AimpMobileFolderConfig = {
    ...current,
    ...config,
    subFolder: (config.subFolder !== undefined ? config.subFolder : current.subFolder)
      .trim()
      .replace(/^\/+|\/+$/g, ''),
  };
  localStorage.setItem(AIMP_MOBILE_FOLDER_KEY, JSON.stringify(updated));
  return updated;
};

const sanitizeFileName = (name: string): string => {
  const cleaned = name.replace(/[\/\\?%*:|"<>]/g, '').trim();
  return cleaned || 'playlist';
};

const getTargetDirectory = (dirType: string): Directory => {
  if (dirType === 'Data') return Directory.Data;
  if (dirType === 'ExternalStorage') return Directory.ExternalStorage;
  return Directory.Documents;
};

export const exportPlaylistToMobileM3u8 = async (playlistId: string): Promise<boolean> => {
  const config = getAimpMobileFolderConfig();
  if (!config.autoSyncEnabled) return false;

  const playlist = await getPlaylist(playlistId);
  if (!playlist) return false;

  const tracks = await getPlaylistTracks(playlistId);
  const targetDirectory = getTargetDirectory(config.directoryType);
  const subDir = config.subFolder || 'MusicBox/Playlists';

  try {
    // Ensure playlist directory exists
    try {
      await Filesystem.mkdir({
        path: subDir,
        directory: targetDirectory,
        recursive: true,
      });
    } catch (e) {}

    let m3u = '#EXTM3U\n';
    m3u += `#PLAYLIST:${playlist.name}\n\n`;

    for (const track of tracks) {
      const duration = Math.round(track.duration || 0);
      const artist = track.artist || 'Unknown Artist';
      const title = track.title || 'Unknown Title';
      const filePath = track.file_path || `${track.id}.mp3`;

      m3u += `#EXTINF:${duration},${artist} - ${title}\n`;
      m3u += `${filePath}\n\n`;
    }

    const fileName = `${subDir}/${sanitizeFileName(playlist.name)}.m3u8`;

    if (Capacitor.isNativePlatform()) {
      await Filesystem.writeFile({
        path: fileName,
        data: m3u,
        directory: targetDirectory,
        encoding: Encoding.UTF8,
      });
    } else {
      // Browser fallback (localStorage representation)
      localStorage.setItem(`m3u8_mobile_${playlist.id}`, m3u);
    }
    console.log(`[AIMP Mobile Sync] Saved playlist .m3u8 to phone: ${fileName}`);
    return true;
  } catch (err) {
    console.error(`[AIMP Mobile Sync] Error exporting playlist to native filesystem:`, err);
    return false;
  }
};

export const removePlaylistFromMobileM3u8 = async (playlistName: string): Promise<void> => {
  const config = getAimpMobileFolderConfig();
  const targetDirectory = getTargetDirectory(config.directoryType);
  const subDir = config.subFolder || 'MusicBox/Playlists';
  const fileName = `${subDir}/${sanitizeFileName(playlistName)}.m3u8`;

  if (Capacitor.isNativePlatform()) {
    try {
      await Filesystem.deleteFile({
        path: fileName,
        directory: targetDirectory,
      });
      console.log(`[AIMP Mobile Sync] Deleted native .m3u8 file: ${fileName}`);
    } catch (e) {
      console.warn(`[AIMP Mobile Sync] Could not delete file ${fileName}:`, e);
    }
  } else {
    localStorage.removeItem(`m3u8_mobile_${playlistName}`);
  }
};

export const syncAllPlaylistsToMobileFs = async (): Promise<number> => {
  const config = getAimpMobileFolderConfig();
  if (!config.autoSyncEnabled) return 0;

  const playlists = await getPlaylists();
  let count = 0;
  for (const pl of playlists) {
    const success = await exportPlaylistToMobileM3u8(pl.id);
    if (success) count++;
  }
  return count;
};

export const scanAndImportMobileM3u8Files = async (): Promise<{ imported: number; updated: number }> => {
  const config = getAimpMobileFolderConfig();
  const targetDirectory = getTargetDirectory(config.directoryType);
  const subDir = config.subFolder || 'MusicBox/Playlists';

  let importedCount = 0;
  let updatedCount = 0;

  if (!Capacitor.isNativePlatform()) {
    return { imported: 0, updated: 0 };
  }

  try {
    const dirRes = await Filesystem.readdir({
      path: subDir,
      directory: targetDirectory,
    });

    const m3u8Files = dirRes.files
      .map((f: any) => (typeof f === 'string' ? f : f.name))
      .filter((name: string) => name.toLowerCase().endsWith('.m3u8'));

    const existingPlaylists = await getPlaylists();
    const allTracks = await getTracks();

    for (const fileName of m3u8Files) {
      try {
        const fileRes = await Filesystem.readFile({
          path: `${subDir}/${fileName}`,
          directory: targetDirectory,
          encoding: Encoding.UTF8,
        });

        const fileContent = typeof fileRes.data === 'string' ? fileRes.data : '';
        if (!fileContent.trim()) continue;

        const playlistNameFromFilename = fileName.replace(/\.m3u8$/i, '');
        const lines = fileContent.split('\n');

        const referencedTrackIds: string[] = [];

        for (let i = 0; i < lines.length; i++) {
          const line = lines[i].trim();
          if (line && !line.startsWith('#')) {
            // Find track in allTracks matching line file_path or track title/artist
            const matchedTrack = allTracks.find(
              (t) =>
                (t.file_path && t.file_path.includes(line)) ||
                line.includes(t.id) ||
                (t.title && line.toLowerCase().includes(t.title.toLowerCase()))
            );
            if (matchedTrack) {
              referencedTrackIds.push(matchedTrack.id);
            }
          }
        }

        // Check if playlist already exists in MusicBox
        const existingPl = existingPlaylists.find(
          (p) => p.name.toLowerCase() === playlistNameFromFilename.toLowerCase()
        );

        if (existingPl) {
          // Update playlist tracks if different
          const currentTrackIdsStr = (existingPl.track_ids || []).join(',');
          const newTrackIdsStr = referencedTrackIds.join(',');

          if (currentTrackIdsStr !== newTrackIdsStr) {
            await updatePlaylist(existingPl.id, {
              track_ids: referencedTrackIds,
              track_count: referencedTrackIds.length,
            });
            updatedCount++;
          }
        } else {
          // Create new playlist in MusicBox
          const newPl = await createPlaylist(
            playlistNameFromFilename,
            'Importada automáticamente desde AIMP Android'
          );
          if (newPl && referencedTrackIds.length > 0) {
            await updatePlaylist(newPl.id, {
              track_ids: referencedTrackIds,
              track_count: referencedTrackIds.length,
            });
          }
          importedCount++;
        }
      } catch (fileErr) {
        console.warn(`Error scanning m3u8 file ${fileName}:`, fileErr);
      }
    }
  } catch (err) {
    console.warn(`Could not read mobile playlist directory ${subDir}:`, err);
  }

  return { imported: importedCount, updated: updatedCount };
};
