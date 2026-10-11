import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import LanguageDetector from 'i18next-browser-languagedetector';
import en from './en.json';
import hi from './hi.json';
// Each feature owns its strings under its own top-level key (e.g. "platform.*")
import publicEn from '../features/public/i18n/en.json';
import publicHi from '../features/public/i18n/hi.json';
import platformEn from '../features/platform/i18n/en.json';
import platformHi from '../features/platform/i18n/hi.json';
import ownerEn from '../features/owner/i18n/en.json';
import ownerHi from '../features/owner/i18n/hi.json';
import staffEn from '../features/staff/i18n/en.json';
import staffHi from '../features/staff/i18n/hi.json';
import memberEn from '../features/member/i18n/en.json';
import memberHi from '../features/member/i18n/hi.json';
import accountEn from '../features/account/i18n/en.json';
import accountHi from '../features/account/i18n/hi.json';

const merge = (...bundles: object[]) => Object.assign({}, ...bundles);

void i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources: {
      en: { translation: merge(en, publicEn, platformEn, ownerEn, staffEn, memberEn, accountEn) },
      hi: { translation: merge(hi, publicHi, platformHi, ownerHi, staffHi, memberHi, accountHi) },
    },
    supportedLngs: ['en', 'hi'],
    fallbackLng: 'en',
    interpolation: { escapeValue: false },
    detection: { order: ['localStorage', 'navigator'], caches: ['localStorage'], lookupLocalStorage: 'pp-lang' },
  });

// <html lang> drives the Devanagari-first font order and line height (Design.md 3.2)
const syncLang = (lng: string) => {
  document.documentElement.lang = lng === 'hi' ? 'hi' : 'en';
};
syncLang(i18n.resolvedLanguage ?? 'en');
i18n.on('languageChanged', syncLang);

export default i18n;
