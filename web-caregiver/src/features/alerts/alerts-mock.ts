import type { AlertItem } from './alerts-data';

// Data odniesienia dla grupowania "DZIŚ" / "WCZORAJ" w mocku
export const MOCK_TODAY = '2026-09-18';

// Mock — GET /api/v1/seniors/{senior_id}/alerts (pagination.totalItems: 4, unreadCount: 2)
export const mockAlerts: AlertItem[] = [
  // DZIŚ — 18.09.2026
  { id: 'alert-1', type: 'SOS', severity: 'CRITICAL', categoryLabel: 'PILNE — SOS', title: 'Naciśnięto przycisk SOS. Lokalizacja GPS wysłana do centrum alarmowego.', timestamp: '2026-09-18T09:12:00Z', isRead: false },
  { id: 'alert-2', type: 'INACTIVITY', severity: 'WARNING', categoryLabel: 'ALERT — RUTYNA', title: 'Rutyna poranna nieoznaczona jako wykonana przez ponad 30 minut.', timestamp: '2026-09-18T09:30:00Z', isRead: false },
  { id: 'alert-6', type: 'DEVICE_BATTERY', severity: 'WARNING', categoryLabel: 'URZĄDZENIE — BATERIA', title: 'Niski poziom baterii opaski monitorującej (18%). Prosimy o naładowanie.', timestamp: '2026-09-18T10:45:00Z', isRead: true },

  // WCZORAJ — 17.09.2026
  { id: 'alert-10', type: 'VITALS', severity: 'WARNING', categoryLabel: 'ALERT — CIŚNIENIE', title: 'Ciśnienie krwi powyżej normy: 138/88 mmHg. Monitoruj stan seniora.', timestamp: '2026-09-17T19:15:00Z', isRead: true },
];
