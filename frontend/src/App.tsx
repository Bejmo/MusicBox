import React, { useEffect, useState, useCallback } from 'react';
import { Navbar } from './components/Navbar';
import { Sidebar } from './components/Sidebar';
import { TrackList } from './components/TrackList';
import { PlaylistView } from './components/PlaylistView';
import { Player } from './components/Player';
import { ExpandedPlayer } from './components/ExpandedPlayer';
import { DownloadModal } from './components/DownloadModal';
import { SettingsModal } from './components/SettingsModal';
import { MobileTabBar, MobileTab } from './components/MobileTabBar';

import { Track, Playlist } from './types';
import { api } from './services/api';
import { useDownloadStore } from './store/useDownloadStore';
import { Disc3, Plus, Trash2 } from 'lucide-react';

export const App: React.FC = () => {
  const [tracks, setTracks] = useState<Track[]>([]);
  const [playlists, setPlaylists] = useState<Playlist[]>([]);
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [mobileActiveTab, setMobileActiveTab] = useState<MobileTab>('library');
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [isCreatingMobilePl, setIsCreatingMobilePl] = useState(false);
  const [isSettingsOpen, setIsSettingsOpen] = useState(false);

  const { updateProgress } = useDownloadStore();

  const fetchTracks = useCallback(async () => {
    try {
      const data = await api.getTracks(searchQuery);
      setTracks(data);
    } catch (e) {
      console.error('Failed to fetch tracks:', e);
    }
  }, [searchQuery]);

  const fetchPlaylists = useCallback(async () => {
    try {
      const data = await api.getPlaylists();
      setPlaylists(data);
    } catch (e) {
      console.error('Failed to fetch playlists:', e);
    }
  }, []);

  // Initial load & search debounce
  useEffect(() => {
    fetchTracks();
    fetchPlaylists();
  }, [fetchTracks, fetchPlaylists]);

  // Subscribe to real-time download WebSocket progress
  useEffect(() => {
    const unsubscribe = api.subscribeDownloadProgress(async (progressData) => {
      updateProgress(progressData);
      if (progressData.status === 'completed') {
        if (progressData.video_id) {
          await api.syncBackendTrackToDevice(progressData.video_id);
        }
        fetchTracks();
        fetchPlaylists();
      }
    });
    return unsubscribe;
  }, [updateProgress, fetchTracks, fetchPlaylists]);

  const handleCreatePlaylist = async (name: string) => {
    try {
      await api.createPlaylist(name);
      fetchPlaylists();
      setNewPlaylistName('');
      setIsCreatingMobilePl(false);
    } catch (e) {
      console.error('Failed to create playlist:', e);
    }
  };

  const handleDeletePlaylist = async (id: string) => {
    try {
      await api.deletePlaylist(id);
      if (selectedPlaylistId === id) {
        setSelectedPlaylistId(null);
      }
      fetchPlaylists();
    } catch (e) {
      console.error('Failed to delete playlist:', e);
    }
  };

  const handleTabChange = (tab: MobileTab) => {
    setMobileActiveTab(tab);
    if (tab === 'library') {
      setSelectedPlaylistId(null);
    }
  };

  const selectedPlaylist = playlists.find((p) => p.id === selectedPlaylistId);

  return (
    <div className="flex flex-col h-screen w-screen bg-dark-900 text-white overflow-hidden select-none">
      {/* Top Header */}
      <Navbar
        searchQuery={searchQuery}
        setSearchQuery={setSearchQuery}
        onOpenSettings={() => setIsSettingsOpen(true)}
      />

      {/* Main Body */}
      <div className="flex-1 flex min-h-0 overflow-hidden">
        {/* Left Sidebar (Desktop) */}
        <Sidebar
          playlists={playlists}
          selectedPlaylistId={selectedPlaylistId}
          onSelectPlaylist={(id) => {
            setSelectedPlaylistId(id);
            if (id === null) setMobileActiveTab('library');
          }}
          onCreatePlaylist={handleCreatePlaylist}
          onDeletePlaylist={handleDeletePlaylist}
        />

        {/* Content Panel */}
        <main className="flex-1 flex flex-col min-w-0 bg-dark-900/50 relative overflow-hidden">
          {/* Mobile Playlists View Tab */}
          {mobileActiveTab === 'playlists' && !selectedPlaylistId ? (
            <div className="flex-1 overflow-y-auto p-4 md:hidden pb-24">
              <div className="flex items-center justify-between mb-4">
                <h3 className="text-base font-extrabold text-white">Playlists</h3>
                <button
                  onClick={() => setIsCreatingMobilePl(!isCreatingMobilePl)}
                  className="px-3 py-1.5 bg-brand-green/10 text-brand-green border border-brand-green/20 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95"
                >
                  <Plus className="w-4 h-4" />
                  <span>New Playlist</span>
                </button>
              </div>

              {isCreatingMobilePl && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (newPlaylistName.trim()) handleCreatePlaylist(newPlaylistName.trim());
                  }}
                  className="mb-4 flex items-center gap-2"
                >
                  <input
                    type="text"
                    autoFocus
                    placeholder="Playlist name..."
                    value={newPlaylistName}
                    onChange={(e) => setNewPlaylistName(e.target.value)}
                    className="flex-1 px-3 py-2 bg-dark-800 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green"
                  />
                  <button
                    type="submit"
                    className="px-3 py-2 bg-brand-green text-black font-bold rounded-xl text-xs"
                  >
                    Add
                  </button>
                </form>
              )}

              <div className="space-y-2">
                {playlists.length === 0 ? (
                  <p className="text-xs text-gray-500 italic py-4 text-center">No playlists created yet.</p>
                ) : (
                  playlists.map((playlist) => (
                    <div
                      key={playlist.id}
                      onClick={() => setSelectedPlaylistId(playlist.id)}
                      className="p-3 bg-dark-800/80 border border-dark-700 rounded-2xl flex items-center justify-between active:bg-dark-700 transition-colors"
                    >
                      <div className="flex items-center gap-3">
                        <div className="w-10 h-10 rounded-xl bg-dark-700 flex items-center justify-center text-brand-green">
                          <Disc3 className="w-5 h-5" />
                        </div>
                        <div>
                          <h4 className="text-sm font-bold text-white">{playlist.name}</h4>
                          <p className="text-xs text-gray-400 font-mono">{playlist.track_count} tracks</p>
                        </div>
                      </div>

                      <button
                        onClick={(e) => {
                          e.stopPropagation();
                          if (confirm(`Delete playlist "${playlist.name}"?`)) {
                            handleDeletePlaylist(playlist.id);
                          }
                        }}
                        className="p-2 text-gray-500 hover:text-brand-rose active:scale-95"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </div>
          ) : selectedPlaylistId && selectedPlaylist ? (
            <PlaylistView playlist={selectedPlaylist} onRefresh={fetchTracks} />
          ) : (
            <TrackList tracks={tracks} playlists={playlists} onRefresh={fetchTracks} />
          )}
        </main>
      </div>

      {/* Bottom Audio Player Bar */}
      <Player />

      {/* Mobile Fixed Bottom Tab Bar */}
      <MobileTabBar
        activeTab={mobileActiveTab}
        setActiveTab={handleTabChange}
        playlistCount={playlists.length}
        onOpenSettings={() => setIsSettingsOpen(true)}
      />

      {/* Full-Screen Glassmorphic Player View Modal */}
      <ExpandedPlayer />

      {/* Download URL Modal with WebSocket progress */}
      <DownloadModal playlists={playlists} onDownloadStarted={fetchTracks} />

      {/* Settings Modal */}
      <SettingsModal isOpen={isSettingsOpen} onClose={() => setIsSettingsOpen(false)} />
    </div>
  );
};

export default App;
