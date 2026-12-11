import React, { useEffect, useRef } from 'react';
import {
  Play,
  Pause,
  SkipBack,
  SkipForward,
  RotateCcw,
  RotateCw,
  Volume2,
  VolumeX,
  Shuffle,
  Repeat,
  Repeat1,
  Maximize2,
  Music,
} from 'lucide-react';
import { usePlayerStore } from '../store/usePlayerStore';
import { getAudioStreamUrl, getCoverArtUrl } from '../services/api';

const formatTime = (seconds: number): string => {
  if (!seconds || isNaN(seconds)) return '0:00';
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins}:${secs < 10 ? '0' : ''}${secs}`;
};

export const Player: React.FC = () => {
  const audioRef = useRef<HTMLAudioElement | null>(null);

  const {
    currentTrack,
    isPlaying,
    currentTime,
    duration,
    seekTarget,
    consumeSeek,
    volume,
    isMuted,
    isShuffle,
    repeatMode,
    playbackSpeed,
    sleepTimerEndTime,
    setSleepTimer,
    pause,
    togglePlay,
    nextTrack,
    prevTrack,
    seekTo,
    seekBy,
    setCurrentTime,
    setDuration,
    setVolume,
    toggleMute,
    toggleShuffle,
    cycleRepeatMode,
    toggleExpanded,
  } = usePlayerStore();

  // Sync seekTarget to audioRef.current.currentTime
  useEffect(() => {
    if (seekTarget !== null && audioRef.current) {
      audioRef.current.currentTime = seekTarget;
      consumeSeek();
    }
  }, [seekTarget, consumeSeek]);

  // Sync audio source when currentTrack changes
  useEffect(() => {
    if (!audioRef.current || !currentTrack) return;
    let isCancelled = false;
    const loadStream = async () => {
      const streamUrl = await getAudioStreamUrl(currentTrack.id);
      if (isCancelled || !audioRef.current) return;
      if (audioRef.current.src !== streamUrl) {
        audioRef.current.src = streamUrl;
        audioRef.current.load();
        if (isPlaying) {
          audioRef.current.play().catch((err) => console.error('Audio play error:', err));
        }
      }
    };
    loadStream();
    return () => {
      isCancelled = true;
    };
  }, [currentTrack]);

  // Sync play/pause state
  useEffect(() => {
    if (!audioRef.current) return;
    if (isPlaying) {
      audioRef.current.play().catch((err) => console.error('Audio play error:', err));
    } else {
      audioRef.current.pause();
    }
  }, [isPlaying]);

  // Sync volume state
  useEffect(() => {
    if (!audioRef.current) return;
    audioRef.current.volume = isMuted ? 0 : volume;
  }, [volume, isMuted]);

  // Sync playback speed
  useEffect(() => {
    if (!audioRef.current) return;
    audioRef.current.playbackRate = playbackSpeed;
  }, [playbackSpeed, currentTrack]);

  // Sleep timer check
  useEffect(() => {
    if (!sleepTimerEndTime) return;
    const remaining = sleepTimerEndTime - Date.now();
    if (remaining <= 0) {
      pause();
      setSleepTimer(null);
      return;
    }
    const timer = setTimeout(() => {
      pause();
      setSleepTimer(null);
    }, remaining);
    return () => clearTimeout(timer);
  }, [sleepTimerEndTime, pause, setSleepTimer]);

  const handleTimeUpdate = () => {
    if (audioRef.current) {
      setCurrentTime(audioRef.current.currentTime);
    }
  };

  const handleLoadedMetadata = () => {
    if (audioRef.current) {
      setDuration(audioRef.current.duration);
    }
  };

  const handleSeek = (e: React.ChangeEvent<HTMLInputElement>) => {
    const time = parseFloat(e.target.value);
    if (audioRef.current) {
      audioRef.current.currentTime = time;
    }
    seekTo(time);
  };

  const handleSeekBy = (seconds: number) => {
    if (audioRef.current) {
      const newTime = Math.max(0, Math.min(duration || 0, audioRef.current.currentTime + seconds));
      audioRef.current.currentTime = newTime;
      seekTo(newTime);
    } else {
      seekBy(seconds);
    }
  };

  const handleEnded = () => {
    if (repeatMode === 'one') {
      if (audioRef.current) {
        audioRef.current.currentTime = 0;
        audioRef.current.play().catch((err) => console.error('Audio play error:', err));
      }
      setCurrentTime(0);
    } else {
      nextTrack();
    }
  };

  if (!currentTrack) {
    return (
      <div className="h-[5rem] border-t border-dark-700 bg-dark-900 px-6 flex items-center justify-between text-gray-500 text-xs font-medium">
        <span>No track playing. Select a song from your library to start listening.</span>
      </div>
    );
  }

  const coverUrl = currentTrack.thumbnail_path
    ? getCoverArtUrl(currentTrack.id, currentTrack)
    : null;

  // Calculate percentages for Brand Green slider backgrounds
  const progressPct = duration > 0 ? (currentTime / duration) * 100 : 0;
  const volPct = (isMuted ? 0 : volume) * 100;

  return (
    <footer className="h-16 md:h-[5rem] border-t border-dark-700 bg-dark-900/95 backdrop-blur-xl px-4 md:px-6 flex items-center justify-between gap-3 md:gap-6 relative z-30 touch-manipulation mb-[4rem] md:mb-0">
      <audio
        ref={audioRef}
        onTimeUpdate={handleTimeUpdate}
        onLoadedMetadata={handleLoadedMetadata}
        onEnded={handleEnded}
      />

      {/* Top Thin Progress Line for Mobile View */}
      <div className="absolute top-0 left-0 right-0 h-1 bg-dark-800 md:hidden overflow-hidden">
        <div
          className="h-full bg-brand-green transition-all duration-200"
          style={{ width: `${progressPct}%` }}
        />
      </div>

      {/* Track info (Left on desktop & mobile) */}
      <div className="flex items-center gap-2.5 md:gap-3 flex-1 md:w-1/4 md:min-w-[180px] min-w-0" onClick={toggleExpanded}>
        <div className="relative group w-10 h-10 md:w-12 md:h-12 rounded-lg bg-dark-800 overflow-hidden flex-shrink-0 cursor-pointer border border-dark-700 shadow-md">
          {coverUrl ? (
            <img
              src={coverUrl}
              alt={currentTrack.title}
              className="w-full h-full object-cover group-hover:scale-110 transition-transform duration-300"
            />
          ) : (
            <div className="w-full h-full flex items-center justify-center bg-dark-800 text-brand-green">
              <Music className="w-5 h-5 md:w-6 md:h-6" />
            </div>
          )}
          <div className="absolute inset-0 bg-black/40 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity">
            <Maximize2 className="w-4 h-4 text-white" />
          </div>
        </div>

        <div className="min-w-0 flex-1 cursor-pointer">
          <h4 className="text-xs md:text-sm font-semibold text-white truncate hover:underline">
            {currentTrack.title}
          </h4>
          <p className="text-[11px] md:text-xs text-gray-400 truncate">{currentTrack.artist}</p>
        </div>
      </div>

      {/* Center Controls (Desktop: full scrub bar; Mobile: play/pause & next) */}
      <div className="hidden md:flex flex-1 max-w-xl flex-col items-center gap-1.5">
        {/* Desktop Buttons */}
        <div className="flex items-center gap-3">
          <button
            onClick={toggleShuffle}
            className={`p-1.5 rounded-full transition-all ${
              isShuffle ? 'text-brand-green bg-brand-green/10' : 'text-gray-400 hover:text-white'
            }`}
            title="Shuffle"
          >
            <Shuffle className="w-4 h-4" />
          </button>

          <button
            onClick={prevTrack}
            className="text-gray-300 hover:text-white transition-colors"
            title="Previous Track"
          >
            <SkipBack className="w-5 h-5 fill-current" />
          </button>

          <button
            onClick={togglePlay}
            className="w-9 h-9 rounded-full bg-white text-black flex items-center justify-center hover:scale-105 active:scale-95 transition-transform shadow-glow-green"
            title={isPlaying ? 'Pause' : 'Play'}
          >
            {isPlaying ? (
              <Pause className="w-5 h-5 fill-current stroke-none" />
            ) : (
              <Play className="w-5 h-5 fill-current stroke-none translate-x-0.5" />
            )}
          </button>

          <button
            onClick={nextTrack}
            className="text-gray-300 hover:text-white transition-colors"
            title="Next Track"
          >
            <SkipForward className="w-5 h-5 fill-current" />
          </button>

          <button
            onClick={cycleRepeatMode}
            className={`p-1.5 rounded-full transition-all ${
              repeatMode !== 'off' ? 'text-brand-green bg-brand-green/10' : 'text-gray-400 hover:text-white'
            }`}
            title={`Repeat: ${repeatMode}`}
          >
            {repeatMode === 'one' ? <Repeat1 className="w-4 h-4" /> : <Repeat className="w-4 h-4" />}
          </button>
        </div>

        {/* Brand Green filled scrub progress bar */}
        <div className="w-full flex items-center gap-3 text-[11px] font-mono text-gray-400">
          <span>{formatTime(currentTime)}</span>
          <input
            type="range"
            min="0"
            max={duration || 100}
            value={currentTime}
            onChange={handleSeek}
            className="flex-1 h-1.5 rounded-lg appearance-none cursor-pointer outline-none"
            style={{
              background: `linear-gradient(to right, #1db954 ${progressPct}%, #262630 ${progressPct}%)`
            }}
          />
          <span>{formatTime(duration)}</span>
        </div>
      </div>

      {/* Mobile Mini Player Actions (Previous, Play/Pause & Next) */}
      <div className="flex md:hidden items-center gap-1.5 flex-shrink-0">
        <button
          onClick={prevTrack}
          className="p-2 text-gray-300 hover:text-white transition-colors active:scale-95"
          title="Previous Track"
        >
          <SkipBack className="w-5 h-5 fill-current" />
        </button>

        <button
          onClick={togglePlay}
          className="w-10 h-10 rounded-full bg-white text-black flex items-center justify-center active:scale-95 transition-transform shadow-glow-green"
          title={isPlaying ? 'Pause' : 'Play'}
        >
          {isPlaying ? (
            <Pause className="w-5 h-5 fill-current stroke-none" />
          ) : (
            <Play className="w-5 h-5 fill-current stroke-none translate-x-0.5" />
          )}
        </button>

        <button
          onClick={nextTrack}
          className="p-2 text-gray-300 hover:text-white transition-colors active:scale-95"
          title="Next Track"
        >
          <SkipForward className="w-5 h-5 fill-current" />
        </button>
      </div>

      {/* Right Volume & Expand (Desktop view) */}
      <div className="hidden md:flex items-center justify-end gap-3 w-1/4 min-w-[150px]">
        <button onClick={toggleMute} className="text-gray-400 hover:text-white transition-colors">
          {isMuted || volume === 0 ? (
            <VolumeX className="w-5 h-5 text-brand-rose" />
          ) : (
            <Volume2 className="w-5 h-5" />
          )}
        </button>

        <input
          type="range"
          min="0"
          max="1"
          step="0.01"
          value={isMuted ? 0 : volume}
          onChange={(e) => setVolume(parseFloat(e.target.value))}
          className="w-20 h-1.5 rounded-lg appearance-none cursor-pointer outline-none"
          style={{
            background: `linear-gradient(to right, #1db954 ${volPct}%, #262630 ${volPct}%)`
          }}
        />

        <button
          onClick={toggleExpanded}
          className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-dark-800 transition-all"
          title="Full Screen Player"
        >
          <Maximize2 className="w-4 h-4" />
        </button>
      </div>
    </footer>
  );
};
