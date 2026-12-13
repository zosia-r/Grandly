import { describe, expect, it } from 'vitest';
import { formatAlertDateTime } from '../../../src/features/alerts/alerts-data';
import { i18n } from '../../../src/i18n';

describe('formatAlertDateTime', () => {
  it('tells apart the same task on different days', async () => {
    await i18n.changeLanguage('pl');
    const today = '2026-12-13';
    expect(formatAlertDateTime('2026-12-13T19:30:00Z', 'Europe/Warsaw', today)).toBe('Dziś, 20:30');
    expect(formatAlertDateTime('2026-12-12T19:30:00Z', 'Europe/Warsaw', today)).toBe('Wczoraj, 20:30');
    expect(formatAlertDateTime('2026-12-10T19:30:00Z', 'Europe/Warsaw', today)).toMatch(/^10 gru.*, 20:30$/);
  });
});
