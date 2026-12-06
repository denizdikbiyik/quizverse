import { useColorScheme } from 'react-native';

const light = {
  bg: '#F6F5FF',
  card: '#FFFFFF',
  text: '#17142B',
  muted: '#6B6785',
  border: '#E4E1F5',
  primary: '#5B4BFF',
  primarySoft: '#ECEAFF',
  onPrimary: '#FFFFFF',
  gold: '#F5B301',
  success: '#12A150',
  successSoft: '#E3F7EC',
  danger: '#E5484D',
  dangerSoft: '#FDEBEC',
  warning: '#D97706',
};

const dark: typeof light = {
  bg: '#0F0D1C',
  card: '#1A1730',
  text: '#F2F0FF',
  muted: '#A19DBE',
  border: '#2C2848',
  primary: '#8B7EFF',
  primarySoft: '#2A2550',
  onPrimary: '#FFFFFF',
  gold: '#FFC83D',
  success: '#3DD68C',
  successSoft: '#163828',
  danger: '#FF6369',
  dangerSoft: '#3B1A1D',
  warning: '#F59E0B',
};

export type Palette = typeof light;

export function useTheme(): Palette {
  return useColorScheme() === 'dark' ? dark : light;
}

export const radius = { sm: 8, md: 14, lg: 20, pill: 999 };
export const space = (n: number) => n * 4;
