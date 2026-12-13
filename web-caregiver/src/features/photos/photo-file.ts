import { ApiError } from '../../api/client';
import { i18n } from '../../i18n';

// The same limits as photo_service on the backend
export const PHOTO_MAX_BYTES = 10 * 1024 * 1024;
export const PHOTO_MAX_PIXELS = 50_000_000;

export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'] as const;
export type PhotoType = (typeof PHOTO_TYPES)[number];

export const PHOTO_HEADER_BYTES = 12;

export class PhotoFileError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'PhotoFileError';
  }
}

export const detectPhotoType = (bytes: Uint8Array): PhotoType | null => {
  const starts = (signature: number[], offset = 0) => signature.every((byte, i) => bytes[offset + i] === byte);
  if (starts([0xff, 0xd8, 0xff])) return 'image/jpeg';
  if (starts([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])) return 'image/png';
  if (starts([0x52, 0x49, 0x46, 0x46]) && starts([0x57, 0x45, 0x42, 0x50], 8)) return 'image/webp';
  return null;
};

const isAcceptedType = (type: string): boolean => (PHOTO_TYPES as readonly string[]).includes(type);

export const checkPhotoFile = (file: Pick<File, 'type' | 'size'>, header: Uint8Array): string | null => {
  if (file.type && !isAcceptedType(file.type)) return i18n.t('validation:photo.type');
  if (file.size === 0) return i18n.t('validation:photo.invalid');
  if (file.size > PHOTO_MAX_BYTES) {
    return i18n.t('validation:photo.tooLarge', { size: PHOTO_MAX_BYTES / (1024 * 1024) });
  }
  const detected = detectPhotoType(header);
  if (!detected) return i18n.t(file.type ? 'validation:photo.invalid' : 'validation:photo.type');
  return null;
};

export const checkPhotoDimensions = (width: number, height: number): string | null => {
  if (width <= 0 || height <= 0) return i18n.t('validation:photo.invalid');
  if (width * height > PHOTO_MAX_PIXELS) {
    return i18n.t('validation:photo.tooManyPixels', { megapixels: PHOTO_MAX_PIXELS / 1_000_000 });
  }
  return null;
};

const readDimensions = (file: File): Promise<{ width: number; height: number }> =>
  new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      URL.revokeObjectURL(url);
      resolve({ width: image.naturalWidth, height: image.naturalHeight });
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new PhotoFileError(i18n.t('validation:photo.invalid')));
    };
    image.src = url;
  });

export const validatePhotoFile = async (file: File): Promise<void> => {
  let header: Uint8Array;
  try {
    header = new Uint8Array(await file.slice(0, PHOTO_HEADER_BYTES).arrayBuffer());
  } catch {
    throw new PhotoFileError(i18n.t('validation:photo.readError'));
  }
  const fileError = checkPhotoFile(file, header);
  if (fileError) throw new PhotoFileError(fileError);

  const { width, height } = await readDimensions(file);
  const dimensionsError = checkPhotoDimensions(width, height);
  if (dimensionsError) throw new PhotoFileError(dimensionsError);
};

const describeRejectedPhoto = (detail: unknown): string => {
  const text = typeof detail === 'string' ? detail : '';
  if (text.includes('megapixels')) {
    return i18n.t('validation:photo.tooManyPixels', { megapixels: PHOTO_MAX_PIXELS / 1_000_000 });
  }
  if (text.includes(' MB')) return i18n.t('validation:photo.tooLarge', { size: PHOTO_MAX_BYTES / (1024 * 1024) });
  return i18n.t('validation:photo.rejected');
};

export const describePhotoError = (err: unknown): string => {
  if (err instanceof PhotoFileError) return err.message;
  if (err instanceof ApiError) {
    if (err.status === 413) return i18n.t('validation:photo.tooLarge', { size: PHOTO_MAX_BYTES / (1024 * 1024) });
    if (err.status === 422) return describeRejectedPhoto(err.detail);
    if (err.status === 503) return i18n.t('errors:photo.unavailable');
    if (err.status === 404) return i18n.t('errors:photo.notFound');
    return i18n.t('errors:photo.save');
  }
  if (err instanceof TypeError) return i18n.t('errors:network');
  return i18n.t('errors:photo.save');
};

export class PhotoSaveError extends Error {
  constructor(cause: unknown) {
    super(describePhotoError(cause));
    this.name = 'PhotoSaveError';
  }
}
