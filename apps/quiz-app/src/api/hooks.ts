import { useQuery } from '@tanstack/react-query';
import { api } from './client';
import type {
  AppNotification, Engagement, MyReport, Ratings, AttemptSummary, Board, CategoryNode, CreditPackage, LedgerEntry, Page, Payment, QuizSummary, Reward, UserProfile,
} from './types';

interface SearchResult { items: QuizSummary[]; total: number }

export const useMe = () => useQuery({ queryKey: ['me'], queryFn: () => api<UserProfile>('/api/users/me') });
export const useWallet = () => useQuery({ queryKey: ['wallet'], queryFn: () => api<{ balance: number }>('/api/wallet/me') });
export const useCategories = () => useQuery({ queryKey: ['categories'], queryFn: () => api<CategoryNode[]>('/api/catalog/categories'), staleTime: 600_000 });
export const useTags = () => useQuery({ queryKey: ['tags'], queryFn: () => api<string[]>('/api/catalog/tags'), staleTime: 600_000 });
export const useForYou = () => useQuery({ queryKey: ['for-you'], queryFn: () => api<SearchResult>('/api/discovery/for-you?size=10') });
export const usePopular = () => useQuery({ queryKey: ['popular'], queryFn: () => api<SearchResult>('/api/discovery/search?sort=popular&size=10') });
export const useNewest = () => useQuery({ queryKey: ['newest'], queryFn: () => api<SearchResult>('/api/discovery/search?sort=new&size=10') });

export function useSearch(params: Record<string, string | undefined>) {
  const qs = Object.entries(params).filter(([, v]) => v).map(([k, v]) => `${k}=${encodeURIComponent(v!)}`).join('&');
  return useQuery({ queryKey: ['search', qs], queryFn: () => api<SearchResult>(`/api/discovery/search?size=30&${qs}`) });
}

export const useQuiz = (id: string) => useQuery({ queryKey: ['quiz', id], queryFn: () => api<QuizSummary>(`/api/catalog/quizzes/${id}`) });
export const useBoard = (quizId: string) => useQuery({ queryKey: ['board', quizId], queryFn: () => api<Board>(`/api/leaderboards/quizzes/${quizId}`) });
export const usePackages = () => useQuery({ queryKey: ['packages'], queryFn: () => api<CreditPackage[]>('/api/payments/packages') });
export const useTransactions = () => useQuery({ queryKey: ['transactions'], queryFn: () => api<Page<LedgerEntry>>('/api/wallet/me/transactions?size=50') });
export const useMyAttempts = () => useQuery({ queryKey: ['my-attempts'], queryFn: () => api<Page<AttemptSummary>>('/api/attempts/me?size=50') });
export const useMyPayments = () => useQuery({ queryKey: ['my-payments'], queryFn: () => api<Page<Payment>>('/api/payments/me') });
export const useMyRewards = () => useQuery({ queryKey: ['my-rewards'], queryFn: () => api<Reward[]>('/api/leaderboards/me/rewards') });
export const useNotifications = () => useQuery({ queryKey: ['notifications'], queryFn: () => api<{ items: AppNotification[]; unread: number }>('/api/notifications/me') });
export const useMyAttemptFor = (quizId: string) =>
  useQuery({ queryKey: ['my-attempt', quizId], queryFn: async () => (await api<AttemptSummary | undefined>(`/api/attempts/me/quizzes/${quizId}`)) ?? null });
export const useTopRated = () => useQuery({ queryKey: ['top-rated'], queryFn: () => api<SearchResult>('/api/discovery/search?sort=rating&size=10') });
export const useEngagement = () => useQuery({ queryKey: ['engagement'], queryFn: () => api<Engagement>('/api/engagement/me') });
export const useRatings = (quizId: string) => useQuery({ queryKey: ['ratings', quizId], queryFn: () => api<Ratings>(`/api/engagement/quizzes/${quizId}/ratings`) });
export const useMyReports = () => useQuery({ queryKey: ['my-reports'], queryFn: () => api<MyReport[]>('/api/engagement/me/reports') });
