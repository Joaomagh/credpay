# CredPay | Gestão de cobranças e acompanhamento de recebimentos

[![Transaction Service CI](https://github.com/Joaomagh/credpay/actions/workflows/transacoes-service-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/transacoes-service-ci.yml)
[![Processing Service CI](https://github.com/Joaomagh/credpay/actions/workflows/processamento-service-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/processamento-service-ci.yml)
[![Application Flow CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-flow-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-flow-ci.yml)
[![Images CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-images-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-images-ci.yml)
[![Compose CI](https://github.com/Joaomagh/credpay/actions/workflows/credpay-compose-ci.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/credpay-compose-ci.yml)
[![Secret Scan](https://github.com/Joaomagh/credpay/actions/workflows/secret-scan.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/secret-scan.yml)
[![SonarQube analysis](https://github.com/Joaomagh/credpay/actions/workflows/sonarqube.yml/badge.svg)](https://github.com/Joaomagh/credpay/actions/workflows/sonarqube.yml)

> Em evolução para gestão de cobranças e acompanhamento de recebimentos de profissionais e pequenos negócios.

**Implementado:** cadastro, lista paginada e consulta de clientes da própria conta, além de criação de cobranças com descrição, valor em reais e vencimento, lista por situação e detalhe. Em aberto inclui vencidas; atraso usa o relógio de São Paulo. A tela preserva o pedido para reenvio seguro após falha de conexão ou reload. API Java/Spring Boot, persistência PostgreSQL e interface Angular. [Estado comprovado dos incrementos](docs/DELIVERY_STATUS.md).

A base também conserva o simulador de transações assíncronas com RabbitMQ: criar uma transação fictícia em reais, acompanhar o processamento e consultar o resultado por UUID. A aprovação segue um limite configurável por moeda.

**Acesso:** Google por OpenID Connect/PKCE ou cadastro próprio com e-mail e senha, com sessão no backend e conta individual vazia. A entrada segue direto para Clientes; temas claro/escuro e cadastro responsivo fazem parte da interface. João confirmou Google real local e cliente preservado após sair/entrar. A publicação e a configuração do destino continuam pendentes. [Preparar Google](docs/GOOGLE_SETUP.md) · [Cadastro próprio e limites](docs/EMAIL_REGISTRATION.md).

**Recebimento manual integrado:** informar a data e confirmar o valor integral muda a cobrança para Paga. Repetir a mesma data preserva o histórico; outra data não o sobrescreve. Isso registra uma declaração do usuário, sem confirmação bancária. Uma nutricionista é o possível primeiro caso de uso, sem restringir o produto a essa profissão ou declarar uso real. [Escopo e critérios do MVP](CREDPAY_PLAN.md#primeiro-mvp-de-cobranças) · [Backlog de cobranças](docs/BACKLOG.md#evolução-do-produto--gestão-de-cobranças-26112026) · [Roteiro da jornada](docs/COBRANCAS_DEMO.md)

Os dados das demonstrações são fictícios. A aprovação de uma transação no simulador não comprova um recebimento. Integração com provedor será uma etapa posterior, começando em ambiente de testes.

**João Pedro Magalhães · Engenheiro de software no projeto CredPay**

Responsável pela direção do projeto, pelas decisões de arquitetura e escopo e pelos aceites locais. [Perfil no GitHub](https://github.com/Joaomagh)

## O que dá para demonstrar

- **Clientes** — no modo de contas, cadastrar um nome, consultar o cadastro e percorrer a lista de 20 clientes por página. Outra conta não acessa esses cadastros. A página `/cadastros/clientes` tem endereço separado da API `/clientes`. [Guia de clientes](frontend/README.md#clientes-no-perfil-de-contas)
- **Nova cobrança** — selecionar um cliente, definir descrição, valor BRL e vencimento. Mesmo pedido/chave preserva o registro original; alteração retorna conflito. Recuperação na aba fica separada por conta, sem exibir IDs técnicos. Não efetua débito ou envio automático ao cliente. [Guia de cobranças](frontend/README.md#nova-cobrança)
- **Acompanhamento e recebimento** — lista paginada por situação, cliente identificado pelo nome e detalhe com valor exato/vencimento. Em aberto inclui vencidas. Registrar recebimento integral mostra Paga, data informada e instante do registro; o item sai de abertas/vencidas. [Guia de consulta](frontend/README.md#consulta-de-cobranças)
- **Nova transação** — enviar um valor pelo console Angular, receber o estado `PENDENTE` e acompanhar o pedido pelo mesmo UUID.
- **Consulta** — ver o estado atualizado, inclusive `APROVADA` ou `REJEITADA`, e retomar a consulta com o identificador.
- **Reenvio seguro** — repetir o mesmo pedido com a mesma `Idempotency-Key` preserva a resposta original. Reutilizar a chave para outro pedido retorna conflito.
- **Contas** — cadastrar com e-mail/senha ou entrar com Google, sem associar contas automaticamente pelo endereço. O cadastro próprio usa hash e limites de tentativas; confirmação de e-mail e recuperação ainda não estão disponíveis. A sessão inclui CSRF e isolamento dos dados. [Guia de acesso](frontend/README.md#entrada-no-perfil-de-contas)
- **Recuperação** — com o processador indisponível, o pedido permanece pendente. Quando ele volta, o processamento pode concluir a transação original. O roteiro de diagnóstico também reproduz eventos sem rota e confirma a recuperação sem duplicar registros.

## Como funciona

```mermaid
flowchart LR
    UI["Aplicação Angular"] -->|"Sessão, clientes, cobranças e recebimentos"| T["API Java / Serviço de Transações"]
    T <-->|"Contas, clientes, cobranças, recebimentos e legado"| DBT[("PostgreSQL de Transações")]
    UI -->|"Transações fictícias: legado"| T
    T -->|"TransacaoCriada"| MQ["RabbitMQ"]
    MQ -->|"TransacaoCriada"| P["Serviço de Processamento"]
    P <-->|"Decisões e outbox"| DBP[("PostgreSQL de Processamento")]
    P -->|"TransacaoProcessada"| MQ
    MQ -->|"TransacaoProcessada"| T
```

O fluxo de cobranças grava cliente, cobrança e recebimento no PostgreSQL da API. A conta vem da sessão; constraints e transações impedem acesso cruzado e recebimento duplicado. A situação deriva do vencimento no relógio de São Paulo e da existência do recebimento integral. Esse fluxo não depende de uma aprovação do simulador.

No legado, `POST /transacoes` responde `201 Created` com estado pendente. O processador aplica a regra de limite em segundo plano e devolve o resultado por evento; `GET /transacoes/{id}` consulta o estado. Cada serviço grava dados e intenção de publicar no mesmo commit local, usando **Transactional Outbox**. Os consumidores preservam o resultado diante de reentregas.

| Camada | Implementação |
| --- | --- |
| Backend | Dois serviços com Java 21, Spring Boot 4 e Maven Wrapper |
| Autenticação da demo | Spring Security, sessão no servidor, CSRF e autorização por conta |
| Dados | PostgreSQL por serviço, migrations Flyway e valores monetários com `BigDecimal` |
| Mensageria | RabbitMQ, filas quorum, confirmações de publicação, retry limitado e DLQ |
| Frontend | Angular 22 com interface responsiva e criação/consulta pela API real |
| Entrega e diagnóstico | Docker Compose, Kubernetes com kind, GitHub Actions, Actuator e Micrometer |

## Executar localmente

1. **Backend.** Siga o [quickstart de Docker Compose](infra/compose/README.md) para construir as imagens, preparar a infraestrutura, ativar os consumidores e rodar a demo. No Windows, o roteiro usa JDK 21, PowerShell 7.3+ e Docker com engine Linux acessível.
2. **Interface.** Com o backend ativo, siga o [guia do Angular](frontend/README.md) para instalar as dependências pelo lockfile e iniciar o servidor local. A interface abre em [127.0.0.1:4200](http://127.0.0.1:4200).
3. **Teste o produto.** Siga o [roteiro de cobranças](docs/COBRANCAS_DEMO.md): entre, cadastre um cliente, crie uma cobrança e registre o recebimento integral. O roteiro distingue atualização do ambiente existente, evidência automatizada e aceite pessoal. Para o legado assíncrono, o [roteiro anterior](docs/DEMO.md) conserva aprovação, rejeição e recuperação.

Para verificar os módulos Java, execute `./mvnw.cmd --batch-mode --no-transfer-progress verify` no PowerShell, dentro de cada serviço. Em Linux ou macOS, use `./mvnw`. As suítes de integração precisam de Docker com engine Linux para iniciar PostgreSQL e RabbitMQ descartáveis.

## Qualidade e estado da v1

- **Bloqueio de publicação.** APT e os três achados anteriores do cliente AMQP foram corrigidos. O [inventário nativo de 16/11](https://github.com/Joaomagh/credpay/actions/runs/43813561379) registrou zero achados nos quatro alvos dos aplicativos, mas PostgreSQL Bookworm ainda tinha 4 CRITICAL/135 HIGH e a candidata Alpine 1 CRITICAL/44 HIGH. A base de vulnerabilidades muda as contagens; os achados completos e a avaliação de uma imagem derivada estão na [triagem](infra/security/TRIAGE.md). HTTPS, retenção e limites no destino continuam pendentes.
- **Análise contínua.** SonarQube importa cobertura Java, Angular, Python e dos helpers PowerShell medidos. A [PR #243](https://github.com/Joaomagh/credpay/pull/243) passou sete checks e o gate; quatro cenários também rodaram no runtime local Workers. O bot apontou seis novos riscos de dependência ainda sem triagem detalhada. Gate verde não os encerra. [Pipeline e limites](docs/SONARQUBE_CI.md) · [Backlog](docs/BACKLOG.md)
- **Testes.** Os cenários incluem concorrência, rollback, duplicatas, reentrega e fluxo com PostgreSQL e RabbitMQ reais. O CI de navegador exercita o legado e as contas em desktop/celular, incluindo cadastro por e-mail, conta vazia e cliente preservado após reentrada. [Validação da v1](docs/V1_VALIDATION.md) · [Jornadas com cadastro](https://github.com/Joaomagh/credpay/actions/runs/46104398038)
- **Operação local.** A execução assistida validou Compose, persistência e recuperação em Kubernetes, além do diagnóstico por métricas dos dois publicadores. Os aplicativos rodaram sem privilégios no recorte testado. [Kubernetes local](infra/k8s/LOCAL.md) · [Diagnóstico por métricas](infra/observability/README.md)
- **Segurança.** O corte histórico de 04/11 do candidato `51f8476` não tinha HIGH/CRITICAL nos quatro alvos de aplicativos então analisados; não incluía banco e broker. O inventário ampliado atual acima substitui esse recorte para decisões de publicação. [Validação histórica](docs/V1_VALIDATION.md#manutenção-das-imagens--0411) · [Triagem](infra/security/TRIAGE.md)
- **Fechamento.** O candidato operacional da v1 está registrado. A promoção aguarda o ensaio autônomo e a revisão final do corte. A demo pública está em planejamento. [Candidato da v1](docs/V1_CANDIDATE.md) · [Plano da demo pública](docs/PUBLIC_DEMO_PLAN.md)

## Documentação

| Leitura | Conteúdo |
| --- | --- |
| [Relatório do projeto e do backlog](docs/ENTENDA_O_CREDPAY.md) | Exemplo ponta a ponta, decisões de engenharia, entregas e pendências |
| [Backlog detalhado](docs/BACKLOG.md) | Histórias, critérios de aceite, dependências e histórico |
| [Especificação](spec.md) | Contratos, decisões técnicas, testes, evidências e limites |
| [Plano do projeto](CREDPAY_PLAN.md) | Objetivo, fases e critérios de fechamento |
| [Confirmação de falha](docs/CONFIRMACAO_FALHA.md) | Aplicação controlada de `FALHOU` e limites operacionais |

O repositório ainda não declara uma licença.
