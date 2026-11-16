import { describe, expect, it } from 'vitest';
import { buildRrule, parseRrule } from '../../../src/features/calendar/calendar-data';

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
