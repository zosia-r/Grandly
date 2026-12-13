import { describe, expect, it } from 'vitest';
import { firstAllowedTime, isTimeAllowed, minuteOptions, minutesToTime, normalizeTime, timeOptions, timeToMinutes } from '../../src/validation/time';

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

describe('time picker helpers', () => {
  it('lists the minutes of the column', () => {
    expect(minuteOptions(15)).toEqual(['00', '15', '30', '45']);
    expect(minuteOptions(5)).toHaveLength(12);
  });

  it('allows only times from minTime on', () => {
    expect(isTimeAllowed('10:00')).toBe(true);
    expect(isTimeAllowed('09:59', '10:00')).toBe(false);
    expect(isTimeAllowed('10:00', '10:00')).toBe(true);
  });

  it('finds the first time left today', () => {
    expect(firstAllowedTime(15, '20:31')).toBe('20:45');
    expect(firstAllowedTime(15, '23:50')).toBeNull();
    expect(firstAllowedTime(15)).toBe('00:00');
  });

  it('converts between minutes and HH:MM', () => {
    expect(timeToMinutes('20:31')).toBe(1231);
    expect(minutesToTime(1232)).toBe('20:32');
  });
});
