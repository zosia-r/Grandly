// YYYY-MM-DD date format for key purposes
export const formatDateKey = (date: Date): string => {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
};

import { formatDate } from '../../i18n/format';

// Date format of the current language for display purposes
export const formatDisplayDate = (date: Date): string => {
  return formatDate(date, {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });
};