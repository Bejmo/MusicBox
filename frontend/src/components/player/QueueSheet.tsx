import React from 'react';
import { X, Trash2, ArrowUp, ArrowDown, Radio, Play, Music } from 'lucide-react';
import { usePlayerStore } from '../../store/usePlayerStore';
import { getCoverArtUrl } from '../../services/api';

interface QueueSheetProps {
  isOpen: boolean;
  onClose: () => void;
}

export const QueueSheet: React.FC<QueueSheetProps> = ({ isOpen, onClose }) => {
  const {
    queue,
    currentIndex,
    currentTrack,
    playingFrom,
    endlessRadioEnabled,
    toggleEndlessRadio,
    setQueueAndPlay,
    removeFromQueue,
    moveQueueItem,
    clearQueue,
  } = usePlayerStore();

  if (!isOpen) return null;

  return (
    <div
      className="fixed inset-0 z-[60] flex items-end md:items-center justify-center bg-black/70 backdrop-blur-sm animate-fade-in"
      onClick={onClose}
    >
      <div
        className="w-full md:max-w-lg max-h-[82vh] bg-dark-900 border-t md:border border-white/10 rounded-t-3xl md:rounded-2xl shadow-2xl flex flex-col overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Drag Handle (Mobile) */}
        <div className="flex justify-center pt-3 pb-1 md:hidden">
          <div className="w-10 h-1 rounded-full bg-white/20" />
        </div>

        {/* Header */}
        <div className="flex items-center justify-between px-5 py-3.5 border-b border-white/5">
          <div>
            <h3 className="text-base font-bold text-white">Cola de reproducción</h3>
            <p className="text-xs text-gray-400">
              Reproduciendo desde <span className="text-brand-green font-medium">{playingFrom}</span> · {queue.length} canciones
            </p>
          </div>
          <div className="flex items-center gap-2">
            {queue.length > 1 && (
              <button
                onClick={clearQueue}
                className="p-2 rounded-full text-gray-400 hover:text-red-400 hover:bg-white/5 transition-colors"
                title="Limpiar cola"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            )}
            <button
              onClick={onClose}
              className="p-2 rounded-full text-gray-400 hover:text-white hover:bg-white/5 transition-colors"
              title="Cerrar"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Endless Radio Toggle (Flow UX) */}
        <div className="flex items-center justify-between px-5 py-3 bg-dark-800/60 border-b border-white/5">
          <div className="flex items-center gap-2.5">
            <Radio className={`w-4 h-4 ${endlessRadioEnabled ? 'text-brand-green' : 'text-gray-500'}`} />
            <div>
              <p className="text-xs font-semibold text-white">Radio continua (Autoplay)</p>
              <p className="text-[11px] text-gray-400">Reproduce canciones aleatorias de tu biblioteca al terminar la cola</p>
            </div>
          </div>
          <button
            onClick={toggleEndlessRadio}
            className={`w-10 h-5 rounded-full transition-colors relative ${
              endlessRadioEnabled ? 'bg-brand-green' : 'bg-dark-600'
            }`}
            aria-label="Alternar radio continua"
          >
            <span
              className={`absolute top-0.5 w-4 h-4 rounded-full bg-white transition-transform ${
                endlessRadioEnabled ? 'left-5' : 'left-0.5'
              }`}
            />
          </button>
        </div>

        {/* Queue List */}
        <div className="flex-1 overflow-y-auto px-3 py-2 space-y-1">
          {queue.length === 0 ? (
            <div className="py-12 text-center text-gray-500">
              <Music className="w-10 h-10 mx-auto mb-2 opacity-40" />
              <p className="text-sm">La cola está vacía</p>
            </div>
          ) : (
            queue.map((track, idx) => {
              const isCurrent = idx === currentIndex && currentTrack?.id === track.id;
              const cover = getCoverArtUrl(track.id, track);
              return (
                <div
                  key={`${track.id}-${idx}`}
                  className={`flex items-center gap-3 p-2 rounded-xl transition-colors group ${
                    isCurrent
                      ? 'bg-brand-green/15 border border-brand-green/30'
                      : 'hover:bg-white/5 border border-transparent'
                  }`}
                >
                  <button
                    onClick={() => setQueueAndPlay(queue, idx)}
                    className="relative w-10 h-10 rounded-lg overflow-hidden bg-dark-700 shrink-0"
                  >
                    {cover ? (
                      <img src={cover} alt={track.title} className="w-full h-full object-cover" />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-gray-500">
                        <Music className="w-4 h-4" />
                      </div>
                    )}
                    {isCurrent && (
                      <div className="absolute inset-0 bg-black/50 flex items-center justify-center">
                        <Play className="w-4 h-4 text-brand-green fill-brand-green" />
                      </div>
                    )}
                  </button>

                  <button
                    onClick={() => setQueueAndPlay(queue, idx)}
                    className="flex-1 min-w-0 text-left"
                  >
                    <p className={`text-sm font-semibold truncate ${isCurrent ? 'text-brand-green' : 'text-white'}`}>
                      {track.title}
                    </p>
                    <p className="text-xs text-gray-400 truncate">{track.artist}</p>
                  </button>

                  {!isCurrent && (
                    <div className="flex items-center gap-1 opacity-80 md:opacity-0 md:group-hover:opacity-100 transition-opacity">
                      <button
                        onClick={() => moveQueueItem(idx, idx - 1)}
                        disabled={idx === 0}
                        className="p-1.5 rounded-lg text-gray-400 hover:text-white disabled:opacity-30"
                        title="Subir"
                      >
                        <ArrowUp className="w-3.5 h-3.5" />
                      </button>
                      <button
                        onClick={() => moveQueueItem(idx, idx + 1)}
                        disabled={idx === queue.length - 1}
                        className="p-1.5 rounded-lg text-gray-400 hover:text-white disabled:opacity-30"
                        title="Bajar"
                      >
                        <ArrowDown className="w-3.5 h-3.5" />
                      </button>
                      <button
                        onClick={() => removeFromQueue(idx)}
                        className="p-1.5 rounded-lg text-gray-400 hover:text-red-400"
                        title="Quitar de la cola"
                      >
                        <X className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};
