import { create } from 'zustand';
import { Track } from '../types';
import { syncFavoritesPlaylist, getTracks as getLocalTracks } from '../services/localStorageService';
import { getNextShuffleCycleTrack } from './shuffleCycle';

const REPEAT_MODE_KEY = 'musicbox_repeat_mode';
const ENDLESS_RADIO_KEY = 'musicbox_endless_radio';

const getSavedRepeatMode = (): 'off' | 'all' | 'one' => {
  try {
    const saved = localStorage.getItem(REPEAT_MODE_KEY);
    return saved === 'off' || saved === 'one' || saved === 'all' ? saved : 'all';
  } catch {
    return 'all';
  }
};

const getSavedEndlessRadio = (): boolean => {
  try {
    return localStorage.getItem(ENDLESS_RADIO_KEY) === 'true';
  } catch {
    return false;
  }
};

interface PlayerState {
  currentTrack: Track | null;
  isPlaying: boolean;
  queue: Track[];
  currentIndex: number;
  volume: number; // 0-1
  isMuted: boolean;
  currentTime: number;
  duration: number;
  seekTarget: number | null;
  isShuffle: boolean;
  shufflePlayedIds: string[];
  repeatMode: 'off' | 'all' | 'one';
  isExpanded: boolean;
  playbackSpeed: number;
  sleepTimerEndTime: number | null;
  likedTrackIds: string[];
  endlessRadioEnabled: boolean;
  playingFrom: string;
  playingPlaylistId: string | null;

  // Actions
  playTrack: (track: Track, newQueue?: Track[], playingFrom?: string) => void;
  addToQueue: (track: Track) => void;
  playNext: (track: Track) => void;
  removeFromQueue: (index: number) => void;
  moveQueueItem: (fromIndex: number, toIndex: number) => void;
  clearQueue: () => void;
  setQueueAndPlay: (tracks: Track[], index: number, playingFrom?: string, playingPlaylistId?: string | null) => void;
  togglePlay: () => void;
  pause: () => void;
  resume: () => void;
  nextTrack: () => void;
  prevTrack: () => void;
  seekBy: (seconds: number) => void;
  seekTo: (time: number) => void;
  consumeSeek: () => void;
  setVolume: (volume: number) => void;
  toggleMute: () => void;
  setCurrentTime: (time: number) => void;
  setDuration: (duration: number) => void;
  toggleShuffle: () => void;
  cycleRepeatMode: () => void;
  toggleExpanded: () => void;
  setPlaybackSpeed: (speed: number) => void;
  setSleepTimer: (minutes: number | null) => void;
  toggleLikeTrack: (trackId: string) => void;
  toggleEndlessRadio: () => void;
  setPlayingFrom: (source: string) => void;
}

export const usePlayerStore = create<PlayerState>((set, get) => ({
  currentTrack: null,
  isPlaying: false,
  queue: [],
  currentIndex: -1,
  volume: 0.8,
  isMuted: false,
  currentTime: 0,
  duration: 0,
  seekTarget: null,
  isShuffle: false,
  shufflePlayedIds: [],
  repeatMode: getSavedRepeatMode(),
  isExpanded: false,
  playbackSpeed: 1,
  sleepTimerEndTime: null,
  likedTrackIds: (() => {
    try {
      const saved = localStorage.getItem('musicbox_liked_tracks');
      return saved ? JSON.parse(saved) : [];
    } catch {
      return [];
    }
  })(),
  endlessRadioEnabled: getSavedEndlessRadio(),
  playingFrom: 'Biblioteca',
  playingPlaylistId: null,

  playTrack: (track, newQueue, playingFrom) => {
    const queue = newQueue ? [...newQueue] : [...get().queue];
    let index = queue.findIndex((t) => t.id === track.id);
    if (index === -1) {
      queue.push(track);
      index = queue.length - 1;
    }
    set({
      currentTrack: track,
      queue,
      currentIndex: index,
      isPlaying: true,
      currentTime: 0,
      ...(newQueue ? { shufflePlayedIds: get().isShuffle ? [track.id] : [] } : {}),
      ...(playingFrom ? { playingFrom } : {}),
      ...(newQueue ? { playingPlaylistId: null } : {}),
    });
  },

  addToQueue: (track) => {
    const queue = [...get().queue];
    const exists = queue.some((t) => t.id === track.id);
    if (!exists) {
      queue.push(track);
      set({ queue });
    }
  },

  playNext: (track) => {
    const { queue, currentIndex } = get();
    const filtered = queue.filter((t) => t.id !== track.id);
    const insertAt = Math.min(filtered.length, Math.max(0, currentIndex + 1));
    filtered.splice(insertAt, 0, track);
    set({ queue: filtered });
  },

  removeFromQueue: (index) => {
    const { queue, currentIndex } = get();
    if (index < 0 || index >= queue.length || index === currentIndex) return;
    const nextQueue = [...queue];
    nextQueue.splice(index, 1);
    const nextIndex = index < currentIndex ? currentIndex - 1 : currentIndex;
    set({ queue: nextQueue, currentIndex: nextIndex });
  },

  moveQueueItem: (fromIndex, toIndex) => {
    const { queue, currentIndex } = get();
    if (
      fromIndex < 0 ||
      toIndex < 0 ||
      fromIndex >= queue.length ||
      toIndex >= queue.length ||
      fromIndex === toIndex
    ) {
      return;
    }
    const nextQueue = [...queue];
    const [moved] = nextQueue.splice(fromIndex, 1);
    nextQueue.splice(toIndex, 0, moved);
    let nextIndex = currentIndex;
    if (currentIndex === fromIndex) {
      nextIndex = toIndex;
    } else if (fromIndex < currentIndex && toIndex >= currentIndex) {
      nextIndex = currentIndex - 1;
    } else if (fromIndex > currentIndex && toIndex <= currentIndex) {
      nextIndex = currentIndex + 1;
    }
    set({ queue: nextQueue, currentIndex: nextIndex });
  },

  clearQueue: () => {
    const { currentTrack } = get();
    if (currentTrack) {
      set({ queue: [currentTrack], currentIndex: 0, shufflePlayedIds: get().isShuffle ? [currentTrack.id] : [] });
    } else {
      set({ queue: [], currentIndex: -1, shufflePlayedIds: [] });
    }
  },

  setQueueAndPlay: (tracks, index, playingFrom, playingPlaylistId) => {
    if (!tracks || tracks.length === 0 || index < 0 || index >= tracks.length) return;
    if (playingPlaylistId) {
      try {
        localStorage.setItem(ENDLESS_RADIO_KEY, 'false');
      } catch { /* ignore storage errors */ }
    }
    set({
      queue: tracks,
      currentIndex: index,
      currentTrack: tracks[index],
      isPlaying: true,
      currentTime: 0,
      playingPlaylistId: playingPlaylistId ?? null,
      shufflePlayedIds: get().isShuffle ? [tracks[index].id] : [],
      ...(playingPlaylistId ? { endlessRadioEnabled: false } : {}),
      ...(playingFrom ? { playingFrom } : {}),
    });
  },

  togglePlay: () => set((state) => ({ isPlaying: !state.isPlaying })),
  pause: () => set({ isPlaying: false }),
  resume: () => set({ isPlaying: true }),

  nextTrack: () => {
    const { queue, currentIndex, isShuffle, repeatMode } = get();
    if (queue.length === 0) return;

    if (repeatMode === 'one') {
      set({ currentTime: 0, isPlaying: true });
      return;
    }

    if (isShuffle) {
      const { nextIndex, playedIds } = getNextShuffleCycleTrack(
        queue.map((track) => track.id),
        currentIndex,
        get().shufflePlayedIds
      );
      set({
        currentIndex: nextIndex,
        currentTrack: queue[nextIndex],
        shufflePlayedIds: playedIds,
        isPlaying: true,
        currentTime: 0,
      });
      return;
    }

    let nextIndex: number;
    nextIndex = currentIndex + 1;
    if (nextIndex >= queue.length) {
      if (repeatMode === 'all') {
        nextIndex = 0;
      } else if (get().endlessRadioEnabled) {
        getLocalTracks()
          .then((allTracks) => {
            const queueIds = new Set(queue.map((t) => t.id));
            const candidates = allTracks.filter((t) => !queueIds.has(t.id));
            const pool = candidates.length > 0 ? candidates : allTracks;
            if (pool.length === 0) {
              set({ isPlaying: false });
              return;
            }
            const pick = pool[Math.floor(Math.random() * pool.length)];
            const updatedQueue = [...queue, pick];
            set({
              queue: updatedQueue,
              currentIndex: updatedQueue.length - 1,
              currentTrack: pick,
              isPlaying: true,
              currentTime: 0,
            });
          })
          .catch(() => set({ isPlaying: false }));
        return;
      } else {
        set({ isPlaying: false });
        return;
      }
    }

    set({
      currentIndex: nextIndex,
      currentTrack: queue[nextIndex],
      isPlaying: true,
      currentTime: 0,
    });
  },

  prevTrack: () => {
    const { queue, currentIndex, currentTime } = get();
    if (queue.length === 0) return;

    if (currentTime > 3) {
      set({ currentTime: 0 });
      return;
    }

    const prevIndex = currentIndex > 0 ? currentIndex - 1 : queue.length - 1;
    set({
      currentIndex: prevIndex,
      currentTrack: queue[prevIndex],
      isPlaying: true,
      currentTime: 0,
    });
  },

  seekBy: (seconds) => {
    const { currentTime, duration } = get();
    const newTime = Math.max(0, Math.min(duration || 0, currentTime + seconds));
    set({ currentTime: newTime, seekTarget: newTime });
  },
  seekTo: (time) => {
    const { duration } = get();
    const newTime = Math.max(0, Math.min(duration || 0, time));
    set({ currentTime: newTime, seekTarget: newTime });
  },
  consumeSeek: () => set({ seekTarget: null }),

  setVolume: (volume) => set({ volume, isMuted: volume === 0 }),
  toggleMute: () => set((state) => ({ isMuted: !state.isMuted })),
  setCurrentTime: (time) => set({ currentTime: time }),
  setDuration: (duration) => set({ duration }),
  toggleShuffle: () =>
    set((state) => {
      const isShuffle = !state.isShuffle;
      return {
        isShuffle,
        shufflePlayedIds: isShuffle && state.currentTrack ? [state.currentTrack.id] : [],
      };
    }),
  cycleRepeatMode: () =>
    set((state) => {
      const modes: ('off' | 'all' | 'one')[] = ['off', 'all', 'one'];
      const currentIdx = modes.indexOf(state.repeatMode);
      const repeatMode = modes[(currentIdx + 1) % modes.length];
      try {
        localStorage.setItem(REPEAT_MODE_KEY, repeatMode);
      } catch { /* ignore storage errors */ }
      return { repeatMode };
    }),
  toggleExpanded: () => set((state) => ({ isExpanded: !state.isExpanded })),
  setPlaybackSpeed: (speed) => set({ playbackSpeed: speed }),
  setSleepTimer: (minutes) =>
    set({
      sleepTimerEndTime: minutes ? Date.now() + minutes * 60 * 1000 : null,
    }),
  toggleLikeTrack: (trackId) =>
    set((state) => {
      const exists = state.likedTrackIds.includes(trackId);
      const next = exists
        ? state.likedTrackIds.filter((id) => id !== trackId)
        : [...state.likedTrackIds, trackId];
      try {
        localStorage.setItem('musicbox_liked_tracks', JSON.stringify(next));
      } catch {
        // ignore storage errors
      }
      syncFavoritesPlaylist(next).catch((err) =>
        console.error('Failed to sync local favorites playlist:', err)
      );
      return { likedTrackIds: next };
    }),
  toggleEndlessRadio: () =>
    set((state) => {
      const endlessRadioEnabled = !state.endlessRadioEnabled;
      try {
        localStorage.setItem(ENDLESS_RADIO_KEY, String(endlessRadioEnabled));
      } catch { /* ignore storage errors */ }
      return { endlessRadioEnabled };
    }),
  setPlayingFrom: (source) => set({ playingFrom: source }),
}));
