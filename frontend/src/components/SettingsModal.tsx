import React, { useState, useRef } from 'react';
import { X, Folder, FolderPlus, Server, Wifi, CheckCircle2, Settings } from 'lucide-react';
import { getBackendUrl, setBackendUrl } from '../services/api';
import { getFolderConfig, setFolderConfig, FolderConfig } from '../services/localStorageService';

interface SettingsModalProps {
  isOpen: boolean;
  onClose: () => void;
}

export const SettingsModal: React.FC<SettingsModalProps> = ({ isOpen, onClose }) => {
  const [folderConfig, setFolderState] = useState<FolderConfig>(getFolderConfig());
  const [subFolderInput, setSubFolderInput] = useState(folderConfig.subFolder);

  const [serverUrlInput, setServerUrlInput] = useState(getBackendUrl());
  const [serverStatus, setServerStatus] = useState<string | null>(null);
  const [isTestingServer, setIsTestingServer] = useState(false);

  const fileInputRef = useRef<HTMLInputElement>(null);

  if (!isOpen) return null;

  const handleUpdateFolder = (dirType: FolderConfig['directoryType'], subDir: string) => {
    const updated = setFolderConfig({ directoryType: dirType, subFolder: subDir });
    setFolderState(updated);
    setSubFolderInput(updated.subFolder);
  };

  const handlePickDirectoryNative = async () => {
    try {
      // 1. Try File System Access API (showDirectoryPicker)
      if ('showDirectoryPicker' in window) {
        const handle = await (window as any).showDirectoryPicker();
        if (handle && handle.name) {
          handleUpdateFolder('Documents', handle.name);
          return;
        }
      }
    } catch (e: any) {
      if (e.name === 'AbortError') return; // User cancelled
      console.warn('showDirectoryPicker unavailable, fallback to file input:', e);
    }

    // 2. Fallback: Trigger native file input picker
    if (fileInputRef.current) {
      fileInputRef.current.click();
    }
  };

  const handleFileInputChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    if (files && files.length > 0) {
      const firstFile = files[0];
      const relativePath = firstFile.webkitRelativePath || firstFile.name;
      const folderName = relativePath.split('/')[0] || relativePath.split('\\')[0];
      if (folderName) {
        handleUpdateFolder('Documents', folderName);
      }
    }
  };

  const handleSaveServer = async () => {
    setIsTestingServer(true);
    setServerStatus(null);
    setBackendUrl(serverUrlInput);

    try {
      const targetUrl = getBackendUrl();
      const res = await fetch(`${targetUrl}/api/tracks`, { method: 'GET' });
      if (res.ok) {
        setServerStatus('Conexión con el Servidor PC exitosa (HTTP 200)');
      } else {
        setServerStatus(`Servidor respondió: HTTP ${res.status}`);
      }
    } catch (e: any) {
      setServerStatus('No se pudo conectar. Asegúrate de ejecutar setup.bat en tu PC.');
    } finally {
      setIsTestingServer(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-end sm:items-center justify-center p-0 sm:p-4 touch-manipulation">
      <div className="bg-dark-800 border border-dark-600 rounded-t-3xl sm:rounded-3xl p-5 sm:p-6 max-w-lg w-full max-h-[90vh] overflow-y-auto shadow-2xl space-y-6 animate-in slide-in-from-bottom-5 sm:zoom-in-95 duration-200 pb-safe">
        {/* Mobile Swipe Handle */}
        <div className="w-12 h-1.5 bg-dark-600 rounded-full mx-auto sm:hidden" onClick={onClose} />

        {/* Header */}
        <div className="flex items-center justify-between border-b border-dark-700 pb-4">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-xl bg-brand-green/10 text-brand-green flex items-center justify-center">
              <Settings className="w-5 h-5" />
            </div>
            <div>
              <h3 className="text-lg font-extrabold text-white">Configuración del Sistema</h3>
              <p className="text-xs text-gray-400">Ruta de canciones y conexión Servidor PC</p>
            </div>
          </div>

          <button
            onClick={onClose}
            className="p-1.5 rounded-full text-gray-400 hover:text-white hover:bg-dark-700 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* SECTION 1: STORAGE FOLDER SELECTION */}
        <div className="bg-dark-900/90 border border-dark-700 rounded-2xl p-4 space-y-4">
          <div className="flex items-center gap-2 text-sm font-bold text-white">
            <Folder className="w-4 h-4 text-brand-green" />
            <span>Carpeta de Almacenamiento en Móvil</span>
          </div>

          <p className="text-xs text-gray-400">
            Selecciona la carpeta de tu teléfono donde se guardarán automáticamente los archivos MP3 descargados.
          </p>

          {/* Hidden HTML5 Folder Input Fallback */}
          <input
            type="file"
            ref={fileInputRef}
            onChange={handleFileInputChange}
            // @ts-ignore
            webkitdirectory="true"
            directory="true"
            className="hidden"
          />

          {/* Prominent File Explorer Picker Button */}
          <button
            type="button"
            onClick={handlePickDirectoryNative}
            className="w-full py-3.5 bg-gradient-to-r from-dark-700 via-dark-600 to-dark-700 hover:from-dark-600 hover:to-dark-500 border border-brand-green/30 rounded-xl text-xs font-bold text-white flex items-center justify-center gap-2 transition-all active:scale-98 shadow-md"
          >
            <FolderPlus className="w-5 h-5 text-brand-green" />
            <span>📂 Abrir Explorador de Archivos del Teléfono</span>
          </button>

          {/* Current Path Display */}
          <div className="p-3 bg-dark-800 rounded-xl border border-dark-700 text-xs flex items-center justify-between">
            <span className="text-gray-400">Carpeta Actual:</span>
            <span className="font-mono text-brand-green font-bold">
              {folderConfig.directoryType}/{folderConfig.subFolder || 'MusicBox'}
            </span>
          </div>

          {/* Manual Presets & Directory Selector */}
          <div className="space-y-3 pt-2 border-t border-dark-800">
            <div>
              <label className="block text-[11px] font-semibold text-gray-400 mb-1">Directorio Base:</label>
              <select
                value={folderConfig.directoryType}
                onChange={(e) => handleUpdateFolder(e.target.value as any, subFolderInput)}
                className="w-full px-3 py-2 bg-dark-800 border border-dark-600 rounded-xl text-xs text-white focus:outline-none focus:border-brand-green"
              >
                <option value="Documents">Documentos Públicos (Documents/)</option>
                <option value="ExternalStorage">Almacenamiento Raíz (/)</option>
                <option value="Data">Almacenamiento Privado App (Data/)</option>
              </select>
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-gray-400 mb-1">Nombre de Subcarpeta:</label>
              <div className="flex gap-2">
                <input
                  type="text"
                  value={subFolderInput}
                  onChange={(e) => setSubFolderInput(e.target.value)}
                  placeholder="MusicBox"
                  className="flex-1 px-3 py-2 bg-dark-800 border border-dark-600 rounded-xl text-xs font-mono text-white focus:outline-none focus:border-brand-green"
                />
                <button
                  type="button"
                  onClick={() => handleUpdateFolder(folderConfig.directoryType, subFolderInput)}
                  className="px-4 py-2 bg-brand-green text-black font-bold rounded-xl text-xs"
                >
                  Guardar
                </button>
              </div>
            </div>
          </div>
        </div>

        {/* SECTION 2: PC BACKEND SERVER IP */}
        <div className="bg-dark-900/90 border border-dark-700 rounded-2xl p-4 space-y-4">
          <div className="flex items-center gap-2 text-sm font-bold text-white">
            <Server className="w-4 h-4 text-brand-green" />
            <span>Servidor Backend (yt-dlp en PC)</span>
          </div>

          <p className="text-xs text-gray-400">
            Introduce la IP de tu ordenador para procesar descargas de YouTube a máxima velocidad vía <code className="text-brand-green font-mono">setup.bat</code>:
          </p>

          <div className="flex gap-2">
            <input
              type="text"
              value={serverUrlInput}
              onChange={(e) => setServerUrlInput(e.target.value)}
              placeholder="http://192.168.0.15:8000"
              className="flex-1 px-3 py-2 bg-dark-800 border border-dark-600 rounded-xl text-xs font-mono text-white focus:outline-none focus:border-brand-green"
            />
            <button
              type="button"
              onClick={handleSaveServer}
              disabled={isTestingServer}
              className="px-4 py-2 bg-brand-green text-black font-bold rounded-xl text-xs flex items-center gap-1.5"
            >
              {isTestingServer ? <span className="animate-pulse">Probando...</span> : <span>Guardar y Probar</span>}
            </button>
          </div>

          <div className="flex items-center justify-between pt-1">
            <button
              type="button"
              onClick={() => {
                setServerUrlInput('http://192.168.0.15:8000');
                setBackendUrl('http://192.168.0.15:8000');
              }}
              className="text-[11px] text-brand-cyan hover:underline flex items-center gap-1"
            >
              <Wifi className="w-3.5 h-3.5" /> Usar IP PC Local (192.168.0.15:8000)
            </button>
          </div>

          {serverStatus && (
            <div className="p-3 rounded-xl bg-dark-800 border border-dark-700 text-xs flex items-center gap-2 text-white">
              <CheckCircle2 className="w-4 h-4 text-brand-green flex-shrink-0" />
              <span>{serverStatus}</span>
            </div>
          )}
        </div>

        <button
          type="button"
          onClick={onClose}
          className="w-full py-3 bg-dark-700 hover:bg-dark-600 text-white font-bold rounded-xl text-xs transition-all"
        >
          Cerrar Configuración
        </button>
      </div>
    </div>
  );
};
