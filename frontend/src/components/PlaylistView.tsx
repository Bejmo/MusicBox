import React, { useEffect, useState } from 'react';
import { Play, Disc3, Download, Trash2, Music } from 'lucide-react';
import { Playlist, Track } from '../types';
import { api, getAimpPlaylistExportUrl, getCoverArtUrl } from '../services/api';
import { usePlayerStore } from '../store/usePlayerStore';

interface PlaylistViewProps {
  playlist: Playlist;
  onRefresh: () => void;
}

export const PlaylistView: React.FC<PlaylistViewProps> = ({ playlist, onRefresh }) => {
  const [tracks, setTracks] = useState<Track[]>([]);
  const [loading, setLoading] = useState(true);
  const { setQueueAndPlay, currentTrack, isPlaying, togglePlay } = usePlayerStore();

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
  }, [playlist.id]);

  const handleRemoveTrack = async (trackId: string) => {
    try {
      await api.removeTrackFromPlaylist(playlist.id, trackId);
      loadTracks();
      onRefresh();
    } catch (e) {
      console.error('Failed to remove track from playlist:', e);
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
    <div className="flex-1 overflow-y-auto flex flex-col">
      {/* Header Banner */}
      <div className="p-8 bg-gradient-to-b from-dark-700/60 via-dark-800/40 to-dark-900 border-b border-dark-700 flex flex-col md:flex-row items-center gap-6">
        <div className="w-40 h-40 rounded-2xl bg-dark-800 border border-dark-600 shadow-2xl flex items-center justify-center flex-shrink-0 text-brand-green">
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
          <h2 className="text-3xl font-extrabold text-white">{playlist.name}</h2>
          {playlist.description && <p className="text-sm text-gray-400">{playlist.description}</p>}
          <div className="flex items-center justify-center md:justify-start gap-4 text-xs text-gray-400 font-mono pt-1">
            <span>{tracks.length} tracks</span>
            <span>•</span>
            <span>~{formattedMinutes} mins total</span>
          </div>

          <div className="flex items-center justify-center md:justify-start gap-3 pt-3">
            {tracks.length > 0 && (
              <button
                onClick={() => setQueueAndPlay(tracks, 0)}
                className="px-6 py-2.5 bg-brand-green text-black font-extrabold rounded-full text-sm flex items-center gap-2 shadow-glow-green hover:scale-105 transition-transform"
              >
                <Play className="w-4 h-4 fill-current stroke-none" />
                <span>Play Playlist</span>
              </button>
            )}

            <button
              onClick={handleExportAimp}
              className="px-4 py-2.5 bg-dark-800 hover:bg-dark-700 border border-dark-600 text-white font-bold rounded-full text-sm flex items-center gap-2 transition-all"
              title="Download .m3u8 file for AIMP / VLC"
            >
              <Download className="w-4 h-4 text-brand-cyan" />
              <span>Export to AIMP (.m3u8)</span>
            </button>
          </div>
        </div>
      </div>

      {/* Playlist Tracks Table */}
      <div className="p-6">
        {loading ? (
          <div className="text-center py-12 text-gray-500 text-sm">Loading tracks...</div>
        ) : tracks.length === 0 ? (
          <div className="text-center py-12 text-gray-500 text-sm">
            This playlist is empty. Add songs to this playlist from your library or during download.
          </div>
        ) : (
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="border-b border-dark-700 text-xs font-bold text-gray-400 uppercase tracking-wider">
                <th className="py-3 px-4 w-12 text-center">#</th>
                <th className="py-3 px-4">Title</th>
                <th className="py-3 px-4">Artist</th>
                <th className="py-3 px-4 text-right pr-6">Remove</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-dark-800 text-sm">
              {tracks.map((track, idx) => {
                const isCurrent = currentTrack?.id === track.id;
                const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

                return (
                  <tr
                    key={track.id}
                    onDoubleClick={() => setQueueAndPlay(tracks, idx)}
                    className={`group hover:bg-dark-800/80 transition-colors ${
                      isCurrent ? 'bg-brand-green/5 text-brand-green' : 'text-gray-300'
                    }`}
                  >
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
                        <span className={`font-semibold ${isCurrent ? 'text-brand-green' : 'text-white'}`}>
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
        )}
      </div>
    </div>
  );
};
