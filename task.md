# CredPay — Tarefas

> Uma frente de implementação. Direção em CREDPAY_PLAN.md; prioridades em docs/BACKLOG.md; evidências em spec.md; quadro em docs/DELIVERY_STATUS.md.

## Último incremento

- C03 integrado na PR253/main39f2916 após todos os gates no head5a09d31:860 Java/0 falhas/erros/skips,213 Angular+2 Node,124 contratos Worker+8 runtime,8 jornadas de contas+6 legadas. Sonar97%/0 apontamentos/0% duplicação, sem condições ignoradas. Código integrado não atualiza o container local nem publica a aplicação.

- C02 integrado na PR252/main45abfb5 após todos os gates no head3f97001:816 Java/0 falhas/erros/skips,166 Angular+2 Node,100 contratos Worker+4 runtime,8 jornadas de contas+6 legadas, reinício e replay persistente. Sonar89,5%/0 apontamentos novos/0% duplicação. Código integrado não atualizou o container local nem publicou a aplicação.

- C07 integrado na PR250/main df45ca5 após gates verdes no head29c8150: Maven699/0,83 Angular+2 Node,96 contratos Worker+4 runtime, Compose/Flow/imagens/inventários e Sonar89,8%/0 apontamentos novos. Primeiro login Google real local comprovado por João; hospedagem ainda pendente. spec§9.177/9.179.
- C01 integrado na PR248/main e54cd39: clientes por conta, persistência e tela. Houve intermitência posterior no primeiro cenário desktop; três ensaios recentes com instrumentação passaram. Causa não identificada; preservar diagnóstico, sem declarar correção causal.

- C08/C09 integrados na PR251/main66256ac: experiência de produto, cadastro com e-mail/senha de8–128 caracteres, limites5/IP/min e10 globais/min por instância, Google principal e tema só com ícones acessíveis. Todos os checks passaram no headc7e651c; Sonar89,9%/0 apontamentos novos. Compose comprovou6 jornadas de contas e6 legadas. Confirmação de e-mail e recuperação continuam pendentes.

## Agora

- [ ] C04 em feat/recebimento-manual: SQL21/0 com concorrência/rollback, MVC22 e verify147/0 locais. HTTP/reinício green46563147616 no head1d012aa após red real403. Interface por TDD:240 Angular+2 Node,134 contratos Worker+10 runtime; build444,22KB. Revisão visual isolada em390px e desktop, claro/escuro, corrigiu contraste de erro. Não comprova banco real.
- Próxima ação única: provar captura imediata da resposta financeira após red controlado a045990/run46671322302: GET/JSON200, exceção classificada Corpo de abertas indisponível no navegador, antes da comparação;7/8 contas, mobile passou. Corpo passa a ser lido na resolução de waitForResponse em paralelo ao clique, preservando metadados, conteúdo, tela, prazos e ausência de retries. Não adicionar espera arbitrária ou nova consulta que esconda a resposta original. Roteiro docs/COBRANCAS_DEMO.md preparado, sem ensaio pessoal.

## Próximo

- C05: jornada do MVP completo e feedback/aceite pessoal após C04. Atualização da imagem local e publicação continuam etapas próprias.
- Primeiro login Google real local passou: sessão ativa observada na interface por João. João confirmou cliente preservado após sair/entrar; segunda identidade e reinício ainda pendentes. docs/GOOGLE_SETUP.md; conta vazia no primeiro login, Google principal e alternativa e-mail/senha na apresentação ao RH, sem consulta anônima. Nunca enviar segredo no chat.

## Publicação e pendências preservadas

- Teto zero e sem domínio próprio. Cloudflare/Compose; k3s retirado da fila por João. Oracle Always Free é candidata recomendada, ainda sem cadastro/provisionamento; validação pessoal por cartão e eventual autorização temporária não foram realizadas. Endereços/TLS/retencão/recuperação ainda exigem prova no destino.
- Candidata PostgreSQL PR244 não promovida. Checkpoint486d203 em feat/postgres-alpine-restore preservado; restore de volume novo e inventários/revisão seguem em docs/MVP_CLOSURE_RUNBOOK.md. Nenhum acesso Docker local pelo agente ou remoção de volumes.
- Seis riscos históricos Sonar PR243 seguem sem triagem individual completa por limite do plano. Gate novo verde não encerra os IDs antigos nem aceita vulnerabilidades da base.
- Token Docker Hub expirado observado no CI252; fallback anônimo previsto baixou imagens públicas e os testes passaram. Renovação pessoal da credencial permanece pendente, sem segredos no chat.
- Aceite pessoal da v1, uso real/feedback e lacunas históricas conservam seus estados nos documentos próprios. Execução interrompida por limites não equivale a cinco horas contínuas de trabalho.
