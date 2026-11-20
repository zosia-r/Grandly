import 'i18next';
import type { resources } from './resources';

// Typed keys: a key missing from the Polish files is a compile error
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: 'common';
    resources: (typeof resources)['pl'];
  }
}
