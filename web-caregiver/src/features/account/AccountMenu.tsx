import { useCallback, useRef, useState } from 'react';
import { ChevronDown, Trash2, UserCog } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../auth/auth-context';
import type { CaregiverFormData } from '../../api/caregivers';
import { DeleteConfirmDialog } from '../../components/DeleteConfirmDialog';
import { MenuAction, menuPanelClass } from '../../components/menu';
import { usesPasswordSignIn } from '../../firebase';
import { useDismiss } from '../../hooks/useDismiss';
import { describeDeleteError } from '../login/auth-errors';
import { getCaregiverDisplayName, getCaregiverInitials } from './account-data';
import { CaregiverFormModal } from './CaregiverFormModal';
import { LanguageMenuSection } from './LanguageMenuSection';
import { NotificationsMenuSection } from './NotificationsMenuSection';
import { usePhotoUrl } from '../photos/usePhotoUrl';
import { isSafePhotoUrl } from '../seniors/seniors-data';
import type { PhotoChange } from '../photos/photo-draft';

export const AccountMenu = () => {
  const { t } = useTranslation(['account', 'common']);
  const { caregiver, updateCaregiver, deleteAccount } = useAuth();
  const [isOpen, setIsOpen] = useState(false);
  const [isEditing, setIsEditing] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useDismiss(containerRef, isOpen, setIsOpen);

  const closeEdit = useCallback(() => setIsEditing(false), []);
  const closeDelete = useCallback(() => setIsDeleting(false), []);

  const openModal = (open: (value: boolean) => void) => {
    setIsOpen(false);
    open(true);
  };

  const photoUrl = usePhotoUrl('caregivers', caregiver?.id, caregiver?.photo_updated_at);

  const handleEdit = async (data: CaregiverFormData, photo: PhotoChange) => {
    await updateCaregiver(data, photo);
    setIsEditing(false);
  };

  const displayName = getCaregiverDisplayName(caregiver);

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setIsOpen((open) => !open)}
        aria-haspopup="menu"
        aria-expanded={isOpen}
        aria-label={t('menu.trigger', { name: displayName })}
        className="flex items-center gap-2 lg:gap-3 rounded-xl py-1 pl-1 pr-2 text-left cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
      >
        {photoUrl && isSafePhotoUrl(photoUrl) ? (
          <img src={photoUrl} alt="" className="w-8 h-8 lg:w-10 lg:h-10 rounded-full object-cover flex-shrink-0" />
        ) : (
          <div className="w-8 h-8 lg:w-10 lg:h-10 rounded-full bg-gradient-to-br from-[#3A1A5C] to-[#8873AD] text-white flex items-center justify-center font-bold text-sm lg:text-base flex-shrink-0">
            {getCaregiverInitials(caregiver)}
          </div>
        )}
        <div className="hidden sm:block text-sm min-w-0 max-w-48">
          <p className="font-semibold text-gray-800 truncate" title={displayName}>
            {displayName}
          </p>
          <p className="text-xs text-gray-400">{t('common:caregiver')}</p>
        </div>
        <ChevronDown
          size={16}
          className={`flex-shrink-0 text-gray-400 transition-transform duration-200 ${isOpen ? 'rotate-180' : ''}`}
        />
      </button>

      {isOpen && (
        <div role="menu" className={`absolute right-0 mt-2 z-40 w-64 max-w-[calc(100vw-2rem)] ${menuPanelClass}`}>
          <MenuAction
            icon={<UserCog size={15} strokeWidth={1.75} />}
            label={t('menu.editProfile')}
            onClick={() => openModal(setIsEditing)}
          />
          <NotificationsMenuSection />
          <LanguageMenuSection />
          <MenuAction
            icon={<Trash2 size={15} strokeWidth={1.75} />}
            label={t('menu.deleteAccount')}
            tone="danger"
            onClick={() => openModal(setIsDeleting)}
            className="border-t border-gray-100"
          />
        </div>
      )}

      {isEditing && caregiver && <CaregiverFormModal caregiver={caregiver} onClose={closeEdit} onSubmit={handleEdit} />}
      {isDeleting && caregiver && (
        <DeleteConfirmDialog
          title={t('delete.title')}
          name={caregiver.email}
          description={t('delete.description')}
          deletedItems={t('delete.items', { returnObjects: true })}
          submitLabel={t('menu.deleteAccount')}
          needsPassword={usesPasswordSignIn()}
          describeError={(err) => describeDeleteError(err, t('delete.reauth'), t('delete.error'))}
          onConfirm={deleteAccount}
          onClose={closeDelete}
        />
      )}
    </div>
  );
};
