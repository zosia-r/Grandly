import { ApiError, apiFetch, apiRequest } from './client';

export type PhotoOwner = 'seniors' | 'caregivers';

const photoPath = (owner: PhotoOwner, id: string) => `/api/v1/${owner}/${encodeURIComponent(id)}/photo`;

export const uploadPhoto = <T>(owner: PhotoOwner, id: string, file: File): Promise<T> => {
  const body = new FormData();
  body.append('file', file);
  // No Content-Type: the browser sets multipart/form-data with its boundary
  return apiFetch<T>(photoPath(owner, id), { method: 'PUT', body });
};

export const deletePhoto = (owner: PhotoOwner, id: string): Promise<void> =>
  apiFetch<void>(photoPath(owner, id), { method: 'DELETE' });

// An <img> cannot send the token, so the photo is fetched and shown through an object URL
export const fetchPhoto = async (owner: PhotoOwner, id: string): Promise<Blob | null> => {
  try {
    return await (await apiRequest(photoPath(owner, id))).blob();
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return null;
    throw err;
  }
};
