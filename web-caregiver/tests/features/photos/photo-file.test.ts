import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../src/api/client';
import {
  checkPhotoDimensions,
  checkPhotoFile,
  describePhotoError,
  detectPhotoType,
  PHOTO_MAX_BYTES,
  PhotoFileError,
} from '../../../src/features/photos/photo-file';
import { isSafePhotoUrl } from '../../../src/features/seniors/seniors-data';

const JPEG = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0, 0, 0, 0]);
const PNG = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0]);
const WEBP = new Uint8Array([0x52, 0x49, 0x46, 0x46, 1, 2, 3, 4, 0x57, 0x45, 0x42, 0x50]);
const GIF = new Uint8Array([0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0, 0, 0, 0, 0, 0]);

describe('detectPhotoType', () => {
  it('tells the format by the first bytes', () => {
    expect(detectPhotoType(JPEG)).toBe('image/jpeg');
    expect(detectPhotoType(PNG)).toBe('image/png');
    expect(detectPhotoType(WEBP)).toBe('image/webp');
  });

  it('rejects other formats and a RIFF file that is not WebP', () => {
    expect(detectPhotoType(GIF)).toBeNull();
    expect(detectPhotoType(new Uint8Array([0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x41, 0x56, 0x45]))).toBeNull();
    expect(detectPhotoType(new Uint8Array())).toBeNull();
  });
});

describe('checkPhotoFile', () => {
  it('accepts a JPEG, PNG or WebP within the size limit', () => {
    expect(checkPhotoFile({ type: 'image/jpeg', size: 1000 }, JPEG)).toBeNull();
    expect(checkPhotoFile({ type: 'image/png', size: PHOTO_MAX_BYTES }, PNG)).toBeNull();
    expect(checkPhotoFile({ type: '', size: 1000 }, WEBP)).toBeNull();
  });

  it('rejects another reported type', () => {
    expect(checkPhotoFile({ type: 'image/gif', size: 1000 }, GIF)).toBe('Wybierz zdjęcie JPG, PNG lub WebP.');
    expect(checkPhotoFile({ type: 'image/svg+xml', size: 1000 }, PNG)).toBe('Wybierz zdjęcie JPG, PNG lub WebP.');
  });

  it('rejects a file too large or empty', () => {
    expect(checkPhotoFile({ type: 'image/jpeg', size: PHOTO_MAX_BYTES + 1 }, JPEG)).toBe('Zdjęcie może mieć najwyżej 10 MB.');
    expect(checkPhotoFile({ type: 'image/jpeg', size: 0 }, JPEG)).toBe('Plik nie jest poprawnym zdjęciem.');
  });

  it('rejects a file whose content does not match an image', () => {
    expect(checkPhotoFile({ type: 'image/jpeg', size: 1000 }, GIF)).toBe('Plik nie jest poprawnym zdjęciem.');
    expect(checkPhotoFile({ type: '', size: 1000 }, GIF)).toBe('Wybierz zdjęcie JPG, PNG lub WebP.');
  });
});

describe('checkPhotoDimensions', () => {
  it('accepts up to 50 megapixels', () => {
    expect(checkPhotoDimensions(10_000, 5_000)).toBeNull();
    expect(checkPhotoDimensions(10_001, 5_000)).toBe('Zdjęcie może mieć najwyżej 50 Mpx. Wybierz mniejsze zdjęcie.');
    expect(checkPhotoDimensions(0, 0)).toBe('Plik nie jest poprawnym zdjęciem.');
  });
});

describe('describePhotoError', () => {
  it('maps the backend answers', () => {
    expect(describePhotoError(new ApiError(422, 'The photo can be at most 10 MB'))).toBe('Zdjęcie może mieć najwyżej 10 MB.');
    expect(describePhotoError(new ApiError(422, 'The photo can have at most 50 megapixels'))).toBe(
      'Zdjęcie może mieć najwyżej 50 Mpx. Wybierz mniejsze zdjęcie.',
    );
    expect(describePhotoError(new ApiError(422, 'The photo must be a JPEG, PNG or WebP image'))).toBe(
      'Serwer nie przyjął tego pliku. Wybierz inne zdjęcie JPG, PNG lub WebP.',
    );
    expect(describePhotoError(new ApiError(413, null))).toBe('Zdjęcie może mieć najwyżej 10 MB.');
    expect(describePhotoError(new ApiError(503, null))).toBe(
      'Zapisywanie zdjęć jest chwilowo niedostępne. Spróbuj ponownie później.',
    );
    expect(describePhotoError(new ApiError(500, null))).toBe('Nie udało się zapisać zdjęcia. Spróbuj ponownie.');
  });

  it('describes a network failure and a file error', () => {
    expect(describePhotoError(new TypeError('Failed to fetch'))).toBe(
      'Nie udało się połączyć z serwerem. Spróbuj ponownie później.',
    );
    expect(describePhotoError(new PhotoFileError('x'))).toBe('x');
  });
});

describe('isSafePhotoUrl', () => {
  it('accepts only object URLs', () => {
    expect(isSafePhotoUrl('blob:http://localhost:5173/0c9f5a5e-1d2b-4c3d-8e9f-0a1b2c3d4e5f')).toBe(true);
    expect(isSafePhotoUrl('https://example.com/a.png')).toBe(false);
    expect(isSafePhotoUrl('data:image/png;base64,AAAA')).toBe(false);
    expect(isSafePhotoUrl('javascript:alert(1)')).toBe(false);
  });
});
