import { describe, expect, it } from 'vitest';
import { normalizePhoneNumber, validatePhoneNumber } from '../../src/validation/phone';

// The same cases as test_update_caregiver_phone_number(s) of the backend
describe('validatePhoneNumber', () => {
  it.each([
    ['+48600100200', '+48600100200'],
    ['+48 600 100 200', '+48600100200'],
    ['0048 600-100-200', '+48600100200'],
    ['+48 (22) 123.45.67', '+48221234567'],
    ['+44 20 7183 8750', '+442071838750'],
  ])('accepts %j as %s', (input, e164) => {
    expect(validatePhoneNumber(input)).toBeUndefined();
    expect(normalizePhoneNumber(input)).toBe(e164);
  });

  it.each([
    'abc',
    '123456',
    '600+100200',
    '+',
    '0000000000',
    '+48 000 000 000',
    '+999 123 456 789',
    '600 100 200',
    '+48 60010020',
    '+48<script>',
  ])('rejects %j', (input) => {
    expect(validatePhoneNumber(input)).toBeDefined();
  });

  it('asks for the country code when it is missing', () => {
    expect(validatePhoneNumber('600 100 200')).toContain('+48');
  });
});
