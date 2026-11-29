import { describe, expect, it } from 'vitest';
import { HOUR_OPTIONS, MINUTE_OPTIONS, normalizeTime, normalizeTimePart } from '../../src/validation/time';

describe('normalizeTime', () => {
  it.each([
    ['9', '09:00'],
    ['09', '09:00'],
    ['930', '09:30'],
    ['0930', '09:30'],
    ['9:30', '09:30'],
    ['9.30', '09:30'],
    [' 23:59 ', '23:59'],
    ['0:5', '00:05'],
  ])('reads %j as %s', (raw, expected) => {
    expect(normalizeTime(raw)).toBe(expected);
  });

  it.each(['', '24', '25:00', '12:60', 'ab', '12:3a', '12345'])('rejects %j', (raw) => {
    expect(normalizeTime(raw)).toBeNull();
  });
});

describe('normalizeTimePart', () => {
  it.each([
    ['9', 23, '09'],
    ['09', 23, '09'],
    [' 23 ', 23, '23'],
    ['7', 59, '07'],
    ['59', 59, '59'],
  ])('reads %j (max %d) as %s', (raw, max, expected) => {
    expect(normalizeTimePart(raw, max)).toBe(expected);
  });

  it.each([['24', 23], ['60', 59], ['', 23], ['1a', 23], ['123', 59], ['-1', 23]])('rejects %j (max %d)', (raw, max) => {
    expect(normalizeTimePart(raw, max)).toBeNull();
  });
});

describe('options', () => {
  it('lists every hour and the minutes every 5', () => {
    expect(HOUR_OPTIONS).toHaveLength(24);
    expect(HOUR_OPTIONS.at(-1)).toBe('23');
    expect(MINUTE_OPTIONS.slice(0, 3)).toEqual(['00', '05', '10']);
    expect(MINUTE_OPTIONS.at(-1)).toBe('55');
  });
});
