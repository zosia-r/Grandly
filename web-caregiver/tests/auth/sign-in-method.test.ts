import { EmailAuthProvider, GoogleAuthProvider } from 'firebase/auth';
import { describe, expect, it } from 'vitest';
import {
  GOOGLE_PROVIDER_ID,
  PASSWORD_PROVIDER_ID,
  isPasswordOnlyAccount,
} from '../../src/auth/sign-in-method';

describe('isPasswordOnlyAccount', () => {
  it('uses the same provider ids as Firebase', () => {
    expect(PASSWORD_PROVIDER_ID).toBe(EmailAuthProvider.PROVIDER_ID);
    expect(GOOGLE_PROVIDER_ID).toBe(GoogleAuthProvider.PROVIDER_ID);
  });

  it.each([
    [['password'], true],
    [['google.com'], false],
    // Google linked to a password account: re-authenticate with Google
    [['password', 'google.com'], false],
    [[], false],
  ])('%j -> %s', (providers, expected) => {
    expect(isPasswordOnlyAccount(providers)).toBe(expected);
  });
});
