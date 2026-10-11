import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import LanguageDetector from 'i18next-browser-languagedetector';
import en from './en.json';
import hi from './hi.json';
// Public strings ship with the first screen; area strings register with their chunk (strings/*.ts)
import publicEn from '../features/public/i18n/en.json';
import publicHi from '../features/public/i18n/hi.json';

const merge = (...bundles: object[]) => Object.assign({}, ...bundles);

void i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources: {
      en: { translation: merge(en, publicEn) },
      hi: { translation: merge(hi, publicHi) },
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
