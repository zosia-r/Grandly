import { Check, Languages } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { MenuAction } from '../../components/menu';
import { LANGUAGES, SUPPORTED_LANGUAGES, toLanguage } from '../../i18n/languages';

// Language choice in the account menu; the detector remembers it in localStorage
export const LanguageMenuSection = () => {
  const { t, i18n } = useTranslation('account');
  const current = toLanguage(i18n.resolvedLanguage);

  return (
    <div role="group" aria-labelledby="account-language-heading" className="border-t border-gray-100">
      <p
        id="account-language-heading"
        className="flex items-center gap-2 px-4 pt-3 pb-1 text-xs font-semibold uppercase tracking-wide text-gray-400"
      >
        <Languages size={14} strokeWidth={1.75} />
        {t('menu.language')}
      </p>
      {LANGUAGES.map((language) => (
        <MenuAction
          key={language}
          role="menuitemradio"
          checked={language === current}
          icon={<span className="text-xs font-bold uppercase">{language}</span>}
          label={SUPPORTED_LANGUAGES[language].label}
          trailing={language === current && <Check size={16} className="flex-shrink-0 text-[#6B4D8C]" />}
          onClick={() => void i18n.changeLanguage(language)}
        />
      ))}
    </div>
  );
};
