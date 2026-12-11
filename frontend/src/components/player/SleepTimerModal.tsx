import React from 'react';
import { X, Moon, Gauge } from 'lucide-react';
import { usePlayerStore } from '../../store/usePlayerStore';

interface SleepTimerModalProps {
  isOpen: boolean;
  onClose: () => void;
}

const TIMER_OPTIONS = [
  { label: 'Desactivado', minutes: null },
  { label: '15 min', minutes: 15 },
  { label: '30 min', minutes: 30 },
  { label: '45 min', minutes: 45 },
  { label: '60 min', minutes: 60 },
];

const SPEED_OPTIONS = [0.5, 0.75, 1, 1.25, 1.5, 2];

export const SleepTimerModal: React.FC<SleepTimerModalProps> = ({ isOpen, onClose }) => {
  const { sleepTimerEndTime, setSleepTimer, playbackSpeed, setPlaybackSpeed } = usePlayerStore();

  if (!isOpen) return null;

  const remainingMinutes = sleepTimerEndTime
    ? Math.max(0, Math.ceil((sleepTimerEndTime - Date.now()) / 60000))
    : null;

  return (
    <div
      className="fixed inset-0 z-[60] flex items-end md:items-center justify-center bg-black/70 backdrop-blur-sm"
      onClick={onClose}
    >
      <div
        className="w-full md:max-w-sm bg-dark-900 border-t md:border border-white/10 rounded-t-3xl md:rounded-2xl shadow-2xl p-5 space-y-5"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between">
          <h3 className="text-base font-bold text-white">Ajustes de reproducción</h3>
          <button
            onClick={onClose}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-white/5"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Playback Speed */}
        <div className="space-y-2.5">
          <div className="flex items-center gap-2 text-xs font-semibold text-gray-300 uppercase tracking-wider">
            <Gauge className="w-4 h-4 text-brand-green" />
            <span>Velocidad ({playbackSpeed}x)</span>
          </div>
          <div className="grid grid-cols-6 gap-1.5">
            {SPEED_OPTIONS.map((speed) => (
              <button
                key={speed}
                onClick={() => setPlaybackSpeed(speed)}
                className={`py-2 rounded-xl text-xs font-bold transition-colors ${
                  playbackSpeed === speed
                    ? 'bg-brand-green text-black'
                    : 'bg-dark-800 text-gray-300 hover:bg-dark-700'
                }`}
              >
                {speed}x
              </button>
            ))}
          </div>
        </div>

        {/* Sleep Timer */}
        <div className="space-y-2.5">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2 text-xs font-semibold text-gray-300 uppercase tracking-wider">
              <Moon className="w-4 h-4 text-brand-green" />
              <span>Temporizador</span>
            </div>
            {remainingMinutes !== null && (
              <span className="text-xs font-mono text-brand-green">
                {remainingMinutes} min restantes
              </span>
            )}
          </div>
          <div className="grid grid-cols-3 gap-2">
            {TIMER_OPTIONS.map((opt) => {
              const isOff = opt.minutes === null && !sleepTimerEndTime;
              return (
                <button
                  key={opt.label}
                  onClick={() => {
                    setSleepTimer(opt.minutes);
                    onClose();
                  }}
                  className={`py-2 px-3 rounded-xl text-xs font-semibold transition-colors ${
                    isOff
                      ? 'bg-brand-green/20 text-brand-green border border-brand-green/30'
                      : 'bg-dark-800 text-gray-300 hover:bg-dark-700'
                  }`}
                >
                  {opt.label}
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
};
