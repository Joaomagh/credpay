# CredPay — Tarefas

> Uma frente de implementação. Direção em CREDPAY_PLAN.md; prioridades em docs/BACKLOG.md; evidências em spec.md; quadro em docs/DELIVERY_STATUS.md.

## Último incremento

- C03 integrado na PR253/main39f2916 após todos os gates no head5a09d31:860 Java/0 falhas/erros/skips,213 Angular+2 Node,124 contratos Worker+8 runtime,8 jornadas de contas+6 legadas. Sonar97%/0 apontamentos/0% duplicação, sem condições ignoradas. Código integrado não atualiza o container local nem publica a aplicação.

- C02 integrado na PR252/main45abfb5 após todos os gates no head3f97001:816 Java/0 falhas/erros/skips,166 Angular+2 Node,100 contratos Worker+4 runtime,8 jornadas de contas+6 legadas, reinício e replay persistente. Sonar89,5%/0 apontamentos novos/0% duplicação. Código integrado não atualizou o container local nem publicou a aplicação.

- C07 integrado na PR250/main df45ca5 após gates verdes no head29c8150: Maven699/0,83 Angular+2 Node,96 contratos Worker+4 runtime, Compose/Flow/imagens/inventários e Sonar89,8%/0 apontamentos novos. Primeiro login Google real local comprovado por João; hospedagem ainda pendente. spec§9.177/9.179.
- C01 integrado na PR248/main e54cd39: clientes por conta, persistência e tela. Houve intermitência posterior no primeiro cenário desktop; três ensaios recentes com instrumentação passaram. Causa não identificada; preservar diagnóstico, sem declarar correção causal.

- C08/C09 integrados na PR251/main66256ac: experiência de produto, cadastro com e-mail/senha de8–128 caracteres, limites5/IP/min e10 globais/min por instância, Google principal e tema só com ícones acessíveis. Todos os checks passaram no headc7e651c; Sonar89,9%/0 apontamentos novos. Compose comprovou6 jornadas de contas e6 legadas. Confirmação de e-mail e recuperação continuam pendentes.

## Agora

- C04 integrado na PR254/main155ae3f após todos os gates no head ec0a334. Duas execuções Compose independentes46677807878/46678125124 passaram8 jornadas de contas+6 legadas cada, sem retries; Sonar97,4%/0 apontamentos novos/0% duplicação. Fronteira do ensaio HTTP em spec§9.194–9.195.
- [ ] C05: fechar documentação da jornada e orientação de atualização local; distinguir testes técnicos de aceite pessoal/feedback. Atualizar recomendação de publicação após João reafirmar teto zero e perguntar por alternativa sem cartão.
- PR256/head58175ed: fix libxml2r5/OpenSSL3.5.10-r0/BusyBoxr32 passou build/probe/scan nativos46949258338 nas duas arquiteturas; artefatos conferidos por hash, zero achados nas cinco severidades. Sem promoção ou Docker local pelo agente.
- Próxima ação PR256: concluir CI/Sonar após fix ws transitivo8.21.0→8.23.0 (CVE-2026-140009). Local: tipos/240Angular+2Node/134Worker+10runtime/build/audit0 verdes; audit originalHIGH4 preservado. Depois integrar e retomar restore PR247 em volumes novos. Sucesso local não substitui gates do head final.

## Próximo

- C05: jornada do MVP completo e feedback/aceite pessoal após C04. Atualização da imagem local e publicação continuam etapas próprias.
- Primeiro login Google real local passou: sessão ativa observada na interface por João. João confirmou cliente preservado após sair/entrar; segunda identidade e reinício ainda pendentes. docs/GOOGLE_SETUP.md; conta vazia no primeiro login, Google principal e alternativa e-mail/senha na apresentação ao RH, sem consulta anônima. Nunca enviar segredo no chat.

## Publicação e pendências preservadas

- Teto zero e sem domínio próprio. Cloudflare/Compose; k3s retirado da fila por João. Oracle é alternativa para Compose completo; Render+Neon sem cartão está em avaliação após a restrição reafirmada em01/12. Sem destino aprovado, cadastro, provisionamento ou contratação; não mudar a arquitetura para caber no gratuito sem direção. Endereços/TLS/retenção/recuperação ainda exigem prova no destino.
- Candidata PostgreSQL PR244 não promovida. Checkpoint486d203 em feat/postgres-alpine-restore preservado; restore de volume novo e inventários/revisão seguem em docs/MVP_CLOSURE_RUNBOOK.md. Nenhum acesso Docker local pelo agente ou remoção de volumes.
- Seis riscos históricos Sonar PR243 seguem sem triagem individual completa por limite do plano. Gate novo verde não encerra os IDs antigos nem aceita vulnerabilidades da base.
- Inventário geral46949996173 encontrou RabbitMQ HIGH7/3IDs novos para triagem/remediação antes de publicação; apps sem achados. Banco ativo e candidata derivada têm identidades/estados distintos (spec§9.197).
- Token Docker Hub expirado observado no CI252; fallback anônimo previsto baixou imagens públicas e os testes passaram. Renovação pessoal da credencial permanece pendente, sem segredos no chat.
- Aceite pessoal da v1, uso real/feedback e lacunas históricas conservam seus estados nos documentos próprios. Execução interrompida por limites não equivale a cinco horas contínuas de trabalho.
