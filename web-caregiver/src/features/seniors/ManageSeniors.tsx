import { useCallback, useState } from 'react';
import { BellRing, Check, Pencil, QrCode, Trash2, UserPlus } from 'lucide-react';
import {
  Card,
  LoadingState,
  PageContainer,
  PageHeader,
  PrimaryButton,
  SectionHeader,
} from '../../components/ui';
import { DeleteConfirmDialog } from '../../components/DeleteConfirmDialog';
import { useSeniors } from './seniors-context';
import { getSeniorFullName, type Senior, type SeniorFormData } from './seniors-data';
import { SeniorAvatar } from './SeniorAvatar';
import { SeniorFormModal } from './SeniorFormModal';
import { useAddSeniorFlow } from './useAddSeniorFlow';
import { useSelectSeniorWithPopup } from './useSelectSeniorWithPopup';

const DELETED_SENIOR_DATA = [
  'przypomnienia i leki',
  'wydarzenia w kalendarzu',
  'powiadomienia',
  'dane telemetryczne',
  'nagrania audio',
];

export const ManageSeniors = () => {
  const { seniors, selectedSenior, isLoading, updateSenior, deleteSenior } = useSeniors();
  const { select: selectSenior, popup: selectedPopup } = useSelectSeniorWithPopup();
  const { openAddSenior, openPairing, modals } = useAddSeniorFlow();
  const [editedSenior, setEditedSenior] = useState<Senior | null>(null);
  const [deletedSenior, setDeletedSenior] = useState<Senior | null>(null);

  const closeEdit = useCallback(() => setEditedSenior(null), []);
  const closeDelete = useCallback(() => setDeletedSenior(null), []);

  const handleEdit = async (data: SeniorFormData, photoUrl: string | null) => {
    if (!editedSenior) return;
    updateSenior(editedSenior.id, { ...data, photo_url: photoUrl });
    setEditedSenior(null);
  };

  const handleDelete = async () => {
    if (!deletedSenior) return;
    await deleteSenior(deletedSenior.id);
    setDeletedSenior(null);
  };

  return (
    <PageContainer>
      <PageHeader title="Zarządzaj seniorami" subtitle="Dane podopiecznych pod Twoją opieką">
        <PrimaryButton icon={<UserPlus size={16} />} onClick={openAddSenior}>
          Dodaj podopiecznego
        </PrimaryButton>
      </PageHeader>

      <Card>
        <SectionHeader title="Podopieczni" subtitle={`Liczba podopiecznych: ${seniors.length}`} />
        {isLoading ? (
          <LoadingState text="Ładowanie podopiecznych…" />
        ) : (
          <ul className="mt-6 divide-y divide-gray-100">
            {seniors.map((senior) => (
              <li key={senior.id} className="flex flex-wrap items-center gap-4 py-4 first:pt-0 last:pb-0">
                <button
                  type="button"
                  onClick={() => selectSenior(senior.id)}
                  aria-pressed={senior.id === selectedSenior?.id}
                  aria-label={`Wybierz podopiecznego: ${getSeniorFullName(senior)}`}
                  className="-m-2 flex min-w-0 flex-1 items-center gap-4 rounded-xl p-2 text-left cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <SeniorAvatar firstName={senior.first_name} lastName={senior.last_name} photoUrl={senior.photo_url} size="lg" />
                  <div className="min-w-0 flex-1">
                    <p className="flex items-center gap-2 font-semibold text-gray-800 wrap-break-word">
                      {getSeniorFullName(senior)}
                      {senior.id === selectedSenior?.id && <Check size={16} className="text-[#6B4D8C]" aria-label="Wybrany" />}
                    </p>
                    <p className="mt-1 flex items-center gap-1.5 text-sm text-gray-500">
                      <BellRing size={14} className="text-[#8873AD]" />
                      {senior.wake_up_alert_time
                        ? `Alert o braku pobudki: ${senior.wake_up_alert_time}`
                        : 'Alert o braku pobudki wyłączony'}
                    </p>
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => openPairing(senior)}
                  aria-label={`Połącz telefon: ${getSeniorFullName(senior)}`}
                  title="Wygeneruj kod QR do połączenia telefonu"
                  className="flex items-center rounded-xl p-2.5 text-[#6B4D8C] cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <QrCode size={16} />
                </button>
                <button
                  type="button"
                  onClick={() => setEditedSenior(senior)}
                  aria-label={`Edytuj profil: ${getSeniorFullName(senior)}`}
                  className="flex items-center rounded-xl p-2.5 text-[#6B4D8C] cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <Pencil size={16} />
                </button>
                <button
                  type="button"
                  onClick={() => setDeletedSenior(senior)}
                  aria-label={`Usuń profil: ${getSeniorFullName(senior)}`}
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
          title="Usunąć profil podopiecznego?"
          name={getSeniorFullName(deletedSenior)}
          description="Profil zostanie trwale usunięty razem ze wszystkimi powiązanymi danymi:"
          deletedItems={DELETED_SENIOR_DATA}
          submitLabel="Usuń profil"
          reauthMessage="Zaloguj się ponownie, aby potwierdzić usunięcie profilu."
          errorFallback="Nie udało się usunąć profilu. Spróbuj ponownie."
          onConfirm={handleDelete}
          onClose={closeDelete}
        />
      )}
      {modals}
      {selectedPopup}
    </PageContainer>
  );
};
