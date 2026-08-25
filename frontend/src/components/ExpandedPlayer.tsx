import React from 'react';
import { X, Music, Play, Pause, SkipBack, SkipForward, Volume2, ListMusic } from 'lucide-react';
import { usePlayerStore } from '../store/usePlayerStore';
import { getCoverArtUrl } from '../services/api';

export const ExpandedPlayer: React.FC = () => {
  const {
    currentTrack,
    isPlaying,
    isExpanded,
    toggleExpanded,
    togglePlay,
    nextTrack,
    prevTrack,
    queue,
    currentIndex,
    setQueueAndPlay,
  } = usePlayerStore();

  if (!isExpanded || !currentTrack) return null;

  const coverUrl = currentTrack.thumbnail_path
    ? getCoverArtUrl(currentTrack.id, currentTrack)
    : null;

  return (
    <div className="fixed inset-0 z-50 bg-dark-900/95 backdrop-blur-2xl flex flex-col p-4 md:p-8 overflow-y-auto pb-safe pt-safe touch-manipulation animate-in fade-in duration-300">
      {/* Mobile Swipe / Dismiss Handle Indicator */}
      <div className="w-12 h-1.5 bg-dark-600 rounded-full mx-auto mb-2 md:hidden" onClick={toggleExpanded} />

      {/* Top Header */}
      <div className="flex items-center justify-between mb-4">
        <div className="flex items-center gap-2 text-xs font-bold text-gray-400 uppercase tracking-widest">
          <ListMusic className="w-4 h-4 text-brand-green" />
          <span>Now Playing</span>
        </div>
        <button
          onClick={toggleExpanded}
          className="p-2.5 rounded-full bg-dark-800 text-gray-300 hover:text-white hover:bg-dark-700 transition-all active:scale-95"
        >
          <X className="w-6 h-6" />
        </button>
      </div>

      {/* Main Content Grid */}
      <div className="flex-1 flex flex-col lg:flex-row items-center justify-center gap-6 md:gap-12 max-w-6xl mx-auto w-full my-auto">
        {/* Left Artwork Card with glowing aura */}
        <div className="relative group flex-shrink-0 w-72 h-72 md:w-96 md:h-96">
          {coverUrl && (
            <img
              src={coverUrl}
              alt=""
              className="absolute inset-0 w-full h-full object-cover rounded-3xl blur-2xl opacity-40 scale-105 pointer-events-none"
            />
          )}
          <div className="relative w-full h-full rounded-3xl overflow-hidden bg-dark-800 border border-dark-600 shadow-2xl flex items-center justify-center">
            {coverUrl ? (
              <img src={coverUrl} alt={currentTrack.title} className="w-full h-full object-cover" />
            ) : (
              <Music className="w-24 h-24 text-brand-green opacity-40" />
            )}
          </div>
        </div>

        {/* Right Info & Queue */}
        <div className="flex-1 flex flex-col justify-center space-y-6 max-w-lg w-full">
          <div>
            <span className="inline-block px-3 py-1 rounded-full bg-brand-green/10 text-brand-green text-xs font-bold uppercase tracking-wider mb-3">
              {currentTrack.bitrate ? `${currentTrack.bitrate} kbps MP3` : 'Offline MP3'}
            </span>
            <h2 className="text-3xl md:text-4xl font-extrabold text-white leading-tight mb-2">
              {currentTrack.title}
            </h2>
            <p className="text-lg text-gray-400 font-medium">{currentTrack.artist}</p>
            {currentTrack.album && (
              <p className="text-sm text-gray-500 mt-1 font-mono">Album: {currentTrack.album}</p>
            )}
          </div>

          {/* Quick Playback controls */}
          <div className="flex items-center gap-6 py-4">
            <button onClick={prevTrack} className="p-3 text-gray-400 hover:text-white transition-colors">
              <SkipBack className="w-8 h-8 fill-current" />
            </button>
            <button
              onClick={togglePlay}
              className="w-16 h-16 rounded-full bg-brand-green text-black flex items-center justify-center hover:scale-105 active:scale-95 transition-transform shadow-glow-green"
            >
              {isPlaying ? (
                <Pause className="w-8 h-8 fill-current stroke-none" />
              ) : (
                <Play className="w-8 h-8 fill-current stroke-none translate-x-1" />
              )}
            </button>
            <button onClick={nextTrack} className="p-3 text-gray-400 hover:text-white transition-colors">
              <SkipForward className="w-8 h-8 fill-current" />
            </button>
          </div>

          {/* Queue List Preview */}
          <div className="border-t border-dark-700 pt-4">
            <h4 className="text-xs font-bold text-gray-400 uppercase tracking-wider mb-3">Up Next in Queue</h4>
            <div className="max-h-48 overflow-y-auto space-y-2 pr-2">
              {queue.map((track, idx) => (
                <div
                  key={`${track.id}_${idx}`}
                  onClick={() => setQueueAndPlay(queue, idx)}
                  className={`flex items-center justify-between p-2.5 rounded-xl cursor-pointer text-sm transition-all ${
                    idx === currentIndex
                      ? 'bg-brand-green/10 text-brand-green font-semibold border border-brand-green/20'
                      : 'text-gray-400 hover:bg-dark-800 hover:text-white'
                  }`}
                >
                  <div className="flex items-center gap-3 truncate">
                    <span className="text-xs font-mono text-gray-500 w-4">{idx + 1}</span>
                    <span className="truncate">{track.title}</span>
                  </div>
                  <span className="text-xs text-gray-500">{track.artist}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
