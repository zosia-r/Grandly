import plAccount from './locales/pl/account.json';
import plAlerts from './locales/pl/alerts.json';
import plCalendar from './locales/pl/calendar.json';
import plCommon from './locales/pl/common.json';
import plDashboard from './locales/pl/dashboard.json';
import plErrors from './locales/pl/errors.json';
import plLayout from './locales/pl/layout.json';
import plLogin from './locales/pl/login.json';
import plReports from './locales/pl/reports.json';
import plSeniors from './locales/pl/seniors.json';
import plValidation from './locales/pl/validation.json';
import enAccount from './locales/en/account.json';
import enAlerts from './locales/en/alerts.json';
import enCalendar from './locales/en/calendar.json';
import enCommon from './locales/en/common.json';
import enDashboard from './locales/en/dashboard.json';
import enErrors from './locales/en/errors.json';
import enLayout from './locales/en/layout.json';
import enLogin from './locales/en/login.json';
import enReports from './locales/en/reports.json';
import enSeniors from './locales/en/seniors.json';
import enValidation from './locales/en/validation.json';
import type { Language } from './languages';

// One namespace per feature; Polish is the source of the key types (see i18next.d.ts)
const pl = {
  account: plAccount,
  alerts: plAlerts,
  calendar: plCalendar,
  common: plCommon,
  dashboard: plDashboard,
  errors: plErrors,
  layout: plLayout,
  login: plLogin,
  reports: plReports,
  seniors: plSeniors,
  validation: plValidation,
};

export type Namespace = keyof typeof pl;

export const DEFAULT_NAMESPACE: Namespace = 'common';

export const resources: Record<Language, Record<Namespace, object>> & { pl: typeof pl } = {
  pl,
  en: {
    account: enAccount,
    alerts: enAlerts,
    calendar: enCalendar,
    common: enCommon,
    dashboard: enDashboard,
    errors: enErrors,
    layout: enLayout,
    login: enLogin,
    reports: enReports,
    seniors: enSeniors,
    validation: enValidation,
  },
};
