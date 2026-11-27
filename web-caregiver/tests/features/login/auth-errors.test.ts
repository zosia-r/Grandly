import { describe, expect, it } from 'vitest';
import { authErrorCode, getAuthErrorMessage } from '../../../src/features/login/auth-errors';
import { i18n } from '../../../src/i18n';

const message = (key: string) => i18n.t(`login:authErrors.${key}` as never);

describe('getAuthErrorMessage', () => {
  it.each(['auth/popup-closed-by-user', 'auth/cancelled-popup-request'])('hides %s', (code) => {
    expect(getAuthErrorMessage({ code })).toBeNull();
  });

  it.each([
    // With and without email enumeration protection
    ['auth/invalid-credential', 'invalidCredential'],
    ['auth/wrong-password', 'invalidCredential'],
    ['auth/user-not-found', 'invalidCredential'],
    ['auth/email-already-in-use', 'emailAlreadyInUse'],
    ['auth/weak-password', 'weakPassword'],
    ['auth/password-does-not-meet-requirements', 'weakPassword'],
    ['auth/invalid-email', 'invalidEmail'],
    ['auth/operation-not-allowed', 'operationNotAllowed'],
    ['auth/unauthorized-continue-uri', 'unauthorizedDomain'],
    ['auth/too-many-requests', 'tooManyRequests'],
  ])('maps %s', (code, key) => {
    expect(getAuthErrorMessage({ code })).toBe(message(key));
  });

  it.each([{ code: 'auth/internal-error' }, new Error('boom'), null, undefined, 'text'])(
    'falls back to the default message for %j',
    (err) => {
      expect(getAuthErrorMessage(err)).toBe(message('default'));
    },
  );

  it('does not treat inherited object keys as known codes', () => {
    expect(getAuthErrorMessage({ code: 'toString' })).toBe(message('default'));
  });
});

describe('authErrorCode', () => {
  it.each([
    [{ code: 'auth/invalid-credential' }, 'auth/invalid-credential'],
    [{ code: 42 }, undefined],
    [{}, undefined],
    [null, undefined],
    [undefined, undefined],
    ['auth/invalid-credential', undefined],
  ])('%j -> %j', (err, expected) => {
    expect(authErrorCode(err)).toBe(expected);
  });
});
