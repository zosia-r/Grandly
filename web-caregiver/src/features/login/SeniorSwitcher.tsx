import { useRef, useState } from 'react';
import { Check, ChevronDown, RotateCw, Users } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { getSeniorFullName } from '../seniors/seniors-data';
import { useSeniors } from '../seniors/seniors-context';
import { SeniorAvatar } from '../seniors/SeniorAvatar';
import { useSelectSeniorWithPopup } from '../seniors/useSelectSeniorWithPopup';
import { useDismiss } from '../../hooks/useDismiss';
import { MenuAction, menuPanelClass } from '../../components/menu';
import { ROUTES } from '../../routes';

export const SeniorSwitcher = ({
  onNavigate,
  variant = 'sidebar',
}: {
  onNavigate?: () => void;
  variant?: 'sidebar' | 'topbar';
}) => {
  const { t } = useTranslation(['seniors', 'common', 'layout']);
  const { seniors, selectedSenior: selected, isLoading, loadFailed, reloadSeniors } = useSeniors();
  const { select: selectSenior, popup } = useSelectSeniorWithPopup();
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  const selectedId = selected?.id ?? null;

  const placeholderLabel = isLoading
    ? t('common:loading')
    : loadFailed
      ? t('switcher.loadError')
      : t('switcher.empty');

  useDismiss(containerRef, isOpen, setIsOpen);

  const isTopbar = variant === 'topbar';

  const handleSelect = (id: string) => {
    selectSenior(id);
    setIsOpen(false);
  };

  const handleManageSeniors = () => {
    setIsOpen(false);
    onNavigate?.();
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setIsOpen((open) => !open)}
        aria-haspopup="listbox"
        aria-expanded={isOpen}
        aria-label={isTopbar ? t('switcher.trigger', { name: selected ? getSeniorFullName(selected) : placeholderLabel }) : undefined}
        className={
          isTopbar
            ? 'max-w-full flex items-center gap-2 rounded-xl py-1 pl-1 pr-2 text-left text-gray-800 cursor-pointer transition-colors hover:bg-[#F2F0F8] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20'
            : 'w-full flex items-center gap-3 bg-[#4A2470] hover:bg-[#542a7d] p-3 rounded-xl text-left cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/40'
        }
      >
        {selected ? (
          <SeniorAvatar
            firstName={selected.first_name}
            lastName={selected.last_name}
            photoUrl={selected.photo_url}
            size={isTopbar ? 'sm' : undefined}
          />
        ) : (
          <div
            className={`rounded-full bg-gradient-to-br from-[#8873AD] to-[#6B4D8C] text-white flex items-center justify-center font-bold text-sm flex-shrink-0 ${
              isTopbar ? 'w-8 h-8' : 'w-10 h-10'
            }`}
          >
            ?
          </div>
        )}
        {isTopbar ? (
          <span className="min-w-0 truncate text-sm font-semibold">
            {selected ? getSeniorFullName(selected) : placeholderLabel}
          </span>
        ) : (
          <div className="min-w-0 flex-1">
            <p className="text-[11px] uppercase tracking-wide text-gray-300">{t('switcher.label')}</p>
            <p className="font-semibold text-sm leading-snug wrap-break-word">
              {selected ? getSeniorFullName(selected) : placeholderLabel}
            </p>
          </div>
        )}
        <ChevronDown
          size={isTopbar ? 16 : 18}
          className={`flex-shrink-0 transition-transform duration-200 ${isTopbar ? 'text-gray-400' : 'text-gray-300'} ${
            isOpen ? 'rotate-180' : ''
          }`}
        />
      </button>

      {/* The topbar one has no room for it; the sidebar one offers the retry */}
      {loadFailed && !isTopbar && (
        <button
          type="button"
          onClick={reloadSeniors}
          className="mt-2 flex w-full items-center justify-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-medium text-gray-300 cursor-pointer transition-colors hover:bg-[#4A2470] hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/40"
        >
          <RotateCw size={14} />
          {t('common:retry')}
        </button>
      )}

      {isOpen && (
        <div
          className={`absolute left-0 mt-2 z-40 ${isTopbar ? 'w-72 max-w-[calc(100vw-2rem)]' : 'right-0'} ${menuPanelClass}`}
        >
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
                    <SeniorAvatar
                      firstName={senior.first_name}
                      lastName={senior.last_name}
                      photoUrl={senior.photo_url}
                      size="sm"
                    />
                    <span className="flex-1 min-w-0 font-medium leading-snug wrap-break-word">{getSeniorFullName(senior)}</span>
                    {isSelected && <Check size={16} className="text-[#6B4D8C] flex-shrink-0" />}
                  </button>
                </li>
              );
            })}
          </ul>
          <MenuAction
            to={ROUTES.seniors}
            onClick={handleManageSeniors}
            icon={<Users size={15} strokeWidth={1.75} />}
            label={t('layout:routes.seniors')}
            className="border-t border-gray-100"
          />
        </div>
      )}
      {popup}
    </div>
  );
};
