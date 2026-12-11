import React, { useState, useRef } from 'react';
import {
  Play,
  Pause,
  SkipBack,
  SkipForward,
  Shuffle,
  Repeat,
  Repeat1,
  ChevronDown,
  Music,
  Heart,
  Mic2,
  ListMusic,
  Radio,
  Moon,
  Volume2,
  VolumeX,
} from 'lucide-react';
import { usePlayerStore } from '../store/usePlayerStore';
import { getCoverArtUrl } from '../services/api';
import { QueueSheet } from './player/QueueSheet';
import { LyricsView } from './player/LyricsView';
import { SleepTimerModal } from './player/SleepTimerModal';

const formatTime = (seconds: number): string => {
  if (!seconds || isNaN(seconds)) return '0:00';
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins}:${secs < 10 ? '0' : ''}${secs}`;
};

export const ExpandedPlayer: React.FC = () => {
  const {
    currentTrack,
    isPlaying,
    currentTime,
    duration,
    isShuffle,
    repeatMode,
    isExpanded,
    volume,
    isMuted,
    playingFrom,
    likedTrackIds,
    endlessRadioEnabled,
    playbackSpeed,
    sleepTimerEndTime,
    togglePlay,
    nextTrack,
    prevTrack,
    seekTo,
    toggleShuffle,
    cycleRepeatMode,
    toggleExpanded,
    setVolume,
    toggleMute,
    toggleLikeTrack,
    toggleEndlessRadio,
  } = usePlayerStore();

  const [showLyrics, setShowLyrics] = useState(false);
  const [showQueue, setShowQueue] = useState(false);
  const [showSleepTimer, setShowSleepTimer] = useState(false);

  const touchStartY = useRef<number | null>(null);
  const touchEndY = useRef<number | null>(null);

  if (!isExpanded || !currentTrack) return null;

  const coverUrl = getCoverArtUrl(currentTrack.id, currentTrack);
  const isLiked = likedTrackIds.includes(currentTrack.id);
  const progressPercent = duration ? (currentTime / duration) * 100 : 0;

  const handleTouchStart = (e: React.TouchEvent) => {
    touchStartY.current = e.targetTouches[0].clientY;
    touchEndY.current = null;
  };

  const handleTouchMove = (e: React.TouchEvent) => {
    touchEndY.current = e.targetTouches[0].clientY;
  };

  const handleTouchEnd = () => {
    if (touchStartY.current !== null && touchEndY.current !== null) {
      if (touchEndY.current - touchStartY.current > 80) {
        toggleExpanded();
      }
    }
    touchStartY.current = null;
    touchEndY.current = null;
  };

  const handleSeek = (e: React.ChangeEvent<HTMLInputElement>) => {
    seekTo(parseFloat(e.target.value));
  };

  return (
    <>
      <div
        className="fixed inset-0 z-50 bg-dark-900 flex flex-col justify-between overflow-hidden select-none pt-safe pb-safe"
        onTouchStart={handleTouchStart}
        onTouchMove={handleTouchMove}
        onTouchEnd={handleTouchEnd}
      >
        {/* Dynamic Ambient Backdrop */}
        {coverUrl && (
          <div
            className="absolute inset-0 bg-cover bg-center opacity-20 blur-3xl scale-125 pointer-events-none transition-all duration-700"
            style={{ backgroundImage: `url(${coverUrl})` }}
          />
        )}
        <div className="absolute inset-0 bg-gradient-to-b from-dark-900/60 via-dark-900/80 to-dark-900 pointer-events-none" />

        {/* Top Bar (Flow UX) */}
        <header className="relative z-10 flex items-center justify-between px-5 py-3 max-w-2xl w-full mx-auto">
          <button
            onClick={toggleExpanded}
            className="p-2 -ml-2 rounded-full text-gray-300 hover:text-white hover:bg-white/10 transition-colors"
            title="Minimizar"
          >
            <ChevronDown className="w-6 h-6" />
          </button>

          <div className="text-center min-w-0 px-2">
            <p className="text-[10px] uppercase tracking-widest text-gray-400 font-semibold">
              Reproduciendo desde
            </p>
            <p className="text-xs font-bold text-white truncate">{playingFrom}</p>
          </div>

          <button
            onClick={() => setShowSleepTimer(true)}
            className={`p-2 -mr-2 rounded-full transition-colors relative ${
              sleepTimerEndTime || playbackSpeed !== 1
                ? 'text-brand-green bg-brand-green/10'
                : 'text-gray-300 hover:text-white hover:bg-white/10'
            }`}
            title="Velocidad y temporizador"
          >
            <Moon className="w-5 h-5" />
          </button>
        </header>

        {/* Center: Artwork or Lyrics */}
        <main className="relative z-10 flex-1 flex flex-col items-center justify-center px-6 py-2 max-w-lg w-full mx-auto min-h-0">
          {showLyrics ? (
            <div className="w-full h-full max-h-[420px]">
              <LyricsView track={currentTrack} onClose={() => setShowLyrics(false)} />
            </div>
          ) : (
            <div className="w-full aspect-square max-w-[320px] md:max-w-[360px] rounded-3xl overflow-hidden shadow-2xl border border-white/10 bg-dark-800 relative group">
              {coverUrl ? (
                <img
                  src={coverUrl}
                  alt={currentTrack.title}
                  className={`w-full h-full object-cover transition-transform duration-500 ${
                    isPlaying ? 'scale-100' : 'scale-95 opacity-90'
                  }`}
                />
              ) : (
                <div className="w-full h-full flex items-center justify-center text-gray-600">
                  <Music className="w-20 h-20" />
                </div>
              )}
            </div>
          )}
        </main>

        {/* Bottom: Track Info, Progress, Transport, Action Row */}
        <footer className="relative z-10 px-6 pb-6 pt-2 max-w-lg w-full mx-auto space-y-5">
          {/* Track Info & Like */}
          <div className="flex items-center justify-between gap-4">
            <div className="min-w-0 flex-1">
              <h2 className="text-xl md:text-2xl font-extrabold text-white truncate">
                {currentTrack.title}
              </h2>
              <p className="text-sm text-gray-400 truncate mt-0.5">{currentTrack.artist}</p>
            </div>
            <button
              onClick={() => toggleLikeTrack(currentTrack.id)}
              className={`p-2.5 rounded-full transition-all ${
                isLiked
                  ? 'text-brand-green bg-brand-green/15 scale-105'
                  : 'text-gray-400 hover:text-white hover:bg-white/5'
              }`}
              title={isLiked ? 'Quitar de favoritos' : 'Me gusta'}
            >
              <Heart className={`w-6 h-6 ${isLiked ? 'fill-brand-green' : ''}`} />
            </button>
          </div>

          {/* Progress Slider */}
          <div className="space-y-1.5">
            <input
              type="range"
              min={0}
              max={duration || 100}
              value={currentTime}
              onChange={handleSeek}
              className="w-full h-1.5 rounded-lg appearance-none cursor-pointer"
              style={{
                background: `linear-gradient(to right, #10b981 ${progressPercent}%, rgba(255,255,255,0.15) ${progressPercent}%)`,
              }}
            />
            <div className="flex justify-between text-[11px] font-mono text-gray-400">
              <span>{formatTime(currentTime)}</span>
              <span>{formatTime(duration)}</span>
            </div>
          </div>

          {/* Transport Controls */}
          <div className="flex items-center justify-between">
            <button
              onClick={toggleShuffle}
              className={`p-2 rounded-full transition-colors ${
                isShuffle ? 'text-brand-green' : 'text-gray-400 hover:text-white'
              }`}
              title="Aleatorio"
            >
              <Shuffle className="w-5 h-5" />
            </button>

            <button
              onClick={prevTrack}
              className="p-2.5 rounded-full text-white hover:bg-white/10 transition-colors"
              title="Anterior"
            >
              <SkipBack className="w-7 h-7 fill-white" />
            </button>

            <button
              onClick={togglePlay}
              className="w-16 h-16 rounded-full bg-brand-green text-black flex items-center justify-center shadow-lg shadow-brand-green/25 hover:scale-105 active:scale-95 transition-transform"
              title={isPlaying ? 'Pausar' : 'Reproducir'}
            >
              {isPlaying ? (
                <Pause className="w-8 h-8 fill-black" />
              ) : (
                <Play className="w-8 h-8 fill-black ml-1" />
              )}
            </button>

            <button
              onClick={nextTrack}
              className="p-2.5 rounded-full text-white hover:bg-white/10 transition-colors"
              title="Siguiente"
            >
              <SkipForward className="w-7 h-7 fill-white" />
            </button>

            <button
              onClick={cycleRepeatMode}
              className={`p-2 rounded-full transition-colors ${
                repeatMode !== 'off' ? 'text-brand-green' : 'text-gray-400 hover:text-white'
              }`}
              title="Repetir"
            >
              {repeatMode === 'one' ? (
                <Repeat1 className="w-5 h-5" />
              ) : (
                <Repeat className="w-5 h-5" />
              )}
            </button>
          </div>

          {/* Flow Action Row: Lyrics, Queue, Endless Radio, Volume (Desktop) */}
          <div className="flex items-center justify-between pt-2 border-t border-white/5">
            <button
              onClick={() => setShowLyrics((v) => !v)}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold transition-colors ${
                showLyrics
                  ? 'bg-brand-green/20 text-brand-green'
                  : 'text-gray-400 hover:text-white hover:bg-white/5'
              }`}
            >
              <Mic2 className="w-4 h-4" />
              <span>Letras</span>
            </button>

            <button
              onClick={toggleEndlessRadio}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold transition-colors ${
                endlessRadioEnabled
                  ? 'bg-brand-green/20 text-brand-green'
                  : 'text-gray-400 hover:text-white hover:bg-white/5'
              }`}
              title="Radio continua"
            >
              <Radio className="w-4 h-4" />
              <span>Radio</span>
            </button>

            <button
              onClick={() => setShowQueue(true)}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold text-gray-400 hover:text-white hover:bg-white/5 transition-colors"
            >
              <ListMusic className="w-4 h-4" />
              <span>Cola</span>
            </button>

            {/* Desktop Volume */}
            <div className="hidden md:flex items-center gap-2">
              <button onClick={toggleMute} className="text-gray-400 hover:text-white">
                {isMuted || volume === 0 ? (
                  <VolumeX className="w-4 h-4" />
                ) : (
                  <Volume2 className="w-4 h-4" />
                )}
              </button>
              <input
                type="range"
                min={0}
                max={1}
                step={0.01}
                value={isMuted ? 0 : volume}
                onChange={(e) => setVolume(parseFloat(e.target.value))}
                className="w-16 h-1"
              />
            </div>
          </div>
        </footer>
      </div>

      <QueueSheet isOpen={showQueue} onClose={() => setShowQueue(false)} />
      <SleepTimerModal isOpen={showSleepTimer} onClose={() => setShowSleepTimer(false)} />
    </>
  );
};
