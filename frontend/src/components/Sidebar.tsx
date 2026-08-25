import React, { useState } from 'react';
import { Library, Plus, Disc3, Radio, Trash2, FolderOutput } from 'lucide-react';
import { Playlist } from '../types';

interface SidebarProps {
  playlists: Playlist[];
  selectedPlaylistId: string | null;
  onSelectPlaylist: (id: string | null) => void;
  onCreatePlaylist: (name: string) => void;
  onDeletePlaylist: (id: string) => void;
}

export const Sidebar: React.FC<SidebarProps> = ({
  playlists,
  selectedPlaylistId,
  onSelectPlaylist,
  onCreatePlaylist,
  onDeletePlaylist,
}) => {
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [isCreating, setIsCreating] = useState(false);

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newPlaylistName.trim()) return;
    onCreatePlaylist(newPlaylistName.trim());
    setNewPlaylistName('');
    setIsCreating(false);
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
          <span>Playlists</span>
          <button
            onClick={() => setIsCreating(!isCreating)}
            className="p-1 hover:bg-dark-800 rounded-lg text-gray-300 hover:text-white transition-colors"
            title="Create Playlist"
          >
            <Plus className="w-4 h-4" />
          </button>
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
          {playlists.length === 0 ? (
            <p className="text-xs text-gray-500 italic px-2 py-4 text-center">No playlists created yet.</p>
          ) : (
            playlists.map((playlist) => {
              const isSelected = selectedPlaylistId === playlist.id;
              return (
                <div
                  key={playlist.id}
                  onClick={() => onSelectPlaylist(playlist.id)}
                  className={`group flex items-center justify-between px-3 py-2 rounded-xl text-sm transition-all cursor-pointer ${
                    isSelected
                      ? 'bg-dark-700 text-white font-medium shadow-sm'
                      : 'text-gray-400 hover:text-white hover:bg-dark-800/60'
                  }`}
                >
                  <div className="flex items-center gap-2.5 min-w-0">
                    <Disc3 className={`w-4 h-4 flex-shrink-0 ${isSelected ? 'text-brand-green' : 'text-gray-500'}`} />
                    <span className="truncate">{playlist.name}</span>
                  </div>

                  <div className="flex items-center gap-1">
                    <span className="text-[11px] text-gray-500 font-mono px-1.5 py-0.5 rounded bg-dark-800">
                      {playlist.track_count}
                    </span>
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
