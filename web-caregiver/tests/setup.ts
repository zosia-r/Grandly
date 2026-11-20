import { i18n } from '../src/i18n';

// Messages are checked in Polish, whatever language the machine running the tests uses
await i18n.changeLanguage('pl');
