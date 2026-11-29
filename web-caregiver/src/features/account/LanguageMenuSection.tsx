import { Languages } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { LANGUAGES, SUPPORTED_LANGUAGES, toLanguage } from '../../i18n/languages';

// Language choice in the account menu: one row with a PL | EN toggle; the detector remembers it in localStorage
export const LanguageMenuSection = () => {
  const { t, i18n } = useTranslation('account');
  const current = toLanguage(i18n.resolvedLanguage);

  return (
    <div className="flex items-center gap-3 border-t border-gray-100 px-3 py-3 text-sm font-medium text-[#6B4D8C]">
      <div className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full bg-[#F2F0F8] text-[#8873AD]">
        <Languages size={16} strokeWidth={1.75} />
      </div>
      <span id="account-language-label" className="flex-1 min-w-0">
        {t('menu.language')}
      </span>
      <div role="group" aria-labelledby="account-language-label" className="flex rounded-lg bg-[#F2F0F8] p-0.5">
        {LANGUAGES.map((language) => {
          const active = language === current;
          return (
            <button
              key={language}
              type="button"
              role="menuitemradio"
              aria-checked={active}
              aria-label={SUPPORTED_LANGUAGES[language].label}
              title={SUPPORTED_LANGUAGES[language].label}
              onClick={() => void i18n.changeLanguage(language)}
              className={`min-w-9 rounded-md px-2 py-1 text-xs font-bold uppercase cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#8873AD]/40 ${
                active ? 'bg-[#6B4D8C] text-white shadow-sm' : 'text-gray-500 hover:text-[#3A1A5C]'
              }`}
            >
              {language}
            </button>
          );
        })}
      </div>
    </div>
  );
};
