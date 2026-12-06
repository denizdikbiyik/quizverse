import { locale } from './i18n';

export const money = (cents: number, currency = 'TRY') =>
  (cents / 100).toLocaleString(locale(), { style: 'currency', currency });

export const dateTime = (iso?: string) => (iso ? new Date(iso).toLocaleString(locale()) : '');
