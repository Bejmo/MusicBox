import React, { useState } from 'react';
import { Play, Pause, MoreVertical, Music, Trash2, Edit2, Plus, Clock, Download } from 'lucide-react';
import { Track, Playlist } from '../types';
import { usePlayerStore } from '../store/usePlayerStore';
import { getCoverArtUrl, api } from '../services/api';
import { exportTrackMp3 } from '../services/localStorageService';
import { Toast } from './Toast';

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

export const TrackList: React.FC<TrackListProps> = ({ tracks, playlists, onRefresh }) => {
  const { currentTrack, isPlaying, setQueueAndPlay, togglePlay } = usePlayerStore();
  const [activeMenuTrackId, setActiveMenuTrackId] = useState<string | null>(null);
  const [editingTrack, setEditingTrack] = useState<Track | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  // Edit form state
  const [editTitle, setEditTitle] = useState('');
  const [editArtist, setEditArtist] = useState('');
  const [editAlbum, setEditAlbum] = useState('');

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
    setActiveMenuTrackId(null);
  };

  const handleSaveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingTrack) return;
    try {
      await api.updateTrack(editingTrack.id, {
        title: editTitle,
        artist: editArtist,
        album: editAlbum,
      });
      setEditingTrack(null);
      triggerToast('Metadata updated successfully');
      onRefresh();
    } catch (err) {
      console.error('Failed to update track metadata:', err);
    }
  };

  const handleDelete = async (trackId: string) => {
    if (!confirm('Are you sure you want to delete this track from your device?')) return;
    try {
      await api.deleteTrack(trackId);
      triggerToast('Track deleted');
      onRefresh();
    } catch (err) {
      console.error('Failed to delete track:', err);
    }
    setActiveMenuTrackId(null);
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
    setActiveMenuTrackId(null);
  };

  const handleExportMp3 = async (track: Track) => {
    try {
      await exportTrackMp3(track);
      triggerToast('MP3 file exported');
    } catch (err) {
      console.error('Failed to export MP3 file:', err);
    }
    setActiveMenuTrackId(null);
  };

  if (tracks.length === 0) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
        <div className="w-16 h-16 rounded-2xl bg-dark-800 border border-dark-700 flex items-center justify-center text-gray-500 mb-4 shadow-inner">
          <Music className="w-8 h-8" />
        </div>
        <h3 className="text-lg font-bold text-gray-200">No tracks found</h3>
        <p className="text-sm text-gray-400 max-w-sm mt-1">
          Your offline music library is empty. Click the <span className="text-brand-green font-semibold">Download URL</span> button at the top to download songs from YouTube.
        </p>
      </div>
    );
  }

  return (
    <div className="flex-1 overflow-y-auto p-3 md:p-6 pb-24 md:pb-6 touch-manipulation">
      <Toast message={toastMessage} onClose={() => setToastMessage(null)} />

      {/* Mobile Card List View (block md:hidden) */}
      <div className="space-y-2.5 md:hidden">
        {tracks.map((track, index) => {
          const isCurrent = currentTrack?.id === track.id;
          const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

          return (
            <div
              key={`mobile_${track.id}`}
              onClick={() => setQueueAndPlay(tracks, index)}
              className={`p-3 rounded-2xl border flex items-center justify-between gap-3 active:scale-[0.98] transition-all cursor-pointer ${
                isCurrent
                  ? 'bg-brand-green/10 border-brand-green/30 shadow-sm'
                  : 'bg-dark-800/80 border-dark-700/60'
              }`}
            >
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
                  <h4 className={`text-sm font-semibold truncate ${isCurrent ? 'text-brand-green' : 'text-white'}`}>
                    {track.title}
                  </h4>
                  <p className="text-xs text-gray-400 truncate mt-0.5">{track.artist}</p>
                  <div className="flex items-center gap-2 mt-1">
                    <span className="text-[10px] font-mono text-gray-400 bg-dark-700 px-1.5 py-0.5 rounded">
                      {track.bitrate ? `${track.bitrate} kbps` : '128 kbps'}
                    </span>
                    <span className="text-[10px] font-mono text-gray-500">
                      {formatDuration(track.duration)}
                    </span>
                  </div>
                </div>
              </div>

              {/* Action Menu */}
              <div className="relative flex-shrink-0">
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    setActiveMenuTrackId(activeMenuTrackId === track.id ? null : track.id);
                  }}
                  className="p-2 rounded-xl text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
                >
                  <MoreVertical className="w-5 h-5" />
                </button>

                {activeMenuTrackId === track.id && (
                  <div
                    className="absolute right-0 top-10 w-48 bg-dark-800 border border-dark-600 rounded-xl shadow-2xl z-50 py-1 text-left text-xs"
                    onClick={(e) => e.stopPropagation()}
                  >
                    <button
                      onClick={() => handleEditClick(track)}
                      className="w-full px-3 py-2.5 text-gray-300 hover:bg-dark-700 hover:text-white flex items-center gap-2"
                    >
                      <Edit2 className="w-4 h-4" />
                      <span>Edit Metadata</span>
                    </button>

                    <button
                      onClick={() => handleExportMp3(track)}
                      className="w-full px-3 py-2.5 text-gray-300 hover:bg-dark-700 hover:text-white flex items-center gap-2"
                    >
                      <Download className="w-4 h-4 text-brand-green" />
                      <span>Export MP3 File</span>
                    </button>

                    {playlists.length > 0 && (
                      <div className="border-t border-dark-700 my-1 py-1">
                        <p className="px-3 py-1 text-[10px] uppercase font-bold text-gray-400">
                          Add to Playlist
                        </p>
                        {playlists.map((pl) => (
                          <button
                            key={pl.id}
                            onClick={() => handleAddToPlaylist(pl.id, track.id)}
                            className="w-full px-3 py-2 text-gray-300 hover:bg-dark-700 hover:text-white flex items-center gap-2 truncate"
                          >
                            <Plus className="w-4 h-4 text-brand-green" />
                            <span className="truncate">{pl.name}</span>
                          </button>
                        ))}
                      </div>
                    )}

                    <div className="border-t border-dark-700 mt-1">
                      <button
                        onClick={() => handleDelete(track.id)}
                        className="w-full px-3 py-2.5 text-brand-rose hover:bg-brand-rose/10 flex items-center gap-2"
                      >
                        <Trash2 className="w-4 h-4" />
                        <span>Delete Track</span>
                      </button>
                    </div>
                  </div>
                )}
              </div>
            </div>
          );
        })}
      </div>

      {/* Desktop Table View (hidden md:table) */}
      <table className="hidden md:table w-full text-left border-collapse">
        <thead>
          <tr className="border-b border-dark-700 text-xs font-bold text-gray-400 uppercase tracking-wider">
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
            const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

            return (
              <tr
                key={track.id}
                onDoubleClick={() => setQueueAndPlay(tracks, index)}
                className={`group hover:bg-dark-800/80 transition-colors ${
                  isCurrent ? 'bg-brand-green/5 text-brand-green' : 'text-gray-300'
                }`}
              >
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
                      <p className={`font-semibold truncate ${isCurrent ? 'text-brand-green' : 'text-white'}`}>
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
                    onClick={() =>
                      setActiveMenuTrackId(activeMenuTrackId === track.id ? null : track.id)
                    }
                    className="p-1.5 rounded-lg text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
                  >
                    <MoreVertical className="w-4 h-4" />
                  </button>

                  {/* Dropdown Popup */}
                  {activeMenuTrackId === track.id && (
                    <div
                      className="absolute right-6 top-10 w-48 bg-dark-800 border border-dark-600 rounded-xl shadow-2xl z-50 py-1 text-left text-xs animate-in fade-in zoom-in-95 duration-150"
                      onMouseLeave={() => setActiveMenuTrackId(null)}
                    >
                      <button
                        onClick={() => handleEditClick(track)}
                        className="w-full px-3 py-2 text-gray-300 hover:bg-dark-700 hover:text-white flex items-center gap-2"
                      >
                        <Edit2 className="w-3.5 h-3.5" />
                        <span>Edit Metadata</span>
                      </button>

                      <button
                        onClick={() => handleExportMp3(track)}
                        className="w-full px-3 py-2 text-gray-300 hover:bg-dark-700 hover:text-white flex items-center gap-2"
                      >
                        <Download className="w-3.5 h-3.5 text-brand-green" />
                        <span>Export MP3 File</span>
                      </button>

                      {playlists.length > 0 && (
                        <div className="border-t border-dark-700 my-1 py-1">
                          <p className="px-3 py-1 text-[10px] uppercase font-bold text-gray-400">
                            Add to Playlist
                          </p>
                          {playlists.map((pl) => (
                            <button
                              key={pl.id}
                              onClick={() => handleAddToPlaylist(pl.id, track.id)}
                              className="w-full px-3 py-1.5 text-gray-300 hover:bg-dark-700 hover:text-white flex items-center gap-2 truncate"
                            >
                              <Plus className="w-3.5 h-3.5 text-brand-green" />
                              <span className="truncate">{pl.name}</span>
                            </button>
                          ))}
                        </div>
                      )}

                      <div className="border-t border-dark-700 mt-1">
                        <button
                          onClick={() => handleDelete(track.id)}
                          className="w-full px-3 py-2 text-brand-rose hover:bg-brand-rose/10 flex items-center gap-2"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                          <span>Delete Track</span>
                        </button>
                      </div>
                    </div>
                  )}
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
    </div>
  );
};
