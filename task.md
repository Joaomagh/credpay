# CredPay — Tarefas

> Uma frente. Plano e proposta de fechamento em CREDPAY_PLAN.md§1.1; fatos em spec.md; estado em docs/DELIVERY_STATUS.md.

## Última entrega integrada

- PR256/main c27d9e3: pins da candidata PostgreSQL e ws transitivo corrigidos;11checks e quality gate verdes no head f335851. Compose8jornadas de contas+6legadas; audit0. Candidata não promovida, banco local preservado, nenhuma publicação. Evidências em spec§9.196–9.198.
- C01–C04/C07–C09 integrados: clientes, cobranças, filtros, recebimento manual, Google/e-mail e experiência principal. Ensaio pessoal da versão atual e publicação ainda pendentes.

## Agora — publicação gratuita (M0 aprovado em04/12)

- João aprovou o recorte: somente cobranças em Cloudflare Workers + Render Free + Neon Free; legado preservado no repositório/CI e fechado na URL. Guia em docs/DEPLOY.md.
- [x] M2 publicado (PR257–259): https://credpay.joaomagdev.workers.dev → Render Free → Neon Free. Aceite externo com contas fictícias passou: cadastro/login ~1,5s, cliente, cobrança vencida, recebimento e isolamento entre contas (spec§9.200). Keep-awake ativo.
- [x] M3 parcial (PR261–262): cotas de10 clientes/30 cobranças por conta e expurgo horário de contas sem acesso por7 dias, com aviso na tela de entrada; texto "senha Google" só com Google ativo. Público verificado após deploy (spec§9.201).
- Próximo em M3: IP real do visitante vindo do Worker para o limite por IP (hoje global atrás do Render); prova de backup/restore do Neon. Depois, decisão de João sobre o link no README/currículo (M5). Google em produção é opcional (DEPLOY.md§6).
- PR247/restore pausada: test-restore.sh preservado no commit local d6e05ca da branch feat/postgres-alpine-restore, sem push/red remoto novo; restore-fixture.sh continua no-op. Não acessar Docker local pelo agente.

## Dependências e limites

- Custo zero, sem cartão/domínio. Render+Neon aprovado como destino a provar; se pedir cartão/pago, parar. Contas e segredos são de João, fora do chat.
- Google real: João confirmou login e cliente preservado após reentrada; segunda identidade/reinício e hostname público ainda exigem prova/configuração pessoal. Nunca enviar segredos no chat.
- Banco ativo e broker mantêm achados; candidata corrigida não está promovida. Seis riscos históricos Sonar e lacunas documentadas permanecem com seus limites, sem waiver.
- Docker/atualização local e aceite pessoal são de João. Token Docker Hub expirado tem fallback público comprovado; renovação pessoal pendente.
- Dados de negócio fictícios e recebimento manual; confirmação de e-mail/recuperação própria e operação com dados/dinheiro reais continuam fora desta entrega pública proposta.
