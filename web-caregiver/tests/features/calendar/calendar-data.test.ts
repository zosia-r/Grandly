import { describe, expect, it } from 'vitest';
import { buildRrule, isOneTimeOver, parseRrule, seriesChangesStart, seriesUntil } from '../../../src/features/calendar/calendar-data';

describe('parseRrule', () => {
  it('reads a rule built by the form', () => {
    const rule = { frequency: 'WEEKLY' as const, interval: 2, byDay: ['MO' as const, 'FR' as const], end: 'UNTIL' as const, until: '2027-01-31', count: 10 };
    expect(parseRrule(buildRrule(rule))).toEqual(rule);
  });

  it.each(['FREQ=WEEKLY;BYDAY=XX', 'FREQ=DAILY;INTERVAL=abc', 'FREQ=DAILY;COUNT=-1', 'FREQ=DAILY;UNTIL=bad', 'FREQ=HOURLY', 'FREQ=DAILY;BYHOUR=8'])(
    'returns null for %s',
    (rule) => expect(parseRrule(rule)).toBeNull()
  );
});

// 29 November 2026, 14:00 in Warsaw (UTC+1)
const NOW = Date.parse('2026-11-29T13:00:00Z');
const timeZone = 'Europe/Warsaw';

describe('isOneTimeOver', () => {
  it.each([
    ['2026-11-28', '20:00', false, true],
    ['2026-11-29', '13:59', false, true],
    ['2026-11-29', '14:00', false, true],
    ['2026-11-29', '14:01', false, false],
    ['2026-11-30', '08:00', false, false],
    // All-day: over only after its day
    ['2026-11-29', '00:00', true, false],
    ['2026-11-28', '00:00', true, true],
  ])('%s %s (all day: %s) -> %s', (date, time, isAllDay, expected) => {
    expect(isOneTimeOver({ date, time, isAllDay, timeZone, now: NOW })).toBe(expected);
  });
});

describe('seriesChangesStart', () => {
  it('starts today while both times are still ahead', () => {
    expect(seriesChangesStart({ initialTime: '18:00', time: '19:00', isAllDay: false, timeZone, now: NOW })).toBe('2026-11-29');
  });

  it.each([
    ['the old time has passed', '08:00', '19:00'],
    ['the new time has passed', '18:00', '09:00'],
  ])('starts tomorrow when %s', (_, initialTime, time) => {
    expect(seriesChangesStart({ initialTime, time, isAllDay: false, timeZone, now: NOW })).toBe('2026-11-30');
  });

  it('starts tomorrow for an all-day series', () => {
    expect(seriesChangesStart({ initialTime: '00:00', time: '00:00', isAllDay: true, timeZone, now: NOW })).toBe('2026-11-30');
  });
});

describe('seriesUntil', () => {
  it.each([
    ['FREQ=DAILY;UNTIL=20261128T235959', '2026-11-28'],
    ['FREQ=DAILY', null],
    ['FREQ=DAILY;COUNT=5', null],
    [null, null],
  ])('%s -> %s', (rule, expected) => expect(seriesUntil(rule)).toBe(expected));
});
