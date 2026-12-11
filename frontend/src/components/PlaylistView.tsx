import React, { useEffect, useState } from 'react';
import { Play, Disc3, Download, Trash2, Music, RefreshCw, Link2, X, FolderPlus, Plus, Check, ArrowLeft } from 'lucide-react';
import { Playlist, Track } from '../types';
import { api, getAimpPlaylistExportUrl, getCoverArtUrl } from '../services/api';
import { usePlayerStore } from '../store/usePlayerStore';
import { useDownloadStore } from '../store/useDownloadStore';
import { SwipeableTrackItem } from './SwipeableTrackItem';
import { Toast } from './Toast';
import { PullToRefresh } from './PullToRefresh';
import { AddToPlaylistModal } from './AddToPlaylistModal';

interface PlaylistViewProps {
  playlist: Playlist;
  onRefresh: () => void;
  onDeletePlaylist?: (playlistId: string) => void;
  onBack?: () => void;
}

const PlaylistTrackCard: React.FC<{
  track: Track;
  idx: number;
  tracks: Track[];
  isCurrent: boolean;
  isSelected: boolean;
  selectedCount: number;
  onToggleSelect: (id: string) => void;
  onPlay: (tracks: Track[], idx: number) => void;
  onRemoveTrack: (id: string) => void;
  onSwipeLeft: (track: Track) => void;
}> = ({
  track,
  idx,
  tracks,
  isCurrent,
  isSelected,
  selectedCount,
  onToggleSelect,
  onPlay,
  onRemoveTrack,
  onSwipeLeft,
}) => {
  const timerRef = React.useRef<NodeJS.Timeout | null>(null);
  const isLongPressRef = React.useRef(false);
  const startPosRef = React.useRef<{ x: number; y: number } | null>(null);
  const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

  const handleTouchStart = (e: React.TouchEvent) => {
    isLongPressRef.current = false;
    if (e.touches.length > 0) {
      startPosRef.current = { x: e.touches[0].clientX, y: e.touches[0].clientY };
    }
    if (timerRef.current) clearTimeout(timerRef.current);
    timerRef.current = setTimeout(() => {
      isLongPressRef.current = true;
      onToggleSelect(track.id);
      if (navigator.vibrate) {
        try { navigator.vibrate(50); } catch (err) {}
      }
    }, 450);
  };

  const handleTouchEnd = () => {
    if (timerRef.current) {
      clearTimeout(timerRef.current);
      timerRef.current = null;
    }
  };

  const handleTouchMove = (e: React.TouchEvent) => {
    if (!startPosRef.current || e.touches.length === 0) return;
    const diffX = Math.abs(e.touches[0].clientX - startPosRef.current.x);
    const diffY = Math.abs(e.touches[0].clientY - startPosRef.current.y);
    if (diffX > 10 || diffY > 10) {
      if (timerRef.current) {
        clearTimeout(timerRef.current);
        timerRef.current = null;
      }
    }
  };

  const handleClick = () => {
    if (isLongPressRef.current) {
      isLongPressRef.current = false;
      return;
    }
    if (selectedCount > 0) {
      onToggleSelect(track.id);
    } else {
      onPlay(tracks, idx);
    }
  };

  return (
    <SwipeableTrackItem
      key={`pl_mobile_${track.id}`}
      onSwipeLeft={() => onSwipeLeft(track)}
      onSwipeRight={() => onRemoveTrack(track.id)}
      rightLabel="Eliminar de Playlist"
      rightIcon={<Trash2 className="w-5 h-5 stroke-[2.5]" />}
      rightBgClass="bg-brand-rose/20 border-brand-rose/40 text-brand-rose"
    >
      <div
        onTouchStart={handleTouchStart}
        onTouchEnd={handleTouchEnd}
        onTouchMove={handleTouchMove}
        onClick={handleClick}
        onContextMenu={(e) => {
          e.preventDefault();
          onToggleSelect(track.id);
        }}
        className={`p-3 rounded-2xl border flex items-center justify-between gap-3 active:scale-[0.98] transition-all cursor-pointer ${
          isSelected
            ? 'bg-brand-green/15 border-brand-green/50 shadow-md'
            : isCurrent
            ? 'bg-brand-green/10 border-brand-green/30 shadow-sm'
            : 'bg-dark-800/80 border-dark-700/60'
        }`}
      >
        {selectedCount > 0 && (
          <div
            onClick={(e) => {
              e.stopPropagation();
              onToggleSelect(track.id);
            }}
            className="p-1 cursor-pointer flex-shrink-0"
          >
            <input
              type="checkbox"
              checked={isSelected}
              onChange={() => {}}
              className="w-4 h-4 rounded border-dark-600 text-brand-green focus:ring-brand-green bg-dark-900 cursor-pointer"
            />
          </div>
        )}

        <div className="flex items-center gap-3 min-w-0 flex-1">
          <div className="relative w-11 h-11 rounded-xl bg-dark-700 overflow-hidden flex-shrink-0 border border-dark-600">
            {coverUrl ? (
              <img src={coverUrl} alt="" className="w-full h-full object-cover" />
            ) : (
              <div className="w-full h-full flex items-center justify-center text-gray-500">
                <Music className="w-5 h-5" />
              </div>
            )}
          </div>

          <div className="min-w-0 flex-1">
            <h4 className={`text-sm font-semibold truncate ${isSelected ? 'text-brand-green font-bold' : isCurrent ? 'text-brand-green' : 'text-white'}`}>
              {track.title}
            </h4>
            <p className="text-xs text-gray-400 truncate mt-0.5">{track.artist}</p>
          </div>
        </div>

        <button
          onClick={(e) => {
            e.stopPropagation();
            onRemoveTrack(track.id);
          }}
          className="p-2 rounded-xl text-gray-500 hover:text-brand-rose hover:bg-brand-rose/10 transition-colors"
          title="Eliminar de la playlist"
        >
          <Trash2 className="w-4 h-4" />
        </button>
      </div>
    </SwipeableTrackItem>
  );
};

export const PlaylistView: React.FC<PlaylistViewProps> = ({ playlist, onRefresh, onDeletePlaylist, onBack }) => {
  const [tracks, setTracks] = useState<Track[]>([]);
  const [loading, setLoading] = useState(true);
  const [isSyncModalOpen, setIsSyncModalOpen] = useState(false);
  const [syncUrlInput, setSyncUrlInput] = useState(playlist.source_url || '');
  const [isSyncing, setIsSyncing] = useState(false);
  const isPlaylistDownloading = useDownloadStore((state) => state.downloadingPlaylistIds.includes(playlist.id));
  const showDownloadIndicator = isSyncing || isPlaylistDownloading;
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  // Multi-selection state inside Playlist
  const [selectedTrackIds, setSelectedTrackIds] = useState<string[]>([]);
  const [isBatchPlaylistModalOpen, setIsBatchPlaylistModalOpen] = useState(false);

  useEffect(() => {
    setSelectedTrackIds([]);
  }, [playlist.id]);

  const { setQueueAndPlay, currentTrack, addToQueue } = usePlayerStore();

  const triggerToast = (msg: string) => {
    setToastMessage(msg);
    setTimeout(() => setToastMessage(null), 2500);
  };

  const toggleSelectTrack = (id: string) => {
    if (selectedTrackIds.includes(id)) {
      setSelectedTrackIds(selectedTrackIds.filter((tId) => tId !== id));
    } else {
      setSelectedTrackIds([...selectedTrackIds, id]);
    }
  };

  const toggleSelectAll = () => {
    if (selectedTrackIds.length === tracks.length) {
      setSelectedTrackIds([]);
    } else {
      setSelectedTrackIds(tracks.map((t) => t.id));
    }
  };

  // Custom modal confirmation state
  const [deleteConfirmTrack, setDeleteConfirmTrack] = useState<Track | null>(null);
  const [deleteConfirmBatchRemove, setDeleteConfirmBatchRemove] = useState<boolean>(false);
  const [deleteConfirmBatchDevice, setDeleteConfirmBatchDevice] = useState<boolean>(false);

  const handleBatchRemoveFromPlaylist = () => {
    if (selectedTrackIds.length === 0) return;
    setDeleteConfirmBatchRemove(true);
  };

  const handleBatchDeleteFromDevice = () => {
    if (selectedTrackIds.length === 0) return;
    setDeleteConfirmBatchDevice(true);
  };

  const handleRemoveTrack = (trackId: string) => {
    const track = tracks.find((t) => t.id === trackId);
    if (track) setDeleteConfirmTrack(track);
  };

  const executeRemoveTrack = async (track: Track) => {
    try {
      await api.removeTrackFromPlaylist(playlist.id, track.id);
      loadTracks();
      onRefresh();
      triggerToast(`Quitada de la playlist: "${track.title}"`);
    } catch (e) {
      console.error('Failed to remove track from playlist:', e);
    }
  };

  const executeBatchRemoveFromPlaylist = async () => {
    try {
      for (const id of selectedTrackIds) {
        await api.removeTrackFromPlaylist(playlist.id, id);
      }
      triggerToast(`${selectedTrackIds.length} canciones quitadas de la playlist`);
      setSelectedTrackIds([]);
      loadTracks();
      onRefresh();
    } catch (e) {
      console.error('Failed to remove tracks from playlist:', e);
    }
  };

  const executeBatchDeleteFromDevice = async () => {
    try {
      for (const id of selectedTrackIds) {
        await api.deleteTrack(id);
      }
      triggerToast(`${selectedTrackIds.length} canciones eliminadas del dispositivo`);
      setSelectedTrackIds([]);
      loadTracks();
      onRefresh();
    } catch (e) {
      console.error('Failed to delete tracks from device:', e);
    }
  };

  const handleBatchAddToQueue = () => {
    const sel = tracks.filter((t) => selectedTrackIds.includes(t.id));
    sel.forEach((t) => addToQueue(t));
    triggerToast(`${sel.length} canciones añadidas a la cola`);
    setSelectedTrackIds([]);
  };

  const loadTracks = async () => {
    setLoading(true);
    try {
      const data = await api.getPlaylistTracks(playlist.id);
      setTracks(data);
    } catch (e) {
      console.error('Failed to load playlist tracks:', e);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadTracks();
    setSyncUrlInput(playlist.source_url || '');

    const handleTracksUpdate = () => {
      loadTracks();
    };

    window.addEventListener('musicbox_tracks_updated', handleTracksUpdate);
    return () => {
      window.removeEventListener('musicbox_tracks_updated', handleTracksUpdate);
    };
  }, [playlist.id, playlist.source_url]);

  const handleSyncPlaylist = async (overrideUrl?: string) => {
    const targetUrl = overrideUrl || playlist.source_url || syncUrlInput;
    if (!targetUrl || !targetUrl.trim()) {
      setIsSyncModalOpen(true);
      return;
    }

    setIsSyncing(true);
    try {
      if (overrideUrl || (!playlist.source_url && syncUrlInput.trim())) {
        const cleanUrl = targetUrl.trim();
        await api.updatePlaylist(playlist.id, { source_url: cleanUrl });
      }
      // The server already has these tracks in its library; send their IDs so
      // the playlist update only downloads missing tracks to the phone.
      const downloadedTracks = await api.getTracks();
      await api.triggerDownload(targetUrl.trim(), 128, playlist.id, downloadedTracks.map((track) => track.id));
      setIsSyncModalOpen(false);
    } catch (e: any) {
      console.error('Failed to trigger playlist update:', e);
    } finally {
      setIsSyncing(false);
    }
  };

  const handleExportAimp = async () => {
    try {
      const m3uContent = await getAimpPlaylistExportUrl(playlist.id);
      const blob = new Blob([m3uContent], { type: 'audio/x-mpegurl' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${playlist.name || 'playlist'}.m3u8`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      console.error('Failed to export playlist:', e);
    }
  };

  const totalDuration = tracks.reduce((acc, t) => acc + (t.duration || 0), 0);
  const formattedMinutes = Math.floor(totalDuration / 60);

  return (
    <div className="flex-1 flex flex-col min-h-0 overflow-hidden">
      {onBack && (
        <div className="shrink-0 z-20 px-4 py-2.5 bg-dark-900/95 backdrop-blur-md border-b border-dark-800/80 flex items-center gap-3">
          <button
            onClick={onBack}
            aria-label="Volver"
            className="p-1.5 rounded-full bg-dark-800 hover:bg-dark-700 text-gray-300 hover:text-white border border-dark-600 transition-colors flex items-center gap-1.5 text-xs font-semibold pr-2.5"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Volver</span>
          </button>
          <span className="text-sm font-bold text-white truncate">{playlist.name}</span>
        </div>
      )}
      <PullToRefresh isRefreshing={showDownloadIndicator} onRefresh={async () => { await handleSyncPlaylist(); await loadTracks(); onRefresh(); }}>
        <div className="flex-1 flex flex-col pb-24 md:pb-6 touch-manipulation">
          {isPlaylistDownloading && (
            <div className="sticky top-0 z-30 flex items-center justify-center gap-2 py-2 bg-dark-900/90 text-xs font-bold text-brand-green backdrop-blur-sm">
              <RefreshCw className="w-4 h-4 animate-spin" />
              <span>Descargando canciones de la playlist...</span>
            </div>
          )}
          <Toast message={toastMessage} onClose={() => setToastMessage(null)} />

      {/* Header Banner */}
      <div className="p-6 md:p-8 bg-gradient-to-b from-dark-700/60 via-dark-800/40 to-dark-900 border-b border-dark-700 flex flex-col md:flex-row items-center gap-6">
        <div className="w-36 h-36 md:w-40 md:h-40 rounded-2xl bg-dark-800 border border-dark-600 shadow-2xl flex items-center justify-center flex-shrink-0 text-brand-green">
          {tracks.length > 0 && tracks[0].thumbnail_path ? (
            <img
              src={getCoverArtUrl(tracks[0].id, tracks[0]) || ''}
              alt=""
              className="w-full h-full object-cover rounded-2xl"
            />
          ) : (
            <Disc3 className="w-16 h-16 opacity-50" />
          )}
        </div>

        <div className="flex-1 text-center md:text-left space-y-2">
          <span className="text-xs font-bold uppercase tracking-widest text-brand-green">Playlist</span>
          <h2 className="text-2xl md:text-3xl font-extrabold text-white">{playlist.name}</h2>
          {playlist.description && <p className="text-sm text-gray-400">{playlist.description}</p>}
          <div className="flex items-center justify-center md:justify-start gap-4 text-xs text-gray-400 font-mono pt-1">
            <span>{tracks.length} tracks</span>
            <span>•</span>
            <span>~{formattedMinutes} mins total</span>
          </div>

          {/* Header Action Buttons */}
          <div className="flex flex-wrap items-center justify-center md:justify-start gap-2.5 pt-3">
            {tracks.length > 0 && (
              <button
                onClick={() => setQueueAndPlay(tracks, 0, playlist.name, playlist.id)}
                className="px-5 py-2 bg-brand-green text-black font-extrabold rounded-full text-xs md:text-sm flex items-center gap-2 shadow-glow-green hover:scale-105 transition-transform"
              >
                <Play className="w-4 h-4 fill-current stroke-none" />
                <span>Play Playlist</span>
              </button>
            )}

            {/* Actualizar / Sincronizar Playlist Button */}
            <button
              onClick={() => handleSyncPlaylist()}
              disabled={isSyncing}
              className="px-4 py-2 bg-gradient-to-r from-brand-green/20 to-emerald-500/20 hover:from-brand-green/30 hover:to-emerald-500/30 border border-brand-green/40 text-brand-green font-extrabold rounded-full text-xs md:text-sm flex items-center gap-2 transition-all active:scale-95 shadow-md"
              title="Descargar únicamente las canciones que faltan"
            >
              <RefreshCw className={`w-4 h-4 ${isSyncing ? 'animate-spin' : ''}`} />
              <span>Actualizar Playlist</span>
            </button>

            <button
              onClick={handleExportAimp}
              className="px-4 py-2 bg-dark-800 hover:bg-dark-700 border border-dark-600 text-white font-bold rounded-full text-xs md:text-sm flex items-center gap-2 transition-all"
              title="Export .m3u8 file for AIMP / VLC"
            >
              <Download className="w-4 h-4 text-brand-cyan" />
              <span>Export .m3u8</span>
            </button>

            {onDeletePlaylist && (
              <button
                onClick={() => onDeletePlaylist(playlist.id)}
                className="px-4 py-2 bg-brand-rose/15 hover:bg-brand-rose/25 border border-brand-rose/40 text-brand-rose font-bold rounded-full text-xs md:text-sm flex items-center gap-2 transition-all active:scale-95 shadow-md"
                title="Eliminar esta playlist"
              >
                <Trash2 className="w-4 h-4" />
                <span>Eliminar Playlist</span>
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Playlist Tracks List View */}
      {loading ? (
        <div className="text-center py-12 text-gray-500 text-sm">Loading tracks...</div>
      ) : tracks.length === 0 ? (
        <div className="text-center py-12 text-gray-500 text-sm space-y-3 p-6">
          <p>Esta playlist está vacía.</p>
          <button
            onClick={() => handleSyncPlaylist()}
            className="px-4 py-2 bg-brand-green text-black font-bold rounded-xl text-xs inline-flex items-center gap-2"
          >
            <RefreshCw className="w-4 h-4" />
            <span>Descargar Canciones de YouTube</span>
          </button>
        </div>
      ) : (
        <>
          {/* Floating Bottom Selection Bar inside PlaylistView */}
            {selectedTrackIds.length > 0 && (
              <div className="fixed bottom-20 left-4 right-4 z-40 bg-dark-800/95 border border-brand-green/40 backdrop-blur-md rounded-2xl p-3 shadow-2xl flex items-center justify-between gap-2 animate-in slide-in-from-bottom-5 duration-200">
                <div className="flex items-center gap-2">
                  <button
                    onClick={toggleSelectAll}
                    className="flex items-center gap-1.5 text-xs text-gray-300 font-bold hover:text-white"
                  >
                    <input
                      type="checkbox"
                      checked={selectedTrackIds.length === tracks.length && tracks.length > 0}
                      onChange={toggleSelectAll}
                      className="w-4 h-4 rounded border-dark-600 text-brand-green focus:ring-brand-green bg-dark-900 cursor-pointer"
                    />
                    <span className="font-mono text-xs text-brand-green font-bold">
                      {selectedTrackIds.length} / {tracks.length}
                    </span>
                  </button>
                </div>

                <div className="flex items-center gap-2 flex-wrap">
                  <button
                    onClick={handleBatchRemoveFromPlaylist}
                    className="px-3 py-1.5 bg-amber-500/20 text-amber-400 border border-amber-500/40 hover:bg-amber-500/30 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
                    title="Quitar de esta playlist"
                  >
                    <X className="w-3.5 h-3.5" />
                    <span>Quitar</span>
                  </button>

                  <button
                    onClick={() => setIsBatchPlaylistModalOpen(true)}
                    className="px-3 py-1.5 bg-brand-green/20 text-brand-green border border-brand-green/40 hover:bg-brand-green/30 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
                  >
                    <FolderPlus className="w-3.5 h-3.5" />
                    <span className="hidden sm:inline">Copiar a otra</span>
                    <span className="sm:hidden">Copiar</span>
                  </button>

                  <button
                    onClick={handleBatchAddToQueue}
                    className="px-3 py-1.5 bg-dark-700 hover:bg-dark-600 border border-dark-600 text-white rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
                  >
                    <Plus className="w-3.5 h-3.5 text-brand-cyan" />
                    <span>Cola</span>
                  </button>

                  <button
                    onClick={handleBatchDeleteFromDevice}
                    className="px-3 py-1.5 bg-brand-rose/20 text-brand-rose border border-brand-rose/40 hover:bg-brand-rose/30 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
                    title="Eliminar archivo del dispositivo"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                    <span>Borrar</span>
                  </button>

                  <button
                    onClick={() => setSelectedTrackIds([])}
                    className="p-1.5 rounded-xl text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
                    title="Cancelar selección"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>
              </div>
            )}

          {/* Mobile Touch Swipe Card List (block md:hidden) */}
          <div className="p-3.5 space-y-2.5 md:hidden">
            {tracks.map((track, idx) => {
              const isCurrent = currentTrack?.id === track.id;
              const isSelected = selectedTrackIds.includes(track.id);

              return (
                <PlaylistTrackCard
                  key={`pl_mobile_${track.id}`}
                  track={track}
                  idx={idx}
                  tracks={tracks}
                  isCurrent={isCurrent}
                  isSelected={isSelected}
                  selectedCount={selectedTrackIds.length}
                  onToggleSelect={toggleSelectTrack}
                  onPlay={(t, i) => setQueueAndPlay(t, i, playlist.name, playlist.id)}
                  onRemoveTrack={handleRemoveTrack}
                  onSwipeLeft={(t) => {
                    addToQueue(t);
                    triggerToast(`Puesta en cola: "${t.title}"`);
                  }}
                />
              );
            })}
          </div>

          {/* Desktop Table View (hidden md:table) */}
          <div className="p-6 hidden md:block">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-dark-700 text-xs font-bold text-gray-400 uppercase tracking-wider">
                  {selectedTrackIds.length > 0 && (
                    <th className="py-3 px-3 w-10 text-center">
                      <input
                        type="checkbox"
                        checked={selectedTrackIds.length === tracks.length && tracks.length > 0}
                        onChange={toggleSelectAll}
                        className="w-4 h-4 rounded border-dark-600 text-brand-green focus:ring-brand-green bg-dark-900 cursor-pointer"
                      />
                    </th>
                  )}
                  <th className="py-3 px-4 w-12 text-center">#</th>
                  <th className="py-3 px-4">Title</th>
                  <th className="py-3 px-4">Artist</th>
                  <th className="py-3 px-4 text-right pr-6">Remove</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-dark-800 text-sm">
                {tracks.map((track, idx) => {
                  const isCurrent = currentTrack?.id === track.id;
                  const isSelected = selectedTrackIds.includes(track.id);
                  const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

                  return (
                    <tr
                      key={track.id}
                      onClick={(e) => {
                        if (selectedTrackIds.length > 0) {
                          toggleSelectTrack(track.id);
                        }
                      }}
                      onContextMenu={(e) => {
                        e.preventDefault();
                        toggleSelectTrack(track.id);
                      }}
                      onDoubleClick={() => setQueueAndPlay(tracks, idx, playlist.name, playlist.id)}
                      className={`group hover:bg-dark-800/80 transition-colors cursor-pointer ${
                        isSelected
                          ? 'bg-brand-green/15 text-white font-medium'
                          : isCurrent
                          ? 'bg-brand-green/5 text-brand-green'
                          : 'text-gray-300'
                      }`}
                    >
                      {selectedTrackIds.length > 0 && (
                        <td className="py-3 px-3 text-center">
                          <input
                            type="checkbox"
                            checked={isSelected}
                            onChange={(e) => {
                              e.stopPropagation();
                              toggleSelectTrack(track.id);
                            }}
                            className="w-4 h-4 rounded border-dark-600 text-brand-green focus:ring-brand-green bg-dark-900 cursor-pointer"
                          />
                        </td>
                      )}

                      <td className="py-3 px-4 text-center font-mono text-xs text-gray-500">
                        {idx + 1}
                      </td>
                      <td className="py-3 px-4">
                        <div className="flex items-center gap-3">
                          <div className="w-9 h-9 rounded-lg bg-dark-700 overflow-hidden flex-shrink-0">
                            {coverUrl ? (
                              <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                            ) : (
                              <Music className="w-4 h-4 m-auto text-gray-500" />
                            )}
                          </div>
                          <span className={`font-semibold ${isSelected ? 'text-brand-green font-bold' : isCurrent ? 'text-brand-green' : 'text-white'}`}>
                            {track.title}
                          </span>
                        </div>
                      </td>
                      <td className="py-3 px-4 text-gray-400">{track.artist}</td>
                      <td className="py-3 px-4 text-right pr-6">
                        <button
                          onClick={() => handleRemoveTrack(track.id)}
                          className="p-1.5 rounded-lg text-gray-500 hover:text-brand-rose hover:bg-brand-rose/10 transition-colors"
                          title="Remove from playlist"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {/* Add To Playlist Modal for Copying Batch Tracks to another Playlist */}
          <AddToPlaylistModal
            tracks={tracks.filter((t) => selectedTrackIds.includes(t.id))}
            isOpen={isBatchPlaylistModalOpen}
            onClose={() => setIsBatchPlaylistModalOpen(false)}
            onAdded={(plName, count) => {
              triggerToast(`${count || 1} canciones copiadas a "${plName}"`);
              setSelectedTrackIds([]);
              onRefresh();
            }}
          />
        </>
      )}

      {/* Sync Playlist URL Modal (Prompt if no source_url linked) */}
      {isSyncModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-center justify-center p-4">
          <div className="bg-dark-800 border border-dark-600 rounded-3xl p-6 max-w-md w-full shadow-2xl space-y-4 animate-in zoom-in-95 duration-200">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <RefreshCw className="w-5 h-5 text-brand-green" />
                <h3 className="text-base font-extrabold text-white">Actualizar Playlist</h3>
              </div>
              <button onClick={() => setIsSyncModalOpen(false)} className="text-gray-400 hover:text-white">
                <X className="w-5 h-5" />
              </button>
            </div>

            <p className="text-xs text-gray-400">
              Pega el enlace de la playlist de YouTube para sincronizar. El sistema omitirá automáticamente las canciones ya descargadas y descargará únicamente los temas que falten.
            </p>

            <div className="space-y-2">
              <label className="block text-xs font-bold text-gray-300 flex items-center gap-1.5">
                <Link2 className="w-3.5 h-3.5 text-brand-green" />
                <span>Enlace de Playlist YouTube:</span>
              </label>
              <input
                type="text"
                value={syncUrlInput}
                onChange={(e) => setSyncUrlInput(e.target.value)}
                placeholder="https://www.youtube.com/playlist?list=..."
                className="w-full px-3.5 py-2.5 bg-dark-900 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green font-mono"
              />
            </div>

            <div className="flex gap-2 pt-2">
              <button
                onClick={() => setIsSyncModalOpen(false)}
                className="flex-1 py-2.5 bg-dark-700 hover:bg-dark-600 text-white text-xs font-bold rounded-xl"
              >
                Cancelar
              </button>
              <button
                onClick={() => handleSyncPlaylist(syncUrlInput)}
                disabled={!syncUrlInput.trim()}
                className="flex-1 py-2.5 bg-brand-green hover:bg-emerald-400 text-black text-xs font-extrabold rounded-xl"
              >
                Sincronizar y Descargar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Custom Confirmation Modal for Playlist Track Deletion / Removal */}
      {(deleteConfirmTrack || deleteConfirmBatchRemove || deleteConfirmBatchDevice) && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-in fade-in duration-200">
          <div className="bg-dark-800/95 border border-amber-500/40 rounded-3xl max-w-md w-full p-6 shadow-2xl space-y-5 animate-in zoom-in-95 duration-150">
            {/* Icon & Header */}
            <div className="flex items-center gap-3.5">
              <div className="w-12 h-12 rounded-2xl bg-amber-500/15 border border-amber-500/30 flex items-center justify-center text-amber-400 flex-shrink-0">
                <Trash2 className="w-6 h-6 stroke-[2.5]" />
              </div>
              <div>
                <h3 className="text-base font-extrabold text-white">
                  {deleteConfirmBatchDevice
                    ? '¿Eliminar del dispositivo?'
                    : '¿Quitar canción de la playlist?'}
                </h3>
                <p className="text-xs text-gray-400 mt-0.5">
                  {deleteConfirmBatchDevice
                    ? 'Los archivos de música se eliminarán de la memoria del móvil.'
                    : `Se quitará la canción de la playlist "${playlist.name}".`}
                </p>
              </div>
            </div>

            {/* Single Track Preview Card */}
            {deleteConfirmTrack && (
              <div className="p-3 bg-dark-900/90 border border-dark-700/80 rounded-2xl flex items-center gap-3">
                <div className="w-12 h-12 rounded-xl bg-dark-700 overflow-hidden flex-shrink-0 border border-dark-600">
                  {deleteConfirmTrack.thumbnail_path ? (
                    <img src={getCoverArtUrl(deleteConfirmTrack.id, deleteConfirmTrack) || ''} alt="" className="w-full h-full object-cover" />
                  ) : (
                    <div className="w-full h-full flex items-center justify-center text-gray-500">
                      <Music className="w-5 h-5" />
                    </div>
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <h4 className="text-sm font-bold text-white truncate">{deleteConfirmTrack.title}</h4>
                  <p className="text-xs text-gray-400 truncate mt-0.5">{deleteConfirmTrack.artist}</p>
                </div>
              </div>
            )}

            {/* Batch Tracks Preview Card */}
            {(deleteConfirmBatchRemove || deleteConfirmBatchDevice) && (
              <div className="p-4 bg-dark-900/90 border border-amber-500/30 rounded-2xl text-center">
                <span className="text-base font-black text-amber-400 font-mono">
                  {selectedTrackIds.length} canciones seleccionadas
                </span>
                <p className="text-xs text-gray-400 mt-1">
                  {deleteConfirmBatchDevice
                    ? 'Se borrarán del almacenamiento local.'
                    : `Se quitarán de "${playlist.name}".`}
                </p>
              </div>
            )}

            {/* Action Buttons */}
            <div className="flex items-center gap-3 pt-2">
              <button
                type="button"
                onClick={() => {
                  setDeleteConfirmTrack(null);
                  setDeleteConfirmBatchRemove(false);
                  setDeleteConfirmBatchDevice(false);
                }}
                className="flex-1 py-3 bg-dark-700 hover:bg-dark-600 text-gray-300 font-bold rounded-2xl text-xs transition-all active:scale-95"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={async () => {
                  if (deleteConfirmTrack) {
                    const t = deleteConfirmTrack;
                    setDeleteConfirmTrack(null);
                    await executeRemoveTrack(t);
                  } else if (deleteConfirmBatchRemove) {
                    setDeleteConfirmBatchRemove(false);
                    await executeBatchRemoveFromPlaylist();
                  } else if (deleteConfirmBatchDevice) {
                    setDeleteConfirmBatchDevice(false);
                    await executeBatchDeleteFromDevice();
                  }
                }}
                className="flex-1 py-3 bg-amber-500 text-black font-extrabold rounded-2xl text-xs hover:bg-amber-400 shadow-md shadow-amber-500/20 active:scale-95 transition-all"
              >
                Confirmar
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
    </PullToRefresh>
    </div>
  );
};
