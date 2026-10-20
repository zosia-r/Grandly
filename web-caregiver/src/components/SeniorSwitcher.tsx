import { useCallback, useEffect, useRef, useState } from 'react';
import { Check, ChevronDown, UserPlus } from 'lucide-react';
import { listSeniors } from '../api/seniors';
import {
  getSeniorFullName,
  getSeniorInitials,
  type Senior,
  type SeniorFormData,
} from '../features/seniors/seniors-data';
import { AddSeniorModal } from './AddSeniorModal';
import { PairingQrModal } from './PairingQrModal';
export const SeniorSwitcher = () => {
  const [seniors, setSeniors] = useState<Senior[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [isOpen, setIsOpen] = useState(false);
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [pairingSenior, setPairingSenior] = useState<Senior | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);

  const selected = seniors.find((senior) => senior.id === selectedId) ?? null;

  useEffect(() => {
    let cancelled = false;
    listSeniors()
      .then((loaded) => {
        if (cancelled) return;
        setSeniors(loaded);
        setSelectedId((current) => current ?? loaded[0]?.id ?? null);
      })
      .catch(() => {
        if (!cancelled) setLoadFailed(true);
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const placeholderLabel = isLoading
    ? 'Ładowanie…'
    : loadFailed
      ? 'Nie udało się pobrać podopiecznych'
      : 'Brak podopiecznych';

  useEffect(() => {
    if (!isOpen) return;
    const handleClickOutside = (event: MouseEvent) => {
      if (!containerRef.current?.contains(event.target as Node)) setIsOpen(false);
    };
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setIsOpen(false);
    };
    document.addEventListener('mousedown', handleClickOutside);
    document.addEventListener('keydown', handleEscape);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleEscape);
    };
  }, [isOpen]);

  const handleSelect = (id: string) => {
    setSelectedId(id);
    setIsOpen(false);
  };

  const handleAddSenior = () => {
    setIsOpen(false);
    setIsAddModalOpen(true);
  };

  const closeAddModal = useCallback(() => setIsAddModalOpen(false), []);
  const closePairingModal = useCallback(() => setPairingSenior(null), []);

  // MOCK: the new senior lives only in local state until POST /seniors is wired up
  const handleAddSeniorSubmit = (data: SeniorFormData) => {
    const newSenior: Senior = { id: crypto.randomUUID(), ...data };
    setSeniors((current) => [...current, newSenior]);
    setSelectedId(newSenior.id);
    setIsAddModalOpen(false);
    setPairingSenior(newSenior);
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setIsOpen((open) => !open)}
        aria-haspopup="listbox"
        aria-expanded={isOpen}
        className="w-full flex items-center gap-3 bg-[#4A2470] hover:bg-[#542a7d] p-3 rounded-xl text-left cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/40"
      >
        <div className="w-10 h-10 rounded-full bg-gradient-to-br from-[#8873AD] to-[#6B4D8C] flex items-center justify-center font-bold text-sm flex-shrink-0">
          {selected ? getSeniorInitials(selected) : '?'}
        </div>
        <div className="min-w-0 flex-1">
          <p className="text-[11px] uppercase tracking-wide text-gray-300">Podopieczny</p>
          <p className="font-semibold text-sm leading-snug wrap-break-word">
            {selected ? getSeniorFullName(selected) : placeholderLabel}
          </p>
        </div>
        <ChevronDown
          size={18}
          className={`text-gray-300 flex-shrink-0 transition-transform duration-200 ${isOpen ? 'rotate-180' : ''}`}
        />
      </button>

      {isOpen && (
        <div className="absolute left-0 right-0 mt-2 z-40 bg-white text-gray-800 rounded-xl shadow-lg ring-1 ring-black/5 overflow-hidden">
          <ul role="listbox" className="max-h-64 overflow-y-auto py-1">
            {seniors.map((senior) => {
              const isSelected = senior.id === selectedId;
              return (
                <li key={senior.id}>
                  <button
                    type="button"
                    role="option"
                    aria-selected={isSelected}
                    onClick={() => handleSelect(senior.id)}
                    className={`w-full flex items-center gap-3 px-3 py-2.5 text-sm text-left cursor-pointer transition-colors ${
                      isSelected ? 'bg-[#F0EBF7] text-[#3A1A5C]' : 'hover:bg-gray-50'
                    }`}
                  >
                    <div className="w-8 h-8 rounded-full bg-gradient-to-br from-[#3A1A5C] to-[#8873AD] text-white flex items-center justify-center font-bold text-xs flex-shrink-0">
                      {getSeniorInitials(senior)}
                    </div>
                    <span className="flex-1 min-w-0 font-medium leading-snug wrap-break-word">{getSeniorFullName(senior)}</span>
                    {isSelected && <Check size={16} className="text-[#6B4D8C] flex-shrink-0" />}
                  </button>
                </li>
              );
            })}
          </ul>
          <button
            type="button"
            onClick={handleAddSenior}
            className="w-full flex items-center gap-3 px-3 py-3 text-sm font-medium text-[#6B4D8C] border-t border-gray-100 cursor-pointer hover:bg-[#F0EBF7] transition-colors"
          >
            <div className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full border-[1.5px] border-dashed border-[#C9BCE3] text-[#8873AD]">
              <UserPlus size={15} strokeWidth={1.75} />
            </div>
            Dodaj podopiecznego
          </button>
        </div>
      )}

      {isAddModalOpen && <AddSeniorModal onClose={closeAddModal} onSubmit={handleAddSeniorSubmit} />}
      {pairingSenior && <PairingQrModal senior={pairingSenior} onClose={closePairingModal} />}
    </div>
  );
};
