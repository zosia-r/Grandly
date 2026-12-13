import { useRef, type ChangeEvent } from 'react';
import { Camera, LoaderCircle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { errorTextClass } from '../../components/ui';
import { PHOTO_TYPES } from './photo-file';
import type { PhotoDraft } from './photo-draft';

export const PhotoPicker = ({ draft, disabled = false }: { draft: PhotoDraft; disabled?: boolean }) => {
  const { t } = useTranslation('common');
  const inputRef = useRef<HTMLInputElement>(null);

  const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (file) void draft.pick(file);
  };

  return (
    <div className="mt-1">
      <div className="flex flex-wrap gap-x-3 text-[13px] font-medium">
        <button
          type="button"
          onClick={() => inputRef.current?.click()}
          disabled={disabled || draft.isChecking}
          className="flex items-center gap-1 text-[#6B4D8C] cursor-pointer hover:underline disabled:cursor-default disabled:opacity-60 disabled:no-underline"
        >
          {draft.isChecking ? <LoaderCircle size={14} className="animate-spin" /> : <Camera size={14} />}
          {draft.isChecking ? t('photo.checking') : draft.previewUrl ? t('photo.change') : t('photo.add')}
        </button>
        {draft.previewUrl && (
          <button
            type="button"
            onClick={draft.remove}
            disabled={disabled}
            className="text-slate-500 cursor-pointer hover:text-[#3A1A5C] hover:underline disabled:cursor-default disabled:opacity-60"
          >
            {t('photo.remove')}
          </button>
        )}
        <input
          ref={inputRef}
          type="file"
          accept={PHOTO_TYPES.join(',')}
          hidden
          onChange={handleChange}
        />
      </div>
    </div>
  );
};

export const PhotoError = ({ draft }: { draft: PhotoDraft }) =>
  draft.error ? (
    <p role="alert" className={`mt-2 ${errorTextClass}`}>
      {draft.error}
    </p>
  ) : null;
