// QuizVerse performance test (k6, free & open source).
// Load profile: 1 -> 10 -> 50 virtual users (PROFILE=smoke: 5 users for 20 s, used in CI), each one a real (freshly created) user browsing the app.
//   make test-perf          (runs k6 in Docker inside the compose network, nothing to install)
// Thresholds = the performance requirements of the report (NFR-P1, NFR-P2).
import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Trend } from 'k6/metrics';
import { textSummary } from 'https://jslib.k6.io/k6-summary/0.0.2/index.js';

const API = __ENV.API_URL || 'http://localhost:8080';
const KC = __ENV.KC_URL || 'http://localhost:8180';
const USERS = Number(__ENV.USERS || 20);

const tSearch = new Trend('t_search', true);
const tQuiz = new Trend('t_quiz_detail', true);
const tBoard = new Trend('t_leaderboard', true);
const tWallet = new Trend('t_wallet', true);
const tStart = new Trend('t_start_attempt', true);

export const options = {
  scenarios: {
    browse: {
      executor: 'ramping-vus',
      startVUs: 1,
      stages: __ENV.PROFILE === 'smoke' ? [{ duration: '20s', target: 5 }] : [
        { duration: '30s', target: 1 },   // baseline: a single user
        { duration: '30s', target: 10 },
        { duration: '1m', target: 10 },   // normal load
        { duration: '30s', target: 50 },
        { duration: '1m', target: 50 },   // peak load
        { duration: '20s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],                 // NFR-P2: < 1 % errors
    'http_req_duration{kind:read}': ['p(95)<500'],  // NFR-P1: reads p95 < 500 ms
    t_start_attempt: ['p(95)<1000'],                // writes p95 < 1 s
  },
};

function form(url, body) {
  return http.post(url, body, { headers: { 'Content-Type': 'application/x-www-form-urlencoded' } });
}

// setup(): prepares a test client and USERS fresh users (not measured)
export function setup() {
  const adm = form(`${KC}/realms/master/protocol/openid-connect/token`, {
    grant_type: 'password', client_id: 'admin-cli', username: 'admin', password: __ENV.KC_ADMIN_PASSWORD || 'admin',
  }).json('access_token');
  if (!adm) throw new Error('Keycloak admin login failed: KC_ADMIN_PASSWORD must match KEYCLOAK_ADMIN_PASSWORD in .env');
  const h = { headers: { Authorization: `Bearer ${adm}`, 'Content-Type': 'application/json' } };
  const base = `${KC}/admin/realms/quizverse`;
  if (http.get(`${base}/clients?clientId=quizverse-tests`, h).json().length === 0) {
    http.post(`${base}/clients`, JSON.stringify({
      clientId: 'quizverse-tests', publicClient: true, standardFlowEnabled: false, directAccessGrantsEnabled: true,
      protocolMappers: [{ name: 'quizverse-api-audience', protocol: 'openid-connect', protocolMapper: 'oidc-audience-mapper',
        config: { 'included.custom.audience': 'quizverse-api', 'access.token.claim': 'true', 'id.token.claim': 'false' } }],
    }), h);
  }
  const run = Date.now();
  const tokens = [];
  for (let i = 0; i < USERS; i++) {
    const username = `perf-${run}-${i}`;
    http.post(`${base}/users`, JSON.stringify({
      username, email: `${username}@test.quizverse.dev`, emailVerified: true, enabled: true, firstName: 'Perf', lastName: String(i),
      credentials: [{ type: 'password', value: 'Qa-Test-2026x', temporary: false }],
    }), h);
    const token = form(`${KC}/realms/quizverse/protocol/openid-connect/token`, {
      grant_type: 'password', client_id: 'quizverse-tests', username, password: 'Qa-Test-2026x',
    }).json('access_token');
    if (!token) throw new Error(`login failed for ${username}`);
    http.get(`${API}/api/users/me`, { headers: { Authorization: `Bearer ${token}` } }); // JIT profile + welcome credits
    tokens.push(token);
  }
  return { tokens };
}

const QUIZZES = ['q-turkiye-cografya', 'q-tarih', 'q-fizik', 'q-uzay', 'q-futbol', 'q-edebiyat'];

export default function (data) {
  const token = data.tokens[(__VU - 1) % data.tokens.length];
  const read = { headers: { Authorization: `Bearer ${token}` }, tags: { kind: 'read' } };
  const quiz = QUIZZES[Math.floor(Math.random() * QUIZZES.length)];

  group('browse', () => {
    const s = http.get(`${API}/api/discovery/search?sort=popular&size=10`, read);
    tSearch.add(s.timings.duration);
    check(s, { 'search 200': (r) => r.status === 200 });

    const q = http.get(`${API}/api/catalog/quizzes/${quiz}`, read);
    tQuiz.add(q.timings.duration);
    check(q, { 'quiz 200': (r) => r.status === 200 });

    const b = http.get(`${API}/api/leaderboards/quizzes/${quiz}`, read);
    tBoard.add(b.timings.duration);
    check(b, { 'leaderboard 200': (r) => r.status === 200 });

    const w = http.get(`${API}/api/wallet/me`, read);
    tWallet.add(w.timings.duration);
    check(w, { 'wallet 200': (r) => r.status === 200 });
  });

  // ~10 % of iterations start a quiz (write path: saga + Kafka). 202 = new/resumed, 409 = already taken.
  if (Math.random() < 0.1) {
    const r = http.post(`${API}/api/attempts`, JSON.stringify({ quizId: quiz }), {
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, tags: { kind: 'write' },
      responseCallback: http.expectedStatuses(202, 409),
    });
    tStart.add(r.timings.duration);
    check(r, { 'start 202/409': (x) => x.status === 202 || x.status === 409 });
  }
  sleep(1);
}

export function handleSummary(data) {
  return {
    stdout: textSummary(data, { indent: ' ', enableColors: true }),
    [`${__ENV.OUT_DIR || '.'}/perf-summary.json`]: JSON.stringify(data, null, 2),
  };
}
