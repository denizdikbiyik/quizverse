/** Pure mapping from domain events to user-facing notifications (unit tested in messages.spec.ts). */
export interface Envelope {
  eventId: string;
  eventType: string;
  aggregateId: string;
  source: string;
  occurredAt: string;
  payload: Record<string, any>;
}

export interface Outgoing {
  userId: string;
  inbox?: { type: string; title: string; body: string; data?: Record<string, unknown> };
  push?: { event: string; data: unknown };
  email?: { subject: string; text: string };
}

const BADGE_TR: Record<string, string> = {
  FIRST_QUIZ: 'İlk adım', QUIZ_3: 'Meraklı', QUIZ_5: 'Quiz kurdu', PERFECT: 'Kusursuz', SPEEDY: 'Şimşek',
  STREAK_3: '3 günlük seri', STREAK_7: '7 günlük seri', PODIUM: 'Kürsü', CHAMPION: 'Şampiyon',
  SUPPORTER: 'Destekçi', CRITIC: 'Eleştirmen', WATCHDOG: 'Gözcü',
};

const tl = (cents: number) => (cents / 100).toLocaleString('tr-TR', { style: 'currency', currency: 'TRY' });

export function toOutgoing(e: Envelope): Outgoing[] {
  const p = e.payload ?? {};
  switch (e.eventType) {
    case 'UserRegistered':
      return [{
        userId: p.userId,
        inbox: { type: 'welcome', title: 'QuizVerse\'e hoş geldin!', body: 'Başlangıç hediyesi olarak 3 kredi hesabına tanımlanıyor.' },
        email: { subject: 'QuizVerse\'e hoş geldin', text: `Merhaba ${p.displayName},\n\nHesabın oluşturuldu ve 3 hediye kredi tanımlandı. İyi eğlenceler!\n\nQuizVerse` },
      }];
    case 'CreditsChanged':
      return [{
        userId: p.userId,
        inbox: {
          type: 'credits',
          title: p.delta > 0 ? `+${p.delta} kredi` : `${p.delta} kredi`,
          body: `${p.description ?? ''} · Yeni bakiye: ${p.balance}`,
          data: { balance: p.balance },
        },
        push: { event: 'wallet:balance', data: { balance: p.balance, delta: p.delta } },
      }];
    case 'AttemptStarted':
      return [{ userId: p.userId, push: { event: 'attempt:started', data: { attemptId: p.attemptId, deadline: p.deadline } } }];
    case 'AttemptRejected':
      return [{
        userId: p.userId,
        inbox: { type: 'attempt', title: 'Quiz başlatılamadı', body: p.reason === 'INSUFFICIENT_CREDITS' ? 'Yeterli kredin yok. Kredi satın alarak devam edebilirsin.' : 'İşlem zaman aşımına uğradı, kredin düşülmedi.' },
        push: { event: 'attempt:rejected', data: { attemptId: p.attemptId, reason: p.reason } },
      }];
    case 'AttemptCompleted':
      return [{
        userId: p.userId,
        inbox: {
          type: 'attempt',
          title: `${p.quizTitle} tamamlandı`,
          body: `Puanın: ${p.score} / ${p.maxScore}${p.expired ? ' (süre doldu)' : ''}${p.pendingReview ? ' · Uzun cevapların değerlendirilecek' : ''}`,
          data: { attemptId: p.attemptId, quizId: p.quizId },
        },
        push: { event: 'attempt:completed', data: { attemptId: p.attemptId, score: p.score } },
      }];
    case 'AttemptRescored':
      return [{
        userId: p.userId,
        inbox: { type: 'attempt', title: 'Cevabın değerlendirildi', body: `${p.quizTitle}: yeni puanın ${p.score} / ${p.maxScore}`, data: { attemptId: p.attemptId } },
      }];
    case 'PaymentSucceeded':
      return [{
        userId: p.userId,
        inbox: { type: 'payment', title: 'Ödeme başarılı', body: `${p.packageName}: ${p.credits} kredi (${tl(p.amountCents)})` },
        email: { subject: 'QuizVerse ödeme makbuzu', text: `Ödemen alındı.\n\nPaket: ${p.packageName}\nKredi: ${p.credits}\nTutar: ${tl(p.amountCents)}\nİşlem no: ${p.paymentId}\n\nTeşekkürler!` },
      }];
    case 'PaymentFailed':
      return [{ userId: p.userId, inbox: { type: 'payment', title: 'Ödeme başarısız', body: `${p.packageName}: ${p.reason ?? 'işlem reddedildi'}` } }];
    case 'LeaderboardRewarded':
      return [{
        userId: p.userId,
        inbox: { type: 'reward', title: `Tebrikler! ${p.rank}. oldun`, body: `${p.quizTitle} sıralamasında ${p.credits} kredi kazandın.`, data: { quizId: p.quizId } },
        email: { subject: `QuizVerse: ${p.rank}. sıra ödülü`, text: `${p.quizTitle} sezon sıralamasında ${p.rank}. oldun ve ${p.credits} kredi kazandın!` },
      }];
    case 'BadgeEarned':
      return [{
        userId: p.userId,
        inbox: { type: 'badge', title: `Yeni rozet: ${BADGE_TR[p.badge] ?? p.badge}`, body: 'Profilindeki rozetler bölümünden görebilirsin.', data: { badge: p.badge } },
        push: { event: 'engagement:badge', data: { badge: p.badge } },
      }];
    case 'StreakUpdated':
      return [{ userId: p.userId, push: { event: 'engagement:streak', data: { streak: p.streak, longest: p.longest } } }];
    case 'QuestionReportResolved':
      return [{
        userId: p.userId,
        inbox: {
          type: 'report',
          title: p.status === 'RESOLVED' ? 'Bildirimin kabul edildi' : 'Bildirimin incelendi',
          body: `${p.quizTitle ?? 'Quiz'}${p.note ? ' · ' + p.note : ''}`,
          data: { status: p.status, quizId: p.quizId },
        },
      }];
    default:
      return [];
  }
}
