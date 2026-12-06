import { readFileSync } from 'fs';
import { join } from 'path';
import { toOutgoing } from './messages';

/**
 * Event -> notification mapping (black box). One row per event type and its variants; the badge test is a
 * contract test against the engagement-service badge catalog.
 */
const base = { eventId: 'e1', aggregateId: 'a', source: 'test', occurredAt: '2026-12-06T10:00:00Z' };
const ev = (eventType: string, payload: Record<string, unknown>) => toOutgoing({ ...base, eventType, payload });

describe('event -> notification mapping', () => {
  it('UserRegistered: welcome inbox item and a welcome e-mail with the name', () => {
    const [o] = ev('UserRegistered', { userId: 'u1', displayName: 'Deniz' });
    expect(o.inbox?.type).toBe('welcome');
    expect(o.email?.text).toContain('Merhaba Deniz');
    expect(o.push).toBeUndefined();
  });

  it.each([
    [3, '+3 kredi'],
    [-2, '-2 kredi'],
  ])('CreditsChanged delta %p -> title "%s"', (delta, title) => {
    const [o] = ev('CreditsChanged', { userId: 'u1', delta, balance: 5, description: 'Test' });
    expect(o.inbox?.title).toBe(title);
    expect(o.inbox?.body).toContain('Yeni bakiye: 5');
  });

  it('AttemptStarted: realtime push only (no inbox noise)', () => {
    const [o] = ev('AttemptStarted', { userId: 'u1', attemptId: 'at1', deadline: 'x' });
    expect(o.push?.event).toBe('attempt:started');
    expect(o.inbox).toBeUndefined();
  });

  it.each([
    ['INSUFFICIENT_CREDITS', 'Yeterli kredin yok'],
    ['TIMEOUT', 'kredin düşülmedi'],
  ])('AttemptRejected reason %s -> message contains "%s"', (reason, text) => {
    const [o] = ev('AttemptRejected', { userId: 'u1', attemptId: 'at1', reason });
    expect(o.inbox?.body).toContain(text);
    expect(o.push?.data).toEqual({ attemptId: 'at1', reason });
  });

  // decision table: expired x pendingReview -> suffixes in the body
  it.each([
    [false, false, '30 / 40', ['süre doldu', 'değerlendirilecek']],
    [true, false, '30 / 40 (süre doldu)', ['değerlendirilecek']],
    [false, true, '30 / 40 · Uzun cevapların değerlendirilecek', ['süre doldu']],
  ])('AttemptCompleted expired=%p pending=%p', (expired, pendingReview, expected, absent) => {
    const [o] = ev('AttemptCompleted', { userId: 'u1', attemptId: 'at1', quizId: 'q1', quizTitle: 'Fizik', score: 30, maxScore: 40, expired, pendingReview });
    expect(o.inbox?.title).toBe('Fizik tamamlandı');
    expect(o.inbox?.body).toContain(expected);
    for (const a of absent as string[]) expect(o.inbox?.body).not.toContain(a);
  });

  it('PaymentSucceeded: receipt e-mail with the amount in Turkish lira', () => {
    const [o] = ev('PaymentSucceeded', { userId: 'u1', paymentId: 'p1', packageName: '10 Kredi', credits: 12, amountCents: 4999 });
    expect(o.email?.subject).toBe('QuizVerse ödeme makbuzu');
    expect(o.email?.text).toContain('49,99');
    expect(o.email?.text).toContain('İşlem no: p1');
  });

  it('PaymentFailed without a reason uses a default text', () => {
    const [o] = ev('PaymentFailed', { userId: 'u1', packageName: '10 Kredi' });
    expect(o.inbox?.body).toBe('10 Kredi: işlem reddedildi');
  });

  it.each([
    ['RESOLVED', 'Bildirimin kabul edildi'],
    ['REJECTED', 'Bildirimin incelendi'],
  ])('QuestionReportResolved %s -> "%s"', (status, title) => {
    const [o] = ev('QuestionReportResolved', { userId: 'u1', status, quizTitle: 'Fizik', note: 'Teşekkürler' });
    expect(o.inbox?.title).toBe(title);
    expect(o.inbox?.body).toBe('Fizik · Teşekkürler');
  });

  it('an unknown badge code is shown as the code (no crash)', () => {
    const [o] = ev('BadgeEarned', { userId: 'u1', badge: 'NEW_BADGE' });
    expect(o.inbox?.title).toBe('Yeni rozet: NEW_BADGE');
  });

  it('contract: every badge defined in engagement-service has a Turkish name', () => {
    const rules = readFileSync(join(__dirname, '../../engagement-service/src/main/java/com/quizverse/engagement/domain/Rules.java'), 'utf8');
    const badges = rules.match(/enum Badge\s*\{([^}]*)\}/)![1].split(',').map((s) => s.trim()).filter(Boolean);
    expect(badges).toHaveLength(12);
    for (const b of badges) {
      const [o] = ev('BadgeEarned', { userId: 'u1', badge: b });
      expect(o.inbox?.title).not.toBe(`Yeni rozet: ${b}`);
    }
  });
});
