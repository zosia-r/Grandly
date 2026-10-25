import { useCallback, useState } from 'react';
import { BellRing, Check, Pencil, Trash2, UserPlus } from 'lucide-react';
import {
  Card,
  DangerButton,
  DangerZone,
  Dropdown,
  LoadingState,
  PageContainer,
  PageHeader,
  PrimaryButton,
  SectionHeader,
} from '../../components/ui';
import { useSeniors } from './seniors-context';
import { getSeniorFullName, type Senior, type SeniorFormData } from './seniors-data';
import { SeniorAvatar } from './SeniorAvatar';
import { SeniorFormModal } from './SeniorFormModal';
import { DeleteSeniorDialog } from './DeleteSeniorDialog';
import { useAddSeniorFlow } from './useAddSeniorFlow';

export const ManageSeniors = () => {
  const { seniors, selectedSenior, isLoading, updateSenior, deleteSenior } = useSeniors();
  const { openAddSenior, modals } = useAddSeniorFlow();
  const [editedSenior, setEditedSenior] = useState<Senior | null>(null);
  const [deleteCandidateId, setDeleteCandidateId] = useState<string>('');
  const [isDeleteOpen, setIsDeleteOpen] = useState(false);

  const closeEdit = useCallback(() => setEditedSenior(null), []);
  const closeDelete = useCallback(() => setIsDeleteOpen(false), []);

  // Falls back to the selected senior until another one is picked, or when the picked one was deleted
  const deleteCandidate =
    seniors.find((senior) => senior.id === deleteCandidateId) ?? selectedSenior ?? seniors[0] ?? null;

  const handleEdit = async (data: SeniorFormData, photoUrl: string | null) => {
    if (!editedSenior) return;
    updateSenior(editedSenior.id, { ...data, photo_url: photoUrl });
    setEditedSenior(null);
  };

  const handleDelete = () => {
    if (deleteCandidate) deleteSenior(deleteCandidate.id);
    setIsDeleteOpen(false);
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
          <ul className="divide-y divide-gray-100">
            {seniors.map((senior) => (
              <li key={senior.id} className="flex flex-wrap items-center gap-4 py-4 first:pt-0 last:pb-0">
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
                <button
                  type="button"
                  onClick={() => setEditedSenior(senior)}
                  aria-label={`Edytuj profil: ${getSeniorFullName(senior)}`}
                  className="flex items-center gap-2 rounded-xl px-3 py-2 text-sm font-semibold text-[#6B4D8C] cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
                >
                  <Pencil size={16} />
                  Edytuj
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>

      {deleteCandidate && (
        <DangerZone subtitle="Usunięcia profilu nie można cofnąć.">
          <p className="text-sm text-gray-600 max-w-2xl">
            Usuwa profil podopiecznego oraz wszystkie powiązane dane: przypomnienia, leki, wydarzenia, powiadomienia,
            dane telemetryczne i nagrania audio.
          </p>
          <div className="mt-4 flex flex-wrap items-center gap-3">
            <Dropdown
              value={deleteCandidate.id}
              onChange={setDeleteCandidateId}
              options={seniors.map((senior) => ({ value: senior.id, label: getSeniorFullName(senior) }))}
              minWidth="min-w-[240px]"
            />
            <DangerButton icon={<Trash2 size={16} />} onClick={() => setIsDeleteOpen(true)}>
              Usuń profil
            </DangerButton>
          </div>
        </DangerZone>
      )}

      {editedSenior && <SeniorFormModal senior={editedSenior} onClose={closeEdit} onSubmit={handleEdit} />}
      {isDeleteOpen && deleteCandidate && (
        <DeleteSeniorDialog senior={deleteCandidate} onConfirm={handleDelete} onClose={closeDelete} />
      )}
      {modals}
    </PageContainer>
  );
};
