# Preparação do frontend Angular

Estado em22/10/2026: baseline registrada antes de instalar dependências. João reiterou interesse no frontend e completou a primeira demo Compose do backend. Baseline inicialmente registrada antes de qualquer download; a implementação solicitada por João está agora em frontend/, com verificações locais registradas em spec9.127. Não representa fechamento da v1 do backend.

## Necessidade concreta

O recorte de [FRONTEND_BRIEF.md](../FRONTEND_BRIEF.md) é criar e consultar transações reais em duas telas responsivas. As referências Stitch permanecem em references/. Não introduzir APIs ou dados inventados para preencher a interface.

João informou inicialmente Node22.11.0 e npm10.9.2. Após instalar manualmente pelo WinGet em22/10, confirmou no PowerShell node --version com v24.22.1 e npm.cmd --version com10.9.2. Ambos atendem aos requisitos registrados para Angular22/CLI. Evidência fornecida por João, sem execução do instalador pelo agente. CLI global não é necessária: ferramentas do frontend serão locais ao projeto, com versões e lockfile. Na preparação inicial nenhuma biblioteca Angular foi baixada; a resolução posterior está fixada no lockfile de frontend/.

## Runtime selecionado

- Node.js24.22.1 LTS/Krypton, atualização de segurança publicada pelo projeto. Metadados oficiais indicam npm11.19.1 incluído; o terminal de João continuou encontrando npm10.9.2 após a atualização. A origem dessa resolução não foi investigada; não é necessário alterar o npm global apenas para igualar a versão incluída no instalador.
- Compatibilidade Angular22: Node^22.22.3, ^24.15.0 ou >=26; TypeScript>=6.0.0<6.1 e RxJS^6.5.3 ou ^7.4.0. Selecionar a linha Node24 mantém uma baseline LTS compatível; não usar22.11 apenas por estar instalada.
- Instalação manual no Windows: pacote WinGet OpenJS.NodeJS.LTS, versão24.22.1, origem winget, instalador wix. Isso atualiza o Node instalado no computador; o agente não executará instalador global.
- Origem oficial x64: https://nodejs.org/dist/v24.22.1/node-v24.22.1-x64.msi; SHA256 `3bda4baf1ee709b33cf920dd633106ddb23951e322bff9c03ec9f64ab8981b01`.
- Se necessário ao build do agente, runtime portátil limitado ao workspace: node-v24.22.1-win-x64.zip; SHA256 `d2046d28c2c3dcd211ac5145c0bf30e2047ef9dfb306693c8c6e2eccd8b95fa5`. Tamanho, caminhos/tipos e hash devem ser verificados antes da extração; o download posterior foi conferido por tamanho/SHA/caminhos e extraído somente em .local/frontend.

Fontes consultadas: [compatibilidade Angular](https://angular.dev/reference/versions), [release Node24.22.1](https://nodejs.org/en/blog/release/v24.22.1), [metadados Node](https://nodejs.org/dist/index.json), [checksums oficiais](https://nodejs.org/dist/v24.22.1/SHASUMS256.txt) e [manifesto WinGet](https://github.com/microsoft/winget-pkgs/blob/master/manifests/o/OpenJS/NodeJS/LTS/24.22.1/OpenJS.NodeJS.LTS.installer.yaml). O SHA foi conciliado entre Node e WinGet; assinatura GPG não foi verificada. Versões fixadas são um corte, não promessa de ausência de vulnerabilidades futuras.

## Ferramentas selecionadas e resolução

Implementação solicitada em22/10: Angular standalone22.2.3 (core/common/compiler/forms/platform-browser/router/compiler-cli), CLI/build22.2.4, TypeScript6.0.3, RxJS7.8.2 e tslib2.8.1. Vitest5.0.5/jsdom30.1.3 exercitam comportamento Angular/HTTP sem servidor Docker; lossless-json4.3.3 preserva números JSON sem converter BigDecimal em ponto flutuante JavaScript. Não adicionamos biblioteca visual: CSS local aplica as referências Stitch. Licenças, engines, peers e integridades publicadas constam em dependencies-baseline.json, consultadas antes da resolução. O lockfile registra também transitivas; auditoria npm e build/testes locais passaram antes da revisão, com repetição Linux comprovada no CI Frontend Angular1/run39879369889 (19testes, tipos, build e audit0). Scripts de instalação ficam desabilitados inicialmente.

A primeira resolução trouxe Vite8.3.0 fixado por @angular/build e npm audit reportou uma ocorrência alta e uma baixa (incluindo propagação ao build). Não houve aceite: override explícito Vite8.3.5, patch da mesma linha, com metadados/integridade consultados antes da atualização. Build/testes e dev server locais passaram com o override; a nova auditoria reportou zero vulnerabilidades. O CI Linux repetiu as verificações com sucesso em Frontend Angular1/run39879369889; gates do SHA final serão conferidos antes da integração. Não usar audit fix --force ou reduzir o scanner.

Runtime do agente: ZIP oficial Node24.22.1 com37.748.064bytes conforme HEAD, limitado a .local/frontend. Validar tamanho/SHA e caminhos antes de extrair; nenhuma instalação global. Essa execução local não comprova sandbox/egress restrito; limitações documentadas continuam aplicáveis.

CI Linux usa a mesma versão Node24.22.1 oficial: node-v24.22.1-linux-x64.tar.xz, SHA256 `6c172a9ab6718f7b801fb5a7bd486af2ee5e32758086a04b84fcce2aa77095e6`, consultado em SHASUMS256 antes de criar o workflow. Checkout reutiliza actions/checkout v7.0.1 fixado no repositório; runtime/cache/configs npm ficam no temporário do runner, sem credencial persistida. Nenhum serviço externo novo ou deploy.

Metadados publicados no registro npm consultados em22/10: @angular/core22.2.3 e @angular/cli22.2.4, ambos exigindo as linhas Node acima. A CLI admite npm>=8. As versões fixadas acima e o lockfile identificam a resolução do primeiro incremento executável; não usar tags latest como identidade persistente.

Não instalar CLI global, contratar serviço, publicar site ou alterar CORS do backend nesta preparação. Os comportamentos implementados seguiram red/green e preservação decimal/idempotência do briefing; a jornada manual no navegador com backend ativo permanece pendente. Baseline de ferramentas não comprova contenção do agente; restrições de trabalho e limites da sandbox continuam documentados separadamente.

Inspeção responsiva no navegador: viewports320/390/1280, sem overflow horizontal nos recortes conferidos; foco visível e validação negativa observados. Não constitui auditoria completa WCAG nem jornada de sucesso com backend ativo. Capturas locais em .local/frontend, sem substituir as referências originais.

## Worker no runtime de teste — baseline antes da instalação (16/11/2026)

Necessidade: os 71 testes do proxy usam APIs Web do Node, mas ainda não exercitam a implementação de Request, Headers, fetch e assets do runtime Workers. Antes de publicar, executar cenários curtos no runtime local do fornecedor, em CI descartável, sem origem real, token real ou deploy. O teste não comprova TLS, DNS, cotas ou contenção de egress do destino.

Pacote candidato de desenvolvimento `@cloudflare/vitest-plugin` 1.8.3, MIT, SRI `sha512-S1Pp6RchJBt4tFyPuTisx8ieOgJ55rjR7Gk/gESwBuytVz9OeuFCYJ7cRo89jjvhNWILPBBv5w+4WmLuKVHYDw==` consultado no registro npm em 16/11. Peer Vitest `^4.1.0 || ^5.0.0` inclui a versão fixada 5.0.5; transitivos declarados: Wrangler 4.163.0, Miniflare 5.20261116.0-beta, esbuild 0.28.2, zod 4.6.6 e cjs-module-lexer 1.2.3. A dependência Miniflare beta e o volume da árvore exigem auditoria/execução antes de aceitar o incremento. Fixar a resolução no lockfile, instalar sem scripts, não instalar Wrangler global nem criar conta. Se a integração exigir baixar código não pinado, modificar segurança do runner ou falhar na auditoria, não integrar.

Tipos de teste candidatos: `@cloudflare/workers-types` 5.20261116.1, MIT OR Apache-2.0, SRI `sha512-bym4dNT9Hnm+goedLTTTH85T6S4wOJJaOpKgk9MlEGU18/JKsChN+wHvSWUAIy5YVSm6LnuaUu3d3N4K0m8Dtg==`. O gerador local do Wrangler produziu um arquivo de 631 KiB; preferir o pacote de tipos versionado para não comitar esse código gerado. Não habilitar Node compatibility no Worker público apenas para o teste.

Referências: [integração oficial Vitest](https://developers.cloudflare.com/workers/testing/vitest-integration/) e [primeiro teste](https://developers.cloudflare.com/workers/testing/vitest-integration/write-your-first-test/). O runtime local é uma aproximação para testes, não o ambiente público de produção.

## Correção transitiva ws — 02/12/2026

O audit completo do Sonar PR256/head e7bb21f recusou HIGH4 propagados de `ws`8.21.0, usado por Miniflare/Wrangler e pelo plugin de testes Workers. [Advisory do mantenedor](https://github.com/websockets/ws/security/advisories/GHSA-37g9-w4hg-h9qr): CVE-2026-140009, exaustão de memória por respostas automáticas Pong; linha8 corrigida em8.23.0. Registrar a baseline npm antes da resolução: MIT, Node>=10, SRI em dependencies-baseline.json. Proposta mínima: override exato8.23.0 na mesma major, preservando versões das ferramentas e audit de todas as dependências, inclusive dev. Rejeitar o downgrade incompatível sugerido por `audit fix --force`. A API do produto não ganha WebSocket por esta mudança; isso não dispensa teste real do runtime local do fornecedor, tipos, testes, build, audit e CI.

## F03 — Navegador real no CI (baseline anterior à resolução)

Necessidade: a jornada real foi provada manualmente, mas faltava regressão automática das telas contra os dois serviços. Adicionar somente em dev @playwright/test/playwright/playwright-core1.64.1 (Apache-2.0, Node>=20), integridades do registro npm em dependencies-baseline.json antes da instalação. Reutiliza Node24.22.1. Chromium oficial correspondente à revisão desse pacote será baixado somente no runner GitHub, com PLAYWRIGHT_BROWSERS_PATH no temporário; não instalar navegador/ferramenta global no computador de João. Manifesto de browsers/revisão deve ser conferido após resolução, antes do download em CI. Sem apt/install-with-deps: usar bibliotecas do runner hospedado e falhar se faltar requisito, sem enfraquecer testes.

Estender Compose CI existente: aplicações/bancos/broker reais da baseline, projeto descartável credpay-ci com cleanup próprio já previsto; navegador aponta só a frontend loopback4300/proxy8080. Rotina exige GitHubActions/CI/projeto próprio, sem deploy ou dados reais. Testes caracterizam comportamentos já existentes (aprovação/rejeição, reload, erro), não criam red artificial nem alteram regra de negócio. Executar descoberta/tipos locais sem lançar navegador; integração real somente no CI. Workers1, retries0, prazos limitados, sem trace/vídeo/screenshot publicados. Reporter deve emitir somente nomes estáticos de cenários/etapas e contagens, nunca corpos, UUIDs ou credenciais. Fontes: https://playwright.dev/docs/ci e https://playwright.dev/docs/test-webserver.

Manifesto playwright-core1.64.1 conferido após npm: Chromium/Headless Shell156.0.8078.4, revisão1248. Somente headless shell será instalado no temporário do CI Ubuntu24.04; SHA independente do arquivo de navegador não foi verificado. Pacotes npm têm SRI no lockfile. Runner/bibliotecas e distribuição do navegador permanecem parte da base de confiança, sem alegação de sandbox/egress do agente. Resolução inicial adicionou3pacotes e audit reportou0.

A checagem estrutural não encontrou tipos Node no projeto anterior; @types/node24.19.2 da linha24/MIT é necessário para tipar configuração/reporter/crypto do teste (não é dependência de produção). Metadados e SRI registrados antes da resolução.
