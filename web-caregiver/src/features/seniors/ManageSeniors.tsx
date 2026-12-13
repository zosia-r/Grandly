import { useCallback, useState } from 'react';
import { BellRing, Check, Pencil, QrCode, Trash2, UserPlus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import {
  Card,
  LoadingState,
  PageContainer,
  PageHeader,
  PrimaryButton,
  SectionHeader,
} from '../../components/ui';
import { DeleteConfirmDialog } from '../../components/DeleteConfirmDialog';
import { usesPasswordSignIn } from '../../firebase';
import { describeDeleteError } from '../login/auth-errors';
import { useSeniors } from './seniors-context';
import { getSeniorFullName, type Senior, type SeniorFormData } from './seniors-data';
import { SeniorAvatar } from './SeniorAvatar';
import { SeniorFormModal } from './SeniorFormModal';
import { useAddSeniorFlow } from './useAddSeniorFlow';
import { useSelectSeniorWithPopup } from './useSelectSeniorWithPopup';

export const ManageSeniors = () => {
  const { t } = useTranslation(['seniors', 'layout']);
  const { seniors, selectedSenior, isLoading, updateSenior, deleteSenior } = useSeniors();
  const { select: selectSenior, popup: selectedPopup } = useSelectSeniorWithPopup();
  const { openAddSenior, openPairing, modals } = useAddSeniorFlow();
  const [editedSenior, setEditedSenior] = useState<Senior | null>(null);
  const [deletedSenior, setDeletedSenior] = useState<Senior | null>(null);

  const closeEdit = useCallback(() => setEditedSenior(null), []);
  const closeDelete = useCallback(() => setDeletedSenior(null), []);

  const handleEdit = async (data: SeniorFormData, photoUrl: string | null) => {
    if (!editedSenior) return;
    await updateSenior(editedSenior.id, data, photoUrl);
    setEditedSenior(null);
  };

  const handleDelete = async (password?: string) => {
    if (!deletedSenior) return;
    await deleteSenior(deletedSenior.id, password);
    setDeletedSenior(null);
  };

  return (
    <PageContainer>
      <PageHeader title={t('layout:routes.seniors')} subtitle={t('manage.subtitle')}>
        <PrimaryButton icon={<UserPlus size={16} />} onClick={openAddSenior}>
          {t('addSenior')}
        </PrimaryButton>
      </PageHeader>

      <Card>
        <SectionHeader title={t('manage.listTitle')} subtitle={t('manage.count', { count: seniors.length })} />
        {isLoading ? (
          <LoadingState text={t('manage.loading')} />
        ) : (
          <ul className="mt-6 divide-y divide-gray-100">
            {seniors.map((senior) => (
              <li key={senior.id} className="flex flex-wrap items-center gap-4 py-4 first:pt-0 last:pb-0">
                <button
                  type="button"
                  onClick={() => selectSenior(senior.id)}
                  aria-pressed={senior.id === selectedSenior?.id}
                  aria-label={t('manage.select', { name: getSeniorFullName(senior) })}
                  className="-m-2 flex min-w-0 flex-1 items-center gap-4 rounded-xl p-2 text-left cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <SeniorAvatar firstName={senior.first_name} lastName={senior.last_name} photoUrl={senior.photo_url} size="lg" />
                  <div className="min-w-0 flex-1">
                    <p className="flex items-center gap-2 font-semibold text-gray-800 wrap-break-word">
                      {getSeniorFullName(senior)}
                      {senior.id === selectedSenior?.id && <Check size={16} className="text-[#6B4D8C]" aria-label={t('manage.selected')} />}
                    </p>
                    <p className="mt-1 flex items-center gap-1.5 text-sm text-gray-500">
                      {senior.wake_up_alert_time ? (
                        <>
                          <BellRing size={14} className="text-[#8873AD]" />
                          {t('manage.wakeUpAlertAt', { time: senior.wake_up_alert_time })}
                        </>
                      ) : (
                        t('manage.wakeUpAlertOff')
                      )}
                    </p>
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => openPairing(senior)}
                  aria-label={t('manage.pair', { name: getSeniorFullName(senior) })}
                  title={t('manage.pairHint')}
                  className="flex items-center rounded-xl p-2.5 text-[#6B4D8C] cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <QrCode size={16} />
                </button>
                <button
                  type="button"
                  onClick={() => setEditedSenior(senior)}
                  aria-label={t('manage.edit', { name: getSeniorFullName(senior) })}
                  className="flex items-center rounded-xl p-2.5 text-[#6B4D8C] cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <Pencil size={16} />
                </button>
                <button
                  type="button"
                  onClick={() => setDeletedSenior(senior)}
                  aria-label={t('manage.delete', { name: getSeniorFullName(senior) })}
                  className="flex items-center rounded-xl p-2.5 text-red-600 cursor-pointer transition-colors hover:bg-red-50 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-red-500/20"
                >
                  <Trash2 size={16} />
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>

      {editedSenior && <SeniorFormModal senior={editedSenior} onClose={closeEdit} onSubmit={handleEdit} />}
      {deletedSenior && (
        <DeleteConfirmDialog
          title={t('delete.title')}
          name={getSeniorFullName(deletedSenior)}
          description={t('delete.description')}
          deletedItems={t('delete.items', { returnObjects: true })}
          submitLabel={t('delete.submit')}
          needsPassword={usesPasswordSignIn()}
          describeError={(err) => describeDeleteError(err, t('delete.reauth'), t('delete.error'))}
          onConfirm={handleDelete}
          onClose={closeDelete}
        />
      )}
      {modals}
      {selectedPopup}
    </PageContainer>
  );
};
