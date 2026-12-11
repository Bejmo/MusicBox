import React, { useState } from 'react';
import { X, Download, Link2, Sliders, AlertCircle, Loader2, Folder, Server } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';
import { Playlist } from '../types';
import { api, getBackendUrl, setBackendUrl } from '../services/api';
import { getFolderConfig, setFolderConfig, FolderConfig } from '../services/localStorageService';

interface DownloadModalProps {
  playlists: Playlist[];
  onDownloadStarted: () => void;
}

export const DownloadModal: React.FC<DownloadModalProps> = ({ playlists, onDownloadStarted }) => {
  const { isModalOpen, closeModal, openPopover, updateProgress } = useDownloadStore();

  const [url, setUrl] = useState('');
  const [bitrate, setBitrate] = useState<number>(128);
  const [targetPlaylistId, setTargetPlaylistId] = useState<string>('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [serverUrlInput, setServerUrlInput] = useState(getBackendUrl());
  const [showServerConfig, setShowServerConfig] = useState(false);
  const [serverStatus, setServerStatus] = useState<string | null>(null);

  const [folderConfig, setFolderState] = useState<FolderConfig>(getFolderConfig());
  const [subFolderInput, setSubFolderInput] = useState(folderConfig.subFolder);
  const [showFolderConfig, setShowFolderConfig] = useState(false);

  if (!isModalOpen) return null;

  const handleSaveServerUrl = (newUrl: string) => {
    setBackendUrl(newUrl);
    setServerUrlInput(getBackendUrl());
    setServerStatus('Servidor guardado');
    setTimeout(() => setServerStatus(null), 2000);
  };

  const handleUpdateFolder = (dirType: FolderConfig['directoryType'], subDir: string) => {
    const updated = setFolderConfig({ directoryType: dirType, subFolder: subDir });
    setFolderState(updated);
    setSubFolderInput(updated.subFolder);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!url.trim()) return;

    setIsSubmitting(true);
    setErrorMsg(null);

    const inputUrl = url.trim();

    try {
      // 1. Trigger background download task
      await api.triggerDownload(inputUrl, bitrate, targetPlaylistId || undefined);

      // 2. Clear input & notify parent
      setUrl('');
      onDownloadStarted();

      // 3. Automatically close input modal & open top-right notification popover
      closeModal();
      openPopover();
    } catch (err: any) {
      const message = err.message || err.response?.data?.detail || 'Error al iniciar la descarga.';
      updateProgress({
        task_id: `err-${Date.now()}`,
        title: inputUrl,
        status: 'error',
        progress: 0,
        error: message,
      });
      setUrl('');
      closeModal();
      openPopover();
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-center justify-center p-4 animate-in fade-in duration-200">
      <div className="bg-dark-800/95 border border-dark-700/80 rounded-3xl max-w-lg w-full p-6 shadow-2xl space-y-5 animate-in zoom-in-95 duration-150">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-dark-700/60 pb-4">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-2xl bg-brand-green/15 text-brand-green flex items-center justify-center border border-brand-green/30">
              <Download className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-extrabold text-white">Descargar de YouTube</h2>
              <p className="text-xs text-gray-400">Pegar enlace de canción o álbum/playlist completa</p>
            </div>
          </div>

          <button
            onClick={closeModal}
            className="p-2 rounded-xl text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Input Form */}
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-xs font-bold text-gray-300 uppercase tracking-wider mb-1.5 flex items-center gap-1.5">
              <Link2 className="w-3.5 h-3.5 text-brand-green" />
              <span>Enlace de YouTube</span>
            </label>
            <input
              type="url"
              autoFocus
              placeholder="https://www.youtube.com/watch?v=... o playlist link"
              value={url}
              onChange={(e) => setUrl(e.target.value)}
              className="w-full px-4 py-3 bg-dark-900 border border-dark-600 rounded-2xl text-xs text-white placeholder-gray-500 focus:outline-none focus:border-brand-green font-mono transition-all"
              required
            />
          </div>

          {/* Options grid */}
          <div className="grid grid-cols-2 gap-3">
            {/* Bitrate Selector */}
            <div>
              <label className="block text-xs font-bold text-gray-300 uppercase tracking-wider mb-1.5 flex items-center gap-1.5">
                <Sliders className="w-3.5 h-3.5 text-brand-green" />
                <span>Calidad Audio</span>
              </label>
              <div className="grid grid-cols-3 gap-1 bg-dark-900 p-1 rounded-xl border border-dark-600 text-xs">
                {[128, 192, 320].map((b) => (
                  <button
                    key={b}
                    type="button"
                    onClick={() => setBitrate(b)}
                    className={`py-1.5 font-bold rounded-lg text-[11px] transition-all ${
                      bitrate === b
                        ? 'bg-brand-green text-black shadow-sm'
                        : 'text-gray-400 hover:text-white'
                    }`}
                  >
                    {b}k
                  </button>
                ))}
              </div>
            </div>

            {/* Target Playlist */}
            <div>
              <label className="block text-xs font-bold text-gray-300 uppercase tracking-wider mb-1.5">
                Añadir a Playlist
              </label>
              <select
                value={targetPlaylistId}
                onChange={(e) => setTargetPlaylistId(e.target.value)}
                className="w-full px-3 py-2.5 bg-dark-900 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green"
              >
                <option value="">Ninguna (Sólo Biblioteca)</option>
                {playlists.map((pl) => (
                  <option key={pl.id} value={pl.id}>
                    {pl.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {errorMsg && (
            <div className="p-3 rounded-xl bg-brand-rose/10 border border-brand-rose/20 text-brand-rose text-xs flex items-center gap-2">
              <AlertCircle className="w-4 h-4 flex-shrink-0" />
              <span>{errorMsg}</span>
            </div>
          )}

          {/* Destination Folder info */}
          <div className="bg-dark-900/80 border border-dark-700/60 rounded-xl p-3 text-[11px] flex items-center justify-between">
            <div className="flex items-center gap-2 text-gray-400 font-medium">
              <Folder className="w-3.5 h-3.5 text-brand-green" />
              <span>Destino:</span>
            </div>
            <span className="font-mono text-brand-green font-bold">
              MusicBox / {folderConfig.subFolder || 'MusicBox'}
            </span>
          </div>

          {/* Action buttons */}
          <div className="flex items-center gap-2.5 pt-1">
            <button
              type="button"
              onClick={closeModal}
              className="flex-1 py-3 bg-dark-700 hover:bg-dark-600 text-gray-300 font-bold rounded-2xl text-xs transition-all active:scale-95"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={isSubmitting || !url.trim()}
              className="flex-1 py-3 bg-gradient-to-r from-brand-green to-emerald-600 hover:from-emerald-400 hover:to-brand-green text-black font-extrabold rounded-2xl text-xs flex items-center justify-center gap-2 transition-all shadow-glow-green active:scale-95 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {isSubmitting ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  <span>Iniciando...</span>
                </>
              ) : (
                <>
                  <Download className="w-4 h-4" />
                  <span>Iniciar Descarga</span>
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
