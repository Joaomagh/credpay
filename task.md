# CredPay — Tarefas

> Plano e definição de pronto em CREDPAY_PLAN.md§1.1; fatos em spec.md; fechamento em docs/BACKLOG.md.

## Estado — MVP fechado em 12/12/2026

- Demo pública: https://credpay.joaomagdev.workers.dev (Cloudflare Workers → VM Oracle → Neon Free), dados fictícios.
- Produto: Google ou e-mail/senha → clientes → cobranças (criar, editar, cancelar, receber) → painel de totais. Área Avançado → Desenvolvedores com chave de API, webhook assinado e exemplo de chamada.
- Gateway fictício G01–G04 publicado; João rodou o teste público com chave real em 12/12 (spec§9.215).
- Operação: cotas, expurgo de 7 dias, limite por IP, keep-awake, backup/restore semanal do Neon e rollback ensaiados (spec§9.200–9.205).
- Backlog zerado por direção de João em 12/12: cada item concluído ou cortado com motivo (docs/BACKLOG.md, "Fechamento do MVP").
- [ ] Por volta de 19/12, se nada falhar: suspender o Render (reserva da Oracle) e remover o keep-api-awake.yml e o Cron Trigger do Worker, que deixam de ter função (spec§9.225).
- 17/12: deploy automático da API ligado por João (chave e segredos `OCI_*`, `DEPLOY_ENABLED`). O primeiro run conectou por SSH, mas o clone da VM era anterior ao `atualizar.sh`; João rodou `git pull` e o script à mão ("API saudável", 33c9be8). O guia ganhou esse passo 0. A próxima mudança da API na main confirma o ciclo automático.
- 17/12: prints e GIF do README refeitos com a lista pela urgência e o lembrete copiado; no celular, "atrasada há N dias" passa a quebrar inteiro para a linha de baixo, em vez de partir a frase.
- 17/12: persona e frase-alvo decididas com João; lista de cobranças pela urgência, com "atrasada há N dias", e lembrete pronto para copiar no detalhe; README abre com a frase-alvo (spec§9.227).
- 17/12: override do vite 8.3.5 → 8.3.8 para o alerta crítico GHSA-p4f5-76q4-ffq7 que derrubava o `npm audit` do Sonar; testes e build verdes (spec§9.226).
- 17/12: `atualizar.sh` e workflow Deploy API (Oracle), desligados até João configurar; volta sozinho para a imagem anterior se a nova não ficar saudável (spec§9.225).
- 17/12: token Docker Hub do CI renovado (somente leitura de repositórios públicos); o login autenticado voltou a passar no Flow CI (run 50071808434), sem cair no modo anônimo.
- 17/12: README com GIF do fluxo (criar cobrança, recebimento, tema escuro) e prints refeitos com os ícones atuais, mais um do tema escuro; dados fictícios locais. O aviso de espera de até 2 minutos saiu, porque a API na Oracle não dorme.
- 16/12: API migrada para a VM Oracle; o site respondeu em menos de 1 s e João confirmou o login com Google e os dados (spec§9.224).
- 15/12: ícones próprios gerados com a skill generate-icons, aprovados por João (spec§9.221).
- 15/12: retorno do Google não mostra mais JSON quando a API demora; espera até 25 s e volta à tela de entrada com aviso (spec§9.220).
- 13/12: "Nova cobrança" não reabre mais a confirmação anterior (PR294). Visual refeito como design system próprio, com Inter, aprovado por João (spec§9.219).
- QA manual na URL (12–13/12): editar e cancelar davam 403 na produção, corrigido na PR292 com teste pela segurança real. Jornada inteira, Desenvolvedores, Copiar e webhook real passaram depois do deploy (spec§9.218).

## Pendente — só com João

- [ ] Explicação pessoal do projeto (entrevista simulada), prevista na definição de pronto.

## Limites

- Custo zero, sem cartão ou domínio. Contas e segredos são de João, fora do chat.
- Dados e dinheiro fictícios. Verificação de e-mail, recuperação de acesso e provedor real ficam fora do MVP e são obrigatórios antes de dados reais.
- Seis riscos históricos do Sonar e lacunas documentadas continuam com seus limites, sem waiver. A candidata PostgreSQL não foi promovida.
- Sistema de pedidos é outro projeto, sem vínculo com este repositório.
