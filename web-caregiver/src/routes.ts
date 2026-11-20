export const ROUTES = {
  dashboard: '/',
  alerts: '/powiadomienia',
  calendar: '/kalendarz',
  reports: '/raporty',
  seniors: '/podopieczni',
  login: '/logowanie',
} as const;

export type RouteName = keyof typeof ROUTES;

// Page titles are translated in the layout namespace under routes.<name>
export const ROUTE_NAMES: Record<string, RouteName> = Object.fromEntries(
  Object.entries(ROUTES).map(([name, path]) => [path, name as RouteName]),
);
