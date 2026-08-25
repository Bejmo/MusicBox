import React, { useState } from 'react';
import { X, Download, Link2, Sliders, CheckCircle2, AlertCircle, Loader2, Server, Wifi, Folder, FolderPlus } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';
import { Playlist } from '../types';
import { api, getBackendUrl, setBackendUrl } from '../services/api';
import { getFolderConfig, setFolderConfig, FolderConfig } from '../services/localStorageService';

interface DownloadModalProps {
  playlists: Playlist[];
  onDownloadStarted: () => void;
}

export const DownloadModal: React.FC<DownloadModalProps> = ({ playlists, onDownloadStarted }) => {
  const { isModalOpen, closeModal, activeDownloads, clearCompleted } = useDownloadStore();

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

    try {
      await api.triggerDownload(
        url.trim(),
        bitrate,
        targetPlaylistId || undefined
      );
      setUrl('');
      onDownloadStarted();
    } catch (err: any) {
      setErrorMsg(err.message || err.response?.data?.detail || 'Failed to process download.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const downloadsList = Object.values(activeDownloads);

  return (
    <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-end sm:items-center justify-center p-0 sm:p-4 touch-manipulation">
      <div className="bg-dark-800 border border-dark-600 rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 max-w-lg w-full max-h-[90vh] overflow-y-auto shadow-2xl space-y-5 animate-in slide-in-from-bottom-5 sm:zoom-in-95 duration-200 pb-safe">
        {/* Mobile Swipe Handle */}
        <div className="w-12 h-1.5 bg-dark-600 rounded-full mx-auto sm:hidden" onClick={closeModal} />

        {/* Header */}
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-xl bg-brand-green/10 text-brand-green flex items-center justify-center">
              <Download className="w-5 h-5" />
            </div>
            <div>
              <h3 className="text-lg font-extrabold text-white">Download Music</h3>
              <p className="text-xs text-gray-400">Single Song or Full Playlist URL</p>
            </div>
          </div>

          <button
            onClick={closeModal}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Server Config Bar */}
        <div className="bg-dark-900/90 border border-dark-700/80 rounded-2xl p-3 text-xs space-y-2">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2 text-gray-300 font-semibold">
              <Server className="w-4 h-4 text-brand-green" />
              <span>Servidor PC:</span>
              <span className="font-mono text-brand-green">{getBackendUrl()}</span>
            </div>
            <button
              type="button"
              onClick={() => setShowServerConfig(!showServerConfig)}
              className="text-[11px] text-gray-400 hover:text-white underline"
            >
              {showServerConfig ? 'Ocultar' : 'Configurar IP'}
            </button>
          </div>

          {showServerConfig && (
            <div className="pt-2 border-t border-dark-800 space-y-2 animate-in fade-in duration-150">
              <p className="text-[11px] text-gray-400">
                Asegúrate de ejecutar <code className="text-brand-green font-mono">setup.bat</code> en tu PC e introduce la IP local del ordenador:
              </p>
              <div className="flex gap-2">
                <input
                  type="text"
                  value={serverUrlInput}
                  onChange={(e) => setServerUrlInput(e.target.value)}
                  placeholder="http://192.168.0.15:8000"
                  className="flex-1 px-3 py-1.5 bg-dark-800 border border-dark-600 rounded-xl text-xs font-mono text-white focus:outline-none focus:border-brand-green"
                />
                <button
                  type="button"
                  onClick={() => handleSaveServerUrl(serverUrlInput)}
                  className="px-3 py-1.5 bg-brand-green text-black font-bold rounded-xl text-xs"
                >
                  Guardar
                </button>
              </div>
              <div className="flex items-center justify-between pt-1">
                <button
                  type="button"
                  onClick={() => handleSaveServerUrl('http://192.168.0.15:8000')}
                  className="text-[11px] text-brand-cyan hover:underline flex items-center gap-1"
                >
                  <Wifi className="w-3 h-3" /> Usar IP PC (192.168.0.15:8000)
                </button>
                {serverStatus && <span className="text-[11px] text-emerald-400 font-bold">{serverStatus}</span>}
              </div>
            </div>
          )}
        </div>

        {/* Local Target Folder Selector Bar */}
        <div className="bg-dark-900/90 border border-dark-700/80 rounded-2xl p-3 text-xs space-y-2">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2 text-gray-300 font-semibold">
              <Folder className="w-4 h-4 text-brand-green" />
              <span>Carpeta en Móvil:</span>
              <span className="font-mono text-brand-green">
                {folderConfig.directoryType}/{folderConfig.subFolder || 'MusicBox'}
              </span>
            </div>
            <button
              type="button"
              onClick={() => setShowFolderConfig(!showFolderConfig)}
              className="text-[11px] text-gray-400 hover:text-white underline"
            >
              {showFolderConfig ? 'Ocultar' : 'Cambiar Carpeta'}
            </button>
          </div>

          {showFolderConfig && (
            <div className="pt-2 border-t border-dark-800 space-y-2.5 animate-in fade-in duration-150">
              <div>
                <label className="block text-[11px] text-gray-400 mb-1">Directorio Principal:</label>
                <select
                  value={folderConfig.directoryType}
                  onChange={(e) => handleUpdateFolder(e.target.value as any, subFolderInput)}
                  className="w-full px-3 py-1.5 bg-dark-800 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green"
                >
                  <option value="Documents">Documentos Públicos (Documents/)</option>
                  <option value="ExternalStorage">Almacenamiento Público Raíz (/)</option>
                  <option value="Data">Almacenamiento Privado de App (Data/)</option>
                </select>
              </div>

              <div>
                <label className="block text-[11px] text-gray-400 mb-1">Nombre de Subcarpeta:</label>
                <div className="flex gap-2">
                  <input
                    type="text"
                    value={subFolderInput}
                    onChange={(e) => setSubFolderInput(e.target.value)}
                    placeholder="MusicBox"
                    className="flex-1 px-3 py-1.5 bg-dark-800 border border-dark-600 rounded-xl text-xs font-mono text-white focus:outline-none focus:border-brand-green"
                  />
                  <button
                    type="button"
                    onClick={() => handleUpdateFolder(folderConfig.directoryType, subFolderInput)}
                    className="px-3 py-1.5 bg-brand-green text-black font-bold rounded-xl text-xs flex items-center gap-1"
                  >
                    <FolderPlus className="w-3.5 h-3.5" />
                    <span>Guardar</span>
                  </button>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Input Form */}
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-xs font-bold text-gray-300 uppercase tracking-wider mb-1.5 flex items-center gap-1.5">
              <Link2 className="w-3.5 h-3.5 text-brand-green" />
              <span>YouTube Video / Playlist Link</span>
            </label>
            <input
              type="url"
              placeholder="https://www.youtube.com/watch?v=... or playlist link"
              value={url}
              onChange={(e) => setUrl(e.target.value)}
              className="w-full px-4 py-3 bg-dark-900 border border-dark-600 rounded-xl text-sm text-white placeholder-gray-500 focus:outline-none focus:border-brand-green transition-all"
              required
            />
          </div>

          {/* Options grid */}
          <div className="grid grid-cols-2 gap-4">
            {/* Bitrate Selector */}
            <div>
              <label className="block text-xs font-bold text-gray-300 uppercase tracking-wider mb-1.5 flex items-center gap-1.5">
                <Sliders className="w-3.5 h-3.5 text-brand-green" />
                <span>Audio Bitrate</span>
              </label>
              <div className="grid grid-cols-3 gap-1 bg-dark-900 p-1 rounded-xl border border-dark-600 text-xs">
                {[128, 192, 320].map((b) => (
                  <button
                    key={b}
                    type="button"
                    onClick={() => setBitrate(b)}
                    className={`py-1.5 font-bold rounded-lg transition-all ${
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
                Add to Playlist
              </label>
              <select
                value={targetPlaylistId}
                onChange={(e) => setTargetPlaylistId(e.target.value)}
                className="w-full px-3 py-2.5 bg-dark-900 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green"
              >
                <option value="">None (Library Only)</option>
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

          <button
            type="submit"
            disabled={isSubmitting || !url.trim()}
            className="w-full py-3 bg-gradient-to-r from-brand-green to-emerald-600 hover:from-emerald-400 hover:to-brand-green text-black font-extrabold rounded-xl text-sm flex items-center justify-center gap-2 transition-all shadow-glow-green disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {isSubmitting ? (
              <>
                <Loader2 className="w-4 h-4 animate-spin" />
                <span>Queuing Download...</span>
              </>
            ) : (
              <>
                <Download className="w-4 h-4" />
                <span>Start Download</span>
              </>
            )}
          </button>
        </form>

        {/* Real-time Progress list */}
        {downloadsList.length > 0 && (
          <div className="border-t border-dark-700 pt-4 space-y-3">
            <div className="flex items-center justify-between text-xs">
              <span className="font-bold text-gray-400 uppercase tracking-wider">Active Tasks</span>
              <button
                onClick={clearCompleted}
                className="text-brand-green hover:underline text-[11px]"
              >
                Clear Finished
              </button>
            </div>

            <div className="max-h-48 overflow-y-auto space-y-2 pr-1">
              {downloadsList.map((item) => {
                const isError = item.status === 'error';
                const isDone = item.status === 'completed';

                return (
                  <div
                    key={item.task_id}
                    className={`p-3 rounded-2xl text-xs space-y-1.5 border transition-all ${
                      isError
                        ? 'bg-brand-rose/10 border-brand-rose/30 text-white'
                        : 'bg-dark-900/80 border-dark-700'
                    }`}
                  >
                    <div className="flex items-center justify-between font-semibold">
                      <span className="text-white truncate max-w-[200px]">
                        {item.title || item.video_id || `Task ${item.task_id}`}
                      </span>
                      <span
                        className={`capitalize font-mono text-[11px] px-2 py-0.5 rounded-md font-bold ${
                          isError
                            ? 'bg-brand-rose/20 text-brand-rose border border-brand-rose/40'
                            : isDone
                            ? 'bg-emerald-500/10 text-emerald-400 border border-emerald-500/30'
                            : 'text-brand-green'
                        }`}
                      >
                        {isError ? 'Cancelado (Error)' : isDone ? 'Completado' : item.status}
                      </span>
                    </div>

                    {/* Progress Bar */}
                    <div className="w-full h-1.5 bg-dark-700 rounded-full overflow-hidden">
                      <div
                        className={`h-full transition-all duration-300 ${
                          isError
                            ? 'bg-brand-rose'
                            : 'bg-gradient-to-r from-brand-green to-brand-cyan'
                        }`}
                        style={{ width: isError ? '100%' : `${item.progress}%` }}
                      />
                    </div>

                    <div className="flex items-center justify-between text-[10px] text-gray-400 font-mono pt-0.5">
                      <span>
                        {isError ? (
                          <span className="text-brand-rose font-medium flex items-center gap-1">
                            <AlertCircle className="w-3.5 h-3.5 inline flex-shrink-0" />
                            {item.error || item.message || 'Descarga cancelada.'}
                          </span>
                        ) : isDone ? (
                          <span className="text-emerald-400 flex items-center gap-1">
                            <CheckCircle2 className="w-3.5 h-3.5 inline" /> Done (Saved to offline memory)
                          </span>
                        ) : (
                          item.speed || ''
                        )}
                      </span>
                      <span>{isDone ? '100%' : isError ? '0%' : `${item.progress}% | ETA: ${item.eta || 'N/A'}`}</span>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
