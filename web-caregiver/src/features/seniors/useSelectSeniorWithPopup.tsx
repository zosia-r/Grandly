import { useCallback, useState } from 'react';
import { useSeniors } from './seniors-context';
import type { Senior } from './seniors-data';
import { SeniorSelectedModal } from './SeniorSelectedModal';

export const useSelectSeniorWithPopup = () => {
  const { seniors, selectedSenior, selectSenior } = useSeniors();
  const [shownSenior, setShownSenior] = useState<Senior | null>(null);

  const closePopup = useCallback(() => setShownSenior(null), []);

  const select = (id: string) => {
    if (id === selectedSenior?.id) return;
    selectSenior(id);
    setShownSenior(seniors.find((senior) => senior.id === id) ?? null);
  };

  const popup = shownSenior && <SeniorSelectedModal senior={shownSenior} onClose={closePopup} />;

  return { select, popup };
};
