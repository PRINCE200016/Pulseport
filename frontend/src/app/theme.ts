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
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', mode === 'dark' ? '#071E28' : '#F3F7F7');
};

const coarsePointer = () => typeof window !== 'undefined' && !!window.matchMedia?.('(pointer: coarse)').matches;

const shared = (): ThemeConfig['token'] => ({
  fontFamily: "'Inter', 'Mukta', 'Noto Sans Devanagari', system-ui, -apple-system, 'Segoe UI', sans-serif",
  // Compact type (D91): 14 px body, headings derive from it
  fontSize: 14,
  borderRadius: 12,
  borderRadiusSM: 8,
  borderRadiusLG: 16,
  // 44 px controls on touch devices (touch target), 36 px with a fine pointer (3.3, D91)
  controlHeight: coarsePointer() ? 44 : 36,
  controlHeightLG: 44,
  wireframe: false,
  motionDurationMid: '0.18s',
  // Soft card shadows (visual refresh, D46)
  boxShadowTertiary: '0 1px 2px rgba(11, 43, 58, 0.05), 0 1px 3px rgba(11, 43, 58, 0.07)',
});

export const lightTheme = (): ThemeConfig => ({
  algorithm: theme.defaultAlgorithm,
  token: {
    ...shared(),
    colorPrimary: '#0F766E',
    colorLink: '#0F766E',
    // The default algorithm would derive a pale hover (under 3:1 on white); hover goes darker instead
    colorLinkHover: '#115E59',
    colorLinkActive: '#115E59',
    colorSuccess: '#18784F',
    colorWarning: '#9A5B00',
    colorError: '#C2362F',
    colorInfo: '#2F6FB0',
    colorBgLayout: '#F3F7F7',
    colorBgContainer: '#FFFFFF',
    colorBorder: '#DCE7E8',
    colorBorderSecondary: '#E8F0F1',
    colorText: '#0B2B3A',
    colorTextSecondary: '#3F5862',
    colorTextTertiary: '#557079',
  },
  components: {
    Layout: { siderBg: '#FFFFFF', headerBg: '#FFFFFF', bodyBg: '#F3F7F7' },
    Menu: { itemSelectedBg: '#E6FAF6', itemSelectedColor: '#0F766E', itemBorderRadius: 10, itemHeight: 40, itemMarginInline: 8 },
    Table: { headerBg: '#F3F7F7', headerColor: '#3F5862', rowHoverBg: '#EEF6F5', cellPaddingBlock: 10 },
    Card: { paddingLG: 16 },
    Button: { primaryShadow: '0 4px 12px rgba(15, 118, 110, 0.22)', fontWeight: 600 },
    Modal: { borderRadiusLG: 20 },
    Tag: { defaultBg: '#F3F7F7' },
  },
});

export const darkTheme = (): ThemeConfig => ({
  algorithm: theme.darkAlgorithm,
  token: {
    ...shared(),
    colorPrimary: '#2DD4BF',
    colorLink: '#2DD4BF',
    // The dark algorithm would derive a dim hover (a dim teal on the surface) and a darker
    // error text (#CF635D, 4.1:1); keep both on the Design.md tokens instead
    colorLinkHover: '#5EEAD4',
    colorLinkActive: '#5EEAD4',
    colorSuccess: '#4CC28F',
    colorWarning: '#E6A23C',
    colorError: '#F0716A',
    colorErrorText: '#F0716A',
    colorErrorTextHover: '#F48A84',
    colorErrorTextActive: '#F48A84',
    colorInfo: '#6EA8E0',
    colorBgLayout: '#071E28',
    colorBgContainer: '#0C2A36',
    colorBgElevated: '#113442',
    colorBorder: '#1C4250',
    colorBorderSecondary: '#173948',
    colorText: '#E8F3F2',
    colorTextSecondary: '#A9C3C6',
    colorTextTertiary: '#86A3A8',
  },
  components: {
    Layout: { siderBg: '#0C2A36', headerBg: '#0C2A36', bodyBg: '#071E28' },
    Menu: { itemSelectedBg: '#0F3B3B', itemSelectedColor: '#5EEAD4', itemBorderRadius: 10, itemHeight: 40, itemMarginInline: 8 },
    Table: { headerBg: '#0F303D', headerColor: '#A9C3C6', rowHoverBg: '#123745', cellPaddingBlock: 10 },
    // colorError is a seed for the dark algorithm, which renders danger buttons in #CF635D (4.1:1)
    Button: { primaryShadow: 'none', fontWeight: 600, primaryColor: '#04211F', colorError: '#F0716A', colorErrorHover: '#F48A84', colorErrorActive: '#F0716A' },
  },
});

export const getAntdTheme = (mode: ThemeMode): ThemeConfig => (mode === 'dark' ? darkTheme() : lightTheme());
