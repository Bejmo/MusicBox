import React, { useState, useEffect } from 'react';
import { X, Folder, FolderPlus, Server, Wifi, CheckCircle2, Settings, Radio, RefreshCw, Copy, Check, DownloadCloud } from 'lucide-react';
import { getBackendUrl, setBackendUrl, api } from '../services/api';
import { getFolderConfig, FolderConfig } from '../services/localStorageService';
import { FolderPickerModal } from './FolderPickerModal';
import {
  getAimpMobileFolderConfig,
  setAimpMobileFolderConfig,
  syncAllPlaylistsToMobileFs,
  scanAndImportMobileM3u8Files,
  AimpMobileFolderConfig,
} from '../services/aimpMobileSyncService';

interface SettingsModalProps {
  isOpen: boolean;
  onClose: () => void;
}

export const SettingsModal: React.FC<SettingsModalProps> = ({ isOpen, onClose }) => {
  const [folderConfig, setFolderState] = useState<FolderConfig>(getFolderConfig());
  const [isFolderPickerOpen, setIsFolderPickerOpen] = useState(false);
  const [isAimpFolderPickerOpen, setIsAimpFolderPickerOpen] = useState(false);

  const [serverUrlInput, setServerUrlInput] = useState(getBackendUrl());
  const [serverStatus, setServerStatus] = useState<string | null>(null);
  const [isTestingServer, setIsTestingServer] = useState(false);

  // AIMP Mobile Sync State
  const [aimpMobileConfig, setAimpMobileConfigState] = useState<AimpMobileFolderConfig>(getAimpMobileFolderConfig());
  const [aimpEnabled, setAimpEnabled] = useState(aimpMobileConfig.autoSyncEnabled);
  const [customAimpDir, setCustomAimpDir] = useState(aimpMobileConfig.subFolder);
  const [mobileSyncDir, setMobileSyncDir] = useState(`${aimpMobileConfig.directoryType} / ${aimpMobileConfig.subFolder}`);
  const [pcSyncDir, setPcSyncDir] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [isSyncingAimp, setIsSyncingAimp] = useState(false);
  const [aimpSyncStatus, setAimpSyncStatus] = useState<string | null>(null);

  useEffect(() => {
    if (isOpen) {
      const mobCfg = getAimpMobileFolderConfig();
      setAimpMobileConfigState(mobCfg);
      setAimpEnabled(mobCfg.autoSyncEnabled);
      setCustomAimpDir(mobCfg.subFolder);
      setMobileSyncDir(`${mobCfg.directoryType} / ${mobCfg.subFolder}`);

      api.getAimpConfig().then((cfg) => {
        if (cfg && cfg.active_sync_dir) {
          setPcSyncDir(cfg.active_sync_dir);
        }
      }).catch(() => {});
    }
  }, [isOpen]);

  if (!isOpen) return null;

  const handleSaveAimpConfig = async (enabled?: boolean, customDir?: string) => {
    const nextEnabled = enabled !== undefined ? enabled : aimpEnabled;
    const nextDir = customDir !== undefined ? customDir : customAimpDir;

    // Save Mobile Native Config
    const updatedMob = setAimpMobileFolderConfig({
      autoSyncEnabled: nextEnabled,
      subFolder: nextDir,
    });
    setAimpMobileConfigState(updatedMob);
    setMobileSyncDir(`${updatedMob.directoryType} / ${updatedMob.subFolder}`);

    // Save Backend Config as well
    try {
      await api.saveAimpConfig({
        aimp_sync_enabled: nextEnabled,
        custom_aimp_dir: nextDir,
      });
    } catch (e) {}

    setAimpSyncStatus('Configuración de AIMP guardada correctamente.');
  };

  const handleTriggerAimpSync = async () => {
    setIsSyncingAimp(true);
    setAimpSyncStatus(null);
    try {
      // 1. Export all local playlists to mobile native storage
      const exportedCount = await syncAllPlaylistsToMobileFs();
      
      // 2. Scan and import any updated .m3u8 files from mobile storage
      const resScan = await scanAndImportMobileM3u8Files();

      // 3. Trigger backend sync if connected
      try {
        await api.triggerAimpSyncNow();
      } catch (e) {}

      let statusMsg = `Sincronización completada. Exportadas ${exportedCount} lista(s).`;
      if (resScan.imported > 0 || resScan.updated > 0) {
        statusMsg += ` Importadas: ${resScan.imported}, Actualizadas desde AIMP: ${resScan.updated}`;
      }
      setAimpSyncStatus(statusMsg);
    } catch (e) {
      setAimpSyncStatus('Error al sincronizar las playlists con AIMP.');
    } finally {
      setIsSyncingAimp(false);
    }
  };

  const handleCopyPath = () => {
    if (mobileSyncDir) {
      navigator.clipboard.writeText(mobileSyncDir);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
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
    <>
      <div className="flex-1 overflow-y-auto p-4 md:p-6 pb-28 md:pb-6 touch-manipulation">
        {/* View Header */}
        <div className="flex items-center justify-between border-b border-dark-700 pb-4 mb-6">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-brand-green/10 text-brand-green flex items-center justify-center">
              <Settings className="w-6 h-6" />
            </div>
            <div>
              <h2 className="text-xl font-black text-white tracking-wide">Configuración del Sistema</h2>
              <p className="text-xs text-gray-400">Ruta de descargas, servidor y sincronización con AIMP</p>
            </div>
          </div>
        </div>

        <div className="max-w-2xl mx-auto w-full space-y-6 flex-1">
          {/* SECTION 0: AIMP AUTO-SYNC INTEGRATION */}
          <div className="bg-dark-800/80 border border-brand-green/30 rounded-3xl p-5 space-y-4 shadow-xl relative overflow-hidden">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5 text-base font-bold text-white">
                <Radio className="w-5 h-5 text-brand-green" />
                <span>Sincronización Bidireccional con AIMP</span>
              </div>
              <label className="relative inline-flex items-center cursor-pointer">
                <input
                  type="checkbox"
                  checked={aimpEnabled}
                  onChange={(e) => {
                    setAimpEnabled(e.target.checked);
                    handleSaveAimpConfig(e.target.checked, undefined);
                  }}
                  className="sr-only peer"
                />
                <div className="w-11 h-6 bg-dark-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-gray-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-brand-green"></div>
              </label>
            </div>

            <p className="text-xs text-gray-400 leading-relaxed">
              Sincronización automática de playlists (<code className="text-brand-green font-mono">.m3u8</code>) con AIMP en el propio teléfono móvil. Los cambios hechos en AIMP o en MusicBox se actualizan en ambas aplicaciones.
            </p>

            {/* Prominent File Explorer Picker Button for AIMP Playlists Folder */}
            <button
              type="button"
              onClick={() => setIsAimpFolderPickerOpen(true)}
              className="w-full py-3.5 bg-gradient-to-r from-dark-700 via-dark-600 to-dark-700 hover:from-dark-600 hover:to-dark-500 border border-brand-green/40 rounded-2xl text-xs font-extrabold text-white flex items-center justify-center gap-2 transition-all active:scale-98 shadow-md"
            >
              <FolderPlus className="w-5 h-5 text-brand-green" />
              <span>Seleccionar Carpeta de AIMP en el Móvil</span>
            </button>

            {/* Active Sync Path Display */}
            <div className="p-4 bg-dark-900 rounded-2xl border border-dark-700 text-xs flex flex-col gap-2">
              <div className="flex items-center justify-between">
                <span className="text-gray-400 font-medium">Carpeta Sincronizada en el Teléfono Móvil:</span>
                <button
                  type="button"
                  onClick={handleCopyPath}
                  className="text-xs text-brand-cyan hover:underline flex items-center gap-1 font-semibold"
                >
                  {copied ? <Check className="w-3.5 h-3.5 text-brand-green" /> : <Copy className="w-3.5 h-3.5" />}
                  <span>{copied ? '¡Copiado!' : 'Copiar Ruta'}</span>
                </button>
              </div>
              <span className="font-mono text-brand-green font-bold text-xs break-all bg-dark-800 p-2.5 rounded-xl border border-dark-700/50">
                {mobileSyncDir}
              </span>
              {pcSyncDir && (
                <div className="pt-2 border-t border-dark-800 mt-1">
                  <span className="text-[11px] text-gray-400 block mb-1 font-medium">Carpeta en Servidor PC:</span>
                  <span className="font-mono text-gray-400 text-[11px] break-all bg-dark-950 p-2 rounded-lg block border border-dark-800">
                    {pcSyncDir}
                  </span>
                </div>
              )}
            </div>

            {/* Manual Sync & Scan Trigger Button */}
            <div className="flex items-center justify-between pt-1">
              <button
                type="button"
                onClick={handleTriggerAimpSync}
                disabled={isSyncingAimp}
                className="w-full py-3.5 bg-gradient-to-r from-brand-green/20 via-brand-cyan/20 to-brand-green/20 hover:from-brand-green/30 hover:to-brand-cyan/30 border border-brand-green/40 rounded-xl text-xs font-extrabold text-white flex items-center justify-center gap-2 active:scale-98 transition-all shadow-md"
              >
                <RefreshCw className={`w-4 h-4 text-brand-green ${isSyncingAimp ? 'animate-spin' : ''}`} />
                <span>{isSyncingAimp ? 'Sincronizando AIMP Móvil...' : 'Sincronizar y Escanear Cambios con AIMP'}</span>
              </button>
            </div>

            {aimpSyncStatus && (
              <div className="p-3.5 rounded-xl bg-dark-900 border border-dark-700 text-xs flex items-center gap-2.5 text-white">
                <CheckCircle2 className="w-4 h-4 text-brand-green flex-shrink-0" />
                <span>{aimpSyncStatus}</span>
              </div>
            )}
          </div>

          {/* SECTION 1: STORAGE FOLDER SELECTION */}
          <div className="bg-dark-800/80 border border-dark-700 rounded-3xl p-5 space-y-4 shadow-xl">
            <div className="flex items-center gap-2.5 text-base font-bold text-white">
              <Folder className="w-5 h-5 text-brand-green" />
              <span>Carpeta de Almacenamiento en Móvil</span>
            </div>

            <p className="text-xs text-gray-400 leading-relaxed">
              Selecciona la carpeta de tu teléfono donde se guardarán automáticamente los archivos MP3 descargados.
            </p>

            {/* Prominent File Explorer Picker Button */}
            <button
              type="button"
              onClick={() => setIsFolderPickerOpen(true)}
              className="w-full py-4 bg-gradient-to-r from-dark-700 via-dark-600 to-dark-700 hover:from-dark-600 hover:to-dark-500 border border-brand-green/40 rounded-2xl text-xs font-extrabold text-white flex items-center justify-center gap-2 transition-all active:scale-98 shadow-md"
            >
              <FolderPlus className="w-5 h-5 text-brand-green" />
              <span>Abrir Explorador de Archivos</span>
            </button>

            {/* Current Path Display */}
            <div className="p-4 bg-dark-900 rounded-2xl border border-dark-700 text-xs flex items-center justify-between">
              <span className="text-gray-400 font-medium">Carpeta Actual:</span>
              <span className="font-mono text-brand-green font-bold text-sm">
                Root / {folderConfig.subFolder || 'MusicBox'}
              </span>
            </div>
          </div>

          {/* SECTION 2: PC BACKEND SERVER IP */}
          <div className="bg-dark-800/80 border border-dark-700 rounded-3xl p-5 space-y-4 shadow-xl">
            <div className="flex items-center gap-2.5 text-base font-bold text-white">
              <Server className="w-5 h-5 text-brand-green" />
              <span>Servidor Backend (yt-dlp en PC)</span>
            </div>

            <p className="text-xs text-gray-400 leading-relaxed">
              Introduce la IP de tu ordenador para procesar descargas de YouTube a máxima velocidad vía <code className="text-brand-green font-mono">setup.bat</code>:
            </p>

            <div className="flex gap-2">
              <input
                type="text"
                value={serverUrlInput}
                onChange={(e) => setServerUrlInput(e.target.value)}
                placeholder="http://192.168.0.15:8000"
                className="flex-1 px-4 py-3 bg-dark-900 border border-dark-600 rounded-xl text-xs font-mono text-white focus:outline-none focus:border-brand-green"
              />
              <button
                type="button"
                onClick={handleSaveServer}
                disabled={isTestingServer}
                className="px-5 py-3 bg-brand-green text-black font-extrabold rounded-xl text-xs flex items-center gap-1.5 active:scale-95 transition-all"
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
                className="text-xs text-brand-cyan hover:underline flex items-center gap-1.5 font-medium"
              >
                <Wifi className="w-4 h-4" /> Usar IP PC Local (192.168.0.15:8000)
              </button>
            </div>

            {serverStatus && (
              <div className="p-3.5 rounded-xl bg-dark-900 border border-dark-700 text-xs flex items-center gap-2.5 text-white">
                <CheckCircle2 className="w-4 h-4 text-brand-green flex-shrink-0" />
                <span>{serverStatus}</span>
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Full-Screen Folder Picker for General Music Storage */}
      <FolderPickerModal
        isOpen={isFolderPickerOpen}
        onClose={() => setIsFolderPickerOpen(false)}
        onSelectFolder={(newConfig) => {
          setFolderState(newConfig);
        }}
      />

      {/* Full-Screen Folder Picker for AIMP Playlists */}
      <FolderPickerModal
        isOpen={isAimpFolderPickerOpen}
        onClose={() => setIsAimpFolderPickerOpen(false)}
        onSelectFolder={(newConfig) => {
          const updatedAimp = setAimpMobileFolderConfig({
            directoryType: newConfig.directoryType,
            subFolder: newConfig.subFolder,
          });
          setAimpMobileConfigState(updatedAimp);
          setMobileSyncDir(`${updatedAimp.directoryType} / ${updatedAimp.subFolder}`);
          setAimpSyncStatus(`Carpeta para AIMP actualizada: ${updatedAimp.directoryType} / ${updatedAimp.subFolder}`);
        }}
      />
    </>
  );
};
