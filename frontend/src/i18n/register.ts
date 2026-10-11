import i18n from './i18n';

/**
 * Adds a feature's strings when its chunk loads, so the main bundle carries only core and public
 * strings (Design.md 10 bundle budget). Deep-merges under the feature's own top-level key.
 */
export const registerStrings = (en: object, hi: object) => {
  i18n.addResourceBundle('en', 'translation', en, true, true);
  i18n.addResourceBundle('hi', 'translation', hi, true, true);
};
