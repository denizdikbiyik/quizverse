// Black-box API / system tests against the running stack (docker compose or Kubernetes).
//   make up            # start the system
//   make test-api      # = node --test tests/api/
// Each run creates fresh users, so it can be repeated any number of times.
import { before, describe, test } from 'node:test';
import assert from 'node:assert/strict';
import { ENV, KC, adminToken, api, balanceOf, createUser, ensureTestClient, eventually, login } from './lib.mjs';

const QUIZ = 'q-fizik';            // 1 credit, 6 questions (seed data)
const EXPENSIVE_A = 'q-java';       // 2 credits
const EXPENSIVE_B = 'q-mikroservis';// 2 credits
const SECRET_FIELDS = ['correctOptionIds', 'correctBoolean', 'acceptedAnswers', 'numericAnswer', 'sliderAnswer'];
const nextYear = new Date().getFullYear() + 2;

let alice, bob, carol, admin, aliceId, attemptId, kc, dave;

before(async () => {
  kc = await adminToken();
  await ensureTestClient(kc);
  const a = await createUser(kc, 'qa-alice');
  const b = await createUser(kc, 'qa-bob');
  const c = await createUser(kc, 'qa-carol');
  dave = await createUser(kc, 'qa-dave');
  alice = await login(a.username, a.password);
  bob = await login(b.username, b.password);
  carol = await login(c.username, c.password);
  admin = await login('admin', ENV.QV_ADMIN_PASSWORD ?? 'Admin123!');
});

describe('TS-01 Security (authentication / authorization)', () => {
  test('no token -> 401', async () => {
    assert.equal((await api(null, 'GET', '/api/wallet/me')).status, 401);
  });
  test('forged token -> 401', async () => {
    assert.equal((await api('eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.bad', 'GET', '/api/wallet/me')).status, 401);
  });
  test('ordinary user on an admin endpoint -> 403', async () => {
    assert.equal((await api(alice, 'GET', '/api/wallet/admin/stats')).status, 403);
  });
  test('admin on the same endpoint -> 200', async () => {
    assert.equal((await api(admin, 'GET', '/api/wallet/admin/stats')).status, 200);
  });
});

describe('TS-02 Registration and welcome credits', () => {
  test('first call creates the profile (just-in-time) — not onboarded yet', async () => {
    const r = await api(alice, 'GET', '/api/users/me');
    assert.equal(r.status, 200);
    assert.equal(r.body.onboarded, false);
    aliceId = r.body.id;
    await api(bob, 'GET', '/api/users/me');
  });
  test('UserRegistered event -> wallet gets 3 welcome credits (choreography)', async () => {
    await eventually(async () => (await balanceOf(alice)) === 3, { what: 'alice balance 3' });
    await eventually(async () => (await balanceOf(bob)) === 3, { what: 'bob balance 3' });
  });
});

describe('TS-03 Input validation (boundary values at the API)', () => {
  test('16 interests -> 400, 15 -> 200', async () => {
    const tags = (n) => Array.from({ length: n }, (_, i) => `etiket${i + 1}`);
    assert.equal((await api(alice, 'PUT', '/api/users/me/interests', { interests: tags(16) })).status, 400);
    const ok = await api(alice, 'PUT', '/api/users/me/interests', { interests: tags(15) });
    assert.equal(ok.status, 200);
    assert.equal(ok.body.onboarded, true);
  });
  test('display name of 1 character -> 400 (min 2)', async () => {
    assert.equal((await api(alice, 'PUT', '/api/users/me', { displayName: 'A' })).status, 400);
  });
  test('unknown quiz -> 404', async () => {
    assert.equal((await api(alice, 'POST', '/api/attempts', { quizId: 'no-such-quiz' })).status, 404);
  });
});

describe('TS-04 Catalog never leaks the answer key', () => {
  test('public quiz detail has no secret fields', async () => {
    const r = await api(alice, 'GET', `/api/catalog/quizzes/${QUIZ}`);
    assert.equal(r.status, 200);
    const text = JSON.stringify(r.body);
    for (const f of SECRET_FIELDS) assert.ok(!text.includes(f), `${f} leaked`);
  });
  test('search finds published quizzes', async () => {
    const r = await api(alice, 'GET', '/api/discovery/search?sort=popular&size=10');
    assert.equal(r.status, 200);
    assert.ok(r.body.total >= 1);
  });
});

describe('TS-05 StartAttempt saga — happy path', () => {
  test('start -> 202 PENDING, then ACTIVE once credits are debited', async () => {
    const r = await api(alice, 'POST', '/api/attempts', { quizId: QUIZ });
    assert.equal(r.status, 202);
    attemptId = r.body.id;
    const view = await eventually(async () => {
      const v = await api(alice, 'GET', `/api/attempts/${attemptId}`);
      return v.body.attempt.status === 'ACTIVE' && v.body;
    }, { what: 'attempt ACTIVE' });
    assert.equal(view.questions.length, 6);
    assert.ok(view.remainingSeconds > 0 && view.remainingSeconds <= view.durationSeconds);
  });
  test('wallet was debited by the quiz price (3 -> 2)', async () => {
    await eventually(async () => (await balanceOf(alice)) === 2, { what: 'balance 2' });
  });
  test('active attempt shows sanitized questions only', async () => {
    const text = JSON.stringify((await api(alice, 'GET', `/api/attempts/${attemptId}`)).body.questions);
    for (const f of SECRET_FIELDS) assert.ok(!text.includes(f), `${f} leaked`);
  });
  test('starting again while active resumes the same attempt (semantic lock)', async () => {
    const again = await api(alice, 'POST', '/api/attempts', { quizId: QUIZ });
    assert.equal(again.body.id, attemptId);
  });
  test('another user cannot read the attempt (404, existence not revealed)', async () => {
    assert.equal((await api(bob, 'GET', `/api/attempts/${attemptId}`)).status, 404);
  });
});

describe('TS-06 Answer, submit, grade', () => {
  test('auto-save an answer', async () => {
    const r = await api(alice, 'PUT', `/api/attempts/${attemptId}/answers/f5`, { answer: { value: false } });
    assert.equal(r.status, 200);
    assert.equal(r.body.saved, true);
  });
  test('unknown question -> 400 UNKNOWN_QUESTION', async () => {
    const r = await api(alice, 'PUT', `/api/attempts/${attemptId}/answers/nope`, { answer: { value: true } });
    assert.equal(r.status, 400);
    assert.equal(r.body.code, 'UNKNOWN_QUESTION');
  });
  test('submit -> SUBMITTED with a score between 0 and the maximum', async () => {
    const r = await api(alice, 'POST', `/api/attempts/${attemptId}/submit`);
    assert.equal(r.status, 200);
    const a = r.body.attempt;
    assert.equal(a.status, 'SUBMITTED');
    assert.ok(a.score >= 0 && a.score <= a.maxScore);
    assert.equal(a.firstAttempt, true);
  });
  test('answers after submit -> 409 NOT_ACTIVE', async () => {
    const r = await api(alice, 'PUT', `/api/attempts/${attemptId}/answers/f5`, { answer: { value: true } });
    assert.equal(r.status, 409);
  });
  test('business rule: the same quiz cannot be taken twice -> 409 ALREADY_TAKEN', async () => {
    const r = await api(alice, 'POST', '/api/attempts', { quizId: QUIZ });
    assert.equal(r.status, 409);
    assert.equal(r.body.code, 'ALREADY_TAKEN');
  });
  test('leaderboard lists the user (AttemptCompleted -> leaderboard-service)', async () => {
    await eventually(async () => {
      const b = (await api(alice, 'GET', `/api/leaderboards/quizzes/${QUIZ}`)).body;
      return b.top.some((e) => e.userId === aliceId) || b.me?.userId === aliceId;
    }, { what: 'leaderboard entry' });
  });
});

describe('TS-07 Engagement: streak, badges, rating, report', () => {
  test('first completed quiz -> streak 1 and FIRST_QUIZ badge', async () => {
    const e = await eventually(async () => {
      const b = (await api(alice, 'GET', '/api/engagement/me')).body;
      return b.streak === 1 && b.badges.find((x) => x.code === 'FIRST_QUIZ')?.earned && b;
    }, { what: 'streak + badge' });
    assert.equal(e.completedCount, 1);
  });
  test('rating a quiz that was not completed -> 403 NOT_COMPLETED', async () => {
    const r = await api(alice, 'PUT', '/api/engagement/quizzes/q-tarih/rating', { stars: 4 });
    assert.equal(r.status, 403);
    assert.equal(r.body.code, 'NOT_COMPLETED');
  });
  test('stars outside 1..5 -> 400', async () => {
    assert.equal((await api(alice, 'PUT', `/api/engagement/quizzes/${QUIZ}/rating`, { stars: 6 })).status, 400);
    assert.equal((await api(alice, 'PUT', `/api/engagement/quizzes/${QUIZ}/rating`, { stars: 0 })).status, 400);
  });
  test('rating the completed quiz -> 200 and it shows in the summary', async () => {
    const r = await api(alice, 'PUT', `/api/engagement/quizzes/${QUIZ}/rating`, { stars: 5, comment: 'Otomatik test' });
    assert.equal(r.status, 200);
    const s = (await api(alice, 'GET', `/api/engagement/quizzes/${QUIZ}/ratings`)).body;
    assert.ok(s.count >= 1);
    assert.equal(s.mine.stars, 5);
  });
  test('report a question -> 201; the same question again -> 409 ALREADY_REPORTED', async () => {
    const body = { quizId: QUIZ, quizTitle: 'Fizik', questionId: 'f5', reason: 'UNCLEAR', comment: 'test' };
    assert.equal((await api(alice, 'POST', '/api/engagement/reports', body)).status, 201);
    const dup = await api(alice, 'POST', '/api/engagement/reports', body);
    assert.equal(dup.status, 409);
    assert.equal(dup.body.code, 'ALREADY_REPORTED');
  });
});

describe('TS-08 Payments', () => {
  let pkg;
  test('packages are listed', async () => {
    const r = await api(alice, 'GET', '/api/payments/packages');
    assert.equal(r.status, 200);
    pkg = r.body[0];
    assert.ok(pkg.priceCents > 0);
  });
  test('checkout is idempotent: the same Idempotency-Key returns the same payment', async () => {
    const key = `qa-${Date.now()}-idem`;
    const a = await api(alice, 'POST', '/api/payments/checkout', { packageId: pkg.id }, { 'Idempotency-Key': key });
    const b = await api(alice, 'POST', '/api/payments/checkout', { packageId: pkg.id }, { 'Idempotency-Key': key });
    assert.equal(a.status, 200);
    assert.equal(a.body.id, b.body.id);
  });
  test('declined card -> FAILED, balance unchanged', async () => {
    const before = await balanceOf(alice);
    const c = await api(alice, 'POST', '/api/payments/checkout', { packageId: pkg.id }, { 'Idempotency-Key': `qa-${Date.now()}-dec` });
    const r = await api(alice, 'POST', `/api/payments/${c.body.id}/pay`, { cardNumber: '4000 0000 0000 0002', expMonth: 12, expYear: nextYear, cvc: '123', holder: 'QA' });
    assert.equal(r.body.status, 'FAILED');
    assert.equal(r.body.failureReason, 'CARD_DECLINED');
    await new Promise((res) => setTimeout(res, 1500));
    assert.equal(await balanceOf(alice), before);
  });
  test('successful card -> SUCCEEDED and credits arrive (PaymentSucceeded -> wallet)', async () => {
    const before = await balanceOf(alice);
    const c = await api(alice, 'POST', '/api/payments/checkout', { packageId: pkg.id }, { 'Idempotency-Key': `qa-${Date.now()}-ok` });
    const r = await api(alice, 'POST', `/api/payments/${c.body.id}/pay`, { cardNumber: '4242 4242 4242 4242', expMonth: 12, expYear: nextYear, cvc: '123', holder: 'QA' });
    assert.equal(r.body.status, 'SUCCEEDED');
    assert.equal(r.body.cardLast4, '4242');
    await eventually(async () => (await balanceOf(alice)) === before + r.body.credits, { what: 'credits added' });
  });
  test('invalid card number format -> 400 (validated at the API)', async () => {
    const c = await api(alice, 'POST', '/api/payments/checkout', { packageId: pkg.id }, { 'Idempotency-Key': `qa-${Date.now()}-bad` });
    const r = await api(alice, 'POST', `/api/payments/${c.body.id}/pay`, { cardNumber: 'abcd', expMonth: 12, expYear: nextYear, cvc: '123', holder: 'QA' });
    assert.equal(r.status, 400);
  });
});

describe('TS-09 StartAttempt saga — compensation path (not enough credits)', () => {
  test('bob: 3 credits, a 2-credit quiz starts and leaves 1 credit', async () => {
    const r = await api(bob, 'POST', '/api/attempts', { quizId: EXPENSIVE_A });
    await eventually(async () => (await api(bob, 'GET', `/api/attempts/${r.body.id}`)).body.attempt.status === 'ACTIVE', { what: 'bob ACTIVE' });
    await eventually(async () => (await balanceOf(bob)) === 1, { what: 'bob balance 1' });
  });
  test('second 2-credit quiz -> REJECTED with INSUFFICIENT_CREDITS, balance stays 1', async () => {
    const r = await api(bob, 'POST', '/api/attempts', { quizId: EXPENSIVE_B });
    assert.equal(r.status, 202);
    const a = await eventually(async () => {
      const v = (await api(bob, 'GET', `/api/attempts/${r.body.id}`)).body.attempt;
      return v.status === 'REJECTED' && v;
    }, { what: 'bob REJECTED' });
    assert.equal(a.rejectionReason, 'INSUFFICIENT_CREDITS');
    assert.equal(await balanceOf(bob), 1);
  });
});

describe('TS-10 Security: token integrity, password policy, brute force, rate limit, injection', () => {
  test('a real token with a tampered signature -> 401', async () => {
    const tampered = carol.slice(0, -4) + (carol.endsWith('AAAA') ? 'BBBB' : 'AAAA');
    assert.equal((await api(tampered, 'GET', '/api/wallet/me')).status, 401);
    assert.equal((await api(carol, 'GET', '/api/wallet/me')).status, 200);
  });
  test('password policy: a weak password is rejected by Keycloak', async () => {
    const res = await fetch(`${KC}/admin/realms/quizverse/users`, {
      method: 'POST', headers: { Authorization: `Bearer ${kc}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: `qa-weak-${Date.now()}`, email: `weak${Date.now()}@test.quizverse.dev`, firstName: 'QA', lastName: 'Weak',
        enabled: true, credentials: [{ type: 'password', value: 'abc', temporary: false }] }),
    });
    assert.equal(res.status, 400, 'weak password must be refused (min 8, upper, lower, digit)');
  });
  test('brute force protection: after 5 wrong passwords the correct one is refused too', async () => {
    for (let i = 0; i < 5; i++) await assert.rejects(login(dave.username, 'Wrong-Pass-1'));
    await assert.rejects(login(dave.username, dave.password), /invalid_grant|disabled|locked/i);
  });
  test('rate limit: a burst of 60 parallel requests from one user gets HTTP 429 for some of them', async () => {
    const codes = await Promise.all(Array.from({ length: 60 }, () => api(carol, 'GET', '/api/wallet/me').then((r) => r.status)));
    assert.ok(codes.includes(429), `expected some 429, got ${[...new Set(codes)]}`);
    assert.ok(codes.includes(200), 'requests within the limit still succeed');
  });
  test('injection string in search is treated as text (no server error)', async () => {
    await new Promise((r) => setTimeout(r, 2500)); // let the rate-limit bucket refill
    const r = await api(carol, 'GET', `/api/discovery/search?q=${encodeURIComponent("' OR 1=1 -- <script>alert(1)</script>")}`);
    assert.equal(r.status, 200);
    assert.ok(Array.isArray(r.body.items));
  });
});
