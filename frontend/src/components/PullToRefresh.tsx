import React, { useState, useRef } from 'react';
import { RefreshCw } from 'lucide-react';

interface PullToRefreshProps {
  onRefresh: () => Promise<void> | void;
  children: React.ReactNode;
  isRefreshing?: boolean;
  indicator?: boolean;
}

export const PullToRefresh: React.FC<PullToRefreshProps> = ({ onRefresh, children, isRefreshing: externalRefreshing = false, indicator = true }) => {
  const [pullDistance, setPullDistance] = useState(0);
  const [isPullRefreshing, setIsPullRefreshing] = useState(false);
  const isRefreshing = externalRefreshing || isPullRefreshing;
  const touchStartY = useRef<number>(0);
  const touchStartX = useRef<number>(0);
  const containerRef = useRef<HTMLDivElement | null>(null);

  const PULL_THRESHOLD = 70;

  const handleTouchStart = (e: React.TouchEvent) => {
    if (containerRef.current) {
      // Only enable pull to refresh if container or window is scrolled to the top
      const scrollTop = containerRef.current.scrollTop || window.scrollY || 0;
      if (scrollTop <= 5 && !isRefreshing) {
        touchStartY.current = e.touches[0].clientY;
        touchStartX.current = e.touches[0].clientX;
      } else {
        touchStartY.current = 0;
      }
    }
  };

  const handleTouchMove = (e: React.TouchEvent) => {
    if (touchStartY.current === 0 || isRefreshing) return;

    const currentY = e.touches[0].clientY;
    const currentX = e.touches[0].clientX;
    const deltaY = currentY - touchStartY.current;
    const deltaX = currentX - touchStartX.current;

    // Check if downward swipe (deltaY > 0) is main axis
    if (deltaY > 0 && Math.abs(deltaY) > Math.abs(deltaX)) {
      // Resistance factor for natural pull feel
      const distance = Math.min(120, deltaY * 0.45);
      setPullDistance(distance);
    }
  };

  const handleTouchEnd = async () => {
    if (pullDistance >= PULL_THRESHOLD && !isRefreshing) {
      setIsPullRefreshing(true);
      setPullDistance(PULL_THRESHOLD);
      try {
        await onRefresh();
      } catch (e) {
        console.error('Error during pull to refresh:', e);
      } finally {
        setTimeout(() => {
          setIsPullRefreshing(false);
          setPullDistance(0);
        }, 500);
      }
    } else {
      setPullDistance(0);
    }
    touchStartY.current = 0;
  };

  const progressPct = Math.min(1, pullDistance / PULL_THRESHOLD);

  return (
    <div
      ref={containerRef}
      onTouchStart={handleTouchStart}
      onTouchMove={handleTouchMove}
      onTouchEnd={handleTouchEnd}
      className="relative w-full h-full min-h-full flex-1 flex flex-col overflow-y-auto"
    >
      {/* Pull Indicator Banner */}
      {indicator && (pullDistance > 0 || isRefreshing) && (
        <div
          style={{
            height: `${isRefreshing ? PULL_THRESHOLD : pullDistance}px`,
            transition: pullDistance === 0 || pullDistance === PULL_THRESHOLD || isRefreshing ? 'height 0.25s ease-out' : 'none',
          }}
          className="w-full flex items-center justify-center overflow-hidden bg-dark-900/60 border-b border-dark-700/30"
        >
          <div className="flex items-center gap-2 text-xs font-bold text-brand-green">
            <RefreshCw
              className={`w-5 h-5 transition-transform ${isRefreshing ? 'animate-spin text-brand-green' : ''}`}
              style={{
                transform: isRefreshing ? undefined : `rotate(${progressPct * 360}deg) scale(${0.6 + progressPct * 0.4})`,
              }}
            />
            <span>{isRefreshing ? 'Actualizando...' : pullDistance >= PULL_THRESHOLD ? 'Suelta para actualizar' : 'Desliza para actualizar'}</span>
          </div>
        </div>
      )}

      {/* Main Page Content */}
      <div className="flex-1 flex flex-col">
        {children}
      </div>
    </div>
  );
};
