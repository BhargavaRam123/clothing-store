// A stand-in for Google's sign-in, for tests and local development only. It speaks the same protocol
// (OpenID Connect with PKCE), but lets you sign in as anybody.
import { createHash, generateKeyPairSync, randomBytes, sign } from 'node:crypto';
import { createServer } from 'node:http';

const { CLIENT_ID, CLIENT_SECRET, ISSUER = 'https://accounts.google.com', PORT = '9092' } = process.env;
const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
const codes = new Map();

const base64url = (value) => Buffer.from(value).toString('base64url');
const escapeHtml = (text) => text.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

function idToken(claims) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: 'RS256', kid: 'stand-in', typ: 'JWT' }));
  const body = base64url(JSON.stringify({ iss: ISSUER, aud: CLIENT_ID, iat: now, exp: now + 3600, ...claims }));
  const signature = sign('sha256', Buffer.from(`${header}.${body}`), privateKey).toString('base64url');
  return `${header}.${body}.${signature}`;
}

/** Google's "choose an account" page. */
function chooserPage(query) {
  const hidden = ['redirect_uri', 'state', 'nonce', 'code_challenge', 'client_id']
    .map((name) => `<input type="hidden" name="${name}" value="${escapeHtml(query.get(name) ?? '')}">`)
    .join('');
  return `<!doctype html><title>Pretend Google</title>
<style>body{font:1rem sans-serif;max-width:24rem;margin:4rem auto}input{display:block;width:100%;margin:.25rem 0 1rem;padding:.5rem;box-sizing:border-box}button{padding:.5rem 1rem}</style>
<h1>Pretend Google</h1><p>Sign in as anybody. This is only for testing.</p>
<form action="/choose">${hidden}
<label>Name <input name="name" value="Asha Rao"></label>
<label>Email <input name="email" type="email" value="asha@gmail.com"></label>
<button>Continue</button> <button name="error" value="access_denied">Cancel</button></form>`;
}

/** The person has chosen, so go back to the shop with a code it can use once. */
function choose(query) {
  const target = new URL(query.get('redirect_uri'));
  target.searchParams.set('state', query.get('state'));
  if (query.get('error')) {
    target.searchParams.set('error', query.get('error'));
    return target.toString();
  }
  const code = randomBytes(16).toString('hex');
  const email = query.get('email');
  codes.set(code, {
    redirectUri: query.get('redirect_uri'),
    challenge: query.get('code_challenge'),
    claims: {
      sub: query.get('sub') ?? createHash('sha256').update(email).digest('hex').slice(0, 21),
      nonce: query.get('nonce'),
      name: query.get('name') ?? undefined,
      email,
      email_verified: query.get('email_verified') !== 'false',
      hd: query.get('hd') ?? undefined,
    },
  });
  target.searchParams.set('code', code);
  return target.toString();
}

function exchange(request, form) {
  const expected = `Basic ${Buffer.from(`${CLIENT_ID}:${CLIENT_SECRET}`).toString('base64')}`;
  const saved = codes.get(form.get('code'));
  codes.delete(form.get('code')); // A code works only once.
  const challenge = createHash('sha256').update(form.get('code_verifier') ?? '').digest('base64url');
  const valid =
    request.headers.authorization === expected &&
    saved?.redirectUri === form.get('redirect_uri') &&
    saved.challenge === challenge;
  return valid
    ? { access_token: 'unused', token_type: 'Bearer', expires_in: 3600, id_token: idToken(saved.claims) }
    : null;
}

createServer(async (request, response) => {
  const url = new URL(request.url, 'http://localhost');
  const json = (status, body) => {
    response.writeHead(status, { 'Content-Type': 'application/json' });
    response.end(JSON.stringify(body));
  };
  if (url.pathname === '/health') return json(200, { ok: true });
  if (url.pathname === '/certs') {
    return json(200, { keys: [{ ...publicKey.export({ format: 'jwk' }), kid: 'stand-in', alg: 'RS256', use: 'sig' }] });
  }
  if (url.pathname === '/authorize') {
    response.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
    return response.end(chooserPage(url.searchParams));
  }
  if (url.pathname === '/choose') {
    response.writeHead(302, { Location: choose(url.searchParams) });
    return response.end();
  }
  if (url.pathname === '/token' && request.method === 'POST') {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const token = exchange(request, new URLSearchParams(Buffer.concat(chunks).toString()));
    return token ? json(200, token) : json(400, { error: 'invalid_grant' });
  }
  json(404, { error: 'not_found' });
}).listen(Number(PORT), () => console.log(`Google stand-in on port ${PORT}`));
