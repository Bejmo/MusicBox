import React, { useState } from 'react';
import { X, ListPlus, Link2, Sparkles } from 'lucide-react';
import { api } from '../services/api';
import { fetchPlaylistTitle } from '../services/youtubeService';
import { useDownloadStore } from '../store/useDownloadStore';

interface CreateOrImportPlaylistModalProps {
  isOpen: boolean;
  onClose: () => void;
  onCreated: (playlistId: string) => void;
}

type TabMode = 'manual' | 'url';

const isValidYouTubePlaylistUrl = (url: string): boolean => {
  try {
    const parsed = new URL(url.trim());
    const isYtHost =
      parsed.hostname.includes('youtube.com') ||
      parsed.hostname.includes('youtu.be') ||
      parsed.hostname.includes('music.youtube.com');
    return isYtHost && parsed.searchParams.has('list');
  } catch {
    return false;
  }
};

export const CreateOrImportPlaylistModal: React.FC<CreateOrImportPlaylistModalProps> = ({
  isOpen,
  onClose,
  onCreated,
}) => {
  const [mode, setMode] = useState<TabMode>('url');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [sourceUrl, setSourceUrl] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [infoMessage, setInfoMessage] = useState<string | null>(null);

  if (!isOpen) return null;

  const resetAndClose = () => {
    setName('');
    setDescription('');
    setSourceUrl('');
    setError(null);
    setInfoMessage(null);
    onClose();
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setInfoMessage(null);

    if (mode === 'url') {
      if (!isValidYouTubePlaylistUrl(sourceUrl)) {
        setError('Introduce una URL válida de playlist de YouTube o YouTube Music (debe incluir ?list=...).');
        return;
      }
    }

    let finalName = name.trim();
    if (!finalName && mode === 'url') {
      try {
        finalName = (await fetchPlaylistTitle(sourceUrl.trim())).replace(/^(Album|Álbum)\s*[-–—]\s*/i, '').trim();
      } catch (titleError) {
        console.warn('No se pudo obtener el nombre de YouTube:', titleError);
      }
    }
    if (!finalName && mode === 'url') finalName = 'Playlist importada';
    if (!finalName) {
      setError('El nombre de la playlist es obligatorio.');
      return;
    }

    setIsSubmitting(true);
    try {
      const created = await api.createPlaylist(
        finalName,
        description.trim() || undefined,
        mode === 'url' ? sourceUrl.trim() : undefined
      );
      onCreated(created.id);
      if (mode === 'url') {
        const { startPlaylistDownload, finishPlaylistDownload, updateProgress } = useDownloadStore.getState();
        startPlaylistDownload(created.id);
        try {
          await api.triggerDownload(sourceUrl.trim(), 192, created.id);
        } catch (dlErr: any) {
          finishPlaylistDownload(created.id);
          updateProgress({
            task_id: `err-${Date.now()}`,
            title: finalName,
            status: 'error',
            progress: 0,
            error: dlErr?.message || 'Error al iniciar la descarga de la playlist.',
          });
        }
        resetAndClose();
      } else {
        resetAndClose();
      }
    } catch (err) {
      console.error('Failed to create playlist:', err);
      setError('No se pudo crear la playlist. Comprueba la conexión con el servidor.');
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-[60] flex items-end md:items-center justify-center bg-black/70 backdrop-blur-sm"
      onClick={resetAndClose}
    >
      <div
        className="w-full md:max-w-md bg-dark-900 border-t md:border border-white/10 rounded-t-3xl md:rounded-2xl shadow-2xl p-5 space-y-4"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between">
          <h3 className="text-base font-bold text-white">Nueva Playlist</h3>
          <button
            onClick={resetAndClose}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-white/5"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Mode Tabs */}
        <div className="grid grid-cols-2 gap-1.5 p-1 bg-dark-800 rounded-xl">
          <button
            type="button"
            onClick={() => {
              setMode('url');
              setError(null);
            }}
            className={`flex items-center justify-center gap-1.5 py-2 rounded-lg text-xs font-semibold transition-colors ${
              mode === 'url'
                ? 'bg-brand-green text-black'
                : 'text-gray-400 hover:text-white'
            }`}
          >
            <Link2 className="w-3.5 h-3.5" />
            <span>Desde URL (YT / YTM)</span>
          </button>
          <button
            type="button"
            onClick={() => {
              setMode('manual');
              setError(null);
            }}
            className={`flex items-center justify-center gap-1.5 py-2 rounded-lg text-xs font-semibold transition-colors ${
              mode === 'manual'
                ? 'bg-brand-green text-black'
                : 'text-gray-400 hover:text-white'
            }`}
          >
            <ListPlus className="w-3.5 h-3.5" />
            <span>Manual</span>
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3.5">
          {mode === 'url' && (
            <div className="space-y-1.5">
              <label className="block text-xs font-medium text-gray-300">
                Enlace de YouTube o YouTube Music
              </label>
              <input
                type="url"
                placeholder="https://music.youtube.com/playlist?list=..."
                value={sourceUrl}
                onChange={(e) => setSourceUrl(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl bg-dark-800 border border-white/10 text-sm text-white placeholder-gray-500 focus:outline-none focus:border-brand-green"
                autoFocus
              />
              <p className="text-[11px] text-gray-400 flex items-center gap-1">
                <Sparkles className="w-3 h-3 text-brand-green shrink-0" />
                <span>Sincronización automática de pistas pendiente de backend.</span>
              </p>
            </div>
          )}

          <div className="space-y-1.5">
            <label className="block text-xs font-medium text-gray-300">
              Nombre {mode === 'url' ? '(opcional)' : ''}
            </label>
            <input
              type="text"
              placeholder={mode === 'url' ? 'Ej. Mix YouTube Music' : 'Mi nueva playlist'}
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-dark-800 border border-white/10 text-sm text-white placeholder-gray-500 focus:outline-none focus:border-brand-green"
              autoFocus={mode === 'manual'}
            />
          </div>

          <div className="space-y-1.5">
            <label className="block text-xs font-medium text-gray-300">
              Descripción (opcional)
            </label>
            <input
              type="text"
              placeholder="Añade una descripción..."
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-dark-800 border border-white/10 text-sm text-white placeholder-gray-500 focus:outline-none focus:border-brand-green"
            />
          </div>

          {error && (
            <p className="text-xs text-red-400 bg-red-500/10 border border-red-500/20 rounded-xl px-3 py-2">
              {error}
            </p>
          )}

          {infoMessage && (
            <p className="text-xs text-brand-green bg-brand-green/10 border border-brand-green/20 rounded-xl px-3 py-2">
              {infoMessage}
            </p>
          )}

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={resetAndClose}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-gray-300 hover:bg-white/5"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="px-5 py-2 rounded-xl text-xs font-bold bg-brand-green text-black hover:bg-brand-green/90 disabled:opacity-50 transition-colors"
            >
              {isSubmitting ? 'Creando...' : mode === 'url' ? 'Importar Playlist' : 'Crear Playlist'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
