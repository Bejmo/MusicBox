import { create } from 'zustand';
import { DownloadProgress } from '../types';

interface DownloadState {
  activeDownloads: Record<string, DownloadProgress>;
  isModalOpen: boolean;
  
  openModal: () => void;
  closeModal: () => void;
  toggleModal: () => void;
  updateProgress: (progress: DownloadProgress) => void;
  clearCompleted: () => void;
}

export const useDownloadStore = create<DownloadState>((set) => ({
  activeDownloads: {},
  isModalOpen: false,

  openModal: () => set({ isModalOpen: true }),
  closeModal: () => set({ isModalOpen: false }),
  toggleModal: () => set((state) => ({ isModalOpen: !state.isModalOpen })),

  updateProgress: (progress) =>
    set((state) => ({
      activeDownloads: {
        ...state.activeDownloads,
        [progress.task_id]: progress,
      },
    })),

  clearCompleted: () =>
    set((state) => {
      const filtered: Record<string, DownloadProgress> = {};
      for (const [key, val] of Object.entries(state.activeDownloads)) {
        if (val.status !== 'completed' && val.status !== 'error') {
          filtered[key] = val;
        }
      }
      return { activeDownloads: filtered };
    }),
}));
