/** Endpoints come from EXPO_PUBLIC_* env vars (apps/quiz-app/.env). On a phone use the Mac's LAN IP. */
export const API_URL = (process.env.EXPO_PUBLIC_API_URL ?? 'http://localhost:8080').replace(/\/$/, '');
export const AUTH_ISSUER = process.env.EXPO_PUBLIC_AUTH_ISSUER ?? 'http://localhost:8180/realms/quizverse';
export const AUTH_CLIENT_ID = 'quiz-app';
