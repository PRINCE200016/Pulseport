// Lets non-React code (the API client) navigate and show toasts. App registers the real
// implementations on start; until then navigation falls back to a full page load.

type Navigate = (to: string, options?: { replace?: boolean; state?: unknown }) => void;
type Toast = { error: (text: string) => void; success: (text: string) => void; info: (text: string) => void };

let navigateImpl: Navigate = (to) => window.location.assign(to);
let toastImpl: Toast = { error: () => {}, success: () => {}, info: () => {} };

export const setNavigator = (fn: Navigate) => {
  navigateImpl = fn;
};
export const setToaster = (toast: Toast) => {
  toastImpl = toast;
};

export const navigateTo: Navigate = (to, options) => navigateImpl(to, options);
export const toast: Toast = {
  error: (text) => toastImpl.error(text),
  success: (text) => toastImpl.success(text),
  info: (text) => toastImpl.info(text),
};
