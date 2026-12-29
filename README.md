# CredPay

[![Transaction Service CI](https://github.com/Joaomagh/credpay/actions/workflows/transacoes-service-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/transacoes-service-ci.yml)
[![Processing Service CI](https://github.com/Joaomagh/credpay/actions/workflows/processamento-service-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/processamento-service-ci.yml)
[![Application Flow CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-flow-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-flow-ci.yml)
[![Images CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-images-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-images-ci.yml)
[![Compose CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-compose-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-compose-ci.yml)
[![Secret Scan](https://github.com/Joaomagh/credpay/actions/workflows/secret-scan.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/secret-scan.yml)
[![SonarQube analysis](https://github.com/Joaomagh/credpay/actions/workflows/sonarqube.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/sonarqube.yml)

Billing app for freelancers and small businesses that track charges in spreadsheets: clients, charges and received payments, with overdue ones first. Built with **Java 21, Spring Boot 4 and Angular**, and running in production as a demo. It also exposes a simulated payment API that [ingressos.dev](https://github.com/Joaomagh/ingressos) consumes.

**▶ [Live demo](https://credpay.joaomagdev.workers.dev)** · sign in with Google or create an account with e-mail and password.

> **Demo mode:** data and money are fictitious. Each account is limited to 10 clients and 30 charges, and accounts unused for 7 days are deleted. The interface and the code are in Portuguese.

![Creating a charge, seeing it in the list sorted by urgency, copying a reminder, recording the payment and switching to dark theme](docs/img/fluxo.gif)

| Charges | Dark theme |
| --- | --- |
| ![Charge list with open, overdue and received totals](docs/img/02-cobrancas.jpg) | ![Charge list in dark theme](docs/img/06-escuro.jpg) |
| **Sign-in** | **Charge detail** |
| ![Sign-in screen](docs/img/01-entrada.jpg) | ![Overdue charge with payment form](docs/img/03-detalhe.jpg) |
| **Clients** | **Mobile** |
| ![Client list](docs/img/04-clientes.jpg) | <img src="docs/img/05-celular.jpg" alt="Charges on mobile" width="260"> |

## Features

- Google (OpenID Connect with PKCE) or e-mail and password sign-in, server-side sessions with CSRF protection
- Clients and charges with filters, totals and a full history of canceled items
- Manual payment recording (a user statement, with no bank confirmation)
- Simulated payment API (`/v1`): API keys, idempotency, asynchronous decision, double-entry ledger, signed webhooks and full refunds

## Engineering highlights

| Problem | Solution | Test |
| --- | --- | --- |
| A retry after a network failure | The same idempotency key returns the same charge instead of creating another, even with concurrent calls. | [CobrancaPersistenceIntegrationTest](transacoes-service/src/test/java/br/com/credpay/transacoes/infrastructure/persistence/CobrancaPersistenceIntegrationTest.java) |
| One account reading another's data | Every query is scoped to the account. | [CobrancasServiceTest](transacoes-service/src/test/java/br/com/credpay/transacoes/application/CobrancasServiceTest.java) |
| Abuse of a public demo | Rate limits per account and per IP, plus quotas. | [LimitesDemoTest](transacoes-service/src/test/java/br/com/credpay/transacoes/api/LimitesDemoTest.java) |
| Demo data piling up | Inactive accounts are purged in batches. | [ExpurgoContasDemoTest](transacoes-service/src/test/java/br/com/credpay/transacoes/application/ExpurgoContasDemoTest.java) |

## Architecture

```mermaid
flowchart LR
    U["Browser"] --> W["Cloudflare Worker<br/>Angular + route allowlist"]
    W --> A["Spring Boot API<br/>Oracle Cloud VM + Caddy"]
    A --> DB[("PostgreSQL<br/>Neon")]
```

The repository also keeps an earlier asynchronous transaction simulator (RabbitMQ, transactional outbox, dead-letter queue) that runs locally and in CI only.

## Stack

- **Backend:** Java 21, Spring Boot 4, Spring Security, Maven
- **Data:** PostgreSQL, Flyway, `BigDecimal` for money
- **Frontend:** Angular 22, responsive, light and dark themes
- **Quality and delivery:** GitHub Actions, Testcontainers, Playwright, SonarQube, gitleaks, Docker

## Run it locally

1. **Backend:** follow the [Docker Compose quickstart](infra/compose/README.md).
2. **Frontend:** follow the [Angular guide](frontend/README.md), then open http://127.0.0.1:4200.
3. **Walkthrough:** [billing demo script](docs/COBRANCAS_DEMO.md).

Java tests: `./mvnw verify` inside each service (integration suites need Docker). Angular tests: `npm test` in `frontend/`.

## More (in Portuguese)

[How CredPay works](docs/ENTENDA_O_CREDPAY.md) · [Specification](spec.md) · [Backlog](docs/BACKLOG.md) · [Deploy](docs/DEPLOY.md) · [v1 validation](docs/V1_VALIDATION.md) · [Security triage](infra/security/TRIAGE.md)

**João Pedro Magalhães**: direction, architecture and scope decisions, and acceptance. [GitHub profile](https://github.com/Joaomagh)

Licensed under the [MIT License](LICENSE).
