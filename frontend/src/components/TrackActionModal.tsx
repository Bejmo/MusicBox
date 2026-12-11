import React from 'react';
import { X, ListPlus, FolderPlus, Edit2, Download, Trash2, Music } from 'lucide-react';
import { Track } from '../types';
import { getCoverArtUrl } from '../services/api';

interface TrackActionModalProps {
  track: Track | null;
  isOpen: boolean;
  onClose: () => void;
  onAddToQueue: (track: Track) => void;
  onAddToPlaylist: (track: Track) => void;
  onEditMetadata: (track: Track) => void;
  onExportMp3: (track: Track) => void;
  onDeleteTrack: (track: Track) => void;
}

export const TrackActionModal: React.FC<TrackActionModalProps> = ({
  track,
  isOpen,
  onClose,
  onAddToQueue,
  onAddToPlaylist,
  onEditMetadata,
  onExportMp3,
  onDeleteTrack,
}) => {
  if (!isOpen || !track) return null;

  const coverUrl = track.thumbnail_path ? getCoverArtUrl(track.id, track) : null;

  return (
    <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-end sm:items-center justify-center p-0 sm:p-4 touch-manipulation">
      <div className="bg-dark-800 border border-dark-600 rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 max-w-md w-full shadow-2xl space-y-4 animate-in slide-in-from-bottom-5 sm:zoom-in-95 duration-200 pb-safe">
        {/* Mobile Swipe Handle */}
        <div className="w-12 h-1.5 bg-dark-600 rounded-full mx-auto sm:hidden" onClick={onClose} />

        {/* Track Header Card */}
        <div className="flex items-center justify-between border-b border-dark-700 pb-4">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-12 h-12 rounded-xl bg-dark-700 overflow-hidden flex-shrink-0 border border-dark-600">
              {coverUrl ? (
                <img src={coverUrl} alt="" className="w-full h-full object-cover" />
              ) : (
                <div className="w-full h-full flex items-center justify-center text-brand-green">
                  <Music className="w-6 h-6" />
                </div>
              )}
            </div>
            <div className="min-w-0 flex-1">
              <h3 className="text-sm font-extrabold text-white truncate">{track.title}</h3>
              <p className="text-xs text-gray-400 truncate mt-0.5">{track.artist}</p>
              <span className="inline-block text-[10px] font-mono text-gray-400 bg-dark-700 px-1.5 py-0.5 rounded mt-1">
                {track.year ? `${track.year} • ` : ''}{track.bitrate ? `${track.bitrate} kbps MP3` : '128 kbps MP3'}
              </span>
            </div>
          </div>

          <button
            onClick={onClose}
            className="p-2 rounded-full text-gray-400 hover:text-white hover:bg-dark-700 transition-colors flex-shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Action Options List */}
        <div className="space-y-1.5">
          {/* Add to Queue */}
          <button
            onClick={() => {
              onAddToQueue(track);
              onClose();
            }}
            className="w-full p-3 bg-dark-900/80 hover:bg-dark-700 border border-dark-700/60 rounded-2xl flex items-center gap-3 text-xs font-bold text-gray-200 hover:text-white transition-all active:scale-[0.98]"
          >
            <div className="w-8 h-8 rounded-xl bg-brand-green/10 text-brand-green flex items-center justify-center">
              <ListPlus className="w-4 h-4" />
            </div>
            <span>Poner en Cola</span>
          </button>

          {/* Add to Playlist */}
          <button
            onClick={() => {
              onClose();
              onAddToPlaylist(track);
            }}
            className="w-full p-3 bg-dark-900/80 hover:bg-dark-700 border border-dark-700/60 rounded-2xl flex items-center gap-3 text-xs font-bold text-gray-200 hover:text-white transition-all active:scale-[0.98]"
          >
            <div className="w-8 h-8 rounded-xl bg-brand-cyan/10 text-brand-cyan flex items-center justify-center">
              <FolderPlus className="w-4 h-4" />
            </div>
            <span>Añadir a Playlist</span>
          </button>

          {/* Edit Metadata */}
          <button
            onClick={() => {
              onClose();
              onEditMetadata(track);
            }}
            className="w-full p-3 bg-dark-900/80 hover:bg-dark-700 border border-dark-700/60 rounded-2xl flex items-center gap-3 text-xs font-bold text-gray-200 hover:text-white transition-all active:scale-[0.98]"
          >
            <div className="w-8 h-8 rounded-xl bg-amber-500/10 text-amber-400 flex items-center justify-center">
              <Edit2 className="w-4 h-4" />
            </div>
            <span>Editar Metadatos</span>
          </button>

          {/* Export MP3 */}
          <button
            onClick={() => {
              onExportMp3(track);
              onClose();
            }}
            className="w-full p-3 bg-dark-900/80 hover:bg-dark-700 border border-dark-700/60 rounded-2xl flex items-center gap-3 text-xs font-bold text-gray-200 hover:text-white transition-all active:scale-[0.98]"
          >
            <div className="w-8 h-8 rounded-xl bg-purple-500/10 text-purple-400 flex items-center justify-center">
              <Download className="w-4 h-4" />
            </div>
            <span>Exportar Archivo MP3</span>
          </button>

          {/* Delete Track */}
          <button
            onClick={() => {
              onClose();
              onDeleteTrack(track);
            }}
            className="w-full p-3 bg-brand-rose/10 hover:bg-brand-rose/20 border border-brand-rose/30 rounded-2xl flex items-center gap-3 text-xs font-bold text-brand-rose transition-all active:scale-[0.98] mt-2"
          >
            <div className="w-8 h-8 rounded-xl bg-brand-rose/20 text-brand-rose flex items-center justify-center">
              <Trash2 className="w-4 h-4" />
            </div>
            <span>Eliminar Canción</span>
          </button>
        </div>
      </div>
    </div>
  );
};
