import { get, set, del } from 'idb-keyval';
import { Filesystem, Directory } from '@capacitor/filesystem';
import { Capacitor } from '@capacitor/core';
import { Track, Playlist } from '../types';

const TRACKS_KEY = 'musicbox_local_tracks';
const PLAYLISTS_KEY = 'musicbox_local_playlists';
const AUDIO_BLOBS_KEY_PREFIX = 'musicbox_audio_';

// Helper to determine if we are running in native Capacitor
const isNativePlatform = (): boolean => {
  return Capacitor.isNativePlatform();
};

const FOLDER_CONFIG_KEY = 'musicbox_folder_config';

export interface FolderConfig {
  directoryType: 'Documents' | 'Data' | 'ExternalStorage';
  subFolder: string;
}

export const getFolderConfig = (): FolderConfig => {
  const stored = localStorage.getItem(FOLDER_CONFIG_KEY);
  if (stored) {
    try {
      return JSON.parse(stored);
    } catch (e) {}
  }
  return {
    directoryType: 'Documents',
    subFolder: 'MusicBox',
  };
};

export const setFolderConfig = (config: Partial<FolderConfig>): FolderConfig => {
  const current = getFolderConfig();
  const updated: FolderConfig = {
    ...current,
    ...config,
    subFolder: (config.subFolder !== undefined ? config.subFolder : current.subFolder)
      .trim()
      .replace(/^\/+|\/+$/g, ''),
  };
  localStorage.setItem(FOLDER_CONFIG_KEY, JSON.stringify(updated));
  return updated;
};

export const getTracks = async (query?: string): Promise<Track[]> => {
  const tracks: Track[] = (await get(TRACKS_KEY)) || [];
  if (!query || !query.trim()) return tracks;

  const q = query.toLowerCase().trim();
  return tracks.filter(
    (t) =>
      t.title.toLowerCase().includes(q) ||
      t.artist.toLowerCase().includes(q) ||
      (t.album && t.album.toLowerCase().includes(q))
  );
};

export const getTrack = async (id: string): Promise<Track | null> => {
  const tracks: Track[] = (await get(TRACKS_KEY)) || [];
  return tracks.find((t) => t.id === id) || null;
};

export const saveTrack = async (track: Track, audioBlob?: Blob): Promise<Track> => {
  const tracks: Track[] = (await get(TRACKS_KEY)) || [];
  const index = tracks.findIndex((t) => t.id === track.id);

  let filePath = track.file_path;

  // Save audio file if provided
  if (audioBlob) {
    if (isNativePlatform()) {
      try {
        const folderConfig = getFolderConfig();
        let targetDirectory = Directory.Documents;
        if (folderConfig.directoryType === 'Data') {
          targetDirectory = Directory.Data;
        } else if (folderConfig.directoryType === 'ExternalStorage') {
          targetDirectory = Directory.ExternalStorage;
        }

        const subDir = folderConfig.subFolder || 'MusicBox';

        try {
          await Filesystem.mkdir({
            path: subDir,
            directory: targetDirectory,
            recursive: true,
          });
        } catch (e) {
          // Folder exists or created
        }

        const reader = new FileReader();
        const base64Data = await new Promise<string>((resolve, reject) => {
          reader.onloadend = () => {
            const res = reader.result as string;
            const base64 = res.split(',')[1] || res;
            resolve(base64);
          };
          reader.onerror = reject;
          reader.readAsDataURL(audioBlob);
        });

        const safeArtist = (track.artist || 'Unknown').replace(/[\/\\?%*:|"<>]/g, '').trim();
        const safeTitle = (track.title || track.id).replace(/[\/\\?%*:|"<>]/g, '').trim();
        const fileName = `${subDir}/${safeArtist} - ${safeTitle}.mp3`;

        const writtenFile = await Filesystem.writeFile({
          path: fileName,
          data: base64Data,
          directory: targetDirectory,
        });

        filePath = writtenFile.uri;
      } catch (e) {
        console.error('Failed to write audio file to native filesystem:', e);
      }
    } else {
      await set(`${AUDIO_BLOBS_KEY_PREFIX}${track.id}`, audioBlob);
      filePath = `idb://${track.id}`;
    }
  }

  const updatedTrack: Track = {
    ...track,
    file_path: filePath || track.file_path,
  };

  if (index >= 0) {
    tracks[index] = updatedTrack;
  } else {
    tracks.unshift(updatedTrack);
  }

  await set(TRACKS_KEY, tracks);
  return updatedTrack;
};

export const exportTrackMp3 = async (track: Track): Promise<void> => {
  const blob: Blob | undefined = await get(`${AUDIO_BLOBS_KEY_PREFIX}${track.id}`);
  if (blob) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    const safeArtist = (track.artist || 'Unknown').replace(/[\/\\?%*:|"<>]/g, '').trim();
    const safeTitle = (track.title || track.id).replace(/[\/\\?%*:|"<>]/g, '').trim();
    a.download = `${safeArtist} - ${safeTitle}.mp3`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  }
};

export const updateTrack = async (id: string, updates: Partial<Track>): Promise<Track> => {
  const tracks: Track[] = (await get(TRACKS_KEY)) || [];
  const index = tracks.findIndex((t) => t.id === id);
  if (index === -1) throw new Error('Track not found');

  const updated = { ...tracks[index], ...updates };
  tracks[index] = updated;
  await set(TRACKS_KEY, tracks);
  return updated;
};

export const deleteTrack = async (id: string): Promise<void> => {
  const tracks: Track[] = (await get(TRACKS_KEY)) || [];
  const trackToDelete = tracks.find((t) => t.id === id);

  if (trackToDelete) {
    if (isNativePlatform()) {
      try {
        const folderConfig = getFolderConfig();
        let targetDirectory = Directory.Documents;
        if (folderConfig.directoryType === 'Data') {
          targetDirectory = Directory.Data;
        } else if (folderConfig.directoryType === 'ExternalStorage') {
          targetDirectory = Directory.ExternalStorage;
        }

        const subDir = folderConfig.subFolder || 'MusicBox';
        const safeArtist = (trackToDelete.artist || 'Unknown').replace(/[\/\\?%*:|"<>]/g, '').trim();
        const safeTitle = (trackToDelete.title || trackToDelete.id).replace(/[\/\\?%*:|"<>]/g, '').trim();

        await Filesystem.deleteFile({
          path: `${subDir}/${safeArtist} - ${safeTitle}.mp3`,
          directory: targetDirectory,
        });
      } catch (e) {
        console.warn('Could not delete native file:', e);
      }
    } else {
      await del(`${AUDIO_BLOBS_KEY_PREFIX}${id}`);
    }
  }

  const newTracks = tracks.filter((t) => t.id !== id);
  await set(TRACKS_KEY, newTracks);

  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const updatedPlaylists = playlists.map((pl: Playlist) => {
    const filteredIds = (pl.track_ids || []).filter((tid: string) => tid !== id);
    return {
      ...pl,
      track_ids: filteredIds,
      track_count: filteredIds.length,
    };
  });
  await set(PLAYLISTS_KEY, updatedPlaylists);
};

export const getAudioStreamUrl = async (trackId: string): Promise<string> => {
  const track = await getTrack(trackId);
  if (!track) return '';

  if (isNativePlatform()) {
    if (track.file_path && track.file_path.startsWith('file://')) {
      return Capacitor.convertFileSrc(track.file_path);
    }
    try {
      const folderConfig = getFolderConfig();
      let targetDirectory = Directory.Documents;
      if (folderConfig.directoryType === 'Data') {
        targetDirectory = Directory.Data;
      } else if (folderConfig.directoryType === 'ExternalStorage') {
        targetDirectory = Directory.ExternalStorage;
      }

      const subDir = folderConfig.subFolder || 'MusicBox';
      const safeArtist = (track.artist || 'Unknown').replace(/[\/\\?%*:|"<>]/g, '').trim();
      const safeTitle = (track.title || track.id).replace(/[\/\\?%*:|"<>]/g, '').trim();
      const fileName = `${subDir}/${safeArtist} - ${safeTitle}.mp3`;

      const fileUri = await Filesystem.getUri({
        path: fileName,
        directory: targetDirectory,
      });
      return Capacitor.convertFileSrc(fileUri.uri);
    } catch (e) {
      console.error('Error getting native audio URI:', e);
      if (track.file_path) {
        return Capacitor.convertFileSrc(track.file_path);
      }
      return '';
    }
  } else {
    const blob: Blob | undefined = await get(`${AUDIO_BLOBS_KEY_PREFIX}${trackId}`);
    if (blob) {
      return URL.createObjectURL(blob);
    }
  }

  return track.file_path || '';
};

export const getCoverArtUrl = (track: Track): string | null => {
  if (!track) return null;
  return track.thumbnail_path || null;
};

export const getPlaylists = async (): Promise<Playlist[]> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  return playlists;
};

export const createPlaylist = async (name: string, description?: string, source_url?: string): Promise<Playlist> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const newPlaylist: Playlist = {
    id: `pl_${Date.now()}_${Math.random().toString(36).substring(2, 7)}`,
    name,
    description: description || '',
    source_url: source_url || '',
    created_at: new Date().toISOString(),
    track_count: 0,
    track_ids: [],
  };

  playlists.unshift(newPlaylist);
  await set(PLAYLISTS_KEY, playlists);
  
  import('./aimpMobileSyncService').then((m) => m.exportPlaylistToMobileM3u8(newPlaylist.id));
  return newPlaylist;
};

export const updatePlaylist = async (id: string, updates: Partial<Playlist>): Promise<Playlist | null> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const idx = playlists.findIndex((p: Playlist) => p.id === id);
  if (idx === -1) return null;
  playlists[idx] = { ...playlists[idx], ...updates };
  await set(PLAYLISTS_KEY, playlists);
  
  import('./aimpMobileSyncService').then((m) => m.exportPlaylistToMobileM3u8(id));
  return playlists[idx];
};

export const getPlaylist = async (id: string): Promise<Playlist | null> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  return playlists.find((p: Playlist) => p.id === id) || null;
};

export const getPlaylistTracks = async (id: string): Promise<Track[]> => {
  const playlist = await getPlaylist(id);
  if (!playlist || !playlist.track_ids) return [];

  const tracks = await getTracks();
  const trackMap = new Map(tracks.map((t: Track) => [t.id, t]));

  return playlist.track_ids
    .map((tid: string) => trackMap.get(tid))
    .filter((t: Track | undefined): t is Track => t !== undefined);
};

export const deletePlaylist = async (id: string): Promise<void> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const plToDelete = playlists.find((p: Playlist) => p.id === id);
  const updated = playlists.filter((p: Playlist) => p.id !== id);
  await set(PLAYLISTS_KEY, updated);

  if (plToDelete) {
    import('./aimpMobileSyncService').then((m) => m.removePlaylistFromMobileM3u8(plToDelete.name));
  }
};

export const addTrackToPlaylist = async (playlistId: string, trackId: string): Promise<void> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const pl = playlists.find((p: Playlist) => p.id === playlistId);
  if (!pl) return;

  if (!pl.track_ids) pl.track_ids = [];
  if (!pl.track_ids.includes(trackId)) {
    pl.track_ids.push(trackId);
    pl.track_count = pl.track_ids.length;
    await set(PLAYLISTS_KEY, playlists);
    import('./aimpMobileSyncService').then((m) => m.exportPlaylistToMobileM3u8(playlistId));
  }
};

export const removeTrackFromPlaylist = async (playlistId: string, trackId: string): Promise<void> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const pl = playlists.find((p: Playlist) => p.id === playlistId);
  if (!pl || !pl.track_ids) return;

  pl.track_ids = pl.track_ids.filter((id: string) => id !== trackId);
  pl.track_count = pl.track_ids.length;
  await set(PLAYLISTS_KEY, playlists);
  import('./aimpMobileSyncService').then((m) => m.exportPlaylistToMobileM3u8(playlistId));
};

const FAVORITES_PLAYLIST_ID = 'local-favorites';

export const syncFavoritesPlaylist = async (likedTrackIds: string[]): Promise<void> => {
  const playlists: Playlist[] = (await get(PLAYLISTS_KEY)) || [];
  const existingIdx = playlists.findIndex((p: Playlist) => p.id === FAVORITES_PLAYLIST_ID);

  if (likedTrackIds.length === 0) {
    if (existingIdx !== -1) {
      playlists.splice(existingIdx, 1);
      await set(PLAYLISTS_KEY, playlists);
      window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
    }
    return;
  }

  if (existingIdx !== -1) {
    playlists[existingIdx] = {
      ...playlists[existingIdx],
      track_ids: likedTrackIds,
      track_count: likedTrackIds.length,
    };
  } else {
    playlists.unshift({
      id: FAVORITES_PLAYLIST_ID,
      name: '♥️',
      description: 'Tus canciones favoritas',
      created_at: new Date().toISOString(),
      track_count: likedTrackIds.length,
      track_ids: likedTrackIds,
    });
  }

  await set(PLAYLISTS_KEY, playlists);
  window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
};

export const exportPlaylistM3u8 = async (playlistId: string): Promise<string> => {
  const pl = await getPlaylist(playlistId);
  const tracks = await getPlaylistTracks(playlistId);

  let m3u = '#EXTM3U\n';
  m3u += `#PLAYLIST:${pl?.name || 'Playlist'}\n\n`;

  for (const track of tracks) {
    m3u += `#EXTINF:${Math.round(track.duration || 0)},${track.artist} - ${track.title}\n`;
    m3u += `${track.file_path || track.id + '.mp3'}\n\n`;
  }

  return m3u;
};

export const localStorageService = {
  getFolderConfig,
  setFolderConfig,
  exportTrackMp3,
  getTracks,
  getTrack,
  saveTrack,
  updateTrack,
  deleteTrack,
  getAudioStreamUrl,
  getCoverArtUrl,
  getPlaylists,
  createPlaylist,
  getPlaylist,
  getPlaylistTracks,
  deletePlaylist,
  addTrackToPlaylist,
  removeTrackFromPlaylist,
  exportPlaylistM3u8,
  syncFavoritesPlaylist,
};
