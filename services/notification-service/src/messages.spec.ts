import { toOutgoing } from './messages';

const base = { eventId: 'e1', aggregateId: 'a', source: 'test', occurredAt: new Date().toISOString() };

describe('toOutgoing', () => {
  it('pushes the new balance on CreditsChanged', () => {
    const out = toOutgoing({ ...base, eventType: 'CreditsChanged', payload: { userId: 'u1', delta: 3, balance: 3, description: 'Hoş geldin bonusu' } });
    expect(out).toHaveLength(1);
    expect(out[0].push).toEqual({ event: 'wallet:balance', data: { balance: 3, delta: 3 } });
    expect(out[0].inbox?.title).toBe('+3 kredi');
  });

  it('sends a reward e-mail for LeaderboardRewarded', () => {
    const out = toOutgoing({ ...base, eventType: 'LeaderboardRewarded', payload: { userId: 'u1', rank: 1, credits: 3, quizTitle: 'Fizik' } });
    expect(out[0].email?.subject).toContain('1. sıra');
  });

  it('announces badges and pushes streak updates', () => {
    const badge = toOutgoing({ ...base, eventType: 'BadgeEarned', payload: { userId: 'u1', badge: 'PERFECT' } });
    expect(badge[0].inbox?.title).toContain('Kusursuz');
    const streak = toOutgoing({ ...base, eventType: 'StreakUpdated', payload: { userId: 'u1', streak: 3, longest: 3 } });
    expect(streak[0].push?.event).toBe('engagement:streak');
    expect(streak[0].inbox).toBeUndefined();
  });

  it('ignores unknown events', () => {
    expect(toOutgoing({ ...base, eventType: 'Whatever', payload: {} })).toEqual([]);
  });
});
