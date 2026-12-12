# CredPay como gateway de pagamento — proposta de produto e system design

> Status: **aprovada por João em 10/12/2026** como épico G do backlog. Nada disso está implementado ainda. Itens e estado ficam em `docs/BACKLOG.md`; a próxima ação, em `task.md`.
> O estado atual do CredPay está no README do projeto.

## 🧭 Plano de execução ajustado ao código atual (10/12/2026)

> Esta seção prevalece sobre o "Escopo original" e o system design abaixo quando houver conflito. Ela foi escrita depois de conferir o deploy, o Worker e o schema reais. As decisões marcadas **[João]** foram aprovadas em 10/12/2026.

### O que o código real muda na proposta

| Fato do repositório | Consequência para o gateway |
|---|---|
| A URL pública `https://credpay.joaomagdev.workers.dev` é um Worker que só repassa uma **lista fechada de caminhos** (`frontend/edge/worker.ts`) para **um único serviço** no Render Free (`render.yaml`: só `transacoes-service`) | A API do gateway entra **na mesma URL**, num prefixo novo `/v1/...` adicionado à lista do Worker. Nenhum domínio, serviço ou URL nova |
| Em produção **não há RabbitMQ nem `processamento-service`** (só Render + Neon) | O processamento do gateway roda **dentro do `transacoes-service`**: tabela de trabalho no PostgreSQL lida por um agendador com `FOR UPDATE SKIP LOCKED`. RabbitMQ continua no simulador legado |
| `cobrancas` já existe: conta de um **cliente** com vencimento, cancelamento e recebimento manual (V15–V20) | O recurso do gateway se chama **`pagamentos`** (`/v1/pagamentos`), para não misturar com a cobrança do painel |
| O painel usa sessão + CSRF; contas são purgadas após 7 dias sem acesso e têm cotas | `/v1/**` ganha uma `SecurityFilterChain` própria, **stateless, só API key**. Uso da API key conta como acesso (senão o expurgo apaga o lojista de teste). Cota de pagamentos por conta |
| `AGENTS.md`: dinheiro é `BigDecimal` | Contrato da API em **centavos inteiros** (como gateways reais); domínio e banco em `BigDecimal`/`numeric`. Conversão só na borda |
| Render Free tem 750 h/mês por workspace e a API do CredPay já fica acordada pelo cron do Worker | O sistema de pedidos **não** vai para o Render no MVP. Ele roda local (Docker Compose) apontando para o CredPay local; publicar fica para depois |
| Seed de API key por Flyway colocaria um segredo no Git | Chave gerada pela **própria conta**, mostrada uma vez, guardada como hash SHA-256 com prefixo `cp_test_`. Seed só no perfil local |

### Decisões aprovadas por João em 10/12/2026

1. **[João] Mudança de escopo.** `CREDPAY_PLAN.md` lista estorno e provedor como fora do fechamento atual. Aprovar este plano abre um épico novo (G01–G06) no backlog, com dinheiro **sempre fictício**.
2. **[João] Ordem.** Recomendado: fechar antes o item pendente do `task.md` (README curto com link e prints) e só depois começar G01.
3. **[João] Nome do recurso:** `pagamentos` (recomendado) em vez de `cobrancas`.
4. **[João] Fila no PostgreSQL** dentro do `transacoes-service` (recomendado, cabe no deploy gratuito) em vez de subir RabbitMQ + processador em produção.
5. **[João] Sistema de pedidos:** repositório separado, Java/Spring Boot, só API REST, rodando local no MVP.

### Direção de interface (João, 10/12/2026)

- **O produto é focado em pessoas e RH**: quem usa a tela não é desenvolvedor.
- **Tema claro é o padrão.** O escuro continua como opção do usuário. Hoje o código abre no escuro: inverter é o item U01.
- **Cantos e círculos:** ações (botões, selos, filtros) em pílula ou círculo; campos com canto suave (12 px); cards com canto maior (20 px); formas aninhadas com cantos concêntricos (raio de fora = raio de dentro + folga).
- Referência visual: design system do CredPay (artifact privado de João, gerado a partir de `frontend/src/styles.css`). Telas novas do gateway seguem esses tokens.

### Simplificações em relação ao system design

- **Estorno síncrono:** `POST /v1/pagamentos/{id}/estornos` faz `APROVADO → ESTORNADO` + lançamento inverso + evento de webhook numa transação só. Sem `ESTORNO_PENDENTE`.
- **Criação assíncrona:** `POST /v1/pagamentos` responde `202 PENDENTE`. A decisão sai do agendador, o que demonstra outbox e retomada após queda.
- **Webhook:** 3 tentativas com intervalo fixo, depois `FALHOU`. Reenvio manual pelo painel fica para depois.
- **Segurança do webhook (SSRF):** como qualquer visitante pode cadastrar uma URL, o envio aceita só `https`, recusa IPs privados/loopback/link-local depois de resolver o DNS, não segue redirect e tem timeout curto. Em perfil local, `http` para a rede do Compose é liberado.

### Épico G — entregas (uma PR por linha, TDD, branch `feat/...`)

| Item | Entrega | Pronto quando (teste) |
|---|---|---|
| G00 | Aprovação: merge desta proposta, épico no `BACKLOG.md`, linha no `CREDPAY_PLAN.md`, `task.md` | Documentos revisados e integrados (PR #279) |
| G01 | Chaves de API (`POST /conta/chaves-api` com sessão, mostrada uma vez) + filtro `/v1/**` stateless + `POST /v1/pagamentos` com `Idempotency-Key` + `GET /v1/pagamentos/{id}` | 10 requisições simultâneas com a mesma chave criam 1 pagamento; payload diferente → `409`; pagamento de outra conta → `404`; sem chave → `401` |
| U01 | Interface no padrão do design system: tema claro padrão, botões em pílula, cards 20 px, cores legadas trocadas por tokens | Jornadas desktop/celular verdes; tema claro abre primeiro e a escolha salva é respeitada |
| G02 | Agendador `SKIP LOCKED` + regra de limite + ledger (`contas_ledger`, `transacoes_ledger`, `lancamentos`) na mesma transação | Débitos = créditos após aprovar; recusa não lança; reprocessar o mesmo trabalho não lança duas vezes (UNIQUE) |
| G03 | Tela "Integrações" (gerar chave, URL e segredo do webhook) + entregas assinadas HMAC com 3 tentativas + proteção SSRF | Assinatura confere com exemplo fixo; URL privada recusada; 3 falhas → `FALHOU`; `2xx` → `ENTREGUE` |
| G04 | Estorno total síncrono + webhook `pagamento.estornado` + rota `/v1/*` no Worker + publicação | Estorno de não aprovado → `409`; estorno repetido com a mesma chave devolve o mesmo resultado; ledger zera; `curl` na URL pública cria e consulta um pagamento |
| G05 | Repositório `pedidos` (novo): pedido → pagamento → webhook idempotente → confirma/cancela; `POST /pedidos/{id}/recusar` dispara estorno (compensação) | Webhook repetido não muda o pedido duas vezes; assinatura inválida → `401`; fluxo completo com Testcontainers + WireMock do CredPay |
| G06 | `docker-compose` no repositório `pedidos` subindo os dois, README dos dois com diagrama, GIF do fluxo | `docker compose up` e o roteiro roda do zero |

Estimativa: 5 dias de trabalho + 1 de folga. Se apertar, G05 vira um módulo de demonstração e G06 só um README.

> Atualização de 11/12/2026: João retirou G05 e G06 do CredPay. O sistema de pedidos é um projeto separado, ainda não iniciado; a tabela acima fica como registro da proposta aprovada em 10/12.

### Fica para depois

Painel com lista de pagamentos e saldo do ledger, reenvio manual de webhook, backoff exponencial, rotação de segredo, taxa no ledger, estorno parcial, reconciliação por job, publicação do sistema de pedidos, OAuth2 client credentials, Kafka, provedor real em sandbox.

## ⏱️ Escopo original (substituído pelo plano acima)

O system design mais abaixo é a **visão completa**. Para caber em 3 a 5 dias, o MVP corta tudo o que não muda o fluxo principal. A regra é: **cada dia termina com algo rodando e commitado**.

**Entra no MVP**
- API de cobrança com **API key** (uma chave por lojista, criada por seed/Flyway, sem tela) e **Idempotency-Key**
- **Ledger simples**: duas contas (`pagadores_externos` e `lojista:{id}:a_receber`), sem taxa
- Regra de aprovação fixa (ex.: aprova até R$ 1.000, recusa acima), reaproveitando o limite configurável que já existe
- **Webhook assinado com HMAC**, disparado **dentro do processador** (sem serviço separado)
- Reenvio de webhook **simples**: 3 tentativas com intervalo fixo, depois marca `FALHOU`
- **Estorno total**
- **pedidos-service mínimo**: só API REST, sem tela. O "restaurante" é um endpoint `POST /pedidos/{id}/recusar` para disparar a compensação
- `docker-compose` subindo tudo + README com diagrama + 1 vídeo/GIF curto do fluxo

**Fica para depois (seção 15)**
- Painel Angular novo, DLQ visível no painel, backoff exponencial, rotação de segredo
- Taxas no ledger, estorno parcial, reconciliação por job, métricas/Actuator além do básico
- Keycloak/OAuth2, Kafka, provedor real em sandbox

**Plano dia a dia**

| Dia | Entrega | Pronto quando |
|---|---|---|
| 1 | `POST /v1/cobrancas` com API key + Idempotency-Key, tabela `idempotencia`, `GET /v1/cobrancas/{id}` | Teste de concorrência: 10 requisições com a mesma chave criam 1 cobrança |
| 2 | Processador aprova/recusa e lança no ledger na mesma transação (outbox já existente) | Teste: débitos = créditos; cobrança vai para `APROVADA`/`RECUSADA` |
| 3 | Webhook assinado (HMAC) com 3 tentativas + estorno total | Teste: assinatura inválida recusada; estorno gera lançamento inverso |
| 4 | pedidos-service: cria pedido, cobra, recebe webhook (idempotente), confirma/cancela, compensação com estorno | Fluxo completo rodando local |
| 5 (folga) | `docker-compose` dos dois, README com diagrama, GIF e ajustes | `docker compose up` e o fluxo roda do zero |

Se o dia 4 apertar, o pedidos-service pode ser um módulo/script de demonstração dentro do mesmo repo, e vira repo separado depois.

## A ideia em uma frase

O CredPay vira o **gateway de pagamento** de um segundo sistema, um **sistema de pedidos**, do mesmo jeito que um app de delivery usa um provedor de pagamento externo. São dois sistemas separados, cada um no seu repositório, conversando por **API e eventos**.

## Fluxo

1. O cliente faz o pedido no **sistema de pedidos**.
2. O serviço de pedidos chama a API do CredPay ("cobra R$ 50 desse cliente"), mandando uma **chave de idempotência**.
3. O CredPay processa, **lança no ledger** e responde **aprovado** ou **recusado** por **webhook** ou por evento na fila.
4. Se aprovado, o pedido segue para o restaurante. Se recusado, o pedido é cancelado.
5. Se o restaurante recusar depois, o sistema de pedidos pede **estorno** ao CredPay. Essa é a **compensação da saga**.

```
[Sistema de pedidos] --POST /cobrancas (API key + Idempotency-Key)--> [CredPay]
[Sistema de pedidos] <--webhook assinado (aprovado/recusado)--------- [CredPay]
[Sistema de pedidos] --POST /cobrancas/{id}/estorno-----------------> [CredPay]
```

## Por que vale a pena

- **É o dia a dia de empresa grande:** integrar sistemas independentes por API e eventos.
- **Dá uso real ao que o CredPay já tem:** a idempotência evita cobrança duplicada quando o pedido reenvia a requisição, e o estorno testa o ledger.
- **Uma história coerente:** um gateway e um sistema que usa ele, em vez de dois projetos soltos.
- **Cobre temas centrais de sistemas de pagamento:** idempotência, webhook, ledger, estorno, saga e consistência entre serviços.

## Decisões e ajustes

| Tema | Decisão | Por quê |
|---|---|---|
| Direção do produto | Gateway de pagamento para outros sistemas. As telas de cobrança atuais viram o **painel do lojista** | Hoje o README fala em "gestão de cobranças para pequenos negócios". É preciso escolher uma história |
| Mensageria | **RabbitMQ** (já usado). Kafka só se uma vaga específica pedir | Já está implementado e testado no projeto |
| Ledger | Criar um ledger simples: lançamentos de débito e crédito, nunca apagar, estorno como lançamento contrário | É o coração de um gateway. Hoje "Paga" é só uma declaração do usuário |
| Autenticação entre sistemas | Começar com **API key por lojista**. OAuth2/Keycloak depois, se fizer sentido | Mais simples e é como os gateways de verdade funcionam. |
| Webhook | **Assinado com HMAC**. O sistema de pedidos confere a assinatura e trata reenvio | Mostra preocupação com segurança e entrega duplicada |
| Dinheiro | Sempre fictício, sem provedor real. Provedor real em sandbox fica para depois | Mantém o projeto seguro e honesto |

## Ordem de construção (cada etapa já é demonstrável)

1. **CredPay:** `POST /cobrancas` com API key e header `Idempotency-Key` (mesma chave = mesma resposta, payload diferente = conflito)
2. **Ledger** + regra de aprovação/recusa
3. **Webhook assinado** (HMAC) com reenvio em caso de falha
4. **Estorno** (`POST /cobrancas/{id}/estorno`) como lançamento contrário no ledger
5. **Sistema de pedidos mínimo:** pedido → cobra → confirma ou cancela, com a compensação da saga
6. **`docker-compose`** no projeto de pedidos subindo os dois, para rodar tudo com um comando
7. **README de cada um** com diagrama mostrando como os dois se conectam

## Stack prevista

Java 21 · Spring Boot · Spring Security · PostgreSQL · Flyway · RabbitMQ · Angular (painel) · Docker Compose · GitHub Actions · SonarQube

---

# System design

> **Visão completa.** O que cabe em 3 a 5 dias está na seção "Escopo para terminar em 3 a 5 dias", no topo. Proposta de arquitetura para discutir e ajustar. Aproveita os 2 serviços que o CredPay já tem (`transacoes-service` e `processamento-service`), o RabbitMQ e o Transactional Outbox.

## 1. Requisitos

**Funcionais**
- Lojista (sistema cliente) cria uma cobrança via API, autenticado por API key.
- O CredPay decide **aprovado** ou **recusado** e avisa o lojista por **webhook**.
- O lojista consulta o status de uma cobrança a qualquer momento.
- O lojista pede **estorno** total de uma cobrança aprovada.
- O painel (Angular) mostra cobranças, saldo do lojista e entregas de webhook.

**Não funcionais**
- **Nenhuma cobrança duplicada**, mesmo com reenvio, timeout ou queda no meio (idempotência ponta a ponta).
- **Nenhum dinheiro "some":** todo valor tem lançamento no ledger e a soma sempre fecha.
- **Entrega de webhook pelo menos uma vez** (at-least-once), com reenvio e assinatura.
- Falha de um serviço não perde dados: o trabalho retoma quando ele volta.
- Escopo de portfólio: um banco PostgreSQL por serviço, volume baixo, tudo sobe com Docker Compose.

**Fora de escopo:** dinheiro real, cartão/Pix reais, antifraude real, estorno parcial, multimoeda.

## 2. Visão geral

```mermaid
flowchart LR
    subgraph Pedidos["Sistema de pedidos (repo 2)"]
        PAPI[pedidos-service]
        PDB[(pedidos DB)]
        PAPI --- PDB
    end

    subgraph CredPay["CredPay (repo 1)"]
        API[api-cobrancas<br/>ex-transacoes-service]
        PROC[processador<br/>ex-processamento-service]
        WH[webhook-dispatcher]
        CDB[(credpay DB<br/>cobrancas + ledger + outbox)]
        MQ{{RabbitMQ}}
        UI[Painel Angular]
        API --- CDB
        PROC --- CDB
        WH --- CDB
        API -- outbox --> MQ
        MQ --> PROC
        PROC -- outbox --> MQ
        MQ --> WH
        UI --> API
    end

    PAPI -- "POST /v1/cobrancas<br/>API key + Idempotency-Key" --> API
    WH -- "webhook assinado (HMAC)" --> PAPI
    PAPI -- "POST /v1/cobrancas/{id}/estornos" --> API
```

| Componente | Responsabilidade |
|---|---|
| **api-cobrancas** | Recebe as chamadas do lojista, valida API key, aplica idempotência, grava a cobrança como `PENDENTE` e publica o evento via outbox |
| **processador** | Consome `cobranca.criada`, decide aprovar/recusar, lança no ledger e publica `cobranca.aprovada` ou `cobranca.recusada` |
| **webhook-dispatcher** | Consome eventos de resultado, monta o webhook, assina com HMAC, entrega com reenvio e registra cada tentativa |
| **RabbitMQ** | Desacopla os passos. Fila de reenvio com atraso e dead-letter queue |
| **Painel Angular** | Telas atuais de cobrança viram o painel do lojista |
| **pedidos-service** | Sistema cliente. Cria pedido, cobra no CredPay, recebe webhook e faz a compensação |

O webhook-dispatcher pode começar dentro do processador e virar serviço próprio depois, sem mudar o contrato.

## 3. API pública (v1)

Toda chamada leva `Authorization: Bearer <api_key>`. Chamadas que criam algo exigem `Idempotency-Key`.

**Criar cobrança**
```http
POST /v1/cobrancas
Idempotency-Key: pedido-1042
Content-Type: application/json

{ "valor": 5000, "moeda": "BRL", "referenciaExterna": "pedido-1042",
  "descricao": "Pedido #1042", "pagador": { "nome": "Ana", "documento": "fictício" } }
```
```http
202 Accepted
{ "id": "cob_01J...", "status": "PENDENTE", "valor": 5000, "referenciaExterna": "pedido-1042" }
```
- Valor **em centavos** (inteiro), nunca `double`.
- Responde `202` porque a decisão é assíncrona. O resultado chega por webhook.

**Consultar:** `GET /v1/cobrancas/{id}` → status atual (fallback se o webhook atrasar).

**Estornar:** `POST /v1/cobrancas/{id}/estornos` com `Idempotency-Key` → `202`, resultado por webhook `cobranca.estornada`.

**Erros (padrão Problem Details, RFC 9457)**

| Código | Quando |
|---|---|
| `400` | Payload inválido |
| `401` | API key ausente ou inválida |
| `404` | Cobrança de outro lojista ou inexistente (não revelar qual) |
| `409` | Mesma `Idempotency-Key` com payload diferente, ou estorno de cobrança não aprovada |
| `422` | Regra de negócio (ex.: valor acima do limite) |

## 4. Idempotência

```mermaid
sequenceDiagram
    participant P as pedidos-service
    participant A as api-cobrancas
    participant DB as credpay DB
    P->>A: POST /v1/cobrancas (Idempotency-Key K, payload X)
    A->>DB: busca (lojista, K)
    alt chave nova
        A->>DB: [transação] grava idempotencia(K, hash(X)) + cobranca PENDENTE + outbox
        A-->>P: 202 + resposta R
    else chave existe e hash igual
        A-->>P: mesma resposta R salva (sem criar nada)
    else chave existe e hash diferente
        A-->>P: 409 Conflict
    end
```

- Tabela `idempotencia(lojista_id, chave, hash_requisicao, resposta, criado_em)` com **UNIQUE (lojista_id, chave)**. Duas requisições simultâneas com a mesma chave: uma ganha no `INSERT` e a outra lê o resultado.
- A gravação da chave, da cobrança e do outbox acontece **na mesma transação**. Ou tudo existe, ou nada.
- Chaves expiram depois de, por exemplo, 24 h (job de limpeza).
- Do lado do consumidor (processador e pedidos), cada evento tem `evento_id` e uma tabela `eventos_processados` evita processar duas vezes.

## 5. Máquina de estados da cobrança

```mermaid
stateDiagram-v2
    [*] --> PENDENTE: criada
    PENDENTE --> APROVADA: processador aprova
    PENDENTE --> RECUSADA: processador recusa
    APROVADA --> ESTORNO_PENDENTE: pedido de estorno
    ESTORNO_PENDENTE --> ESTORNADA: estorno lançado
    RECUSADA --> [*]
    ESTORNADA --> [*]
```

- Transição só com `UPDATE ... WHERE status = 'esperado'` (ou `@Version` do JPA). Se nenhuma linha mudar, alguém já processou: não faz nada.
- Estados finais nunca voltam.

## 6. Ledger (partidas dobradas)

Cada movimento gera **lançamentos que somam zero**. Nada é editado ou apagado: correção é um lançamento novo.

| Conta | Para que serve |
|---|---|
| `pagadores_externos` | De onde o dinheiro fictício "vem" |
| `lojista:{id}:a_receber` | Saldo do lojista |
| `credpay:receita_taxas` | Taxa fictícia por cobrança (opcional) |

**Cobrança aprovada de R$ 50,00 (taxa de R$ 1,00):**

| transacao_id | conta | débito | crédito |
|---|---|---|---|
| tx_1 | pagadores_externos | 5000 | |
| tx_1 | lojista:42:a_receber | | 4900 |
| tx_1 | credpay:receita_taxas | | 100 |

**Estorno:** a transação `tx_2` faz os lançamentos inversos, referenciando `tx_1`.

- Tabelas: `contas`, `transacoes_ledger`, `lancamentos(transacao_id, conta_id, debito, credito)`.
- Regra verificável por teste: `SUM(debito) = SUM(credito)` por transação e no total.
- Saldo = soma dos lançamentos da conta (pode ter uma visão materializada depois).
- A aprovação, os lançamentos e o outbox do evento de resultado ficam **na mesma transação** do processador.

## 7. Eventos (RabbitMQ)

Exchange `credpay.eventos` (topic). Todo evento tem envelope fixo:

```json
{ "eventoId": "evt_01J...", "tipo": "cobranca.aprovada", "ocorridoEm": "2026-12-10T14:03:00-03:00",
  "lojistaId": "42", "dados": { "cobrancaId": "cob_01J...", "valor": 5000, "referenciaExterna": "pedido-1042" } }
```

| Routing key | Publicado por | Consumido por |
|---|---|---|
| `cobranca.criada` | api-cobrancas | processador |
| `cobranca.aprovada` / `cobranca.recusada` | processador | webhook-dispatcher |
| `estorno.solicitado` | api-cobrancas | processador |
| `cobranca.estornada` | processador | webhook-dispatcher |

- **Transactional Outbox** (já existe no CredPay): o evento é gravado na tabela `outbox` na mesma transação da mudança de estado. Um publicador lê o outbox e manda para o RabbitMQ. Se o RabbitMQ cair, nada se perde.
- Fila com **dead-letter queue** para mensagens que falham N vezes, visível no painel.

## 8. Webhooks

```http
POST https://pedidos.local/webhooks/credpay
CredPay-Evento-Id: evt_01J...
CredPay-Timestamp: 1765386180
CredPay-Assinatura: v1=hex(HMAC_SHA256(segredo_do_lojista, timestamp + "." + corpo))

{ ...mesmo envelope do evento... }
```

- **Assinatura HMAC** com segredo por lojista. O receptor recalcula, compara em tempo constante e recusa timestamp com mais de 5 min (evita replay).
- **Entrega at-least-once:** `2xx` = entregue. Outro código ou timeout = reenvio com backoff exponencial (ex.: 1 min, 5 min, 30 min, 2 h, 6 h) até um limite, depois `FALHOU` e aparece no painel com botão de reenviar.
- Tabela `entregas_webhook(evento_id, url, tentativa, status_http, proxima_tentativa_em)` para auditoria.
- O receptor **precisa ser idempotente** pelo `CredPay-Evento-Id`, porque o mesmo webhook pode chegar duas vezes.

## 9. Saga do pedido (lado do sistema de pedidos)

Saga **orquestrada** pelo `pedidos-service`.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant P as pedidos-service
    participant CP as CredPay
    participant R as Restaurante (simulado)
    C->>P: cria pedido
    P->>P: pedido AGUARDANDO_PAGAMENTO
    P->>CP: POST /v1/cobrancas (Idempotency-Key = pedido-id)
    CP-->>P: 202 PENDENTE
    CP-->>P: webhook cobranca.aprovada
    P->>R: envia pedido
    alt restaurante aceita
        R-->>P: aceito
        P->>P: pedido CONFIRMADO
    else restaurante recusa (compensação)
        R-->>P: recusado
        P->>CP: POST /v1/cobrancas/{id}/estornos
        CP-->>P: webhook cobranca.estornada
        P->>P: pedido CANCELADO_REEMBOLSADO
    end
```

- Se vier `cobranca.recusada`, o pedido vai direto para `CANCELADO`.
- Se o webhook não chegar em X minutos, um job do pedidos-service faz `GET /v1/cobrancas/{id}` (reconciliação).
- Usar o **id do pedido como Idempotency-Key** garante que reenviar o pedido nunca cobra duas vezes.

## 10. Cenários de falha

| O que acontece | O que o sistema faz |
|---|---|
| Pedidos dá timeout e reenvia a criação | Mesma `Idempotency-Key` devolve a mesma cobrança, sem duplicar |
| Duas requisições iguais chegam ao mesmo tempo | `UNIQUE (lojista, chave)` deixa só uma criar. A outra lê o resultado |
| RabbitMQ fora do ar | Eventos ficam no outbox e saem quando ele volta |
| Processador cai no meio | Transação não confirmada é desfeita. A mensagem volta para a fila e é reprocessada. `eventos_processados` evita lançar duas vezes no ledger |
| Webhook falha ou o lojista está fora do ar | Reenvio com backoff. Depois do limite, aparece no painel para reenvio manual. O lojista também pode consultar por `GET` |
| Mesmo webhook chega duas vezes | O receptor ignora pelo `CredPay-Evento-Id` |
| Estorno pedido duas vezes | `Idempotency-Key` + transição `APROVADA → ESTORNO_PENDENTE` só acontece uma vez |
| Alguém forja um webhook | Assinatura HMAC não confere: `401` |

## 11. Modelo de dados (CredPay)

```mermaid
erDiagram
    LOJISTA ||--o{ API_KEY : tem
    LOJISTA ||--o{ COBRANCA : cria
    COBRANCA ||--o{ ESTORNO : pode_ter
    COBRANCA ||--o{ TRANSACAO_LEDGER : gera
    TRANSACAO_LEDGER ||--|{ LANCAMENTO : contem
    CONTA ||--o{ LANCAMENTO : recebe
    LOJISTA ||--o{ IDEMPOTENCIA : registra
    OUTBOX }o--|| COBRANCA : publica_sobre
    ENTREGA_WEBHOOK }o--|| OUTBOX : entrega
```

- `api_key` guardada como **hash**, mostrada uma única vez na criação.
- `cobranca(id, lojista_id, valor_centavos, moeda, status, referencia_externa, versao, criado_em)`.
- Todas as migrações via **Flyway**.

## 12. Segurança

- API key por lojista (hash no banco, prefixo visível tipo `cp_test_...`), escopo só nas cobranças daquele lojista.
- Isolamento por lojista em todas as consultas (já existe isolamento por conta no CredPay).
- Segredo de webhook por lojista, com rotação.
- Painel continua com Spring Security, sessão + CSRF e login Google.
- Sem dado pessoal real: tudo fictício.

## 13. Observabilidade

- **Correlation id** (`X-Request-Id`) propagado da API até o webhook, nos logs.
- Logs estruturados (JSON) com `cobrancaId`, `eventoId`, `lojistaId`.
- Métricas pelo Spring Boot Actuator: cobranças por status, tempo até decisão, webhooks falhos, tamanho da DLQ e do outbox.
- Painel mostra entregas de webhook e mensagens na DLQ.

## 14. Testes que provam o design

- **Testcontainers** (PostgreSQL + RabbitMQ) nos testes de integração.
- Teste de **concorrência**: N threads com a mesma `Idempotency-Key` → 1 cobrança só.
- Teste de **invariante do ledger**: débitos = créditos depois de aprovar e estornar.
- Teste de **assinatura**: corpo alterado ou timestamp velho → recusado.
- Teste **ponta a ponta** no `docker-compose`: pedido → cobrança → webhook → estorno.

## 15. Como evoluir depois (só se fizer sentido)

- Provedor real em **sandbox** atrás de uma interface `ProvedorPagamento` (Adapter), mantendo o fluxo atual.
- Estorno parcial.
- Kafka no lugar do RabbitMQ, se uma vaga específica pedir.
- OAuth2 client credentials no lugar de API key.
