import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { decideBack, EXIT_WINDOW_MS, handleBackPress, resetBackPress } from './backButton';
import { setToaster } from '../app/navigation';
import '../i18n/i18n';

describe('decideBack (Android back button, D63)', () => {
  const base = { overlayOpen: false, canGoBack: false, atHome: false, lastPressAt: 0, now: 10_000 };

  it('closes an open sheet or dialog first', () => {
    expect(decideBack({ ...base, overlayOpen: true, canGoBack: true })).toBe('close-overlay');
  });

  it('goes back when there is history and the page is not an area home', () => {
    expect(decideBack({ ...base, canGoBack: true })).toBe('go-back');
  });

  it('at an area home asks first, and exits on a second press within 2 seconds', () => {
    expect(decideBack({ ...base, atHome: true, canGoBack: true })).toBe('confirm-exit');
    expect(decideBack({ ...base, atHome: true, lastPressAt: 9_000 })).toBe('exit');
    expect(decideBack({ ...base, atHome: true, lastPressAt: 10_000 - EXIT_WINDOW_MS - 1 })).toBe('confirm-exit');
  });
});

describe('handleBackPress', () => {
  const info = vi.fn();
  beforeEach(() => {
    resetBackPress();
    setToaster({ info, error: vi.fn(), success: vi.fn() });
  });
  afterEach(() => {
    document.body.innerHTML = '';
    vi.restoreAllMocks();
    window.history.replaceState(null, '', '/');
    info.mockReset();
  });

  it('sends Esc to an open sheet', () => {
    document.body.innerHTML = '<div role="dialog" tabindex="-1" id="sheet">Sheet</div>';
    const sheet = document.getElementById('sheet')!;
    vi.spyOn(sheet, 'getClientRects').mockReturnValue([{}] as unknown as DOMRectList);
    const keys: string[] = [];
    sheet.addEventListener('keydown', (e) => keys.push(e.key));
    expect(handleBackPress(vi.fn())).toBe('close-overlay');
    expect(keys).toEqual(['Escape']);
  });

  it('goes back in the app history on an inner page', () => {
    window.history.replaceState({ idx: 2 }, '', '/app/me/settings');
    const back = vi.spyOn(window.history, 'back').mockImplementation(() => undefined);
    expect(handleBackPress(vi.fn())).toBe('go-back');
    expect(back).toHaveBeenCalled();
  });

  it('on Home: first press shows the hint, a quick second press exits', () => {
    window.history.replaceState({ idx: 3 }, '', '/app');
    const exit = vi.fn();
    expect(handleBackPress(exit, 50_000)).toBe('confirm-exit');
    expect(info).toHaveBeenCalledWith('Press back again to exit');
    expect(exit).not.toHaveBeenCalled();
    expect(handleBackPress(exit, 51_000)).toBe('exit');
    expect(exit).toHaveBeenCalledTimes(1);
  });
});
