import React from 'react';
import { Search, Download, Bell, Plus, X } from 'lucide-react';
import { useDownloadStore } from '../store/useDownloadStore';
import { NotificationPopover } from './NotificationPopover';

interface NavbarProps {
  searchQuery: string;
  setSearchQuery: (query: string) => void;
  onOpenSettings: () => void;
  searchInputRef?: React.RefObject<HTMLInputElement>;
}

export const Navbar: React.FC<NavbarProps> = ({ searchQuery, setSearchQuery, onOpenSettings, searchInputRef }) => {
  const { openModal, togglePopover, isPopoverOpen, activeDownloads } = useDownloadStore();

  const downloadsList = Object.values(activeDownloads);
  const activeCount = downloadsList.filter(
    (d) => d.status !== 'completed' && d.status !== 'already_downloaded' && d.status !== 'error' && d.status !== 'warning'
  ).length;

  const hasError = downloadsList.some((d) => d.status === 'error');
  const hasCompletedRecent = downloadsList.some((d) => d.status === 'completed' || d.status === 'already_downloaded');

  return (
    <header className="h-16 border-b border-dark-700 bg-dark-900/95 backdrop-blur-md px-3 md:px-6 flex items-center justify-between gap-2 md:gap-3 sticky top-0 z-40 touch-manipulation">
      {/* Brand Logo */}
      <div
        onClick={() => {
          setSearchQuery('');
          (document.activeElement as HTMLElement)?.blur();
          searchInputRef?.current?.blur();
        }}
        className="flex items-center gap-2 md:gap-2.5 md:w-64 flex-shrink-0 cursor-pointer"
      >
        <div className="w-8 h-8 md:w-10 md:h-10 rounded-xl overflow-hidden shadow-glow-green flex-shrink-0 border border-brand-green/30">
          <img src="/logo.png" alt="MusicBox Logo" className="w-full h-full object-cover" />
        </div>
        <div>
          <h1 className="text-sm md:text-lg font-extrabold tracking-wider bg-gradient-to-r from-white via-gray-200 to-brand-green bg-clip-text text-transparent leading-none">
            MUSIC<span className="text-brand-green">BOX</span>
          </h1>
          <p className="text-[9px] md:text-[10px] text-gray-400 font-medium tracking-widest uppercase hidden sm:block">YouTube Offline Engine</p>
        </div>
      </div>

      {/* Centered Search Input Container */}
      <div className="flex-1 max-w-lg mx-auto flex justify-center">
        <div className="relative w-full">
          <Search className="w-4 h-4 absolute left-3 top-1/2 -translate-y-1/2 text-gray-400 pointer-events-none" />
          <input
            ref={searchInputRef}
            type="text"
            placeholder="Search tracks, artists..."
            value={searchQuery}
            onFocus={() => {
              window.history.pushState({ modal: 'searchInput' }, '');
            }}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full pl-9 pr-9 py-1.5 md:py-2 bg-dark-800 border border-dark-600 rounded-full text-xs md:text-sm placeholder-gray-500 text-white focus:outline-none focus:border-brand-green transition-all"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => {
                setSearchQuery('');
                searchInputRef?.current?.focus();
              }}
              className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-white p-0.5 rounded-full hover:bg-dark-700 transition-colors"
              title="Borrar búsqueda"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          )}
        </div>
      </div>

      {/* Action Controls & Top-Right Notification Icon */}
      <div className="relative flex items-center justify-end gap-2 md:gap-3 md:w-64 flex-shrink-0">
        {/* Desktop Download URL button */}
        <button
          onClick={openModal}
          className="hidden sm:flex relative px-3.5 py-1.5 md:px-4 md:py-2 bg-gradient-to-r from-brand-green to-emerald-600 hover:from-emerald-400 hover:to-brand-green text-black font-extrabold rounded-full text-xs md:text-sm items-center gap-1.5 transition-all shadow-glow-green hover:scale-105 active:scale-95"
        >
          <Plus className="w-4 h-4 stroke-[3]" />
          <span>Descargar</span>
        </button>

        {/* Top-Right Notification Icon (Bell / Download Indicator) */}
        <button
          onClick={togglePopover}
          className={`relative p-2 rounded-2xl border transition-all active:scale-95 ${
            isPopoverOpen
              ? 'bg-brand-green/20 border-brand-green text-brand-green shadow-glow-green'
              : activeCount > 0
              ? 'bg-brand-green/15 border-brand-green/50 text-brand-green animate-pulse'
              : 'bg-dark-800 border-dark-700 text-gray-300 hover:text-white hover:border-dark-600'
          }`}
          title="Notificaciones de descargas"
        >
          <Bell className={`w-5 h-5 ${activeCount > 0 ? 'animate-bounce' : ''}`} />

          {/* Active Badge Counter */}
          {activeCount > 0 ? (
            <span className="absolute -top-1.5 -right-1.5 w-5 h-5 bg-brand-green text-black text-[11px] font-black rounded-full flex items-center justify-center border-2 border-dark-900 shadow-md">
              {activeCount}
            </span>
          ) : hasError ? (
            <span className="absolute -top-1 -right-1 w-3 h-3 bg-brand-rose rounded-full border-2 border-dark-900 shadow-md" />
          ) : hasCompletedRecent ? (
            <span className="absolute -top-1 -right-1 w-3 h-3 bg-emerald-400 rounded-full border-2 border-dark-900 shadow-md" />
          ) : null}
        </button>

        {/* Dropdown Popover */}
        <NotificationPopover onOpenDownloadModal={openModal} />
      </div>
    </header>
  );
};
