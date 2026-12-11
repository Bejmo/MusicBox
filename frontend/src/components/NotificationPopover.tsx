import React, { useRef, useEffect } from 'react';
import { X, CheckCircle2, AlertCircle, Plus, Download } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';

interface NotificationPopoverProps {
  onOpenDownloadModal: () => void;
}

export const NotificationPopover: React.FC<NotificationPopoverProps> = ({ onOpenDownloadModal }) => {
  const { isPopoverOpen, closePopover, activeDownloads, clearAll, clearCompleted } = useDownloadStore();
  const popoverRef = useRef<HTMLDivElement>(null);

  // Close popover when clicking outside
  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (popoverRef.current && !popoverRef.current.contains(event.target as Node)) {
        closePopover();
      }
    };

    if (isPopoverOpen) {
      document.addEventListener('mousedown', handleClickOutside);
    }
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
    };
  }, [isPopoverOpen, closePopover]);

  if (!isPopoverOpen) return null;

  const downloadsList = Object.values(activeDownloads);
  const activeCount = downloadsList.filter(
    (d) => d.status !== 'completed' && d.status !== 'already_downloaded' && d.status !== 'error' && d.status !== 'warning'
  ).length;

  return (
    <>
      {/* Dimmed backdrop for mobile touch screens */}
      <div
        className="fixed inset-0 z-40 bg-black/60 backdrop-blur-sm sm:hidden animate-in fade-in duration-150"
        onClick={closePopover}
      />

      {/* Top-Right Dropdown Container */}
      <div
        ref={popoverRef}
        className="fixed top-16 left-3 right-3 sm:left-auto sm:right-0 sm:top-full sm:mt-2 sm:absolute sm:w-96 z-50 bg-dark-900 border border-dark-600 sm:border-brand-green/40 rounded-2xl shadow-2xl shadow-black/90 overflow-hidden flex flex-col max-h-[70vh] sm:max-h-[520px] animate-in slide-in-from-top-2 duration-200 touch-manipulation"
      >
        {/* Header */}
        <div className="p-3.5 border-b border-dark-700 bg-dark-800 flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-xl bg-brand-green/15 text-brand-green flex items-center justify-center border border-brand-green/30">
              <Download className="w-4 h-4" />
            </div>
            <div>
              <h3 className="text-sm font-extrabold text-white leading-tight">Descargas</h3>
              <p className="text-[11px] text-gray-400 font-mono">
                {activeCount > 0 ? `${activeCount} en curso` : `${downloadsList.length} tareas recientes`}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => {
                closePopover();
                onOpenDownloadModal();
              }}
              className="px-2.5 py-1 bg-brand-green text-black hover:bg-emerald-400 rounded-xl text-xs font-extrabold flex items-center gap-1 transition-all active:scale-95 shadow-sm"
              title="Añadir nueva URL"
            >
              <Plus className="w-3.5 h-3.5 stroke-[3]" />
              <span>Nueva URL</span>
            </button>

            <button
              type="button"
              onClick={closePopover}
              className="p-1.5 text-gray-400 hover:text-white rounded-xl hover:bg-dark-700 transition-colors"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Content list */}
        <div className="flex-1 overflow-y-auto p-3 space-y-2.5 min-h-[140px]">
          {downloadsList.length === 0 ? (
            <div className="text-center py-8 px-4 space-y-3">
              <div className="w-11 h-11 rounded-2xl bg-dark-800 border border-dark-700 text-gray-500 m-auto flex items-center justify-center">
                <Download className="w-5 h-5 stroke-[1.5]" />
              </div>
              <div className="space-y-1">
                <p className="text-xs font-bold text-gray-300">No hay descargas activas</p>
                <p className="text-[11px] text-gray-500">Pega un enlace de canción o álbum de YouTube para empezar.</p>
              </div>
              <button
                type="button"
                onClick={() => {
                  closePopover();
                  onOpenDownloadModal();
                }}
                className="px-3.5 py-1.5 bg-brand-green text-black font-extrabold rounded-xl text-xs inline-flex items-center gap-1.5 shadow-glow-green active:scale-95"
              >
                <Plus className="w-3.5 h-3.5 stroke-[3]" />
                <span>Pegar enlace</span>
              </button>
            </div>
          ) : (
            downloadsList.map((item) => {
              const isError = item.status === 'error';
              const isWarning = item.status === 'warning';
              const isAlready = item.status === 'already_downloaded' || item.speed === 'Ya descargada';
              const isDone = item.status === 'completed' || isAlready;

              return (
                <div
                  key={item.task_id}
                  className={`p-3 rounded-xl text-xs space-y-1.5 border transition-all ${
                    isError
                      ? 'bg-brand-rose/10 border-brand-rose/30 text-white'
                      : isWarning
                      ? 'bg-amber-500/10 border-amber-500/30 text-white'
                      : isAlready
                      ? 'bg-cyan-500/10 border-cyan-500/30 text-white'
                      : isDone
                      ? 'bg-emerald-500/10 border-emerald-500/30 text-white'
                      : 'bg-dark-800 border-dark-700'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2 font-semibold">
                    <span className="text-white truncate font-medium text-xs">
                      {item.title || item.video_id || `Tarea ${item.task_id}`}
                    </span>
                    <span
                      className={`capitalize font-mono text-[10px] px-2 py-0.5 rounded-md font-bold flex-shrink-0 ${
                        isError
                          ? 'bg-brand-rose/20 text-brand-rose border border-brand-rose/40'
                          : isWarning
                          ? 'bg-amber-500/20 text-amber-400 border border-amber-500/40'
                          : isAlready
                          ? 'bg-cyan-500/20 text-cyan-400 border border-cyan-500/40'
                          : isDone
                          ? 'bg-emerald-500/20 text-emerald-400 border border-emerald-500/40'
                          : 'bg-brand-green/20 text-brand-green border border-brand-green/40'
                      }`}
                    >
                      {isError
                        ? 'Error'
                        : isWarning
                        ? 'Saltado'
                        : isAlready
                        ? 'Descargada'
                        : isDone
                        ? 'Listo'
                        : item.status}
                    </span>
                  </div>

                  {/* Progress Bar */}
                  <div className="w-full h-1.5 bg-dark-700 rounded-full overflow-hidden">
                    <div
                      className={`h-full transition-all duration-300 ${
                        isError
                          ? 'bg-brand-rose'
                          : isWarning
                          ? 'bg-amber-500'
                          : isAlready
                          ? 'bg-cyan-400'
                          : 'bg-gradient-to-r from-brand-green to-emerald-400'
                      }`}
                      style={{ width: isError || isWarning || isDone ? '100%' : `${item.progress}%` }}
                    />
                  </div>

                  <div className="flex items-center justify-between text-[10px] text-gray-400 font-mono">
                    <span className="truncate pr-2">
                      {isError ? (
                        <span className="text-brand-rose flex items-center gap-1">
                          <AlertCircle className="w-3 h-3 flex-shrink-0" />
                          {item.error || item.message || 'Error'}
                        </span>
                      ) : isWarning ? (
                        <span className="text-amber-400 flex items-center gap-1">
                          <AlertCircle className="w-3 h-3 flex-shrink-0" />
                          {item.message || 'Omitido'}
                        </span>
                      ) : isDone ? (
                        <span className="text-emerald-400 flex items-center gap-1">
                          <CheckCircle2 className="w-3 h-3" /> Guardado en la app
                        </span>
                      ) : (
                        item.speed || 'Procesando...'
                      )}
                    </span>
                    <span className="flex-shrink-0">
                      {isDone || isWarning ? '100%' : isError ? '0%' : `${item.progress}%`}
                    </span>
                  </div>
                </div>
              );
            })
          )}
        </div>

        {/* Footer actions */}
        {downloadsList.length > 0 && (
          <div className="p-3 border-t border-dark-700 bg-dark-800 flex items-center justify-between text-xs">
            <button
              type="button"
              onClick={clearCompleted}
              className="text-gray-400 hover:text-white font-semibold text-[11px] px-2 py-1 rounded-lg hover:bg-dark-700 transition-colors"
            >
              Limpiar completadas
            </button>
            <button
              type="button"
              onClick={clearAll}
              className="text-brand-rose/80 hover:text-brand-rose font-bold text-[11px] px-2 py-1 rounded-lg hover:bg-brand-rose/10 transition-colors"
            >
              Borrar todo
            </button>
          </div>
        )}
      </div>
    </>
  );
};
