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
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', mode === 'dark' ? '#0F0E1D' : '#F6F6FB');
};

const coarsePointer = () => typeof window !== 'undefined' && !!window.matchMedia?.('(pointer: coarse)').matches;

const shared = (): ThemeConfig['token'] => ({
  fontFamily: "'Inter', 'Mukta', 'Noto Sans Devanagari', system-ui, -apple-system, 'Segoe UI', sans-serif",
  fontSize: 15,
  borderRadius: 12,
  borderRadiusSM: 8,
  borderRadiusLG: 16,
  // 44 px controls on touch devices, 40 px with a fine pointer (3.3)
  controlHeight: coarsePointer() ? 44 : 40,
  controlHeightLG: 48,
  wireframe: false,
  motionDurationMid: '0.18s',
  // Soft card shadows (visual refresh, D46)
  boxShadowTertiary: '0 1px 2px rgba(23, 22, 43, 0.05), 0 1px 3px rgba(23, 22, 43, 0.07)',
});

export const lightTheme = (): ThemeConfig => ({
  algorithm: theme.defaultAlgorithm,
  token: {
    ...shared(),
    colorPrimary: '#4338CA',
    colorLink: '#4338CA',
    // The default algorithm would derive a pale hover (#9688E3, 3:1 on white); hover goes darker instead
    colorLinkHover: '#3730A3',
    colorLinkActive: '#3730A3',
    colorSuccess: '#18784F',
    colorWarning: '#9A5B00',
    colorError: '#C2362F',
    colorInfo: '#2F6FB0',
    colorBgLayout: '#F6F6FB',
    colorBgContainer: '#FFFFFF',
    colorBorder: '#E3E2EE',
    colorBorderSecondary: '#EEEDF5',
    colorText: '#17162B',
    colorTextSecondary: '#545372',
    colorTextTertiary: '#63627F',
  },
  components: {
    Layout: { siderBg: '#FFFFFF', headerBg: '#FFFFFF', bodyBg: '#F6F6FB' },
    Menu: { itemSelectedBg: '#ECEBFC', itemSelectedColor: '#4338CA', itemBorderRadius: 10, itemHeight: 44, itemMarginInline: 8 },
    Table: { headerBg: '#F6F6FB', headerColor: '#545372', rowHoverBg: '#F3F2FB', cellPaddingBlock: 12 },
    Card: { paddingLG: 20 },
    Button: { primaryShadow: '0 4px 12px rgba(67, 56, 202, 0.22)', fontWeight: 600 },
    Modal: { borderRadiusLG: 20 },
    Tag: { defaultBg: '#F6F6FB' },
  },
});

export const darkTheme = (): ThemeConfig => ({
  algorithm: theme.darkAlgorithm,
  token: {
    ...shared(),
    colorPrimary: '#A5A1FF',
    colorLink: '#A5A1FF',
    // The dark algorithm would derive a dim hover (a dim indigo on the surface) and a darker
    // error text (#CF635D, 4.1:1); keep both on the Design.md tokens instead
    colorLinkHover: '#BEBBFF',
    colorLinkActive: '#BEBBFF',
    colorSuccess: '#4CC28F',
    colorWarning: '#E6A23C',
    colorError: '#F0716A',
    colorErrorText: '#F0716A',
    colorErrorTextHover: '#F48A84',
    colorErrorTextActive: '#F48A84',
    colorInfo: '#6EA8E0',
    colorBgLayout: '#0F0E1D',
    colorBgContainer: '#181730',
    colorBgElevated: '#211F3D',
    colorBorder: '#2E2C52',
    colorBorderSecondary: '#26244A',
    colorText: '#ECECF7',
    colorTextSecondary: '#B0AFCB',
    colorTextTertiary: '#8E8DAD',
  },
  components: {
    Layout: { siderBg: '#181730', headerBg: '#181730', bodyBg: '#0F0E1D' },
    Menu: { itemSelectedBg: '#2A2758', itemSelectedColor: '#BEBBFF', itemBorderRadius: 10, itemHeight: 44, itemMarginInline: 8 },
    Table: { headerBg: '#1D1B38', headerColor: '#B0AFCB', rowHoverBg: '#232145', cellPaddingBlock: 12 },
    // colorError is a seed for the dark algorithm, which renders danger buttons in #CF635D (4.1:1)
    Button: { primaryShadow: 'none', fontWeight: 600, primaryColor: '#14123A', colorError: '#F0716A', colorErrorHover: '#F48A84', colorErrorActive: '#F0716A' },
  },
});

export const getAntdTheme = (mode: ThemeMode): ThemeConfig => (mode === 'dark' ? darkTheme() : lightTheme());
