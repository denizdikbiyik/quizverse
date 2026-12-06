export type QuestionType =
  | 'SINGLE_CHOICE' | 'MULTIPLE_CHOICE' | 'TRUE_FALSE' | 'SHORT_TEXT' | 'ESSAY' | 'FILL_BLANKS' | 'NUMERIC'
  | 'SLIDER' | 'MATCHING' | 'ORDERING' | 'CATEGORIZE' | 'IMAGE_CHOICE' | 'HOTSPOT';

export interface Option { id: string; text: string; imageUrl?: string }
export interface Item { id: string; text: string; bucketId?: string; token?: string }

export interface Question {
  id: string;
  type: QuestionType;
  prompt: string;
  media?: { type: 'IMAGE' | 'AUDIO' | 'VIDEO'; url: string };
  codeSnippet?: string;
  codeLanguage?: string;
  points: number;
  negativePoints?: number;
  hint?: string;
  explanation?: string;
  options?: Option[];
  blanks?: { id: string; acceptedAnswers?: string[] }[];
  sliderMin?: number;
  sliderMax?: number;
  sliderStep?: number;
  items?: Item[];
  buckets?: { id: string; name: string }[];
  lefts?: { id: string; text: string }[];
  rights?: { id: string; text: string }[];
  // answer key (only present in results)
  correctOptionIds?: string[];
  correctBoolean?: boolean;
  acceptedAnswers?: string[];
  numericAnswer?: number;
  tolerance?: number;
  sliderAnswer?: number;
  pairs?: { id: string; left: string; right: string; token?: string }[];
  hotspot?: { x: number; y: number; width: number; height: number };
}

export type Answer = Record<string, any>;

export interface QuizSummary {
  id: string;
  title: string;
  description?: string;
  categoryId: string;
  categoryName?: string;
  subcategoryId?: string;
  subcategoryName?: string;
  tags: string[];
  difficulty: 'EASY' | 'MEDIUM' | 'HARD';
  durationSeconds: number;
  creditCost: number;
  coverImageUrl?: string;
  questionCount: number;
  maxScore: number;
  questionTypes?: string[];
  popularity?: number;
  ratingAvg?: number;
  ratingCount?: number;
}

export interface CategoryNode { id: string; name: string; icon?: string; children: CategoryNode[] }

export interface AttemptSummary {
  id: string;
  quizId: string;
  quizTitle: string;
  status: 'PENDING' | 'ACTIVE' | 'SUBMITTED' | 'EXPIRED' | 'REJECTED' | 'CANCELLED';
  rejectionReason?: string;
  createdAt: string;
  startedAt?: string;
  deadline?: string;
  submittedAt?: string;
  score?: number;
  maxScore: number;
  correctCount?: number;
  timeTakenSeconds?: number;
  firstAttempt?: boolean;
  pendingReview: boolean;
  creditCost: number;
}

export interface QuestionScore { earned: number; max: number; correct: boolean; manual: boolean; reviewed?: boolean }

export interface AttemptView {
  attempt: AttemptSummary;
  serverTime: string;
  remainingSeconds: number;
  durationSeconds: number;
  questions?: Question[];
  answers: Record<string, Answer>;
  results?: { question: Question; yourAnswer?: Answer; score?: QuestionScore }[];
}

export interface Page<T> { content: T[]; totalElements: number; totalPages: number; number: number }

export interface UserProfile {
  id: string; email?: string; displayName: string; interests: string[]; onboarded: boolean; createdAt: string;
}

export interface CreditPackage { id: string; name: string; credits: number; bonusCredits: number; priceCents: number; currency: string }

export interface LedgerEntry { id: string; delta: number; type: string; description: string; balanceAfter: number; createdAt: string }

export interface Payment {
  id: string; packageName: string; credits: number; amountCents: number; currency: string; status: string;
  cardLast4?: string; failureReason?: string; createdAt: string;
}

export interface LeaderboardEntry { rank: number; userId: string; displayName: string; score: number; maxScore: number; timeTakenSeconds: number }
export interface Board { seasonId: number; seasonLabel: string; quizId: string; top: LeaderboardEntry[]; me?: LeaderboardEntry; participants: number }

export interface Reward { id: string; season_label: string; quiz_id: string; quiz_title: string; rank: number; credits: number; created_at: string }

export interface AppNotification { _id: string; type: string; title: string; body: string; read: boolean; createdAt: string; data?: Record<string, any> }

export interface BadgeState { code: string; earned: boolean; earnedAt?: string }
export interface Engagement {
  streak: number; longestStreak: number; completedCount: number; perfectCount: number; activeToday: boolean; badges: BadgeState[];
}
export interface Ratings {
  quizId: string; average: number; count: number; canRate: boolean;
  mine?: { stars: number; comment?: string } | null;
  recent: { display_name?: string; stars: number; comment?: string; updated_at: string }[];
}
export interface MyReport { id: string; quiz_title?: string; question_id: string; reason: string; status: string; admin_note?: string; created_at: string }
