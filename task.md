# CredPay — Tarefas

> Uma frente. Plano e proposta de fechamento em CREDPAY_PLAN.md§1.1; fatos em spec.md; estado em docs/DELIVERY_STATUS.md.

## Última entrega integrada

- PR256/main c27d9e3: pins da candidata PostgreSQL e ws transitivo corrigidos;11checks e quality gate verdes no head f335851. Compose8jornadas de contas+6legadas; audit0. Candidata não promovida, banco local preservado, nenhuma publicação. Evidências em spec§9.196–9.198.
- C01–C04/C07–C09 integrados: clientes, cobranças, filtros, recebimento manual, Google/e-mail e experiência principal. Ensaio pessoal da versão atual e publicação ainda pendentes.

## Agora — publicação gratuita (M0 aprovado em04/12)

- João aprovou o recorte: somente cobranças em Cloudflare Workers + Render Free + Neon Free; legado preservado no repositório/CI e fechado na URL. Guia em docs/DEPLOY.md.
- [ ] M2 em feat/public-billing-profile: perfil public-platform (TLS na borda, token de origem, /transacoes fechada, sem broker), imagem Render medida no CI com512MB/0,1CPU, Worker PUBLIC_PROFILE=billing, tela de espera do cold start e workflow de deploy. Testes locais verdes; integração Docker e medição dependem do CI.
- Cold start: CDS na imagem Render e keep-api-awake.yml (decisão de João04/12, risco registrado em DEPLOY.md); medir READY_SECONDS no CI.
- Depois: João cria contas/segredos (DEPLOY.md§1–5) → primeiro deploy e aceite externo; em seguida quotas/expurgo da demo (M3) antes de divulgar o link.
- PR247/restore pausada: test-restore.sh preservado no commit local d6e05ca da branch feat/postgres-alpine-restore, sem push/red remoto novo; restore-fixture.sh continua no-op. Não acessar Docker local pelo agente.

## Dependências e limites

- Custo zero, sem cartão/domínio. Render+Neon aprovado como destino a provar; se pedir cartão/pago, parar. Contas e segredos são de João, fora do chat.
- Google real: João confirmou login e cliente preservado após reentrada; segunda identidade/reinício e hostname público ainda exigem prova/configuração pessoal. Nunca enviar segredos no chat.
- Banco ativo e broker mantêm achados; candidata corrigida não está promovida. Seis riscos históricos Sonar e lacunas documentadas permanecem com seus limites, sem waiver.
- Docker/atualização local e aceite pessoal são de João. Token Docker Hub expirado tem fallback público comprovado; renovação pessoal pendente.
- Dados de negócio fictícios e recebimento manual; confirmação de e-mail/recuperação própria e operação com dados/dinheiro reais continuam fora desta entrega pública proposta.
