# CredPay — Tarefas

> Uma frente. Plano e proposta de fechamento em CREDPAY_PLAN.md§1.1; fatos em spec.md; estado em docs/DELIVERY_STATUS.md.

## Última entrega integrada

- PR256/main c27d9e3: pins da candidata PostgreSQL e ws transitivo corrigidos;11checks e quality gate verdes no head f335851. Compose8jornadas de contas+6legadas; audit0. Candidata não promovida, banco local preservado, nenhuma publicação. Evidências em spec§9.196–9.198.
- C01–C04/C07–C09 integrados: clientes, cobranças, filtros, recebimento manual, Google/e-mail e experiência principal. Ensaio pessoal da versão atual e publicação ainda pendentes.

## Agora — gateway de pagamento fictício (épico G aprovado em 10/12)

- [x] G00: proposta aprovada e registrada (PR279). Direção de interface: foco em pessoas e RH, tema claro padrão, ações em pílula, cantos concêntricos.
- [x] U01: tema claro padrão, ações em pílula, cantos do design system e cores fixas trocadas por tokens (PR280, spec§9.210). João antecipou o U01 para os prints já saírem no visual novo.
- [x] README curto com link da demo e prints no tema claro (dados fictícios).
- [x] Ensaio de contas instável: corpo lido na interceptação em vez de `response.json()` tardio (spec§9.211); comprovação depende de execuções do CI. Token Docker Hub do CI vencido (não bloqueia; renovar é com João).
- [x] G01: chaves de API e `POST/GET /v1/pagamentos` com idempotência (spec§9.212). Rota `/v1` no Worker e cota de pagamentos ficam para o G04.
- [x] G02: decisão assíncrona (SKIP LOCKED, aviso pós-commit para o Neon poder suspender) e ledger em partidas dobradas com garantias no banco (spec§9.213).
- [x] G03: webhook com HMAC, 3 tentativas, SSRF no DNS e tela de integrações (spec§9.214).
- [x] G04: estorno total idempotente, cota de pagamentos e /v1 no Worker (spec§9.215). G01–G04 na `main` e publicados em 12/12; `/v1` público responde 401 sem chave válida. Render voltou a publicar depois do S6470 marcado como falso positivo por decisão de João (spec§9.216).
- [x] G04 fechado em 12/12: João rodou o teste público com chave real (cria, repete, consulta, estorna, repete estorno), spec§9.215. Épico G concluído.
- [x] Área de desenvolvedores: menu Avançado → Desenvolvedores, explicação para lojista, exemplo de chamada e Copiar com fallback (spec§9.217).
- Próximo, por direção de João em 12/12: zerar o backlog rumo a um MVP estável, sem criar itens novos; só concluir ou cortar o que já existe.
- G05/G06 retirados em 11/12 por decisão de João: sistema de pedidos é projeto separado.

## Publicação gratuita (M0 aprovado em04/12) — concluída

- João aprovou o recorte: somente cobranças em Cloudflare Workers + Render Free + Neon Free; legado preservado no repositório/CI e fechado na URL. Guia em docs/DEPLOY.md.
- [x] M2 publicado (PR257–259): https://credpay.joaomagdev.workers.dev → Render Free → Neon Free. Aceite externo com contas fictícias passou: cadastro/login ~1,5s, cliente, cobrança vencida, recebimento e isolamento entre contas (spec§9.200). Keep-awake ativo.
- [x] M3 parcial (PR261–262): cotas de10 clientes/30 cobranças por conta e expurgo horário de contas sem acesso por7 dias, com aviso na tela de entrada; texto "senha Google" só com Google ativo. Público verificado após deploy (spec§9.201).
- [x] M3 endurecimento (PR264–269): limite por IP real do visitante, cabeçalhos de segurança/CSP, Worker cron acordando a API a cada5min (0,36s após21min ocioso), Google publicado em produção com retorno corrigido atrás do proxy e página /privacidade. João entrou com conta Google fora da lista de testadores em06/12 (spec§9.202).
- [x] QA manual na URL (06/12): jornada completa passou; 4 achados de interface corrigidos (valor 1.500,50, mensagens, 404 amigável, cobrança inexistente) — spec§9.203.
- [x] Backup/restore do Neon provado (07/12, run 47756810416): restaurado com contagens, soma e schema iguais; papel `credpay_backup` só leitura criado por SQL (spec§9.204). Roda toda segunda.
- [x] Ensaio de rollback (07/12): Worker e API voltaram à versão anterior e à atual sem queda de `/auth/metodos`; Auto-Deploy religado (spec§9.205). M3 concluído.
- Produto (07/12, terceira opção aprovada por João): [x] painel de totais (PR275, spec§9.206) → [x] cancelar cobrança com histórico (PR276; decisão de João: cancelar, não excluir; spec§9.207) → [x] editar cobrança pendente com cliente fixo (PR277, spec§9.208) → [x] editar nome do cliente (PR278, spec§9.209) → [x] README curto com link e prints → entrevista simulada.
- PR247/restore pausada: test-restore.sh preservado no commit local d6e05ca da branch feat/postgres-alpine-restore, sem push/red remoto novo; restore-fixture.sh continua no-op. Não acessar Docker local pelo agente.

## Dependências e limites

- Custo zero, sem cartão/domínio. Render+Neon aprovado como destino a provar; se pedir cartão/pago, parar. Contas e segredos são de João, fora do chat.
- Google real: em produção na URL pública com duas identidades Google de João (uma fora da lista de testadores). Nunca enviar segredos no chat.
- Banco ativo e broker mantêm achados; candidata corrigida não está promovida. Seis riscos históricos Sonar e lacunas documentadas permanecem com seus limites, sem waiver.
- Docker/atualização local e aceite pessoal são de João. Token Docker Hub expirado tem fallback público comprovado; renovação pessoal pendente.
- Dados de negócio fictícios e recebimento manual; confirmação de e-mail/recuperação própria e operação com dados/dinheiro reais continuam fora desta entrega pública proposta.
