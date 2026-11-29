import { describe, expect, it } from 'vitest';
import { normalizeTime, timeOptions } from '../../src/validation/time';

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

describe('timeOptions', () => {
  it('lists the whole day at the given step', () => {
    expect(timeOptions(30)).toHaveLength(48);
    expect(timeOptions(15).slice(0, 3)).toEqual(['00:00', '00:15', '00:30']);
    expect(timeOptions(15).at(-1)).toBe('23:45');
  });
});
