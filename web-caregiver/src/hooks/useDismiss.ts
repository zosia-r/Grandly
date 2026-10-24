import { useEffect, type RefObject } from 'react';

type ElementRef = RefObject<HTMLElement | null>;

// Closes a popover (dropdown, date picker) on a click outside `refs` or on Escape.
export const useDismiss = (refs: ElementRef | ElementRef[], isOpen: boolean, setOpen: (open: boolean) => void) => {
  useEffect(() => {
    if (!isOpen) return;
    const list = Array.isArray(refs) ? refs : [refs];
    const onDocClick = (e: MouseEvent) => {
      if (!list.some((r) => r.current?.contains(e.target as Node))) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('mousedown', onDocClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onDocClick);
      document.removeEventListener('keydown', onKey);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps -- refs is usually a fresh array literal
  }, [isOpen, setOpen]);
};
