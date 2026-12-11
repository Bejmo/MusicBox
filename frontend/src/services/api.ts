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
  updatePlaylist,
  addTrackToPlaylist,
  removeTrackFromPlaylist,
  exportPlaylistM3u8,
} from './localStorageService';

import {
  extractVideoId,
  downloadAudioStream,
  fetchPlaylistTitle,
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
  if (typeof window !== 'undefined' && (window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1')) {
    return 'http://localhost:8000';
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

export const cropImageBlobToSquare = (blob: Blob): Promise<Blob> => {
  return new Promise((resolve) => {
    const img = new Image();
    const url = URL.createObjectURL(blob);
    img.onload = () => {
      URL.revokeObjectURL(url);
      const minDim = Math.min(img.width, img.height);
      if (img.width === img.height) {
        resolve(blob);
        return;
      }
      const canvas = document.createElement('canvas');
      canvas.width = minDim;
      canvas.height = minDim;
      const ctx = canvas.getContext('2d');
      if (ctx) {
        const left = (img.width - minDim) / 2;
        const top = (img.height - minDim) / 2;
        ctx.drawImage(img, left, top, minDim, minDim, 0, 0, minDim, minDim);
        canvas.toBlob(
          (croppedBlob) => {
            resolve(croppedBlob || blob);
          },
          'image/jpeg',
          0.95
        );
      } else {
        resolve(blob);
      }
    };
    img.onerror = () => {
      URL.revokeObjectURL(url);
      resolve(blob);
    };
    img.src = url;
  });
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
      ffmpeg_path: 'Pasarela Backend + Motor Nativo Móvil',
      install_instructions: {
        windows: 'Motor Pasarela Listo',
        linux: 'Motor Pasarela Listo',
        macos: 'Motor Pasarela Listo',
      },
    };
  },

  // Sync temporary stream & MP3 blob from backend server to local mobile device storage
  syncBackendTempTrackToDevice: async (
    taskId: string,
    videoId: string,
    meta?: any,
    explicitPlaylistId?: string
  ): Promise<Track | null> => {
    const backendUrl = getBackendUrl();
    const axios = (await import('axios')).default;
    const targetPlId = explicitPlaylistId || activePlaylistTargets[videoId];

    try {
      // Fast Deduplication: Check if track is already downloaded locally on device
      const existingLocal = await getTrack(videoId);
      if (existingLocal) {
        if (targetPlId) {
          await addTrackToPlaylist(targetPlId, videoId);
          delete activePlaylistTargets[videoId];
        }
        window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
        return existingLocal;
      }

      // 1. Fetch MP3 audio file as binary blob from backend temporary buffer stream
      const audioRes = await axios.get(`${backendUrl}/api/download/temp/${taskId}/stream`, {
        responseType: 'blob',
      });
      const blob = audioRes.data;

      // 2. Fetch cover thumbnail & convert to Data URL for offline mobile display (cropped to 1:1 square)
      let thumbnailPath = `${backendUrl}/api/download/temp/${taskId}/cover`;
      try {
        const coverRes = await axios.get(thumbnailPath, { responseType: 'blob', timeout: 3000 });
        if (coverRes.data) {
          const squareBlob = await cropImageBlobToSquare(coverRes.data);
          const reader = new FileReader();
          thumbnailPath = await new Promise<string>((resolve) => {
            reader.onloadend = () => resolve(reader.result as string);
            reader.onerror = () => resolve(`https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`);
            reader.readAsDataURL(squareBlob);
          });
        }
      } catch (e) {
        thumbnailPath = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
      }

      // 3. Construct local Track object for mobile device
      const rawAlbum = meta?.album || 'YouTube Offline';
      const cleanAlbum = rawAlbum.replace(/^(Album|Álbum)\s*-\s*/i, '').trim();

      const localTrack: Track = {
        id: videoId,
        title: meta?.title || 'Canción YouTube',
        artist: meta?.artist || 'Artista Desconocido',
        album: cleanAlbum || 'YouTube Offline',
        year: meta?.year || undefined,
        duration: meta?.duration || 0,
        bitrate: meta?.bitrate || 128,
        file_path: '',
        thumbnail_path: thumbnailPath,
        downloaded_at: new Date().toISOString(),
      };

      // 4. Save track & MP3 audio file to mobile device local storage (Capacitor Filesystem / IDB)
      const saved = await saveTrack(localTrack, blob);

      // 5. Add track to local playlist if specified
      if (targetPlId) {
        await addTrackToPlaylist(targetPlId, videoId);
        delete activePlaylistTargets[videoId];
      }

      window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
      return saved;
    } catch (err) {
      console.error(`Error al sincronizar pista temporal ${taskId} al almacenamiento local:`, err);
      return null;
    }
  },

  // Tracks Operations (100% Local on Device)
  getTracks: async (query?: string): Promise<Track[]> => {
    return await getTracks(query);
  },

  getTrack: async (id: string): Promise<Track> => {
    const track = await getTrack(id);
    if (!track) throw new Error('Track not found');
    return track;
  },

  updateTrack: async (id: string, updates: Partial<Track>): Promise<Track> => {
    const updated = await updateTrack(id, updates);
    try {
      const backendUrl = getBackendUrl();
      await import('axios').then((m) => m.default.patch(`${backendUrl}/api/tracks/${id}`, updates));
    } catch (e) { }
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
    return updated;
  },

  deleteTrack: async (id: string): Promise<void> => {
    // Remove only the local copy; keep the server copy available for playlist resync.
    await deleteTrack(id);
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
  },

  // Playlists Operations (100% Local on Device)
  getPlaylists: async (): Promise<Playlist[]> => {
    return await getPlaylists();
  },

  createPlaylist: async (name: string, description?: string, source_url?: string): Promise<Playlist> => {
    const pl = await createPlaylist(name, description, source_url);
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
    return pl;
  },

  updatePlaylist: async (id: string, updates: Partial<Playlist>): Promise<Playlist | null> => {
    const res = await updatePlaylist(id, updates);
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
    return res;
  },

  getPlaylist: async (id: string): Promise<Playlist | null> => {
    return await getPlaylist(id);
  },

  getPlaylistTracks: async (id: string): Promise<Track[]> => {
    return await getPlaylistTracks(id);
  },

  deletePlaylist: async (id: string): Promise<void> => {
    await deletePlaylist(id);
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
  },

  addTrackToPlaylist: async (playlistId: string, trackId: string): Promise<void> => {
    await addTrackToPlaylist(playlistId, trackId);
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
  },

  removeTrackFromPlaylist: async (playlistId: string, trackId: string): Promise<void> => {
    await removeTrackFromPlaylist(playlistId, trackId);
    window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
  },

  // Download Operation (Backend Pasarela yt-dlp first with standalone client-side fallback)
  triggerDownload: async (
    url: string,
    bitrate: number = 128,
    playlistId?: string,
    downloadedTrackIds: string[] = []
  ): Promise<{ task_id: string }> => {
    let targetPlaylistId = playlistId;

    // Detect if this URL is a YouTube Playlist (contains list= or /playlist)
    const isPlaylistUrl = url.includes('list=') || url.includes('/playlist');
    if (isPlaylistUrl && !targetPlaylistId) {
      try {
        const fetchedTitle = await fetchPlaylistTitle(url);
        let plName = fetchedTitle && fetchedTitle !== 'YouTube Playlist' ? fetchedTitle : 'Playlist YouTube';
        plName = plName.replace(/^(Album|Álbum)\s*-\s*/i, '').trim();

        const createdPl = await createPlaylist(
          plName,
          `Descargada automáticamente de YouTube`,
          url.trim()
        );
        targetPlaylistId = createdPl.id;
      } catch (e) {
        console.error('Failed to auto-create playlist for download:', e);
      }
    }

    const videoId = extractVideoId(url);
    if (videoId && targetPlaylistId) {
      activePlaylistTargets[videoId] = targetPlaylistId;
    }

    // 1. Try Python FastAPI Backend Pasarela API first (yt-dlp engine - 100% reliable)
    try {
      const backendUrl = getBackendUrl();
      const res = await import('axios').then((m) =>
        m.default.post(
          `${backendUrl}/api/download`,
          { url, bitrate, playlist_id: targetPlaylistId || null, downloaded_track_ids: downloadedTrackIds },
          { timeout: 3500 }
        )
      );

      if (res.data && res.data.task_id) {
        return { task_id: res.data.task_id };
      }
    } catch (backendErr) {
      console.warn('Servidor backend no disponible. Probando extracción directa en cliente:', backendErr);
    }

    // 2. Standalone Client-Side Extraction Fallback
    if (isPlaylistUrl) {
      throw new Error(
        'No se pudo conectar con el servidor backend para descargar la playlist. Verifica que el backend esté ejecutándose.'
      );
    }
    if (!videoId) {
      throw new Error('Formato de URL o ID de YouTube no válido');
    }

    const taskId = `task_${Date.now()}_${Math.random().toString(36).substring(2, 6)}`;
    const updateProgress = useDownloadStore.getState().updateProgress;

    // Fast Client Deduplication Check with Audio File Verification
    const existingLocal = await getTrack(videoId);
    if (existingLocal) {
      const audioUrl = await getLocalAudioStreamUrl(videoId);
      if (audioUrl && audioUrl.trim().length > 0) {
        if (targetPlaylistId) {
          await addTrackToPlaylist(targetPlaylistId, videoId);
        }
        updateProgress({
          task_id: taskId,
          status: 'completed',
          progress: 100,
          speed: 'Ya descargada',
          title: `${existingLocal.title}`,
          video_id: videoId,
        });
        return { task_id: taskId };
      } else {
        await deleteTrack(videoId);
      }
    }

    // Report initial progress
    updateProgress({
      task_id: taskId,
      status: 'downloading',
      progress: 5,
      title: 'Conectando con YouTube...',
      video_id: videoId,
    });

    // Run download task asynchronously
    (async () => {
      try {
        let currentTitle = 'Descargando canción...';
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
          title: 'Guardando en el dispositivo...',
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
        if (targetPlaylistId) {
          await addTrackToPlaylist(targetPlaylistId, videoId);
        }

        window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));

        // Finish download task
        updateProgress({
          task_id: taskId,
          status: 'completed',
          progress: 100,
          title: metadata.title,
          video_id: videoId,
        });
      } catch (err: any) {
        console.error('Error en descarga cliente:', err);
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

        ws.onmessage = async (event) => {
          try {
            const data = JSON.parse(event.data);
            if (data && data.task_id) {
              onMessage(data);

              if (data.status === 'completed' && data.video_id) {
                const targetPl = data.playlist_id || activePlaylistTargets[data.video_id];
                await api.syncBackendTempTrackToDevice(data.task_id, data.video_id, data, targetPl);
              } else if (data.status === 'already_downloaded' && data.video_id) {
                const targetPl = data.playlist_id || activePlaylistTargets[data.video_id];
                const localTrack = await getTrack(data.video_id);
                // The backend sends no metadata when this ID came from the
                // mobile's downloaded_track_ids list. In that case the server
                // has no copy to fetch, so don't request /download (404).
                if (!localTrack && data.metadata) {
                  try {
                    const axios = (await import('axios')).default;
                    const response = await axios.get(`${getBackendUrl()}/api/tracks/${data.video_id}/download`, { responseType: 'blob' });
                    const metadata = data.metadata || {};
                    await saveTrack({
                      id: data.video_id,
                      title: metadata.title || data.title || 'Canción YouTube',
                      artist: metadata.artist || 'Artista Desconocido',
                      album: metadata.album || 'YouTube Offline',
                      year: metadata.year,
                      duration: metadata.duration || 0,
                      bitrate: metadata.bitrate || 128,
                      file_path: '',
                      thumbnail_path: metadata.thumbnail_path || '',
                      downloaded_at: new Date().toISOString(),
                    }, response.data);
                  } catch (syncError: any) {
                    const message = syncError?.response?.data?.detail || syncError?.message || 'No se pudo copiar la canción del servidor al dispositivo.';
                    useDownloadStore.getState().updateProgress({
                      ...data,
                      status: 'error',
                      error: `No se pudo recuperar del servidor: ${message}`,
                    });
                    return;
                  }
                }
                if (targetPl) await addTrackToPlaylist(targetPl, data.video_id);
                delete activePlaylistTargets[data.video_id];
                window.dispatchEvent(new CustomEvent('musicbox_tracks_updated'));
              }
            }
          } catch (e) {
            console.error('Error procesando mensaje WebSocket:', e);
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

  // AIMP Sync Configuration
  getAimpConfig: async (): Promise<any> => {
    try {
      const backendUrl = getBackendUrl();
      const res = await import('axios').then((m) => m.default.get(`${backendUrl}/api/system/aimp-config`));
      return res.data;
    } catch (e) {
      return { aimp_sync_enabled: true, custom_aimp_dir: '', active_sync_dir: 'backend/storage/aimp_playlists' };
    }
  },

  saveAimpConfig: async (config: any): Promise<any> => {
    try {
      const backendUrl = getBackendUrl();
      const res = await import('axios').then((m) => m.default.post(`${backendUrl}/api/system/aimp-config`, config));
      return res.data;
    } catch (e) {
      console.error('Failed to save AIMP config:', e);
      throw e;
    }
  },

  triggerAimpSyncNow: async (): Promise<any> => {
    try {
      const backendUrl = getBackendUrl();
      const res = await import('axios').then((m) => m.default.post(`${backendUrl}/api/system/aimp-sync/now`));
      return res.data;
    } catch (e) {
      console.error('Failed to trigger AIMP sync:', e);
      throw e;
    }
  },
};
