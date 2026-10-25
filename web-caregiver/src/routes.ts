export const ROUTES = {
  dashboard: '/',
  alerts: '/powiadomienia',
  calendar: '/kalendarz',
  reports: '/raporty',
  seniors: '/podopieczni',
  login: '/logowanie',
} as const;

export const ROUTE_LABELS: Record<string, string> = {
  [ROUTES.dashboard]: 'Dashboard',
  [ROUTES.alerts]: 'Powiadomienia',
  [ROUTES.calendar]: 'Kalendarz & Leki',
  [ROUTES.reports]: 'Raporty Zdrowotne',
  [ROUTES.seniors]: 'Zarządzaj seniorami',
};
