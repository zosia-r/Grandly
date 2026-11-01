import { createContext, useContext } from 'react';
import type { Senior, SeniorFormData } from './seniors-data';
import type { SeniorEdit } from './senior-local-changes';

interface SeniorsContextValue {
  seniors: Senior[];
  selectedSenior: Senior | null;
  isLoading: boolean;
  loadFailed: boolean;
  reloadSeniors: () => void;
  selectSenior: (id: string) => void;
  addSenior: (data: SeniorFormData) => Promise<Senior>;
  updateSenior: (id: string, edit: SeniorEdit) => void;
  deleteSenior: (id: string) => Promise<void>;
}

export const SeniorsContext = createContext<SeniorsContextValue | null>(null);

export const useSeniors = () => {
  const ctx = useContext(SeniorsContext);
  if (!ctx) throw new Error('useSeniors must be used within SeniorsProvider');
  return ctx;
};
