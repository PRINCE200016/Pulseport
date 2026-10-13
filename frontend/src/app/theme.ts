import { create } from 'zustand';
import { theme, type ThemeConfig } from 'antd';

// Design.md 3.6. UI preferences may live in localStorage; the access token never does.
export type ThemeChoice = 'system' | 'light' | 'dark';
export type ThemeMode = 'light' | 'dark';

const STORAGE_KEY = 'pp-theme';

const readChoice = (): ThemeChoice => {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return stored === 'light' || stored === 'dark' ? stored : 'system';
  } catch {
    return 'system';
  }
};

const systemPrefersDark = () =>
  typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-color-scheme: dark)').matches;

export const resolveMode = (choice: ThemeChoice): ThemeMode =>
  choice === 'system' ? (systemPrefersDark() ? 'dark' : 'light') : choice;

interface ThemeState {
  choice: ThemeChoice;
  mode: ThemeMode;
  setChoice: (choice: ThemeChoice) => void;
  syncSystem: () => void;
}

export const useThemeStore = create<ThemeState>((set, get) => ({
  choice: readChoice(),
  mode: resolveMode(readChoice()),
  setChoice: (choice) => {
    try {
      if (choice === 'system') localStorage.removeItem(STORAGE_KEY);
      else localStorage.setItem(STORAGE_KEY, choice);
    } catch {
      // storage blocked: the choice still applies for this visit
    }
    set({ choice, mode: resolveMode(choice) });
  },
  syncSystem: () => set({ mode: resolveMode(get().choice) }),
}));

/** Mirrors the mode to <html data-theme> and the browser theme colour (Design.md 3.6, 10). */
export const applyModeToDocument = (mode: ThemeMode) => {
  document.documentElement.dataset.theme = mode;
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', mode === 'dark' ? '#121D22' : '#F5F7F8');
};

const coarsePointer = () => typeof window !== 'undefined' && !!window.matchMedia?.('(pointer: coarse)').matches;

const shared = (): ThemeConfig['token'] => ({
  fontFamily: "'Mukta', 'Noto Sans Devanagari', system-ui, -apple-system, 'Segoe UI', sans-serif",
  fontSize: 15,
  borderRadius: 10,
  borderRadiusSM: 6,
  borderRadiusLG: 18,
  // 44 px controls on touch devices, 40 px with a fine pointer (3.3)
  controlHeight: coarsePointer() ? 44 : 40,
  controlHeightLG: 48,
  wireframe: false,
  motionDurationMid: '0.18s',
});

export const lightTheme = (): ThemeConfig => ({
  algorithm: theme.defaultAlgorithm,
  token: {
    ...shared(),
    colorPrimary: '#0D4A5E',
    colorLink: '#0D4A5E',
    colorSuccess: '#18784F',
    colorWarning: '#9A5B00',
    colorError: '#C2362F',
    colorInfo: '#2F6FB0',
    colorBgLayout: '#F5F7F8',
    colorBgContainer: '#FFFFFF',
    colorBorder: '#DCE3E6',
    colorBorderSecondary: '#E8EDEF',
    colorText: '#1C2A31',
    colorTextSecondary: '#52646C',
    colorTextTertiary: '#5F7077',
  },
  components: {
    Layout: { siderBg: '#FFFFFF', headerBg: '#FFFFFF', bodyBg: '#F5F7F8' },
    Menu: { itemSelectedBg: '#E6F0F3', itemSelectedColor: '#0D4A5E', itemBorderRadius: 8 },
    Table: { headerBg: '#F5F7F8', headerColor: '#52646C', rowHoverBg: '#F0F5F7', cellPaddingBlock: 12 },
    Card: { paddingLG: 20 },
    Button: { primaryShadow: 'none', fontWeight: 600 },
    Tag: { defaultBg: '#F5F7F8' },
  },
});

export const darkTheme = (): ThemeConfig => ({
  algorithm: theme.darkAlgorithm,
  token: {
    ...shared(),
    colorPrimary: '#5FB3CC',
    colorLink: '#5FB3CC',
    // The dark algorithm would derive a dim hover (#365C67, 2.1:1 on the surface) and a darker
    // error text (#CF635D, 4.1:1); keep both on the Design.md tokens instead
    colorLinkHover: '#7CC4D9',
    colorLinkActive: '#7CC4D9',
    colorSuccess: '#4CC28F',
    colorWarning: '#E6A23C',
    colorError: '#F0716A',
    colorErrorText: '#F0716A',
    colorErrorTextHover: '#F48A84',
    colorErrorTextActive: '#F48A84',
    colorInfo: '#6EA8E0',
    colorBgLayout: '#121D22',
    colorBgContainer: '#1A272E',
    colorBgElevated: '#22323A',
    colorBorder: '#2E4049',
    colorBorderSecondary: '#26363E',
    colorText: '#EEF2F3',
    colorTextSecondary: '#A9B8BE',
    colorTextTertiary: '#7D8F96',
  },
  components: {
    Layout: { siderBg: '#1A272E', headerBg: '#1A272E', bodyBg: '#121D22' },
    Menu: { itemSelectedBg: '#173B47', itemSelectedColor: '#7CC4D9', itemBorderRadius: 8 },
    Table: { headerBg: '#1E2C33', headerColor: '#A9B8BE', rowHoverBg: '#1F2F37', cellPaddingBlock: 12 },
    // colorError is a seed for the dark algorithm, which renders danger buttons in #CF635D (4.1:1)
    Button: { primaryShadow: 'none', fontWeight: 600, primaryColor: '#0B2530', colorError: '#F0716A', colorErrorHover: '#F48A84', colorErrorActive: '#F0716A' },
  },
});

export const getAntdTheme = (mode: ThemeMode): ThemeConfig => (mode === 'dark' ? darkTheme() : lightTheme());
