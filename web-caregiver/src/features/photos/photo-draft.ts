import { useEffect, useRef, useState } from 'react';
import { describePhotoError, validatePhotoFile } from './photo-file';

export type PhotoChange =
  | { type: 'keep' }
  | { type: 'set'; file: File; previewUrl: string }
  | { type: 'remove' };

export const KEEP_PHOTO: PhotoChange = { type: 'keep' };

export const usePhotoDraft = (currentUrl: string | null) => {
  const [change, setChange] = useState<PhotoChange>(KEEP_PHOTO);
  const [error, setError] = useState<string | null>(null);
  const [isChecking, setIsChecking] = useState(false);
  const pickId = useRef(0);

  useEffect(() => {
    if (change.type !== 'set') return;
    const url = change.previewUrl;
    return () => URL.revokeObjectURL(url);
  }, [change]);

  const pick = async (file: File) => {
    const id = ++pickId.current;
    setIsChecking(true);
    setError(null);
    try {
      await validatePhotoFile(file);
      if (id !== pickId.current) return;
      setChange({ type: 'set', file, previewUrl: URL.createObjectURL(file) });
    } catch (err) {
      if (id === pickId.current) setError(describePhotoError(err));
    } finally {
      if (id === pickId.current) setIsChecking(false);
    }
  };

  const remove = () => {
    pickId.current += 1;
    setIsChecking(false);
    setError(null);
    setChange({ type: 'remove' });
  };

  const previewUrl =
    change.type === 'set' ? change.previewUrl : change.type === 'remove' ? null : currentUrl;

  return { change, previewUrl, error, isChecking, pick, remove };
};

export type PhotoDraft = ReturnType<typeof usePhotoDraft>;
