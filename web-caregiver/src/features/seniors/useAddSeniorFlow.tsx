import { useCallback, useState } from 'react';
import { useSeniors } from './seniors-context';
import type { Senior, SeniorFormData } from './seniors-data';
import { SeniorFormModal } from './SeniorFormModal';
import { PairingQrModal } from '../login/PairingQrModal';

export const useAddSeniorFlow = () => {
  const { addSenior } = useSeniors();
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [pairingSenior, setPairingSenior] = useState<Senior | null>(null);

  const openAddSenior = useCallback(() => setIsAddModalOpen(true), []);
  const openPairing = useCallback((senior: Senior) => setPairingSenior(senior), []);
  const closeAddModal = useCallback(() => setIsAddModalOpen(false), []);
  const closePairingModal = useCallback(() => setPairingSenior(null), []);

  const handleSubmit = async (data: SeniorFormData) => {
    const newSenior = await addSenior(data);
    setIsAddModalOpen(false);
    setPairingSenior(newSenior);
  };

  const modals = (
    <>
      {isAddModalOpen && <SeniorFormModal onClose={closeAddModal} onSubmit={handleSubmit} />}
      {pairingSenior && <PairingQrModal senior={pairingSenior} onClose={closePairingModal} />}
    </>
  );

  return { openAddSenior, openPairing, modals };
};
