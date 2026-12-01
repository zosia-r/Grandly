import { usePhotoUrl } from '../photos/usePhotoUrl';
import { isSafePhotoUrl, type Senior } from './seniors-data';

const SIZE_CLASS = {
  sm: 'h-8 w-8 text-xs',
  md: 'h-10 w-10 text-sm',
  lg: 'h-14 w-14 text-lg',
  xl: 'h-20 w-20 text-2xl',
} as const;

// The senior's photo, or their initials when there is none
export const SeniorAvatar = ({
  firstName,
  lastName,
  photoUrl,
  size = 'md',
  className = '',
}: {
  firstName: string;
  lastName: string;
  photoUrl?: string | null;
  size?: keyof typeof SIZE_CLASS;
  className?: string;
}) =>
  photoUrl && isSafePhotoUrl(photoUrl) ? (
    <img
      src={photoUrl}
      alt=""
      className={`${SIZE_CLASS[size]} flex-shrink-0 rounded-full object-cover ${className}`}
    />
  ) : (
    <div
      className={`${SIZE_CLASS[size]} flex flex-shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-[#3A1A5C] to-[#8873AD] font-bold text-white ${className}`}
    >
      {`${firstName.trim()[0] ?? ''}${lastName.trim()[0] ?? ''}`.toUpperCase()}
    </div>
  );

export const SeniorProfileAvatar = ({
  senior,
  size,
  className,
}: {
  senior: Pick<Senior, 'id' | 'first_name' | 'last_name' | 'photo_updated_at'>;
  size?: keyof typeof SIZE_CLASS;
  className?: string;
}) => (
  <SeniorAvatar
    firstName={senior.first_name}
    lastName={senior.last_name}
    photoUrl={usePhotoUrl('seniors', senior.id, senior.photo_updated_at)}
    size={size}
    className={className}
  />
);
