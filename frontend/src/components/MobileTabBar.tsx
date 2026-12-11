import React from 'react';
import { Library, Disc3, Search, Download, Settings } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';

export type MobileTab = 'library' | 'playlists' | 'search' | 'settings';

interface MobileTabBarProps {
  activeTab: MobileTab;
  setActiveTab: (tab: MobileTab) => void;
  playlistCount: number;
  trackCount: number;
  onOpenSettings: () => void;
}

export const MobileTabBar: React.FC<MobileTabBarProps> = ({
  activeTab,
  setActiveTab,
  playlistCount,
  trackCount,
  onOpenSettings,
}) => {
  const { openModal, activeDownloads } = useDownloadStore();

  const activeCount = Object.values(activeDownloads).filter(
    (d) => d.status !== 'completed' && d.status !== 'error'
  ).length;

  return (
    <nav className="md:hidden fixed bottom-0 left-0 right-0 z-40 bg-dark-900/95 backdrop-blur-xl border-t border-dark-700 pb-safe pt-2 px-2 flex items-center justify-around text-gray-400 touch-manipulation">
      {/* Library Tab */}
      <button
        onClick={() => setActiveTab('library')}
        className={`flex flex-col items-center gap-1 py-1 px-2.5 rounded-xl relative transition-all ${
          activeTab === 'library'
            ? 'text-brand-green font-bold scale-105'
            : 'hover:text-white'
        }`}
      >
        <Library className="w-5 h-5" />
        <span className="text-[10px] tracking-wide">Library</span>
        {trackCount > 0 && (
          <span className="absolute top-0 right-1 min-w-4 h-4 px-1 bg-dark-700 text-gray-300 text-[9px] font-mono rounded-full flex items-center justify-center border border-dark-600">
            {trackCount}
          </span>
        )}
      </button>

      {/* Playlists Tab */}
      <button
        onClick={() => setActiveTab('playlists')}
        className={`flex flex-col items-center gap-1 py-1 px-2.5 rounded-xl relative transition-all ${
          activeTab === 'playlists'
            ? 'text-brand-green font-bold scale-105'
            : 'hover:text-white'
        }`}
      >
        <Disc3 className="w-5 h-5" />
        <span className="text-[10px] tracking-wide">Playlists</span>
        {playlistCount > 0 && (
          <span className="absolute top-0 right-1 w-4 h-4 bg-dark-700 text-gray-300 text-[9px] font-mono rounded-full flex items-center justify-center border border-dark-600">
            {playlistCount}
          </span>
        )}
      </button>

      {/* Download Action (Middle Highlighted) */}
      <button
        onClick={openModal}
        className="flex flex-col items-center justify-center relative -top-3 w-12 h-12 bg-gradient-to-tr from-brand-green to-emerald-400 text-black font-extrabold rounded-full shadow-glow-green active:scale-95 transition-transform"
      >
        <Download className="w-6 h-6 stroke-[2.5]" />
        {activeCount > 0 && (
          <span className="absolute -top-1 -right-1 w-5 h-5 bg-brand-rose text-white text-[10px] font-black rounded-full flex items-center justify-center animate-bounce border-2 border-dark-900">
            {activeCount}
          </span>
        )}
      </button>

      {/* Search Tab */}
      <button
        onClick={() => setActiveTab('search')}
        className={`flex flex-col items-center gap-1 py-1 px-2.5 rounded-xl transition-all ${
          activeTab === 'search'
            ? 'text-brand-green font-bold scale-105'
            : 'hover:text-white'
        }`}
      >
        <Search className="w-5 h-5" />
        <span className="text-[10px] tracking-wide">Search</span>
      </button>

      {/* Settings Tab */}
      <button
        onClick={onOpenSettings}
        className={`flex flex-col items-center gap-1 py-1 px-2.5 rounded-xl transition-all ${
          activeTab === 'settings'
            ? 'text-brand-green font-bold scale-105'
            : 'hover:text-white'
        }`}
      >
        <Settings className="w-5 h-5" />
        <span className="text-[10px] tracking-wide">Ajustes</span>
      </button>
    </nav>
  );
};
