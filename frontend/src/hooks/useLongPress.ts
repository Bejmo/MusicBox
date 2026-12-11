import { useRef, useCallback } from 'react';

interface UseLongPressOptions {
  onLongPress: (e: React.SyntheticEvent) => void;
  onClick?: (e: React.SyntheticEvent) => void;
  delay?: number;
}

export const useLongPress = ({
  onLongPress,
  onClick,
  delay = 500,
}: UseLongPressOptions) => {
  const timeoutRef = useRef<NodeJS.Timeout | null>(null);
  const isLongPressRef = useRef(false);
  const startPosRef = useRef<{ x: number; y: number } | null>(null);

  const start = useCallback(
    (e: React.SyntheticEvent) => {
      isLongPressRef.current = false;
      if ('touches' in e && (e as React.TouchEvent).touches.length > 0) {
        const touch = (e as React.TouchEvent).touches[0];
        startPosRef.current = { x: touch.clientX, y: touch.clientY };
      } else if ('clientX' in e) {
        const mouse = e as React.MouseEvent;
        startPosRef.current = { x: mouse.clientX, y: mouse.clientY };
      }

      timeoutRef.current = setTimeout(() => {
        isLongPressRef.current = true;
        onLongPress(e);
        if (navigator.vibrate) {
          try {
            navigator.vibrate(50);
          } catch (err) {}
        }
      }, delay);
    },
    [onLongPress, delay]
  );

  const clear = useCallback(
    (e: React.SyntheticEvent, shouldTriggerClick = true) => {
      if (timeoutRef.current) {
        clearTimeout(timeoutRef.current);
        timeoutRef.current = null;
      }
      if (shouldTriggerClick && !isLongPressRef.current && onClick) {
        onClick(e);
      }
      startPosRef.current = null;
    },
    [onClick]
  );

  const handleMove = useCallback((e: React.TouchEvent | React.MouseEvent) => {
    if (!startPosRef.current) return;
    let currentX = 0;
    let currentY = 0;

    if ('touches' in e && e.touches.length > 0) {
      currentX = e.touches[0].clientX;
      currentY = e.touches[0].clientY;
    } else if ('clientX' in e) {
      currentX = (e as React.MouseEvent).clientX;
      currentY = (e as React.MouseEvent).clientY;
    }

    const diffX = Math.abs(currentX - startPosRef.current.x);
    const diffY = Math.abs(currentY - startPosRef.current.y);

    if (diffX > 10 || diffY > 10) {
      if (timeoutRef.current) {
        clearTimeout(timeoutRef.current);
        timeoutRef.current = null;
      }
    }
  }, []);

  return {
    onTouchStart: start,
    onTouchEnd: (e: React.TouchEvent) => clear(e, true),
    onTouchMove: handleMove,
    onMouseDown: start,
    onMouseUp: (e: React.MouseEvent) => clear(e, true),
    onMouseLeave: (e: React.MouseEvent) => clear(e, false),
    onContextMenu: (e: React.SyntheticEvent) => {
      // Long press context menu handler
    },
  };
};
