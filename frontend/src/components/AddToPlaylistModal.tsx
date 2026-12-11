import React, { useState, useEffect } from 'react';
import { X, Plus, FolderPlus, Check, Music } from 'lucide-react';
import { Track, Playlist } from '../types';
import { api } from '../services/api';

interface AddToPlaylistModalProps {
  track?: Track | null;
  tracks?: Track[];
  isOpen: boolean;
  onClose: () => void;
  onAdded?: (playlistName: string, count?: number) => void;
}

export const AddToPlaylistModal: React.FC<AddToPlaylistModalProps> = ({
  track,
  tracks,
  isOpen,
  onClose,
  onAdded,
}) => {
  const [playlists, setPlaylists] = useState<Playlist[]>([]);
  const [loading, setLoading] = useState(false);
  const [addedPlaylistIds, setAddedPlaylistIds] = useState<string[]>([]);
  const [showNewPlaylistInput, setShowNewPlaylistInput] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState('');

  const targetTracks: Track[] = tracks && tracks.length > 0 ? tracks : track ? [track] : [];

  useEffect(() => {
    if (isOpen && targetTracks.length > 0) {
      loadPlaylists();
    }
  }, [isOpen, tracks, track]);

  const loadPlaylists = async () => {
    setLoading(true);
    try {
      const data = await api.getPlaylists();
      setPlaylists(data);

      if (targetTracks.length > 0) {
        // Find playlists that contain all target tracks
        const containIds: string[] = [];
        for (const pl of data) {
          const trackIds = pl.track_ids || [];
          const hasAll = targetTracks.every((t) => trackIds.includes(t.id));
          if (hasAll) {
            containIds.push(pl.id);
          }
        }
        setAddedPlaylistIds(containIds);
      }
    } catch (e) {
      console.error('Failed to load playlists:', e);
    } finally {
      setLoading(false);
    }
  };

  if (!isOpen || targetTracks.length === 0) return null;

  const handleTogglePlaylist = async (pl: Playlist) => {
    const isAlreadyAdded = addedPlaylistIds.includes(pl.id);
    try {
      if (isAlreadyAdded) {
        const titleStr = targetTracks.length === 1 ? `"${targetTracks[0].title}"` : `${targetTracks.length} canciones`;
        if (!window.confirm(`¿Quitar ${titleStr} de la playlist "${pl.name}"?`)) return;
        for (const t of targetTracks) {
          await api.removeTrackFromPlaylist(pl.id, t.id);
        }
        setAddedPlaylistIds(addedPlaylistIds.filter((id) => id !== pl.id));
      } else {
        for (const t of targetTracks) {
          await api.addTrackToPlaylist(pl.id, t.id);
        }
        setAddedPlaylistIds([...addedPlaylistIds, pl.id]);
        if (onAdded) onAdded(pl.name, targetTracks.length);
      }
    } catch (e) {
      console.error('Failed to update track in playlist:', e);
    }
  };

  const handleCreateAndAdd = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newPlaylistName.trim()) return;

    try {
      const created = await api.createPlaylist(newPlaylistName.trim());
      for (const t of targetTracks) {
        await api.addTrackToPlaylist(created.id, t.id);
      }
      setNewPlaylistName('');
      setShowNewPlaylistInput(false);
      loadPlaylists();
      if (onAdded) onAdded(created.name, targetTracks.length);
    } catch (e) {
      console.error('Failed to create playlist:', e);
    }
  };

  const titleSubtext =
    targetTracks.length === 1
      ? targetTracks[0].title
      : `${targetTracks.length} canciones seleccionadas`;

  return (
    <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-end sm:items-center justify-center p-0 sm:p-4 touch-manipulation">
      <div className="bg-dark-800 border border-dark-600 rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 max-w-md w-full max-h-[85vh] flex flex-col shadow-2xl space-y-4 animate-in slide-in-from-bottom-5 sm:zoom-in-95 duration-200 pb-safe">
        {/* Swipe handle for mobile */}
        <div className="w-12 h-1.5 bg-dark-600 rounded-full mx-auto sm:hidden" onClick={onClose} />

        {/* Header */}
        <div className="flex items-center justify-between border-b border-dark-700 pb-3">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-xl bg-brand-green/10 text-brand-green flex items-center justify-center">
              <FolderPlus className="w-4 h-4" />
            </div>
            <div>
              <h3 className="text-base font-extrabold text-white">Añadir a Playlist</h3>
              <p className="text-[11px] text-gray-400 truncate max-w-[220px]">{titleSubtext}</p>
            </div>
          </div>

          <button
            onClick={onClose}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Create New Playlist Toggle Button */}
        <button
          onClick={() => setShowNewPlaylistInput(!showNewPlaylistInput)}
          className="w-full py-2.5 px-3 bg-dark-900 border border-dark-700 hover:bg-dark-700 text-brand-green rounded-xl text-xs font-bold flex items-center justify-center gap-2 transition-all"
        >
          <Plus className="w-4 h-4" />
          <span>Crear Nueva Playlist</span>
        </button>

        {/* Create New Playlist Form */}
        {showNewPlaylistInput && (
          <form onSubmit={handleCreateAndAdd} className="flex gap-2 animate-in fade-in duration-150">
            <input
              type="text"
              autoFocus
              placeholder="Nombre de la nueva playlist..."
              value={newPlaylistName}
              onChange={(e) => setNewPlaylistName(e.target.value)}
              className="flex-1 px-3 py-2 bg-dark-900 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green font-medium"
            />
            <button
              type="submit"
              className="px-4 py-2 bg-brand-green text-black font-bold rounded-xl text-xs"
            >
              Crear
            </button>
          </form>
        )}

        {/* Playlist Items List */}
        <div className="flex-1 max-h-60 overflow-y-auto bg-dark-900/60 rounded-2xl border border-dark-700 p-2 space-y-1">
          {loading ? (
            <div className="p-8 text-center text-xs text-gray-400 animate-pulse">Cargando playlists...</div>
          ) : playlists.length === 0 ? (
            <div className="p-8 text-center text-xs text-gray-500 italic">
              No tienes playlists creadas. Pulsa "Crear Nueva Playlist" arriba.
            </div>
          ) : (
            playlists.map((pl) => {
              const isAdded = addedPlaylistIds.includes(pl.id);
              return (
                <div
                  key={pl.id}
                  onClick={() => handleTogglePlaylist(pl)}
                  className={`flex items-center justify-between p-3 rounded-xl text-xs cursor-pointer transition-all border ${
                    isAdded
                      ? 'bg-brand-green/10 border-brand-green/30 text-white font-semibold'
                      : 'bg-dark-800/80 hover:bg-dark-700 border-dark-700/60 text-gray-300'
                  }`}
                >
                  <div className="flex items-center gap-2.5 truncate">
                    <Music className={`w-4 h-4 flex-shrink-0 ${isAdded ? 'text-brand-green' : 'text-gray-500'}`} />
                    <span className="truncate">{pl.name}</span>
                  </div>

                  <div className="flex items-center gap-2 flex-shrink-0">
                    <span className="text-[10px] text-gray-500 font-mono">{pl.track_count || 0} temas</span>
                    {isAdded ? (
                      <div className="w-5 h-5 rounded-full bg-brand-green text-black flex items-center justify-center">
                        <Check className="w-3.5 h-3.5 stroke-[3]" />
                      </div>
                    ) : (
                      <div className="w-5 h-5 rounded-full border border-dark-600 flex items-center justify-center text-gray-500">
                        <Plus className="w-3.5 h-3.5" />
                      </div>
                    )}
                  </div>
                </div>
              );
            })
          )}
        </div>

        <button
          onClick={onClose}
          className="w-full py-3 bg-dark-700 hover:bg-dark-600 text-white font-bold rounded-xl text-xs transition-all"
        >
          Listo
        </button>
      </div>
    </div>
  );
};
