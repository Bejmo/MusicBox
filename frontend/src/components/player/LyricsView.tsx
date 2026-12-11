import React, { useState, useEffect, useMemo, useRef } from 'react';
import { Mic2, Minus, Plus, X, Clock, Loader2 } from 'lucide-react';
import { Track } from '../../types';
import { usePlayerStore } from '../../store/usePlayerStore';

interface LyricsViewProps {
  track: Track;
  onClose: () => void;
}

interface LrcLine {
  time: number;
  text: string;
}

const parseLrc = (lrc: string): LrcLine[] => {
  const lines: LrcLine[] = [];
  const regex = /\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)/;
  for (const raw of lrc.split('\n')) {
    const match = raw.match(regex);
    if (match) {
      const mins = parseInt(match[1], 10);
      const secs = parseInt(match[2], 10);
      const ms = parseInt(match[3].padEnd(3, '0'), 10);
      const text = match[4].trim();
      if (text) {
        lines.push({ time: mins * 60 + secs + ms / 1000, text });
      }
    }
  }
  return lines;
};

export const LyricsView: React.FC<LyricsViewProps> = ({ track, onClose }) => {
  const { currentTime, seekTo } = usePlayerStore();
  const [syncOffsetMs, setSyncOffsetMs] = useState(0);
  const [syncedLrc, setSyncedLrc] = useState<LrcLine[]>([]);
  const [plainLyrics, setPlainLyrics] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const activeLineRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    let cancelled = false;
    const fetchLyrics = async () => {
      setIsLoading(true);
      setError(null);
      setSyncedLrc([]);
      setPlainLyrics(null);

      try {
        const params = new URLSearchParams({
          track_name: track.title,
          artist_name: track.artist || '',
        });
        let res = await fetch(`https://lrclib.net/api/get?${params.toString()}`);
        let data = res.ok ? await res.json() : null;

        if (!data) {
          const searchParams = new URLSearchParams({
            q: `${track.artist || ''} ${track.title}`.trim(),
          });
          res = await fetch(`https://lrclib.net/api/search?${searchParams.toString()}`);
          if (res.ok) {
            const list = await res.json();
            if (Array.isArray(list) && list.length > 0) {
              data = list[0];
            }
          }
        }

        if (cancelled) return;

        if (data?.syncedLyrics) {
          setSyncedLrc(parseLrc(data.syncedLyrics));
        } else if (data?.plainLyrics) {
          setPlainLyrics(data.plainLyrics);
        } else {
          setError('No se encontraron letras para esta canción.');
        }
      } catch {
        if (!cancelled) {
          setError('No se pudieron cargar las letras.');
        }
      } finally {
        if (!cancelled) setIsLoading(false);
      }
    };

    fetchLyrics();
    return () => {
      cancelled = true;
    };
  }, [track.id, track.title, track.artist]);

  const activeIndex = useMemo(() => {
    if (syncedLrc.length === 0) return -1;
    const adjustedTime = currentTime + syncOffsetMs / 1000;
    let idx = -1;
    for (let i = 0; i < syncedLrc.length; i++) {
      if (syncedLrc[i].time <= adjustedTime) {
        idx = i;
      } else {
        break;
      }
    }
    return idx;
  }, [syncedLrc, currentTime, syncOffsetMs]);

  useEffect(() => {
    if (activeLineRef.current) {
      activeLineRef.current.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
  }, [activeIndex]);

  return (
    <div className="flex flex-col h-full w-full bg-dark-900/95 backdrop-blur-xl rounded-3xl border border-white/10 overflow-hidden">
      {/* Header */}
      <div className="flex items-center justify-between px-5 py-3.5 border-b border-white/5">
        <div className="flex items-center gap-2.5 min-w-0">
          <Mic2 className="w-4 h-4 text-brand-green shrink-0" />
          <div className="min-w-0">
            <h4 className="text-sm font-bold text-white truncate">{track.title}</h4>
            <p className="text-xs text-gray-400 truncate">{track.artist}</p>
          </div>
        </div>
        <button
          onClick={onClose}
          className="p-2 rounded-full text-gray-400 hover:text-white hover:bg-white/5 transition-colors"
          title="Cerrar letras"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      {/* Sync Offset Controls */}
      {syncedLrc.length > 0 && (
        <div className="flex items-center justify-between px-5 py-2 bg-dark-800/50 border-b border-white/5 text-xs">
          <span className="flex items-center gap-1.5 text-gray-400">
            <Clock className="w-3.5 h-3.5" />
            Sincronización
          </span>
          <div className="flex items-center gap-2">
            <button
              onClick={() => setSyncOffsetMs((prev) => prev - 250)}
              className="p-1 rounded bg-dark-700 hover:bg-dark-600 text-gray-300"
              title="-250ms"
            >
              <Minus className="w-3 h-3" />
            </button>
            <span className="font-mono text-gray-200 w-16 text-center">
              {syncOffsetMs > 0 ? `+${syncOffsetMs}` : syncOffsetMs}ms
            </span>
            <button
              onClick={() => setSyncOffsetMs((prev) => prev + 250)}
              className="p-1 rounded bg-dark-700 hover:bg-dark-600 text-gray-300"
              title="+250ms"
            >
              <Plus className="w-3 h-3" />
            </button>
          </div>
        </div>
      )}

      {/* Lyrics Body */}
      <div className="flex-1 overflow-y-auto px-6 py-6">
        {isLoading ? (
          <div className="h-full flex flex-col items-center justify-center text-gray-400 gap-2">
            <Loader2 className="w-6 h-6 animate-spin text-brand-green" />
            <span className="text-xs">Buscando letras...</span>
          </div>
        ) : error ? (
          <div className="h-full flex flex-col items-center justify-center text-center text-gray-400">
            <Mic2 className="w-8 h-8 mb-2 opacity-40" />
            <p className="text-sm">{error}</p>
          </div>
        ) : syncedLrc.length > 0 ? (
          <div className="space-y-4 text-center py-4">
            {syncedLrc.map((line, i) => {
              const isActive = i === activeIndex;
              return (
                <button
                  key={`${line.time}-${i}`}
                  ref={isActive ? activeLineRef : null}
                  onClick={() => seekTo(Math.max(0, line.time - syncOffsetMs / 1000))}
                  className={`block w-full text-center transition-all duration-300 leading-relaxed ${
                    isActive
                      ? 'text-white font-extrabold text-lg scale-105'
                      : 'text-gray-500 hover:text-gray-300 text-sm'
                  }`}
                >
                  {line.text}
                </button>
              );
            })}
          </div>
        ) : (
          <pre className="whitespace-pre-wrap font-sans text-sm text-gray-300 text-center leading-relaxed">
            {plainLyrics}
          </pre>
        )}
      </div>
    </div>
  );
};
