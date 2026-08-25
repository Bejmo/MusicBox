import React from 'react';
import { CheckCircle2, Info, X } from 'lucide-react';

interface ToastProps {
  message: string | null;
  type?: 'success' | 'info';
  onClose: () => void;
}

export const Toast: React.FC<ToastProps> = ({ message, type = 'success', onClose }) => {
  if (!message) return null;

  return (
    <div className="fixed bottom-24 right-8 z-50 flex items-center gap-3 px-4 py-3 bg-dark-800/90 border border-brand-green/30 text-white rounded-2xl shadow-2xl backdrop-blur-xl animate-in slide-in-from-bottom-5 fade-in duration-300">
      <div className="w-7 h-7 rounded-full bg-brand-green/20 text-brand-green flex items-center justify-center flex-shrink-0">
        {type === 'success' ? <CheckCircle2 className="w-4 h-4" /> : <Info className="w-4 h-4" />}
      </div>
      <span className="text-sm font-semibold pr-2">{message}</span>
      <button
        onClick={onClose}
        className="p-1 text-gray-400 hover:text-white rounded-lg hover:bg-dark-700 transition-colors"
      >
        <X className="w-4 h-4" />
      </button>
    </div>
  );
};
