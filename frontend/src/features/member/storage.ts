// Browser storage can throw (private mode, blocked site data); every access is guarded and the UI
// works without it. Only per-device conveniences are kept here, never data.
type Area = 'local' | 'session';

const store = (area: Area): Storage | null => {
  try {
    return area === 'local' ? window.localStorage : window.sessionStorage;
  } catch {
    return null;
  }
};

export const readFlag = (area: Area, key: string): string | null => {
  try {
    return store(area)?.getItem(key) ?? null;
  } catch {
    return null;
  }
};

export const writeFlag = (area: Area, key: string, value: string) => {
  try {
    store(area)?.setItem(key, value);
  } catch {
    // storage unavailable: the flag simply does not persist
  }
};
