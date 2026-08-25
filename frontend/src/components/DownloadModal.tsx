import React, { useState } from 'react';
import { X, Download, Link2, Sliders, CheckCircle2, AlertCircle, Loader2 } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';
import { Playlist } from '../types';
import { api } from '../services/api';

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

  if (!isModalOpen) return null;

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
      setErrorMsg(err.response?.data?.detail || 'Failed to queue download. Verify server connection.');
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
              {downloadsList.map((item) => (
                <div
                  key={item.task_id}
                  className="p-3 bg-dark-900/80 border border-dark-700 rounded-2xl text-xs space-y-1.5"
                >
                  <div className="flex items-center justify-between font-semibold">
                    <span className="text-white truncate max-w-[240px]">
                      {item.title || item.video_id || `Task ${item.task_id}`}
                    </span>
                    <span className="capitalize text-brand-green font-mono text-[11px]">
                      {item.status}
                    </span>
                  </div>

                  {/* Progress Bar */}
                  <div className="w-full h-1.5 bg-dark-700 rounded-full overflow-hidden">
                    <div
                      className="h-full bg-gradient-to-r from-brand-green to-brand-cyan transition-all duration-300"
                      style={{ width: `${item.progress}%` }}
                    />
                  </div>

                  <div className="flex items-center justify-between text-[10px] text-gray-400 font-mono">
                    <span>
                      {item.status === 'completed' ? (
                        <span className="text-emerald-400 flex items-center gap-1">
                          <CheckCircle2 className="w-3 h-3 inline" /> Done (Zero Duplication)
                        </span>
                      ) : (
                        item.speed || ''
                      )}
                    </span>
                    <span>{item.status === 'completed' ? '100%' : `${item.progress}% | ETA: ${item.eta || 'N/A'}`}</span>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
