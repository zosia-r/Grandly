import { useQuery } from '@tanstack/react-query';
import { fetchPhoto, type PhotoOwner } from '../../api/photos';
import { queryKeys } from '../../api/query-client';

export const usePhotoUrl = (
  owner: PhotoOwner,
  id: string | null | undefined,
  photoUpdatedAt: string | null | undefined,
): string | null => {
  const { data } = useQuery({
    queryKey: queryKeys.photo(owner, id ?? '', photoUpdatedAt ?? ''),
    queryFn: async () => {
      const blob = await fetchPhoto(owner, id ?? '');
      return blob ? URL.createObjectURL(blob) : null;
    },
    enabled: Boolean(id && photoUpdatedAt),
    staleTime: Infinity,
  });
  return data ?? null;
};
