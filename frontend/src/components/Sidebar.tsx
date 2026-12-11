import React, { useState } from 'react';
import { Library, Plus, Disc3, Trash2, FolderOutput, X } from 'lucide-react';
import { Playlist, Track } from '../types';
import { getCoverArtUrl } from '../services/api';

interface SidebarProps {
  playlists: Playlist[];
  tracks?: Track[];
  searchQuery?: string;
  selectedPlaylistId: string | null;
  onSelectPlaylist: (id: string | null) => void;
  onCreatePlaylist: (name: string) => void;
  onDeletePlaylist: (id: string) => void;
  onBatchDeletePlaylists?: (ids: string[]) => void;
}

export const Sidebar: React.FC<SidebarProps> = ({
  playlists,
  tracks = [],
  searchQuery = '',
  selectedPlaylistId,
  onSelectPlaylist,
  onCreatePlaylist,
  onDeletePlaylist,
  onBatchDeletePlaylists,
}) => {
  const [selectedPlaylistIds, setSelectedPlaylistIds] = useState<string[]>([]);
  const [isSelectMode, setIsSelectMode] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [isCreating, setIsCreating] = useState(false);

  const displayedPlaylists = playlists.filter((p) =>
    p.name.toLowerCase().includes((searchQuery || '').toLowerCase())
  );

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newPlaylistName.trim()) return;
    onCreatePlaylist(newPlaylistName.trim());
    setNewPlaylistName('');
    setIsCreating(false);
  };

  const toggleSelectPlaylist = (id: string) => {
    if (selectedPlaylistIds.includes(id)) {
      setSelectedPlaylistIds(selectedPlaylistIds.filter((pId) => pId !== id));
    } else {
      setSelectedPlaylistIds([...selectedPlaylistIds, id]);
    }
  };

  const handleBatchDelete = () => {
    if (selectedPlaylistIds.length === 0) return;
    if (onBatchDeletePlaylists) {
      onBatchDeletePlaylists(selectedPlaylistIds);
    } else {
      selectedPlaylistIds.forEach((id) => onDeletePlaylist(id));
    }
    setSelectedPlaylistIds([]);
    setIsSelectMode(false);
  };

  return (
    <aside className="hidden md:flex w-64 border-r border-dark-700 bg-dark-900 flex-col h-[calc(100vh-4rem-5rem)] select-none">
      {/* Navigation section */}
      <div className="p-4 space-y-1">
        <button
          onClick={() => onSelectPlaylist(null)}
          className={`w-full flex items-center gap-3 px-3 py-2.5 rounded-xl font-medium text-sm transition-all ${
            selectedPlaylistId === null
              ? 'bg-brand-green/10 text-brand-green border border-brand-green/20'
              : 'text-gray-400 hover:text-white hover:bg-dark-800'
          }`}
        >
          <Library className="w-5 h-5" />
          <span>All Downloads</span>
        </button>
      </div>

      <hr className="border-dark-700 mx-4 my-2" />

      {/* Playlists section */}
      <div className="flex-1 flex flex-col min-h-0 px-4">
        <div className="flex items-center justify-between py-2 text-xs font-semibold text-gray-400 uppercase tracking-wider">
          <div className="flex items-center gap-2">
            <span>Playlists</span>
            {selectedPlaylistIds.length > 0 && (
              <span className="text-[10px] text-brand-green font-mono font-bold">
                ({selectedPlaylistIds.length})
              </span>
            )}
          </div>

          <div className="flex items-center gap-1">
            {selectedPlaylistIds.length > 0 ? (
              <div className="flex items-center gap-1">
                <button
                  onClick={handleBatchDelete}
                  className="p-1 text-brand-rose hover:bg-brand-rose/20 rounded transition-colors"
                  title={`Eliminar ${selectedPlaylistIds.length} playlists`}
                >
                  <Trash2 className="w-4 h-4" />
                </button>
                <button
                  onClick={() => {
                    setSelectedPlaylistIds([]);
                    setIsSelectMode(false);
                  }}
                  className="p-1 text-gray-400 hover:text-white rounded"
                  title="Cancelar selección"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            ) : (
              <button
                onClick={() => setIsCreating(!isCreating)}
                className="p-1 hover:bg-dark-800 rounded-lg text-gray-300 hover:text-white transition-colors"
                title="Create Playlist"
              >
                <Plus className="w-4 h-4" />
              </button>
            )}
          </div>
        </div>

        {/* Create playlist input form */}
        {isCreating && (
          <form onSubmit={handleCreate} className="mb-3">
            <input
              type="text"
              autoFocus
              placeholder="Playlist name..."
              value={newPlaylistName}
              onChange={(e) => setNewPlaylistName(e.target.value)}
              className="w-full px-3 py-1.5 bg-dark-800 border border-dark-600 rounded-lg text-xs text-white focus:outline-none focus:border-brand-green"
            />
          </form>
        )}

        {/* Playlist list */}
        <div className="flex-1 overflow-y-auto space-y-1 pr-1">
          {displayedPlaylists.length === 0 ? (
            <p className="text-xs text-gray-500 italic px-2 py-4 text-center">
              {searchQuery ? 'No playlists found.' : 'No playlists created yet.'}
            </p>
          ) : (
            displayedPlaylists.map((playlist) => {
              const isSelected = selectedPlaylistId === playlist.id;
              const isChecked = selectedPlaylistIds.includes(playlist.id);
              const firstTrackId = playlist.track_ids && playlist.track_ids.length > 0 ? playlist.track_ids[0] : null;
              const firstTrack = firstTrackId ? tracks.find((t) => t.id === firstTrackId) : null;
              const coverUrl = firstTrack ? getCoverArtUrl(firstTrack.id, firstTrack) : null;

              return (
                <div
                  key={playlist.id}
                  onContextMenu={(e) => {
                    e.preventDefault();
                    setIsSelectMode(true);
                    toggleSelectPlaylist(playlist.id);
                  }}
                  onClick={() => {
                    if (isSelectMode || selectedPlaylistIds.length > 0) {
                      toggleSelectPlaylist(playlist.id);
                    } else {
                      onSelectPlaylist(playlist.id);
                    }
                  }}
                  className={`group flex items-center justify-between px-2.5 py-2 rounded-xl text-sm transition-all cursor-pointer ${
                    isChecked
                      ? 'bg-brand-green/15 text-white font-medium border border-brand-green/40'
                      : isSelected
                      ? 'bg-dark-700 text-white font-medium shadow-sm'
                      : 'text-gray-400 hover:text-white hover:bg-dark-800/60'
                  }`}
                >
                  <div className="flex items-center gap-2.5 min-w-0 flex-1">
                    {(isSelectMode || selectedPlaylistIds.length > 0) && (
                      <input
                        type="checkbox"
                        checked={isChecked}
                        onChange={() => toggleSelectPlaylist(playlist.id)}
                        className="w-3.5 h-3.5 rounded border-dark-600 text-brand-green focus:ring-brand-green bg-dark-900 cursor-pointer"
                      />
                    )}
                    <div className="w-6 h-6 rounded-md bg-dark-800 overflow-hidden flex-shrink-0 flex items-center justify-center border border-dark-700">
                      {coverUrl ? (
                        <img src={coverUrl} alt={playlist.name} className="w-full h-full object-cover" />
                      ) : (
                        <Disc3 className={`w-3.5 h-3.5 ${isSelected || isChecked ? 'text-brand-green' : 'text-gray-500'}`} />
                      )}
                    </div>
                    <span className="truncate">{playlist.name}</span>
                  </div>

                  <div className="flex items-center gap-1">
                    <span className="text-[11px] text-gray-500 font-mono px-1.5 py-0.5 rounded bg-dark-800">
                      {playlist.track_count}
                    </span>
                    {!isSelectMode && (
                      <button
                        onClick={(e) => {
                          e.stopPropagation();
                          if (confirm(`Delete playlist "${playlist.name}"?`)) {
                            onDeletePlaylist(playlist.id);
                          }
                        }}
                        className="opacity-0 group-hover:opacity-100 p-1 hover:text-brand-rose transition-opacity"
                        title="Delete Playlist"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>

      {/* Footer Info Box */}
      <div className="p-4 m-3 rounded-2xl glass-card border border-dark-700">
        <div className="flex items-center gap-2 text-xs font-semibold text-brand-green mb-1">
          <FolderOutput className="w-4 h-4" />
          <span>AIMP Compatible</span>
        </div>
        <p className="text-[11px] text-gray-400 leading-relaxed">
          Export playlists directly to <span className="text-gray-200 font-mono">.m3u8</span> format to stream on AIMP or VLC.
        </p>
      </div>
    </aside>
  );
};
