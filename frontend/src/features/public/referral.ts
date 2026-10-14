/**
 * Referral codes (add-on W2): PulsePort ads on gym pages and welcome kits link to `/?ref=GYM0007`.
 * The landing page remembers the code on this device for 90 days, so an owner who registers later
 * through the platform QR finds it prefilled. Only a gym code is stored, never personal data, and a
 * blocked or failing storage simply means no prefill.
 */
const KEY = 'pp-ref';
const DAYS_90 = 90 * 24 * 60 * 60 * 1000;
export const REFERRAL_CODE = /^[A-Za-z]{3}[0-9]{4,9}$/;

export const rememberReferral = (code: string | null, now = Date.now()) => {
  if (!code || !REFERRAL_CODE.test(code)) return;
  try {
    localStorage.setItem(KEY, JSON.stringify({ code: code.toUpperCase(), at: now }));
  } catch {
    // storage blocked (private mode): no prefill later
  }
};

/** The code from the URL first, else a remembered one younger than 90 days, else ''. */
export const referralCode = (search: string, now = Date.now()) => {
  const fromUrl = new URLSearchParams(search).get('ref');
  if (fromUrl && REFERRAL_CODE.test(fromUrl)) return fromUrl.toUpperCase();
  try {
    const saved = JSON.parse(localStorage.getItem(KEY) ?? 'null') as { code?: string; at?: number } | null;
    if (saved?.code && saved.at && now - saved.at < DAYS_90 && REFERRAL_CODE.test(saved.code)) return saved.code;
  } catch {
    // unreadable storage: no prefill
  }
  return '';
};
