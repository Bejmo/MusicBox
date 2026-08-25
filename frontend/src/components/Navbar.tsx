import React, { useEffect, useState } from 'react';
import { Search, Download, Music2, CheckCircle2, AlertTriangle, RefreshCw } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';
import { api } from '../services/api';
import { FFmpegStatus } from '../types';

interface NavbarProps {
  searchQuery: string;
  setSearchQuery: (query: string) => void;
}

export const Navbar: React.FC<NavbarProps> = ({ searchQuery, setSearchQuery }) => {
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
    <header className="h-16 border-b border-dark-700 bg-dark-900/80 backdrop-blur-md px-6 flex items-center justify-between gap-4 sticky top-0 z-30">
      {/* Brand Logo */}
      <div className="flex items-center gap-3 w-64 flex-shrink-0">
        <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-brand-green to-brand-cyan flex items-center justify-center shadow-glow-green">
          <Music2 className="w-6 h-6 text-black stroke-[2.5]" />
        </div>
        <div>
          <h1 className="text-lg font-extrabold tracking-wider bg-gradient-to-r from-white via-gray-200 to-brand-green bg-clip-text text-transparent">
            MUSIC<span className="text-brand-green">BOX</span>
          </h1>
          <p className="text-[10px] text-gray-400 font-medium tracking-widest uppercase">YouTube Offline Engine</p>
        </div>
      </div>

      {/* Centered Search Input Container */}
      <div className="flex-1 max-w-lg mx-auto flex justify-center">
        <div className="relative w-full">
          <Search className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-400 pointer-events-none" />
          <input
            type="text"
            placeholder="Search tracks, artists, or albums..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-10 pr-4 py-2 bg-dark-800 border border-dark-600 rounded-full text-sm placeholder-gray-500 text-white focus:outline-none focus:border-brand-green transition-all"
          />
        </div>
      </div>

      {/* Action Controls & FFmpeg Status */}
      <div className="flex items-center justify-end gap-3 w-64 flex-shrink-0">
        {/* FFmpeg Status Pill */}
        {ffmpegStatus && (
          <div
            onClick={checkFFmpeg}
            className={`cursor-pointer px-3 py-1.5 rounded-full text-xs font-semibold flex items-center gap-1.5 border transition-all ${
              ffmpegStatus.ffmpeg_installed
                ? 'bg-emerald-500/10 border-emerald-500/30 text-emerald-400 hover:bg-emerald-500/20'
                : 'bg-amber-500/10 border-amber-500/30 text-amber-400 hover:bg-amber-500/20'
            }`}
            title={
              ffmpegStatus.ffmpeg_installed
                ? `FFmpeg Ready (${ffmpegStatus.ffmpeg_path})`
                : `FFmpeg Missing! Click to re-check.\nInstall: ${ffmpegStatus.install_instructions.windows}`
            }
          >
            {checking ? (
              <RefreshCw className="w-3.5 h-3.5 animate-spin" />
            ) : ffmpegStatus.ffmpeg_installed ? (
              <CheckCircle2 className="w-3.5 h-3.5" />
            ) : (
              <AlertTriangle className="w-3.5 h-3.5" />
            )}
            <span>{ffmpegStatus.ffmpeg_installed ? 'FFmpeg Ready' : 'FFmpeg Missing'}</span>
          </div>
        )}

        {/* Download Trigger Button */}
        <button
          onClick={openModal}
          className="relative px-4 py-2 bg-gradient-to-r from-brand-green to-emerald-600 hover:from-emerald-400 hover:to-brand-green text-black font-bold rounded-full text-sm flex items-center gap-2 transition-all shadow-glow-green hover:scale-105 active:scale-95"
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
