# CredPay — Tarefas

> Uma frente de implementação. Direção em CREDPAY_PLAN.md; prioridades em docs/BACKLOG.md; evidências em spec.md; quadro em docs/DELIVERY_STATUS.md.

## Último incremento

- C07 integrado na PR250/main df45ca5 após gates verdes no head29c8150: Maven699/0,83 Angular+2 Node,96 contratos Worker+4 runtime, Compose/Flow/imagens/inventários e Sonar89,8%/0 apontamentos novos. Primeiro login Google real local comprovado por João; hospedagem ainda pendente. spec§9.177/9.179.
- C01 integrado na PR248/main e54cd39: clientes por conta, persistência e tela. Houve intermitência posterior no primeiro cenário desktop; três ensaios recentes com instrumentação passaram. Causa não identificada; preservar diagnóstico, sem declarar correção causal.

- C08 local: entrada de produto, Google/cadastro automático, encaminhamento direto a Clientes, sem UUIDs, temas persistidos e margens responsivas.88 Angular+2 Node, build e4 runtime Worker passaram; CI/integracão pendentes. Skill atualizada. Refino visual do botão Google em28/11: glifo sem moldura extra, foco/hover e revisão desktop/celular; testes88+2/build passaram. spec§9.180–9.181.

## Agora

- [x] C09/C08 integrados na PR251/main66256ac: cadastro com e-mail/senha de8–128 caracteres, limites5/IP/min e10 globais/min por instância, Google principal e tema só com ícones acessíveis. Todos os checks passaram no headc7e651c; Sonar89,9%/0 apontamentos novos. Compose comprovou6 jornadas de contas e6 legadas. Confirmação de e-mail e recuperação continuam pendentes.
- [ ] C02 HTTP em feat/cobrancas-http: red28/27 observado; caso404 fortalecido e red confirmado por ausência da chamada à aplicação. Green local28/0 após controller/advice, sem liberar a rota na segurança ainda. Próxima ação única: observar red HTTP com sessão/CSRF/PostgreSQL reais no CI antes de liberar POST/cobrancas e comprovar green.

## Próximo

- C02 domínio/serviço e SQL/V15 passaram no CI da PR251. Concluir HTTP/segurança e jornada Angular de criação, preservando replay, conflito e isolamento. Contrato em docs/BILLING_CONTRACT.md. Ensaio manual focado não substitui gates completos.
- C03: consultar/listar abertas e vencidas com Clock/São Paulo. C04: recebimento integral manual único e histórico. Cada comportamento começa pelo teste.
- Primeiro login Google real local passou: sessão ativa observada na interface por João. João confirmou cliente preservado após sair/entrar; segunda identidade e reinício ainda pendentes. docs/GOOGLE_SETUP.md; conta vazia no primeiro login, Google principal e alternativa e-mail/senha na apresentação ao RH, sem consulta anônima. Nunca enviar segredo no chat.

## Publicação e pendências preservadas

- Teto zero e sem domínio próprio. Cloudflare/Compose; k3s retirado da fila por João. Oracle Always Free é candidata recomendada, ainda sem cadastro/provisionamento; validação pessoal por cartão e eventual autorização temporária não foram realizadas. Endereços/TLS/retencão/recuperação ainda exigem prova no destino.
- Candidata PostgreSQL PR244 não promovida. Checkpoint486d203 em feat/postgres-alpine-restore preservado; restore de volume novo e inventários/revisão seguem em docs/MVP_CLOSURE_RUNBOOK.md. Nenhum acesso Docker local pelo agente ou remoção de volumes.
- Seis riscos históricos Sonar PR243 seguem sem triagem individual completa por limite do plano. Gate novo verde não encerra os IDs antigos nem aceita vulnerabilidades da base.
- Aceite pessoal da v1, uso real/feedback e lacunas históricas conservam seus estados nos documentos próprios. Execução interrompida por limites não equivale a cinco horas contínuas de trabalho.
