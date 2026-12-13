import { describe, expect, it } from 'vitest';
import {
  PASSWORD_MIN_LENGTH,
  validateEmail,
  validateNewPassword,
  validatePasswordConfirmation,
  validatePasswordPresent,
} from '../../src/validation/credentials';

describe('validateEmail', () => {
  it.each([
    'anna@example.com',
    ' anna.nowak+test@sub.example.pl ',
    'ANNA@EXAMPLE.COM',
    `${'a'.repeat(64)}@example.com`,
    'o\'brien@example.co.uk',
    'anna@zażółć.pl',
  ])('accepts %j', (email) => {
    expect(validateEmail(email)).toBeUndefined();
  });

  it.each([
    '',
    '   ',
    'anna',
    'anna@',
    '@example.com',
    'anna@example',
    'an na@example.com',
    `${'a'.repeat(250)}@x.pl`,
    'te..st@example.com',
    '.test@example.com',
    'test.@example.com',
    'test@example.com.',
    'test@-example.com',
    'test@example-.com',
    'test@exa..mple.com',
    '<script>alert(1)</script>@x.com',
    'a@b@example.com',
    `${'a'.repeat(65)}@example.com`,
  ])(
    'rejects %j',
    (email) => {
      expect(validateEmail(email)).toBeDefined();
    },
  );

  it('asks for the address when empty', () => {
    expect(validateEmail('')).toBe('Podaj adres e-mail.');
  });
});

describe('validateNewPassword', () => {
  it.each(['haslo123', 'Zażółć1gęślą', '12345abc'])('accepts %j', (password) => {
    expect(validateNewPassword(password)).toBeUndefined();
  });

  it.each(['', 'abc12', 'abcdefgh', '12345678', 'a'.repeat(4097) + '1'])('rejects %j', (password) => {
    expect(validateNewPassword(password)).toBeDefined();
  });

  it('names the minimum length', () => {
    expect(validateNewPassword('abc1')).toContain(String(PASSWORD_MIN_LENGTH));
  });
});

describe('validatePasswordPresent', () => {
  it('accepts any non-empty password, also one not meeting the current rules', () => {
    expect(validatePasswordPresent('abc')).toBeUndefined();
    expect(validatePasswordPresent('')).toBeDefined();
  });
});

describe('validatePasswordConfirmation', () => {
  it('requires the same password', () => {
    expect(validatePasswordConfirmation('haslo123', 'haslo123')).toBeUndefined();
    expect(validatePasswordConfirmation('haslo123', 'haslo124')).toBeDefined();
    expect(validatePasswordConfirmation('haslo123', '')).toBeDefined();
  });
});
