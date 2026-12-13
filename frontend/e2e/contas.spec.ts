import { expect, test, type Page, type Route } from '@playwright/test';

const senhaA = process.env['CREDPAY_CI_PASSWORD_A'];
const senhaB = process.env['CREDPAY_CI_PASSWORD_B'];

async function entrar(page: Page, usuario: string, senha: string, legado = false): Promise<void> {
  await expect(page.getByRole('heading', {name: 'Entre na sua conta'})).toBeVisible();
  await page.getByLabel('E-mail ou usuário', {exact: true}).fill(usuario);
  await page.getByLabel('Senha', {exact: true}).fill(senha);
  const login = page.waitForResponse(response => new URL(response.url()).pathname === '/auth/login');
  await page.getByRole('button', {name: 'Entrar', exact: true}).click();
  expect((await login).status()).toBe(204);
  await expect(page.getByRole('heading', {name: 'Cobranças', exact: true})).toBeVisible();
  await expect(page.getByRole('region', {name: 'Totais da conta'})).toBeVisible();
  await page.getByRole('link', {name: 'Clientes', exact: true}).click();
  await expect(page.getByRole('heading', {name: 'Clientes', exact: true})).toBeVisible();
  if (legado) {
    await page.goto('/nova');
    await expect(page.getByRole('heading', {name: 'Nova transação.'})).toBeVisible();
  }
}

async function sair(page: Page): Promise<void> {
  await page.goto('/entrar');
  const logout = page.waitForResponse(response => new URL(response.url()).pathname === '/auth/logout');
  await page.getByRole('button', {name: 'Sair da conta'}).click();
  expect((await logout).status()).toBe(204);
  await expect(page.getByRole('heading', {name: 'Entre na sua conta'})).toBeVisible();
}

async function observarFiltro(page: Page, situacao: 'ABERTA'|'VENCIDA', acao: ()=>Promise<void>) {
  const origin=new URL(page.url()).origin;
  const matches=(url: URL)=>url.origin===origin && url.pathname==='/cobrancas'
    && url.searchParams.get('situacao')===situacao;
  const leituras: {itens:{id:string}[]}[]=[];
  // Observar o mesmo GET evita depender do buffer de corpos do protocolo Chromium.
  await page.route(matches,async route=>{
    expect(route.request().method()).toBe('GET');
    expect(route.request().isNavigationRequest()).toBe(false);
    expect(['xhr','fetch']).toContain(route.request().resourceType());
    const response=await route.fetch({maxRedirects:0,maxRetries:0,timeout:8000});
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toContain('application/json');
    expect(response.headers()['cache-control']).toContain('no-store');
    const body=await response.body();
    leituras.push(JSON.parse(body.toString('utf8')) as {itens:{id:string}[]});
    await route.fulfill({response,body});
  },{times:1});
  const recebida=page.waitForResponse(response=>matches(new URL(response.url())));
  const [response]=await Promise.all([recebida,acao()]);
  expect(response.status()).toBe(200);
  expect(response.request().method()).toBe('GET');
  expect(response.headers()['content-type']).toContain('application/json');
  expect(response.headers()['cache-control']).toContain('no-store');
  expect(leituras).toHaveLength(1);
  return leituras[0]!;
}

// Lê o corpo na própria interceptação. Ler depois com response.json() depende do buffer de corpos
// do protocolo Chromium, que às vezes já descartou o corpo de uma resposta 201 válida.
async function observarCorpo(page: Page, metodo: 'POST', caminho: string, acao: ()=>Promise<void>) {
  const origin=new URL(page.url()).origin;
  const matches=(url: URL)=>url.origin===origin && url.pathname===caminho;
  const textos: string[]=[];
  const handler=async (route: Route)=>{
    if (route.request().method()!==metodo) return route.fallback();
    const response=await route.fetch({maxRedirects:0,maxRetries:0,timeout:8000});
    const body=await response.body();
    textos.push(body.toString('utf8'));
    await route.fulfill({response,body});
  };
  await page.route(matches,handler);
  try {
    const recebida=page.waitForResponse(response=>response.request().method()===metodo
      && matches(new URL(response.url())));
    const [response]=await Promise.all([recebida,acao()]);
    expect(textos).toHaveLength(1);
    return {response,texto:textos[0]!};
  } finally { await page.unroute(matches,handler); }
}

test('cadastro por e-mail cria conta vazia e recupera clientes após reentrada', async ({page}, testInfo) => {
  if (!senhaA) throw new Error('A senha descartável do ensaio não foi preparada.');
  const email = 'cadastro-' + testInfo.project.name + '-' + crypto.randomUUID() + '@example.com';
  const nomeCliente = 'Cliente do cadastro ' + testInfo.project.name;
  await test.step('cadastrar por e-mail sem Google', async () => {
    await page.goto('/entrar');
    await page.getByRole('link', {name: 'Criar conta com e-mail', exact: true}).click();
    await page.getByLabel('E-mail', {exact: true}).fill(email);
    await page.getByLabel('Senha', {exact: true}).fill(senhaA);
    await page.getByLabel('Confirme a senha', {exact: true}).fill(senhaA);
    const registration = page.waitForResponse(response => new URL(response.url()).pathname === '/auth/registro');
    await page.getByRole('button', {name: 'Criar minha conta', exact: true}).click();
    expect((await registration).status()).toBe(202);
    await expect(page.getByRole('heading', {name: 'Continue para entrar'})).toBeVisible();
    expect((await page.request.get('/auth/sessao')).status()).toBe(401);
  });
  await test.step('entrar na conta vazia e cadastrar um cliente', async () => {
    await page.getByRole('link', {name: 'Ir para entrar', exact: true}).click();
    await entrar(page, email, senhaA);
    await expect(page.getByRole('heading', {name: 'Nenhum cliente cadastrado.'})).toBeVisible();
    await page.getByLabel('Nome do cliente', {exact: true}).fill(nomeCliente);
    const created = page.waitForResponse(response => response.request().method() === 'POST'
      && new URL(response.url()).pathname === '/clientes');
    await page.getByRole('button', {name: 'Cadastrar cliente', exact: true}).click();
    expect((await created).status()).toBe(201);
    await expect(page.getByRole('list', {name: 'Clientes da sua conta'})).toContainText(nomeCliente);
  });
  await test.step('sair e reentrar na mesma conta preserva o cliente', async () => {
    await sair(page);
    await entrar(page, email.toUpperCase(), senhaA);
    await expect(page.getByRole('list', {name: 'Clientes da sua conta'})).toContainText(nomeCliente);
    expect(await page.locator('body').evaluate(body => body.scrollWidth <= document.documentElement.clientWidth)).toBe(true);
  });
});

test('duas contas isolam cadastro e consulta de clientes', async ({page}, testInfo) => {
  if (!senhaA || !senhaB) throw new Error('As contas descartáveis do ensaio não foram preparadas.');
  let posts = 0;
  let clienteId = '';
  const nomeCliente = 'Cliente Exemplo ' + testInfo.project.name;
  page.on('request', request => {
    if (request.method() === 'POST' && new URL(request.url()).pathname === '/clientes') posts++;
  });
  await test.step('cadastrar e consultar cliente com a conta A', async () => {
    await test.step('entrar na conta A para cadastrar cliente', async () => {
      await page.goto('/cadastros/clientes');
      await entrar(page, 'conta-ci-a', senhaA);
    });
    await test.step('abrir a página de clientes autenticada', async () => {
      await page.getByRole('link', {name: 'Clientes', exact: true}).click();
      await expect(page.getByRole('heading', {name: 'Clientes', exact: true})).toBeVisible();
    });
    await test.step('enviar cliente e confirmar resposta de criação', async () => {
      await page.getByLabel('Nome do cliente', {exact: true}).fill(nomeCliente);
      const {response, texto} = await observarCorpo(page, 'POST', '/clientes',
        () => page.getByRole('button', {name: 'Cadastrar cliente', exact: true}).click());
      expect(response.status()).toBe(201);
      clienteId = (JSON.parse(texto) as {id: string}).id;
      await expect(page.getByText('Cliente cadastrado', {exact: true})).toBeVisible();
    });
    const list = page.getByRole('list', {name: 'Clientes da sua conta'});
    await test.step('confirmar cliente na lista da conta', async () => {
      await expect(list).toContainText(nomeCliente);
    });
    await test.step('consultar cliente por identificador', async () => {
      const query = page.waitForResponse(response => new URL(response.url()).pathname === '/clientes/' + clienteId);
      await list.getByRole('button', {name: 'Ver cadastro de ' + nomeCliente, exact: true}).click();
      expect((await query).status()).toBe(200);
      await expect(page.getByRole('heading', {name: 'Cadastro do cliente'})).toBeVisible();
    });
  });
  await test.step('recarregar preserva o cadastro sem outro POST', async () => {
    await page.reload();
    await expect(page.getByRole('list', {name: 'Clientes da sua conta'})).toContainText(nomeCliente);
    expect(posts).toBe(1);
  });
  await test.step('a conta B não encontra o cliente de A', async () => {
    await sair(page);
    await entrar(page, 'conta-ci-b', senhaB);
    await page.getByRole('link', {name: 'Clientes', exact: true}).click();
    await expect(page.getByRole('heading', {name: 'Nenhum cliente cadastrado.'})).toBeVisible();
    await expect(page.getByText(nomeCliente, {exact: true})).toHaveCount(0);
    expect((await page.request.get('/clientes/' + clienteId)).status()).toBe(404);
  });
});

test('cobrança preserva pedido após resposta perdida e isola a recuperação por conta', async ({page},testInfo)=>{
  if (!senhaA || !senhaB) throw new Error('As contas descartáveis do ensaio não foram preparadas.');
  const nome='Cliente Cobrança '+testInfo.project.name;
  const email='cobranca-'+testInfo.project.name+'-'+crypto.randomUUID()+'@example.com';
  const vencimento=new Date(Date.now()-48*60*60*1000).toISOString().slice(0,10);
  let cobrancaId='';
  let instanteOriginal='';
  const recebimentos: (string|null)[]=[];
  const requests: {key:string|undefined,body:string|null}[]=[];
  page.on('request',request=>{
    if (request.method()==='POST' && new URL(request.url()).pathname==='/cobrancas') {
      requests.push({key:request.headers()['idempotency-key'],body:request.postData()});
    }
    if (request.method()==='POST' && new URL(request.url()).pathname.endsWith('/recebimento')) {
      recebimentos.push(request.postData());
    }
  });
  await test.step('cadastrar conta própria para a jornada financeira',async()=>{
    await page.goto('/entrar');
    await page.getByRole('link',{name:'Criar conta com e-mail',exact:true}).click();
    await page.getByLabel('E-mail',{exact:true}).fill(email);
    await page.getByLabel('Senha',{exact:true}).fill(senhaA);
    await page.getByLabel('Confirme a senha',{exact:true}).fill(senhaA);
    const cadastro=page.waitForResponse(response=>new URL(response.url()).pathname==='/auth/registro');
    await page.getByRole('button',{name:'Criar minha conta',exact:true}).click();
    expect((await cadastro).status()).toBe(202);
    await page.getByRole('link',{name:'Ir para entrar',exact:true}).click();
    await entrar(page,email,senhaA);
    await expect(page.getByRole('heading',{name:'Nenhum cliente cadastrado.'})).toBeVisible();
  });
  await test.step('cadastrar cliente e abrir nova cobrança',async()=>{
    await page.getByLabel('Nome do cliente',{exact:true}).fill(nome);
    const created=page.waitForResponse(response=>response.request().method()==='POST'
      && new URL(response.url()).pathname==='/clientes');
    await page.getByRole('button',{name:'Cadastrar cliente',exact:true}).click();
    expect((await created).status()).toBe(201);
    await expect(page.getByRole('list',{name:'Clientes da sua conta'})).toContainText(nome);
    await page.getByRole('link',{name:'Cobranças',exact:true}).click();
    await page.getByRole('link',{name:'Nova cobrança',exact:true}).click();
    await expect(page.getByRole('heading',{name:'Nova cobrança',exact:true})).toBeVisible();
    await page.getByLabel('Cliente',{exact:true}).selectOption({label:nome});
    await page.getByLabel('Descrição',{exact:true}).fill('Serviço mensal');
    await page.getByLabel('Valor da cobrança',{exact:true}).fill('250,10');
    await page.getByLabel('Vencimento',{exact:true}).fill(vencimento);
  });
  await test.step('confirmar no backend e perder a primeira resposta no navegador',async()=>{
    await page.route('**/cobrancas',async route=>{
      const response=await route.fetch();
      expect(response.status()).toBe(201);
      await route.abort('failed');
    });
    await page.getByRole('button',{name:'Criar cobrança',exact:true}).click();
    await expect(page.getByRole('alert')).toContainText('Não foi possível confirmar a cobrança');
    expect(requests.length).toBe(1);
    await page.unroute('**/cobrancas');
  });
  await test.step('recarregar e reenviar exatamente o pedido original',async()=>{
    await page.reload();
    await expect(page.getByText('Pedido recuperado desta aba.',{exact:false})).toBeVisible();
    const {response:resposta,texto}=await observarCorpo(page,'POST','/cobrancas',
      ()=>page.getByRole('button',{name:'Tentar confirmar novamente',exact:true}).click());
    expect(resposta.status()).toBe(201);
    cobrancaId=(JSON.parse(texto) as {id:string}).id;
    await expect(page.getByRole('heading',{name:'Cobrança criada',exact:true})).toBeVisible();
    expect(requests.length).toBe(2);
    expect(requests[0].key===requests[1].key).toBe(true);
    expect(requests[0].body===requests[1].body).toBe(true);
    await page.reload();
    await expect(page.getByRole('heading',{name:'Cobrança criada',exact:true})).toBeVisible();
    expect(requests.length).toBe(2);
  });
  await test.step('consultar cobrança persistida, recarregar e filtrar situações',async()=>{
    const consulta=page.waitForResponse(response=>new URL(response.url()).pathname==='/cobrancas/'+cobrancaId);
    await page.getByRole('link',{name:'Ver cobrança',exact:true}).click();
    expect((await consulta).status()).toBe(200);
    await expect(page.getByRole('heading',{name:'Detalhe da cobrança',exact:true})).toBeVisible();
    await expect(page.getByRole('heading',{name:nome,exact:true})).toBeVisible();
    await expect(page.getByText('R$ 250,10',{exact:true})).toBeVisible();
    await expect(page.getByText('Vencida',{exact:true})).toBeVisible();
    await page.reload();
    await expect(page.getByRole('heading',{name:nome,exact:true})).toBeVisible();
    await page.getByRole('link',{name:'Voltar para cobranças',exact:false}).click();
    const lista=page.getByRole('list',{name:'Resultado da consulta',exact:true});
    await expect(lista).toContainText(nome);
    await page.getByRole('button',{name:'Vencidas',exact:true}).click();
    await expect(lista).toContainText(nome);
    await page.getByRole('button',{name:'Pagas',exact:true}).click();
    await expect(page.getByRole('heading',{name:'Nenhum recebimento registrado',exact:true})).toBeVisible();
    expect(requests.length).toBe(2);
    expect(await page.locator('body').evaluate(body=>body.scrollWidth<=document.documentElement.clientWidth)).toBe(true);
  });
  await test.step('registrar recebimento e perder somente a resposta após commit',async()=>{
    await page.getByRole('button',{name:'Em aberto',exact:true}).click();
    const lista=page.getByRole('list',{name:'Resultado da consulta',exact:true});
    await expect(lista).toContainText(nome);
    await lista.getByRole('link',{name:'Ver cobrança de '+nome,exact:true}).click();
    await page.getByLabel('Data do recebimento',{exact:true}).fill(vencimento);
    await page.getByRole('checkbox',{name:'Confirmo que recebi o valor integral de R$ 250,10',exact:true}).check();
    const caminho='**/cobrancas/'+cobrancaId+'/recebimento';
    await page.route(caminho,async route=>{
      const response=await route.fetch();
      expect(response.status()).toBe(200);
      const dados=await response.json() as {recebimento:{registradoEm:string}};
      instanteOriginal=dados.recebimento.registradoEm;
      await route.abort('failed');
    });
    await page.getByRole('button',{name:'Registrar recebimento',exact:true}).click();
    await expect(page.getByRole('alert')).toContainText('Não foi possível confirmar o recebimento.');
    expect(recebimentos.length).toBe(1);
    await page.unroute(caminho);
  });
  await test.step('repetir recebimento preserva a data e o instante, reload não grava novamente',async()=>{
    const {response,texto}=await observarCorpo(page,'POST','/cobrancas/'+cobrancaId+'/recebimento',
      ()=>page.getByRole('button',{name:'Tentar registrar novamente',exact:true}).click());
    expect(response.status()).toBe(200);
    const dados=JSON.parse(texto) as {situacao:string,recebimento:{dataRecebimento:string,registradoEm:string}};
    expect(dados.situacao).toBe('PAGA');
    expect(dados.recebimento.dataRecebimento===vencimento).toBe(true);
    expect(dados.recebimento.registradoEm===instanteOriginal).toBe(true);
    expect(recebimentos.length).toBe(2);
    expect(recebimentos[0]===recebimentos[1]).toBe(true);
    await expect(page.getByRole('heading',{name:'Recebimento informado manualmente',exact:true})).toBeVisible();
    await page.reload();
    await expect(page.getByRole('heading',{name:'Recebimento informado manualmente',exact:true})).toBeVisible();
    await expect(page.getByRole('button',{name:'Registrar recebimento',exact:true})).toHaveCount(0);
    expect(recebimentos.length).toBe(2);
    expect(requests.length).toBe(2);
  });
  await test.step('cobrança recebida aparece em pagas e sai de abertas e vencidas',async()=>{
    const abertasDados=await observarFiltro(page,'ABERTA',()=>
      page.getByRole('link',{name:'Voltar para cobranças',exact:false}).click());
    await test.step('confirmar ausência da cobrança recebida na resposta de abertas',async()=>{
      expect(abertasDados.itens.some(item=>item.id===cobrancaId)).toBe(false);
    });
    await expect(page.getByText(nome,{exact:true})).toHaveCount(0);
    await expect(page.getByRole('heading',{name:'Nenhuma cobrança em aberto',exact:true})).toBeVisible();
    await page.getByRole('button',{name:'Pagas',exact:true}).click();
    await expect(page.getByRole('list',{name:'Resultado da consulta',exact:true})).toContainText(nome);
    const vencidasDados=await observarFiltro(page,'VENCIDA',()=>
      page.getByRole('button',{name:'Vencidas',exact:true}).click());
    expect(vencidasDados.itens.some(item=>item.id===cobrancaId)).toBe(false);
    await expect(page.getByText(nome,{exact:true})).toHaveCount(0);
    await expect(page.getByRole('heading',{name:'Nenhuma cobrança vencida',exact:true})).toBeVisible();
    expect(await page.locator('body').evaluate(body=>body.scrollWidth<=document.documentElement.clientWidth)).toBe(true);
  });
  await test.step('outra conta não recupera cliente nem pedido anterior',async()=>{
    await sair(page); await entrar(page,'conta-ci-b',senhaB);
    await page.getByRole('link',{name:'Cobranças',exact:true}).click();
    await expect(page.getByRole('heading',{name:'Nenhuma cobrança em aberto',exact:true})).toBeVisible();
    expect((await page.request.get('/cobrancas/'+cobrancaId)).status()).toBe(404);
    const alheia=page.waitForResponse(response=>new URL(response.url()).pathname==='/cobrancas/'+cobrancaId);
    await page.goto('/financeiro/cobrancas/'+cobrancaId);
    expect((await alheia).status()).toBe(404);
    await expect(page.getByRole('alert')).toContainText('Cobrança não encontrada.');
    await expect(page.getByLabel('Data do recebimento',{exact:true})).toHaveCount(0);
    await page.getByRole('link',{name:'Cobranças',exact:true}).click();
    await page.getByRole('link',{name:'Nova cobrança',exact:true}).click();
    await expect(page.getByRole('heading',{name:'Nova cobrança',exact:true})).toBeVisible();
    await expect(page.getByRole('option',{name:nome,exact:true})).toHaveCount(0);
    await expect(page.getByRole('heading',{name:'Cobrança criada',exact:true})).toHaveCount(0);
    await expect(page.getByRole('button',{name:'Criar cobrança',exact:true})).toBeVisible();
  });
});

test('duas contas isolam sessão, consulta e recibo na mesma aba', async ({page, context}) => {
  if (!senhaA || !senhaB) throw new Error('As contas descartáveis do ensaio não foram preparadas.');
  let posts = 0;
  let id = '';
  page.on('request', request => {
    if (request.method() === 'POST' && new URL(request.url()).pathname === '/transacoes') posts++;
  });

  await test.step('autenticar A, criar e acompanhar a aprovação real', async () => {
    await page.goto('/nova');
    await entrar(page, 'conta-ci-a', senhaA, true);
    await page.getByRole('textbox', {name: 'Valor da transação'}).fill('50,001');
    const created = page.waitForResponse(response => response.request().method() === 'POST'
      && new URL(response.url()).pathname === '/transacoes');
    await page.getByRole('button', {name: 'Criar transação', exact: true}).click();
    expect((await created).status()).toBe(201);
    await expect(page.getByRole('link', {name: 'Acompanhar transação'})).toBeVisible();
    id = await page.locator('code').innerText();
    await page.getByRole('link', {name: 'Acompanhar transação'}).click();
    await expect(page.getByText('APROVADA', {exact: true})).toBeVisible();
    await expect(page.locator('code')).toHaveText(id);
  });

  await test.step('encerrar A em outra aba e confirmar a saída na primeira', async () => {
    const outra = await context.newPage();
    try {
      await sair(outra);
      await expect(page).toHaveURL(/\/entrar$/);
      await expect(page.getByRole('region', {name: 'Resultado da transação'})).toHaveCount(0);
    } finally {
      await outra.close();
    }
  });

  await test.step('autenticar B e recusar o UUID e o recibo de A', async () => {
    await entrar(page, 'conta-ci-b', senhaB, true);
    await expect(page.getByText('Intenção recuperada desta aba', {exact: true})).toHaveCount(0);
    await expect(page.getByRole('region', {name: 'Resultado da transação'})).toHaveCount(0);
    const denied = page.waitForResponse(response => new URL(response.url()).pathname === '/transacoes/' + id);
    await page.goto('/consultar?id=' + id);
    expect((await denied).status()).toBe(404);
    await expect(page.getByRole('alert')).toContainText('Transação não encontrada');
  });

  await test.step('retomar o recibo de A sem outro POST', async () => {
    await sair(page);
    await entrar(page, 'conta-ci-a', senhaA, true);
    await expect(page.getByText('Intenção recuperada desta aba', {exact: true})).toBeVisible();
    await expect(page.locator('code')).toHaveText(id);
    expect(posts).toBe(1);
  });
});
