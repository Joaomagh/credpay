# Entrada pública candidata

Preparação de código, **sem deploy ou URL pública**. APT foi remediado na PR239; os achados do PostgreSQL e os aceites do [plano público](../../docs/PUBLIC_DEMO_PLAN.md) continuam bloqueando a publicação. Nenhuma conta, DNS, certificado público ou serviço externo foi criado.

O módulo `worker.ts` serve os shells Angular declarados, incluindo `/criar-conta`, `/cadastros/clientes` e `/financeiro/cobrancas/nova`. A allowlist exata inclui autenticação/Google, clientes, transações legadas e POST/cobrancas; a criação preserva Location relativo com UUID. C03 acrescenta GET/cobrancas e GET/cobrancas/{id}, além dos shells /financeiro/cobrancas e /financeiro/cobrancas/{id}. Métodos divergentes devolvem405; queries são recusadas, salvo contratos restritos de paginação de clientes, filtros de consulta financeira e retorno Google. POST/cobrancas continua sem query; coleções informam Allow: GET, POST em método divergente. Rotas administrativas, arquivos privados e mapas de fontes não são encaminhados. Assets aceitam somente as extensões declaradas no módulo, dentro do bundle.

`API_ORIGIN` exige uma origem HTTPS/DNS configurada pelo responsável, sem credenciais, caminho, query, fragmento ou porta alternativa. Valor ausente/inválido ou a própria origem do console devolvem503 sem fetch. Isso valida sintaxe e configuração; **não comprova propriedade do DNS, isolamento de rede ou allowlist de egress**. O destino ainda precisa de revisão, TLS válido e proteção contra acesso direto indevido.

`API_ORIGIN_TOKEN` é um binding secreto exclusivo do Worker, com43..128caracteres base64url. Deve corresponder a `CREDPAY_ORIGIN_TOKEN` no backend. Não pertence a `vars`, ao bundle Angular, ao navegador ou ao Git; ausência/formato inválido devolvem503 semfetch. O Worker injeta `X-CredPay-Origin`, descartando qualquer valor enviado pelo cliente, e não devolve esse header. O perfil backend `public-demo` exige TLS real e header único, com comparação constante, antes deCSRF/cotas. `.wrangler` e `.dev.vars*` estão ignorados; nenhum desses estados ou segredo real foi criado. Provisionamento/rotação no destino continuam pendentes.

POST exige `Origin` exatamente igual à origem pública; a API recusa `Sec-Fetch-Site: cross-site`. Isso complementa autenticação e CSRF do servidor. Encaminhamos somente `JSESSIONID`, chave idempotente, CSRF, conta esperada e cabeçalhos de conteúdo. Authorization e cabeçalhos de encaminhamento do cliente são descartados. Dinheiro atravessa como bytes, sem conversão numérica.

C04 acrescenta exclusivamente POST `/cobrancas/{id}/recebimento`, sem query e com UUID canônico. Mantém sessão/CSRF/Origin, entrada8KiB, resposta32KiB, cancelamento e no-store. A cobrança é a chave natural; essa operação não exige Idempotency-Key e não amplia métodos, Location ou rotas administrativas. Testes atuais:134 contratos Node e10 no runtime local do fornecedor, com upstream controlado; não equivalem ao destino publicado.

Cada operação de API tem orçamento total de7segundos, incluindo leitura da entrada, fetch e resposta, com cancelamento/HTTP504. Entrada de8KiB e resposta de32KiB são limites de bytes, também sem Content-Length. Somente GET/cobrancas admite64KiB: até20 itens com nomes/descrições Unicode e histórico podem exceder32KiB. Detalhe e demais respostas preservam o limite anterior. Não aceitamos entrada comprimida; pedimos resposta identity e recusamos outra codificação. Redirects são recusados sem seguir Location. Fetch usa `cache: no-store`; respostas da API usam `Cache-Control: no-store`. Falhas têm mensagem fixa, sem detalhes de infraestrutura ou logs de cabeçalhos/corpos.

O servidor precisa emitir `JSESSIONID` host-only com `Secure`, `HttpOnly`, `Path=/` e `SameSite=Lax`, inclusive na exclusão. Cookies divergentes são recusados, sem reescrita. O perfil HTTP local padrão **não é a configuração pública**. O perfil `public-demo` agrupa `sessao-demo`, exige PKCS12 em arquivo local/HTTPS, recusa configuração insegura antes de instanciar o servidor e separa management em loopback. A sessão tem prazo absoluto15min desde login, inclusive com polling; expirada/futura/sem início válido retorna401 e exclui o cookie seguro. Login/logout/expiração em HTTPS real estão em validação noCI; retenção, provisão de visitantes, limites no destino e operação externa continuam pendentes.

## Conferir sem publicar

Na pasta `frontend`, com o runtime já fixado:

```powershell
npm.cmd run check:edge
npm.cmd run test:edge
npm.cmd run build -- --configuration production,contas
npm.cmd run test:worker
```

Os134testes usam Request/Response/Streams reais do Node24, com fetch e assets controlados na fronteira. Não acessam rede, Docker ou contas. A cobertura V8 real em `coverage/edge/lcov.info` é validada/projetada para o Sonar preservando os hits. Isso não executa Workers, não comprova certificado/cookie no navegador e não substitui smoke externo ou revisão manual com backend real.

Depois do build, dez testes separados executam o Worker no runtime local de testes do fornecedor, com o binding de assets apontando ao bundle Angular produzido. Conferem shells, consultas financeiras e POST de recebimento, recusa da API sem configuração, bloqueio de rota interna/método de escrita e encaminhamento de cookie seguro com upstream fictício. A configuração de exemplo mantém `API_ORIGIN` vazia, sem token real ou rede externa; o teste de upstream usa apenas resposta controlada na fronteira. Isso confirma compatibilidade local das APIs de Workers, sem reproduzir DNS, TLS público, cota global, autenticação/retencão do destino ou isolamento do ambiente hospedado. Dependências de teste, integridades e limites em [baseline](../../docs/frontend/BASELINE.md).

`wrangler.example.jsonc` é um modelo revisável, sem instalação de Wrangler ou comando de deploy. Aponta exclusivamente para `dist/console/browser`, mantém API_ORIGIN vazia e URLs de preview/workers.dev desabilitadas. `run_worker_first: true` impede que navegação transforme API em HTML; somente as rotas declaradas do console e detalhes financeiros com UUID canônico recebem o shell. Toda requisição, inclusive asset, invoca o Worker e participa da franquia. Confirmar limites gratuitos e medir CPU no runtime antes da adoção. Não copiar `.env`, `.local`, checkout ou mapas de fontes para assets.

Fontes oficiais consultadas06/11: [roteamento](https://developers.cloudflare.com/workers/static-assets/routing/worker-script/), [SPA/navegação](https://developers.cloudflare.com/workers/static-assets/routing/single-page-application/), [fetch/cache](https://developers.cloudflare.com/workers/runtime-apis/fetch/), [Set-Cookie](https://developers.cloudflare.com/workers/runtime-apis/headers/).

`PUBLIC_PROFILE=billing` (definido em `wrangler.jsonc`) publica somente cobranças: `/transacoes`, `/transacoes/{id}`, `/nova` e `/consultar` devolvem404 sem fetch nem asset. Sem a variável, o comportamento acima permanece para o Compose/CI. Publicação gratuita em [DEPLOY.md](../../docs/DEPLOY.md).
