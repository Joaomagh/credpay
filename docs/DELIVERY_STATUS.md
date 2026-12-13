# Estado da entrega — 12/12/2026

MVP fechado. O backlog foi zerado por direção de João: cada item foi concluído ou cortado com motivo em [BACKLOG.md](BACKLOG.md), seção "Fechamento do MVP". Evidências em spec§9.200–9.217. O checkpoint anterior, de 04/12, está no histórico do Git.

| Item | Estado comprovado | Depende de João |
| --- | --- | --- |
| Demo pública | https://credpay.joaomagdev.workers.dev, com Cloudflare Workers, Render Free e Neon Free; dados fictícios | Não |
| Entrada | Google em produção e e-mail/senha; primeira conta vazia, sem vínculo por e-mail | Não |
| Clientes e cobranças | Criar, editar, cancelar, receber manualmente, filtros e totais; QA manual na URL em 06/12 | Não |
| Gateway fictício | `/v1/pagamentos` com chave de API, idempotência, ledger, webhook assinado e estorno; teste público com chave real em 12/12 | Não |
| Operação | Cotas, expurgo de 7 dias, limite por IP, keep-awake, backup/restore semanal e rollback ensaiados | Não |
| Fora do MVP | Provedor real, verificação de e-mail e recuperação de acesso; obrigatórios antes de dados reais | Decisão futura |
| Explicação pessoal | Entrevista simulada prevista na definição de pronto | Sim |
| Token Docker Hub do CI | Vencido; fallback público comprovado, não bloqueia | Sim, quando quiser |
