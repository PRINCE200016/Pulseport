import { useEffect } from 'react';
import { App as CapacitorApp } from '@capacitor/app';
import type { PluginListenerHandle } from '@capacitor/core';
import { Capacitor } from '@capacitor/core';
import i18n from '../i18n/i18n';
import { toast } from '../app/navigation';

/** Pages where back leaves the app instead of going further back. */
const AREA_HOMES = ['/', '/app', '/owner', '/branch', '/platform', '/login'];
/** A second back press within this time exits. */
export const EXIT_WINDOW_MS = 2000;

export type BackAction = 'close-overlay' | 'go-back' | 'confirm-exit' | 'exit';

/**
 * What the Android back button does (D63): close an open sheet or dialog first; else go back in
 * the app's history; at an area home, the first press asks "press again to exit" and a second press
 * within 2 s exits.
 */
export const decideBack = (s: { overlayOpen: boolean; canGoBack: boolean; atHome: boolean; lastPressAt: number; now: number }): BackAction => {
  if (s.overlayOpen) return 'close-overlay';
  if (s.canGoBack && !s.atHome) return 'go-back';
  return s.now - s.lastPressAt <= EXIT_WINDOW_MS ? 'exit' : 'confirm-exit';
};

/** The topmost open dialog or sheet (antd Modal/Drawer, the More sheet, route sheets), if any. */
const openOverlay = () => {
  const dialogs = [...document.querySelectorAll<HTMLElement>('[role="dialog"]')].filter((el) => el.offsetParent !== null || el.getClientRects().length > 0);
  return dialogs[dialogs.length - 1] ?? null;
};

/** React Router keeps the position in its history entries; above 0 there is somewhere to go back to. */
const routerCanGoBack = () => ((window.history.state as { idx?: number } | null)?.idx ?? 0) > 0;

const atAreaHome = () => AREA_HOMES.includes(window.location.pathname.replace(/\/+$/, '') || '/');

let lastPressAt = 0;

/** Handles one back press inside the Android app. */
export const handleBackPress = (exit: () => void, now = Date.now()) => {
  const overlay = openOverlay();
  const action = decideBack({ overlayOpen: !!overlay, canGoBack: routerCanGoBack(), atHome: atAreaHome(), lastPressAt, now });
  if (action === 'close-overlay') {
    // Every sheet and dialog closes on Esc; route sheets navigate back when they close
    (overlay?.querySelector<HTMLElement>('[tabindex]') ?? overlay)?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', bubbles: true }));
  } else if (action === 'go-back') {
    window.history.back();
  } else if (action === 'confirm-exit') {
    lastPressAt = now;
    toast.info(i18n.t('nav.pressBackToExit'));
  } else {
    lastPressAt = 0;
    exit();
  }
  return action;
};

/** Test helper: forget the last press. */
export const resetBackPress = () => {
  lastPressAt = 0;
};

/**
 * Inside the Android app, takes over the back button (D63). Older installs (v1.0) have no App
 * plugin, so it does nothing there. The listener handle is kept and removed in a real cleanup.
 */
export const useAndroidBackButton = () => {
  useEffect(() => {
    if (!Capacitor.isNativePlatform() || !Capacitor.isPluginAvailable('App')) return;
    let handle: PluginListenerHandle | undefined;
    let disposed = false;
    void CapacitorApp.addListener('backButton', () => {
      handleBackPress(() => void CapacitorApp.exitApp());
    }).then((h) => {
      if (disposed) void h.remove();
      else handle = h;
    });
    return () => {
      disposed = true;
      void handle?.remove();
    };
  }, []);
};
