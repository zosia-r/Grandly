import { useCallback, useState } from 'react';
import { useSeniors } from './seniors-context';
import type { Senior, SeniorFormData } from './seniors-data';
import { SeniorFormModal } from './SeniorFormModal';
import { PairingQrModal } from '../login/PairingQrModal';

// Adding a senior and then pairing their phone; render `modals` where the flow is started from
export const useAddSeniorFlow = () => {
  const { addSenior } = useSeniors();
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [pairingSenior, setPairingSenior] = useState<Senior | null>(null);

  const openAddSenior = useCallback(() => setIsAddModalOpen(true), []);
  const closeAddModal = useCallback(() => setIsAddModalOpen(false), []);
  const closePairingModal = useCallback(() => setPairingSenior(null), []);

  // Errors propagate to SeniorFormModal, which shows them and keeps the form open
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

  return { openAddSenior, modals };
};
