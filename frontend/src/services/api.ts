import axios from 'axios';
import { Track, Playlist, DownloadProgress, FFmpegStatus } from '../types';

const DEFAULT_NATIVE_BACKEND = 'http://100.118.49.38:3000';
const isNative = typeof window !== 'undefined' && (
  Boolean((window as any).Capacitor?.isNativePlatform?.()) ||
  (window as any).Capacitor?.getPlatform?.() === 'android' ||
  (window.location.hostname === 'localhost' && !window.location.port)
);
const API_BASE = import.meta.env.VITE_API_BASE || (isNative ? DEFAULT_NATIVE_BACKEND : '');

export const getAudioStreamUrl = (trackId: string): string => {
  return `${API_BASE}/api/tracks/${trackId}/stream`;
};

export const getCoverArtUrl = (trackId: string): string => {
  return `${API_BASE}/api/tracks/${trackId}/cover`;
};

export const getAimpPlaylistExportUrl = (playlistId: string): string => {
  return `${API_BASE}/api/playlists/${playlistId}/export/m3u8`;
};

export const api = {
  // System
  checkFFmpeg: async (): Promise<FFmpegStatus> => {
    const res = await axios.get(`${API_BASE}/api/system/ffmpeg-status`);
    return res.data;
  },

  // Tracks
  getTracks: async (query?: string): Promise<Track[]> => {
    const params = query ? { q: query } : {};
    const res = await axios.get(`${API_BASE}/api/tracks`, { params });
    return res.data;
  },

  getTrack: async (id: string): Promise<Track> => {
    const res = await axios.get(`${API_BASE}/api/tracks/${id}`);
    return res.data;
  },

  updateTrack: async (id: string, updates: Partial<Track>): Promise<Track> => {
    const res = await axios.patch(`${API_BASE}/api/tracks/${id}`, updates);
    return res.data;
  },

  deleteTrack: async (id: string): Promise<void> => {
    await axios.delete(`${API_BASE}/api/tracks/${id}`);
  },

  // Playlists
  getPlaylists: async (): Promise<Playlist[]> => {
    const res = await axios.get(`${API_BASE}/api/playlists`);
    return res.data;
  },

  createPlaylist: async (name: string, description?: string): Promise<Playlist> => {
    const res = await axios.post(`${API_BASE}/api/playlists`, { name, description });
    return res.data;
  },

  getPlaylist: async (id: string): Promise<Playlist> => {
    const res = await axios.get(`${API_BASE}/api/playlists/${id}`);
    return res.data;
  },

  getPlaylistTracks: async (id: string): Promise<Track[]> => {
    const res = await axios.get(`${API_BASE}/api/playlists/${id}/tracks`);
    return res.data;
  },

  deletePlaylist: async (id: string): Promise<void> => {
    await axios.delete(`${API_BASE}/api/playlists/${id}`);
  },

  addTrackToPlaylist: async (playlistId: string, trackId: string): Promise<void> => {
    await axios.post(`${API_BASE}/api/playlists/${playlistId}/tracks`, { track_id: trackId });
  },

  removeTrackFromPlaylist: async (playlistId: string, trackId: string): Promise<void> => {
    await axios.delete(`${API_BASE}/api/playlists/${playlistId}/tracks/${trackId}`);
  },

  // Downloads
  triggerDownload: async (url: string, bitrate: number = 128, playlistId?: string): Promise<{ task_id: string }> => {
    const res = await axios.post(`${API_BASE}/api/download`, {
      url,
      bitrate,
      playlist_id: playlistId
    });
    return res.data;
  },

  // WebSocket progress listener
  subscribeDownloadProgress: (onMessage: (data: DownloadProgress) => void): (() => void) => {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const host = window.location.host;
    const wsUrl = API_BASE
      ? API_BASE.replace(/^http/, 'ws') + '/api/download/ws'
      : `${protocol}//${host}/api/download/ws`;

    const ws = new WebSocket(wsUrl);

    ws.onmessage = (event) => {
      try {
        const data = JSON.parse(event.data);
        onMessage(data);
      } catch (e) {
        console.error('Error parsing WS message:', e);
      }
    };

    return () => {
      if (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING) {
        ws.close();
      }
    };
  }
};
