import { useCallback, useState } from 'react';
import { useSeniors } from './seniors-context';
import type { Senior, SeniorFormData } from './seniors-data';
import { SeniorFormModal } from './SeniorFormModal';
import { PairingQrModal } from '../login/PairingQrModal';
import { PhotoSaveError } from '../photos/photo-file';
import type { PhotoChange } from '../photos/photo-draft';

export const useAddSeniorFlow = () => {
  const { addSenior, changeSeniorPhoto } = useSeniors();
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [pairingSenior, setPairingSenior] = useState<Senior | null>(null);
  const [photoWarning, setPhotoWarning] = useState<string | null>(null);

  const openAddSenior = useCallback(() => setIsAddModalOpen(true), []);
  const openPairing = useCallback((senior: Senior) => {
    setPhotoWarning(null);
    setPairingSenior(senior);
  }, []);
  const closeAddModal = useCallback(() => setIsAddModalOpen(false), []);
  const closePairingModal = useCallback(() => setPairingSenior(null), []);

  // The photo needs the new senior's id. If only the photo fails, the form still closes,
  // since submitting it again would add a second senior
  const handleSubmit = async (data: SeniorFormData, photo: PhotoChange) => {
    const newSenior = await addSenior(data);
    let warning: string | null = null;
    try {
      await changeSeniorPhoto(newSenior.id, photo);
    } catch (err) {
      warning = err instanceof PhotoSaveError ? err.message : null;
    }
    setIsAddModalOpen(false);
    setPhotoWarning(warning);
    setPairingSenior(newSenior);
  };

  const modals = (
    <>
      {isAddModalOpen && <SeniorFormModal onClose={closeAddModal} onSubmit={handleSubmit} />}
      {pairingSenior && (
        <PairingQrModal senior={pairingSenior} photoWarning={photoWarning} onClose={closePairingModal} />
      )}
    </>
  );

  return { openAddSenior, openPairing, modals };
};
