import React, { useEffect, useState } from 'react';
import { Search, Download, Music2, CheckCircle2, AlertTriangle, RefreshCw, Settings } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';
import { api } from '../services/api';
import { FFmpegStatus } from '../types';

interface NavbarProps {
  searchQuery: string;
  setSearchQuery: (query: string) => void;
  onOpenSettings: () => void;
}

export const Navbar: React.FC<NavbarProps> = ({ searchQuery, setSearchQuery, onOpenSettings }) => {
  const { openModal, activeDownloads } = useDownloadStore();
  const [ffmpegStatus, setFFmpegStatus] = useState<FFmpegStatus | null>(null);
  const [checking, setChecking] = useState(false);

  const checkFFmpeg = async () => {
    setChecking(true);
    try {
      const status = await api.checkFFmpeg();
      setFFmpegStatus(status);
    } catch (e) {
      console.error('Failed to check FFmpeg status:', e);
    } finally {
      setChecking(false);
    }
  };

  useEffect(() => {
    checkFFmpeg();
  }, []);

  const activeCount = Object.values(activeDownloads).filter(
    (d) => d.status !== 'completed' && d.status !== 'error'
  ).length;

  return (
    <header className="h-16 border-b border-dark-700 bg-dark-900/95 backdrop-blur-md px-4 md:px-6 flex items-center justify-between gap-3 sticky top-0 z-30 touch-manipulation">
      {/* Brand Logo */}
      <div className="flex items-center gap-2.5 md:w-64 flex-shrink-0">
        <div className="w-9 h-9 md:w-10 md:h-10 rounded-xl bg-gradient-to-tr from-brand-green to-brand-cyan flex items-center justify-center shadow-glow-green">
          <Music2 className="w-5 h-5 md:w-6 md:h-6 text-black stroke-[2.5]" />
        </div>
        <div>
          <h1 className="text-base md:text-lg font-extrabold tracking-wider bg-gradient-to-r from-white via-gray-200 to-brand-green bg-clip-text text-transparent leading-none">
            MUSIC<span className="text-brand-green">BOX</span>
          </h1>
          <p className="text-[9px] md:text-[10px] text-gray-400 font-medium tracking-widest uppercase hidden sm:block">YouTube Offline Engine</p>
        </div>
      </div>

      {/* Centered Search Input Container */}
      <div className="flex-1 max-w-lg mx-auto flex justify-center">
        <div className="relative w-full">
          <Search className="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-gray-400 pointer-events-none" />
          <input
            type="text"
            placeholder="Search tracks, artists..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-9 pr-3 py-1.5 md:py-2 bg-dark-800 border border-dark-600 rounded-full text-xs md:text-sm placeholder-gray-500 text-white focus:outline-none focus:border-brand-green transition-all"
          />
        </div>
      </div>

      {/* Action Controls & FFmpeg Status (Desktop + Mobile) */}
      <div className="flex items-center justify-end gap-2 md:gap-3 md:w-64 flex-shrink-0">
        {/* Settings Gear Button */}
        <button
          onClick={onOpenSettings}
          className="p-2 text-gray-400 hover:text-white hover:bg-dark-700 rounded-full transition-colors active:scale-95"
          title="Settings / Configuración"
        >
          <Settings className="w-5 h-5" />
        </button>

        {/* FFmpeg Status Pill */}
        {ffmpegStatus && (
          <div
            onClick={checkFFmpeg}
            className={`cursor-pointer px-2.5 py-1 md:px-3 md:py-1.5 rounded-full text-[11px] md:text-xs font-semibold flex items-center gap-1 border transition-all ${
              ffmpegStatus.ffmpeg_installed
                ? 'bg-emerald-500/10 border-emerald-500/30 text-emerald-400 hover:bg-emerald-500/20'
                : 'bg-amber-500/10 border-amber-500/30 text-amber-400 hover:bg-amber-500/20'
            }`}
            title={
              ffmpegStatus.ffmpeg_installed
                ? `FFmpeg Ready (${ffmpegStatus.ffmpeg_path})`
                : `FFmpeg Missing! Click to re-check.`
            }
          >
            {checking ? (
              <RefreshCw className="w-3.5 h-3.5 animate-spin" />
            ) : ffmpegStatus.ffmpeg_installed ? (
              <CheckCircle2 className="w-3.5 h-3.5" />
            ) : (
              <AlertTriangle className="w-3.5 h-3.5" />
            )}
            <span className="hidden sm:inline">{ffmpegStatus.ffmpeg_installed ? 'FFmpeg Ready' : 'FFmpeg Missing'}</span>
          </div>
        )}

        {/* Download Trigger Button (Desktop view) */}
        <button
          onClick={openModal}
          className="hidden md:flex relative px-4 py-2 bg-gradient-to-r from-brand-green to-emerald-600 hover:from-emerald-400 hover:to-brand-green text-black font-bold rounded-full text-sm items-center gap-2 transition-all shadow-glow-green hover:scale-105 active:scale-95"
        >
          <Download className="w-4 h-4 stroke-[2.5]" />
          <span>Download URL</span>

          {activeCount > 0 && (
            <span className="absolute -top-1 -right-1 w-5 h-5 bg-brand-rose text-white text-[11px] font-extrabold rounded-full flex items-center justify-center animate-bounce">
              {activeCount}
            </span>
          )}
        </button>
      </div>
    </header>
  );
};
