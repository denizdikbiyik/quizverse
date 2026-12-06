// Helpers for the black-box API tests. Plain Node 20+ (global fetch), no packages.
import { readFileSync } from 'node:fs';

/** Root .env (same passwords as docker compose); real environment variables win. */
function dotenv() {
  try {
    const out = {};
    for (const line of readFileSync(new URL('../../.env', import.meta.url), 'utf8').split('\n')) {
      const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/);
      if (m) out[m[1]] = m[2].replace(/^["']|["']$/g, '');
    }
    return out;
  } catch {
    return {};
  }
}
export const ENV = { ...dotenv(), ...process.env };

export const API = process.env.API_URL ?? 'http://localhost:8080';
export const KC = process.env.KC_URL ?? 'http://localhost:8180';
const REALM = 'quizverse';
const TEST_CLIENT = 'quizverse-tests';

export const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** Retries `fn` until it returns a truthy value (eventual consistency between services). */
export async function eventually(fn, { timeout = 30000, interval = 500, what = 'condition' } = {}) {
  const end = Date.now() + timeout;
  let last;
  while (Date.now() < end) {
    try {
      last = await fn();
      if (last) return last;
    } catch (e) {
      last = e;
    }
    await sleep(interval);
  }
  throw new Error(`timed out waiting for ${what} (last: ${last instanceof Error ? last.message : JSON.stringify(last)})`);
}

async function form(url, body) {
  const res = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams(body) });
  const json = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`${url} -> ${res.status} ${JSON.stringify(json)}`);
  return json;
}

/** Keycloak admin token (master realm, admin-cli). Used only to prepare test users. */
export async function adminToken() {
  const r = await form(`${KC}/realms/master/protocol/openid-connect/token`, {
    grant_type: 'password', client_id: 'admin-cli', username: ENV.KC_ADMIN_USER ?? 'admin', password: ENV.KC_ADMIN_PASSWORD ?? ENV.KEYCLOAK_ADMIN_PASSWORD ?? 'admin',
  });
  return r.access_token;
}

async function kcAdmin(token, method, path, body) {
  const res = await fetch(`${KC}/admin/realms/${REALM}${path}`, {
    method, headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined,
  });
  if (!res.ok && res.status !== 409) throw new Error(`KC ${method} ${path} -> ${res.status} ${await res.text()}`);
  return res;
}

/**
 * Creates (once) a public test client that allows the password grant. The apps themselves use the
 * authorization-code + PKCE flow; the password grant is enabled only for this automated-test client.
 */
export async function ensureTestClient(token) {
  const res = await kcAdmin(token, 'GET', `/clients?clientId=${TEST_CLIENT}`);
  if ((await res.json()).length > 0) return;
  await kcAdmin(token, 'POST', '/clients', {
    clientId: TEST_CLIENT, name: 'Automated API / performance tests', enabled: true, publicClient: true,
    standardFlowEnabled: false, directAccessGrantsEnabled: true,
    protocolMappers: [{
      name: 'quizverse-api-audience', protocol: 'openid-connect', protocolMapper: 'oidc-audience-mapper',
      config: { 'included.custom.audience': 'quizverse-api', 'access.token.claim': 'true', 'id.token.claim': 'false' },
    }],
  });
}

/** A brand-new user per run, so the tests never depend on earlier data (e.g. "quiz already taken"). */
export async function createUser(token, prefix) {
  const username = `${prefix}-${Date.now()}-${Math.floor(Math.random() * 1e4)}`;
  const password = 'Qa-Test-2026x';
  await kcAdmin(token, 'POST', '/users', {
    username, email: `${username}@test.quizverse.dev`, emailVerified: true, enabled: true, firstName: 'QA', lastName: prefix,
    credentials: [{ type: 'password', value: password, temporary: false }],
  });
  return { username, password };
}

export async function login(username, password) {
  const r = await form(`${KC}/realms/${REALM}/protocol/openid-connect/token`, {
    grant_type: 'password', client_id: TEST_CLIENT, username, password, scope: 'openid profile email',
  });
  return r.access_token;
}

/** Calls the API gateway; returns { status, body }. */
export async function api(token, method, path, body, headers = {}) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: { ...(token ? { Authorization: `Bearer ${token}` } : {}), ...(body ? { 'Content-Type': 'application/json' } : {}), ...headers },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json;
  try { json = text ? JSON.parse(text) : null; } catch { json = text; }
  return { status: res.status, body: json };
}

export const balanceOf = async (token) => (await api(token, 'GET', '/api/wallet/me')).body.balance;
