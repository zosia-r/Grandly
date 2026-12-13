import { describe, expect, it } from 'vitest';
import { parseWholeNumber, validateEntryDate, validateEntryTime, validateRecurrence } from '../../../src/features/calendar/calendar-validation';

const timeZone = 'Europe/Warsaw';
// 2026-11-16 12:00 in Warsaw (UTC+1)
const now = Date.parse('2026-11-16T11:00:00Z');

describe('validateEntryDate', () => {
  it('rejects a past date', () => {
    expect(validateEntryDate({ date: '2026-11-15', timeZone, now })).toBeDefined();
  });

  it('does not plan a birthday (all-day) for today, but from tomorrow on', () => {
    expect(validateEntryDate({ date: '2026-11-16', timeZone, now, isAllDay: true })).toBe(
      'Urodzin nie można zaplanować na dziś. Wybierz jutro lub późniejszy dzień.',
    );
    expect(validateEntryDate({ date: '2026-11-17', timeZone, now, isAllDay: true })).toBeUndefined();
    // Editing a birthday that already starts today keeps it
    expect(validateEntryDate({ date: '2026-11-16', timeZone, now, isAllDay: true, allowPast: true })).toBeUndefined();
  });

  it('accepts today and later', () => {
    expect(validateEntryDate({ date: '2026-11-16', timeZone, now })).toBeUndefined();
    expect(validateEntryDate({ date: '2027-01-01', timeZone, now })).toBeUndefined();
  });

  it('allows a past date when editing an unchanged start', () => {
    expect(validateEntryDate({ date: '2026-10-01', timeZone, now, allowPast: true })).toBeUndefined();
  });

  it('rejects dates more than 5 years ahead and invalid dates', () => {
    expect(validateEntryDate({ date: '2031-11-17', timeZone, now })).toBeDefined();
    expect(validateEntryDate({ date: '2027-02-30', timeZone, now })).toBeDefined();
    expect(validateEntryDate({ date: '', timeZone, now })).toBeDefined();
  });
});

describe('validateEntryTime', () => {
  const base = { date: '2026-11-16', isAllDay: false, timeZone, now };

  it('rejects a time that has passed today', () => {
    expect(validateEntryTime({ ...base, time: '11:55' })).toBeDefined();
    expect(validateEntryTime({ ...base, time: '12:00' })).toBeDefined();
  });

  it('accepts a later time today and any time on a later day', () => {
    expect(validateEntryTime({ ...base, time: '12:05' })).toBeUndefined();
    expect(validateEntryTime({ ...base, date: '2026-11-17', time: '06:00' })).toBeUndefined();
  });

  it('accepts all-day entries today', () => {
    expect(validateEntryTime({ ...base, time: '', isAllDay: true })).toBeUndefined();
  });

  it('rejects malformed times', () => {
    expect(validateEntryTime({ ...base, date: '2026-11-17', time: '25:00' })).toBeDefined();
  });
});

describe('validateRecurrence', () => {
  const base = { frequency: 'DAILY' as const, interval: '1', end: 'NEVER' as const, until: '', count: '10', date: '2026-11-20', timeZone, now };

  it('accepts a valid rule', () => {
    expect(validateRecurrence(base)).toEqual({});
  });

  it.each(['0', '1e3', '-1', '1.5', '', '366'])('rejects interval %j', (interval) => {
    expect(validateRecurrence({ ...base, interval }).interval).toBeDefined();
  });

  it('limits the interval per unit', () => {
    expect(validateRecurrence({ ...base, frequency: 'WEEKLY', interval: '53' }).interval).toBeDefined();
    expect(validateRecurrence({ ...base, frequency: 'YEARLY', interval: '10' }).interval).toBeUndefined();
  });

  it('rejects an end date before the start or in the past', () => {
    expect(validateRecurrence({ ...base, end: 'UNTIL', until: '2026-11-19' }).until).toBeDefined();
    expect(validateRecurrence({ ...base, date: '2026-10-01', end: 'UNTIL', until: '2026-11-01' }).until).toBeDefined();
    expect(validateRecurrence({ ...base, end: 'UNTIL', until: '2026-12-01' }).until).toBeUndefined();
  });

  it('limits the count', () => {
    expect(validateRecurrence({ ...base, end: 'COUNT', count: '501' }).count).toBeDefined();
    expect(validateRecurrence({ ...base, end: 'COUNT', count: '0' }).count).toBeDefined();
    expect(validateRecurrence({ ...base, end: 'COUNT', count: '500' }).count).toBeUndefined();
  });
});

describe('parseWholeNumber', () => {
  it('accepts digits only', () => {
    expect(parseWholeNumber('12')).toBe(12);
    expect(parseWholeNumber('1e3')).toBeNull();
    expect(parseWholeNumber(' 2')).toBeNull();
  });
});
