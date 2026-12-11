import React, { useState, useEffect } from 'react';
import { X, Folder, FolderPlus, ChevronRight, Check, ArrowLeft, Music, HardDrive } from 'lucide-react';
import { Filesystem, Directory } from '@capacitor/filesystem';
import { Capacitor } from '@capacitor/core';
import { FolderConfig, setFolderConfig, getFolderConfig } from '../services/localStorageService';

interface FolderPickerModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSelectFolder: (config: FolderConfig) => void;
}

export const FolderPickerModal: React.FC<FolderPickerModalProps> = ({
  isOpen,
  onClose,
  onSelectFolder,
}) => {
  const [currentDirectory, setCurrentDirectory] = useState<'Root' | 'Documents' | 'ExternalStorage' | 'Data'>('Root');
  const [currentPath, setCurrentPath] = useState<string>('');
  const [folderList, setFolderList] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);
  const [newFolderName, setNewFolderName] = useState('');
  const [showNewFolderInput, setShowNewFolderInput] = useState(false);

  useEffect(() => {
    if (isOpen) {
      const cfg = getFolderConfig();
      const initialDir = (cfg.directoryType as any) || 'Documents';
      setCurrentDirectory(initialDir);
      const initialPath = cfg.subFolder || '';
      setCurrentPath(initialPath);
      loadFolders(initialDir, initialPath);
    }
  }, [isOpen]);

  const loadFolders = async (dirType: 'Root' | 'Documents' | 'ExternalStorage' | 'Data', pathStr: string) => {
    if (!Capacitor.isNativePlatform()) {
      // Web fallback folder list
      setFolderList(['MusicBox', 'Musica', 'Descargas', 'Playlists', 'Rock', 'Pop']);
      return;
    }

    setLoading(true);
    try {
      let targetDir = Directory.Documents;
      if (dirType === 'Root' || dirType === 'ExternalStorage') targetDir = Directory.ExternalStorage;
      if (dirType === 'Data') targetDir = Directory.Data;

      // Ensure directory exists if pathStr is provided
      if (pathStr) {
        try {
          await Filesystem.mkdir({ path: pathStr, directory: targetDir, recursive: true });
        } catch (e) {}
      }

      const res = await Filesystem.readdir({
        path: pathStr,
        directory: targetDir,
      });

      const subdirs = res.files
        .map((f: any) => (typeof f === 'string' ? f : f.name))
        .filter((name: string) => !name.startsWith('.') && !name.endsWith('.mp3') && !name.endsWith('.jpg'));

      setFolderList(subdirs);
    } catch (err) {
      console.warn('Could not read directory contents:', err);
      setFolderList([]);
    } finally {
      setLoading(false);
    }
  };

  if (!isOpen) return null;

  const handleSelectCurrent = () => {
    const dirSave: FolderConfig['directoryType'] = currentDirectory === 'Root' ? 'ExternalStorage' : currentDirectory;
    const updated = setFolderConfig({
      directoryType: dirSave,
      subFolder: currentPath,
    });
    onSelectFolder(updated);
    onClose();
  };

  const handleNavigateSubdir = (sub: string) => {
    const newPath = currentPath ? `${currentPath}/${sub}` : sub;
    setCurrentPath(newPath);
    loadFolders(currentDirectory, newPath);
  };

  const handleNavigateUp = () => {
    if (!currentPath) return;
    const parts = currentPath.split('/');
    parts.pop();
    const parentPath = parts.join('/');
    setCurrentPath(parentPath);
    loadFolders(currentDirectory, parentPath);
  };

  const handleCreateFolder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newFolderName.trim()) return;

    const folderToCreate = newFolderName.trim().replace(/[\/\\?%*:|"<>]/g, '');
    const fullPath = currentPath ? `${currentPath}/${folderToCreate}` : folderToCreate;

    if (Capacitor.isNativePlatform()) {
      try {
        let targetDir = Directory.Documents;
        if (currentDirectory === 'Root' || currentDirectory === 'ExternalStorage') targetDir = Directory.ExternalStorage;
        if (currentDirectory === 'Data') targetDir = Directory.Data;

        await Filesystem.mkdir({
          path: fullPath,
          directory: targetDir,
          recursive: true,
        });
      } catch (e) {
        console.error('Error creating subfolder:', e);
      }
    }

    setNewFolderName('');
    setShowNewFolderInput(false);
    setCurrentPath(fullPath);
    loadFolders(currentDirectory, fullPath);
  };

  return (
    <div className="fixed inset-0 z-[60] bg-dark-900 flex flex-col h-full w-full p-4 md:p-6 overflow-hidden touch-manipulation pb-safe">
      {/* Full-Screen Header */}
      <div className="flex items-center justify-between border-b border-dark-700 pb-4 mb-4">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-brand-green/10 text-brand-green flex items-center justify-center">
            <Folder className="w-6 h-6" />
          </div>
          <div>
            <h2 className="text-xl font-black text-white tracking-wide">Explorador de Archivos</h2>
            <p className="text-xs text-gray-400">Selecciona la carpeta de destino para tus descargas</p>
          </div>
        </div>

        <button
          onClick={onClose}
          className="p-2 rounded-full text-gray-400 hover:text-white hover:bg-dark-800 transition-colors"
        >
          <X className="w-6 h-6" />
        </button>
      </div>

      {/* Directory Base Tabs (Raíz /, Documentos, Música, App Data) */}
      <div className="grid grid-cols-4 gap-1.5 bg-dark-800 p-1.5 rounded-2xl border border-dark-700 text-[11px] mb-4">
        <button
          onClick={() => {
            setCurrentDirectory('Root');
            setCurrentPath('');
            loadFolders('Root', '');
          }}
          className={`py-2.5 px-1.5 rounded-xl font-bold transition-all flex items-center justify-center gap-1 ${
            currentDirectory === 'Root'
              ? 'bg-brand-green text-black shadow-md'
              : 'text-gray-400 hover:text-white'
          }`}
        >
          <Folder className="w-3.5 h-3.5" />
          <span>Raíz (/)</span>
        </button>

        <button
          onClick={() => {
            setCurrentDirectory('Documents');
            setCurrentPath('MusicBox');
            loadFolders('Documents', 'MusicBox');
          }}
          className={`py-2.5 px-1.5 rounded-xl font-bold transition-all flex items-center justify-center gap-1 ${
            currentDirectory === 'Documents'
              ? 'bg-brand-green text-black shadow-md'
              : 'text-gray-400 hover:text-white'
          }`}
        >
          <Folder className="w-3.5 h-3.5" />
          <span>Documentos</span>
        </button>

        <button
          onClick={() => {
            setCurrentDirectory('ExternalStorage');
            setCurrentPath('Music');
            loadFolders('ExternalStorage', 'Music');
          }}
          className={`py-2.5 px-1.5 rounded-xl font-bold transition-all flex items-center justify-center gap-1 ${
            currentDirectory === 'ExternalStorage'
              ? 'bg-brand-green text-black shadow-md'
              : 'text-gray-400 hover:text-white'
          }`}
        >
          <Music className="w-3.5 h-3.5" />
          <span>Música</span>
        </button>

        <button
          onClick={() => {
            setCurrentDirectory('Data');
            setCurrentPath('MusicBox');
            loadFolders('Data', 'MusicBox');
          }}
          className={`py-2.5 px-1.5 rounded-xl font-bold transition-all flex items-center justify-center gap-1 ${
            currentDirectory === 'Data'
              ? 'bg-brand-green text-black shadow-md'
              : 'text-gray-400 hover:text-white'
          }`}
        >
          <HardDrive className="w-3.5 h-3.5" />
          <span>App Data</span>
        </button>
      </div>

      {/* Path Breadcrumb Bar & Action Controls */}
      <div className="p-3.5 bg-dark-800 rounded-2xl border border-dark-700 flex items-center justify-between gap-3 text-xs mb-4">
        <div className="flex items-center gap-2 font-mono text-white truncate min-w-0">
          {currentPath && (
            <button
              onClick={handleNavigateUp}
              className="p-1.5 bg-dark-700 hover:bg-dark-600 text-gray-200 rounded-xl flex-shrink-0 active:scale-95 transition-all"
              title="Subir Nivel"
            >
              <ArrowLeft className="w-4 h-4" />
            </button>
          )}
          <span className="text-gray-400">{currentDirectory} /</span>
          <span className="text-brand-green font-bold truncate">{currentPath || '(Raíz)'}</span>
        </div>

        <button
          onClick={() => setShowNewFolderInput(!showNewFolderInput)}
          className="px-3 py-1.5 bg-dark-700 border border-dark-600 hover:bg-dark-600 text-gray-200 rounded-xl text-xs font-semibold flex items-center gap-1.5 flex-shrink-0 active:scale-95 transition-all"
        >
          <FolderPlus className="w-4 h-4 text-brand-green" />
          <span>Nueva Carpeta</span>
        </button>
      </div>

      {/* Create New Subfolder Input */}
      {showNewFolderInput && (
        <form onSubmit={handleCreateFolder} className="flex gap-2 mb-4 animate-in fade-in duration-150">
          <input
            type="text"
            autoFocus
            placeholder="Nombre de la nueva carpeta..."
            value={newFolderName}
            onChange={(e) => setNewFolderName(e.target.value)}
            className="flex-1 px-4 py-2.5 bg-dark-800 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green font-mono"
          />
          <button
            type="submit"
            className="px-5 py-2.5 bg-brand-green text-black font-bold rounded-xl text-xs"
          >
            Crear
          </button>
        </form>
      )}

      {/* Full-Height Folder List */}
      <div className="flex-1 overflow-y-auto bg-dark-800/60 rounded-2xl border border-dark-700 p-3 space-y-2 mb-4">
        {loading ? (
          <div className="p-12 text-center text-xs text-gray-400 animate-pulse">Cargando carpetas...</div>
        ) : folderList.length === 0 ? (
          <div className="p-12 text-center text-xs text-gray-500 italic">
            Esta carpeta está vacía. Puedes usarla como destino o pulsar "Nueva Carpeta".
          </div>
        ) : (
          folderList.map((subFolder) => (
            <div
              key={subFolder}
              onClick={() => handleNavigateSubdir(subFolder)}
              className="flex items-center justify-between p-3.5 bg-dark-800 hover:bg-dark-700 border border-dark-700/80 rounded-xl text-xs cursor-pointer active:scale-98 transition-all"
            >
              <div className="flex items-center gap-3 font-medium text-white truncate">
                <Folder className="w-5 h-5 text-brand-green flex-shrink-0" />
                <span className="truncate text-sm">{subFolder}</span>
              </div>
              <ChevronRight className="w-4 h-4 text-gray-500 flex-shrink-0" />
            </div>
          ))
        )}
      </div>

      {/* Confirm Selection Footer */}
      <button
        type="button"
        onClick={handleSelectCurrent}
        className="w-full py-4 bg-gradient-to-r from-brand-green to-emerald-600 hover:from-emerald-400 hover:to-brand-green text-black font-black rounded-2xl text-sm flex items-center justify-center gap-2 shadow-glow-green active:scale-98 transition-all"
      >
        <Check className="w-5 h-5 stroke-[3]" />
        <span>Seleccionar esta carpeta ({currentDirectory}/{currentPath || 'Raíz'})</span>
      </button>
    </div>
  );
};
