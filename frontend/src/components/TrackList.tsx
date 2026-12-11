import React, { useState } from 'react';
import { Play, Pause, MoreVertical, Music, Trash2, Edit2, Plus, Clock, Download, FolderPlus, X, ListChecks } from 'lucide-react';
import { Track, Playlist } from '../types';
import { usePlayerStore } from '../store/usePlayerStore';
import { getCoverArtUrl, api } from '../services/api';
import { exportTrackMp3 } from '../services/localStorageService';
import { Toast } from './Toast';
import { SwipeableTrackItem } from './SwipeableTrackItem';
import { AddToPlaylistModal } from './AddToPlaylistModal';
import { TrackActionModal } from './TrackActionModal';
import { PullToRefresh } from './PullToRefresh';

interface TrackListProps {
  tracks: Track[];
  playlists: Playlist[];
  onRefresh: () => void;
}

const formatDuration = (seconds?: number): string => {
  if (!seconds) return '--:--';
  const m = Math.floor(seconds / 60);
  const s = Math.floor(seconds % 60);
  return `${m}:${s < 10 ? '0' : ''}${s}`;
};

const LibraryTrackCard: React.FC<{
  track: Track;
  index: number;
  tracks: Track[];
  isCurrent: boolean;
  isSelected: boolean;
  isSelectionMode: boolean;
  isPlaying: boolean;
  onToggleSelect: (id: string) => void;
  onPlay: (tracks: Track[], index: number) => void;
  onOpenOptions: (track: Track) => void;
  onSwipeLeft: (track: Track) => void;
  onSwipeRight: (track: Track) => void;
}> = ({
  track,
  index,
  tracks,
  isCurrent,
  isSelected,
  isSelectionMode,
  isPlaying,
  onToggleSelect,
  onPlay,
  onOpenOptions,
  onSwipeLeft,
  onSwipeRight,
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
    if (isSelectionMode) {
      onToggleSelect(track.id);
    } else {
      onPlay(tracks, index);
    }
  };

  return (
    <SwipeableTrackItem
      key={`mobile_${track.id}`}
      onSwipeLeft={() => onSwipeLeft(track)}
      onSwipeRight={() => onSwipeRight(track)}
      rightLabel="Añadir a Playlist"
      rightIcon={<FolderPlus className="w-5 h-5 stroke-[2.5]" />}
      rightBgClass="bg-brand-cyan/20 border-brand-cyan/40 text-brand-cyan"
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
        {isSelectionMode && (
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

        {/* Cover Artwork & Info */}
        <div className="flex items-center gap-3 min-w-0 flex-1">
          <div className="relative w-12 h-12 rounded-xl bg-dark-700 overflow-hidden flex-shrink-0 border border-dark-600">
            {coverUrl ? (
              <img src={coverUrl} alt="" className="w-full h-full object-cover" />
            ) : (
              <div className="w-full h-full flex items-center justify-center text-gray-500">
                <Music className="w-5 h-5" />
              </div>
            )}
            {isCurrent && (
              <div className="absolute inset-0 bg-black/40 flex items-center justify-center text-brand-green">
                {isPlaying ? <Pause className="w-5 h-5 fill-current" /> : <Play className="w-5 h-5 fill-current" />}
              </div>
            )}
          </div>

          <div className="min-w-0 flex-1">
            <h4 className={`text-sm font-semibold truncate ${isSelected ? 'text-brand-green font-bold' : isCurrent ? 'text-brand-green' : 'text-white'}`}>
              {track.title}
            </h4>
            <p className="text-xs text-gray-400 truncate mt-0.5">{track.artist}</p>
            <div className="flex items-center gap-2 mt-1">
              {track.year && (
                <span className="text-[10px] font-mono text-gray-300 bg-dark-700/80 px-1.5 py-0.5 rounded border border-dark-600">
                  {track.year}
                </span>
              )}
              <span className="text-[10px] font-mono text-gray-400 bg-dark-700 px-1.5 py-0.5 rounded">
                {track.bitrate ? `${track.bitrate} kbps` : '128 kbps'}
              </span>
              <span className="text-[10px] font-mono text-gray-500">
                {formatDuration(track.duration)}
              </span>
            </div>
          </div>
        </div>

        {/* Action Menu Button */}
        <div className="relative flex-shrink-0">
          <button
            onClick={(e) => {
              e.stopPropagation();
              onOpenOptions(track);
            }}
            className="p-2 rounded-xl text-gray-400 hover:text-white hover:bg-dark-700 transition-colors active:scale-95"
            title="Opciones de la canción"
          >
            <MoreVertical className="w-5 h-5" />
          </button>
        </div>
      </div>
    </SwipeableTrackItem>
  );
};

export const TrackList: React.FC<TrackListProps> = ({ tracks, playlists, onRefresh }) => {
  const { currentTrack, isPlaying, setQueueAndPlay, addToQueue, togglePlay } = usePlayerStore();
  const [editingTrack, setEditingTrack] = useState<Track | null>(null);
  const [playlistModalTrack, setPlaylistModalTrack] = useState<Track | null>(null);
  const [actionModalTrack, setActionModalTrack] = useState<Track | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  // Multi-selection state
  const [selectedTrackIds, setSelectedTrackIds] = useState<string[]>([]);
  const [isSelectionMode, setIsSelectionMode] = useState(false);
  const [isBatchPlaylistModalOpen, setIsBatchPlaylistModalOpen] = useState(false);

  const trackIdsSignature = tracks.map((track) => track.id).join('\0');
  React.useEffect(() => {
    const availableIds = new Set(tracks.map((track) => track.id));
    setSelectedTrackIds((selected) => selected.filter((id) => availableIds.has(id)));
  }, [trackIdsSignature]);

  const toggleSelectTrack = (id: string) => {
    setIsSelectionMode(true);
    if (selectedTrackIds.includes(id)) {
      setSelectedTrackIds(selectedTrackIds.filter((tId) => tId !== id));
    } else {
      setSelectedTrackIds([...selectedTrackIds, id]);
    }
  };

  const toggleSelectAll = () => {
    const allSelected = tracks.length > 0 && tracks.every((track) => selectedTrackIds.includes(track.id));
    if (allSelected) {
      setSelectedTrackIds([]);
      setIsSelectionMode(false);
    } else {
      setSelectedTrackIds(tracks.map((t) => t.id));
      setIsSelectionMode(true);
    }
  };

  const handleBatchAddToQueue = () => {
    const sel = tracks.filter((t) => selectedTrackIds.includes(t.id));
    sel.forEach((t) => addToQueue(t));
    triggerToast(`${sel.length} canciones añadidas a la cola`);
    setSelectedTrackIds([]);
  };

  // Edit form state
  const [editTitle, setEditTitle] = useState('');
  const [editArtist, setEditArtist] = useState('');
  const [editAlbum, setEditAlbum] = useState('');
  const [editYear, setEditYear] = useState('');

  const triggerToast = (msg: string) => {
    setToastMessage(msg);
    setTimeout(() => {
      setToastMessage(null);
    }, 2500);
  };

  const handleEditClick = (track: Track) => {
    setEditingTrack(track);
    setEditTitle(track.title);
    setEditArtist(track.artist);
    setEditAlbum(track.album || '');
    setEditYear(track.year || '');
  };

  const handleSaveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingTrack) return;
    try {
      await api.updateTrack(editingTrack.id, {
        title: editTitle,
        artist: editArtist,
        album: editAlbum,
        year: editYear,
      });
      setEditingTrack(null);
      triggerToast('Metadatos actualizados correctamente');
      onRefresh();
    } catch (err) {
      console.error('Failed to update track metadata:', err);
    }
  };

  // Custom deletion confirmation state
  const [deleteConfirmTrack, setDeleteConfirmTrack] = useState<Track | null>(null);
  const [deleteConfirmBatch, setDeleteConfirmBatch] = useState<boolean>(false);

  const handleBatchDeleteRequest = () => {
    if (selectedTrackIds.length === 0) return;
    setDeleteConfirmBatch(true);
  };

  const handleDeleteRequest = (track: Track) => {
    setDeleteConfirmTrack(track);
  };

  const executeDeleteTrack = async (trackId: string) => {
    try {
      await api.deleteTrack(trackId);
      triggerToast('Canción eliminada del dispositivo');
      onRefresh();
    } catch (err) {
      console.error('Failed to delete track:', err);
    }
  };

  const executeBatchDelete = async () => {
    try {
      for (const id of selectedTrackIds) {
        await api.deleteTrack(id);
      }
      triggerToast(`${selectedTrackIds.length} canciones eliminadas`);
      setSelectedTrackIds([]);
      onRefresh();
    } catch (e) {
      console.error('Failed to batch delete tracks:', e);
    }
  };

  const handleAddToPlaylist = async (playlistId: string, trackId: string) => {
    try {
      await api.addTrackToPlaylist(playlistId, trackId);
      const targetPl = playlists.find((p) => p.id === playlistId);
      triggerToast(`Added to "${targetPl?.name || 'Playlist'}"`);
      onRefresh();
    } catch (err) {
      console.error('Failed to add track to playlist:', err);
    }
  };

  const handleExportMp3 = async (track: Track) => {
    try {
      await exportTrackMp3(track);
      triggerToast('MP3 file exported');
    } catch (err) {
      console.error('Failed to export MP3 file:', err);
    }
  };

  if (tracks.length === 0) {
    return (
      <PullToRefresh onRefresh={onRefresh}>
        <div className="flex-1 flex flex-col items-center justify-center p-8 text-center min-h-[60vh]">
          <div className="w-16 h-16 rounded-2xl bg-dark-800 border border-dark-700 flex items-center justify-center text-gray-500 mb-4 shadow-inner">
            <Music className="w-8 h-8" />
          </div>
          <h3 className="text-lg font-bold text-gray-200">No tracks found</h3>
          <p className="text-sm text-gray-400 max-w-sm mt-1">
            Your offline music library is empty. Click the <span className="text-brand-green font-semibold">Download URL</span> button at the top to download songs from YouTube.
          </p>
        </div>
      </PullToRefresh>
    );
  }

  return (
    <PullToRefresh onRefresh={onRefresh}>
      <div className="flex-1 overflow-y-auto p-3 md:p-6 pb-24 md:pb-6 touch-manipulation">
        <Toast message={toastMessage} onClose={() => setToastMessage(null)} />

        <div className="flex items-center justify-end gap-2 mb-3">
          {isSelectionMode && (
            <>
              <button type="button" onClick={toggleSelectAll} className="px-3 py-2 rounded-xl border border-dark-600 bg-dark-800 text-xs font-bold text-gray-300 hover:text-white hover:bg-dark-700 transition-colors">
                {tracks.length > 0 && tracks.every((track) => selectedTrackIds.includes(track.id)) ? 'Deseleccionar todo' : 'Seleccionar todo'}
              </button>
              <button type="button" onClick={() => { setSelectedTrackIds([]); setIsSelectionMode(false); }} className="px-3 py-2 rounded-xl border border-dark-600 bg-dark-800 text-xs font-bold text-gray-300 hover:text-white transition-colors">
                Cancelar
              </button>
            </>
          )}
          <button
            type="button"
            aria-label={isSelectionMode ? 'Salir del modo selección' : 'Activar modo selección'}
            title={isSelectionMode ? 'Salir del modo selección' : 'Seleccionar canciones'}
            onClick={() => { setSelectedTrackIds([]); setIsSelectionMode(!isSelectionMode); }}
            className={`p-2 rounded-xl border transition-colors ${isSelectionMode ? 'border-brand-green/50 bg-brand-green/15 text-brand-green' : 'border-dark-600 bg-dark-800 text-gray-300 hover:text-white hover:bg-dark-700'}`}
          >
            <ListChecks className="w-5 h-5" />
          </button>
        </div>

        {/* Floating Bottom Selection Bar for General Library */}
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
                onClick={() => setIsBatchPlaylistModalOpen(true)}
                className="px-3 py-1.5 bg-brand-green/20 text-brand-green border border-brand-green/40 hover:bg-brand-green/30 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
              >
                <FolderPlus className="w-3.5 h-3.5" />
                <span className="hidden sm:inline">Añadir a Playlist</span>
                <span className="sm:hidden">Playlist</span>
              </button>

              <button
                onClick={handleBatchAddToQueue}
                className="px-3 py-1.5 bg-dark-700 hover:bg-dark-600 border border-dark-600 text-white rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
              >
                <Plus className="w-3.5 h-3.5 text-brand-cyan" />
                <span>Cola</span>
              </button>

              <button
                onClick={handleBatchDeleteRequest}
                className="px-3 py-1.5 bg-brand-rose/20 text-brand-rose border border-brand-rose/40 hover:bg-brand-rose/30 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 transition-all"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Eliminar</span>
              </button>

              <button
                onClick={() => { setSelectedTrackIds([]); setIsSelectionMode(false); }}
                className="p-1.5 rounded-xl text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
                title="Cancelar selección"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}

        {/* Mobile Card List View (block md:hidden) */}
        <div className="space-y-2.5 md:hidden">
          {tracks.map((track, index) => {
            const isCurrent = currentTrack?.id === track.id;
            const isSelected = selectedTrackIds.includes(track.id);

            return (
              <LibraryTrackCard
                key={`mobile_${track.id}`}
                track={track}
                index={index}
                tracks={tracks}
                isCurrent={isCurrent}
                isSelected={isSelected}
                isSelectionMode={isSelectionMode}
                isPlaying={isPlaying}
                onToggleSelect={toggleSelectTrack}
                onPlay={(t, i) => setQueueAndPlay(t, i)}
                onOpenOptions={(t) => setActionModalTrack(t)}
                onSwipeLeft={(t) => {
                  addToQueue(t);
                  triggerToast(`Puesta en cola: "${t.title}"`);
                }}
                onSwipeRight={(t) => setPlaylistModalTrack(t)}
              />
            );
          })}
        </div>

        {/* Desktop Table View (hidden md:table) */}
        <table className="hidden md:table w-full text-left border-collapse">
          <thead>
            <tr className="border-b border-dark-700 text-xs font-bold text-gray-400 uppercase tracking-wider">
              {isSelectionMode && (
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
              <th className="py-3 px-4 hidden md:table-cell">Album</th>
              <th className="py-3 px-4 text-center"><Clock className="w-4 h-4 inline" /></th>
              <th className="py-3 px-4 text-right pr-6">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-dark-800 text-sm">
            {tracks.map((track, index) => {
              const isCurrent = currentTrack?.id === track.id;
              const isSelected = selectedTrackIds.includes(track.id);
              const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

              return (
                <tr
                  key={track.id}
                  onClick={(e) => {
                    if (isSelectionMode) {
                      toggleSelectTrack(track.id);
                    }
                  }}
                  onContextMenu={(e) => {
                    e.preventDefault();
                    toggleSelectTrack(track.id);
                  }}
                  onDoubleClick={() => setQueueAndPlay(tracks, index)}
                  className={`group hover:bg-dark-800/80 transition-colors cursor-pointer ${
                    isSelected
                      ? 'bg-brand-green/15 text-white font-medium'
                      : isCurrent
                      ? 'bg-brand-green/5 text-brand-green'
                      : 'text-gray-300'
                  }`}
                >
                  {/* Selection Checkbox (only visible when in selection mode) */}
                  {isSelectionMode && (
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

                  {/* Track Number / Play Indicator */}
                  <td className="py-3 px-4 text-center font-mono text-xs text-gray-500">
                    <div className="w-6 h-6 flex items-center justify-center mx-auto">
                      {isCurrent ? (
                        <button
                          onClick={() => togglePlay()}
                          className="text-brand-green hover:scale-110 transition-transform"
                        >
                          {isPlaying ? (
                            <Pause className="w-4 h-4 fill-current" />
                          ) : (
                            <Play className="w-4 h-4 fill-current" />
                          )}
                        </button>
                      ) : (
                        <>
                          <span className="group-hover:hidden">{index + 1}</span>
                          <button
                            onClick={() => setQueueAndPlay(tracks, index)}
                            className="hidden group-hover:block text-white hover:text-brand-green"
                          >
                            <Play className="w-4 h-4 fill-current" />
                          </button>
                        </>
                      )}
                    </div>
                  </td>

                  {/* Title & Cover */}
                  <td className="py-3 px-4">
                    <div className="flex items-center gap-3">
                      <div className="w-10 h-10 rounded-lg bg-dark-700 overflow-hidden flex-shrink-0 border border-dark-600">
                        {coverUrl ? (
                          <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                        ) : (
                          <div className="w-full h-full flex items-center justify-center text-gray-500">
                            <Music className="w-4 h-4" />
                          </div>
                        )}
                      </div>
                      <div className="min-w-0">
                        <p className={`font-semibold truncate ${isSelected ? 'text-brand-green font-bold' : isCurrent ? 'text-brand-green' : 'text-white'}`}>
                          {track.title}
                        </p>
                        <span className="inline-block text-[10px] font-mono text-gray-400 bg-dark-700 px-1.5 py-0.2 rounded mt-0.5">
                          {track.bitrate ? `${track.bitrate} kbps` : '128 kbps'}
                        </span>
                      </div>
                    </div>
                  </td>

                  {/* Artist */}
                  <td className="py-3 px-4 font-medium text-gray-300 truncate max-w-[150px]">
                    {track.artist}
                  </td>

                  {/* Album */}
                  <td className="py-3 px-4 text-gray-400 hidden md:table-cell truncate max-w-[150px]">
                    {track.album || 'Single'}
                  </td>

                  {/* Duration */}
                  <td className="py-3 px-4 text-center font-mono text-xs text-gray-400">
                    {formatDuration(track.duration)}
                  </td>

                  {/* Context Menu Action */}
                  <td className="py-3 px-4 text-right pr-6 relative">
                    <button
                      onClick={() => setActionModalTrack(track)}
                      className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-dark-700 transition-colors active:scale-95"
                      title="Opciones de la canción"
                    >
                      <MoreVertical className="w-4 h-4" />
                    </button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>

        {/* Edit Metadata Modal */}
        {editingTrack && (
          <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="bg-dark-800 border border-dark-600 rounded-2xl p-6 max-w-md w-full shadow-2xl">
              <h3 className="text-lg font-bold text-white mb-4">Edit Track Metadata</h3>
              <form onSubmit={handleSaveEdit} className="space-y-4">
                <div>
                  <label className="block text-xs font-semibold text-gray-400 mb-1">Title</label>
                  <input
                    type="text"
                    value={editTitle}
                    onChange={(e) => setEditTitle(e.target.value)}
                    className="w-full px-3 py-2 bg-dark-900 border border-dark-600 rounded-lg text-sm text-white focus:outline-none focus:border-brand-green"
                    required
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-gray-400 mb-1">Artist</label>
                  <input
                    type="text"
                    value={editArtist}
                    onChange={(e) => setEditArtist(e.target.value)}
                    className="w-full px-3 py-2 bg-dark-900 border border-dark-600 rounded-lg text-sm text-white focus:outline-none focus:border-brand-green"
                    required
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-gray-400 mb-1">Album</label>
                  <input
                    type="text"
                    value={editAlbum}
                    onChange={(e) => setEditAlbum(e.target.value)}
                    className="w-full px-3 py-2 bg-dark-900 border border-dark-600 rounded-lg text-sm text-white focus:outline-none focus:border-brand-green"
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-gray-400 mb-1">Año de Publicación</label>
                  <input
                    type="text"
                    value={editYear}
                    onChange={(e) => setEditYear(e.target.value)}
                    placeholder="Ej: 2024"
                    className="w-full px-3 py-2 bg-dark-900 border border-dark-600 rounded-lg text-sm text-white focus:outline-none focus:border-brand-green font-mono"
                  />
                </div>

                <div className="flex items-center justify-end gap-3 pt-2">
                  <button
                    type="button"
                    onClick={() => setEditingTrack(null)}
                    className="px-4 py-2 rounded-lg text-sm font-semibold text-gray-400 hover:text-white"
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="px-4 py-2 bg-brand-green text-black rounded-lg text-sm font-bold hover:scale-105 transition-transform"
                  >
                    Save Changes
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}
        {/* Custom Confirmation Modal for Library Deletion */}
        {(deleteConfirmTrack || deleteConfirmBatch) && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-in fade-in duration-200">
            <div className="bg-dark-800/95 border border-brand-rose/40 rounded-3xl max-w-md w-full p-6 shadow-2xl space-y-5 animate-in zoom-in-95 duration-150">
              {/* Icon & Header */}
              <div className="flex items-center gap-3.5">
                <div className="w-12 h-12 rounded-2xl bg-brand-rose/15 border border-brand-rose/30 flex items-center justify-center text-brand-rose flex-shrink-0">
                  <Trash2 className="w-6 h-6 stroke-[2.5]" />
                </div>
                <div>
                  <h3 className="text-base font-extrabold text-white">¿Eliminar del dispositivo?</h3>
                  <p className="text-xs text-gray-400 mt-0.5">El archivo de música se borrará de tu biblioteca local.</p>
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
              {deleteConfirmBatch && (
                <div className="p-4 bg-dark-900/90 border border-brand-rose/30 rounded-2xl text-center">
                  <span className="text-base font-black text-brand-rose font-mono">
                    {selectedTrackIds.length} canciones seleccionadas
                  </span>
                  <p className="text-xs text-gray-400 mt-1">Se borrarán definitivamente de tu dispositivo.</p>
                </div>
              )}

              {/* Action Buttons */}
              <div className="flex items-center gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => {
                    setDeleteConfirmTrack(null);
                    setDeleteConfirmBatch(false);
                  }}
                  className="flex-1 py-3 bg-dark-700 hover:bg-dark-600 text-gray-300 font-bold rounded-2xl text-xs transition-all active:scale-95"
                >
                  Cancelar
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    if (deleteConfirmTrack) {
                      const id = deleteConfirmTrack.id;
                      setDeleteConfirmTrack(null);
                      await executeDeleteTrack(id);
                    } else if (deleteConfirmBatch) {
                      setDeleteConfirmBatch(false);
                      await executeBatchDelete();
                    }
                  }}
                  className="flex-1 py-3 bg-brand-rose text-white font-extrabold rounded-2xl text-xs hover:bg-rose-600 shadow-md shadow-brand-rose/20 active:scale-95 transition-all"
                >
                  Sí, eliminar
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Track Action Sheet Modal */}
        <TrackActionModal
          track={actionModalTrack}
          isOpen={!!actionModalTrack}
          onClose={() => setActionModalTrack(null)}
          onAddToQueue={(t) => {
            addToQueue(t);
            triggerToast(`Puesta en cola: "${t.title}"`);
          }}
          onAddToPlaylist={(t) => setPlaylistModalTrack(t)}
          onEditMetadata={(t) => handleEditClick(t)}
          onExportMp3={(t) => handleExportMp3(t)}
          onDeleteTrack={(t) => handleDeleteRequest(t)}
        />

        {/* Add To Playlist Modal for Swiping Right or Batch Selection */}
        <AddToPlaylistModal
          track={playlistModalTrack}
          tracks={isBatchPlaylistModalOpen ? tracks.filter((t) => selectedTrackIds.includes(t.id)) : undefined}
          isOpen={!!playlistModalTrack || isBatchPlaylistModalOpen}
          onClose={() => {
            setPlaylistModalTrack(null);
            setIsBatchPlaylistModalOpen(false);
          }}
          onAdded={(plName, count) => {
            if (count && count > 1) {
              triggerToast(`${count} canciones añadidas a "${plName}"`);
              setSelectedTrackIds([]);
            } else {
              triggerToast(`Añadida a "${plName}"`);
            }
            onRefresh();
          }}
        />
      </div>
    </PullToRefresh>
  );
};
