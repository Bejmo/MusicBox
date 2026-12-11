import React, { useState, useRef } from 'react';
import { ListPlus } from 'lucide-react';

interface SwipeableTrackItemProps {
  onSwipeLeft: () => void;
  onSwipeRight: () => void;
  rightLabel: string;
  rightIcon: React.ReactNode;
  rightBgClass?: string;
  children: React.ReactNode;
  className?: string;
}

export const SwipeableTrackItem: React.FC<SwipeableTrackItemProps> = ({
  onSwipeLeft,
  onSwipeRight,
  rightLabel,
  rightIcon,
  rightBgClass = 'bg-brand-cyan/20 border-brand-cyan/40 text-brand-cyan',
  children,
  className = '',
}) => {
  const [translateX, setTranslateX] = useState(0);
  const touchStartX = useRef(0);
  const touchStartY = useRef(0);
  const isHorizontalSwipe = useRef(false);

  const handleTouchStart = (e: React.TouchEvent) => {
    touchStartX.current = e.touches[0].clientX;
    touchStartY.current = e.touches[0].clientY;
    isHorizontalSwipe.current = false;
  };

  const handleTouchMove = (e: React.TouchEvent) => {
    const deltaX = e.touches[0].clientX - touchStartX.current;
    const deltaY = e.touches[0].clientY - touchStartY.current;

    if (!isHorizontalSwipe.current && Math.abs(deltaX) > Math.abs(deltaY) && Math.abs(deltaX) > 10) {
      isHorizontalSwipe.current = true;
    }

    if (isHorizontalSwipe.current) {
      const clamped = Math.max(-125, Math.min(125, deltaX));
      setTranslateX(clamped);
    }
  };

  const handleTouchEnd = () => {
    if (translateX < -60) {
      onSwipeLeft();
    } else if (translateX > 60) {
      onSwipeRight();
    }
    setTranslateX(0);
  };

  return (
    <div className={`relative overflow-hidden rounded-2xl ${className}`}>
      {/* Swipe Left Indicator (Poner en Cola) */}
      {translateX < 0 && (
        <div className="absolute inset-0 bg-brand-green/20 border border-brand-green/40 text-brand-green flex items-center justify-end px-5 gap-2 font-extrabold text-xs rounded-2xl animate-in fade-in duration-100">
          <span>Poner en Cola</span>
          <ListPlus className="w-5 h-5 stroke-[2.5]" />
        </div>
      )}

      {/* Swipe Right Indicator (Añadir / Eliminar) */}
      {translateX > 0 && (
        <div className={`absolute inset-0 border flex items-center justify-start px-5 gap-2 font-extrabold text-xs rounded-2xl animate-in fade-in duration-100 ${rightBgClass}`}>
          {rightIcon}
          <span>{rightLabel}</span>
        </div>
      )}

      {/* Track Row Front Layer */}
      <div
        onTouchStart={handleTouchStart}
        onTouchMove={handleTouchMove}
        onTouchEnd={handleTouchEnd}
        style={{
          transform: `translateX(${translateX}px)`,
          transition: translateX === 0 ? 'transform 0.2s cubic-bezier(0.2, 0.8, 0.2, 1)' : 'none',
        }}
        className="relative z-10"
      >
        {children}
      </div>
    </div>
  );
};
