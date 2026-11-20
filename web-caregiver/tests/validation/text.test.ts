import { describe, expect, it } from 'vitest';
import { sanitizeMultilineText, sanitizeText, validateEntryDescription, validateEntryTitle, validatePersonName } from '../../src/validation/text';

describe('validatePersonName', () => {
  it.each(['Anna', 'Łucja', 'Żaneta', 'Kowalska-Nowak', "O'Connor", 'Jan Maria', 'José'])('accepts %s', (name) => {
    expect(validatePersonName(name, 'firstName')).toBeUndefined();
  });

  it.each([
    '#%^&*', 'Jan2', '<script>alert(1)</script>', '-Anna', 'Anna-', "Jan''", 'Jan--Nowak',
    'A', '😀', 'Jan😀', 'Jan_Kowal', 'Jan.', '   ', '',
  ])('rejects %j', (name) => {
    expect(validatePersonName(name, 'firstName')).toBeDefined();
  });

  it('ignores zero-width characters and extra spaces', () => {
    expect(validatePersonName('  An\u200Bna  ', 'firstName')).toBeUndefined();
    expect(sanitizeText('  Jan \t  Maria\u200B ')).toBe('Jan Maria');
  });

  it('rejects names over 100 letters', () => {
    expect(validatePersonName('a'.repeat(101), 'lastName')).toBeDefined();
  });
});

describe('validateEntryTitle', () => {
  it.each(['Lek 500mg: 2x dziennie', 'Wizyta u dr. Nowaka (kardiolog)', 'Ciśnienie – 120/80', '„Urodziny” Ani!'])(
    'accepts %s',
    (title) => expect(validateEntryTitle(title)).toBeUndefined()
  );

  it.each(['<img src=x onerror=alert(1)>', '{{constructor}}', '`rm -rf`', 'a$b', 'x=1', 'a#b', 'a@b', 'a&b', '', ' ', 'a'])(
    'rejects %j',
    (title) => expect(validateEntryTitle(title)).toBeDefined()
  );

  it('rejects titles over 255 characters', () => {
    expect(validateEntryTitle('a'.repeat(256))).toBeDefined();
  });
});

describe('validateEntryDescription', () => {
  it('accepts empty and multiline text', () => {
    expect(validateEntryDescription('')).toBeUndefined();
    expect(validateEntryDescription('Linia 1\nLinia 2')).toBeUndefined();
  });

  it('rejects markup', () => {
    expect(validateEntryDescription('<script>alert(1)</script>')).toBeDefined();
  });

  it('keeps line breaks when sanitizing', () => {
    expect(sanitizeMultilineText(' a  b \r\n\n\n\nc\u200B ')).toBe('a b\n\nc');
  });
});
