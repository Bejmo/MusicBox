import { create } from 'zustand';
import { DownloadProgress } from '../types';

interface DownloadState {
  activeDownloads: Record<string, DownloadProgress>;
  isModalOpen: boolean;
  isPopoverOpen: boolean;
  downloadingPlaylistIds: string[];
  
  openModal: () => void;
  closeModal: () => void;
  toggleModal: () => void;

  openPopover: () => void;
  closePopover: () => void;
  togglePopover: () => void;
  startPlaylistDownload: (playlistId: string) => void;
  finishPlaylistDownload: (playlistId: string) => void;

  updateProgress: (progress: DownloadProgress) => void;
  clearAll: () => void;
  clearCompleted: () => void;
}

export const useDownloadStore = create<DownloadState>((set) => ({
  activeDownloads: {},
  isModalOpen: false,
  isPopoverOpen: false,
  downloadingPlaylistIds: [],

  openModal: () => set({ isModalOpen: true }),
  closeModal: () => set({ isModalOpen: false }),
  toggleModal: () => set((state) => ({ isModalOpen: !state.isModalOpen })),

  openPopover: () => set({ isPopoverOpen: true }),
  closePopover: () => set({ isPopoverOpen: false }),
  togglePopover: () => set((state) => ({ isPopoverOpen: !state.isPopoverOpen, isModalOpen: false })),
  startPlaylistDownload: (playlistId) => set((state) => ({
    downloadingPlaylistIds: state.downloadingPlaylistIds.includes(playlistId)
      ? state.downloadingPlaylistIds
      : [...state.downloadingPlaylistIds, playlistId],
  })),
  finishPlaylistDownload: (playlistId) => set((state) => ({
    downloadingPlaylistIds: state.downloadingPlaylistIds.filter((id) => id !== playlistId),
  })),

  updateProgress: (progress) =>
    set((state) => {
      const activeDownloads = { ...state.activeDownloads };
      const existingKey = Object.keys(activeDownloads).find(
        (key) => progress.video_id && activeDownloads[key].video_id === progress.video_id
      );
      if (progress.status === 'already_downloaded' || progress.speed === 'Ya descargada') {
        if (existingKey) delete activeDownloads[existingKey];
        return { activeDownloads };
      }
      activeDownloads[progress.task_id] = progress;
      return { activeDownloads };
    }),

  clearAll: () => set({ activeDownloads: {} }),
  clearCompleted: () =>
    set((state) => {
      const filtered: Record<string, DownloadProgress> = {};
      for (const [id, item] of Object.entries(state.activeDownloads)) {
        if (item.status !== 'completed' && item.status !== 'already_downloaded') {
          filtered[id] = item;
        }
      }
      return { activeDownloads: filtered };
    }),
}));
