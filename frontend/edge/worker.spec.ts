import { afterEach, expect, it, vi } from 'vitest';
import worker, { PublicDemoEnv } from './worker';

const publicOrigin = 'https://console.example.invalid';
const apiOrigin = 'https://api.example.invalid';
const originToken = crypto.randomUUID().replaceAll('-', '') + crypto.randomUUID().replaceAll('-', '');
const assets = { fetch: vi.fn<(request: Request) => Promise<Response>>() };
const env: PublicDemoEnv = { API_ORIGIN: apiOrigin, API_ORIGIN_TOKEN: originToken, ASSETS: assets };

afterEach(() => { vi.unstubAllGlobals(); vi.clearAllMocks(); vi.useRealTimers(); });

const receiptPath='/cobrancas/11111111-1111-4111-8111-111111111111/recebimento';
const receiptBody='{"dataRecebimento":"2026-11-03"}';

it('encaminha recebimento manual com data, sessão e CSRF sem alterar decimal da resposta', async () => {
  const body='{"situacao":"PAGA","valor":12345678901234567.89}';
  const upstream=transport(new Response(body));
  const response=await worker.fetch(request(receiptPath,'POST',receiptBody,{'Content-Type':'application/json',
    'X-CSRF-TOKEN':'csrf-ensaio','X-CredPay-Conta':'conta-ensaio',Cookie:'JSESSIONID=fixture'}),env);
  expect(response.status).toBe(200);
  expect(await response.text()).toBe(body);
  const forwarded=upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin+receiptPath);
  expect(await forwarded.text()).toBe(receiptBody);
  expect(forwarded.headers.get('X-CSRF-TOKEN')).toBe('csrf-ensaio');
  expect(forwarded.headers.get('X-CredPay-Conta')).toBe('conta-ensaio');
  expect(forwarded.headers.get('Cookie')).toBe('JSESSIONID=fixture');
});

it.each([undefined,'https://other.example.invalid'])('recusa recebimento sem origem própria: %s', async origin => {
  const upstream=transport();
  const headers=new Headers({'Content-Type':'application/json'});
  if (origin) headers.set('Origin',origin);
  expect((await worker.fetch(new Request(publicOrigin+receiptPath,{method:'POST',body:receiptBody,headers}),env)).status).toBe(403);
  expect(upstream).not.toHaveBeenCalled();
});

it('recusa recebimento cross-site mesmo com Origin forjada', async () => {
  const upstream=transport();
  expect((await worker.fetch(request(receiptPath,'POST',receiptBody,{'Content-Type':'application/json',
    'Sec-Fetch-Site':'cross-site'}),env)).status).toBe(403);
  expect(upstream).not.toHaveBeenCalled();
});

it('recusa query e conteúdo incompatível no recebimento', async () => {
  const upstream=transport();
  expect((await worker.fetch(request(receiptPath+'?dataRecebimento=2026-11-02','POST',receiptBody,
    {'Content-Type':'application/json'}),env)).status).toBe(400);
  expect((await worker.fetch(request(receiptPath,'POST',receiptBody,{'Content-Type':'text/plain'}),env)).status).toBe(415);
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['GET','DELETE'])('recusa método %s no recebimento', async method => {
  const upstream=transport();
  const response=await worker.fetch(request(receiptPath,method),env);
  expect(response.status).toBe(405); expect(response.headers.get('Allow')).toBe('POST');
  expect(upstream).not.toHaveBeenCalled();
});

it('mantém recebimento com entrada8KiB e resposta32KiB', async () => {
  const upstream=transport(new Response('x'.repeat(32769)));
  expect((await worker.fetch(request(receiptPath,'POST',' '.repeat(8193),{'Content-Type':'application/json'}),env)).status).toBe(413);
  expect(upstream).not.toHaveBeenCalled();
  expect((await worker.fetch(request(receiptPath,'POST',receiptBody,{'Content-Type':'application/json'}),env)).status).toBe(502);
});

it.each(['/cobrancas/1-1-1-1-1/recebimento',receiptPath+'s'])('não encaminha subrota financeira não declarada %s', async path => {
  const upstream=transport();
  expect((await worker.fetch(request(path,'POST',receiptBody,{'Content-Type':'application/json'}),env)).status).toBe(404);
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['/cobrancas','/cobrancas?situacao=ABERTA&limite=20','/cobrancas?situacao=VENCIDA',
  '/cobrancas?situacao=PAGA&limite=1&apos=11111111-1111-4111-8111-111111111111',
  '/cobrancas/11111111-1111-4111-8111-111111111111','/cobrancas/resumo'])('encaminha consulta financeira %s sem alterar corpo', async path => {
  const body='{"valor":12345678901234567.89}';
  const upstream=transport(new Response(body));
  const response=await worker.fetch(request(path,'GET',undefined,{'Cookie':'JSESSIONID=fixture','X-CredPay-Conta':'conta-ensaio'}),env);
  expect(response.status).toBe(200);
  expect(await response.text()).toBe(body);
  expect(response.headers.get('Cache-Control')).toBe('no-store');
  const forwarded=upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin+path);
  expect(forwarded.headers.get('Cookie')).toBe('JSESSIONID=fixture');
  expect(forwarded.headers.get('X-CredPay-Conta')).toBe('conta-ensaio');
});

it.each(['/cobrancas?limite=0','/cobrancas?limite=21','/cobrancas?limite=01','/cobrancas?limite=1&limite=2',
  '/cobrancas?situacao=paga','/cobrancas?situacao=','/cobrancas?situacao=PAGA&situacao=ABERTA',
  '/cobrancas?apos=1-1-1-1-1','/cobrancas?contaId=outra',
  '/cobrancas/11111111-1111-4111-8111-111111111111?limite=1','/cobrancas/resumo?contaId=outra'])('recusa query financeira inválida %s', async path => {
  const upstream=transport();
  expect((await worker.fetch(request(path),env)).status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['/financeiro/cobrancas','/financeiro/cobrancas/11111111-1111-4111-8111-111111111111'])
('serve lista/detalhe pelo shell sem consultar API: %s', async path => {
  const upstream=transport();
  assets.fetch.mockResolvedValue(new Response('shell'));
  const response=await worker.fetch(request(path),env);
  expect(response.status).toBe(200);
  expect(await response.text()).toBe('shell');
  expect((assets.fetch.mock.calls[0][0] as Request).url).toBe(publicOrigin+'/index.html');
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['/clientes','/cobrancas'])('informa ambos os métodos da coleção em %s', async path => {
  const upstream=transport();
  const response=await worker.fetch(request(path,'DELETE'),env);
  expect(response.status).toBe(405);
  expect(response.headers.get('Allow')).toBe('GET, POST');
  expect(upstream).not.toHaveBeenCalled();
});

it('aceita vinte cobranças com descrições e nomes Unicode no limite do domínio', async () => {
  const items=Array.from({length:20},()=>'{"id":"'+crypto.randomUUID()+'","clienteNome":"'+'😀'.repeat(120)
    +'","descricao":"'+'😀'.repeat(240)+'","valor":12345678901234567.89,'
    +'"clienteId":"22222222-2222-4222-8222-222222222222","moeda":"BRL","vencimento":"2026-11-28",'
    +'"criadaEm":"2026-11-28T12:00:00.123456Z","situacao":"PAGA","recebimento":'
    +'{"dataRecebimento":"2026-11-28","registradoEm":"2026-11-28T18:00:00.123456Z","origem":"MANUAL"}}');
  const body='{"itens":['+items.join(',')+'],"proximo":null}';
  expect(new TextEncoder().encode(body).length).toBeGreaterThan(32768);
  expect(new TextEncoder().encode(body).length).toBeLessThan(65536);
  transport(new Response(body));
  const response=await worker.fetch(request('/cobrancas'),env);
  expect(response.status).toBe(200);
  expect(await response.text()).toBe(body);
});

it.each([[65536,200],[65537,502]])('limita lista financeira a 64KiB: %s bytes', async (size,status) => {
  transport(new Response('x'.repeat(size)));
  expect((await worker.fetch(request('/cobrancas'),env)).status).toBe(status);
});

it('mantém limite de detalhe financeiro em 32KiB', async () => {
  transport(new Response('x'.repeat(32769)));
  expect((await worker.fetch(request('/cobrancas/11111111-1111-4111-8111-111111111111'),env)).status).toBe(502);
});

it('não aceita filtros de consulta na criação de cobrança', async () => {
  const upstream=transport(new Response(null,{status:201}));
  const response=await worker.fetch(request('/cobrancas?situacao=ABERTA','POST','{}',
    {'Content-Type':'application/json'}),env);
  expect(response.status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it('encaminha cobrança sem alterar decimal, sessão ou chave e preserva Location relativo', async () => {
  const location = '/cobrancas/11111111-1111-4111-8111-111111111111';
  const upstream = transport(Response.json({id: location.split('/').at(-1)}, {status: 201, headers: {Location: location}}));
  const body = '{"clienteId":"22222222-2222-4222-8222-222222222222","descricao":"Serviço","valor":12345678901234567.89,"moeda":"BRL","vencimento":"2026-11-28"}';
  const response = await worker.fetch(request('/cobrancas', 'POST', body,
    {'Content-Type':'application/json', 'X-CSRF-TOKEN':'csrf-ensaio',
      'Idempotency-Key':'33333333-3333-4333-8333-333333333333',
      'X-CredPay-Conta':'44444444-4444-4444-8444-444444444444', Cookie:'JSESSIONID=fixture'}), env);
  expect(response.status).toBe(201);
  expect(response.headers.get('Location')).toBe(location);
  expect(response.headers.get('Cache-Control')).toBe('no-store');
  const forwarded = upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin + '/cobrancas');
  expect(await forwarded.text()).toBe(body);
  expect(forwarded.headers.get('X-CSRF-TOKEN')).toBe('csrf-ensaio');
  expect(forwarded.headers.get('Idempotency-Key')).toBe('33333333-3333-4333-8333-333333333333');
  expect(forwarded.headers.get('X-CredPay-Conta')).toBe('44444444-4444-4444-8444-444444444444');
  expect(forwarded.headers.get('Cookie')).toBe('JSESSIONID=fixture');
});

it('serve a tela de nova cobrança sem acesso ao backend', async () => {
  const upstream = transport();
  assets.fetch.mockResolvedValue(new Response('shell'));
  expect((await worker.fetch(request('/financeiro/cobrancas/nova'), env)).status).toBe(200);
  expect(upstream).not.toHaveBeenCalled();
});

it('encaminha cadastro JSON com CSRF sem alterar resposta genérica', async () => {
  const upstream = transport(new Response(null, {status: 202}));
  const response = await worker.fetch(request('/auth/registro', 'POST', '{"email":"pessoa@example.com","senha":"ensaio-ficticio"}',
    {'Content-Type':'application/json', 'X-CSRF-TOKEN':'csrf-anonimo'}), env);
  expect(response.status).toBe(202);
  expect(response.headers.get('Cache-Control')).toBe('no-store');
  const forwarded = upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin + '/auth/registro');
  expect(forwarded.headers.get('X-CSRF-TOKEN')).toBe('csrf-anonimo');
});

it('serve o shell de cadastro sem acesso ao backend', async () => {
  const upstream = transport();
  assets.fetch.mockResolvedValue(new Response('shell'));
  expect((await worker.fetch(request('/criar-conta'), env)).status).toBe(200);
  expect(upstream).not.toHaveBeenCalled();
});

function request(path: string, method = 'GET', body?: string, extra: Record<string, string> = {}) {
  return new Request(publicOrigin + path, { method, body, headers: {
    ...(method === 'POST' ? { Origin: publicOrigin } : {}), ...extra
  }});
}

function transport(response = Response.json({ status: 'PENDENTE' })) {
  const upstream = vi.fn<typeof fetch>().mockResolvedValue(response);
  vi.stubGlobal('fetch', upstream);
  return upstream;
}

it.each(['/auth/metodos', '/clientes?limite=20',
  '/clientes?limite=20&apos=11111111-1111-4111-8111-111111111111',
  '/clientes/11111111-1111-4111-8111-111111111111'])('encaminha contrato de contas %s', async path => {
  const upstream = transport(Response.json({google: false}));
  expect((await worker.fetch(request(path), env)).status).toBe(200);
  expect((upstream.mock.calls[0][0] as Request).url).toBe(apiOrigin + path);
});

it('preserva Location relativo do cadastro de clientes', async () => {
  const location = '/clientes/11111111-1111-4111-8111-111111111111';
  transport(Response.json({id: location.split('/').at(-1)}, {status: 201, headers: {Location: location}}));
  const response = await worker.fetch(request('/clientes', 'POST', '{"nome":"Cliente Exemplo"}',
    {'Content-Type':'application/json'}), env);
  expect(response.status).toBe(201);
  expect(response.headers.get('Location')).toBe(location);
});

const clientChangePath='/clientes/11111111-1111-4111-8111-111111111111/alteracao';

it('encaminha alteração do nome do cliente com CSRF e recusa GET, query e origem alheia', async () => {
  const upstream=transport(Response.json({id:'11111111-1111-4111-8111-111111111111',nome:'Ana Souza'}));
  const response=await worker.fetch(request(clientChangePath,'POST','{"nome":"Ana Souza"}',
    {'Content-Type':'application/json','X-CSRF-TOKEN':'csrf-ensaio'}),env);
  expect(response.status).toBe(200);
  const forwarded=upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin+clientChangePath);
  expect(forwarded.headers.get('X-CSRF-TOKEN')).toBe('csrf-ensaio');
  upstream.mockClear();
  expect((await worker.fetch(request(clientChangePath),env)).status).toBe(405);
  expect((await worker.fetch(request(clientChangePath+'?nome=x','POST','{"nome":"x"}',
    {'Content-Type':'application/json'}),env)).status).toBe(400);
  expect((await worker.fetch(new Request(publicOrigin+clientChangePath,{method:'POST',body:'{"nome":"x"}',
    headers:{'Content-Type':'application/json',Origin:'https://other.example.invalid'}}),env)).status).toBe(403);
  expect((await worker.fetch(request('/clientes/1-1-1-1-1/alteracao','POST','{"nome":"x"}',
    {'Content-Type':'application/json'}),env)).status).toBe(404);
  expect(upstream).not.toHaveBeenCalled();
});

it('serve a página de clientes sem encaminhar ao backend', async () => {
  const upstream = transport();
  assets.fetch.mockResolvedValue(new Response('shell'));
  expect((await worker.fetch(request('/cadastros/clientes'), env)).status).toBe(200);
  expect(upstream).not.toHaveBeenCalled();
});

function googleLocation() {
  const url = new URL('https://accounts.google.com/o/oauth2/v2/auth');
  for (const [key,value] of Object.entries({client_id:'ficticio', redirect_uri:publicOrigin+'/auth/retorno/google',
    response_type:'code', scope:'openid', state:'estado-ficticio', nonce:'nonce-ficticio',
    code_challenge_method:'S256', code_challenge:'a'.repeat(43)})) url.searchParams.set(key,value);
  return url.href;
}

it('permite somente início Google validado e mantém cookie seguro', async () => {
  const location = googleLocation();
  transport(new Response(null,{status:302,headers:{Location:location,
    'Set-Cookie':'JSESSIONID=ficticio; Path=/; Secure; HttpOnly; SameSite=Lax'}}));
  const response = await worker.fetch(request('/auth/externo/google'),env);
  expect(response.status).toBe(302);
  expect(response.headers.get('Location')).toBe(location);
  expect(response.headers.get('Set-Cookie')).toContain('HttpOnly');
});

it('encaminha callback cross-site somente com query OIDC limitada e reescreve destino fixo', async () => {
  const upstream = transport(new Response(null,{status:302,headers:{Location:apiOrigin+'/entrar'}}));
  const path='/auth/retorno/google?code=ficticio&state=estado-ficticio';
  const response=await worker.fetch(request(path,'GET',undefined,{'Sec-Fetch-Site':'cross-site'}),env);
  expect(response.status).toBe(302);
  expect(response.headers.get('Location')).toBe('/entrar');
  expect((upstream.mock.calls[0][0] as Request).url).toBe(apiOrigin+path);
});

it.each([
  '/auth/retorno/google?state=estado&iss=https%3A%2F%2Faccounts.google.com&code=c&scope=openid&authuser=0&prompt=none',
  '/auth/retorno/google?state=estado&code=c&scope=openid&authuser=0&hd=exemplo.com.br&prompt=consent'
])('aceita os parâmetros que o Google realmente devolve no retorno %s', async path => {
  const upstream = transport(new Response(null,{status:302,headers:{Location:'/entrar'}}));
  const response = await worker.fetch(request(path,'GET',undefined,{'Sec-Fetch-Site':'cross-site'}),env);
  expect(response.status).toBe(302);
  expect(response.headers.get('Location')).toBe('/entrar');
  expect((upstream.mock.calls[0][0] as Request).url).toBe(apiOrigin+path);
});

it.each(['/auth/retorno/google?code=x&state=y&iss=https%3A%2F%2Foutro.example',
  '/auth/retorno/google?code=x&state=y&hd=dominio%20invalido'])('recusa emissor ou domínio forjado no retorno %s',
  async path => {
    const upstream=transport();
    expect((await worker.fetch(request(path),env)).status).toBe(400);
    expect(upstream).not.toHaveBeenCalled();
  });

it.each(['/clientes?limite=21','/clientes?limite=20&limite=20','/clientes?apos=invalido',
  '/auth/externo/google?redirect_uri=https://outro.example', '/auth/retorno/google?code=x',
  '/auth/retorno/google?code=x&state=y&redirect_uri=https://outro.example',
  '/auth/retorno/google?code=x&code=y&state=z'])('recusa query fora do contrato %s',async path=>{
  const upstream=transport();
  expect((await worker.fetch(request(path),env)).status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['https://outro.example/entrar', publicOrigin+'/entrar', apiOrigin+'/entrar?next=https://outro.example',
  '/entrar#fragmento'])('recusa desvio no retorno OIDC %s e volta à tela de entrada com aviso',async location=>{
  transport(new Response(null,{status:302,headers:{Location:location,
    'Set-Cookie':'JSESSIONID=ficticio; Path=/; Secure; HttpOnly; SameSite=Lax'}}));
  const response=await worker.fetch(request('/auth/retorno/google?code=x&state=y'),env);
  expect(response.status).toBe(302);
  expect(response.headers.get('Location')).toBe('/entrar?falha=google');
  expect(response.headers.get('Set-Cookie')).toBeNull();
});

it('espera o retorno do Google por até 25 segundos e, se a API não responder, volta à tela de entrada', async () => {
  // O retorno troca o código no Google, valida o token e cria a conta: com o banco acordando, passa de 7 s.
  vi.useFakeTimers();
  let aborted = false;
  vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockImplementation(input => new Promise((_resolve, reject) => {
    (input as Request).signal.addEventListener('abort', () => { aborted = true; reject(new Error('fixture aborted')); },
      { once: true });
  })));
  const response = worker.fetch(request('/auth/retorno/google?code=x&state=y'), env);
  await vi.advanceTimersByTimeAsync(24_000);
  expect(aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1000);
  const result = await response;
  expect(result.status).toBe(302);
  expect(result.headers.get('Location')).toBe('/entrar?falha=google');
  expect(result.headers.get('Cache-Control')).toBe('no-store');
});

it.each(['redirect_uri','scope','code_challenge_method','nonce'])('recusa início Google com %s divergente',async key=>{
  const location=new URL(googleLocation());
  location.searchParams.set(key,key==='redirect_uri'?'https://outro.example/retorno':'incorreto');
  if(key==='nonce') location.searchParams.delete(key);
  transport(new Response(null,{status:302,headers:{Location:location.href}}));
  expect((await worker.fetch(request('/auth/externo/google'),env)).status).toBe(502);
});

it('recusa destino externo e query duplicada no início Google',async()=>{
  const location=new URL(googleLocation());
  location.hostname='outro.example';
  const upstream=transport(new Response(null,{status:302,headers:{Location:location.href}}));
  expect((await worker.fetch(request('/auth/externo/google'),env)).status).toBe(502);
  const duplicate=new URL(googleLocation());
  duplicate.searchParams.append('state','outro');
  upstream.mockResolvedValueOnce(new Response(null,{status:302,headers:{Location:duplicate.href}}));
  expect((await worker.fetch(request('/auth/externo/google'),env)).status).toBe(502);
});

it('permite falha fixa de callback sem divulgar corpo do backend',async()=>{
  transport(new Response('detalhe-interno',{status:302,headers:{Location:'/entrar?falha=google'}}));
  const response=await worker.fetch(request('/auth/retorno/google?error=access_denied&state=ficticio'),env);
  expect(response.status).toBe(302);
  expect(response.headers.get('Location')).toBe('/entrar?falha=google');
  expect(await response.text()).toBe('');
});

it.each([
  { nome: 'ausente', valor: undefined }, { nome: 'vazia', valor: '' }, { nome: 'curta', valor: 'ficticia' },
  { nome: 'caractere inválido', valor: originToken + '!' }, { nome: 'longa', valor: 'x'.repeat(129) }
])('recusa configuração de origem $nome sem chamar backend', async ({ valor }) => {
  const upstream = transport();
  const response = await worker.fetch(request('/auth/csrf'), { ...env, API_ORIGIN_TOKEN: valor });
  expect(response.status).toBe(503);
  expect(upstream).not.toHaveBeenCalled();
});

it('injeta a credencial configurada e descarta a origem forjada pelo cliente', async () => {
  const upstream = transport();
  const response = await worker.fetch(request('/auth/csrf', 'GET', undefined,
    { 'X-CredPay-Origin': 'valor-ficticio-do-cliente' }), env);
  expect(response.status).toBe(200);
  const outbound = upstream.mock.calls[0][0] as Request;
  expect(outbound.headers.get('X-CredPay-Origin')).toBe(originToken);
  expect(response.headers.get('X-CredPay-Origin')).toBeNull();
  expect(await response.text()).not.toContain(originToken);
});

it('repassa o IP do visitante vindo da Cloudflare e descarta o informado pelo cliente', async () => {
  const upstream = transport();
  await worker.fetch(request('/auth/csrf', 'GET', undefined,
    { 'CF-Connecting-IP': '203.0.113.7', 'X-CredPay-Cliente-IP': '198.51.100.1' }), env);
  await worker.fetch(request('/auth/csrf', 'GET', undefined, { 'X-CredPay-Cliente-IP': '198.51.100.1' }), env);
  const [comCloudflare, semCloudflare] = upstream.mock.calls.map(call => call[0] as Request);
  expect(comCloudflare.headers.get('X-CredPay-Cliente-IP')).toBe('203.0.113.7');
  expect(semCloudflare.headers.get('X-CredPay-Cliente-IP')).toBeNull();
});

it('envia cabeçalhos de segurança nas telas e arquivos públicos', async () => {
  transport();
  assets.fetch.mockImplementation(async () => new Response('<html></html>', { headers: { 'Content-Type': 'text/html' } }));
  for (const path of ['/entrar', '/main.js']) {
    const response = await worker.fetch(request(path), env);
    const csp = response.headers.get('Content-Security-Policy') ?? '';
    expect(csp).toContain("frame-ancestors 'none'");
    expect(csp).toContain("script-src 'self'");
    expect(csp).toContain("object-src 'none'");
    expect(csp).not.toMatch(/script-src[^;]*unsafe/);
    expect(response.headers.get('X-Frame-Options')).toBe('DENY');
    expect(response.headers.get('Referrer-Policy')).toBe('strict-origin-when-cross-origin');
    expect(response.headers.get('Permissions-Policy')).toContain('camera=()');
  }
});

it('encaminha somente a rota de token ao HTTPS configurado, sem cache', async () => {
  const upstream = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ token: 'fixture' }));
  vi.stubGlobal('fetch', upstream);
  const response = await worker.fetch(new Request(publicOrigin + '/auth/csrf'), env);
  expect(response.status).toBe(200);
  expect(await response.json()).toEqual({ token: 'fixture' });
  const request = upstream.mock.calls[0][0] as Request;
  expect(request.url).toBe(apiOrigin + '/auth/csrf');
  expect(request.redirect).toBe('manual');
  expect(request.cache).toBe('no-store');
  expect(request.headers.get('Accept-Encoding')).toBe('identity');
  expect(response.headers.get('Cache-Control')).toBe('no-store');
  expect(assets.fetch).not.toHaveBeenCalled();
});

it.each(['/actuator/health', '/actuator/metrics', '/auth/admin', '/transacoes', '/transacoes/not-a-uuid',
  '/transacoes/11111111-1111-4111-8111-111111111111/extra', '/.env', '/infra/compose/.env',
  '/main.js.map', '/auth%2fcsrf', '/transacoes%2fanything'])('recusa rota não publicada %s', async path => {
  const upstream = transport();
  expect((await worker.fetch(request(path), env)).status).toBe(path === '/transacoes' ? 405 : 404);
  expect(upstream).not.toHaveBeenCalled();
  expect(assets.fetch).not.toHaveBeenCalled();
});

it.each(['/auth/csrf?token=fixture', '/auth/login?senha=fixture', '/transacoes?valor=1', '/auth/csrf?'])('recusa query na API %s', async path => {
  const upstream = transport();
  expect((await worker.fetch(request(path, path.includes('csrf') ? 'GET' : 'POST'), env)).status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['/auth/login', '/auth/logout', '/auth/sessao'])('informa o método permitido em %s', async path => {
  transport();
  const response = await worker.fetch(request(path, 'DELETE'), env);
  expect(response.status).toBe(405);
  expect(response.headers.get('Allow')).toBe(path.endsWith('sessao') ? 'GET' : 'POST');
});

it.each([undefined, '', 'not a URL', 'http://api.example.invalid', 'https://api.example.invalid/path',
  'https://api.example.invalid?x=1', 'https://api.example.invalid#fragment', 'https://api.example.invalid?',
  'https://api.example.invalid#', 'https://u:p@api.example.invalid',
  'https://127.0.0.1', 'https://[::1]', 'https://localhost', 'https://api.example.invalid:8443', publicOrigin])(
  'falha fechada quando a origem é inválida (%s)', async API_ORIGIN => {
    const upstream = transport();
    expect((await worker.fetch(request('/auth/csrf'), { ...env, API_ORIGIN })).status).toBe(503);
    expect(upstream).not.toHaveBeenCalled();
  });

it.each([undefined, 'https://other.example.invalid', 'null'])('recusa POST sem origem da aplicação (%s)', async origin => {
  const upstream = transport();
  const req = request('/auth/logout', 'POST', '');
  if (origin === undefined) req.headers.delete('Origin'); else req.headers.set('Origin', origin);
  expect((await worker.fetch(req, env)).status).toBe(403);
  expect(upstream).not.toHaveBeenCalled();
});

it('recusa leitura cross-site e HTTP', async () => {
  const upstream = transport();
  expect((await worker.fetch(request('/auth/csrf', 'GET', undefined, { 'Sec-Fetch-Site': 'cross-site' }), env)).status).toBe(403);
  expect((await worker.fetch(new Request('http://console.example.invalid/auth/csrf'), env)).status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it('preserva decimal, chave e contexto sem encaminhar cabeçalhos de confiança ou cookies alheios', async () => {
  const id = '11111111-1111-4111-8111-111111111111';
  const body = '{"valor":12345678901234567890.001,"moeda":"BRL"}';
  const upstream = transport(new Response(body, { status: 201, headers: {
    'Content-Type': 'application/json', Location: '/transacoes/' + id,
    'Set-Cookie': 'JSESSIONID=fixture; Path=/; Secure; HttpOnly; SameSite=Lax',
    'Access-Control-Allow-Origin': '*', Server: 'fixture', 'Cache-Control': 'public, max-age=1000'
  }}));
  const response = await worker.fetch(request('/transacoes', 'POST', body, {
    'Content-Type': 'application/json', 'Idempotency-Key': id, 'X-CredPay-Conta': id,
    'X-CSRF-TOKEN': 'fixture-csrf', Cookie: 'other=private-fixture; JSESSIONID=fixture',
    Authorization: 'fixture', Forwarded: 'for=fixture', 'X-Forwarded-Proto': 'http'
  }), env);
  expect(response.status).toBe(201);
  expect(await response.text()).toBe(body);
  expect(response.headers.get('Location')).toBe('/transacoes/' + id);
  expect(response.headers.getSetCookie()).toEqual(['JSESSIONID=fixture; Path=/; Secure; HttpOnly; SameSite=Lax']);
  expect(response.headers.has('Access-Control-Allow-Origin')).toBe(false);
  expect(response.headers.has('Server')).toBe(false);
  const forwarded = upstream.mock.calls[0][0] as Request;
  expect(await forwarded.text()).toBe(body);
  expect(forwarded.headers.get('Cookie')).toBe('JSESSIONID=fixture');
  expect(forwarded.headers.get('Idempotency-Key')).toBe(id);
  expect(forwarded.headers.get('X-CSRF-TOKEN')).toBe('fixture-csrf');
  expect(forwarded.headers.get('X-CredPay-Conta')).toBe(id);
  for (const name of ['Authorization', 'Forwarded', 'X-Forwarded-Proto', 'Origin']) expect(forwarded.headers.has(name)).toBe(false);
});

it.each(['JSESSIONID=a; JSESSIONID=b', 'JSESSIONID=invalid value'])('recusa cookie ambíguo ou inválido', async Cookie => {
  const upstream = transport();
  expect((await worker.fetch(request('/auth/sessao', 'GET', undefined, { Cookie }), env)).status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it('encaminha formulário e consulta por UUID, e conserva 401/403/404/429 e Retry-After', async () => {
  const upstream = transport(new Response(null, { status: 204 }));
  const login = request('/auth/login', 'POST', 'usuario=fixture&senha=fixture', { 'Content-Type': 'application/x-www-form-urlencoded' });
  expect((await worker.fetch(login, env)).status).toBe(204);
  expect(await (upstream.mock.calls[0][0] as Request).text()).toBe('usuario=fixture&senha=fixture');
  for (const status of [401, 403, 404, 429]) {
    upstream.mockResolvedValue(new Response(null, { status, headers: { 'Retry-After': '17' } }));
    const response = await worker.fetch(request('/transacoes/11111111-1111-4111-8111-111111111111'), env);
    expect(response.status).toBe(status);
    expect(response.headers.get('Retry-After')).toBe('17');
    expect(response.headers.get('Cache-Control')).toBe('no-store');
  }
});

it('recusa corpos maiores que 8KiB antes do upstream, inclusive sem Content-Length', async () => {
  const upstream = transport();
  const variants: Record<string, string>[] = [{}, { 'Content-Length': '8193' }];
  for (const extra of variants) {
    const response = await worker.fetch(request('/transacoes', 'POST', 'x'.repeat(8193), { 'Content-Type': 'application/json', ...extra }), env);
    expect(response.status).toBe(413);
  }
  expect(upstream).not.toHaveBeenCalled();
});

it('aceita exatamente 8KiB e recusa codificação ou tipo não previstos', async () => {
  const upstream = transport();
  expect((await worker.fetch(request('/transacoes', 'POST', 'x'.repeat(8192), { 'Content-Type': 'application/json' }), env)).status).toBe(200);
  const variants: Record<string, string>[] = [{ 'Content-Encoding': 'gzip', 'Content-Type': 'application/json' }, { 'Content-Type': 'text/plain' }];
  for (const extra of variants) {
    expect((await worker.fetch(request('/transacoes', 'POST', '{}', extra), env)).status).toBe(415);
  }
  expect(upstream).toHaveBeenCalledTimes(1);
});

it.each([301, 302, 307, 308])('recusa redirect %i sem seguir nem devolver cookie/Location', async status => {
  const upstream = transport(new Response(null, { status, headers: {
    Location: 'https://other.example.invalid', 'Set-Cookie': 'JSESSIONID=fixture'
  }}));
  const response = await worker.fetch(request('/auth/csrf'), env);
  expect(response.status).toBe(502);
  expect(response.headers.has('Location')).toBe(false);
  expect(response.headers.has('Set-Cookie')).toBe(false);
  expect(upstream).toHaveBeenCalledTimes(1);
});

it.each(['JSESSIONID=fixture; Path=/; HttpOnly; SameSite=Lax',
  'JSESSIONID=fixture; Path=/; Secure; SameSite=Lax',
  'JSESSIONID=fixture; Path=/; Secure; HttpOnly; SameSite=None',
  'JSESSIONID=fixture; Path=/; Secure; HttpOnly; SameSite=Lax; Domain=example.invalid'])('recusa cookie de sessão fora do perfil público', async cookie => {
  transport(Response.json({ token: 'fixture' }, { headers: { 'Set-Cookie': cookie } }));
  const response = await worker.fetch(request('/auth/csrf'), env);
  expect(response.status).toBe(502);
  expect(response.headers.has('Set-Cookie')).toBe(false);
});

it('preserva exclusão segura do cookie e suporta a API Headers do Workers', async () => {
  const response = new Response(null, { status: 204 });
  Object.defineProperty(response.headers, 'getAll', { value: () => [
    'JSESSIONID=; Path=/; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Secure; HttpOnly; SameSite=Lax'
  ] });
  transport(response);
  const result = await worker.fetch(request('/auth/logout', 'POST', ''), env);
  expect(result.status).toBe(204);
  expect(result.headers.getSetCookie()).toHaveLength(1);
  expect(result.headers.get('Set-Cookie')).toContain('Max-Age=0');
});

it('limita resposta a 32KiB e não expõe falhas da origem', async () => {
  const upstream = transport(new Response('x'.repeat(32769), { headers: { 'Content-Type': 'application/json' } }));
  expect((await worker.fetch(request('/auth/csrf'), env)).status).toBe(502);
  upstream.mockRejectedValue(new Error('private-fixture-detail'));
  const response = await worker.fetch(request('/auth/csrf'), env);
  expect(response.status).toBe(502);
  expect(await response.text()).not.toContain('private-fixture-detail');
});

it('recusa resposta comprimida inesperada em vez de devolver bytes com codificação incorreta', async () => {
  transport(new Response('fixture-compressed-bytes', { headers: { 'Content-Encoding': 'gzip' } }));
  expect((await worker.fetch(request('/auth/csrf'), env)).status).toBe(502);
});

it('cancela upstream após sete segundos', async () => {
  vi.useFakeTimers();
  const upstream = vi.fn<typeof fetch>().mockImplementation(input => new Promise((_resolve, reject) => {
    (input as Request).signal.addEventListener('abort', () => reject(new Error('fixture aborted')), { once: true });
  }));
  vi.stubGlobal('fetch', upstream);
  const response = worker.fetch(request('/auth/csrf'), env);
  await vi.advanceTimersByTimeAsync(7000);
  expect((await response).status).toBe(504);
});

it.each([
  ['/auth/registro', '{"email":"pessoa@example.com","senha":"ensaio-ficticio"}', 'application/json'],
  ['/auth/login', 'usuario=fixture&senha=fixture', 'application/x-www-form-urlencoded']
])('espera o hash de senha em %s por até 25 segundos', async (path, body, type) => {
  vi.useFakeTimers();
  let aborted = false;
  vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockImplementation(input => new Promise((_resolve, reject) => {
    (input as Request).signal.addEventListener('abort', () => { aborted = true; reject(new Error('fixture aborted')); },
      { once: true });
  })));
  const response = worker.fetch(request(path, 'POST', body, { 'Content-Type': type }), env);
  await vi.advanceTimersByTimeAsync(24_000);
  expect(aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1000);
  expect((await response).status).toBe(504);
});

it.each(['/', '/entrar', '/nova', '/consultar?id=fixture'])('serve o shell Angular em %s sem consultar a API', async path => {
  const upstream = transport();
  assets.fetch.mockResolvedValue(new Response('<html>fixture</html>', { headers: { 'Content-Type': 'text/html' } }));
  const response = await worker.fetch(request(path), { ...env, API_ORIGIN: undefined });
  expect(response.status).toBe(200);
  expect(new URL(assets.fetch.mock.calls[0][0].url).pathname).toBe('/index.html');
  expect(response.headers.get('Cache-Control')).toBe('no-store');
  expect(upstream).not.toHaveBeenCalled();
});

it('página desconhecida aberta no navegador mostra tela amigável com 404, sem JSON e sem chamar a API', async () => {
  const upstream = transport();
  for (const path of ['/pagina-que-nao-existe', '/financeiro/cobrancas/abc']) {
    const response = await worker.fetch(request(path, 'GET', undefined, { Accept: 'text/html,application/xhtml+xml' }), env);
    expect(response.status).toBe(404);
    expect(response.headers.get('Content-Type')).toContain('text/html');
    expect(response.headers.get('Content-Security-Policy')).toContain("script-src 'self'");
    const body = await response.text();
    expect(body).toContain('Página não encontrada');
    expect(body).toContain('href="/"');
    expect(body).not.toContain('<script');
  }
  const api = await worker.fetch(request('/pagina-que-nao-existe'), env);
  expect(api.status).toBe(404);
  expect(api.headers.get('Content-Type')).toContain('application/json');
  expect(upstream).not.toHaveBeenCalled();
  expect(assets.fetch).not.toHaveBeenCalled();
});

it('entrega somente assets com extensão pública e preserva HEAD', async () => {
  const upstream = transport();
  assets.fetch.mockResolvedValue(new Response(null, { status: 200 }));
  expect((await worker.fetch(request('/main.js', 'HEAD'), env)).status).toBe(200);
  expect(assets.fetch.mock.calls[0][0].method).toBe('HEAD');
  expect(upstream).not.toHaveBeenCalled();
});

it('recusa caminhos de asset com authority aparente em vez de mudar a origem do binding', async () => {
  transport();
  assets.fetch.mockResolvedValue(new Response('fixture', { headers: { 'Content-Type': 'text/javascript' } }));
  const response = await worker.fetch(request('//other/main.js'), env);
  expect(response.status).toBe(404);
  expect(assets.fetch).not.toHaveBeenCalled();
});

it('recusa método de escrita no shell e trata falha do binding de assets sem vazar detalhes', async () => {
  transport();
  expect((await worker.fetch(request('/nova', 'POST', ''), env)).status).toBe(405);
  assets.fetch.mockRejectedValue(new Error('private asset fixture'));
  const response = await worker.fetch(request('/nova'), env);
  expect(response.status).toBe(503);
  expect(await response.text()).not.toContain('private asset fixture');
});

it('recusa Location externo, múltiplos cookies e comprimento inválido', async () => {
  const upstream = transport(new Response(null, { status: 201, headers: { Location: apiOrigin + '/transacoes/fixture' } }));
  expect((await worker.fetch(request('/auth/csrf'), env)).status).toBe(502);
  const duplicate = Response.json({ token: 'fixture' });
  duplicate.headers.append('Set-Cookie', 'JSESSIONID=a; Secure; HttpOnly; Path=/; SameSite=Lax');
  duplicate.headers.append('Set-Cookie', 'JSESSIONID=b; Secure; HttpOnly; Path=/; SameSite=Lax');
  upstream.mockResolvedValue(duplicate);
  expect((await worker.fetch(request('/auth/csrf'), env)).status).toBe(502);
  expect((await worker.fetch(request('/auth/csrf', 'GET', undefined, { 'Content-Length': 'unknown' }), env)).status).toBe(400);
});

it('cancela leitura lenta de resposta e corpo de entrada no mesmo orçamento', async () => {
  vi.useFakeTimers();
  const cancelled = vi.fn();
  transport(new Response(new ReadableStream({ cancel: cancelled })));
  const response = worker.fetch(request('/auth/csrf'), env);
  await vi.advanceTimersByTimeAsync(7000);
  expect((await response).status).toBe(504);
  expect(cancelled).toHaveBeenCalledOnce();

  const upstream = transport();
  const incoming = new Request(publicOrigin + '/transacoes', { method: 'POST',
    headers: { Origin: publicOrigin, 'Content-Type': 'application/json' },
    body: new ReadableStream(), duplex: 'half'
  } as RequestInit & { duplex: string });
  const slow = worker.fetch(incoming, env);
  await vi.advanceTimersByTimeAsync(7000);
  expect((await slow).status).toBe(504);
  expect(upstream).not.toHaveBeenCalled();
});

const billingEnv: PublicDemoEnv = { ...env, PUBLIC_PROFILE: 'billing' };

it.each([
  ['/transacoes', 'POST', '{"valor":"1.00","moeda":"BRL"}'],
  ['/transacoes/11111111-1111-4111-8111-111111111111', 'GET', undefined],
  ['/nova', 'GET', undefined],
  ['/consultar', 'GET', undefined]
])('perfil público de cobranças fecha o simulador legado: %s %s', async (path, method, body) => {
  const upstream = transport();
  const response = await worker.fetch(request(path, method, body,
    body ? {'Content-Type': 'application/json'} : {}), billingEnv);
  expect(response.status).toBe(404);
  expect(upstream).not.toHaveBeenCalled();
  expect(assets.fetch).not.toHaveBeenCalled();
});

it('perfil público de cobranças mantém sessão, clientes e telas financeiras', async () => {
  const upstream = transport(Response.json({google: false}));
  expect((await worker.fetch(request('/auth/metodos'), billingEnv)).status).toBe(200);
  expect(upstream).toHaveBeenCalledTimes(1);
  assets.fetch.mockResolvedValue(new Response('<html></html>', {headers: {'Content-Type': 'text/html'}}));
  expect((await worker.fetch(request('/financeiro/cobrancas'), billingEnv)).status).toBe(200);
});

it('acorda a API pelo agendamento com a credencial do proxy, sem expor resposta', async () => {
  const upstream = transport(Response.json({google: true}));
  const pending: Promise<unknown>[] = [];
  await worker.scheduled({} as ScheduledController, env, {waitUntil: (p: Promise<unknown>) => { pending.push(p); }});
  await Promise.all(pending);
  expect(upstream).toHaveBeenCalledTimes(1);
  const wake = upstream.mock.calls[0][0] as Request;
  expect(wake.url).toBe(apiOrigin + '/auth/metodos');
  expect(wake.method).toBe('GET');
  expect(wake.headers.get('X-CredPay-Origin')).toBe(originToken);
});

it('não chama nada no agendamento sem origem ou credencial válidas', async () => {
  const upstream = transport();
  for (const broken of [{...env, API_ORIGIN: 'http://api.example.invalid'}, {...env, API_ORIGIN_TOKEN: 'curto'}]) {
    const pending: Promise<unknown>[] = [];
    await worker.scheduled({} as ScheduledController, broken, {waitUntil: (p: Promise<unknown>) => { pending.push(p); }});
    await Promise.all(pending);
  }
  expect(upstream).not.toHaveBeenCalled();
});

it('agenda o despertar da API a cada cinco minutos na publicação', async () => {
  const {readFileSync} = await import('node:fs');
  const config = JSON.parse(readFileSync('wrangler.jsonc', 'utf8').replace(/^\s*\/\/.*$/gm, ''));
  expect(config.triggers?.crons).toEqual(['*/5 * * * *']);
});

it('serve a política de privacidade pública sem acessar a API', async () => {
  const upstream = transport();
  assets.fetch.mockResolvedValue(new Response('<html></html>', { headers: { 'Content-Type': 'text/html' } }));
  const response = await worker.fetch(request('/privacidade'), env);
  expect(response.status).toBe(200);
  expect(response.headers.get('Cache-Control')).toBe('no-store');
  expect(upstream).not.toHaveBeenCalled();
});

it('aceita somente GET no resumo financeiro', async () => {
  const upstream=transport();
  const response=await worker.fetch(request('/cobrancas/resumo','POST','{}',{'Content-Type':'application/json'}),env);
  expect(response.status).toBe(405);
  expect(response.headers.get('Allow')).toBe('GET');
  expect(upstream).not.toHaveBeenCalled();
});

const cancelPath='/cobrancas/11111111-1111-4111-8111-111111111111/cancelamento';

it('encaminha cancelamento com corpo vazio, sessão e CSRF', async () => {
  const body='{"situacao":"CANCELADA","valor":80.00}';
  const upstream=transport(new Response(body));
  const response=await worker.fetch(request(cancelPath,'POST','{}',{'Content-Type':'application/json',
    'X-CSRF-TOKEN':'csrf-ensaio','X-CredPay-Conta':'conta-ensaio',Cookie:'JSESSIONID=fixture'}),env);
  expect(response.status).toBe(200);
  expect(await response.text()).toBe(body);
  const forwarded=upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin+cancelPath);
  expect(await forwarded.text()).toBe('{}');
  expect(forwarded.headers.get('X-CSRF-TOKEN')).toBe('csrf-ensaio');
});

it('cancelamento aceita só POST com JSON e sem query', async () => {
  const upstream=transport();
  const get=await worker.fetch(request(cancelPath),env);
  expect(get.status).toBe(405); expect(get.headers.get('Allow')).toBe('POST');
  expect((await worker.fetch(request(cancelPath+'?motivo=x','POST','{}',{'Content-Type':'application/json'}),env)).status).toBe(400);
  expect((await worker.fetch(request(cancelPath,'POST','{}',{'Content-Type':'text/plain'}),env)).status).toBe(415);
  expect((await worker.fetch(request('/cobrancas/1-1-1-1-1/cancelamento','POST','{}',{'Content-Type':'application/json'}),env)).status).toBe(404);
  expect(upstream).not.toHaveBeenCalled();
});

it('encaminha a lista de canceladas', async () => {
  const upstream=transport(new Response('{"itens":[],"proximo":null}'));
  const response=await worker.fetch(request('/cobrancas?situacao=CANCELADA','GET',undefined,{Cookie:'JSESSIONID=fixture'}),env);
  expect(response.status).toBe(200);
  expect((upstream.mock.calls[0][0] as Request).url).toBe(apiOrigin+'/cobrancas?situacao=CANCELADA');
});

it('encaminha alteração de cobrança só por POST JSON sem query', async () => {
  const path='/cobrancas/11111111-1111-4111-8111-111111111111/alteracao';
  const body='{"descricao":"Serviço trimestral","valor":12345678901234567.80,"vencimento":"2026-12-20"}';
  const upstream=transport(new Response('{"valor":12345678901234567.80}'));
  const response=await worker.fetch(request(path,'POST',body,{'Content-Type':'application/json',
    'X-CSRF-TOKEN':'csrf-ensaio',Cookie:'JSESSIONID=fixture'}),env);
  expect(response.status).toBe(200);
  expect(await response.text()).toBe('{"valor":12345678901234567.80}');
  const forwarded=upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin+path);
  expect(await forwarded.text()).toBe(body);
  upstream.mockClear();
  expect((await worker.fetch(request(path),env)).status).toBe(405);
  expect((await worker.fetch(request(path+'?clienteId=x','POST',body,{'Content-Type':'application/json'}),env)).status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it.each(['/conta/chaves-api','/conta/webhook'])('encaminha consulta e geração em %s só com origem própria', async path => {
  const upstream=transport(Response.json({prefixo:'cp_test_AbCd'}));
  expect((await worker.fetch(request(path),env)).status).toBe(200);
  expect((await worker.fetch(request(path,'POST','{}',{'Content-Type':'application/json','X-CSRF-TOKEN':'csrf-ensaio'}),
    env)).status).toBe(200);
  expect((upstream.mock.calls[1][0] as Request).headers.get('X-CSRF-TOKEN')).toBe('csrf-ensaio');
  upstream.mockClear();
  const recusada=await worker.fetch(request(path,'DELETE'),env);
  expect(recusada.status).toBe(405);
  expect(recusada.headers.get('Allow')).toBe('GET, POST');
  expect((await worker.fetch(request(path+'?x=1'),env)).status).toBe(400);
  expect((await worker.fetch(new Request(publicOrigin+path,{method:'POST',body:'{}'}),env)).status).toBe(403);
  expect(upstream).not.toHaveBeenCalled();
});

it('serve a tela de integrações pelo shell', async () => {
  const upstream=transport();
  assets.fetch.mockResolvedValue(new Response('shell'));
  expect((await worker.fetch(request('/conta/integracoes'),env)).status).toBe(200);
  expect(upstream).not.toHaveBeenCalled();
});

const v1Payment='/v1/pagamentos/11111111-1111-4111-8111-111111111111';
const apiKey='Bearer cp_test_'+'a'.repeat(43);

function serverCall(path: string, method = 'GET', body?: string, extra: Record<string, string> = {}) {
  return new Request(publicOrigin + path, { method, body, headers: { Authorization: apiKey, ...extra } });
}

it('encaminha a API /v1 de outro sistema com Bearer e Idempotency-Key, sem Origin e sem cookie', async () => {
  const upstream=transport(Response.json({id:v1Payment.split('/').at(-1),status:'PENDENTE'},
    {status:202,headers:{Location:v1Payment}}));
  const response=await worker.fetch(serverCall('/v1/pagamentos','POST','{"valor":5000}',{'Content-Type':'application/json',
    'Idempotency-Key':'pedido-1042',Cookie:'JSESSIONID=painel'}),env);
  expect(response.status).toBe(202);
  expect(response.headers.get('Location')).toBe(v1Payment);
  const forwarded=upstream.mock.calls[0][0] as Request;
  expect(forwarded.url).toBe(apiOrigin+'/v1/pagamentos');
  expect(forwarded.headers.get('Authorization')).toBe(apiKey);
  expect(forwarded.headers.get('Idempotency-Key')).toBe('pedido-1042');
  expect(forwarded.headers.get('Cookie')).toBeNull();
  expect(forwarded.headers.get('X-CredPay-Origin')).toBe(originToken);
});

it('consulta e estorna pela /v1; estorno sem corpo não exige Content-Type', async () => {
  const upstream=transport(Response.json({status:'ESTORNADO'}));
  expect((await worker.fetch(serverCall(v1Payment),env)).status).toBe(200);
  expect((await worker.fetch(serverCall(v1Payment+'/estorno','POST'),env)).status).toBe(200);
  expect((upstream.mock.calls[1][0] as Request).url).toBe(apiOrigin+v1Payment+'/estorno');
  upstream.mockClear();
  expect((await worker.fetch(serverCall(v1Payment+'/estorno','POST','{"x":1}',{'Content-Type':'application/json'}),env))
    .status).toBe(400);
  expect(upstream).not.toHaveBeenCalled();
});

it('recusa na /v1 navegador de outro site, método, query e caminho fora do contrato', async () => {
  const upstream=transport();
  expect((await worker.fetch(serverCall(v1Payment,'GET',undefined,{Origin:'https://outro.example.invalid'}),env)).status).toBe(403);
  expect((await worker.fetch(serverCall(v1Payment,'GET',undefined,{'Sec-Fetch-Site':'cross-site'}),env)).status).toBe(403);
  const metodo=await worker.fetch(serverCall('/v1/pagamentos'),env);
  expect(metodo.status).toBe(405);
  expect(metodo.headers.get('Allow')).toBe('POST');
  expect((await worker.fetch(serverCall(v1Payment+'?x=1'),env)).status).toBe(400);
  expect((await worker.fetch(serverCall('/v1/pagamentos/nao-uuid'),env)).status).toBe(404);
  expect((await worker.fetch(serverCall('/v1/outra'),env)).status).toBe(404);
  expect(upstream).not.toHaveBeenCalled();
});

it('não devolve cookie pela /v1 nem repassa Authorization fora dela', async () => {
  transport(new Response('{}',{headers:{'Set-Cookie':'JSESSIONID=x; Path=/; Secure; HttpOnly; SameSite=Lax'}}));
  expect((await worker.fetch(serverCall(v1Payment),env)).status).toBe(502);
  const upstream=transport(Response.json({itens:[],proximo:null}));
  await worker.fetch(serverCall('/clientes'),env);
  expect((upstream.mock.calls[0][0] as Request).headers.get('Authorization')).toBeNull();
});
