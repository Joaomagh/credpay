export interface PublicDemoEnv {
  API_ORIGIN?: string;
  API_ORIGIN_TOKEN?: string;
  /** 'billing' publica somente cobranças: o simulador legado (/transacoes, /nova, /consultar) fica fechado. */
  PUBLIC_PROFILE?: string;
  ASSETS: { fetch(request: Request): Promise<Response> };
}

const transactionPath = /^\/transacoes\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const clientPath = /^\/clientes\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const clientChangePath = /^\/clientes\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\/alteracao$/i;
const billingPath = /^\/cobrancas\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const billingActionPath = /^\/cobrancas\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\/(?:recebimento|cancelamento|alteracao)$/i;
const billingShellPath = /^\/financeiro\/cobrancas\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
// API de integração (G04): outro sistema chama com Bearer; sem cookie e sem Origin obrigatório.
const v1PaymentPath = /^\/v1\/pagamentos\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const v1RefundPath = /^\/v1\/pagamentos\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\/estorno$/i;
const bearer = /^Bearer [\x21-\x7e]{1,200}$/;
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const googleStart = '/auth/externo/google';
const googleReturn = '/auth/retorno/google';
const routes = new Map([
  ['/auth/csrf', 'GET'], ['/auth/sessao', 'GET'], ['/auth/login', 'POST'],
  ['/auth/logout', 'POST'], ['/auth/registro', 'POST'], ['/transacoes', 'POST'], ['/auth/metodos', 'GET'],
  [googleStart, 'GET'], [googleReturn, 'GET'], ['/cobrancas/resumo', 'GET']
]);
const shell = new Set(['/', '/entrar', '/criar-conta', '/privacidade', '/nova', '/consultar', '/cadastros/clientes',
  '/financeiro/cobrancas/nova', '/financeiro/cobrancas', '/conta/integracoes']);
// Integrações da conta: GET mostra só dados não secretos; POST gera chave/segredo (sessão + CSRF no backend).
const accountIntegrations = new Set(['/conta/chaves-api', '/conta/webhook']);
const legacyShell = new Set(['/nova', '/consultar']);
const slowPaths = new Set(['/auth/registro', '/auth/login', googleReturn]);
const publicAsset = /^\/[a-z0-9_/-]+\.(?:js|css|svg|ico|png|webp|woff2)$/i;
const requestHeaders = ['Accept', 'Content-Type', 'Idempotency-Key', 'X-CSRF-TOKEN', 'X-CredPay-Conta'];
const responseHeaders = ['Content-Type', 'Retry-After', 'Location'];
const visitorIp = /^(?:[0-9]{1,3}(?:\.[0-9]{1,3}){3}|(?=.*:)[0-9a-f:.]{2,45})$/i;
// Sem scripts inline (inlineCritical desligado no build); estilos inline vêm da tela de espera e do Angular.
const pageSecurityHeaders: Record<string, string> = {
  'Content-Security-Policy': "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
    + "img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; "
    + "form-action 'self'; frame-ancestors 'none'",
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
  'Permissions-Policy': 'camera=(), microphone=(), geolocation=(), payment=(), usb=()'
};

function failure(status: number, headers: Record<string, string> = {}): Response {
  return Response.json({ erro: 'Não foi possível concluir a operação.' }, {
    status, headers: { ...headers, 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' }
  });
}

// Retorno do Google aberto no navegador: qualquer falha volta à tela de entrada com aviso, nunca JSON cru.
function googleFailure(): Response {
  return new Response(null, { status: 302, headers: { Location: '/entrar?falha=google',
    'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' } });
}

function apiOrigin(value: string | undefined, publicOrigin: string): string | null {
  if (!value || value.length > 2048) return null;
  try {
    const url = new URL(value);
    const labels = url.hostname.split('.');
    const dns = url.hostname.length <= 253 && labels.length > 1 && /^[a-z]/i.test(labels.at(-1) ?? '')
      && labels.every(label => /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/i.test(label));
    return url.protocol === 'https:' && !url.username && !url.password && !url.port
      && url.pathname === '/' && !/[?#]/.test(url.href) && dns
      && url.origin !== publicOrigin ? url.origin : null;
  } catch { return null; }
}

function forwardedHeaders(source: Headers, api: boolean): Headers | null {
  const headers = new Headers({ 'Accept-Encoding': 'identity' });
  for (const name of requestHeaders) {
    const value = source.get(name);
    if (value !== null) headers.set(name, value);
  }
  if (api) {
    // A /v1 autentica só pela chave; a sessão do painel nunca segue para lá.
    const authorization = source.get('Authorization');
    if (authorization !== null && bearer.test(authorization)) headers.set('Authorization', authorization);
    const visitor = source.get('CF-Connecting-IP');
    if (visitor !== null && visitorIp.test(visitor)) headers.set('X-CredPay-Cliente-IP', visitor);
    return headers;
  }
  const sessions = (source.get('Cookie') ?? '').split(';').map(value => value.trim())
    .filter(value => value.startsWith('JSESSIONID='));
  if (sessions.length > 1 || (sessions.length === 1 && !/^JSESSIONID=[a-z0-9._-]{1,256}$/i.test(sessions[0]))) return null;
  if (sessions.length === 1) headers.set('Cookie', sessions[0]);
  // A Cloudflare define CF-Connecting-IP; o cliente não consegue enviar X-CredPay-Cliente-IP porque só
  // cabeçalhos da lista acima são copiados. A API usa este valor para o limite por visitante.
  const visitor = source.get('CF-Connecting-IP');
  if (visitor !== null && visitorIp.test(visitor)) headers.set('X-CredPay-Cliente-IP', visitor);
  return headers;
}

class BodyLimit extends Error {}

async function boundedBody(body: ReadableStream<Uint8Array> | null, limit: number, signal: AbortSignal): Promise<Uint8Array<ArrayBuffer>> {
  if (!body) return new Uint8Array();
  const reader = body.getReader();
  const chunks: Uint8Array[] = [];
  let size = 0;
  const cancel = () => { void reader.cancel().catch(() => {}); };
  signal.addEventListener('abort', cancel, { once: true });
  try {
    while (true) {
      signal.throwIfAborted();
      const chunk = await reader.read();
      signal.throwIfAborted();
      if (chunk.done) break;
      size += chunk.value.byteLength;
      if (size > limit) {
        await reader.cancel();
        throw new BodyLimit();
      }
      chunks.push(chunk.value);
    }
    const bytes = new Uint8Array(size);
    let offset = 0;
    for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
    return bytes;
  } finally {
    signal.removeEventListener('abort', cancel);
    reader.releaseLock();
  }
}

function sessionCookies(headers: Headers): string[] | null {
  const cloudflare = headers as Headers & { getAll?: (name: string) => string[] };
  const cookies = cloudflare.getAll ? cloudflare.getAll('Set-Cookie') : headers.getSetCookie();
  if (cookies.length > 1) return null;
  for (const cookie of cookies) {
    const [value, ...attributes] = cookie.split(';').map(part => part.trim());
    const flags = attributes.map(part => part.toLowerCase());
    if (!/^JSESSIONID=[a-z0-9._-]{0,256}$/i.test(value)
        || !['secure', 'httponly', 'path=/', 'samesite=lax'].every(flag => flags.includes(flag))
        || flags.some(flag => flag.startsWith('domain='))
        || new Set(flags.map(flag => flag.split('=')[0])).size !== flags.length) return null;
  }
  return cookies;
}

function payloadError(request: Request, path: string): number | null {
  if (v1RefundPath.test(path)) return request.headers.has('Content-Encoding') ? 415 : null;
  const type = request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase();
  const expected = path === '/auth/login' ? 'application/x-www-form-urlencoded' : 'application/json';
  if (request.headers.has('Content-Encoding') || (request.method === 'POST' && path !== '/auth/logout' && type !== expected)) return 415;
  const length = request.headers.get('Content-Length');
  if (length !== null && !/^[0-9]+$/.test(length)) return 400;
  return length !== null && Number(length) > 8192 ? 413 : null;
}

function apiResponse(upstream: Response, bytes: Uint8Array<ArrayBuffer>, api: boolean): Response {
  const cookies = sessionCookies(upstream.headers);
  const location = upstream.headers.get('Location');
  if (!cookies || (api && cookies.length > 0) || (location !== null && !transactionPath.test(location)
      && !clientPath.test(location) && !billingPath.test(location) && !(api && v1PaymentPath.test(location)))) {
    return failure(502);
  }
  const result = new Headers({ 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
  for (const name of responseHeaders) {
    const value = upstream.headers.get(name);
    if (value !== null) result.set(name, value);
  }
  for (const cookie of cookies) result.append('Set-Cookie', cookie);
  return new Response(bytes.length ? bytes.buffer : null, { status: upstream.status, headers: result });
}

function validQuery(url: URL, method: string): boolean {
  if (url.href.includes('#')) return false;
  const params = url.searchParams;
  if (new Set(params.keys()).size !== [...params.keys()].length) return false;
  if (url.pathname === '/clientes') {
    return [...params.keys()].every(key => key === 'limite' || key === 'apos')
      && (!params.has('limite') || /^(?:[1-9]|1[0-9]|20)$/.test(params.get('limite')!))
      && (!params.has('apos') || uuid.test(params.get('apos')!));
  }
  if (url.pathname === '/cobrancas') {
    if (method === 'POST') return !url.href.includes('?');
    return [...params.keys()].every(key => key === 'limite' || key === 'apos' || key === 'situacao')
      && (!params.has('limite') || /^(?:[1-9]|1[0-9]|20)$/.test(params.get('limite')!))
      && (!params.has('apos') || uuid.test(params.get('apos')!))
      && (!params.has('situacao') || /^(?:ABERTA|VENCIDA|PAGA|CANCELADA)$/.test(params.get('situacao')!));
  }
  if (url.pathname === googleReturn) {
    // O Google acrescenta iss (RFC 9207) e, em contas Workspace, hd; ambos têm formato fixo.
    const allowed = new Set(['code', 'state', 'error', 'scope', 'authuser', 'prompt', 'iss', 'hd']);
    return url.search.length <= 8192 && [...params].every(([key,value]) => allowed.has(key)
      && value.length > 0 && value.length <= 4096 && !/[\u0000-\u001f\u007f]/.test(value)
      && (key !== 'iss' || value === 'https://accounts.google.com')
      && (key !== 'hd' || /^[a-z0-9](?:[a-z0-9.-]{0,251}[a-z0-9])?$/i.test(value)))
      && params.has('state') && (params.has('code') !== params.has('error'));
  }
  return !url.href.includes('?');
}

function redirectResponse(upstream: Response, path: string, origin: string, publicOrigin: string): Response {
  const cookies = sessionCookies(upstream.headers);
  let location = upstream.headers.get('Location');
  if (!cookies || upstream.status !== 302 || !location || location.length > 8192) return failure(502);
  if (path === googleStart) {
    try {
      const destination = new URL(location);
      const params = destination.searchParams;
      const allowed = new Set(['client_id','redirect_uri','response_type','scope','state','nonce',
        'code_challenge','code_challenge_method']);
      if (destination.origin !== 'https://accounts.google.com' || destination.username || destination.password
          || destination.pathname !== '/o/oauth2/v2/auth' || destination.hash
          || new Set(params.keys()).size !== [...params.keys()].length
          || [...params.keys()].some(key => !allowed.has(key))
          || params.get('redirect_uri') !== publicOrigin + googleReturn
          || params.get('response_type') !== 'code' || params.get('scope') !== 'openid'
          || params.get('code_challenge_method') !== 'S256'
          || !/^[A-Za-z0-9_-]{43}$/.test(params.get('code_challenge') ?? '')
          || ['client_id','state','nonce'].some(key => !params.get(key)
            || params.get(key)!.length > 2048 || /[\u0000-\u0020\u007f]/.test(params.get(key)!))) return failure(502);
    } catch { return failure(502); }
  } else if (path === googleReturn) {
    const destinations = ['/entrar', '/entrar?falha=google'];
    location = destinations.find(destination => location === destination || location === origin + destination) ?? null;
    if (!location) return failure(502);
  } else return failure(502);
  const headers = new Headers({'Location':location,'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'});
  for (const cookie of cookies) headers.append('Set-Cookie',cookie);
  return new Response(null,{status:302,headers});
}

async function proxy(request: Request, origin: string, path: string, originToken: string,
                     api: boolean): Promise<Response> {
  const response = await forward(request, origin, path, originToken, api);
  return path === googleReturn && response.status !== 302 ? googleFailure() : response;
}

async function forward(request: Request, origin: string, path: string, originToken: string,
                       api: boolean): Promise<Response> {
  const headers = forwardedHeaders(request.headers, api);
  if (!headers) return failure(400);
  headers.set('X-CredPay-Origin', originToken);
  const url = new URL(request.url);
  const invalid = payloadError(request, path);
  if (invalid) return failure(invalid);
  const controller = new AbortController();
  // Cadastro e login calculam PBKDF2 (600 mil iterações) na API; com 0,1 CPU no Render Free isso leva segundos.
  // O retorno do Google troca o código, valida o token e cria a conta, muitas vezes com o banco acordando.
  const timeout = setTimeout(() => controller.abort(), slowPaths.has(path) ? 25_000 : 7000);
  let readingRequest = true;
  try {
    const body = await boundedBody(request.body, 8192, controller.signal);
    if (v1RefundPath.test(path) && body.length) return failure(400);
    const outbound = new Request(origin + path + url.search, { method: request.method, headers,
      body: body.length ? body.buffer : undefined, redirect: 'manual', cache: 'no-store', signal: controller.signal });
    readingRequest = false;
    const upstream = await fetch(outbound);
    const encoding = upstream.headers.get('Content-Encoding');
    if ((upstream.status >= 300 && upstream.status < 400) || (encoding !== null && encoding !== 'identity')) {
      await upstream.body?.cancel();
      return encoding === null || encoding === 'identity'
        ? redirectResponse(upstream, path, origin, url.origin) : failure(502);
    }
    const responseLimit = path === '/cobrancas' && request.method === 'GET' ? 65536 : 32768;
    const bytes = await boundedBody(upstream.body, responseLimit, controller.signal);
    return apiResponse(upstream, bytes, api);
  } catch (error) {
    if (controller.signal.aborted) return failure(504);
    return failure(readingRequest && error instanceof BodyLimit ? 413 : 502);
  } finally { clearTimeout(timeout); }
}

// Endereço desconhecido aberto no navegador: tela simples em vez do JSON da API. Sem script (CSP script-src 'self').
const notFoundHtml = '<!doctype html><html lang="pt-BR"><head><meta charset="utf-8">'
  + '<meta name="viewport" content="width=device-width, initial-scale=1"><title>Página não encontrada · CredPay</title>'
  + '<style>body{margin:0;min-height:100vh;display:grid;place-items:center;font-family:system-ui,sans-serif;'
  + 'background:#0f1a1c;color:#e6f0ee;text-align:center}main{padding:2rem}h1{margin:0 0 .5rem}'
  + 'p{color:#9fb3af}a{display:inline-block;margin-top:1rem;padding:.7rem 1.2rem;border-radius:.5rem;'
  + 'background:#6fe0bd;color:#0f1a1c;font-weight:600;text-decoration:none}</style></head>'
  + '<body><main><h1>Página não encontrada</h1><p>O endereço não existe ou foi digitado errado.</p>'
  + '<a href="/">Voltar para o CredPay</a></main></body></html>';

function notFoundPage(): Response {
  return new Response(notFoundHtml, { status: 404, headers: { ...pageSecurityHeaders,
    'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' } });
}

async function assetResponse(request: Request, env: PublicDemoEnv, url: URL): Promise<Response> {
  const isShell = shell.has(url.pathname) || billingShellPath.test(url.pathname);
  if (url.pathname.includes('//') || (!isShell && !publicAsset.test(url.pathname))) {
    return request.method === 'GET' && (request.headers.get('Accept') ?? '').includes('text/html') ? notFoundPage() : failure(404);
  }
  if (request.method !== 'GET' && request.method !== 'HEAD') return failure(405, { Allow: 'GET, HEAD' });
  const target = new URL(isShell ? '/index.html' : url.pathname, url.origin);
  try {
    const asset = await env.ASSETS.fetch(new Request(target, { method: request.method }));
    const response = new Response(asset.body, asset);
    if (isShell) response.headers.set('Cache-Control', 'no-store');
    response.headers.set('X-Content-Type-Options', 'nosniff');
    for (const [name, value] of Object.entries(pageSecurityHeaders)) response.headers.set(name, value);
    return response;
  } catch { return failure(503); }
}

// O Render Free dorme após 15 min sem tráfego. O agendamento do GitHub atrasou horas na prática, então o
// próprio Worker acorda a API a cada 5 min (triggers.crons em wrangler.jsonc). Rota sem banco e sem sessão.
async function wakeApi(env: PublicDemoEnv): Promise<void> {
  const backend = apiOrigin(env.API_ORIGIN, '');
  const token = env.API_ORIGIN_TOKEN;
  if (!backend || typeof token !== 'string' || !/^[a-z0-9_-]{43,128}$/i.test(token)) return;
  try {
    const response = await fetch(new Request(backend + '/auth/metodos', { method: 'GET', redirect: 'manual',
      cache: 'no-store', headers: { 'X-CredPay-Origin': token, Accept: 'application/json' },
      signal: AbortSignal.timeout(100_000) }));
    await response.body?.cancel();
  } catch { /* A plataforma ainda acordando não é erro: a próxima execução confere de novo. */ }
}

export default {
  async scheduled(_controller: ScheduledController, env: PublicDemoEnv,
                  ctx: { waitUntil(promise: Promise<unknown>): void }): Promise<void> {
    ctx.waitUntil(wakeApi(env));
  },

  async fetch(request: Request, env: PublicDemoEnv): Promise<Response> {
    const url = new URL(request.url);
    if (url.protocol !== 'https:') return failure(400);
    if (env.PUBLIC_PROFILE === 'billing' && (url.pathname === '/transacoes' || transactionPath.test(url.pathname)
        || legacyShell.has(url.pathname))) return failure(404);
    const collection = url.pathname === '/clientes' || url.pathname === '/cobrancas'
      || accountIntegrations.has(url.pathname);
    let method = routes.get(url.pathname) ?? (transactionPath.test(url.pathname) || clientPath.test(url.pathname)
      || billingPath.test(url.pathname) ? 'GET' : collection ? (request.method === 'POST' ? 'POST' : 'GET') : undefined);
    if (billingActionPath.test(url.pathname) || clientChangePath.test(url.pathname)) method = 'POST';
    const api = url.pathname === '/v1/pagamentos' || v1PaymentPath.test(url.pathname) || v1RefundPath.test(url.pathname);
    if (api) method = v1PaymentPath.test(url.pathname) ? 'GET' : 'POST';
    if (method) {
      if (!validQuery(url,request.method)) return failure(400);
      if (request.method !== method) return failure(405, { Allow: collection ? 'GET, POST' : method });
      const origin = request.headers.get('Origin');
      const callback = url.pathname === googleReturn;
      if ((origin !== null && origin !== url.origin && !(callback && origin === 'https://accounts.google.com'))
          || (method === 'POST' && origin === null && !api)
          || (!callback && request.headers.get('Sec-Fetch-Site') === 'cross-site')) return failure(403);
      const backend = apiOrigin(env.API_ORIGIN, url.origin);
      const token = env.API_ORIGIN_TOKEN;
      return backend && typeof token === 'string' && /^[a-z0-9_-]{43,128}$/i.test(token)
        ? proxy(request, backend, url.pathname, token, api) : failure(503);
    }
    return assetResponse(request, env, url);
  }
};
