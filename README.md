# CredPay | Gestão de cobranças

Sistema de cobranças em **Java 21 e Spring Boot 4**, com interface Angular, **publicado e funcionando**. Profissionais e pequenos negócios que hoje cobram por planilha organizam clientes, cobranças e recebimentos, vendo primeiro quem está atrasado. A API de pagamento (fictícia) **já é usada por outro sistema**: a loja [ingressos](https://github.com/Joaomagh/ingressos) aprova pedidos por ela, com webhook assinado.

**Demo:** [credpay.joaomagdev.workers.dev](https://credpay.joaomagdev.workers.dev). Entre com Google ou crie uma conta com e-mail e senha. Os dados são fictícios, com limite de 10 clientes e 30 cobranças por conta; contas sem acesso por 7 dias são apagadas.

[![Transaction Service CI](https://github.com/Joaomagh/credpay/actions/workflows/transacoes-service-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/transacoes-service-ci.yml)
[![Processing Service CI](https://github.com/Joaomagh/credpay/actions/workflows/processamento-service-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/processamento-service-ci.yml)
[![Application Flow CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-flow-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-flow-ci.yml)
[![Images CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-images-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-images-ci.yml)
[![Compose CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-compose-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-compose-ci.yml)
[![Secret Scan](https://github.com/Joaomagh/credpay/actions/workflows/secret-scan.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/secret-scan.yml)
[![SonarQube analysis](https://github.com/Joaomagh/credpay/actions/workflows/sonarqube.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/sonarqube.yml)

![Criar uma cobrança, vê-la na lista ordenada pela urgência, copiar o lembrete de uma cobrança vencida, registrar o recebimento e trocar para o tema escuro](docs/img/fluxo.gif)

| Cobranças | Tema escuro |
| --- | --- |
| ![Lista de cobranças com totais em aberto, vencidas e recebidas no mês](docs/img/02-cobrancas.jpg) | ![Lista de cobranças no tema escuro](docs/img/06-escuro.jpg) |
| **Entrada** | **Detalhe da cobrança** |
| ![Tela de entrada com Google ou e-mail](docs/img/01-entrada.jpg) | ![Detalhe de cobrança vencida com registro de recebimento](docs/img/03-detalhe.jpg) |
| **Clientes** | **Celular** |
| ![Cadastro e lista de clientes](docs/img/04-clientes.jpg) | <img src="docs/img/05-celular.jpg" alt="Cobranças no celular" width="260"> |

*Imagens com dados fictícios de um servidor local de demonstração. Tema claro é o padrão; o escuro fica no botão de lua.*

## O que faz

- **Contas:** entrada com Google (OpenID Connect/PKCE) ou e-mail e senha, sessão no servidor com CSRF e dados isolados por conta. Contas nunca são associadas automaticamente pelo e-mail.
- **Clientes:** cadastrar, renomear e consultar, com lista paginada.
- **Cobranças:** criar com descrição, valor em reais e vencimento; editar enquanto pendente; cancelar mantendo o histórico; filtrar por situação (em aberto, vencidas, pagas, canceladas) e ver os totais.
- **Recebimento manual:** informar a data e confirmar o valor integral muda a cobrança para Paga. É uma declaração da pessoa, sem confirmação bancária.
- **Reenvio seguro:** o mesmo pedido com a mesma chave de idempotência não cria uma cobrança duplicada após falha de rede ou recarga.
- **Gateway de pagamento fictício (API `/v1`):** chave de API, pagamento com idempotência, decisão assíncrona com ledger em partidas dobradas, webhook assinado com HMAC e estorno total. Publicado em 12/12 para ser consumido por outro projeto; o dinheiro é simulado ([proposta](docs/PROPOSTA_GATEWAY_PAGAMENTO.md), épico G no [backlog](docs/BACKLOG.md)).

## Stack

| Camada | Implementação |
| --- | --- |
| Backend | Java 21, Spring Boot 4, Spring Security, Maven Wrapper |
| Dados | PostgreSQL, Flyway, valores monetários com `BigDecimal` |
| Frontend | Angular 22, responsivo, tema claro/escuro, [design system](docs/PROPOSTA_GATEWAY_PAGAMENTO.md#direção-de-interface-joão-10122026) com tokens |
| Publicação | Cloudflare Worker (borda e allowlist de rotas) → API em Docker numa VM Oracle Cloud, atrás de Caddy → Neon Free (PostgreSQL), sem custo |
| Qualidade | GitHub Actions, Testcontainers, Playwright, SonarQube, gitleaks, backup/restore semanal do banco |
| Legado | Simulador de transações assíncronas com RabbitMQ, Transactional Outbox e DLQ (só local e CI) |

```mermaid
flowchart LR
    U["Navegador"] --> W["Cloudflare Worker<br/>Angular + allowlist"]
    W -->|"/auth, /clientes, /cobrancas"| A["API Spring Boot<br/>VM Oracle + Caddy"]
    A --> DB[("PostgreSQL<br/>Neon")]
```

## Executar localmente

1. **Backend:** siga o [quickstart de Docker Compose](infra/compose/README.md). No Windows, o roteiro usa JDK 21, PowerShell 7.3+ e Docker com engine Linux.
2. **Interface:** com o backend ativo, siga o [guia do Angular](frontend/README.md). A interface abre em [127.0.0.1:4200](http://127.0.0.1:4200).
3. **Jornada:** o [roteiro de cobranças](docs/COBRANCAS_DEMO.md) cobre entrar, cadastrar cliente, criar cobrança e registrar o recebimento. O [roteiro do legado](docs/DEMO.md) cobre o simulador assíncrono.

Testes Java: `./mvnw.cmd --batch-mode --no-transfer-progress verify` dentro de cada serviço (`./mvnw` em Linux/macOS; as suítes de integração precisam de Docker). Testes Angular: `npm test` em `frontend/`.

## Documentação

| Leitura | Conteúdo |
| --- | --- |
| [Entenda o CredPay](docs/ENTENDA_O_CREDPAY.md) | Exemplo ponta a ponta, decisões de engenharia e pendências |
| [Especificação](spec.md) | Contratos, decisões técnicas, testes e evidências |
| [Backlog](docs/BACKLOG.md) | Histórias, critérios de aceite e estado |
| [Plano do projeto](CREDPAY_PLAN.md) | Objetivo, fases e critérios de fechamento |
| [Publicação](docs/DEPLOY.md) | Worker, API na Oracle (Render como reserva) e Neon, sem domínio |
| [Validação da v1](docs/V1_VALIDATION.md) · [Triagem de segurança](infra/security/TRIAGE.md) · [SonarQube](docs/SONARQUBE_CI.md) | Evidências de qualidade e achados abertos |

**João Pedro Magalhães**, engenheiro de software do projeto: direção, decisões de arquitetura e escopo, e aceites. [Perfil no GitHub](https://github.com/Joaomagh)

O repositório ainda não declara uma licença.
