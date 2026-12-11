import React, { useEffect, useState, useCallback } from 'react';
import { Navbar } from './components/Navbar';
import { Sidebar } from './components/Sidebar';
import { TrackList } from './components/TrackList';
import { PlaylistView } from './components/PlaylistView';
import { Player } from './components/Player';
import { ExpandedPlayer } from './components/ExpandedPlayer';
import { CreateOrImportPlaylistModal } from './components/CreateOrImportPlaylistModal';
import { DownloadModal } from './components/DownloadModal';
import { SettingsModal } from './components/SettingsModal';
import { MobileTabBar, MobileTab } from './components/MobileTabBar';
import { PullToRefresh } from './components/PullToRefresh';

import { Track, Playlist } from './types';
import { api, getCoverArtUrl } from './services/api';
import { useDownloadStore } from './store/useDownloadStore';
import { usePlayerStore } from './store/usePlayerStore';
import { Disc3, Plus, Trash2, X } from 'lucide-react';

const MobilePlaylistCardItem: React.FC<{
  playlist: Playlist;
  tracks: Track[];
  isSelected: boolean;
  selectedCount: number;
  onToggleSelect: (id: string) => void;
  onOpenPlaylist: (id: string) => void;
  onDeletePlaylistRequest: (id: string) => void;
}> = ({
  playlist,
  tracks,
  isSelected,
  selectedCount,
  onToggleSelect,
  onOpenPlaylist,
  onDeletePlaylistRequest,
}) => {
  const timerRef = React.useRef<NodeJS.Timeout | null>(null);
  const isLongPressRef = React.useRef(false);
  const startPosRef = React.useRef<{ x: number; y: number } | null>(null);

  const firstTrackId = playlist.track_ids && playlist.track_ids.length > 0 ? playlist.track_ids[0] : null;
  const firstTrack = firstTrackId ? tracks.find((t) => t.id === firstTrackId) : null;
  const coverUrl = firstTrack ? getCoverArtUrl(firstTrack.id, firstTrack) : null;

  const handleTouchStart = (e: React.TouchEvent) => {
    isLongPressRef.current = false;
    if (e.touches.length > 0) {
      startPosRef.current = { x: e.touches[0].clientX, y: e.touches[0].clientY };
    }
    if (timerRef.current) clearTimeout(timerRef.current);
    timerRef.current = setTimeout(() => {
      isLongPressRef.current = true;
      onToggleSelect(playlist.id);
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
      onToggleSelect(playlist.id);
    } else {
      onOpenPlaylist(playlist.id);
    }
  };

  return (
    <div
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
      onTouchMove={handleTouchMove}
      onClick={handleClick}
      onContextMenu={(e) => {
        e.preventDefault();
        onToggleSelect(playlist.id);
      }}
      className={`p-3 border rounded-2xl flex items-center justify-between active:scale-[0.98] transition-all cursor-pointer ${
        isSelected
          ? 'bg-brand-green/15 border-brand-green/50 shadow-md'
          : 'bg-dark-800/80 border-dark-700/60'
      }`}
    >
      {selectedCount > 0 && (
        <div
          onClick={(e) => {
            e.stopPropagation();
            onToggleSelect(playlist.id);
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

      <div className="flex items-center gap-3 min-w-0 flex-1 ml-1">
        <div className="w-12 h-12 rounded-xl bg-dark-700 overflow-hidden flex-shrink-0 flex items-center justify-center border border-dark-600 shadow-md">
          {coverUrl ? (
            <img src={coverUrl} alt={playlist.name} className="w-full h-full object-cover" />
          ) : (
            <Disc3 className={`w-6 h-6 ${isSelected ? 'text-brand-green' : 'text-brand-green/80'}`} />
          )}
        </div>
        <div className="min-w-0 flex-1">
          <h4 className={`text-sm font-bold truncate ${isSelected ? 'text-brand-green' : 'text-white'}`}>
            {playlist.name}
          </h4>
          <p className="text-xs text-gray-400 font-mono">{playlist.track_ids?.length || 0} canciones</p>
        </div>
      </div>

      <button
        onClick={(e) => {
          e.stopPropagation();
          onDeletePlaylistRequest(playlist.id);
        }}
        className="p-2 text-gray-500 hover:text-brand-rose active:scale-95"
      >
        <Trash2 className="w-4 h-4" />
      </button>
    </div>
  );
};

export const App: React.FC = () => {
  const [tracks, setTracks] = useState<Track[]>([]);
  const [playlists, setPlaylists] = useState<Playlist[]>([]);
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [mobileActiveTab, setMobileActiveTab] = useState<MobileTab>('library');
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [isCreatingMobilePl, setIsCreatingMobilePl] = useState(false);
  const [isSettingsOpen, setIsSettingsOpen] = useState(false);

  const { updateProgress, isModalOpen } = useDownloadStore();
  const { isExpanded } = usePlayerStore();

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

  // Push state history when player or modals open so browser/android back gesture works
  useEffect(() => {
    if (isExpanded) {
      window.history.pushState({ modal: 'expandedPlayer' }, '');
    }
  }, [isExpanded]);

  useEffect(() => {
    if (isModalOpen) {
      window.history.pushState({ modal: 'downloadModal' }, '');
    }
  }, [isModalOpen]);

  const searchInputRef = React.useRef<HTMLInputElement>(null);
  const hasPushedSearchState = React.useRef(false);

  useEffect(() => {
    if (searchQuery.trim() && !hasPushedSearchState.current) {
      hasPushedSearchState.current = true;
      window.history.pushState({ modal: 'searchQuery' }, '');
    } else if (!searchQuery.trim()) {
      hasPushedSearchState.current = false;
    }
  }, [searchQuery]);

  // Clear search bar and blur keyboard whenever opening a playlist
  useEffect(() => {
    if (selectedPlaylistId) {
      setSearchQuery('');
      hasPushedSearchState.current = false;
      (document.activeElement as HTMLElement)?.blur();
      searchInputRef.current?.blur();
    }
  }, [selectedPlaylistId]);

  // Handle Android Hardware Back Button & Browser Back gesture
  useEffect(() => {
    const handlePopState = () => {
      const pState = usePlayerStore.getState();
      if (pState.isExpanded) {
        pState.toggleExpanded();
        return;
      }

      const dState = useDownloadStore.getState();
      if (dState.isPopoverOpen) {
        dState.closePopover();
        return;
      }
      if (dState.isModalOpen) {
        dState.closeModal();
        return;
      }

      if (searchQuery) {
        setSearchQuery('');
        hasPushedSearchState.current = false;
        (document.activeElement as HTMLElement)?.blur();
        searchInputRef.current?.blur();
        return;
      }

      if (selectedPlaylistId) {
        setSelectedPlaylistId(null);
        return;
      }

      if (isSettingsOpen) {
        setIsSettingsOpen(false);
        return;
      }

      if (document.activeElement === searchInputRef.current || document.activeElement?.tagName === 'INPUT') {
        (document.activeElement as HTMLElement)?.blur();
        searchInputRef.current?.blur();
        return;
      }
    };

    window.addEventListener('popstate', handlePopState);

    let capListener: any = null;
    import('@capacitor/app')
      .then(({ App: CapApp }) => {
        CapApp.addListener('backButton', () => {
          const pState = usePlayerStore.getState();
          if (pState.isExpanded) {
            pState.toggleExpanded();
            return;
          }

          const dState = useDownloadStore.getState();
          if (dState.isPopoverOpen) {
            dState.closePopover();
            return;
          }
          if (dState.isModalOpen) {
            dState.closeModal();
            return;
          }

          if (searchQuery) {
            setSearchQuery('');
            hasPushedSearchState.current = false;
            (document.activeElement as HTMLElement)?.blur();
            searchInputRef.current?.blur();
            return;
          }

          if (selectedPlaylistId) {
            setSelectedPlaylistId(null);
            return;
          }

          if (isSettingsOpen) {
            setIsSettingsOpen(false);
            return;
          }

          if (document.activeElement === searchInputRef.current || document.activeElement?.tagName === 'INPUT') {
            (document.activeElement as HTMLElement)?.blur();
            searchInputRef.current?.blur();
            return;
          }

          CapApp.minimizeApp();
        }).then((l) => {
          capListener = l;
        });
      })
      .catch(() => {});

    return () => {
      window.removeEventListener('popstate', handlePopState);
      if (capListener && capListener.remove) {
        capListener.remove();
      }
    };
  }, [searchQuery, selectedPlaylistId, isSettingsOpen]);

  const syncPlayingPlaylistQueue = useCallback(async () => {
    const { playingPlaylistId, addToQueue } = usePlayerStore.getState();
    if (!playingPlaylistId) return;
    try {
      const playlistTracks = await api.getPlaylistTracks(playingPlaylistId);
      playlistTracks.forEach((track) => addToQueue(track));
    } catch (e) {
      console.error('Failed to sync playing playlist queue:', e);
    }
  }, []);

  // Subscribe to real-time download WebSocket progress
  useEffect(() => {
    const unsubscribe = api.subscribeDownloadProgress(async (progressData) => {
      if (progressData.status === 'playlist_completed' && progressData.playlist_id) {
        useDownloadStore.getState().finishPlaylistDownload(progressData.playlist_id);
        fetchTracks();
        fetchPlaylists();
        return;
      }
      updateProgress(progressData);
      if (progressData.status === 'completed' || progressData.status === 'already_downloaded') {
        fetchTracks();
        fetchPlaylists();
        syncPlayingPlaylistQueue();
      }
    });
    return unsubscribe;
  }, [updateProgress, fetchTracks, fetchPlaylists, syncPlayingPlaylistQueue]);

  // Listen for custom event 'musicbox_tracks_updated' (fired whenever tracks/playlists sync to mobile storage)
  useEffect(() => {
    const handleTracksUpdated = () => {
      fetchTracks();
      fetchPlaylists();
      syncPlayingPlaylistQueue();
    };

    window.addEventListener('musicbox_tracks_updated', handleTracksUpdated);
    return () => {
      window.removeEventListener('musicbox_tracks_updated', handleTracksUpdated);
    };
  }, [fetchTracks, fetchPlaylists]);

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

  const mainScrollRef = React.useRef<HTMLDivElement>(null);
  const isProgrammaticScroll = React.useRef(false);

  const scrollToTab = useCallback((tab: MobileTab) => {
    const tabs: MobileTab[] = ['library', 'playlists', 'settings'];
    const index = tabs.indexOf(tab);
    if (index !== -1 && mainScrollRef.current) {
      isProgrammaticScroll.current = true;
      mainScrollRef.current.scrollLeft = index * mainScrollRef.current.clientWidth;
      setTimeout(() => {
        isProgrammaticScroll.current = false;
      }, 50);
    }
  }, []);

  const handleScroll = () => {
    if (!mainScrollRef.current || isProgrammaticScroll.current) return;
    const { scrollLeft, clientWidth } = mainScrollRef.current;
    if (clientWidth === 0) return;
    const pageIndex = Math.round(scrollLeft / clientWidth);
    const tabs: MobileTab[] = ['library', 'playlists', 'settings'];
    const newTab = tabs[pageIndex];
    if (newTab && newTab !== (isSettingsOpen ? 'settings' : mobileActiveTab)) {
      setMobileActiveTab(newTab);
      setIsSettingsOpen(newTab === 'settings');
    }
  };

  useEffect(() => {
    const handleResize = () => {
      if (!mainScrollRef.current) return;
      const tabs: MobileTab[] = ['library', 'playlists', 'settings'];
      const activeTabName = isSettingsOpen ? 'settings' : mobileActiveTab;
      const activeIndex = tabs.indexOf(activeTabName);
      if (activeIndex > 0) {
        mainScrollRef.current.scrollLeft = activeIndex * mainScrollRef.current.clientWidth;
      }
    };
    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, [mobileActiveTab, isSettingsOpen]);

  const handleTabChange = (tab: MobileTab) => {
    setMobileActiveTab(tab);
    fetchTracks();
    fetchPlaylists();

    // Always clear search query and blur input when navigating menu tabs
    setSearchQuery('');
    hasPushedSearchState.current = false;
    (document.activeElement as HTMLElement)?.blur();
    searchInputRef.current?.blur();

    if (tab === 'settings') {
      setIsSettingsOpen(true);
      setSelectedPlaylistId(null);
      setSelectedPlaylistIds([]);
    } else {
      setIsSettingsOpen(false);
    }

    if (tab === 'playlists') {
      setSelectedPlaylistId(null);
      setSelectedPlaylistIds([]);
    }

    if (tab === 'library') {
      setSelectedPlaylistId(null);
      setSelectedPlaylistIds([]);
    }

    if (tab === 'search') {
      setSearchQuery('');
      setMobileActiveTab('library');
      setSelectedPlaylistId(null);
      setSelectedPlaylistIds([]);
      setIsSettingsOpen(false);
      setTimeout(() => {
        searchInputRef.current?.focus();
      }, 50);
    }

    scrollToTab(tab === 'search' ? 'library' : tab);
  };

  const [selectedPlaylistIds, setSelectedPlaylistIds] = useState<string[]>([]);

  const toggleSelectPlaylist = (id: string) => {
    if (selectedPlaylistIds.includes(id)) {
      setSelectedPlaylistIds(selectedPlaylistIds.filter((pId) => pId !== id));
    } else {
      setSelectedPlaylistIds([...selectedPlaylistIds, id]);
    }
  };

  const toggleSelectAllPlaylists = () => {
    if (selectedPlaylistIds.length === playlists.length) {
      setSelectedPlaylistIds([]);
    } else {
      setSelectedPlaylistIds(playlists.map((p) => p.id));
    }
  };

  // Custom modal state for Playlist Deletion
  const [deleteConfirmPlaylist, setDeleteConfirmPlaylist] = useState<Playlist | null>(null);
  const [deleteConfirmBatchPlaylists, setDeleteConfirmBatchPlaylists] = useState<boolean>(false);

  const handleBatchDeletePlaylistsRequest = () => {
    if (selectedPlaylistIds.length === 0) return;
    setDeleteConfirmBatchPlaylists(true);
  };

  const handleDeletePlaylistRequest = (id: string) => {
    const pl = playlists.find((p) => p.id === id);
    if (pl) setDeleteConfirmPlaylist(pl);
  };

  const executeDeletePlaylist = async (id: string) => {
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

  const executeBatchDeletePlaylists = async () => {
    try {
      for (const id of selectedPlaylistIds) {
        await api.deletePlaylist(id);
      }
      if (selectedPlaylistId && selectedPlaylistIds.includes(selectedPlaylistId)) {
        setSelectedPlaylistId(null);
      }
      setSelectedPlaylistIds([]);
      fetchPlaylists();
    } catch (e) {
      console.error('Failed to batch delete playlists:', e);
    }
  };

  const filteredTracks = tracks.filter(
    (track) =>
      track.title.toLowerCase().includes(searchQuery.toLowerCase()) ||
      track.artist.toLowerCase().includes(searchQuery.toLowerCase()) ||
      (track.album && track.album.toLowerCase().includes(searchQuery.toLowerCase()))
  );

  const filteredPlaylists = playlists.filter((playlist) =>
    playlist.name.toLowerCase().includes(searchQuery.toLowerCase())
  );

  const selectedPlaylist = playlists.find((p) => p.id === selectedPlaylistId);

  return (
    <div className="flex flex-col h-screen w-screen bg-dark-900 text-white overflow-hidden select-none">
      {/* Top Header */}
      <Navbar
        searchQuery={searchQuery}
        setSearchQuery={setSearchQuery}
        onOpenSettings={() => handleTabChange('settings')}
        searchInputRef={searchInputRef}
      />

      {/* Main Body */}
      <div className="flex-1 flex min-h-0 overflow-hidden">
        {/* Left Sidebar (Desktop) */}
        <Sidebar
          playlists={playlists}
          tracks={tracks}
          searchQuery={searchQuery}
          selectedPlaylistId={selectedPlaylistId}
          onSelectPlaylist={(id) => {
            setSelectedPlaylistId(id);
            setSelectedPlaylistIds([]);
            if (id === null) {
              handleTabChange('library');
            } else {
              handleTabChange('playlists');
            }
          }}
          onCreatePlaylist={handleCreatePlaylist}
          onDeletePlaylist={handleDeletePlaylistRequest}
          onBatchDeletePlaylists={(ids) => {
            setSelectedPlaylistIds(ids);
            handleBatchDeletePlaylistsRequest();
          }}
        />

        {/* Content Panel */}
        <main className="flex-1 flex flex-col min-w-0 bg-dark-900/50 relative overflow-hidden">
          {/* Mobile View: Swipeable Horizontal Snap Container (md:hidden) */}
          <div
            ref={mainScrollRef}
            onScroll={handleScroll}
            className="flex-1 flex overflow-x-auto snap-x snap-mandatory no-scrollbar w-full h-full md:hidden"
          >
            {/* Slide 0: Library (TrackList) */}
            <div className="min-w-full w-full h-full flex-shrink-0 snap-center snap-always flex flex-col min-h-0 overflow-hidden">
              <TrackList tracks={filteredTracks} playlists={playlists} onRefresh={fetchTracks} />
            </div>

            {/* Slide 1: Playlists */}
            <div className="min-w-full w-full h-full flex-shrink-0 snap-center snap-always flex flex-col min-h-0 overflow-hidden">
              {selectedPlaylistId && selectedPlaylist ? (
                <PlaylistView
                  playlist={selectedPlaylist}
                  onRefresh={fetchTracks}
                  onDeletePlaylist={handleDeletePlaylistRequest}
                  onBack={() => setSelectedPlaylistId(null)}
                />
              ) : (
                <PullToRefresh onRefresh={async () => { await fetchPlaylists(); await fetchTracks(); }}>
                  <div className="flex-1 overflow-y-auto p-4 pb-24">
                    {/* Header & New Playlist Button */}
                    <div className="flex items-center justify-between mb-4 gap-2">
                      <h3 className="text-base font-extrabold text-white">Playlists</h3>
                      <button
                        onClick={() => setIsCreatingMobilePl(!isCreatingMobilePl)}
                        className="px-3 py-1.5 bg-brand-green/10 text-brand-green border border-brand-green/20 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95"
                      >
                        <Plus className="w-4 h-4" />
                        <span>Nueva Playlist</span>
                      </button>
                    </div>

                    {/* Floating Bottom Selection Bar for Mobile Playlists */}
                    {selectedPlaylistIds.length > 0 && (
                      <div className="fixed bottom-20 left-4 right-4 z-40 bg-dark-800/95 border border-brand-green/40 backdrop-blur-md rounded-2xl p-3 shadow-2xl flex items-center justify-between gap-2 animate-in slide-in-from-bottom-5 duration-200">
                        <div className="flex items-center gap-2">
                          <button
                            onClick={toggleSelectAllPlaylists}
                            className="flex items-center gap-1.5 text-xs text-gray-300 font-bold hover:text-white"
                          >
                            <input
                              type="checkbox"
                              checked={selectedPlaylistIds.length === playlists.length && playlists.length > 0}
                              onChange={toggleSelectAllPlaylists}
                              className="w-4 h-4 rounded border-dark-600 text-brand-green focus:ring-brand-green bg-dark-900 cursor-pointer"
                            />
                            <span className="font-mono text-xs text-brand-green font-bold">
                              {selectedPlaylistIds.length} / {playlists.length}
                            </span>
                          </button>
                        </div>

                        <div className="flex items-center gap-2">
                          <button
                            onClick={handleBatchDeletePlaylistsRequest}
                            className="px-3 py-1.5 bg-brand-rose/20 text-brand-rose border border-brand-rose/40 rounded-xl text-xs font-bold flex items-center gap-1.5 active:scale-95 shadow-sm"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                            <span>Eliminar ({selectedPlaylistIds.length})</span>
                          </button>

                          <button
                            onClick={() => setSelectedPlaylistIds([])}
                            className="p-1.5 text-gray-400 hover:text-white"
                            title="Cancelar selección"
                          >
                            <X className="w-4 h-4" />
                          </button>
                        </div>
                      </div>
                    )}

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
                      {filteredPlaylists.length === 0 ? (
                        <p className="text-xs text-gray-500 italic py-4 text-center">
                          {searchQuery ? 'No playlists found matching search.' : 'No playlists created yet.'}
                        </p>
                      ) : (
                        filteredPlaylists.map((playlist) => {
                          const isSelected = selectedPlaylistIds.includes(playlist.id);

                          return (
                            <MobilePlaylistCardItem
                              key={playlist.id}
                              playlist={playlist}
                              tracks={tracks}
                              isSelected={isSelected}
                              selectedCount={selectedPlaylistIds.length}
                              onToggleSelect={toggleSelectPlaylist}
                              onOpenPlaylist={(id) => {
                                setSelectedPlaylistId(id);
                                setIsSettingsOpen(false);
                              }}
                              onDeletePlaylistRequest={handleDeletePlaylistRequest}
                            />
                          );
                        })
                      )}
                    </div>
                  </div>
                </PullToRefresh>
              )}
            </div>

            {/* Slide 2: Ajustes */}
            <div className="min-w-full w-full h-full flex-shrink-0 snap-center snap-always flex flex-col min-h-0 overflow-hidden">
              <SettingsModal isOpen={true} onClose={() => handleTabChange('library')} />
            </div>
          </div>

          {/* Desktop View: Standard Direct Switching (hidden md:flex) */}
          <div className="hidden md:flex flex-1 flex-col min-h-0 overflow-hidden">
            {isSettingsOpen ? (
              <SettingsModal isOpen={true} onClose={() => setIsSettingsOpen(false)} />
            ) : selectedPlaylistId && selectedPlaylist ? (
              <PlaylistView
                playlist={selectedPlaylist}
                onRefresh={fetchTracks}
                onDeletePlaylist={handleDeletePlaylistRequest}
                onBack={() => setSelectedPlaylistId(null)}
              />
            ) : (
              <TrackList tracks={filteredTracks} playlists={playlists} onRefresh={fetchTracks} />
            )}
          </div>
        </main>

      </div>

      {/* Bottom Audio Player Bar */}
      <Player />

      {/* Mobile Fixed Bottom Tab Bar */}
      <MobileTabBar
        activeTab={isSettingsOpen ? 'settings' : mobileActiveTab}
        setActiveTab={handleTabChange}
        playlistCount={playlists.length}
        trackCount={tracks.length}
        onOpenSettings={() => handleTabChange('settings')}
      />

      {/* Full-Screen Glassmorphic Player View Modal */}
      <ExpandedPlayer />

      <CreateOrImportPlaylistModal
        isOpen={isCreatingMobilePl}
        onClose={() => setIsCreatingMobilePl(false)}
        onCreated={(playlistId) => {
          setSelectedPlaylistId(playlistId);
          setMobileActiveTab('playlists');
          setIsSettingsOpen(false);
          fetchPlaylists();
        }}
      />

      {/* Download URL Modal with WebSocket progress */}
      <DownloadModal playlists={playlists} onDownloadStarted={fetchTracks} />

      {/* Custom Confirmation Modal for Playlist Deletion */}
      {(deleteConfirmPlaylist || deleteConfirmBatchPlaylists) && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-in fade-in duration-200">
          <div className="bg-dark-800/95 border border-brand-rose/40 rounded-3xl max-w-md w-full p-6 shadow-2xl space-y-5 animate-in zoom-in-95 duration-150">
            {/* Icon & Header */}
            <div className="flex items-center gap-3.5">
              <div className="w-12 h-12 rounded-2xl bg-brand-rose/15 border border-brand-rose/30 flex items-center justify-center text-brand-rose flex-shrink-0">
                <Disc3 className="w-6 h-6 stroke-[2.5]" />
              </div>
              <div>
                <h3 className="text-base font-extrabold text-white">¿Eliminar Playlist?</h3>
                <p className="text-xs text-gray-400 mt-0.5">Se borrará la lista de reproducción. Las canciones seguirán guardadas en tu biblioteca.</p>
              </div>
            </div>

            {/* Single Playlist Preview */}
            {deleteConfirmPlaylist && (
              <div className="p-3 bg-dark-900/90 border border-dark-700/80 rounded-2xl flex items-center gap-3">
                <div className="w-12 h-12 rounded-xl bg-dark-700 overflow-hidden flex-shrink-0 border border-dark-600 flex items-center justify-center text-brand-green">
                  <Disc3 className="w-6 h-6" />
                </div>
                <div className="min-w-0 flex-1">
                  <h4 className="text-sm font-bold text-white truncate">{deleteConfirmPlaylist.name}</h4>
                  <p className="text-xs text-gray-400 font-mono mt-0.5">{deleteConfirmPlaylist.track_ids?.length || 0} canciones</p>
                </div>
              </div>
            )}

            {/* Batch Playlists Preview */}
            {deleteConfirmBatchPlaylists && (
              <div className="p-4 bg-dark-900/90 border border-brand-rose/30 rounded-2xl text-center">
                <span className="text-base font-black text-brand-rose font-mono">
                  {selectedPlaylistIds.length} playlists seleccionadas
                </span>
                <p className="text-xs text-gray-400 mt-1">Se borrarán permanentemente.</p>
              </div>
            )}

            {/* Action Buttons */}
            <div className="flex items-center gap-3 pt-2">
              <button
                type="button"
                onClick={() => {
                  setDeleteConfirmPlaylist(null);
                  setDeleteConfirmBatchPlaylists(false);
                }}
                className="flex-1 py-3 bg-dark-700 hover:bg-dark-600 text-gray-300 font-bold rounded-2xl text-xs transition-all active:scale-95"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={async () => {
                  if (deleteConfirmPlaylist) {
                    const id = deleteConfirmPlaylist.id;
                    setDeleteConfirmPlaylist(null);
                    await executeDeletePlaylist(id);
                  } else if (deleteConfirmBatchPlaylists) {
                    setDeleteConfirmBatchPlaylists(false);
                    await executeBatchDeletePlaylists();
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
    </div>
  );
};

export default App;
