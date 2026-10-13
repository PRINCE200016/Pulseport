import { afterEach, describe, expect, it } from 'vitest';
import i18n from '../i18n/i18n';
import { formatCompactCurrency, formatMonth } from './format';

afterEach(async () => {
  await i18n.changeLanguage('en');
});

describe('formatCompactCurrency', () => {
  it('uses Indian units in English, never "T" for thousands', async () => {
    await i18n.changeLanguage('en');
    expect([0, 950, 5000, 4500, 150000, 12_34_567, 2_50_00_000].map(formatCompactCurrency)).toEqual([
      '₹0', '₹950', '₹5K', '₹4.5K', '₹1.5L', '₹12.3L', '₹2.5Cr',
    ]);
  });

  it('uses the Hindi words in Hindi', async () => {
    await i18n.changeLanguage('hi');
    expect(formatCompactCurrency(5000)).toContain('हज़ार');
    expect(formatCompactCurrency(150000)).toContain('लाख');
  });
});

describe('formatMonth', () => {
  it('formats a yyyy-MM month long and short', async () => {
    await i18n.changeLanguage('en');
    expect(formatMonth('2026-10')).toBe('Oct 2026');
    expect(formatMonth('2026-10-01', true)).toBe('Oct');
    expect(formatMonth(undefined)).toBe('-');
  });
});
