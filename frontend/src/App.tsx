import React, { useEffect, useState, useCallback } from 'react';
import { Navbar } from './components/Navbar';
import { Sidebar } from './components/Sidebar';
import { TrackList } from './components/TrackList';
import { PlaylistView } from './components/PlaylistView';
import { Player } from './components/Player';
import { ExpandedPlayer } from './components/ExpandedPlayer';
import { DownloadModal } from './components/DownloadModal';

import { Track, Playlist } from './types';
import { api } from './services/api';
import { useDownloadStore } from './store/useDownloadStore';

export const App: React.FC = () => {
  const [tracks, setTracks] = useState<Track[]>([]);
  const [playlists, setPlaylists] = useState<Playlist[]>([]);
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');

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
    const unsubscribe = api.subscribeDownloadProgress((progressData) => {
      updateProgress(progressData);
      if (progressData.status === 'completed') {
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

  const selectedPlaylist = playlists.find((p) => p.id === selectedPlaylistId);

  return (
    <div className="flex flex-col h-screen w-screen bg-dark-900 text-white overflow-hidden">
      {/* Top Header */}
      <Navbar searchQuery={searchQuery} setSearchQuery={setSearchQuery} />

      {/* Main Body */}
      <div className="flex-1 flex min-h-0 overflow-hidden">
        {/* Left Sidebar */}
        <Sidebar
          playlists={playlists}
          selectedPlaylistId={selectedPlaylistId}
          onSelectPlaylist={setSelectedPlaylistId}
          onCreatePlaylist={handleCreatePlaylist}
          onDeletePlaylist={handleDeletePlaylist}
        />

        {/* Content Panel */}
        <main className="flex-1 flex flex-col min-w-0 bg-dark-900/50 relative overflow-hidden">
          {selectedPlaylistId && selectedPlaylist ? (
            <PlaylistView playlist={selectedPlaylist} onRefresh={fetchTracks} />
          ) : (
            <TrackList tracks={tracks} playlists={playlists} onRefresh={fetchTracks} />
          )}
        </main>
      </div>

      {/* Bottom Audio Player Bar */}
      <Player />

      {/* Full-Screen Glassmorphic Player View Modal */}
      <ExpandedPlayer />

      {/* Download URL Modal with WebSocket progress */}
      <DownloadModal playlists={playlists} onDownloadStarted={fetchTracks} />
    </div>
  );
};

export default App;
