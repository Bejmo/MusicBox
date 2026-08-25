import { Track, Playlist, DownloadProgress, FFmpegStatus } from '../types';
import {
  getTracks,
  getTrack,
  saveTrack,
  updateTrack,
  deleteTrack,
  getAudioStreamUrl as getLocalAudioStreamUrl,
  getPlaylists,
  createPlaylist,
  getPlaylist,
  getPlaylistTracks,
  deletePlaylist,
  addTrackToPlaylist,
  removeTrackFromPlaylist,
  exportPlaylistM3u8,
} from './localStorageService';

import {
  extractVideoId,
  downloadAudioStream,
} from './youtubeService';

import { useDownloadStore } from '../store/useDownloadStore';

export const getBackendUrl = (): string => {
  const stored = localStorage.getItem('musicbox_backend_url');
  if (stored && stored.trim()) {
    let url = stored.trim();
    if (!url.startsWith('http://') && !url.startsWith('https://')) {
      url = `http://${url}`;
    }
    return url.replace(/\/+$/, '');
  }
  return 'http://192.168.0.15:8000';
};

export const setBackendUrl = (url: string): void => {
  if (!url || !url.trim()) {
    localStorage.removeItem('musicbox_backend_url');
  } else {
    let clean = url.trim();
    if (!clean.startsWith('http://') && !clean.startsWith('https://')) {
      clean = `http://${clean}`;
    }
    localStorage.setItem('musicbox_backend_url', clean.replace(/\/+$/, ''));
  }
};

export const getAudioStreamUrl = async (trackId: string): Promise<string> => {
  return await getLocalAudioStreamUrl(trackId);
};

export const getCoverArtUrl = (trackId: string, trackObj?: Track): string | null => {
  if (trackObj?.thumbnail_path) return trackObj.thumbnail_path;
  return null;
};

export const getAimpPlaylistExportUrl = async (playlistId: string): Promise<string> => {
  return await exportPlaylistM3u8(playlistId);
};

const activePlaylistTargets: Record<string, string> = {};

export const api = {
  // System Status
  checkFFmpeg: async (): Promise<FFmpegStatus> => {
    return {
      ffmpeg_installed: true,
      ffmpeg_path: 'Native Mobile & Client Audio Engine',
      install_instructions: {
        windows: 'Native Engine Ready',
        linux: 'Native Engine Ready',
        macos: 'Native Engine Ready',
      },
    };
  },

  // Sync track & audio MP3 blob from backend server to local mobile device storage
  syncBackendTrackToDevice: async (videoId: string, explicitPlaylistId?: string): Promise<Track | null> => {
    const backendUrl = getBackendUrl();
    const axios = (await import('axios')).default;
    const targetPlId = explicitPlaylistId || activePlaylistTargets[videoId];

    try {
      // 1. Fetch track metadata from backend
      const trackRes = await axios.get<Track>(`${backendUrl}/api/tracks/${videoId}`);
      const trackData = trackRes.data;

      // 2. Fetch MP3 audio file as binary blob from backend
      const audioRes = await axios.get(`${backendUrl}/api/tracks/${videoId}/stream`, {
        responseType: 'blob',
      });
      const blob = audioRes.data;

      // 3. Fetch thumbnail image & convert to Data URL for offline mobile display
      let thumbnailPath = `${backendUrl}/api/tracks/${videoId}/cover`;
      try {
        const coverRes = await axios.get(thumbnailPath, { responseType: 'blob', timeout: 3000 });
        if (coverRes.data) {
          const reader = new FileReader();
          thumbnailPath = await new Promise<string>((resolve) => {
            reader.onloadend = () => resolve(reader.result as string);
            reader.onerror = () => resolve(`${backendUrl}/api/tracks/${videoId}/cover`);
            reader.readAsDataURL(coverRes.data);
          });
        }
      } catch (e) {
        // Fallback to URL if cover fails
      }

      // 4. Construct local Track object for mobile device
      const localTrack: Track = {
        id: trackData.id,
        title: trackData.title,
        artist: trackData.artist,
        album: trackData.album || 'YouTube Offline',
        duration: trackData.duration,
        bitrate: trackData.bitrate || 128,
        file_path: '',
        thumbnail_path: thumbnailPath,
        downloaded_at: new Date().toISOString(),
      };

      // 5. Save track & MP3 audio file to mobile device local storage (Capacitor Filesystem / IDB)
      const saved = await saveTrack(localTrack, blob);

      // 6. Add track to local playlist if specified
      if (targetPlId) {
        await addTrackToPlaylist(targetPlId, videoId);
        delete activePlaylistTargets[videoId];
      }

      return saved;
    } catch (err) {
      console.error(`Failed to sync backend track ${videoId} to local mobile device storage:`, err);
      return null;
    }
  },

  // Tracks Operations
  getTracks: async (query?: string): Promise<Track[]> => {
    return await getTracks(query);
  },

  getTrack: async (id: string): Promise<Track> => {
    const track = await getTrack(id);
    if (!track) throw new Error('Track not found');
    return track;
  },

  updateTrack: async (id: string, updates: Partial<Track>): Promise<Track> => {
    return await updateTrack(id, updates);
  },

  deleteTrack: async (id: string): Promise<void> => {
    await deleteTrack(id);
  },

  // Playlists Operations
  getPlaylists: async (): Promise<Playlist[]> => {
    return await getPlaylists();
  },

  createPlaylist: async (name: string, description?: string): Promise<Playlist> => {
    return await createPlaylist(name, description);
  },

  getPlaylist: async (id: string): Promise<Playlist | null> => {
    return await getPlaylist(id);
  },

  getPlaylistTracks: async (id: string): Promise<Track[]> => {
    return await getPlaylistTracks(id);
  },

  deletePlaylist: async (id: string): Promise<void> => {
    await deletePlaylist(id);
  },

  addTrackToPlaylist: async (playlistId: string, trackId: string): Promise<void> => {
    await addTrackToPlaylist(playlistId, trackId);
  },

  removeTrackFromPlaylist: async (playlistId: string, trackId: string): Promise<void> => {
    await removeTrackFromPlaylist(playlistId, trackId);
  },

  // Download Operation (Backend yt-dlp first with standalone client-side fallback)
  triggerDownload: async (
    url: string,
    bitrate: number = 128,
    playlistId?: string
  ): Promise<{ task_id: string }> => {
    const videoId = extractVideoId(url);
    if (videoId && playlistId) {
      activePlaylistTargets[videoId] = playlistId;
    }

    // 1. Try Python FastAPI Backend API first (yt-dlp engine - 100% reliable)
    try {
      const backendUrl = getBackendUrl();
      const res = await import('axios').then((m) =>
        m.default.post(
          `${backendUrl}/api/download`,
          { url, bitrate, playlist_id: playlistId || null },
          { timeout: 3500 }
        )
      );

      if (res.data && res.data.task_id) {
        return { task_id: res.data.task_id };
      }
    } catch (backendErr) {
      console.warn('Backend server offline or unreachable. Falling back to client-side extraction:', backendErr);
    }

    // 2. Standalone Client-Side Extraction Fallback
    if (!videoId) {
      throw new Error('Invalid YouTube URL or Video ID');
    }

    const taskId = `task_${Date.now()}_${Math.random().toString(36).substring(2, 6)}`;
    const updateProgress = useDownloadStore.getState().updateProgress;

    // Report initial progress
    updateProgress({
      task_id: taskId,
      status: 'downloading',
      progress: 5,
      title: 'Connecting to YouTube...',
      video_id: videoId,
    });

    // Run download task asynchronously
    (async () => {
      try {
        let currentTitle = 'Downloading track...';
        const { blob, metadata } = await downloadAudioStream(
          videoId,
          (progress, statusText, speed, streamTitle) => {
            if (streamTitle) currentTitle = streamTitle;
            updateProgress({
              task_id: taskId,
              status: progress >= 100 ? 'processing' : 'downloading',
              progress: Math.min(progress, 95),
              speed: speed || '',
              eta: '',
              title: currentTitle,
              video_id: videoId,
            });
          }
        );

        updateProgress({
          task_id: taskId,
          status: 'processing',
          progress: 98,
          title: 'Saving to device storage...',
          video_id: videoId,
        });

        // Construct Track object
        const newTrack: Track = {
          id: videoId,
          title: metadata.title,
          artist: metadata.artist,
          album: 'YouTube Offline',
          duration: metadata.duration,
          bitrate,
          file_path: '',
          thumbnail_path: metadata.thumbnailUrl,
          downloaded_at: new Date().toISOString(),
        };

        // Save track & audio blob to local storage
        await saveTrack(newTrack, blob);

        // Add to playlist if specified
        if (playlistId) {
          await addTrackToPlaylist(playlistId, videoId);
        }

        // Finish download task
        updateProgress({
          task_id: taskId,
          status: 'completed',
          progress: 100,
          title: metadata.title,
          video_id: videoId,
        });
      } catch (err: any) {
        console.error('Client-side download error:', err);
        updateProgress({
          task_id: taskId,
          status: 'error',
          progress: 0,
          title: 'Cancelado (Error)',
          error: err.message || 'Error de conexión o extracción de YouTube.',
          video_id: videoId,
        });
      }
    })();

    return { task_id: taskId };
  },

  // WebSocket real-time progress subscription
  subscribeDownloadProgress: (onMessage: (data: DownloadProgress) => void): (() => void) => {
    let ws: WebSocket | null = null;
    let isDisposed = false;

    const connect = () => {
      if (isDisposed) return;
      try {
        const backendUrl = getBackendUrl();
        const wsProtocol = backendUrl.startsWith('https:') ? 'wss:' : 'ws:';
        const hostPath = backendUrl.replace(/^https?:\/\//, '');
        const wsUrl = `${wsProtocol}//${hostPath}/api/download/ws`;

        ws = new WebSocket(wsUrl);

        ws.onmessage = (event) => {
          try {
            const data = JSON.parse(event.data);
            if (data && data.task_id) {
              onMessage(data);
            }
          } catch (e) {
            console.error('Failed to parse WebSocket message:', e);
          }
        };

        ws.onclose = () => {
          if (!isDisposed) {
            setTimeout(connect, 3000);
          }
        };

        ws.onerror = () => {
          ws?.close();
        };
      } catch (e) {
        // WebSocket connect silent fallback
      }
    };

    connect();

    return () => {
      isDisposed = true;
      if (ws) {
        ws.close();
      }
    };
  },
};
