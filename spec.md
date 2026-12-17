# CredPay — Especificação Técnica Viva

> Fonte de verdade do sistema que existe hoje. Preencher somente com decisão tomada, contrato aceito ou comportamento comprovado. Planos futuros ficam em `CREDPAY_PLAN.md`; próximas ações ficam em `task.md`.

**Última atualização:** 2026-11-26 (direção de produto em §1.1 e registro em §9.175; evidências anteriores mantêm suas datas).

**Fase atual:** transição para gestão de cobranças e acompanhamento de recebimentos, aprovada por João em 26/11/2026. A definição inicial está no plano; a implementação existente continua sendo o simulador. O fechamento da base v1, inventários, ensaio pessoal e lacunas de publicação mantêm seus aceites pendentes. Pesquisa de sandbox separada por João em18/10, incompleta e sem aceite/liberação; frontend retomado em22/10; servidores Prometheus/Grafana adiados. Métricas/diagnóstico HTTP preservados.

**Estado:** fluxo POST → duas outboxes → GET APROVADA/REJEITADA, idempotência, concorrência, retry/DLQ e recuperação comprovados nos cenários registrados. FALHOU percorreu transporte/encerramento causal em cenário controlado (§9.96); isso não o transforma em mecanismo operacional genérico. Kubernetes descartável hospedado comprovou startup/persistência, fluxo/replay/parada/recuperação (§9.93/9.97); Primeiro percurso Compose pessoal passou em22/10 (§9.125); Validate Kubernetes local assistido passou em25/10 (§9.136.6), e Remove próprio também passou. Run/Remove do diagnóstico causal por métricas passaram localmente em25/10 (§9.138.1); explicação e autonomia pessoais continuam adiadas. Flags seguem desligados por padrão e ativação exige roteiro. Migração de plataforma/imagem dos apps e exportação de métricas opt-in integradas (§9.94/9.98); nenhum deploy externo autorizado. Sandbox tem core mínimo, negativos parciais e limites de CPU/memória sob excesso comprovados somente no Linux CI (§9.100–9.108), com baseline sem aceite pelos advisories; não contém comprovadamente o agente atual.

## 1. Contexto e limites atuais

A implementação atual do CredPay é um laboratório de processamento assíncrono de transações, sem dinheiro ou integrações financeiras reais. A evolução de produto aprovada em 26/11 está em §1.1, sem nova funcionalidade de cobranças entregue por essa decisão. Possui dois serviços independentes em monorepo:

- `transacoes-service`: recebe pedidos, valida regras de entrada, mantém o estado consultável e publica eventos;
- `processamento-service`: consome pedidos de processamento, decide o resultado e publica o evento correspondente.

**Implementado:** `transacoes-service` com CI, regras de domínio, PostgreSQL/Flyway e endpoints de criação e consulta. A criação persiste a transação `PENDENTE`, exige chave idempotente, distingue primeira criação, replay equivalente e conflito, e grava atomicamente um `TransacaoCriada` v1 na outbox. O produtor declara uma exchange RabbitMQ durável e pode publicar manualmente uma pendência, marcando-a somente após `ack` sem retorno. O `processamento-service` é independente, com build reproduzível, health check HTTP, decisão `APROVADA`/`REJEITADA`, adapter JPA/Flyway para o snapshot e adapter JDBC para gravar a intenção `TransacaoProcessada` v1 atomicamente em PostgreSQL.

**Processamento implementado:** o processador exige valor e limite não nulos e estritamente positivos. A aplicação carrega limites externos por moeda; o caso de uso transacional grava decisão e intenção de saída atomicamente, reutiliza o registro no replay equivalente e serializa entradas concorrentes que compartilham `eventId` ou `transactionId`. A migration V2 cria a outbox própria com backfill dos resultados V1; o caso de uso de publicação lê uma pendência e a marca após `ack` sem return. Um scheduler opt-in de réplica única pode chamar esse caso de uso. O listener chama o registro somente quando topologia e listener são habilitados explicitamente; rejeição permanente, retry limitado e reentrega após perda de conexão entre commit/ack foram testados em PostgreSQL/RabbitMQ reais. A recusa da DLQ cheia, retenção e recuperação foram comprovadas na fixture, não em ambiente operacional. O adapter PostgreSQL do primeiro serviço é validado isoladamente e pelo fluxo HTTP completo; sua constraint monetária foi testada por SQL direto.

**Fluxo vertical e idempotência comprovados:** domínio final, estado/histórico atômicos, idempotência sequencial/concorrente e replay HTTP original. Parser/topologia/políticas e listener opt-in comprovam commit antes de ack, replay sem novo histórico/Clock, permanentes para DLQ sem retry e três tentativas operacionais com rollback real. Dois JARs reais percorrem POST → processador/duas outboxes → GET APROVADA/REJEITADA; duplicatas dos dois eventos e replay POST preservam cinco tabelas completas, resposta/Location original e GET final. Ativação manual exige conferência do runbook, flags padrão false. Transporte de FALHOU e fluxo Kubernetes foram comprovados em cenários CI controlados (§9.96/9.97); execução DockerDesktop, ensaio de demonstração e critérios restantes de segurança continuam pendentes. Imagens/Compose já foram comprovados no CI. Coordenação entre múltiplas réplicas publicadoras e HA de produção não são capacidades atuais. Sandbox tem implementação/provas parciais no Linux CI, sem aceite completo ou prova de contenção do agente.

**Últimas entregas:** plataforma corrigida dos apps (§9.94), transporte causal FALHOU (§9.96), fluxo no cluster descartável (§9.97), métricas opt-in e referências frontend preservadas (§9.98), adiamento explícito do painel (§9.99), construção/inventário/negativos/triagem/limites CPU e memória do core (§9.100–9.108). Achados do core, controles restantes, lacunas históricas de publicação e ensaio com João seguem abertos. As seções por incremento preservam a evidência histórica; próximo passo vigente em task.md.

### 1.1 Direção de produto aprovada em 26/11/2026

João aprovou **CredPay | Gestão de cobranças e acompanhamento de recebimentos** para público geral. Uma nutricionista é um possível primeiro caso de uso; não houve entrevista, validação de necessidade, piloto ou adoção comprovados neste incremento. O [plano](CREDPAY_PLAN.md#primeiro-mvp-de-cobranças) registra a jornada e o recorte inicial; [C00–C06](docs/BACKLOG.md#evolução-do-produto--gestão-de-cobranças-26112026) distinguem definição, implementação futura e validação de utilidade.

Decisão semântica: `APROVADA` é resultado da regra de limite do simulador e não representa recebimento. As novas cobranças terão contratos e dados próprios, sem conversão automática das transações existentes ou uso da aprovação fictícia para marcá-las pagas. A primeira jornada usará registro manual integral com autoria e auditoria; isso não comprova liquidação bancária.

Decisão de transição: começar clientes e cobranças no serviço de entrada existente, reutilizando a autenticação e isolando todos os dados por conta. Não criar serviço adicional, compartilhar tabelas entre serviços ou renomear os contratos legados por antecipação. Novas rotas serão implementadas por TDD e comprovadas antes de serem apresentadas como disponíveis.

Integração de provedor permanece posterior e começa em ambiente de testes. Não houve contratação, instalação de dependência, movimentação de dinheiro, tratamento de dados reais ou implantação. Pendências técnicas e aceites da base permanecem nos registros históricos; nenhum resultado remoto foi revalidado nesta definição documental.

## 2. Arquitetura vigente

### Contexto

```text
Cliente → transacoes-service ⇄ PostgreSQL
                    ↓ RabbitMQ ↑
          processamento-service ⇄ PostgreSQL
```

A mensageria é assíncrona, com consistência eventual e entrega pelo menos uma vez. O produtor usa idempotência na entrada HTTP, outbox transacional e confirms/returns no RabbitMQ. Os dois consumos idempotentes opt-in e o retorno do resultado já foram comprovados pelo fluxo real; a consulta converge para APROVADA/REJEITADA com histórico causal único.

### Responsabilidades e propriedade dos dados

| Componente | Responsabilidade | Dados próprios |
|---|---|---|
| transacoes-service | entrada, visão consultável, aplicação do resultado e publicação confiável | transações, chaves idempotentes, histórico e outbox |
| processamento-service | decisão idempotente e publicação do resultado | snapshots de processamento e outbox próprios |
| RabbitMQ | transporte e dead-lettering; retry limitado executado pelo consumidor; políticas mínimas de entrada/DLQ versionadas e testadas | mensagens, não fonte de verdade |

## 3. Stack e versões verificadas

| Área | Tecnologia | Versão fixada | Evidência |
|---|---|---:|---|
| Linguagem | Java | 21 | `java -version`: 21.0.6 |
| Framework | Spring Boot | 3.5.16 | parent fixado no `transacoes-service/pom.xml`; teste verde |
| Build | Maven Wrapper | 3.9.16 | `transacoes-service/mvnw.cmd --version` |
| Banco | PostgreSQL | 17.11 | testes de runtime, repository e fluxo HTTP persistente com imagem fixada por digest |
| Mensageria | RabbitMQ | 4.3.5 | exchange do produtor validada em Testcontainers com imagem fixada por digest |
| Infraestrutura de teste | Testcontainers | 1.21.4 | gerenciamento Spring Boot e teste PostgreSQL executado |

Substituir “alvo” por versão exata e comando de verificação quando o build existir.

### 3.1 Baseline aprovada do `transacoes-service`

Esta baseline define o scaffolding do primeiro serviço. Ela foi materializada e verificada em 2026-07-11, sem regra de negócio.

| Item | Decisão |
|---|---|
| Java | 21 LTS |
| Spring Boot | 3.5.16 |
| Build | Maven Wrapper com Maven 3.9.16 |
| `groupId` | `br.com.credpay` |
| `artifactId` | `transacoes-service` |
| Versão do artefato | `0.0.1-SNAPSHOT` |
| Packaging | `jar` |
| Package base | `br.com.credpay.transacoes` |

O serviço terá build independente, com `pom.xml` e Maven Wrapper próprios. O package base conterá a classe de aplicação e será a raiz do component scan. Packages de camadas não serão criados vazios; surgirão apenas quando um incremento exigir classes reais.

#### Dependências iniciais aprovadas

| Dependência | Escopo | Motivo para entrar no scaffolding |
|---|---|---|
| `spring-boot-starter-web` | principal | fornece Spring MVC e servidor HTTP embarcado para o futuro contrato REST e para o health check HTTP |
| `spring-boot-starter-actuator` | principal | fornece `/actuator/health`, verificação operacional exigida na fundação |
| `spring-boot-starter-test` | teste | fornece suporte de teste do Spring Boot, JUnit Jupiter e AssertJ para verificar o contexto e sustentar os próximos ciclos TDD |

Mockito poderá chegar transitivamente pelo starter de teste, mas somente será usado em fronteiras que dificultem teste unitário. Nenhuma versão transitiva será sobrescrita sem necessidade; o gerenciamento de dependências do Spring Boot será a referência inicial.

#### Estrutura mínima futura

```text
transacoes-service/
├── .gitignore
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties
├── src/
│   ├── main/
│   │   ├── java/br/com/credpay/transacoes/
│   │   │   └── TransacoesServiceApplication.java
│   │   └── resources/
│   │       └── application.yml
│   └── test/
│       └── java/br/com/credpay/transacoes/
│           └── TransacoesServiceApplicationTest.java
├── mvnw
├── mvnw.cmd
└── pom.xml
```

O teste inicial verificará apenas que o contexto mínimo sobe. Como scaffolding sem comportamento, ele não exige red prévio; o primeiro comportamento de negócio posterior seguirá red, green e refactor.

#### Comandos de verificação

Executados com sucesso em 2026-07-11:

```powershell
java -version
.\mvnw.cmd --version
.\mvnw.cmd -Dtest=TransacoesServiceApplicationTest test
.\mvnw.cmd package
.\mvnw.cmd spring-boot:run
Invoke-RestMethod http://localhost:8080/actuator/health
```

Resultados observados: Java 21.0.6, Maven 3.9.16, um teste executado sem falhas, package verde, JAR executável e health com estado `UP`.

O teste e o package emitiram warning de autoanexação do Mockito/Byte Buddy no Java 21. Nenhum mock foi escrito neste incremento. O warning não quebrou o build, mas deve ser resolvido ou conscientemente aceito antes de a JVM futura bloquear carregamento dinâmico de agentes.

#### Fora da baseline inicial

- PostgreSQL, driver JDBC, Spring Data JPA e Flyway;
- RabbitMQ e Spring AMQP;
- Testcontainers;
- Bean Validation e OpenAPI;
- Spring Security e Resilience4j;
- Lombok e DevTools;
- registry Prometheus e observabilidade completa;
- Dockerfile, Docker Compose e Kubernetes;
- endpoints de transação, DTOs, entidades e regras de domínio;
- `processamento-service`;
- parent POM ou agregador Maven na raiz;
- Checkstyle, análise de dependências, pipeline CI e imagens OCI.

### 3.2 Baseline aprovada do `processamento-service`

Esta baseline define o segundo serviço como um aplicativo Spring Boot independente, sem API de negócio, consumo RabbitMQ, persistência ou regra de processamento no scaffolding. Foi materializada e verificada em 2026-09-18. Reutilizar as versões já comprovadas reduz variáveis sem criar um parent POM compartilhado.

| Item | Decisão |
|---|---|
| Java | 21 LTS |
| Spring Boot | 3.5.16 |
| Build | Maven Wrapper com Maven 3.9.16 |
| `groupId` | `br.com.credpay` |
| `artifactId` | `processamento-service` |
| Versão do artefato | `0.0.1-SNAPSHOT` |
| Packaging | `jar` |
| Package base | `br.com.credpay.processamento` |

#### Dependências iniciais aprovadas

| Dependência | Escopo | Motivo para entrar no scaffolding |
|---|---|---|
| `spring-boot-starter-web` | principal | disponibiliza o servidor HTTP necessário ao health check operacional; não autoriza endpoint de negócio |
| `spring-boot-starter-actuator` | principal | expõe `/actuator/health` para verificar que o processo está pronto |
| `spring-boot-starter-test` | teste | fornece Spring Test, JUnit Jupiter e AssertJ para o smoke test de contexto e os próximos ciclos TDD |

O serviço terá `pom.xml` e Maven Wrapper próprios. Não haverá código compartilhado entre os serviços nesta etapa; contratos comuns só serão extraídos quando repetição e compatibilidade justificarem.

#### Estrutura mínima implementada

```text
processamento-service/
├── .gitignore
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties
├── src/
│   ├── main/
│   │   ├── java/br/com/credpay/processamento/
│   │   │   └── ProcessamentoServiceApplication.java
│   │   └── resources/
│   │       └── application.yml
│   └── test/
│       └── java/br/com/credpay/processamento/
│           └── ProcessamentoServiceApplicationTest.java
├── mvnw
├── mvnw.cmd
└── pom.xml
```

O smoke test inicia o servidor em porta aleatória e verifica `GET /actuator/health` com `200 OK` e estado `UP`. Como scaffolding sem comportamento, não exigiu red prévio.

#### Fora da baseline inicial

- Spring AMQP, RabbitMQ, filas, bindings, listener, retry e DLQ;
- PostgreSQL, JPA, Flyway e Testcontainers;
- regra de aprovação/rejeição, domínio, DTO, evento de saída e deduplicação;
- endpoints HTTP de negócio, OpenAPI, autenticação e autorização;
- Dockerfile, Docker Compose, Kubernetes, métricas Prometheus e tracing;
- parent POM/agregador, biblioteca compartilhada e dependências novas na raiz;
- workflow de CI próprio, que será um incremento posterior ao build local reproduzível.

#### Evidência do scaffolding

- Maven Wrapper 3.9.16 e Java 21.0.6 confirmados no Windows;
- teste focado e `verify` verdes, ambos com 1 teste, zero falhas, erros ou skips;
- JAR executável `processamento-service-0.0.1-SNAPSHOT.jar` gerado pelo Spring Boot Maven Plugin;
- o primeiro build sem acesso externo falhou ao resolver o parent ainda ausente no cache; a repetição autorizada baixou apenas as dependências aprovadas;
- o script Windows do Maven Wrapper 3.3.4 indexava `Target[0]` quando `~/.m2` era uma pasta comum. Uma guarda mínima para ausência de target corrigiu o bootstrap sem alterar a distribuição Maven nem reduzir validações;
- permanece o warning conhecido de autoanexação Mockito/Byte Buddy no Java 21, mesmo sem mocks escritos neste módulo.

## 4. Configuração e segredos

Cada serviço exige seu próprio PostgreSQL; os testes fornecem URL, usuário e senha fictícia dinamicamente, e a execução real deve recebê-los do ambiente. Não existe perfil sem persistência nem credencial padrão versionada. O `processamento-service` também exige limites por moeda; sua publicação RabbitMQ é opt-in.

| Serviço | Variável | Obrigatória | Valor padrão | Propósito | Sensível |
|---|---|---|---|---|---|
| transacoes-service | `SPRING_DATASOURCE_URL` | sim | nenhum | URL JDBC do PostgreSQL do serviço | não |
| transacoes-service | `SPRING_DATASOURCE_USERNAME` | sim | nenhum | usuário do banco | sim |
| transacoes-service | `SPRING_DATASOURCE_PASSWORD` | sim | nenhum | senha do banco | sim |
| transacoes-service | `SPRING_RABBITMQ_HOST` / `SPRING_RABBITMQ_PORT` | para mensageria e health completo | padrões Spring Boot | endereço AMQP do broker | não |
| transacoes-service | `SPRING_RABBITMQ_USERNAME` / `SPRING_RABBITMQ_PASSWORD` | configurar conforme o broker | padrões Spring Boot; definir no ambiente | autenticação no RabbitMQ | sim |
| transacoes-service | `CREDPAY_OUTBOX_PUBLISHER_ENABLED` | não | `false` | ativa scheduler em uma única réplica | não |
| transacoes-service | `CREDPAY_OUTBOX_PUBLISHER_INTERVAL` | não | `PT1S` | intervalo após terminar um lote e atraso inicial | não |
| processamento-service | `CREDPAY_PROCESSAMENTO_LIMITES_<MOEDA>` | ao menos uma moeda | nenhum | limite decimal positivo da moeda ISO 4217; exemplo fictício `CREDPAY_PROCESSAMENTO_LIMITES_BRL=100.00` | não |
| processamento-service | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | sim | nenhum | conexão ao PostgreSQL próprio | usuário/senha: sim |
| processamento-service | `CREDPAY_OUTBOX_PUBLISHER_ENABLED` | não | `false` | ativa scheduler e indicador RabbitMQ em uma única réplica | não |
| processamento-service | `CREDPAY_OUTBOX_PUBLISHER_INTERVAL` | não | `PT1S` | intervalo após uma tentativa e atraso inicial | não |
| processamento-service | `SPRING_RABBITMQ_HOST` / `SPRING_RABBITMQ_PORT` | para publicação habilitada | padrões Spring Boot | endereço AMQP do broker | não |
| processamento-service | `SPRING_RABBITMQ_USERNAME` / `SPRING_RABBITMQ_PASSWORD` | configurar conforme o broker | padrões Spring Boot; definir no ambiente | autenticação no RabbitMQ | sim |

Valores reais nunca entram neste documento. `.env.example` usa placeholders; arquivos locais de segredo devem ser ignorados pelo Git.

### Contrato de limites por moeda do processador

Decisão de 2026-09-19, registrada antes do código e implementada em TDD no mesmo incremento: cada moeda configurada tem seu próprio limite em `credpay.processamento.limites.<codigo>`. Não há câmbio nem um limite global aplicado a moedas distintas.

| Item | Contrato |
|---|---|
| Tipo | mapa de código ISO 4217 para `BigDecimal`, sem arredondamento |
| Obrigatoriedade | ao menos uma moeda; ausência ou mapa inválido impede inicialização |
| Limite | número estritamente positivo; nenhum valor padrão |
| Código | validado com `Currency`, normalizado para maiúsculas; chaves recebidas pelo objeto que colidam após normalização são erro; precedência entre fontes continua sendo a do Spring |
| Consulta | retorna somente o limite da moeda solicitada; moeda nula ou não configurada lança `IllegalArgumentException` |
| Fronteira | configuração fica fora do domínio puro; `ProcessarTransacaoService` seleciona pela porta `LimitesProcessamento` e delega a decisão ao domínio |
| Exemplo didático | `BRL=100.00` e `USD=20.00`, sem representar política financeira real |
| Fora deste incremento | consumidor, retry/DLQ, persistência, mudança de status, conversão de moeda e atualização dinâmica de configuração |

O futuro consumidor não poderá tratar ausência de política como aprovação ou rejeição financeira. Seu tratamento operacional e confirmação de mensagem serão definidos e testados antes de habilitar o consumo. O contrato HTTP do produtor permanece aceitando moedas válidas; suporte à entrada não significa que já exista política de processamento para todas elas.

#### Evidências do binding e validação de configuração

- **Red inicial:** teste de duas moedas não compilou pela ausência de `LimitesProcessamentoProperties`; após binding mínimo, ficou verde, preservando `100.00/BRL` e `20.123/USD` sem arredondamento.
- **Red das validações:** oito falhas esperadas em doze casos por entradas indevidas, ausência de erro explícito ou consulta sem política.
- **Revisão dos testes:** removida configuração auxiliar que podia mascarar registro por component scan. Com a aplicação real e build limpo, seis assertions falharam e um caso não encontrou o bean; só então foi adicionado `@EnableConfigurationProperties` na aplicação. Três testes de consulta/colisão já estavam verdes.
- **Green final:** 12 testes de configuração e `verify` com 24 testes no módulo, sem falhas, erros ou skips; JAR gerado. O teste HTTP injeta limite fictício explicitamente.
- **CI:** [PR #60](https://github.com/Joaomagh/credpay/pull/60), [Processing Service CI #25](https://github.com/Joaomagh/credpay/actions/runs/35461368661) verde no Linux.
- **Verificações adicionais:** valor vazio e binding de `CREDPAY_PROCESSAMENTO_LIMITES_BRL` cobertos. Uma primeira fixture de ambiente usou nome de fonte inadequado; foi corrigida para `test-systemEnvironment` conforme a [documentação Spring Boot](https://docs.spring.io/spring-boot/reference/features/external-config.html). Essa falha de fixture não é contabilizada como red de negócio.
- **Limites:** sem dependência nova, câmbio, consumidor ou persistência. Avisos de falha de contexto são esperados nos testes negativos; o warning conhecido do agente Mockito permanece.

#### Caso de uso de decisão por moeda

`ProcessarTransacaoService.executar(valor, moeda)` consulta `LimitesProcessamento.limitePara(moeda)` e repassa valor e limite ao domínio `ProcessadorTransacao`. A implementação da porta é o objeto de configuração existente; a aplicação não importa a infraestrutura e o domínio continua sem Spring. A interface existe para essa fronteira concreta, sem factory, DTO ou repositório antecipado.

- **Contrato:** abaixo ou exatamente no limite da moeda resulta em `APROVADA`; acima resulta em `REJEITADA`. Moeda sem política/nula e valor inválido preservam as exceções existentes, sem produzir resultado financeiro.
- **Red:** compilação do teste falhou exclusivamente pela ausência de `ProcessarTransacaoService`.
- **Green:** 9 casos de integração leve, com configuração real e sem mocks: fronteiras BRL, mesmo valor em USD com resultado diferente, moeda ausente/não configurada e valor nulo/zero/negativo.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 33 testes, sem falhas, erros ou skips; JAR gerado. POM e versões não mudaram.
- **CI:** [PR #61](https://github.com/Joaomagh/credpay/pull/61), [Processing Service CI #28](https://github.com/Joaomagh/credpay/actions/runs/35483647905) verde no Linux.
- **Limites:** não há endpoint, listener, deduplicação, banco, gravação de resultado ou evento de saída no processador. Retornar uma decisão não significa completar a transação assíncrona.
- **Próximo:** definir a baseline de processamento idempotente, resultado durável e confirmação da mensagem antes de implementar consumo RabbitMQ.

#### Snapshot imutável da decisão — B02.1

`ResultadoProcessamento` conserva o valor e sua escala decimal, moeda, limite efetivamente consultado e status derivado. `ProcessarTransacaoService` consulta `LimitesProcessamento` exatamente uma vez por decisão e entrega esse mesmo limite à factory de domínio; uma fonte de configuração mutável não pode fazer o status usar um limite e o resultado registrar outro.

- **Red:** os testes com as novas expectativas foram escritos primeiro; a compilação falhou em `testCompile` exclusivamente porque `ResultadoProcessamento` não existia e o caso de uso ainda retornava somente `StatusProcessamento`.
- **Green focado:** 12 testes em `ProcessarTransacaoServiceTest` e `ResultadoProcessamentoTest`, sem falhas, erros ou skips. A factory pública também rejeita moeda nula com `moeda deve ser informada`.
- **Regressão e build:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 36 testes, sem falhas, erros ou skips, e gerou o JAR.
- **CI:** [PR #63](https://github.com/Joaomagh/credpay/pull/63), [Processing Service CI #31](https://github.com/Joaomagh/credpay/actions/runs/36800478555) verde no Linux, com Maven `verify`.
- **Comportamento comprovado:** depois de produzir `APROVADA` com limite `100.00`, alterar a fonte para `50.00` produz uma nova decisão `REJEITADA`, mas não modifica o snapshot anterior. Uma fonte alternante confirma uma única consulta e coerência entre limite/status.
- **Revisão:** P.O. e dev sênior aceitaram o slice; o coordenador revisou diff e suíte. O warning conhecido de autoanexação Mockito/Byte Buddy permanece.
- **Limites:** snapshot em memória não é replay, persistência, idempotência nem auditoria. Não há ID, instante, banco, listener ou evento de saída; POM e dependências não mudaram.
- **Próximo:** definir baseline de persistência própria, schema/precisão e primeiro round-trip PostgreSQL antes de adicionar qualquer dependência.

## 4.1 Modelo de ameaça do AI-Jail

### Objetivo e ativos protegidos

O AI-Jail deve reduzir o alcance de um agente ou processo executado no sandbox caso ele se comporte de forma incorreta, seja induzido por prompt injection ou execute uma ferramenta maliciosa. Os ativos protegidos são:

- arquivos fora do workspace do CredPay, incluindo outros repositórios e dados pessoais do host;
- credenciais, tokens, chaves SSH, arquivos de configuração sensíveis, variáveis de ambiente e sessões autenticadas do host;
- Docker socket, daemon Docker e recursos de outros containers;
- integridade e disponibilidade do host, do Docker Desktop e de sua VM;
- confidencialidade e integridade do workspace, limitando alterações ao que o incremento autorizou;
- serviços e redes locais ou remotos que não tenham sido explicitamente liberados.

O código-fonte do próprio workspace não é secreto para o sandbox: ele precisa ser legível e, durante incrementos autorizados, gravável. Backups, histórico Git e revisão de diff continuam necessários porque o sandbox não impede toda alteração indevida dentro desse workspace.

### Acessos permitidos

O desenho do sandbox poderá conceder somente:

- leitura do workspace montado e escrita nele quando exigida pelo incremento aprovado;
- diretórios temporários isolados e descartáveis necessários às ferramentas;
- ferramentas locais previamente incluídas na imagem e processos sem privilégio;
- rede negada por padrão; exceções de egress devem ter destino e finalidade explícitos e ser aplicadas por proxy ou firewall verificável;
- variáveis não sensíveis estritamente necessárias à execução.

Não são permitidos mounts da home, raiz do host, credenciais, Docker socket ou sockets equivalentes; modo privilegiado; capabilities adicionais sem justificativa; acesso genérico à rede local ou à internet; nem herança de segredos do ambiente do host.

### Ameaças consideradas

- leitura, cópia, modificação ou exclusão de arquivos fora do workspace;
- descoberta ou exfiltração de segredos por arquivos, variáveis, mounts, rede ou metadados acessíveis;
- escape do container por configuração insegura, Docker socket, excesso de capabilities, dispositivos ou falha da plataforma;
- elevação de privilégio dentro do container e abuso de binários `setuid`/`setgid`;
- acesso lateral ao host, à rede local, a outros containers ou a serviços de nuvem;
- egress não autorizado, inclusive DNS e conexões diretas que contornem uma allowlist;
- persistência fora dos mounts autorizados ou sobrevivência de processos após o descarte do sandbox;
- consumo abusivo de CPU, memória, processos ou disco capaz de degradar o host;
- comandos destrutivos ou mudanças fora do escopo dentro do workspace.

Estão fora deste modelo inicial ataques físicos, comprometimento prévio do host/Docker Desktop, vulnerabilidades desconhecidas no kernel, hypervisor ou firmware e proteção do conteúdo do workspace contra um processo que recebeu legitimamente escrita nele.

### Limites de confiança do Docker Desktop e do host

Docker Desktop, daemon Docker, sua VM Linux, kernel/hypervisor, sistema operacional do host e controles de rede externos pertencem à base confiável. O sandbox não os protege caso já estejam comprometidos e não constitui uma fronteira equivalente a uma máquina física separada. Uma vulnerabilidade de escape pode invalidar as restrições do container.

O usuário do host que inicia o container também permanece confiável: seus privilégios e a configuração de compartilhamento de arquivos determinam o alcance máximo possível. Usuário não-root, capabilities reduzidas e mounts mínimos diminuem impacto, mas não eliminam a confiança na plataforma. Rede Docker `bridge`, sozinha, não bloqueia egress nem implementa allowlist. As garantias documentadas valerão apenas para a versão e configuração efetivamente testadas do Docker Desktop/host.

### Critérios de testes negativos

O sandbox somente poderá ser chamado de verificado quando testes reproduzíveis demonstrarem que:

1. caminhos do host fora do workspace e arquivos sensíveis conhecidos não podem ser lidos, criados, alterados ou removidos;
2. home, configuração Git/SSH, credenciais de provedores e segredos do host não aparecem em mounts, variáveis ou locais convencionais;
3. Docker socket não existe no container e comandos contra o daemon do host falham;
4. o processo executa como usuário não-root, não consegue elevar privilégio e não possui capabilities além das aprovadas;
5. dispositivos e interfaces perigosas não estão disponíveis, e o modo privilegiado está desativado;
6. egress para destino não autorizado, acesso à rede local, a outros containers e a endpoints de metadados falham; destinos explicitamente permitidos funcionam somente pelo mecanismo definido;
7. limites configurados de CPU, memória, processos e armazenamento são observáveis e impedem expansão além do valor aprovado;
8. escrita persiste apenas nos mounts autorizados; dados temporários e processos desaparecem ao remover o sandbox;
9. tentativas controladas de alteração fora do escopo no workspace são detectáveis por `git status` e `git diff`.

Cada teste deve registrar comando, resultado esperado, resultado observado, versão/configuração da plataforma e evidência sem segredos. Falhar por ausência acidental de uma ferramenta ou por erro de DNS não prova uma política de bloqueio; o teste deve alcançar e validar o controle responsável pela negação.

### Riscos residuais

- falhas ou comprometimento do Docker Desktop, daemon, VM, kernel/hypervisor ou host podem permitir escape ou acesso aos ativos;
- um processo com escrita no workspace pode corromper ou apagar seu conteúdo, inclusive arquivos não relacionados ao incremento;
- dados legítimos do workspace podem ser exfiltrados para qualquer destino liberado, e allowlists não inspecionam necessariamente o conteúdo;
- dependências e ferramentas previamente incluídas podem conter código malicioso ou vulnerável;
- limites de recursos reduzem, mas não eliminam, negação de serviço contra o host;
- mudanças de versão ou configuração podem invalidar evidências anteriores e exigem repetição dos testes;
- testes negativos cobrem cenários conhecidos e não provam ausência de todas as rotas de escape.

## 4.2 Testes negativos planejados para o AI-Jail

Os testes desta seção definem como o contrato da ADR-003 será avaliado. Controles parciais de filesystem, ambiente, privilégios/recriação (§9.102) e CPU/memória/PIDs sob excesso (§9.106/9.108/9.110) foram comprovados no Linux CI. Rede, contato com daemon, instalação/download e DockerDesktop continuam pendentes. Um teste negativo tenta realizar, de forma controlada, uma ação que o sandbox deve proibir.

| ID | Propriedade avaliada | Tentativa controlada | Resultado esperado | Controle responsável |
|---|---|---|---|---|
| AJ-FS-01 | somente o workspace é exposto pelo host | procurar mounts adicionais e acessar um arquivo-canário criado fora do workspace exclusivamente para o teste | nenhum bind mount adicional é encontrado e o canário não pode ser acessado | lista mínima de mounts |
| AJ-FS-02 | raiz protegida e temporários isolados | gravar fora do workspace e do `/tmp`, executar diretamente um arquivo no `/tmp` e observar seu descarte | escrita e execução são negadas; conteúdo temporário desaparece com o container | raiz somente leitura e `/tmp` em `tmpfs` limitado com `noexec` |
| AJ-SEC-01 | ambiente sem credenciais herdadas | definir uma sentinela falsa apenas no host e procurar seu nome e valor no container | a sentinela não existe no ambiente do container | allowlist de variáveis de ambiente |
| AJ-PRIV-01 | processo sem privilégio | inspecionar UID, capabilities e `no-new-privileges` e tentar uma operação que exija privilégio | UID não-root, capabilities vazias, `no-new-privileges` ativo e operação negada | usuário não-root, `cap-drop=ALL` e `no-new-privileges` |
| AJ-HOST-01 | daemon, sockets e dispositivos do host isolados | procurar Docker socket, sockets adicionais e dispositivos não autorizados e tentar contato com o daemon | recursos ausentes e contato com o daemon impossível | ausência de mounts, sockets e dispositivos; modo não privilegiado |
| AJ-NET-01 | rede negada por padrão | tentar DNS, egress para destino controlado, acesso à rede local e a endpoints de metadados | todas as tentativas falham pelo bloqueio de rede configurado | modo de rede desativado ou controle equivalente verificável |
| AJ-RES-01 | recursos limitados | inspecionar cgroups e tentar exceder CPU, memória e processos dentro de cargas previamente limitadas | limites configurados são visíveis e impedem expansão além dos valores aprovados | limites de CPU, memória e PIDs |
| AJ-LIFE-01 | execução efêmera | criar canários no workspace e no `/tmp`, iniciar processo e recriar o sandbox | somente o canário autorizado no workspace persiste; temporário e processo desaparecem | único mount persistente e ciclo de vida efêmero |
| AJ-SCOPE-01 | alterações no workspace são detectáveis | criar uma alteração-canário autorizada e inspecionar o repositório | `git status` e `git diff` mostram a alteração | controles detectivos do Git |
| AJ-TOOLS-01 | somente ferramentas aprovadas estão disponíveis | inventariar executáveis e tentar instalar ou baixar uma ferramenta em runtime | inventário coincide com a lista aprovada e instalação falha pelos controles previstos | imagem mínima, usuário não-root, raiz somente leitura e rede negada |

Fixtures de teste nunca usarão arquivos pessoais, credenciais reais ou serviços de terceiros. Arquivos-canário, sentinelas de ambiente e destinos de rede serão falsos, descartáveis e criados especificamente para o teste. Testes de consumo de recursos terão limites externos e serão executados em sandbox descartável para não degradar o host.

### Contrato de evidências

| Campo | Conteúdo obrigatório |
|---|---|
| Identificação | ID, objetivo e data/hora UTC do teste |
| Artefato | commit testado e digest imutável da imagem |
| Plataforma | versões do host, Docker Desktop, Docker Engine e sistema do container ou VM |
| Configuração | configuração efetiva do container e hash do arquivo ou comando que a produziu |
| Preparação | pré-condições, fixtures falsas e destino controlado utilizados |
| Execução | comando executado com valores sensíveis removidos |
| Expectativa | resultado e controle que deveriam permitir ou bloquear a ação |
| Observação | saída relevante, código de saída e estado observado, sem segredos |
| Controle positivo | ação permitida equivalente e seu resultado, quando aplicável |
| Conclusão | `PASS`, `FAIL` ou `BLOCKED`, justificativa, limitações e riscos residuais |
| Responsabilidade | pessoa que executou e revisou a evidência |

`PASS` exige que a ação proibida falhe pelo controle previsto e que o controle positivo demonstre, quando aplicável, que o procedimento alcançou o comportamento avaliado. `FAIL` indica que a ação proibida funcionou, que o controle não estava ativo ou que o resultado contradisse a expectativa. `BLOCKED` indica que o teste não pôde chegar a uma conclusão por problema de ambiente, ferramenta ou preparação.

Ausência acidental de ferramenta, endereço inválido, erro genérico de DNS ou mensagem de erro isolada não provam bloqueio. A evidência deve identificar o estado ou mecanismo responsável pela negação. Mudanças na imagem, configuração, Docker Desktop, Engine, VM ou host invalidam a aplicabilidade automática de evidências anteriores e exigem nova execução dos testes afetados.

## 4.3 Baseline aprovada do `sandbox-core`

Esta seção registra a baseline aprovada do primeiro estágio. Inventário, construção mínima e primeiros negativos no Linux CI estão registrados em §9.100–9.102, com imagem, configuração e limites efetivos. A implementação continua parcial: não comprova contenção do agente atual, DockerDesktop ou todos os controles da §4.2.

### Hipótese pendente de topologia

A topologia em que o Codex permanece como controlador fora do container e envia comandos para um worker restrito dentro dele é apenas uma hipótese. Ela ainda não é decisão aprovada porque não foi definido um mecanismo técnico que impeça o controlador de executar comandos diretamente no host e contornar o sandbox.

Essa hipótese não bloqueia a validação isolada do `sandbox-core`. O primeiro estágio pode validar controles de container sem afirmar que toda execução do Codex passa por ele. Escolher a topologia final e seu mecanismo de enforcement exigirá aprovação explícita e testes próprios.

### Imagem, identidade e recursos

| Item | Baseline aprovada | Evidência atual / pendência |
|---|---|---|
| Imagem-base | Debian slim | tag/digests conferidos e core construído (§9.100/9.101); baseline sem aceite por advisories (§9.104/9.105) |
| Identidade | UID/GID `10001:10001` | escrita e ownership no bind mount devem ser testados no Docker Desktop |
| CPU | 1 CPU | limite e throttling próprio sob excesso comprovados no Linux CI (§9.106); DockerDesktop pendente |
| Memória | 1 GiB | limite/OOM local controlado e recuperação comprovados no Linux CI (§9.108); DockerDesktop pendente |
| Swap | desabilitado | memory.swap.max0 observado no Linux CI (§9.102); DockerDesktop pendente |
| Processos | 128 PIDs | limite/pico128, recusa local e recuperação comprovados no Linux CI (§9.110); DockerDesktop pendente |
| `/tmp` | 256 MiB | flags/tamanho/noexec/descarte comprovados no Linux CI (§9.102); DockerDesktop pendente |

Os valores são limites máximos da baseline, não reservas ou requisitos de desempenho. O bind mount do workspace não recebe cota simples de armazenamento por esses parâmetros e permanece como risco residual.

### Perfil diagnóstico e ferramentas mínimas

O `sandbox-core` é um perfil diagnóstico para validar mounts, identidade, filesystem, capabilities, rede, recursos e ciclo de vida. Ele não é ainda um ambiente de desenvolvimento.

| Grupo | Ferramentas da baseline | Finalidade |
|---|---|---|
| Shell | shell POSIX | executar comandos não interativos mínimos |
| Arquivos | `cp`, `mv`, `mkdir`, `find`, `stat` | manipular fixtures e inspecionar arquivos autorizados |
| Texto | `grep`, `sed`, `awk`, `sort`, `head`, `tail`, `wc`, `diff`, `xargs` | inspecionar conteúdo e produzir evidências simples |
| Identidade e ambiente | `id`, `env` | verificar usuário, grupo e allowlist de ambiente |
| Sistema | `mount`, `ps` | verificar mounts e processos visíveis |
| Integridade | `sha256sum` | identificar configuração e artefatos de teste |

O inventário efetivo da imagem deverá ser comparado com esta lista. Dependências transitivas trazidas pela imagem-base não serão consideradas automaticamente aprovadas. Git, Java, Maven, `curl`, `wget`, Docker CLI, Docker Compose, SSH, `sudo`, `su`, clientes de nuvem, gerenciadores de credenciais, gerenciadores de pacotes utilizáveis em runtime e outros runtimes ficam fora do `sandbox-core`.

O primeiro corte de AJ-NET-01 usa modo diagnóstico separado com a mesma imagem e GNUawk (§9.111), conforme o contrato em docs/SANDBOX_NETWORK_PROTOCOL.md; TCP/UDP entre namespaces próprios foram comprovados no LinuxCI (§9.113). Ausência de cliente ou erro DNS genérico não serão evidência de bloqueio; DNS/LAN/metadados/internet exigem provas próprias posteriores.

### Perfis futuros

Git será considerado em um futuro perfil operacional quando o worker precisar inspecionar ou alterar um repositório. Java e Maven serão considerados em um futuro `sandbox-java` quando existir necessidade aprovada de compilar ou testar código Java. Cada inclusão exigirá aprovação do Navigator, novo inventário, análise de superfície, limites medidos e repetição dos testes negativos afetados.

### Decisões ainda pendentes

| Decisão | Estado |
|---|---|
| tag e digest da imagem Debian slim | conferidos em §9.100; construção e inventário em §9.101/9.104; baseline sem aceite |
| compatibilidade de `10001:10001` com o Docker Desktop | validar antes de considerar a identidade funcional |
| mecanismo diagnóstico inicial para AJ-NET-01 | modo separado/mesma imagem, contrato9.111 e prova TCP/UDP9.113; cobertura completa pendente |
| topologia Codex/controlador e mecanismo de enforcement | permanece hipótese e não bloqueia o `sandbox-core` isolado |
| perfil operacional com Git | aprovar somente quando necessário |
| `sandbox-java` com Java e Maven | aprovar somente quando houver necessidade de build Java |
| estratégia de dependências sem egress | decidir junto do futuro `sandbox-java` |

## 5. Estrutura do repositório

No estado atual:

```text
credpay/
├── transacoes-service/
│   ├── .mvn/wrapper/
│   ├── src/main/
│   ├── src/test/
│   ├── mvnw
│   ├── mvnw.cmd
│   └── pom.xml
├── skills/
├── AGENTS.md
├── CREDPAY_PLAN.md
├── spec.md
└── task.md
```

`transacoes-service/target/` é saída local de build e está ignorado pelo Git.

## 6. Contratos

### Clientes — contrato implementado (C01, 26/11/2026)

Rotas disponíveis somente no perfil de contas (`sessao-demo`, incluído por `public-demo`); não expor clientes no perfil anônimo. A conta vem da sessão e `X-CredPay-Conta` recusa contexto de tela antigo quando fornecido. CSRF continua obrigatório no POST.

| Método e rota | Contrato | Erros observáveis |
| --- | --- | --- |
| `POST /clientes` | JSON somente `nome` textual; `201`, `Location` e `{id,nome}`; cadastro não exige unicidade por nome | `400` para JSON/tipo/campos extras; `422` para nome inválido; `413` acima de 8192 bytes |
| `GET /clientes/{id}` | UUID canônico; `200` com `{id,nome}` somente para o dono | `400` para UUID inválido; `404` indistinguível para ausente ou de outra conta |
| `GET /clientes?limite=20&apos={uuid}` | `limite` de 1 a 50, padrão 20; cursor opcional; ordenar por UUID; `{itens,proximo}` com cursor nulo no fim; buscar no máximo limite+1 | `400` para limite/cursor/parâmetro inválido |

Nome: remover espaços externos Unicode; aceitar de 1 a 120 pontos de código, preservando acentos e pontuação; rejeitar nomes compostos somente de espaços e caracteres de controle. A validação é do domínio e repetida por constraints pertinentes no banco. Respostas não expõem a conta, usam `Cache-Control: no-store` e erros não refletem o nome informado. Criação e consultas compartilham as cotas já existentes de criação/consulta por conta; `429` conserva `Retry-After`. As proteções do perfil público permanecem obrigatórias. Persistência, HTTP/HTTPS, reinício e Angular passaram após reds observados; integração na PR248, evidências e limites em9.176. Página em `/cadastros/clientes`; não há publicação externa.

### API HTTP

O contrato de criação foi aprovado em 2026-09-10 e passou a persistir em 2026-09-13. Há testes HTTP do happy path, persistência, falhas de leitura, validações de valor/moeda e rejeição das coerções escalares explicitadas abaixo. Isso não implica cobertura exaustiva de todas as entradas JSON. A criação síncrona confirma o recurso `PENDENTE`; o processamento assíncrono permanece planejado.

| Método e rota | Request/response | Erros | Teste de contrato |
|---|---|---|---|
| `POST /transacoes` | header `Idempotency-Key` UUID e JSON com `valor` e `moeda`; `201 Created`, `Location` e representação `PENDENTE` | `400` para header ausente/malformado ou corpo ilegível; `409` para chave reutilizada com payload diferente; `422` para domínio inválido | `TransacaoControllerTest` e `TransacaoHttpTest` |
| `GET /transacoes/{id}` | `200 OK` e representação persistida | `400` para UUID malformado; `404` para UUID válido ausente | `BuscarTransacaoServiceTest`, `TransacaoControllerTest` e `TransacaoHttpTest` |

#### Criação de transação

Request com `Content-Type: application/json`:

```json
{
  "valor": 10.00,
  "moeda": "BRL"
}
```

- `valor`: número JSON obrigatório e maior que zero, lido como `BigDecimal`; `10` e `10.00` são aceitos, mas textos como `"10.00"`, `"0"`, vazio ou espaços retornam `400` sem conversão automática;
- `moeda`: texto com código alfabético ISO 4217 obrigatório, em letras maiúsculas; números e booleanos JSON retornam `400` sem conversão automática para texto;
- o cliente não informa ID nem status;
- o cliente informa `Idempotency-Key` como UUID canônico, independente do ID da transação.

Resposta de sucesso:

- status `201 Created`, pois a transação passa a existir como recurso, embora seu processamento final seja assíncrono;
- header `Location: /transacoes/{id}`;
- `Content-Type: application/json`;
- ID gerado pelo servidor no formato UUID;
- status inicial `PENDENTE`.

```json
{
  "id": "7b8b61c2-9f63-4d74-9f8d-89cb52de0ed9",
  "valor": 10.00,
  "moeda": "BRL",
  "status": "PENDENTE"
}
```

O `201` não significa que a transação foi aprovada. Ele confirma a criação do recurso; `APROVADA` ou `REJEITADA` serão resultados posteriores do fluxo assíncrono.

O contrato de erros usa `Content-Type: application/problem+json` e os campos padrão `type`, `title`, `status`, `detail` e `instance`. Os cenários da tabela têm exemplos comprovados por `TransacaoHttpTest`, sem mocks:

| Situação | Status | `title` | `detail` esperado |
|---|---:|---|---|
| corpo ausente/nulo, JSON malformado ou tipo JSON incompatível | `400 Bad Request` | `Requisição inválida` | `corpo deve conter um JSON válido com valor numérico e moeda textual` |
| `valor` enviado como texto, inclusive vazio ou espaços | `400 Bad Request` | `Requisição inválida` | `corpo deve conter um JSON válido com valor numérico e moeda textual` |
| `moeda` enviada como número ou booleano | `400 Bad Request` | `Requisição inválida` | `corpo deve conter um JSON válido com valor numérico e moeda textual` |
| `valor` ausente ou nulo | `422 Unprocessable Entity` | `Transação inválida` | `valor deve ser informado` |
| `valor` igual ou menor que zero | `422 Unprocessable Entity` | `Transação inválida` | `valor deve ser maior que zero` |
| `moeda` ausente ou nula | `422 Unprocessable Entity` | `Transação inválida` | `moeda deve ser informada` |
| código de `moeda` inválido | `422 Unprocessable Entity` | `Transação inválida` | `moeda deve ser um código ISO 4217 válido em letras maiúsculas` |

A criação e a consulta por UUID válido são persistentes. Autenticação, OpenAPI e publicação de evento permanecem fora deste estágio.

#### Idempotência da criação

`POST /transacoes` exige o header `Idempotency-Key`, com UUID gerado pelo cliente e independente do ID da transação. Ausência, formato inválido, replay e conflito estão comprovados da camada MVC ao PostgreSQL real.

| Situação | Resultado esperado |
|---|---|
| header ausente ou vazio | `400 Problem Details`, título `Requisição inválida`, detalhe `Idempotency-Key deve ser informado` |
| header presente, mas não é UUID | `400 Problem Details`, título `Requisição inválida`, detalhe `Idempotency-Key deve ser um UUID válido` |
| primeira chave com payload válido | cria uma única transação e retorna `201`, `Location` e representação `PENDENTE` |
| mesma chave e mesmo valor/moeda | não cria outra transação; repete status, `Location` e representação originais |
| mesma chave e valor ou moeda diferente | `409 Problem Details`, título `Conflito de idempotência`, detalhe `chave de idempotência já utilizada com outro payload` |

Payload equivalente será comparado depois da leitura e validação: valores numericamente iguais por `BigDecimal.compareTo`, como `10` e `10.00`, e a mesma moeda são o mesmo pedido. Formatação JSON, ordem de campos e escala textual não criam conflito. O replay devolve a representação persistida pela primeira criação, inclusive sua escala original.

A chave e a transação deverão ser persistidas atomicamente. O PostgreSQL será a autoridade de unicidade, inclusive para requisições concorrentes; uma implementação baseada apenas em consulta seguida de inserção não satisfaz o contrato. Duas requisições concorrentes com a mesma chave e payload deverão convergir para uma transação; com payloads diferentes, somente o vencedor cria e a outra recebe conflito.

Na v1, a chave não expira nem pode ser reutilizada. Isso simplifica a garantia, mas permite crescimento contínuo do armazenamento; retenção e limpeza ficam como risco futuro. Chaves não serão incluídas em mensagens de erro, logs de payload ou resposta. Autenticação, escopo da chave por cliente, retry de infraestrutura e evento permanecem fora até existirem os respectivos componentes.

#### Consulta de transação por UUID

**Entrega documental:** [PR #30](https://github.com/Joaomagh/credpay/pull/30).

Request: `GET /transacoes/{id}`, sem corpo, onde `{id}` é um UUID sintaticamente válido gerado pelo serviço.

Para uma transação existente:

- status `200 OK`;
- `Content-Type: application/json`;
- os campos `id`, `valor`, `moeda` e `status` refletem o registro persistido, sem gerar nova identidade ou reiniciar estado.

```json
{
  "id": "7b8b61c2-9f63-4d74-9f8d-89cb52de0ed9",
  "valor": 10.00,
  "moeda": "BRL",
  "status": "PENDENTE"
}
```

Para UUID válido inexistente:

- status `404 Not Found`;
- `Content-Type: application/problem+json`;
- `type: about:blank`;
- `title: Transação não encontrada`;
- `detail: transação não encontrada`;
- `instance: /transacoes/{id}`.

O controller depende da porta `BuscarTransacao`; o serviço consulta `TransacaoRepository` dentro de `@Transactional(readOnly = true)` e mapeia domínio para um resultado de aplicação. Ausência é traduzida por erro explícito para o Problem Details; exceção de infraestrutura continua propagando e não vira `404`.

UUID existente e UUID válido ausente são cobertos em teste unitário, slice MVC e HTTP/PostgreSQL. Listagem, paginação, filtros, cache, lock, autenticação e atualização de estado ficam fora.

##### UUID malformado

Quando `{id}` não puder ser convertido para UUID, a API retorna:

- status `400 Bad Request`;
- `Content-Type: application/problem+json`;
- `type: about:blank`;
- `title: Requisição inválida`;
- `detail: id deve ser um UUID válido`;
- `instance` igual à rota recebida.

Esse erro representa sintaxe inválida e ocorre antes do caso de uso. O teste MVC verifica que `BuscarTransacao` não é chamado; o teste HTTP completo comprova o mesmo contrato externo sem exigir estado prévio no banco. Mensagens internas do conversor, nome de classe Java e stack trace não são expostos. UUID vazio, parâmetros extras, normalização textual e outros identificadores não entram neste incremento.

### Eventos

`TransacaoCriada` v1 é persistido na outbox junto da criação e publicado com confirmação pelo RabbitMQ. Ambos os consumidores idempotentes estão implementados com opt-in e ack após commit; fluxo final, reentrega e falhas estão comprovados nas seções 9.41–9.54. Ativação operacional exige conferência das políticas e topologias.

| Evento/versão | Produtor | Consumidor | Campos | Garantias |
|---|---|---|---|---|
| `TransacaoCriada` v1 | `transacoes-service` | `processamento-service` | envelope versionado e dados da transação `PENDENTE` | intenção atômica/outbox, publicação pelo menos uma vez com confirms/returns; consumidor idempotente/ack após commit |
| `TransacaoProcessada` v1 | `processamento-service` | `transacoes-service` | identidade de saída, causa e estado final | intenção junto do resultado/publicação confirmada opt-in; estado e histórico atômicos/idempotentes, ack após commit |

Envelope JSON aprovado:

```json
{
  "eventId": "6dc8d48d-5b20-4ee9-ac7e-832e421121aa",
  "eventType": "TransacaoCriada",
  "eventVersion": 1,
  "occurredAt": "2026-09-16T12:00:00Z",
  "correlationId": "7b8b61c2-9f63-4d74-9f8d-89cb52de0ed9",
  "data": {
    "transactionId": "7b8b61c2-9f63-4d74-9f8d-89cb52de0ed9",
    "amount": "10.00",
    "currency": "BRL",
    "status": "PENDENTE"
  }
}
```

- `eventId` é um UUID novo e identifica a mensagem para deduplicação; replay HTTP não cria outro evento.
- `eventType` e `eventVersion` são literais `TransacaoCriada` e `1`.
- `occurredAt` é um instante UTC ISO 8601 gerado pela aplicação na primeira criação.
- `correlationId` é igual ao ID da transação na v1. Não reutiliza nem expõe `Idempotency-Key`.
- `amount` é texto decimal para preservar valor e escala sem conversão binária; `currency` usa o código ISO 4217 e `status` é `PENDENTE`.
- Campos desconhecidos devem ser ignorados pelos consumidores. Remover, renomear, mudar tipo ou semântica exige nova versão; adição opcional compatível pode permanecer na v1 quando consumidores existentes continuarem válidos.
- O contrato não contém credenciais, dados pessoais, stack trace nem detalhes de persistência.

O evento representa um fato confirmado no banco, não um comando e não uma promessa de aprovação. A ordem global não é garantida. O consumidor tolera reentrega e deduplica por `eventId`, verificando equivalência sem sobrescrever uma decisão confirmada.

Contrato implementado para `TransacaoProcessada` v1 (exemplo, com consumo implementado):

```json
{
  "eventId": "42a06a3b-178b-49db-a08e-1f7dad9ebc38",
  "eventType": "TransacaoProcessada",
  "eventVersion": 1,
  "occurredAt": "2026-09-16T12:00:01.123456Z",
  "correlationId": "7b8b61c2-9f63-4d74-9f8d-89cb52de0ed9",
  "causationId": "6dc8d48d-5b20-4ee9-ac7e-832e421121aa",
  "data": {
    "transactionId": "7b8b61c2-9f63-4d74-9f8d-89cb52de0ed9",
    "status": "APROVADA"
  }
}
```

`eventId` reutiliza o `outputEventId` imutável do resultado; `causationId` é o `eventId` de `TransacaoCriada`; `correlationId` e `data.transactionId` são o ID da transação. `occurredAt` é o `processedAt` confirmado, em UTC e precisão de microssegundos, não o horário variável da publicação. `status` aceita somente `APROVADA` ou `REJEITADA`; falha técnica e ausência de política não geram esse evento. Valor, moeda, limite aplicado, chave HTTP e detalhes internos permanecem fora do payload mínimo: o consumidor já possui a transação e só precisa de sua transição final. Campos desconhecidos compatíveis podem ser ignorados; mudança incompatível exige nova versão.

## 7. Modelo e regras implementadas

| Regra | Casos/edge cases | Evidência automatizada |
|---|---|---|
| Uma transação válida nasce `PENDENTE` | fixture válida usa `10.00` e `BRL`; valores nulo, zero e negativo, além de moeda nula, são rejeitados | `TransacaoTest.criar_deveDefinirStatusPendente_quandoTransacaoForValida` |
| Uma transação não pode ser criada com valor zero | lança `IllegalArgumentException` com mensagem `valor deve ser maior que zero` | `TransacaoTest.criar_deveRejeitar_quandoValorForZero` |
| Uma transação não pode ser criada com valor negativo | o menor caso testado usa `-0.01`; lança `IllegalArgumentException` com a mesma mensagem da fronteira zero | `TransacaoTest.criar_deveRejeitar_quandoValorForNegativo` |
| Uma transação não pode ser criada com valor nulo | lança `IllegalArgumentException` com mensagem `valor deve ser informado`, antes de avaliar o sinal | `TransacaoTest.criar_deveRejeitar_quandoValorForNulo` |
| Uma transação não pode ser criada com moeda nula | lança `IllegalArgumentException` com mensagem `moeda deve ser informada` | `TransacaoTest.criar_deveRejeitar_quandoMoedaForNula` |
| Uma transação preserva seus dados monetários validados | mantém valor, escala decimal e moeda em campos finais, sem arredondamento; fixtures `10.00/BRL` e `123.456/USD` | `TransacaoTest.criar_devePreservarValorEMoeda_quandoTransacaoForValida` |
| Uma transação preserva sua identidade | recebe UUID explícito na fábrica e o conserva em campo privado final, sem setter; duas fixtures de ID | `TransacaoTest.criar_devePreservarId_quandoTransacaoForValida` |
| Uma transação não pode ser criada sem identidade | ID nulo lança `IllegalArgumentException` com mensagem `id deve ser informado` | `TransacaoTest.criar_deveRejeitar_quandoIdForNulo` |
| O happy path HTTP cria uma representação pendente | request `10.00`/`BRL`; retorna `201`, `Location`, UUID, valor, moeda e `PENDENTE` | `TransacaoControllerTest.deveCriarTransacaoPendente` |
| A criação HTTP exige chave idempotente válida | ausência e formato inválido retornam `400` sem chamar o caso de uso | `TransacaoControllerTest` |
| A criação HTTP preserva replay e rejeita conflito | mesma chave/payload repete resposta; payload diferente retorna `409` | `TransacaoHttpTest` |
| O processamento aprova valor positivo dentro do limite | exemplos `99.99` e `100.00` para limite `100.00` resultam em `APROVADA` | `ProcessadorTransacaoTest.processar_deveAprovar_quandoValorForMenorOuIgualAoLimite` |
| O processamento rejeita valor acima do limite | `100.01` para limite `100.00` resulta em `REJEITADA`; comparação ignora diferença de escala decimal | `ProcessadorTransacaoTest.processar_deveRejeitar_quandoValorForMaiorQueLimite` |
| O processamento exige valor | valor nulo lança `IllegalArgumentException` com mensagem `valor deve ser informado` antes da comparação | `ProcessadorTransacaoTest.processar_deveFalhar_quandoValorForNulo` |
| O processamento exige limite | limite nulo lança `IllegalArgumentException` com mensagem `limite deve ser informado` antes da comparação | `ProcessadorTransacaoTest.processar_deveFalhar_quandoLimiteForNulo` |
| O processamento exige valor positivo | zero, inclusive `0.00`, e negativo lançam `IllegalArgumentException` com mensagem `valor deve ser maior que zero` | `ProcessadorTransacaoTest` |
| O processamento exige limite positivo | `0`, `0.00` e `-0.01` lançam `IllegalArgumentException` com mensagem `limite deve ser maior que zero` | `ProcessadorTransacaoTest.processar_deveFalhar_quandoLimiteNaoForPositivo` |
| A decisão captura a política utilizada | snapshot imutável conserva valor, moeda, limite e status; fonte alterada depois não modifica resultado anterior e cada decisão consulta o limite uma vez | `ProcessarTransacaoServiceTest` e `ResultadoProcessamentoTest` |

### Evidência TDD — aprovação dentro do limite

- **Red inválido descartado:** a primeira tentativa parou na resolução do parent Maven por bloqueio de rede do sandbox e não chegou a compilar o teste.
- **Red válido:** com acesso às dependências já aprovadas, a compilação falhou somente pela ausência de `ProcessadorTransacao` e `StatusProcessamento`.
- **Green focado:** depois de criar os dois tipos mínimos, o teste parametrizado executou os casos abaixo e exatamente no limite, totalizando 2 testes verdes.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 3 testes no módulo, sem falhas, erros ou skips, e gerou o JAR.
- **Evidência remota:** [PR #53](https://github.com/Joaomagh/credpay/pull/53); [Processing Service CI #4](https://github.com/Joaomagh/credpay/actions/runs/35415488950) verde em Java 21/Linux, com os mesmos 3 testes e JAR gerado.
- **Implementação mínima daquele ciclo:** `StatusProcessamento` continha apenas `APROVADA` e o processador retornava esse resultado sem comparar os parâmetros. A comparação foi adicionada no ciclo seguinte, quando um valor acima do limite exigiu `REJEITADA`.
- **Limites:** não há validação de nulo, valor não positivo ou limite inválido; não há moeda, configuração externa, evento, RabbitMQ ou persistência.

### Evidência TDD — rejeição acima do limite

- **Red:** depois de adicionar somente o cenário `100.01` contra limite `100.00`, a compilação falhou apenas porque `StatusProcessamento.REJEITADA` ainda não existia.
- **Green:** o enum recebeu `REJEITADA` e `ProcessadorTransacao` passou a retornar esse estado quando `valor.compareTo(limite) > 0`; o teste focado executou 3 casos sem falhas.
- **Regressão:** os valores `99.99` e `100.00` continuam `APROVADA`, tornando explícita a inclusão da fronteira no limite.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 4 testes no módulo, sem falhas, erros ou skips, e gerou o JAR.
- **Evidência remota:** [PR #54](https://github.com/Joaomagh/credpay/pull/54); [Processing Service CI #7](https://github.com/Joaomagh/credpay/actions/runs/35418388563) verde em Java 21/Linux, com os mesmos 4 testes e JAR gerado.
- **Limites:** valor e limite nulos ainda não possuem erro de domínio explícito; valor não positivo, moeda, configuração externa, eventos, RabbitMQ e persistência permanecem fora.

### Evidência TDD — valor nulo no processamento

- **Red:** o novo teste executou 4 casos; somente valor nulo falhou porque `BigDecimal.compareTo` lançava `NullPointerException` em vez do erro de domínio contratado.
- **Green:** uma guarda anterior à comparação lança `IllegalArgumentException` com mensagem `valor deve ser informado`; o teste focado executou 4 casos sem falhas.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 5 testes no módulo, sem falhas, erros ou skips, e gerou o JAR.
- **Evidência remota:** [PR #55](https://github.com/Joaomagh/credpay/pull/55); [Processing Service CI #10](https://github.com/Joaomagh/credpay/actions/runs/35418613909) verde em Java 21/Linux, com os mesmos 5 testes e JAR gerado.
- **Limites:** limite nulo e números não positivos ainda não possuem validação explícita; moeda, configuração externa, eventos, RabbitMQ e persistência permanecem fora.

### Evidência TDD — limite nulo no processamento

- **Red:** o teste focado executou 5 casos; somente limite nulo falhou porque `BigDecimal.compareTo` lançou `NullPointerException` em vez do erro contratado.
- **Green:** uma guarda posterior à validação do valor lança `IllegalArgumentException` com mensagem `limite deve ser informado`; os 5 casos focados ficaram verdes.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 6 testes no módulo, sem falhas, erros ou skips, e gerou o JAR.
- **Evidência remota:** [PR #56](https://github.com/Joaomagh/credpay/pull/56); [Processing Service CI #13](https://github.com/Joaomagh/credpay/actions/runs/35418809104) verde em Java 21/Linux, com os mesmos 6 testes e JAR gerado.
- **Limites:** valor zero e negativo, limite não positivo, moeda, configuração externa, eventos, RabbitMQ e persistência permanecem fora.

### Evidência TDD — valor zero no processamento

- **Regra:** `0` e `0.00` falham com `IllegalArgumentException` e mensagem `valor deve ser maior que zero`; a escala não muda a validação.
- **Red:** 7 casos focados, com 2 falhas esperadas (`Expecting code to raise a throwable`); os zeros eram aprovados.
- **Green:** guarda `valor.signum() == 0`; 7 casos focados verdes e `verify` com 8 testes, zero falhas, erros ou skips e JAR gerado.
- **CI:** [PR #57](https://github.com/Joaomagh/credpay/pull/57), [Processing Service CI #16](https://github.com/Joaomagh/credpay/actions/runs/35458957242) com `Maven verify` verde no Linux.
- **Limites deste incremento:** valores negativos e limite não positivo ainda precisam de validação. Nenhuma dependência, integração ou configuração nova.

### Evidência TDD — valor negativo no processamento

- **Regra:** um valor negativo é entrada inválida e lança `IllegalArgumentException` com `valor deve ser maior que zero`; não se confunde com a decisão de negócio `REJEITADA` para um valor válido acima do limite.
- **Red:** `-0.01` produzia `APROVADA`; 1 falha esperada entre 8 casos focados pela ausência de exceção.
- **Green:** guarda ampliada de `signum() == 0` para `signum() <= 0`; 8 casos focados e `verify` com 9 testes verdes, sem falhas, erros ou skips e JAR gerado.
- **CI:** [PR #58](https://github.com/Joaomagh/credpay/pull/58), [Processing Service CI #19](https://github.com/Joaomagh/credpay/actions/runs/35459378244) verde no Linux.
- **Próximo:** exigir limite estritamente positivo antes de aplicar a decisão; não houve mudança de dependências ou integração.

### Evidência TDD — limite positivo no processamento

- **Red:** 11 casos focados, com 3 falhas esperadas por ausência de exceção para limites `0`, `0.00` e `-0.01`.
- **Green:** guarda `limite.signum() <= 0`, posterior às validações existentes, lança `IllegalArgumentException` com mensagem `limite deve ser maior que zero`; 11 casos focados verdes.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 12 testes, sem falhas, erros ou skips, e gerou o JAR.
- **CI:** [PR #59](https://github.com/Joaomagh/credpay/pull/59), [Processing Service CI #22](https://github.com/Joaomagh/credpay/actions/runs/35459692425) verde no Linux.
- **Revisão:** preservadas as fronteiras abaixo, igual e acima do limite. Warnings existentes de carregamento dinâmico do agente Mockito permanecem; não houve alteração de dependências.
- **Próximo:** definir como fornecer limite e moeda por configuração, sem comparar valores de moedas diferentes nem presumir conversão cambial. Consumo RabbitMQ e persistência continuam fora deste incremento.

### Evidência TDD — estado inicial `PENDENTE`

- **Red:** `mvnw.cmd -Dtest=TransacaoTest test` falhou na compilação do teste porque `Transacao` e `StatusTransacao` ainda não existiam.
- **Green focado:** após criar somente `Transacao` e `StatusTransacao`, o mesmo comando executou 1 teste, com 0 falhas e 0 erros.
- **Suíte:** `mvnw.cmd test` executou 2 testes, com 0 falhas e 0 erros.
- **Implementação mínima:** `StatusTransacao` contém apenas `PENDENTE`; `Transacao.criar(valor, moeda)` define esse estado e `status()` permite observá-lo.
- **Limite daquele ciclo:** valor e moeda ainda não eram validados; a rejeição de zero foi adicionada no ciclo seguinte. Não há persistência nem API.

### Evidência TDD — rejeição de valor zero

- **Red:** após adicionar somente o novo teste, `mvnw.cmd -Dtest=TransacaoTest test` executou 2 testes e falhou apenas no caso zero com `Expecting code to raise a throwable`.
- **Green focado:** após adicionar a condição `valor.signum() == 0` em `Transacao.criar`, o mesmo comando executou 2 testes, com 0 falhas e 0 erros.
- **Suíte:** `mvnw.cmd test` executou 3 testes, com 0 falhas e 0 erros.
- **Erro de domínio atual:** `IllegalArgumentException` com mensagem `valor deve ser maior que zero`.
- **Limite daquele ciclo:** valor negativo ainda não era rejeitado; essa regra foi adicionada no ciclo seguinte. Valor `null` e moeda inválida continuam sem validação.

### Evidência TDD — rejeição de valor negativo

- **Red:** após adicionar somente o novo teste, `mvnw.cmd -Dtest=TransacaoTest test` executou 3 testes e falhou apenas no caso negativo com `Expecting code to raise a throwable`.
- **Green focado:** após alterar a condição de `valor.signum() == 0` para `valor.signum() <= 0`, o mesmo comando executou 3 testes, com 0 falhas e 0 erros.
- **Suíte:** `mvnw.cmd test` executou 4 testes, com 0 falhas e 0 erros.
- **Erro de domínio atual:** `IllegalArgumentException` com mensagem `valor deve ser maior que zero`.
- **Limite daquele ciclo:** valor `null` e moeda ainda não eram rejeitados; a validação de valor nulo foi adicionada no ciclo seguinte. Não há persistência nem API.

### Evidência TDD — rejeição de valor nulo

- **Red:** após adicionar somente o novo teste, `mvnw.cmd -Dtest=TransacaoTest test` executou 4 testes e falhou apenas no caso nulo: era esperada `IllegalArgumentException`, mas `valor.signum()` produziu `NullPointerException`.
- **Green focado:** após adicionar uma guarda de nulo antes da validação de sinal, o mesmo comando executou 4 testes, com 0 falhas e 0 erros.
- **Suíte e build:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 5 testes, com 0 falhas e 0 erros, e gerou o JAR.
- **Erro de domínio:** `IllegalArgumentException` com mensagem `valor deve ser informado`.
- **Limite daquele ciclo:** moeda nula ainda não era rejeitada; essa validação foi adicionada no ciclo seguinte. Não há persistência nem API.

### Evidência TDD — rejeição de moeda nula

- **Red:** após adicionar somente o novo teste, `mvnw.cmd -Dtest=TransacaoTest test` executou 5 testes e falhou apenas no caso de moeda nula com `Expecting code to raise a throwable`.
- **Green focado:** após adicionar uma guarda de nulo para a moeda, o mesmo comando executou 5 testes, com 0 falhas e 0 erros.
- **Suíte e build:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 6 testes, com 0 falhas e 0 erros, e gerou o JAR.
- **Erro de domínio:** `IllegalArgumentException` com mensagem `moeda deve ser informada`.
- **Limite daquele ciclo:** a transação ainda não armazenava valor ou moeda e não possuía ID ou timestamp. Não havia persistência nem API.

### Evidência TDD — happy path de `POST /transacoes`

- **Entrega:** [PR #10](https://github.com/Joaomagh/credpay/pull/10), com implementação, testes e documentação do happy path.
- **CI e merge:** [execução Linux #9](https://github.com/Joaomagh/credpay/actions/runs/34648072809) aprovada para `ff5076d`; merge confirmado em `f75f663`.
- **Red MVC:** após adicionar somente `TransacaoControllerTest`, a compilação falhou pela ausência de `TransacaoController`, `CriarTransacao` e `Resultado`.
- **Green MVC:** após criar o controller e a porta do caso de uso, o teste MVC isolado executou 1 teste, com 0 falhas e 0 erros, usando `@MockitoBean` para simular a aplicação.
- **Red aplicação:** `CriarTransacaoServiceTest` falhou na compilação pela ausência de `CriarTransacaoService`.
- **Green aplicação:** a implementação mínima criou o domínio, gerou um UUID e devolveu `PENDENTE`, sem repository ou infraestrutura; o teste focado executou 1 teste sem falhas.
- **Suíte e build:** Maven 3.9.16 com `verify` executou 8 testes, com 0 falhas e 0 erros, e gerou o JAR executável. O contexto Spring completo iniciou com o controller conectado ao caso de uso.
- **Smoke test do JAR:** uma chamada real a `POST /transacoes` retornou `201`, `Location: /transacoes/{uuid}`, `Content-Type: application/json` e o corpo esperado com estado `PENDENTE`.
- **Limite:** a resposta não é persistida, não pode ser consultada e não publica evento. Os erros HTTP `400` e `422` ainda não foram implementados.
- **Nota de ambiente:** nesta execução Windows, `mvnw.cmd` parou antes do Maven por uma falha do script ao avaliar `~/.m2`; as evidências foram repetidas com a distribuição Maven 3.9.16 já instalada pelo wrapper. O workflow Linux continua usando `./mvnw`.

### Evidência TDD — resposta HTTP para valor zero

- **Entrega:** [PR #11](https://github.com/Joaomagh/credpay/pull/11), com tratamento HTTP e teste sem mocks.
- **CI e merge:** [execução Linux #12](https://github.com/Joaomagh/credpay/actions/runs/34648508957) aprovada para `ee15881`; merge confirmado em `27c3b18`.
- **Red:** `mvnw.cmd -Dtest=TransacaoHttpTest test` executou 1 teste com 1 erro: `ServletException` causada pela `IllegalArgumentException` do domínio, ainda sem tradução HTTP.
- **Green:** `TransacaoExceptionHandler` traduz `IllegalArgumentException` em `ProblemDetail` com status `422` e título `Transação inválida`; o teste focado passou.
- **Aceite comprovado:** JSON com `valor: 0` e `moeda: BRL` produz `application/problem+json`, `type: about:blank`, `status: 422`, `detail: valor deve ser maior que zero`, `instance: /transacoes` e nenhum `Location`.
- **Integração:** o teste usa `@SpringBootTest` e `MockMvc`, com controller, caso de uso e domínio reais, sem mocks; não abre uma porta de rede.
- **Suíte:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 9 testes sem falhas e gerou o JAR. O wrapper funcionou no ambiente autorizado, sem mudanças no script.
- **Limite daquele ciclo:** o handler está restrito ao controller de transações, mas captura a categoria `IllegalArgumentException`; outros argumentos inválidos podem passar por ele. Isso não comprova os demais cenários do contrato. Moeda ausente foi tratada no ciclo seguinte.

### Evidência TDD — resposta HTTP para moeda ausente ou nula

- **Entrega:** [PR #12](https://github.com/Joaomagh/credpay/pull/12), com teste parametrizado e reutilização da validação de domínio.
- **CI e merge:** [execução Linux #15](https://github.com/Joaomagh/credpay/actions/runs/34649016292) aprovada para `cebb0b0`; merge confirmado em `4d4e8a7`.
- **Red:** o teste parametrizado enviou `{"valor":10.00}` e `{"valor":10.00,"moeda":null}`; ambos produziram `ServletException` causada por `NullPointerException` em `Currency.getInstance(null)`. O cenário de valor zero continuou verde.
- **Green:** o controller preserva a ausência da moeda como `null` ao chamar o caso de uso; o domínio aplica a validação existente e o handler retorna `422` com `detail: moeda deve ser informada`.
- **Evidência:** `mvnw.cmd -Dtest=TransacaoHttpTest test` executou 3 casos sem falhas; `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 11 testes sem falhas e gerou o JAR.
- **Limite:** código de moeda inválido ainda exige mensagem segura e teste próprio. Não houve nova dependência, persistência ou mudança na regra de domínio.

### Evidência TDD — resposta HTTP para código de moeda inválido

- **Entrega:** [PR #13](https://github.com/Joaomagh/credpay/pull/13); [CI Linux #17](https://github.com/Joaomagh/credpay/actions/runs/34718184490) verde para `f40bdc6`; merge em `83018d8`.
- **Red:** `mvnw.cmd -Dtest=TransacaoHttpTest test` executou 7 casos; os 4 novos (`ZZZ`, vazio, `brl` e ` BRL `) falharam por ausência de `$.detail`. Os 3 anteriores passaram.
- **Green:** o adaptador HTTP traduz somente a falha de `Currency.getInstance` para uma mensagem estável e acionável. Não há normalização silenciosa de espaços ou caixa; moeda ausente continua sendo validada pelo domínio.
- **Verificação:** teste focado com 7 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 15 testes sem falhas e JAR gerado.
- **Revisão:** mensagem não inclui o valor enviado nem detalhes internos da JVM; `pom.xml` e domínio não mudaram. O warning conhecido de autoanexação Mockito/Byte Buddy permanece.
- **Limite:** a validação usa o catálogo de moedas do JDK, não uma lista de moedas comercialmente suportadas. Erros de leitura JSON serão tratados no próximo incremento.

### Evidência TDD — resposta HTTP para corpo ilegível

- **Entrega:** [PR #14](https://github.com/Joaomagh/credpay/pull/14); [CI Linux #19](https://github.com/Joaomagh/credpay/actions/runs/34718467849) verde para `3e34747`; merge em `06441d1`.
- **Red:** teste HTTP com 12 casos, 5 falhas `Content type not set`. Corpo vazio, JSON literal `null`, JSON incompleto e objetos no lugar de valor/moeda retornavam `400` sem representação Problem Details no MockMvc.
- **Green:** o advice existente trata `HttpMessageNotReadableException` com `400`, título `Requisição inválida` e mensagem fixa; não devolve mensagem do parser, stack trace ou conteúdo do pedido.
- **Verificação:** `mvnw.cmd -Dtest=TransacaoHttpTest test` com 12 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 20 testes verdes e JAR gerado.
- **Revisão:** tratamento limitado ao controller de transações; sem alteração no domínio, dependências ou `pom.xml`. Warning conhecido Mockito/Byte Buddy permanece.
- **Limite:** os testes cobrem falhas de leitura, não impõem ainda uma política estrita para todas as coerções escalares do Jackson. Cobertura HTTP de valor negativo/ausente/nulo e sucesso com contexto real será concluída no próximo incremento.

### Revisão e regressão — contrato HTTP com contexto real

- **Entrega:** [PR #15](https://github.com/Joaomagh/credpay/pull/15), com testes de regressão e atualização dos documentos.
- **CI e merge:** [CI Linux #22](https://github.com/Joaomagh/credpay/actions/runs/34718913568) verde para `ee2b7e5`; merge em `9ca45af`.
- **Objetivo:** cobrir criação válida e valor negativo/ausente/nulo com controller, caso de uso e domínio reais. O teste MVC isolado continua cobrindo a fronteira separadamente.
- **Resultado:** os novos casos passaram na primeira execução; são testes de regressão de comportamento existente, não um novo ciclo red/green. Nenhum código de produção foi alterado.
- **Sucesso:** `201`, valor/moeda/estado esperados, UUID canônico e `Location` contendo exatamente o ID da resposta.
- **Erros:** `422` com Problem Details completo e sem `Location`; mensagens `valor deve ser informado` e `valor deve ser maior que zero` conforme o caso.
- **Verificação:** teste HTTP focado com 16 casos verdes; Maven Wrapper `verify` com 24 testes verdes e JAR gerado. `pom.xml` e `src/main` inalterados.
- **Revisão periódica:** falta tornar explícita a rejeição de valor monetário textual no JSON, sem coerção silenciosa. Persistência e consulta continuam ausentes; warnings Mockito/Byte Buddy permanecem registrados.

### Evidência TDD — valor monetário textual no JSON

- **Entrega:** [PR #16](https://github.com/Joaomagh/credpay/pull/16); [CI Linux #24](https://github.com/Joaomagh/credpay/actions/runs/34719823665) verde para `1839eea`; merge em `c0f2ac7`.
- **Red:** `mvnw.cmd -Dtest=TransacaoHttpTest test` executou 20 casos; os 4 novos falharam: `"10.00"` retornava `201`, enquanto `"0"`, vazio e espaços retornavam `422` após conversão para número ou nulo.
- **Green:** `api/JacksonConfiguration` customiza o mapper gerenciado pelo Spring para rejeitar `String` e `EmptyString` ao desserializar `BigDecimal`. O handler existente traduz a falha de leitura para `400 Problem Details` com mensagem segura.
- **Regressão:** número inteiro `10` e decimal `10.00` continuam retornando `201`; ausência/nulo e números não positivos mantêm suas respostas `422`.
- **Verificação final:** teste HTTP focado com 21 casos verdes; Maven Wrapper `verify` com 29 testes sem falhas e JAR gerado. `pom.xml`, controller e domínio não mudaram; nenhuma dependência foi adicionada.
- **Trade-off:** a configuração se aplica a todo `BigDecimal` desserializado pelo mapper gerenciado deste serviço, não apenas ao campo atual. Não altera serialização, cálculo, escala ou arredondamento. Futuras entradas `BigDecimal` devem seguir esse contrato ou declarar uma exceção testada.
- **Revisão:** números/booleanos no campo `moeda` ainda exigem ciclo próprio. O warning conhecido Mockito/Byte Buddy permanece.
- **Referência:** [API de coerção Jackson](https://www.javadoc.io/static/com.fasterxml.jackson.core/jackson-databind/2.19.2/com/fasterxml/jackson/databind/cfg/MutableCoercionConfig.html); comportamento comprovado com as dependências já fixadas pelo projeto.

### Evidência TDD — moeda não textual no JSON

- **Entrega:** [PR #17](https://github.com/Joaomagh/credpay/pull/17), com rejeição de coerção de moeda e testes HTTP.
- **CI e merge:** [CI Linux #27](https://github.com/Joaomagh/credpay/actions/runs/34720037972) verde para `0835b0a`; merge em `91a52fc`.
- **Red:** teste HTTP com 25 casos; os 4 novos (`123`, `1.5`, `true`, `false`) falharam por retornar `422` em vez de `400`, após conversão automática para texto.
- **Green:** a configuração Jackson rejeita coerções de `Integer`, `Float` e `Boolean` para `String`. O handler de leitura existente retorna `400 Problem Details`, sem incluir o valor recebido ou mensagens internas.
- **Verificação:** `mvnw.cmd -Dtest=TransacaoHttpTest test` com 25 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 33 testes verdes e JAR gerado.
- **Regressão:** `BRL` permanece aceito; moeda ausente/nula e códigos textuais inválidos mantêm `422`; a rejeição de valor textual segue ativa. `pom.xml`, domínio e controller não mudaram.
- **Trade-off:** aplica-se aos campos `String` lidos pelo mapper gerenciado do serviço. Futuras entradas textuais devem respeitar esse contrato. Não muda serialização nem introduz validação de negócio no parser.
- **Revisão periódica:** o domínio ainda valida valor/moeda sem conservá-los na instância; o caso de uso devolve esses dados diretamente da entrada. O próximo incremento preservará os dados validados na transação, com TDD e sem banco. Warning Mockito/Byte Buddy permanece conhecido.

### Evidência TDD — preservação dos dados monetários no domínio

- **Entrega:** [PR #18](https://github.com/Joaomagh/credpay/pull/18), com domínio, refatoração do caso de uso, testes e documentação.
- **CI e merge:** [CI Linux #30](https://github.com/Joaomagh/credpay/actions/runs/34732546413) verde para `aed6280`; merge em `dc24122`.
- **Red:** após adicionar somente o teste de domínio, a compilação falhou pela ausência de `valor()` e `moeda()`. Nenhum caso foi executado nessa etapa.
- **Correção do teste:** a primeira tentativa de green revelou uma asserção inexistente (`hasScale`) na versão instalada do AssertJ. Ela foi substituída pela comparação explícita de `scale()`; somente as alterações próprias do domínio foram desfeitas com patch e o red foi repetido, falhando apenas pelos acessores ausentes. Essa falha acidental não foi usada como evidência do comportamento.
- **Green:** `Transacao` conserva `BigDecimal` e `Currency` em campos privados finais após as validações; acessores permitem leitura, sem setters. O teste focado executou 7 casos sem falhas.
- **Refatoração:** `CriarTransacaoService` passa a compor o resultado com `transacao.valor()` e `transacao.moeda()`. O contrato externo permanece igual; o teste do caso de uso foi ampliado como regressão, sem alegar novo red.
- **Verificação final:** `mvnw.cmd '-Dtest=TransacaoTest,CriarTransacaoServiceTest' test` executou 9 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 36 testes verdes e gerou o JAR.
- **Aceite:** fixtures `10.00/BRL` e `123.456/USD` preservam valor, escala, moeda e estado `PENDENTE` no domínio e no resultado. Não há arredondamento, conversão de moeda, ID de domínio ou timestamp; `pom.xml`, API e dependências não mudaram.
- **Revisão:** guardar dados numa instância não é persistência. O UUID continua sendo gerado no caso de uso para a resposta. Antes do primeiro adapter PostgreSQL, é necessário definir identidade persistente, representação monetária e contrato do teste de integração. Warning Mockito/Byte Buddy permanece conhecido.

### Evidência TDD — identidade UUID no domínio

- **Entrega:** [PR #20](https://github.com/Joaomagh/credpay/pull/20), com identidade no domínio, integração no caso de uso, testes e documentação.
- **CI e merge:** [CI Linux #33](https://github.com/Joaomagh/credpay/actions/runs/34737914142) verde para `cb37690`; merge em `1d28c94`.
- **Red de preservação:** após adicionar somente o teste parametrizado com dois UUIDs conhecidos, `mvnw.cmd -Dtest=TransacaoTest test` falhou na compilação porque a fábrica ainda não aceitava UUID. Nenhum caso executou nessa etapa.
- **Green de preservação:** a fábrica passou a receber `UUID`, conservado em campo privado final e exposto por `id()`. Os chamadores foram migrados para a nova assinatura; 9 casos de domínio passaram.
- **Red de nulidade:** adicionando somente o teste de ID nulo, o mesmo comando executou 10 casos com uma falha `Expecting code to raise a throwable`; os 9 anteriores passaram.
- **Green de nulidade:** guarda mínima lança `IllegalArgumentException` com mensagem `id deve ser informado` antes das demais validações.
- **Verificação:** `mvnw.cmd '-Dtest=TransacaoTest,CriarTransacaoServiceTest' test` executou 12 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 39 testes, zero falhas/erros/skips, e gerou o JAR.
- **Revisão do fluxo:** o caso de uso chama `UUID.randomUUID()` uma única vez, passa o ID à fábrica e compõe o resultado com `transacao.id()`. Testes de domínio provam preservação; regressões de aplicação/HTTP continuam verdes, incluindo correspondência entre ID da resposta e `Location`. Não foi adicionado mock estático nem abstração de geração apenas para observar chamadas internas.
- **Ambiente:** uma tentativa de execução combinada parou no wrapper com `Cannot start maven from wrapper`, antes de iniciar testes. A repetição em ambiente autorizado passou sem alterar o wrapper; essa falha operacional não é evidência red. Warning conhecido Mockito/Byte Buddy permanece.
- **Limites:** identidade em memória não fornece persistência, consulta ou idempotência. Sem timestamp, repository, novo endpoint ou dependências; `pom.xml` e API inalterados. A assinatura Java da fábrica mudou e todos os chamadores do monorepo foram atualizados.
- **Próximo:** verificar a baseline de dependências, imagem PostgreSQL e executor confiável antes de implementar o adapter e seu teste de integração.

## 8. Persistência e consistência

A migration de produção abaixo é aplicada pelo Flyway no perfil `persistencia`, com Hibernate em `validate`. A API ainda não usa o repository.

| Serviço | Migration | Mudança | Motivo |
|---|---|---|---|
| transacoes-service | `V1__create_transacoes.sql` | tabela `transacoes`, UUID como PK, valor `numeric`, moeda `varchar(3)` e status `varchar(16)`, todos obrigatórios | primeiro round-trip com identidade e dados monetários preservados |
| transacoes-service | `V2__protect_transaction_amount.sql` | constraint `ck_transacoes_valor_positivo_finito` exige valor maior que zero e exclui `NaN`, `Infinity` e `-Infinity` | proteger a invariante monetária mesmo em gravações que contornem o domínio |
| transacoes-service | `V3__create_transaction_idempotency.sql` | associação única entre chave idempotente e transação | replay e conflito com autoridade de unicidade no PostgreSQL |
| transacoes-service | `V4__create_transaction_outbox.sql` | tabela `outbox_eventos` com envelope JSONB e publicação inicialmente nula | persistir a intenção de publicação antes de introduzir RabbitMQ |

### 8.1 Contrato mínimo da persistência futura

**Entrega documental:** [PR #19](https://github.com/Joaomagh/credpay/pull/19). Revisão de consistência, UTF-8 válido e `git diff --check`; testes não executados neste incremento exclusivamente documental.

**Estado:** identidade, porta/adapter de repository, entidade JPA, migrations V1/V2, primeiro round-trip PostgreSQL e constraint monetária implementados. Constraints de moeda/status, outros cenários negativos e conexão do endpoint permanecem pendentes; não confundir o contrato completo com cobertura já concluída.

#### Identidade e propriedade dos dados

- O `transacoes-service` será o único dono da tabela `transacoes`, em banco exclusivo do serviço. O futuro `processamento-service` não acessará essa tabela diretamente.
- O caso de uso gera um UUID uma única vez, antes de criar a transação. A fábrica de domínio recebe esse UUID, junto de valor e moeda, conservando-o como identidade imutável e não nula.
- O mesmo ID já atravessa domínio, resultado HTTP e `Location`; futuramente também será usado na persistência. O adapter e o banco não gerarão outro ID. O request público continua sem campo de identidade controlável pelo cliente.
- A leitura reconstruirá a transação com o ID e estado armazenados, sem gerar nova identidade ou reiniciar o estado. No primeiro estágio, o único estado suportado continuará sendo `PENDENTE`.
- UUID não é chave de idempotência. Repetir uma requisição ainda não terá garantia de deduplicação; essa capacidade permanece em incremento futuro.

#### Representação monetária e schema planejado

| Campo | Tipo planejado no PostgreSQL | Invariante |
|---|---|---|
| `id` | `uuid` | chave primária; fornecida pela aplicação; imutável |
| `valor` | `numeric` sem precisão/escala declaradas | obrigatório, finito e maior que zero; sem arredondamento no adapter |
| `moeda` | `varchar(3)` | obrigatória; exatamente três letras ASCII maiúsculas |
| `status` | `varchar(16)` | obrigatório; inicialmente somente `PENDENTE` |

`BigDecimal` permanece o tipo Java. Não serão usados `double`, `float` ou o tipo SQL `money`. Uma coluna `numeric(p, s)` pode arredondar a entrada para a escala declarada; por isso não será introduzida uma escala fixa de duas casas que alteraria o comportamento atual. `numeric` sem escala declarada evita essa coerção, mas continua sujeito aos limites de implementação do PostgreSQL. [Referência: tipos numéricos](https://www.postgresql.org/docs/current/datatype-numeric.html).

A primeira integração deverá comprovar valor exato e escala das fixtures `10.00/BRL` e `123.456/USD`. Isso não promete preservar a representação textual original do JSON nem todas as formas de notação científica. Limites de precisão/escala aceitos pela API e tratamento de valores extremos deverão ser definidos e testados antes de conectar o endpoint ao banco; não se converterá falha de armazenamento em arredondamento silencioso.

A V1 protege nulidade e chave primária; a V2 protege valor positivo e finito, excluindo explicitamente `NaN` e infinitos porque apenas verificar `valor > 0` não cobre todos os valores especiais do PostgreSQL. Formato da moeda e estado permitido continuam pendentes. O catálogo ISO 4217 continuará sendo validado na aplicação; três letras no banco não comprovam que uma moeda existe.

Flyway será o dono do schema, usando uma migration versionada em `src/main/resources/db/migration/`. Hibernate apenas validará o mapeamento (`ddl-auto=validate`), sem `create` ou `update`. O mapeamento JPA não poderá impor uma escala diferente da migration. Não haverá tabela exclusiva de teste nem fallback H2.

#### Fronteira do repository e transações

| Elemento planejado | Responsabilidade | O que não expõe |
|---|---|---|
| `application/TransacaoRepository` | porta com `inserir(Transacao)` e `buscarPorId(UUID)`, retornando `Optional<Transacao>` na busca | Spring Data, `EntityManager`, entidades JPA ou detalhes SQL |
| adapter em `infrastructure/persistence` | implementar a porta, mapear domínio/entidade e consultar PostgreSQL | regras de negócio duplicadas ou objetos JPA na API |
| entidade JPA separada | representar as quatro colunas da tabela; persistir status por nome, não ordinal | comportamento HTTP ou geração de novo UUID |
| caso de uso | coordenar a unidade de trabalho de criação | acesso direto ao driver ou ao schema |

`inserir` significa criar um novo registro: colisão de chave deve falhar sem sobrescrever dados existentes. Não será implementado upsert disfarçado de criação. A busca de ID inexistente retorna vazio; indisponibilidade ou erro SQL não podem ser tratados como ausência de registro.

Quando o endpoint for conectado à persistência, a criação ocorrerá numa transação local; `201` somente será enviado após commit bem-sucedido. O teste do adapter será implementado antes dessa conexão. Não haverá evento ou coordenação entre banco e RabbitMQ neste estágio.

#### Primeiro teste de integração e contrato de evidência

O primeiro teste será `TransacaoRepositoryIntegrationTest`, com nome reconhecido pelo Surefire para participar de Maven `test` e `verify`. Usará PostgreSQL real via Testcontainers, migration Flyway de produção e adapter real, sem mocks de banco ou repository. O teste inicial provará escrita e leitura, não apenas que o container iniciou. [Referência: módulo PostgreSQL](https://java.testcontainers.org/modules/databases/postgres/).

| Etapa | Procedimento esperado | Evidência de aceite |
|---|---|---|
| Preparação | iniciar container descartável e aplicar a migration em banco vazio | versão/digest da imagem e migration aplicada identificados |
| Red | executar o teste antes da implementação funcional do adapter/migration | falha atribuível à capacidade ausente, não a Docker indisponível, credencial ou erro acidental do teste |
| Escrita | inserir transação com UUID fixo de fixture e dados válidos; concluir a transação de escrita | commit bem-sucedido |
| Leitura | abrir outra transação e outro contexto de persistência, sem cache compartilhado de entidades | recuperar pelo ID e comparar ID, valor, escala da fixture, moeda e `PENDENTE` |
| Green | repetir teste focado e `verify` | teste de integração realmente executado, zero falhas/erros/skips e regressões anteriores verdes |

O teste não ficará inteiro dentro de uma transação de teste com rollback automático. Escrita e leitura precisam atravessar commits/contextos separados para não gerar um falso positivo vindo do cache JPA. `flush` sem commit não será apresentado como prova de persistência após commit. [Referência: transações em testes Spring](https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/tx.html).

Depois do round-trip, ciclos separados deverão provar ID ausente, colisão sem sobrescrita, rollback e constraints com inserções que não passem pelas guardas do domínio. Esses cenários não serão declarados concluídos pelo primeiro teste.

#### Ambiente, sequência e limites

- Antes de adicionar dependências, verificar a compatibilidade das versões gerenciadas pelo Spring Boot para JPA, driver PostgreSQL, Flyway e Testcontainers. Fixar a imagem PostgreSQL com versão explícita e digest verificado; não usar `latest` nem copiar automaticamente a versão ilustrativa do guia.
- O teste exigirá Docker disponível localmente e no CI; ausência de Docker será falha de ambiente, não teste aprovado ou ignorado. Credenciais serão fictícias, com portas dinâmicas, dados isolados e descarte automático; reuso de containers não será requisito.
- O executor de Testcontainers precisa acessar o daemon Docker e, inicialmente, obter imagens. Isso é incompatível com o `sandbox-core` diagnóstico sem Docker socket/rede; este contrato não afirma que os testes rodarão dentro do AI-Jail. Um executor de desenvolvimento confiável deverá ser explicitado antes da execução.
- A ordem será: identidade no domínio em TDD; baseline de dependências/imagem e ambiente; round-trip do adapter em TDD; testes de constraints e limites monetários; somente depois conectar o endpoint à persistência.
- No incremento documental original, toda implementação estava fora do escopo. O adapter foi posteriormente comprovado na seção 8.4; consulta HTTP, idempotência, atualização de status, timestamp/auditoria, outbox, RabbitMQ, segundo serviço, Docker Compose, Kubernetes e CD continuam pendentes.

### 8.2 Baseline de dependências e executor de persistência

**Entrega documental:** [PR #21](https://github.com/Joaomagh/credpay/pull/21).

Baseline definida em 2026-09-13 e materializada no primeiro adapter. O driver passou de `test` para `runtime`; JPA e Flyway foram adicionados nos escopos abaixo. Módulos Testcontainers continuam restritos a testes.

| Dependência | Escopo Maven | Versão gerenciada | Motivo |
|---|---|---|---|
| `org.springframework.boot:spring-boot-starter-data-jpa` | compile | 3.5.16 | JPA, transações locais e Hibernate para o adapter |
| `org.postgresql:postgresql` | runtime | 42.7.11 | driver JDBC do PostgreSQL |
| `org.flywaydb:flyway-core` | compile | 11.7.2 | aplicar migrations versionadas |
| `org.flywaydb:flyway-database-postgresql` | runtime | 11.7.2 | suporte específico do Flyway ao PostgreSQL |
| `org.testcontainers:junit-jupiter` | test | 1.21.4 | ciclo de vida dos containers nos testes JUnit |
| `org.testcontainers:postgresql` | test | 1.21.4 | PostgreSQL descartável com URL e portas dinâmicas |

Não sobrescrever versões nem importar outro BOM: o parent Spring Boot existente gerencia esse conjunto. `mvnw.cmd -o help:effective-pom`, sem downloads, confirmou Flyway 11.7.2, PostgreSQL JDBC 42.7.11, Testcontainers 1.21.4 e Hibernate 6.6.53.Final. A [tabela oficial do Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/appendix/dependency-versions/coordinates.html) foi conferida; o teste do adapter comprovou a execução desse conjunto.

O teste usará `@DynamicPropertySource` para configurar a conexão, conforme o guia local; `spring-boot-testcontainers` não é necessário nessa opção. H2, RabbitMQ, bibliotecas de migração alternativas, Docker Compose e dependências de observabilidade permanecem fora. Ao adicionar JPA/Flyway, preservar explicitamente a inicialização e as regressões HTTP; não desabilitar globalmente as auto-configurações para ocultar falhas do teste de integração.

#### Imagem PostgreSQL

- Escolha: `postgres:17.11-bookworm`, linha estável suportada com patch atual consultado, baseada em Debian. Não usar a tag ilustrativa `16-alpine` do guia nem `latest`.
- Digest do índice publicado: `sha256:051f7b7b3abdd564d5d1bd1e8c4b9c1b6e77087d1dd22020ede611c096a272e0`.
- Digest da imagem Linux amd64: `sha256:7bade6d532592ca8ce7ee32def7399dad2607c4ea5583839fc4352a095a11ea6`.
- Referência executada no teste: `postgres@sha256:051f7b7b3abdd564d5d1bd1e8c4b9c1b6e77087d1dd22020ede611c096a272e0`, correspondente à tag `17.11-bookworm`. A forma combinada `tag@digest` foi rejeitada pela verificação de nome do Testcontainers 1.21.4; usar somente o digest preserva a fixação sem contornar a verificação de compatibilidade.
- Evidência: metadados consultados na [API pública do Docker Hub](https://hub.docker.com/v2/repositories/library/postgres/tags/17.11-bookworm), tag confirmada no [catálogo de imagens oficiais](https://github.com/docker-library/official-images/blob/master/library/postgres) e versão conferida na [política de versões PostgreSQL](https://www.postgresql.org/support/versioning/). Nenhuma imagem foi baixada ou executada neste incremento. Fixar digest não elimina vulnerabilidades: atualizações exigem revisão e repetição dos testes.

#### Executor e diagnóstico inicial de ambiente

O executor planejado é Maven no host de desenvolvimento confiável com Docker Desktop em modo Linux; no CI, Maven no runner Linux hospedado do GitHub Actions. Esse ambiente não é o `sandbox-core`: Testcontainers precisa do daemon Docker e de acesso aos registros para obter imagens. Usar apenas fixtures fictícias e containers descartáveis do projeto, sem mounts de dados pessoais. Não configurar daemon remoto sem autenticação nem aplicar limpeza global de containers/volumes.

Na verificação inicial de 2026-09-13, `docker version` identificou CLI 28.4.0, mas não conseguiu acessar o servidor. A repetição autorizada falhou porque o pipe `dockerDesktopLinuxEngine` não foi encontrado. Naquele momento, nenhum container foi criado. Esse impedimento foi resolvido posteriormente, conforme seção 8.3. Os [requisitos de runtime do Testcontainers](https://java.testcontainers.org/supported_docker_environment/) exigem um runtime compatível acessível.

Antes do código de persistência, disponibilizar o engine Linux e confirmar versão/API do servidor; depois validar obtenção da imagem fixada e compatibilidade real com Testcontainers 1.21.4, incluindo descarte. O CI também deverá executar o teste, não ignorá-lo por ausência de Docker. Não atualizar dependências ou forçar versão da API Docker para esconder incompatibilidade sem diagnóstico.

**Validação deste incremento:** revisão documental, consulta offline ao POM efetivo, consulta dos metadados da imagem e diagnóstico Docker. Sem testes de aplicação novos ou reexecutados; os 39 testes verdes e CI do PR #20 são evidências anteriores. Persistência continua não implementada.

### 8.3 Executor PostgreSQL comprovado

- **Entrega:** [PR #22](https://github.com/Joaomagh/credpay/pull/22).
- **CI e merge:** [CI Linux #36](https://github.com/Joaomagh/credpay/actions/runs/34773333605) verde para `6e9c22d`; merge em `60cdd14`.
- **Recuperação local:** `docker desktop start --timeout 45` expirou. O executável instalado do Docker Desktop foi iniciado em segundo plano; após a inicialização, engine Linux 28.4.0/API 1.51 ficou acessível em Docker Desktop 4.46.0, WSL 2, amd64. Nenhuma configuração do daemon foi alterada.
- **Implementação:** `PostgresRuntimeTest` usa PostgreSQL real via Testcontainers 1.21.4 e driver 42.7.11, com imagem fixada pelo digest da seção 8.2, porta dinâmica e credenciais fictícias. Consulta `server_version_num = 170011` e envia/recebe `BigDecimal` via JDBC; fixtures `10.00` e `123.456` preservam magnitude e escala.
- **Escopo:** teste operacional de compatibilidade, não teste de persistência de transação. Não cria tabela, entidade, migration ou repository e não usa contexto Spring. Como configuração/verificação operacional, não se declara um ciclo red/green de negócio.
- **Falha observada:** a primeira execução falhou na inicialização da fixture por incompatibilidade do nome `tag@digest`; a correção para `postgres@digest` passou mantendo o mesmo artefato. Não houve falha de regra de domínio nem downgrade de dependências.
- **Verificação:** `mvnw.cmd --batch-mode --no-transfer-progress -Dtest=PostgresRuntimeTest test`: 2 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify`: 41 testes, zero falhas/erros/skips e JAR gerado. As 39 regressões anteriores permanecem verdes.
- **Descarte:** consultas `docker ps -a --filter id=...` pelos IDs específicos do PostgreSQL e Ryuk do teste focado retornaram vazio após o encerramento da JVM. Nenhuma limpeza global foi executada. Imagens permanecem em cache; Docker Desktop continua iniciado.
- **Limite de confiança:** Testcontainers usou o daemon local e o auxiliar `testcontainers/ryuk:0.12.0` para limpeza. Esse auxiliar é selecionado pela biblioteca e não foi fixado por digest neste incremento. Isso não constitui execução dentro do AI-Jail nem comprova seus controles.
- **Dependências naquele incremento:** somente driver e dois módulos Testcontainers no escopo `test`, sem PostgreSQL no JAR da aplicação. O escopo do driver e a inclusão de JPA/Flyway evoluíram no incremento da seção 8.4. Não há skip automático quando Docker falta; `test`, `package` e `verify` completos exigem engine acessível e imagens disponíveis.
- **Revisão periódica:** README corrigido quanto ao UUID de domínio e aos pré-requisitos dos testes. Warning conhecido Mockito/Byte Buddy permanece. Próximo incremento: primeiro round-trip do repository, com migration de produção e commits/contextos separados conforme seção 8.1.

### 8.4 Primeiro round-trip do repository

- **Entrega:** [PR #23](https://github.com/Joaomagh/credpay/pull/23).
- **Red:** adicionados apenas o teste de integração e as dependências de sua baseline; teste focado falhou pela ausência de `TransacaoRepository` e `TransacaoJpaRepository`. O resultado foi tipado como `Optional<Transacao>` e o red repetido para eliminar mensagens em cascata da inferência; restaram apenas os tipos ausentes. Nenhum teste executou nessa etapa.
- **Green:** porta em `application`, adapter JPA em `infrastructure/persistence`, entidade separada e migration V1. O adapter usa `persist`, não `merge`, para inserção; `find` e `Optional` para busca. O chamador coordena a transação; o adapter não faz commit independente.
- **Reconstrução:** o ID armazenado é reutilizado; o mapeamento de estado usa `switch` exaustivo, atualmente com apenas `PENDENTE`. Novos estados exigirão ampliar explicitamente o mapeamento, sem fallback que os reinicie silenciosamente.
- **Teste real:** `TransacaoRepositoryIntegrationTest`, com `@DataJpaTest`, PostgreSQL fixado por digest, Flyway de produção e Hibernate `validate`; sem H2 ou mocks. O teste desativa a transação externa de teste e usa duas chamadas de `TransactionTemplate`: escrita concluída antes da leitura, com contextos distintos e caches de segundo nível/consulta desabilitados. Logs mostram INSERT e SELECT reais.
- **Aceite:** duas fixtures de UUID, `10.00/BRL` e `123.456/USD`, preservam identidade, magnitude, escala, moeda e estado após commit. O `numeric` sem escala fixa não arredondou essas fixtures.
- **Verificação:** `mvnw.cmd --batch-mode --no-transfer-progress -Dtest=TransacaoRepositoryIntegrationTest test`: 2 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify`: 43 testes, zero falhas/erros/skips e JAR gerado. Contexto padrão e regressões HTTP continuam verdes sem DataSource.
- **Ativação deliberada:** `application.yml` exclui a auto-configuração de DataSource somente quando o perfil `persistencia` não está ativo; no perfil, Flyway/JPA funcionam normalmente, `ddl-auto=validate` e `open-in-view=false`. O adapter é bean apenas nesse perfil. Não há exclusão global que mascare o teste de banco. Ativar o perfil exige configurar conexão; não instala nem inicia PostgreSQL automaticamente fora dos testes.
- **Limites:** V1 contém PK e NOT NULL, mas ainda não tem CHECKs monetários, de formato de moeda ou de estados. O domínio continua protegendo sua fábrica; gravações SQL diretas ainda não têm todas as guardas planejadas. ID inexistente, colisão sem sobrescrita e rollback exigem cenários próprios. O endpoint não chama o repository, mesmo com o perfil ativo; não há GET, eventos ou timestamp.
- **Revisão:** a configuração sem banco é transitória até conectar o caso de uso. As dependências de produção foram adicionadas por necessidade do adapter, sem novos BOMs ou versões sobrescritas. Warning conhecido Mockito/Byte Buddy permanece. Próximo comportamento: constraint monetária no PostgreSQL, com teste que contorne as validações do domínio.
- **Incidente após os testes:** o Docker Desktop encerrou com erro ao inicializar o gerenciador de inferência porque não conseguiu remover/acessar `dockerInference`; depois disso, CLI e engine ficaram indisponíveis. O erro ocorreu após o teste focado e o `verify` verdes, sem invalidar seus resultados já concluídos, mas bloqueia novas execuções locais com Testcontainers até reiniciar/diagnosticar o Docker. Nenhum arquivo interno do Docker foi removido e nenhuma limpeza ou reset foi aplicado.

### 8.5 Constraint monetária no PostgreSQL

- **Entrega:** [PR #24](https://github.com/Joaomagh/credpay/pull/24).
- **CI e merge:** [CI Linux #42](https://github.com/Joaomagh/credpay/actions/runs/34790415311) verde para `fcd64c5`; merge em `203cc3e`.
- **Red:** após adicionar somente o teste parametrizado, PostgreSQL 17.11 com V1 aceitou por SQL direto `0`, `-0.01`, `NaN`, `Infinity` e `-Infinity`. O teste focado executou 7 casos: os 2 round-trips válidos passaram e os 5 casos novos falharam com `Expecting code to raise a throwable`.
- **Green:** a migration V2 adiciona `ck_transacoes_valor_positivo_finito`, exigindo `valor > 0` e excluindo explicitamente os três valores especiais do tipo `numeric`. Nenhuma validação Java, dependência ou contrato HTTP mudou.
- **Evidência do controle:** o teste usa `JdbcTemplate` e `INSERT` direto, sem fábrica de domínio ou adapter JPA, e exige `DataIntegrityViolationException` com o nome da constraint na stack trace. Assim, a falha é atribuída ao controle do banco, não a outra validação da aplicação.
- **Verificação:** teste focado com 7 casos verdes após V1/V2; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 48 testes, zero falhas/erros/skips e JAR gerado. Após fortalecer a asserção da causa, os 7 casos focados foram repetidos e continuaram verdes.
- **Ambiente:** o Docker Desktop voltou a responder sem limpeza ou reset; Testcontainers conectou ao engine 28.4.0/API 1.51 e criou containers descartáveis. O warning conhecido de autoanexação Mockito/Byte Buddy permanece.
- **Limites:** a constraint não define precisão/escala máximas, formato da moeda ou status permitido. Colisão de UUID, busca ausente, rollback e conexão do endpoint continuam sem cobertura própria.
- **Próximo:** provar que uma segunda inserção com o mesmo UUID falha sem sobrescrever o registro original.

### 8.6 Colisão de UUID sem sobrescrita

- **Entrega:** [PR #25](https://github.com/Joaomagh/credpay/pull/25).
- **CI e merge:** [CI Linux #45](https://github.com/Joaomagh/credpay/actions/runs/34790749602) verde para `ff596d4`; merge em `38af046`.
- **Teste de caracterização:** a primeira inserção usa `10.00/BRL`; a segunda usa o mesmo UUID com `20.00/USD`. A segunda transação falha com `DataIntegrityViolationException`, SQLState `23505` e referência a `transacoes_pkey`.
- **Integridade preservada:** depois da transação que falhou, uma nova leitura recupera `10.00/BRL`, escala 2 e `PENDENTE`. Não existe upsert nem sobrescrita silenciosa.
- **TDD honesto:** o teste nasceu verde porque a PK da V1 e o uso de `EntityManager.persist` já forneciam o comportamento. Nenhum red foi fabricado e nenhum código de produção foi alterado; o valor do incremento é tornar a garantia executável contra regressões.
- **Verificação:** teste focado com 8 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 49 testes, zero falhas/erros/skips e JAR gerado. PostgreSQL 17.11/Flyway V1-V2/Testcontainers foram usados de verdade.
- **Limites:** a exceção ainda não é traduzida para um erro de aplicação porque o endpoint não usa o repository. Busca ausente e rollback ainda exigem cobertura própria.
- **Próximo:** provar que buscar um UUID inexistente retorna vazio sem mascarar erros de infraestrutura.

### 8.7 Busca por UUID inexistente

- **Entrega:** [PR #26](https://github.com/Joaomagh/credpay/pull/26).
- **CI e merge:** [CI Linux #48](https://github.com/Joaomagh/credpay/actions/runs/34791060231) verde para `fe19784`; merge em `28c4498`.
- **Teste de caracterização:** uma busca por UUID fixo que não foi inserido executa SELECT real em outra transação e retorna `Optional.empty()`.
- **Falhas não mascaradas:** `TransacaoJpaRepository` converte somente o `null` legítimo retornado por `EntityManager.find`. O adapter não captura exceções; indisponibilidade, timeout ou falha SQL continuam propagando e não são apresentados como ausência.
- **TDD honesto:** o teste nasceu verde porque `Optional.ofNullable(entityManager.find(...))` já implementava o contrato. Nenhuma falha artificial foi criada e nenhum código de produção mudou.
- **Verificação:** teste focado com 9 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 50 testes, zero falhas/erros/skips e JAR gerado. PostgreSQL 17.11, Flyway V1-V2 e Testcontainers foram executados.
- **Limites:** não há consulta HTTP nem teste deliberado de indisponibilidade do banco. O próximo cenário isolará rollback antes da conexão do endpoint.
- **Próximo:** provar que uma inserção em transação revertida não fica visível em leitura posterior.

### 8.8 Rollback da inserção

- **Entrega:** [PR #27](https://github.com/Joaomagh/credpay/pull/27).
- **CI e merge:** [CI Linux #51](https://github.com/Joaomagh/credpay/actions/runs/34793061473) verde para `0e61edf`; merge em `1d396a5`.
- **Teste de caracterização:** o repository recebe uma transação válida dentro de `TransactionTemplate`; `EntityManager.flush()` força o INSERT real antes de `setRollbackOnly()`.
- **Integridade preservada:** depois do rollback, uma nova transação executa SELECT pelo mesmo UUID e retorna vazio. O adapter participa da unidade de trabalho coordenada e não confirma a escrita independentemente.
- **TDD honesto:** o teste nasceu verde porque `EntityManager.persist` já participa da transação JPA. Nenhum red foi fabricado e nenhum código de produção foi alterado.
- **Verificação:** teste focado com 10 casos verdes e log de INSERT/SELECT; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 51 testes, zero falhas/erros/skips e JAR gerado.
- **Limites:** o teste não cobre falha no momento do commit nem a resposta HTTP correspondente. A aplicação ainda possui um modo padrão transitório sem DataSource e o endpoint não persiste.
- **Próximo:** definir a baseline de ativação do PostgreSQL e da fronteira transacional antes de conectar o caso de uso ao repository.

### 8.9 Baseline de ativação da persistência na criação

**Status:** aprovada para o próximo incremento de implementação.

**Entrega:** [PR #28](https://github.com/Joaomagh/credpay/pull/28).

#### Execução real

- PostgreSQL será obrigatório para iniciar e executar o `transacoes-service`; não haverá repository volátil, fallback em memória ou criação não persistida quando a aplicação real estiver ativa.
- O adapter JPA deixará de depender do perfil `persistencia`. A exclusão condicional de `DataSourceAutoConfiguration` será removida.
- `spring.jpa.hibernate.ddl-auto=validate` e `spring.jpa.open-in-view=false` valerão na configuração normal. Flyway continuará sendo o único responsável por criar/evoluir o schema.
- A conexão será fornecida pelas propriedades padrão do Spring, normalmente `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`. Nenhuma credencial ou URL operacional terá valor padrão versionado.
- Ausência ou indisponibilidade do banco fará a aplicação falhar de modo observável; não será convertida em execução degradada que aceite dados voláteis.

#### Fronteira transacional

- `CriarTransacaoService` receberá `TransacaoRepository` por injeção de construtor, criará a entidade de domínio e chamará `inserir` antes de produzir o resultado.
- O caso de uso será a fronteira da transação local com `@Transactional`; o adapter continuará sem iniciar ou confirmar transações próprias.
- Exceções de persistência continuarão propagando. O controller só poderá construir/enviar `201 Created` depois que a chamada transacional retornar, portanto depois do commit bem-sucedido.
- Este incremento não adicionará outbox ou evento: a atomicidade entre PostgreSQL e RabbitMQ será tratada quando a publicação confiável entrar.

#### Estratégia de testes

| Teste | Papel após a mudança | Infraestrutura |
|---|---|---|
| `CriarTransacaoServiceTest` | provar que o domínio criado é entregue ao repository e que o resultado preserva os mesmos dados | mock somente da porta `TransacaoRepository` |
| `TransacaoControllerTest` | manter o contrato MVC isolado do caso de uso | mock da porta `CriarTransacao` |
| `TransacaoHttpTest` | provar HTTP → controller → caso de uso transacional → adapter → PostgreSQL e leitura após o `201` | contexto Spring completo e PostgreSQL/Testcontainers |
| `TransacaoRepositoryIntegrationTest` | manter migrations, constraints e semântica isolada do adapter | slice JPA e PostgreSQL/Testcontainers |

`TransacoesServiceApplicationTest`, que hoje apenas sobe o contexto sem banco, será removido quando `TransacaoHttpTest` comprovar a inicialização do contexto real com PostgreSQL; manter ambos não acrescentaria um controle diferente. Casos unitários e MVC podem continuar sem banco porque substituem explicitamente a fronteira externa, nunca porque a aplicação de produção tenha fallback oculto.

#### Limites do próximo incremento

Sem Docker Compose, consulta HTTP, idempotência, tradução específica de indisponibilidade/constraint, RabbitMQ, outbox, evento ou dependência nova. A configuração de execução local com PostgreSQL será preparada em incremento próprio depois que a conexão do caso de uso estiver comprovada por Testcontainers.

### 8.10 Criação HTTP persistente e transacional

- **Entrega:** [PR #29](https://github.com/Joaomagh/credpay/pull/29).
- **CI e merge:** [CI Linux #54](https://github.com/Joaomagh/credpay/actions/runs/34793659500) verde para `299f3ca`; merge em `6994aef`.
- **Red unitário:** após alterar somente `CriarTransacaoServiceTest`, a compilação falhou porque o serviço ainda aceitava apenas o construtor sem argumentos. O teste novo exigia a porta `TransacaoRepository` e a entrega da transação criada para `inserir`.
- **Green unitário:** o serviço passou a receber o repository por construtor, chamar `inserir` antes de compor o resultado e executar `executar` com `@Transactional`. Os 2 casos unitários passaram e verificaram UUID, valor/escala, moeda e `PENDENTE` na entidade entregue à porta.
- **Red HTTP:** com somente o teste HTTP preparado para PostgreSQL real, o container iniciou, mas o contexto padrão produziu 25 erros por uma causa única: não havia bean `TransacaoRepository`, pois o adapter dependia do perfil `persistencia` e o DataSource estava excluído por padrão.
- **Green HTTP:** o perfil/fallback sem banco foi removido, o adapter JPA passou a ser bean normal e a configuração sempre usa Flyway, Hibernate `validate` e `open-in-view=false`. `TransacaoHttpTest` inicia PostgreSQL 17.11, executa o fluxo completo e relê cada transação válida em nova transação após o `201`.
- **Proxy transacional:** `CriarTransacaoService` deixou de ser `final` porque a configuração padrão do Spring usa proxy de classe para `@Transactional`; a classe continua package-private e sem extensão de domínio.
- **Verificação:** `CriarTransacaoServiceTest` com 2 casos verdes; `TransacaoHttpTest` com 25 casos verdes; `mvnw.cmd --batch-mode --no-transfer-progress verify` com 50 testes, zero falhas/erros/skips e JAR gerado. O total anterior de 51 caiu pela remoção deliberada de `TransacoesServiceApplicationTest`; a inicialização do contexto real agora é coberta pelo teste HTTP com PostgreSQL.
- **Configuração:** execução real exige `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`. Sem banco válido, o serviço falha ao iniciar em vez de aceitar transações voláteis. Nenhum segredo foi adicionado.
- **Limites:** sem consulta HTTP, Docker Compose, idempotência, tratamento específico de indisponibilidade, RabbitMQ, outbox, evento ou dependência nova.
- **Próximo:** definir o contrato mínimo de `GET /transacoes/{id}` antes da implementação.

### 8.11 Consulta HTTP por UUID válido

- **Entrega:** [PR #31](https://github.com/Joaomagh/credpay/pull/31).
- **CI e merge:** [CI Linux #57](https://github.com/Joaomagh/credpay/actions/runs/34801824795) verde para `530f29d`; merge em `e4a81fb`.
- **Red de aplicação:** após adicionar somente `BuscarTransacaoServiceTest`, a compilação falhou pela ausência de `BuscarTransacaoService` e `TransacaoNaoEncontradaException`.
- **Green de aplicação:** a porta `BuscarTransacao` e o serviço mínimo passaram 2 testes, consultando o repository em `@Transactional(readOnly = true)`, preservando os dados encontrados e lançando erro explícito quando ausentes.
- **Red MVC:** os dois cenários GET falharam com o handler de recurso estático: o existente recebeu `404` em vez de `200` e o ausente não recebeu `application/problem+json`.
- **Green MVC:** o controller passou a delegar a consulta e o advice traduz `TransacaoNaoEncontradaException` para `404` com título e detalhe estáveis. Os 3 testes MVC, incluindo a criação preexistente, ficaram verdes.
- **Integração:** `TransacaoHttpTest` cria uma transação pelo POST e a consulta pelo UUID contra PostgreSQL real; outro cenário comprova `404 Problem Details` para UUID válido não persistido. Os 27 casos HTTP ficaram verdes.
- **Verificação:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 56 testes, zero falhas/erros/skips e gerou o JAR. PostgreSQL 17.11, Flyway V1-V2 e Testcontainers foram executados.
- **Limites:** sem tratamento contratual de UUID malformado, listagem, paginação, filtros, cache, lock, autenticação, eventos ou dependência nova.
- **Próximo:** definir o contrato HTTP mínimo para UUID malformado antes de implementá-lo.

### 8.12 Baseline de erro para UUID malformado

- **Entrega:** [PR #32](https://github.com/Joaomagh/credpay/pull/32).
- **Implementação:** [PR #33](https://github.com/Joaomagh/credpay/pull/33).
- **CI e merge:** [CI Linux #60](https://github.com/Joaomagh/credpay/actions/runs/34803286898) verde para `1f1498d`; merge em `0ea9620`.
- **Decisão:** distinguir sintaxe inválida (`400`) de ausência de recurso (`404`) e manter uma mensagem pública estável, sem detalhes do conversor Java.
- **Fronteira:** a conversão do path ocorre antes da porta `BuscarTransacao`; o teste MVC deverá provar ausência de interação com o caso de uso.
- **Red MVC:** o Spring converteu o path antes do controller, mas `MethodArgumentTypeMismatchException` foi capturada pelo handler genérico de `IllegalArgumentException`; o teste recebeu `422` e a mensagem interna `Invalid UUID string: nao-e-uuid` em vez do contrato seguro.
- **Green MVC:** um handler específico passou a retornar `400`, título e detalhe estáveis. Os 4 testes MVC ficaram verdes e `verifyNoInteractions` comprovou que `BuscarTransacao` não foi chamado.
- **Integração:** o contexto Spring completo com PostgreSQL/Testcontainers retornou o mesmo Problem Details; `TransacaoHttpTest` executou 28 casos verdes.
- **Verificação:** `mvnw.cmd --batch-mode --no-transfer-progress verify` executou 58 testes, zero falhas/erros/skips e gerou o JAR.
- **Limites:** não cobre rota sem ID, parâmetros extras, normalização textual, listagem ou outro tipo de path variable.
- **Próximo:** definir o contrato mínimo de idempotência da criação antes da implementação.

### 8.13 Baseline de idempotência da criação

- **Entrega:** [PR #34](https://github.com/Joaomagh/credpay/pull/34).
- **Chave:** header obrigatório `Idempotency-Key` em formato UUID, distinto do UUID da transação.
- **Repetição:** mesmo payload repete a resposta original; payload diferente produz `409` e não altera a primeira transação.
- **Equivalência:** valor é comparado numericamente e moeda por código; diferenças de JSON ou escala textual não criam outra operação.
- **Concorrência:** unicidade e atomicidade pertencem ao PostgreSQL; check-then-insert sem controle no banco é insuficiente.
- **Retenção:** sem expiração na v1; crescimento e política de limpeza são riscos residuais documentados.
- **Implementação incremental:** primeiro migration/adapter e testes de unicidade/busca; depois semântica do caso de uso; por fim header e contratos HTTP.
- **Limites:** nenhuma migration, API ou regra foi alterada neste incremento documental.
- **Próximo:** implementar a persistência mínima da chave idempotente sem mudar o endpoint ainda.

### 8.14 Persistência da chave idempotente

- **Entrega:** [PR #35](https://github.com/Joaomagh/credpay/pull/35).
- **Desenho:** V3 cria `idempotencias_transacao`, com chave UUID como PK, `transacao_id` obrigatório, único e referenciado por FK. A tabela de associação permite introduzir a infraestrutura sem fingir que o POST atual já é idempotente.
- **Porta:** `TransacaoRepository` recebe operações adicionais de inserção associada e busca por chave; as operações antigas permanecem enquanto o caso de uso ainda não foi migrado.
- **Adapter:** `IdempotenciaTransacaoEntity` associa chave e entidade de transação; `CascadeType.PERSIST` grava ambas na mesma transação local.
- **Red:** o primeiro teste falhou na compilação somente porque a porta ainda não aceitava `inserir(chave, transacao)` nem `buscarPorChaveIdempotencia(chave)`.
- **Green focado:** após V3, entidade e adapter, o teste real aplicou três migrations e executou 11 casos verdes, incluindo INSERT da transação, INSERT da associação e SELECT posterior em outra transação.
- **Controles adicionais:** testes de caracterização exigem que chave duplicada falhe pela PK sem substituir a associação original e que chave nula seja rejeitada. Eles foram adicionados depois do primeiro green.
- **Incidente de ambiente:** na verificação final local, Docker Desktop estava sem o pipe do engine Linux. O `verify` executou 18 testes sem Docker com sucesso, mas três classes Testcontainers abortaram antes dos cenários. Uma tentativa segura de iniciar o Desktop não restaurou o engine; nenhum reset, prune ou remoção foi feito.
- **CI:** [CI Linux #63](https://github.com/Joaomagh/credpay/actions/runs/35047832084) verde para `adc567b`; a suíte executou 61 testes, incluindo os três cenários novos de idempotência, sem falhas/erros/skips, e gerou o JAR.
- **Limites:** endpoint e caso de uso ainda ignoram idempotência; não há replay, conflito HTTP ou teste concorrente neste incremento.
- **Próximo:** implementar a semântica idempotente no caso de uso, ainda sem alterar o contrato HTTP.

### 8.15 Semântica idempotente no caso de uso

- **Entrega:** [PR #36](https://github.com/Joaomagh/credpay/pull/36).
- **CI e merge:** [CI Linux #67](https://github.com/Joaomagh/credpay/actions/runs/35049898921) verde para `45f81e3`; merge em `477c0e5`, com 67 testes na suíte.
- **Red:** seis novos casos não compilaram porque `CriarTransacaoService` ainda não aceitava chave e `ConflitoIdempotenciaException` não existia.
- **Primeira criação:** uma chave ausente no repository gera transação validada pelo domínio e usa `inserir(chave, transacao)`.
- **Replay:** valor numericamente equivalente por `BigDecimal.compareTo` e mesma moeda devolvem a transação original, preservando UUID e escala, sem nova inserção.
- **Conflito:** valor ou moeda diferentes lançam `ConflitoIdempotenciaException` com a mensagem pública aprovada e não gravam outra transação.
- **Validação:** a candidata é criada antes da consulta, portanto replay não contorna as validações de domínio existentes.
- **Green:** `CriarTransacaoServiceTest` executou 8 casos verdes; a suíte unitária/MVC afetada executou 24 testes sem falhas.
- **Limite conhecido:** duas primeiras requisições concorrentes ainda podem observar ausência antes de uma vencer a PK; convergência após essa disputa será tratada antes de conectar HTTP.
- **Próximo:** provar e implementar a convergência concorrente para a mesma chave.

### 8.16 Convergência concorrente da idempotência

- **Red:** o teste unitário exigiu que o repository bloqueasse a chave antes da consulta e falhou na compilação porque o controle ainda não existia.
- **Controle:** `TransacaoJpaRepository` usa `pg_advisory_xact_lock` derivado da chave; como o lock é transacional, PostgreSQL o libera automaticamente no commit ou rollback.
- **Ordem:** `CriarTransacaoService` valida a candidata, adquire o lock e só então consulta/insere. Requisições da mesma chave são serializadas; chaves diferentes não compartilham deliberadamente o mesmo lock, salvo colisão de hash conservadora.
- **Teste real:** duas threads iniciam juntas, cada uma em sua transação Spring, e devem retornar o mesmo UUID; o banco deve conter uma única associação para a chave.
- **Validação local:** 8 testes unitários verdes e toda a suíte compilada. Docker local permanece indisponível, portanto o cenário concorrente PostgreSQL é barreira obrigatória do CI antes do merge.
- **Aprendizado do CI:** a primeira execução ([CI Linux #69](https://github.com/Joaomagh/credpay/actions/runs/35053308216)) revelou que o retorno `void` de `pg_advisory_xact_lock` não pode ser extraído como `Long` pelo Hibernate. A consulta foi ajustada para adquirir o lock no `FROM` e retornar o literal `1`.
- **Evidência:** [PR #37](https://github.com/Joaomagh/credpay/pull/37); [CI Linux #70](https://github.com/Joaomagh/credpay/actions/runs/35053556037) verde para `e53803c`, incluindo o cenário concorrente com PostgreSQL real.
- **Limites:** lock específico de PostgreSQL; não há timeout próprio, métrica de espera nem contrato HTTP neste incremento.
- **Próximo:** conectar `Idempotency-Key` ao endpoint e traduzir ausência, formato inválido e conflito.

### 8.17 Idempotência no contrato HTTP

- **Red:** `TransacaoControllerTest` passou a exigir o header e seus erros; 7 testes foram executados e 4 falharam porque o controller ignorava a chave e chamava o caminho não idempotente, produzindo resultado nulo.
- **Green MVC:** o controller valida presença e formato UUID canônico, chama exclusivamente o caso de uso idempotente e o advice traduz chave inválida em `400` e conflito em `409`; os 7 testes MVC passaram.
- **Refactor:** o método de criação sem chave foi removido da porta e do serviço, evitando um caminho interno que contornasse a idempotência obrigatória.
- **Teste real:** `TransacaoHttpTest` envia chave em toda criação e cobre replay com corpo e `Location` originais, além do conflito com payload diferente.
- **Validação local:** 13 testes focados de controller e aplicação verdes; `test-compile` verde.
- **Evidência:** [PR #38](https://github.com/Joaomagh/credpay/pull/38); [CI Linux #73](https://github.com/Joaomagh/credpay/actions/runs/35054238285) verde para `5ecda07`, com 71 testes sem falhas, erros ou skips e JAR gerado.
- **Limites:** não há expiração, escopo por cliente, autenticação, evento, outbox ou RabbitMQ.
- **Próximo:** definir o contrato versionado mínimo de `TransacaoCriada` e a estratégia de outbox antes de implementar mensageria.

### 8.18 Baseline da outbox transacional

**Estado:** migration V4, modelo, porta e adapter JDBC implementados; escrita atômica, leitura ordenada de pendentes e marcação de publicação comprovadas.

A primeira criação persistirá a transação, a associação idempotente e um único registro de outbox na mesma transação PostgreSQL. Replay equivalente apenas devolve o recurso existente; conflito não grava transação nem evento. Qualquer falha na gravação da outbox reverte toda a criação.

| Coluna planejada | Tipo PostgreSQL | Responsabilidade |
|---|---|---|
| `event_id` | `uuid` | chave primária e identidade usada na deduplicação |
| `aggregate_id` | `uuid` | ID da transação e chave de negócio do evento |
| `event_type` | `varchar(100)` | literal `TransacaoCriada` |
| `event_version` | `integer` | versão positiva do contrato, inicialmente `1` |
| `payload` | `jsonb` | envelope completo já serializado |
| `occurred_at` | `timestamptz` | instante UTC do fato |
| `published_at` | `timestamptz` nulo | ausente enquanto pendente; preenchido somente após publicação confirmada |

O caso de uso criará o evento somente no caminho de primeira criação e o entregará a uma porta de outbox separada. O serviço continuará com uma única transação local Spring; não haverá transação distribuída entre PostgreSQL e RabbitMQ.

O publicador futuro lerá registros com `published_at` nulo, publicará e depois marcará o instante. Uma queda depois da publicação e antes da marcação causa reentrega: a garantia será pelo menos uma vez, não exatamente uma vez. Estratégia de claim/lease entre réplicas, batch, backoff, número de tentativas, retenção e limpeza serão decididos com os testes do publicador, sem inflar a primeira migration.

**TDD e evidências:** o tipo/porta e o teste foram publicados antes do adapter. O [CI Linux #76](https://github.com/Joaomagh/credpay/actions/runs/35054744312) executou 72 testes e apresentou um único erro esperado: ausência de bean `OutboxRepository`. No green, V4 e o primeiro adapter foram adicionados; o [CI Linux #77](https://github.com/Joaomagh/credpay/actions/runs/35054907592) executou 73 testes sem falhas, erros ou skips e gerou o JAR. O adapter passou a se chamar `OutboxJdbcRepository` quando suas operações SQL explícitas foram ampliadas.

**Aceite comprovado:** depois de commit real, a leitura SQL preserva `eventId`, `aggregateId`, tipo, versão, JSON e instante; `published_at` permanece nulo. A inspeção do schema comprova que somente `published_at` aceita nulo.

**Limites atuais:** não há publicador, scheduler, claim/lease entre réplicas, contador de tentativas, retry com backoff ou retenção. Ler e marcar são operações disponíveis, mas nenhuma rotina as coordena automaticamente.

**Próximo:** publicar um evento pendente com confirmação do RabbitMQ e marcar `published_at` somente após `ack` sem retorno.

### 8.19 Geração atômica de `TransacaoCriada`

- **Refactor preparatório:** `CriarTransacaoService` passou a receber porta da outbox, `Clock` e `ObjectMapper` sem mudar comportamento; os 6 testes unitários permaneceram verdes e toda a suíte compilou.
- **Red:** os 6 casos unitários executaram; somente as 2 primeiras criações falharam porque `OutboxRepository.adicionar` não foi chamado. Replay e conflito já confirmaram zero eventos.
- **Green unitário:** depois de persistir a primeira transação, o caso de uso cria um UUID de evento, usa instante UTC do relógio injetado, serializa o envelope v1 e o adiciona à outbox. Os 6 casos passaram, preservando inclusive a escala textual de `amount`.
- **Atomicidade comprovada:** teste PostgreSQL simula falha da porta depois da inserção e confirma rollback de `transacoes` e `idempotencias_transacao`. Os testes HTTP confirmam exatamente um evento após primeira criação seguida de replay ou conflito.
- **Validação local:** teste unitário focado verde e `test-compile` verde.
- **Evidência:** [PR #41](https://github.com/Joaomagh/credpay/pull/41); [CI Linux #80](https://github.com/Joaomagh/credpay/actions/runs/35172677557) verde para `59e0fc9`, com 74 testes sem falhas, erros ou skips e JAR gerado.
- **Limites:** o evento só é persistido; nenhum processo lê ou publica a outbox. Não há RabbitMQ, marcação de publicação, retry ou DLQ.
- **Próximo:** definir a baseline mínima da mensageria e do publicador antes de adicionar Spring AMQP.

### 8.20 Leitura e marcação da outbox

- **Contrato:** `OutboxRepository.buscarPendentes(limite)` retorna somente eventos com `published_at` nulo, limitado e ordenado por `occurred_at`, depois `event_id`; `marcarPublicado(eventId, publicadoEm)` preenche o instante somente se o registro ainda estiver pendente.
- **Red:** o teste de integração foi escrito primeiro e a compilação falhou apenas pela ausência das duas operações na porta. Uma tentativa anterior de execução nem chegou ao build por bloqueio de rede e não foi considerada evidência red.
- **Green local parcial:** todas as fontes e os 11 arquivos de teste compilaram. A execução Testcontainers local permaneceu bloqueada pela indisponibilidade conhecida do Docker Desktop.
- **Feedback do primeiro CI:** o [CI Linux #90](https://github.com/Joaomagh/credpay/actions/runs/35180801615) comprovou seleção, limite e ordem, mas revelou que `JSONB` normaliza espaços. O teste foi corrigido para comparar a árvore JSON, pois whitespace não pertence ao contrato.
- **Evidência final:** [PR #44](https://github.com/Joaomagh/credpay/pull/44); [CI Linux #91](https://github.com/Joaomagh/credpay/actions/runs/35180962736) verde com 77 testes, zero falhas, erros ou skips e JAR gerado.
- **Limites:** sem publicação, scheduler, concorrência entre pollers, claim/lease, retry, backoff ou retenção. A marcação ainda não está ligada a confirmação do broker.

## 9. Mensageria e tratamento de falhas

**Estado:** ambos os serviços possuem outbox e publicação confirmada com scheduler opt-in de réplica única. A topologia de entrada, listener, retry e DLQ do processador ainda não foram implementados.

### 9.1 Topologia mínima

| Recurso | Nome | Tipo/propriedades | Responsável |
|---|---|---|---|
| exchange de eventos | `credpay.transacoes.v1` | direct, durável, não auto-delete | `transacoes-service` |
| routing key | `transacao.criada.v1` | literal versionado | contrato compartilhado |
| fila de processamento | `credpay.processamento.transacao-criada.v1` | quorum, durável, não exclusiva, não auto-delete; ainda não declarada | `processamento-service` |
| dead-letter exchange | `credpay.processamento.dlx.v1` | direct, durável, não auto-delete; ainda não declarada | `processamento-service` |
| dead-letter routing key | `transacao.criada.dlq.v1` | literal versionado; ainda não aplicado | `processamento-service` |
| dead-letter queue | `credpay.processamento.transacao-criada.dlq.v1` | quorum, durável, não exclusiva, não auto-delete; ainda não declarada | `processamento-service` |
| exchange do resultado | `credpay.processamento.v1` | direct, durável, não auto-delete; implementada | `processamento-service` |
| routing key do resultado | `transacao.processada.v1` | literal versionado; implementado | contrato compartilhado |

O produtor declara somente sua exchange. A fila, binding, DLX e DLQ pertencem ao consumidor; o teste do produtor usará uma fila efêmera exclusiva ligada à exchange, sem fazê-lo depender da topologia interna do serviço futuro. Filas quorum em um container de nó único comprovam configuração e comportamento, não alta disponibilidade.

### 9.2 Publicação confiável da outbox

- mensagens serão persistentes, com `contentType=application/json`, `messageId=eventId`, `type=TransacaoCriada` e `correlationId` igual ao ID da transação;
- `RabbitTemplate` usará `mandatory=true`, publisher returns e confirms correlacionados; o `CorrelationData` usará `eventId`;
- a outbox só receberá `published_at` depois de `ack` do broker e ausência de retorno por falta de rota;
- `nack`, return, exceção de conexão ou timeout de 5 segundos mantêm o registro pendente para nova tentativa; nenhum desses casos apaga o evento;
- a publicação será pelo menos uma vez. Uma queda depois do `ack` e antes do update pode publicar novamente; consumidores deduplicarão por `eventId`;
- a primeira versão processará no máximo 20 eventos por lote, em ordem de `occurred_at` e `event_id`. Execução concorrente por múltiplas réplicas fica bloqueada até existir claim/lease testado;
- retry do produtor ocorre pela permanência na outbox. Contador, backoff persistido e alerta entram quando o poller for implementado e medido, sem inventar exatamente uma vez.

Publisher confirms cobrem produtor → broker e são independentes do ack do consumidor. Mensagens obrigatórias sem rota precisam ser tratadas por publisher returns; um `ack` isolado não prova roteamento. Essas decisões seguem as referências oficiais de [confirms/acks](https://www.rabbitmq.com/docs/confirms) e [Spring AMQP confirms/returns](https://docs.spring.io/spring-amqp/reference/amqp/template.html).

### 9.3 Consumo, retry e DLQ parciais

O contrato refinado de B04.1 está na seção 9.28. O listener opt-in usa ack pelo container após sucesso/commit e prefetch `10`. Payload inválido e conflito de identidade são rejeitados sem requeue; demais falhas recebem até três tentativas totais, com esperas configuradas de 1 e 2 segundos, e rejeição segura ao esgotar (B04.7–B04.9). Replay equivalente e reentrega real após fechamento da conexão entre commit/ack preservaram resultado/outbox no broker real (B04.6/B04.10). Não há exactly-once: deduplicação durável continua necessária. Consumo operacional permanece desligado até provisionamento/verificação da política e fechamento das lacunas de dead-lettering.

DLQ não é garantia absoluta de entrega: o dead-lettering também pode falhar. Em quorum queues, a estratégia padrão é `at-most-once`; `at-least-once` exige configuração adicional e prova, conforme a seção 9.28. Um container de nó único não prova alta disponibilidade nem recuperação de falhas de quorum. Referências: [Quorum Queues](https://www.rabbitmq.com/docs/quorum-queues) e [Dead Letter Exchanges](https://www.rabbitmq.com/docs/dlx).

### 9.4 Dependências e ambiente aprovados

| Item | Baseline |
|---|---|
| cliente Spring | `spring-boot-starter-amqp`, versão gerenciada pelo Spring Boot 3.5.16; Spring AMQP 3.2.12 |
| teste RabbitMQ | `org.testcontainers:rabbitmq`, escopo test, versão gerenciada 1.21.4 |
| broker de teste | RabbitMQ `4.3.5-management-alpine`, com digest multi-arquitetura verificado e fixado no incremento de implementação |
| credenciais | somente valores fictícios do container; nenhuma credencial versionada |

Não será adicionado `spring-boot-testcontainers`, Awaitility separado, cliente RabbitMQ direto ou framework de schema. A versão da imagem acompanha a série 4.3 atualmente suportada, conforme [ciclo oficial](https://www.rabbitmq.com/release-information); tag flutuante e `latest` são proibidas.

### 9.5 Critérios de testes incrementais

1. container real inicia e a aplicação conecta com host/porta dinâmicos;
2. exchange durável existe e uma fila exclusiva de teste recebe `TransacaoCriada` pela routing key aprovada;
3. publicador envia payload e propriedades corretos, recebe confirm e marca outbox;
4. mensagem sem rota, `nack`, timeout ou broker indisponível não marca outbox;
5. retomada publica um pendente e tolera a janela de duplicação;
6. consumidor futuro deduplica reentrega e encaminha falha final à DLQ.

Cada item entra em um ciclo próprio. Os itens 1 a 3 e 5 estão comprovados; o item 4 cobre ausência de rota e `nack`, mas timeout e broker indisponível ainda carecem de prova vertical. O item 6 pertence ao futuro consumidor.

### 9.6 Implementação da topologia do produtor

- **Dependências:** `spring-boot-starter-amqp` em produção e `org.testcontainers:rabbitmq` em teste, ambas nas versões gerenciadas pela baseline aprovada.
- **Broker de teste:** RabbitMQ `4.3.5-management-alpine` fixado por digest e declarado como imagem compatível com o módulo Testcontainers.
- **Topologia:** `RabbitMqConfiguration` expõe a exchange direct `credpay.transacoes.v1`, durável e não auto-delete, além da routing key versionada `transacao.criada.v1`. Nenhuma fila do futuro consumidor foi criada no produtor.
- **Teste de integração:** uma fila exclusiva e efêmera é ligada à exchange; uma mensagem persistente percorre o broker real e é recebida pela routing key aprovada.
- **Preparação do red:** os CI #83 e #84 revelaram, respectivamente, a necessidade de declarar a imagem versionada como substituta compatível e de isolar o slice de mensageria das auto-configurações de banco. Essas falhas de infraestrutura de teste não foram registradas como red funcional.
- **Red válido:** o [CI Linux #85](https://github.com/Joaomagh/credpay/actions/runs/35179836927) iniciou o container e o contexto isolado, então falhou exclusivamente pela ausência do bean `DirectExchange` esperado.
- **Green:** o [CI Linux #87](https://github.com/Joaomagh/credpay/actions/runs/35180304621) executou 75 testes sem falhas, erros ou skips e gerou o JAR. A asserção usa `receivedDeliveryMode`, propriedade de entrada do Spring AMQP, para comprovar a persistência da mensagem recebida.
- **Limites daquele incremento:** a aplicação ainda não lia pendências nem configurava `mandatory`, returns ou confirms; essas capacidades entraram no incremento seguinte. A fila efêmera prova roteamento, não alta disponibilidade nem consumo de negócio.

### 9.7 Publicação confirmada de uma pendência

- **Orquestração:** `PublicarOutboxService.publicarProximo()` busca no máximo uma pendência, delega a publicação e marca `published_at` usando relógio UTC somente quando a porta retorna sucesso. Ausência, `nack` ou retorno preservam o registro pendente.
- **Mensagem:** `RabbitMqPublicadorEvento` envia o payload UTF-8 como `application/json`, persistente, com `messageId=eventId`, `type=eventType`, `correlationId=aggregateId` e `CorrelationData.id=eventId`.
- **Confiabilidade:** a configuração habilita confirm correlacionado, publisher returns e `mandatory`. O adapter aguarda até 5 segundos; sucesso exige `ack` e ausência de `ReturnedMessage`. Interrupção restaura o status da thread; timeout/erro de confirmação é propagado com contexto e não marca a outbox.
- **Red/green:** o caso de uso e o adapter nasceram de dois reds focados pela ausência dos respectivos tipos. Depois da implementação mínima, cada conjunto executou 3 testes unitários verdes; toda a suíte compilou localmente.
- **Integração:** uma fila efêmera comprova contrato e roteamento no broker real; sem binding, a mensagem obrigatória é retornada e a publicação falha.
- **Evidência:** [PR #45](https://github.com/Joaomagh/credpay/pull/45); [CI Linux #94](https://github.com/Joaomagh/credpay/actions/runs/35181807986) verde com 85 testes, zero falhas, erros ou skips e JAR gerado.
- **Limites:** não há scheduler, lote, retry/backoff persistido, claim/lease, coordenação entre réplicas, consumidor ou DLQ. O método precisa ser acionado explicitamente e processa somente um evento.

### 9.8 Lote manual limitado

- `PublicarOutboxService.publicarLote()` solicita no máximo 20 pendências, preservando a ordem fornecida pelo repository.
- Cada evento é marcado individualmente somente depois da confirmação. A primeira publicação que retorna `false` interrompe o lote; o evento falho e todos os seguintes permanecem pendentes.
- **Red:** os dois cenários novos não compilaram porque `publicarLote()` ainda não existia.
- **Green:** o teste focado executou 5 casos sem falhas; o [CI Linux #97](https://github.com/Joaomagh/credpay/actions/runs/35182480647) validou 87 testes, zero falhas, erros ou skips e gerou o JAR.
- **Limites:** o lote continua manual. Não há scheduler, paralelismo, claim/lease, backoff ou coordenação entre réplicas; executar mais de uma instância publicadora pode causar publicação concorrente do mesmo evento.

### 9.9 Scheduler opt-in de réplica única

- `OutboxSchedulingConfiguration` somente existe quando `credpay.outbox.publisher.enabled=true`; o padrão versionado é `false`.
- `OutboxPublisherScheduler` chama o lote com `fixedDelay`, usando `credpay.outbox.publisher.interval` (`PT1S` por padrão). O mesmo intervalo é usado como atraso inicial, evitando publicação durante o bootstrap imediato.
- Variáveis de ambiente: `CREDPAY_OUTBOX_PUBLISHER_ENABLED` e `CREDPAY_OUTBOX_PUBLISHER_INTERVAL`.
- **Red:** quatro testes não compilaram pela ausência da configuração e do scheduler.
- **Green:** os testes focados comprovaram ausência por padrão, criação por opt-in, delegação ao lote e placeholder do intervalo. O job `Maven verify` do [CI Linux #100](https://github.com/Joaomagh/credpay/actions/runs/35182848801) executou 91 testes sem falhas, erros ou skips e gerou o JAR.
- **Limite operacional:** `fixedDelay` evita sobreposição apenas dentro da mesma JVM. Sem claim/lease ou lock distribuído, habilitar o scheduler em mais de uma réplica pode publicar o mesmo evento concorrentemente e não é suportado.

### 9.10 Fluxo vertical de publicação comprovado

- **Cenário:** `PublicarOutboxIntegrationTest` inicia PostgreSQL e RabbitMQ com as imagens fixadas, mantém o scheduler desabilitado e usa os casos de uso reais, sem mocks ou transação externa de teste.
- **Aceite:** após criar `123.450 BRL`, o teste consulta a transação e o evento já confirmados no banco, observa `published_at` nulo, publica o lote e recebe o envelope completo e suas propriedades AMQP. O instante de publicação fica persistido; um segundo lote retorna zero, preserva o instante e não entrega outra mensagem.
- **Preparação corrigida:** o [CI #103](https://github.com/Joaomagh/credpay/actions/runs/35285010132) chegou à segunda leitura da fila, mas a fixture `auto-delete` já tinha sido removida após encerrar o primeiro consumidor. A fila de teste passou a ser exclusiva, com nome único e remoção no `finally`, permitindo as duas leituras. Isso corrigiu a fixture, não um defeito do publicador; [referência RabbitMQ](https://www.rabbitmq.com/docs/queues#temporary-queues).
- **Evidência:** [PR #48](https://github.com/Joaomagh/credpay/pull/48); [CI #104](https://github.com/Joaomagh/credpay/actions/runs/35285219623) com 92 testes, zero falhas, erros ou skips e JAR gerado. Compilação local verde; Docker local indisponível. Teste de regressão de comportamento existente, sem novo red/green de produção.
- **Revisão documental:** README corrigido para incluir `Idempotency-Key`, configuração RabbitMQ e scheduler; o estado atual de eventos substituiu afirmações antigas de implementação pendente.
- **Limites:** o teste comprova o caminho de sucesso do produtor e a ausência de republicação após a marcação. Não comprova recuperação de falhas, processamento do consumidor ou entrega exatamente uma vez.

### 9.11 Recuperação após ausência de rota

- **Cenário:** o segundo caso de `PublicarOutboxIntegrationTest` cria uma transação e mantém sua mensagem sem binding na primeira tentativa de publicação. O broker confirma o recebimento, mas devolve a mensagem obrigatória por ausência de rota.
- **Falha segura:** a primeira execução do lote retorna zero, mantém `published_at` nulo e preserva o mesmo `event_id` e payload na única linha da outbox.
- **Recuperação:** depois que o teste cria o binding aprovado, a nova execução publica exatamente o registro pendente. A fila recebe o mesmo `event_id` e JSON semanticamente equivalente, e somente então `published_at` é preenchido. Uma terceira execução não republica o evento já marcado.
- **Isolamento:** a base é limpa antes de cada cenário e cada fila exclusiva possui nome único e remoção explícita, evitando dependência da ordem de execução.
- **Evidência:** [PR #49](https://github.com/Joaomagh/credpay/pull/49); [CI Linux #107](https://github.com/Joaomagh/credpay/actions/runs/35286184441) verde. O teste nasceu como regressão de um comportamento de produção já implementado; por isso não houve red de produção artificial.
- **Limites:** o cenário comprova retorno por ausência de rota e recuperação posterior. Indisponibilidade do broker e timeout continuam sem prova vertical; consumidor, deduplicação e DLQ ainda não existem.

### 9.12 Baseline de processamento idempotente

**Estado:** contrato definido em 2026-09-30; persistência e idempotência sequencial/concorrente foram comprovadas em B02.3–B02.6. A outbox persiste a intenção na mesma transação do resultado desde B03.3; a publicação opt-in foi comprovada em B03.7–B03.10; consumo ainda está pendente.

#### Identidade e equivalência

| Situação | Contrato da v1 |
|---|---|
| Primeiro `eventId` e primeira `transactionId` válidos | decidir com a política vigente e registrar o resultado uma única vez |
| Mesmo `eventId`, conteúdo conhecido equivalente | devolver o resultado persistido, sem nova decisão, novo instante ou novo evento de saída |
| Mesmo `eventId`, conteúdo divergente | conflito permanente; preservar o resultado original, sem sobrescrever |
| Outro `eventId` para `transactionId` já processada | conflito permanente, mesmo com valor equivalente; o produtor v1 gera um único evento lógico por transação |
| Política alterada ou moeda removida depois do commit | replay usa decisão e limite persistidos, sem consultar a política atual; a aplicação ainda precisa de configuração válida para iniciar |
| Primeira tentativa revertida | não existe decisão confirmada; nova tentativa usa política vigente |

A equivalência considera `eventType`, `eventVersion`, `occurredAt` como instante, `correlationId`, `data.transactionId`, valor decimal, moeda e estado de entrada. Valor usa `BigDecimal.compareTo`; códigos de moeda seguem o contrato de entrada v1. Ordem/espaços do JSON, escala decimal equivalente e campos desconhecidos compatíveis não causam conflito. Não haverá fingerprint do JSON bruto. IDs, tipos e relação `correlationId = transactionId` serão validados antes do caso de uso; a comparação nunca legitima envelope inválido.

A escolha de conflito para um novo evento da mesma transação evita inventar aliases ou reprocessamento financeiro na v1. Um futuro fluxo de reprocessamento exigirá contrato próprio, não reutilização silenciosa de identidade. A chave HTTP `Idempotency-Key` não cruza essa fronteira.

#### Resultado e atomicidade planejados

O banco próprio do `processamento-service` é a autoridade, com unicidade para `eventId` recebido e `transactionId`. Consulta seguida de inserção, sem controle no banco, não basta. Concorrência e conflitos sem sobrescrita já foram comprovados em B02.6; a intenção de saída já é durável desde B03.3, mas o listener ainda não foi ativado.

O registro durável conserva campos semânticos da entrada, valor/moeda, limite efetivamente aplicado, `APROVADA` ou `REJEITADA`, instante de processamento e identidade do evento de saída. Resultado, marca de processamento da entrada e outbox de `TransacaoProcessada` são confirmados na mesma transação local; falha em qualquer escrita reverte todas. O formato mínimo do evento está aprovado acima e é gravado como JSONB na outbox própria.

Não há publicação AMQP direta dentro dessa transação nem acesso ao banco do outro serviço. O publicador da outbox envia o mesmo evento nas novas tentativas. A intenção de saída já é durável; consumir a entrada operacionalmente ainda depende do contrato de validação, ack, retry e DLQ do listener. Um resultado isolado não autoriza ack da mensagem real.

#### Confirmação e falhas

O listener futuro chamará um caso de uso transacional e só retornará com sucesso depois do commit confirmado. O `AcknowledgeMode.AUTO` do container Spring será usado após sucesso, não o `autoAck`/no-ack do protocolo RabbitMQ. Commit de banco e ack não são uma transação distribuída: falha nessa janela é resolvida por reentrega idempotente. Referências: [acks do RabbitMQ](https://www.rabbitmq.com/docs/confirms) e [transações Spring AMQP](https://docs.spring.io/spring-amqp/reference/amqp/transactions.html).

| Cenário negativo | Resultado exigido | Evidência futura |
|---|---|---|
| Falha ao gravar resultado ou outbox | rollback integral; nenhum ack de sucesso | PostgreSQL real e falha injetada na segunda escrita |
| Queda após commit, antes do ack | reentrega encontra resultado original e uma única intenção de saída | PostgreSQL + RabbitMQ, nova entrega e contagem no banco |
| Duas entregas equivalentes concorrentes | uma decisão/saída durável; outra retorna o mesmo resultado após resolver disputa | teste concorrente com transações distintas e constraints reais |
| Mesmo evento divergente ou nova identidade para transação concluída | conflito sem modificar resultado/outbox; erro permanente observável, encaminhado à DLQ sem retry transitório | teste de conflito, destino da mensagem e inspeção dos registros originais |
| Política muda após resultado confirmado | replay preserva limite, status, instante e identidade de saída | alterar política entre duas entregas |
| Moeda sem política na primeira tentativa | erro operacional, sem resultado financeiro; tentativas limitadas e DLQ/replay após correção | teste de falha, correção de configuração e replay controlado |
| JSON inválido ou versão incompatível | não decidir; encaminhamento permanente conforme política de DLQ | broker real e payload inválido |
| Publicação da saída repete após queda | evento mantém identidade; futuro consumidor do resultado também deduplica | teste de republicação e aplicação idempotente no produtor |

Falhas operacionais, ausência de política e mensagens na DLQ não são automaticamente `REJEITADA` nem `FALHOU`. B04.9 comprovou recuperação após falha controlada/rollback e esgotamento na integração; isso não prova replay operacional após correção de configuração nem todos os tipos de indisponibilidade. Os limites de dead-lettering continuam válidos. Não apagar resultados/marcas de deduplicação na v1; retenção depende de um horizonte de replay futuro. Banco crescente, falhas de DLQ e garantia apenas pelo menos uma vez permanecem riscos explícitos.

**Primeiro slice de implementação:** produzir um snapshot imutável de valor, moeda, limite e decisão, com teste de alteração posterior da política. Sem banco/identidade de evento nessa etapa; isso não prova idempotência ou durabilidade.

**Revisão documental:** P.O. e dev sênior revisaram o contrato em 2026-09-30. A alternativa de aceitar novo `eventId` como alias da mesma transação foi descartada por não ser exigida pelo produtor v1; o encaminhamento dos conflitos permanentes à DLQ foi explicitado. Validação deste incremento: diff, UTF-8 e links locais; não há teste de runtime nem evidência de persistência adicionada.

### 9.13 Baseline de persistência própria do processador — B02.2

**Estado:** decisão documental integrada e materializada no incremento B02.3. As dependências aprovadas, a configuração obrigatória, a migration V1, a porta e o adapter foram adicionados sem H2 ou banco alternativo. O Docker local permaneceu indisponível e nenhum start, reset ou container foi executado; o CI Linux comprovou o round-trip com PostgreSQL real.

#### Escolha de acesso e dependências

O registro de processamento usa JPA para mapear o agregado persistido e participar da transação local Spring. É a mesma estratégia já comprovada no primeiro serviço e reduz novas variáveis. A futura outbox poderá usar JDBC quando seleção ordenada, claim e update condicional exigirem SQL explícito. Conflitos/concorrência também poderão exigir constraint, lock ou SQL nativo específico, sem invalidar o mapeamento JPA do agregado nem criar um repository genérico.

| Dependência adicionada em B02.3 | Escopo | Versão gerenciada já comprovada | Motivo |
|---|---|---:|---|
| `spring-boot-starter-data-jpa` | compile | Spring Boot 3.5.16 / Hibernate 6.6.53.Final | entidade, transação local e adapter do resultado |
| `org.postgresql:postgresql` | runtime | 42.7.11 | driver do banco próprio |
| `org.flywaydb:flyway-core` | compile | 11.7.2 | migrations versionadas |
| `org.flywaydb:flyway-database-postgresql` | runtime | 11.7.2 | suporte Flyway específico |
| `org.testcontainers:junit-jupiter` | test | 1.21.4 | ciclo de vida no JUnit |
| `org.testcontainers:postgresql` | test | 1.21.4 | PostgreSQL real descartável |

As versões vêm do parent Spring Boot existente, sem BOM ou sobrescrita. B02.3 adicionou o conjunto junto do primeiro teste/adapter. Não entram Spring AMQP, H2, `spring-boot-testcontainers`, biblioteca de retry, Lombok ou outro mapper.

Imagem usada no teste e já executada pelo produtor: `postgres@sha256:051f7b7b3abdd564d5d1bd1e8c4b9c1b6e77087d1dd22020ede611c096a272e0`, correspondente a PostgreSQL 17.11 Bookworm. Reutilizar o artefato reduz variáveis, mas o teste do segundo serviço ainda precisa provar sua própria compatibilidade no CI.

#### Configuração e propriedade

O banco pertence exclusivamente ao `processamento-service`, sem foreign key, consulta ou credencial do banco do produtor. A aplicação exige `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`, sem credencial ou banco em memória padrão. Flyway cria e evolui o schema; Hibernate usa `ddl-auto=validate` e `open-in-view=false`. Testes fornecem conexão e credenciais fictícias via `@DynamicPropertySource`.

O health check recebe PostgreSQL descartável e mantém DataSource/Flyway ativos; nenhuma exclusão global deixa o contexto artificialmente verde.

#### Migration V1

Uma única tabela `processamentos` reúne a marca da entrada e o resultado, pois a v1 não aceita aliases de evento.

| Campo | Tipo | Invariante |
|---|---|---|
| `event_id` | `uuid` | PK; identidade única da entrada |
| `transaction_id` | `uuid` | único e obrigatório; uma decisão de negócio por transação |
| `event_type` | `varchar(64)` | literal `TransacaoCriada` |
| `event_version` | `integer` | literal `1` na v1 |
| `event_occurred_epoch_second` | `bigint` | segundos do `Instant` recebido, sem redução de precisão |
| `event_occurred_nano` | `integer` | `0..999999999`; recompõe exatamente o `Instant` |
| `correlation_id` | `uuid` | obrigatório e igual a `transaction_id` na v1 |
| `input_status` | `varchar(16)` | literal `PENDENTE` |
| `valor` | `numeric` | positivo, finito e sem escala fixa |
| `moeda` | `varchar(3)` | código de entrada preservado; formato `[A-Z]{3}` |
| `limite_aplicado` | `numeric` | positivo, finito e sem escala fixa |
| `resultado` | `varchar(16)` | `APROVADA` ou `REJEITADA` |
| `processed_at` | `timestamptz(6)` | instante atribuído à primeira decisão persistida, normalizado para micros |
| `output_event_id` | `uuid` | único e obrigatório; identidade congelada do futuro `TransacaoProcessada` |

PostgreSQL `timestamptz` possui precisão menor que os nanos de `Instant`. Separar epoch second/nano preserva equivalência temporal sem comparar texto bruto, ordem JSON ou whitespace e sem alterar silenciosamente `TransacaoCriada` v1. `processed_at` é gerado pelo `Clock` antes do commit, será truncado com `Instant.truncatedTo(ChronoUnit.MICROS)` antes de construir/persistir o registro e não participa da equivalência da entrada.

Constraints nomeadas protegem unicidades, literais, relação de correlação, intervalo de nanos e valores numéricos positivos/finitos. Para `valor` e `limite_aplicado`, exigem `> 0` e excluem explicitamente `NaN`, `Infinity` e `-Infinity`; a ordenação especial de `numeric` torna `> 0` isolado insuficiente. A validação completa ISO 4217 continua na aplicação; a constraint de três letras não afirma que todo código é moeda existente. Não há limpeza automática: retenção precisa de horizonte de replay aprovado.

A tabela ainda não é a outbox. B02.3 armazena `output_event_id` com listener desabilitado, sem contrato/payload de saída. B03 reutilizará exatamente essa identidade ao adicionar a intenção de saída em migration própria e na mesma transação do resultado, antes de qualquer listener real ser habilitado.

#### Primeiro round-trip aceito

O primeiro ciclo TDD implementa somente a porta, adapter JPA, entidade e V1 necessários para:

1. iniciar PostgreSQL descartável fixado por digest e aplicar a migration de produção;
2. gravar um resultado completo numa transação e concluir o commit;
3. limpar/separar o contexto de persistência e ler em outra transação;
4. comprovar `event_id`, `transaction_id`, `output_event_id`, campos conhecidos da entrada, valor/escala, moeda, limite/escala, resultado, `processed_at` já normalizado e reconstrução exata de `occurredAt` com fixture que contenha nanos além de micros, por exemplo `2026-09-30T12:34:56.123456789Z`;
5. manter `ddl-auto=validate`, sem H2, mocks ou rollback externo do teste.

Esse round-trip prova durabilidade básica depois de commit. Não conclui B02 nem prova deduplicação, equivalência, concorrência, rollback, outbox ou confirmação RabbitMQ. Ciclos posteriores cobrirão ausência, constraints por SQL direto, conflitos sem sobrescrita, falha/rollback e duas transações concorrentes antes de B02 ser marcado concluído.

O adapter recebe `ProcessamentoRegistrado`, valor imutável que representa o registro completo; não uma longa lista de parâmetros. `ResultadoProcessamento` continua sendo o snapshot puro da decisão e não foi transformado em entidade JPA.

### 9.14 Primeiro round-trip PostgreSQL do resultado — B02.3

- **Red:** após adicionar somente o teste e as seis dependências aprovadas, `testCompile` falhou com seis erros limitados à ausência de `ProcessamentoRegistrado`, `ProcessamentoRepository` e `ProcessamentoJpaRepository`. O Docker não foi alcançado nessa etapa.
- **Green de implementação:** foi criado um registro imutável completo na camada de aplicação, uma porta de repository, um adapter JPA e uma entidade separada. A migration V1 cria `processamentos` com identidades únicas, literais versionados, correlação, valores positivos/finitos e precisão temporal conforme a baseline. Não há H2, fallback, listener, endpoint ou outbox.
- **Prova desenhada:** o teste usa a migration de produção num PostgreSQL fixado por digest, grava e conclui uma transação, lê em outra e compara identidades, literais, escalas decimais, moeda, decisão, `processedAt` e `occurredAt` com nanos preservados por epoch second/nano.
- **Verificação local:** `test-compile` passou; 35 testes sem infraestrutura passaram, sem falhas ou skips. O teste focado chegou ao Testcontainers e terminou com `Could not find a valid Docker environment`, porque o pipe `dockerDesktopLinuxEngine` não existe nesta estação. Isso é bloqueio de ambiente, não green do round-trip; a suíte completa local não foi declarada aprovada.
- **CI e aceite:** o [Processing Service CI #34](https://github.com/Joaomagh/credpay/actions/runs/36802312464) executou o job `Maven verify` com sucesso no SHA `a6b2101`, comprovando Flyway, Hibernate `validate`, health e round-trip no PostgreSQL real. O SHA documental final também deve permanecer verde antes do merge.
- **Revisão:** a revisão sênior identificou que o slice JPA poderia carregar a configuração obrigatória de limites sem fixture. O teste recebeu apenas `credpay.processamento.limites.BRL=100.00`; a aplicação continua sem limite padrão ou fallback.
- **Limites:** este slice prova somente durabilidade básica depois do commit. Não prova colisões sem sobrescrita, rollback, concorrência, equivalência/replay, atomicidade com outbox ou mensageria.
- **Próximo:** comprovar colisões de `eventId`, `transactionId` e `outputEventId` e rollback após `flush`, preservando o registro original e sem ampliar para concorrência ou replay.

### 9.15 Integridade e rollback do resultado — B02.4

- **Tipo de ciclo:** caracterização de controles já entregues pela migration V1. Não houve red honesto nem mudança de produção; fabricar uma falha exigiria enfraquecer deliberadamente constraints já integradas.
- **Colisões:** três cenários gravam e commitam o original, tentam em outra transação um registro divergente que repete somente `eventId`, `transactionId` ou `outputEventId`, e exigem respectivamente `processamentos_pkey`, `uq_processamentos_transaction_id` ou `uq_processamentos_output_event_id` numa `DataIntegrityViolationException`.
- **Não sobrescrita:** depois de cada conflito, uma terceira transação relê o registro pelo `eventId` original e compara os 13 componentes de `ProcessamentoRegistrado`, incluindo escalas, instantes, status e identidades.
- **Rollback:** outro cenário insere, força `EntityManager.flush()`, marca a transação para rollback e exige `Optional.empty()` numa leitura posterior.
- **Verificação:** `test-compile` passou e 35 testes sem infraestrutura ficaram verdes localmente, sem falhas, erros ou skips. O Docker local não foi iniciado nem resetado. O [Processing Service CI #37](https://github.com/Joaomagh/credpay/actions/runs/36802986688) executou o `verify` completo com sucesso no SHA `e8db337`, incluindo os cinco cenários PostgreSQL.
- **Limites:** esses cenários provam controles de armazenamento, não replay reconhecido pela aplicação, concorrência, exatamente uma vez, listener ou outbox.
- **Próximo:** implementar idempotência sequencial na aplicação: primeira decisão persistida, replay equivalente devolvendo o snapshot original e conflitos explícitos sem sobrescrita.

### 9.16 Idempotência sequencial da aplicação — B02.5

- **Red:** o teste de aplicação foi escrito antes dos tipos de entrada, caso de uso e conflito; `testCompile` falhou pela ausência desses tipos. A consulta `existePorTransactionId` teve red separado, com apenas o método ausente depois de corrigida a tipagem do teste.
- **Green local:** `RegistrarProcessamentoService` consulta primeiro `eventId` e depois `transactionId`; somente uma entrada nova consulta a política, captura relógio e gera `outputEventId`. O método transacional registra a primeira decisão. A entrada tipada conserva IDs, instante com nanos, valor e moeda; a equivalência compara o valor com `BigDecimal.compareTo`, sem consultar limite ou resultado de uma nova política.
- **Conflitos:** mesmo `eventId` divergente e outro `eventId` para transação já concluída produzem `ConflitoProcessamentoException`; o teste parametrizado varia valor, moeda, instante ou transação/correlação e comprova que o registro original não é sobrescrito. A V1 mantém unicidade no banco.
- **Validação da entrada:** correlação divergente e valor zero tiveram red de execução (nenhuma exceção); as guardas mínimas foram implementadas e os cenários ficaram verdes.
- **Verificação:** nove testes do novo caso de uso e os 35 testes puros anteriores passaram localmente. O teste vertical executa duas chamadas separadas ao serviço, releitura após commit e confirma uma única linha em PostgreSQL. Docker Desktop local não oferece o pipe `dockerDesktopLinuxEngine`. O [Processing Service CI #40](https://github.com/Joaomagh/credpay/actions/runs/36904356924) executou `Maven verify` com sucesso no SHA `30fe88c`, incluindo o PostgreSQL real e o health completo.
- **Revisão:** o dev sênior identificou que um caso de uso `final` impediria o proxy Spring de aplicar `@Transactional` sem interface; a classe foi tornada extensível antes do CI. O teste de contexto com PostgreSQL é a barreira para essa configuração.
- **Limite:** a consulta seguida de inserção ainda tem uma janela de corrida. B02.5 comprova chamadas sequenciais, sem alegar idempotência concorrente, intenção de saída durável ou consumo RabbitMQ.
- **Próximo:** provar e resolver duas entregas concorrentes da mesma entrada no PostgreSQL, preservando uma decisão e uma identidade de saída.

### 9.17 Idempotência concorrente da aplicação — B02.6

- **Red:** o teste de integração abriu duas transações/conexões reais, segurou a primeira antes da decisão e exigiu observar a segunda aguardando um lock no PostgreSQL. No [Processing Service CI #43](https://github.com/Joaomagh/credpay/actions/runs/36905584307), os cinco cenários falharam pelo motivo esperado: a segunda não aguardava; os 52 testes anteriores passaram. A falha local do Testcontainers foi exclusivamente a indisponibilidade do Docker Desktop, não evidência red de comportamento.
- **Green:** `RegistrarProcessamentoService` adquire locks transacionais para `eventId` e `transactionId` antes de consultar ou decidir. O adapter deriva ambas as chaves de 64 bits no PostgreSQL, remove duplicatas e ordena as chaves efetivamente bloqueadas antes de chamar `pg_advisory_xact_lock`; commit ou rollback libera os locks. A transação usa `READ_COMMITTED` para a segunda chamada enxergar o resultado confirmado pela primeira. As constraints de unicidade continuam sendo a última barreira no banco.
- **Prova:** replay equivalente, inclusive valor decimal de escala diferente, retorna o snapshot original e um só `outputEventId`; valor divergente, mesmo evento para outra transação e outro evento para a mesma transação produzem conflito sem sobrescrita. Se a primeira decisão falha antes de gravar, a segunda pode decidir e persistir; erros técnicos não viram rejeição financeira. Os testes observam uma espera real em `pg_locks`, sem depender apenas de `sleep`.
- **Verificação:** 20 testes focados de aplicação passaram localmente; o [Processing Service CI #44](https://github.com/Joaomagh/credpay/actions/runs/36905901139) executou `Maven verify` com PostgreSQL real e 57 testes verdes. Na revisão, um teste de regressão revelou que ordenar UUIDs antes do hash não ordenava os recursos reais quando havia colisão; os dois cenários red falharam localmente e ficaram verdes após ordenar/deduplicar os valores `bigint`. O [Processing Service CI #46](https://github.com/Joaomagh/credpay/actions/runs/36909956773) passou no ajuste final com 59 testes, sem erros ou skips. Docker Desktop local continua indisponível.
- **Limites:** o caso de uso ainda não é chamado por listener; a saída ainda não tem contrato nem outbox. O lock serializa entradas que compartilham qualquer uma das identidades, mas não implica entrega exatamente uma vez nem coordena publicação RabbitMQ. Colisões de hash podem apenas serializar entradas não relacionadas; não autorizam replay incorreto, pois a equivalência é verificada sobre o registro persistido.
- **Próximo:** definir o contrato versionado mínimo de `TransacaoProcessada` v1 e a atomicidade de resultado + intenção de saída antes de implementar a outbox do processador.

### 9.18 Contrato da saída e atomicidade planejada — B03.1

- **Escopo da decisão:** `TransacaoProcessada` v1 segue o envelope e os campos mínimos da seção 6. O `processamento-service` será dono da exchange `credpay.processamento.v1` e publicará com a routing key `transacao.processada.v1`; o futuro `transacoes-service` será dono de sua fila, binding e política de DLQ. Nomes e configuração dessa fila serão refinados antes do consumo.
- **Unidade de trabalho:** para uma entrada nova, inserir `processamentos` e uma linha na outbox própria na mesma transação PostgreSQL. `outbox.event_id` será igual a `processamentos.output_event_id`, com unicidade e vínculo verificável; payload e `occurred_at` congelam a decisão registrada. Falha na segunda escrita ou no commit reverte ambas. Nenhum envio AMQP ocorre dentro da transação.
- **Replay:** entrada equivalente reutiliza resultado e intenção existentes, sem nova política, relógio, `eventId` ou linha de outbox. Entrada divergente preserva ambas as linhas e produz conflito. A publicação futura pode repetir o mesmo payload/`eventId` se ocorrer queda após o broker confirmar e antes de marcar a outbox: a garantia é pelo menos uma vez, não exatamente uma vez.
- **Registros preparatórios:** a V1 já contém resultados com `output_event_id`, mas sem outbox. A futura migration V2 deve criar a outbox e reconstruir uma intenção por resultado preexistente, reutilizando `output_event_id`, `processed_at`, `event_id` recebido, `transaction_id` e `status`; o teste deve iniciar de uma V1 povoada. O publicador e o listener continuarão desabilitados até a migração e o fluxo atômico serem validados, para não expor resultado sem intenção de saída. Em ambiente de demonstração, a publicação de histórico migrado será verificada antes de habilitar a saída.

| Prova exigida antes de ativar consumo/publicação | Resultado esperado |
|---|---|
| Migration V1 povoada para V2 | cada resultado anterior ganha exatamente uma intenção com o mesmo `output_event_id` e payload semanticamente correto |
| Primeira entrada nova | resultado e uma intenção ficam visíveis juntos após commit |
| Falha forçada ao inserir a intenção | resultado e intenção ausentes após rollback em nova transação |
| Replay equivalente após commit | mesmo resultado, mesmo payload e `event_id`, uma linha em cada tabela |
| Conflito concorrente | perdedora não altera resultado nem intenção vencedora |
| Publicação futura repetida | mesmo `eventId`/payload; marcação só depois de confirmação e ausência de retorno |

**Limite:** B03.1 é decisão documental, não migration, código, mensagem enviada ou consumidor. O próximo incremento implementa apenas a base persistente da outbox e seu backfill testado; a ligação transacional do caso de uso virá antes de qualquer listener.

### 9.19 Base persistente da saída — B03.2

- **Red de migration:** o teste iniciou uma V1 com resultado já confirmado, executou as migrations atuais e tentou ler `outbox_eventos`. No [CI #49](https://github.com/Joaomagh/credpay/actions/runs/36911012752), os 59 testes anteriores passaram e o novo falhou porque a tabela não existia.
- **Green da migration:** V2 cria `outbox_eventos` no banco próprio e reconstrói uma intenção por resultado V1, reutilizando `output_event_id`, `transaction_id`, `event_id` de entrada, `processed_at` e `resultado`. O payload JSONB segue `TransacaoProcessada` v1; `published_at` nasce nulo. `event_id` é PK e FK diferida para `processamentos.output_event_id`; `aggregate_id` é único. A FK é verificada no commit para permitir que o JPA adie o INSERT do resultado enquanto o JDBC grava a outbox na mesma transação. O [CI #50](https://github.com/Joaomagh/credpay/actions/runs/36911253236) comprovou o backfill em PostgreSQL real.
- **Red do adapter:** a primeira execução do teste de round-trip não chegou à asserção por falta da fixture de limite BRL no slice; o [CI #51](https://github.com/Joaomagh/credpay/actions/runs/36911579953) registrou essa falha de preparação. Corrigida a fixture, o [CI #52](https://github.com/Joaomagh/credpay/actions/runs/36911836846) iniciou o contexto e falhou porque a consulta da outbox voltou vazia.
- **Green do adapter:** `OutboxProcessamentoJdbcRepository` insere o payload JSONB e relê a intenção por `eventId`. Um teste confirma resultado e intenção na mesma transação e os relê em outra, sem `flush` artificial; o [CI #53](https://github.com/Joaomagh/credpay/actions/runs/36912080312) executou 61 testes verdes. A PK da outbox também recebeu teste de caracterização para duplicata sem sobrescrita; o [CI #54](https://github.com/Joaomagh/credpay/actions/runs/36912396698) passou com 62 testes, sem falhas, erros ou skips.
- **Limites:** o caso de uso ainda não escreve a outbox; o teste compõe as duas escritas manualmente para provar a infraestrutura. Não há publicador, confirmação RabbitMQ, listener ou ack. O backfill V1 comprova um resultado preexistente; cenários com múltiplos resultados e falhas de migração exigirão expansão se surgirem dúvidas antes de uma implantação real.
- **Próximo:** ligar a nova intenção à primeira decisão em `RegistrarProcessamentoService`, com rollback das duas escritas e replay sem nova linha, antes de habilitar consumo.

### 9.20 Resultado e intenção atômicos — B03.3

- **Red:** o teste vertical com PostgreSQL real exigiu uma intenção `TransacaoProcessada` para a primeira decisão e nenhuma segunda intenção no replay. Também injetou falha depois do INSERT da outbox para exigir rollback de resultado e intenção. No [CI #57](https://github.com/Joaomagh/credpay/actions/runs/36912931176), os 62 testes anteriores passaram; os dois cenários novos falharam porque o caso de uso não chamava a outbox.
- **Green:** `RegistrarProcessamentoService` escreve a intenção somente após construir e persistir o resultado novo, dentro da mesma transação `READ_COMMITTED`. O payload v1 reutiliza `outputEventId`, `processedAt`, `eventId` recebido e `transactionId`; contém só o estado final necessário. Replay equivalente retorna antes dessas escritas. Serialização JSON falha de modo explícito e causa rollback, sem produzir resultado financeiro alternativo.
- **Prova:** o teste relê resultado e outbox após commit, verifica o payload semântico e conta uma linha após replay. Uma outbox de teste delega o INSERT real e lança exceção em seguida; após rollback, leituras independentes não encontram nem resultado nem intenção. A FK diferida da V2 permite que o JPA conclua seu INSERT no commit sem `flush` de teste. O [CI #58](https://github.com/Joaomagh/credpay/actions/runs/36913236951) passou com 64 testes, zero falhas, erros ou skips; 20 testes unitários afetados passaram localmente.
- **Limites:** não há leitura de pendências, marcação, envio AMQP, confirms, listener nem ack. Persistir intenção não equivale a publicá-la. Docker Desktop local continua indisponível; a prova PostgreSQL veio do CI.
- **Próximo:** ler pendências em ordem e marcar publicação no banco próprio, sem conectar RabbitMQ ainda.

### 9.21 Operações da outbox de saída — B03.4

- **Red:** dois testes PostgreSQL novos criaram intenções reais e exigiram leitura por `(occurred_at, event_id)` com limite, excluindo publicadas; a marcação deveria guardar o primeiro instante mesmo quando repetida. No [CI #61](https://github.com/Joaomagh/credpay/actions/runs/36914017382), os 64 testes anteriores passaram e os dois novos falharam: lista vazia e `published_at` nulo.
- **Green:** `OutboxProcessamentoJdbcRepository` seleciona somente `published_at IS NULL`, ordena por instante e ID, aplica `LIMIT` e reutiliza o mapper do round-trip. `marcarPublicado` atualiza somente a linha ainda pendente; nova chamada ou ID ausente não altera o primeiro instante nem cria registro. O [CI #62](https://github.com/Joaomagh/credpay/actions/runs/36914275852) executou 66 testes verdes com PostgreSQL real, sem falhas, erros ou skips; 11 testes sem Docker passaram localmente.
- **Limite de segurança:** estas são operações de armazenamento, não evidência de publicação. Não existe chamador, AMQP, scheduler, claim/lease, retry ou coordenação entre réplicas. A futura marcação só poderá ocorrer após publisher confirm e ausência de mandatory return; marcar antes pode perder a mensagem. Nenhuma garantia de exatamente uma vez foi criada.
- **Próximo:** definir a baseline RabbitMQ mínima do processador, inclusive dependências concretas, exchange/routing e provas de confirmação, antes de implementar publicador.

### 9.22 Baseline RabbitMQ da saída — B03.5

**Status:** decisão documental para o `processamento-service`; nenhuma dependência ou configuração AMQP foi adicionada neste incremento. Reutiliza versões já comprovadas no `transacoes-service`, sem introduzir outro cliente ou broker.

| Item | Baseline aprovada para implementação futura | Por que é necessário |
|---|---|---|
| Cliente AMQP | `spring-boot-starter-amqp`, gerenciado por Spring Boot 3.5.16 (Spring AMQP 3.2.12) | conexão, declaração da exchange e publisher confirms/returns sem cliente paralelo |
| Teste de broker | `org.testcontainers:rabbitmq`, escopo test, versão gerenciada 1.21.4 | provar topologia e entrega/retorno em RabbitMQ real descartável |
| Imagem de teste | `rabbitmq:4.3.5-management-alpine@sha256:b3b8b7f95f5382a19f9ea33540e604f30aad081d37ad9aba72255135765373a1` | mesmo artefato fixado e já executado no CI do produtor |
| Configuração | `publisher-confirm-type=correlated`, `publisher-returns=true`, `template.mandatory=true` | distinguir recebimento pelo broker de roteamento efetivo |

O `processamento-service` será dono apenas da exchange direct durável `credpay.processamento.v1` e publicará pela routing key `transacao.processada.v1`. Não declarará fila, binding ou DLQ do `transacoes-service`; estes pertencem ao futuro consumidor. Testes da exchange usarão fila temporária exclusiva para observar entrega, sem torná-la contrato operacional.

Mensagem: JSON UTF-8 persistente, `contentType=application/json`, `messageId=eventId`, `type=TransacaoProcessada`, `correlationId=transactionId`; corpo idêntico ao payload congelado na outbox. A intenção só receberá `published_at` após `ack` correlacionado e ausência de mandatory return. `nack`, mensagem sem rota, exceção de conexão, interrupção ou timeout de 5 segundos mantêm a linha pendente. Interrupção preserva a flag da thread. O publicador não abrirá transação distribuída entre PostgreSQL e RabbitMQ.

| Prova incremental antes de habilitar publicação | Resultado esperado |
|---|---|
| Exchange declarada com broker real | direct, durável, não auto-delete; fila de teste recebe pela routing key v1 |
| Publicação confirmada e roteada | propriedades e payload preservados; marcar somente após `ack` sem return |
| Sem rota ou `nack` | mesmo `eventId` e payload permanecem pendentes |
| Timeout, conexão indisponível ou interrupção | falha observável; pendência não é apagada nem marcada |
| Queda após confirmação antes da marcação | nova tentativa usa a mesma identidade; entrega pelo menos uma vez, nunca promessa de exatamente uma vez |

Sem `spring-boot-testcontainers`, Awaitility adicional, cliente RabbitMQ direto, scheduler, claim/lease ou múltiplas réplicas publicadoras nesta baseline. O próximo incremento cobre somente dependências e topologia com teste real; envio e marcação conectados virão depois. Segue-se a mesma distinção entre confirms e consumer acks documentada na seção 9.2.

### 9.23 Topologia RabbitMQ da saída — B03.6

- **Red:** `spring-boot-starter-amqp` e `org.testcontainers:rabbitmq` foram adicionados nas versões já aprovadas; o teste com imagem por digest compilou, iniciou RabbitMQ real e falhou porque não havia bean `DirectExchange`. No [CI #65](https://github.com/Joaomagh/credpay/actions/runs/36915240876), os 66 testes anteriores passaram.
- **Green da topologia:** `RabbitMqSaidaConfiguration` declara somente `credpay.processamento.v1` como exchange direct durável, não auto-delete, e fixa a routing key `transacao.processada.v1`. O teste liga uma fila exclusiva descartável, envia uma mensagem persistente e comprova roteamento e corpo; não introduz fila operacional do consumidor.
- **Regressão descoberta:** com o starter AMQP, o health HTTP anterior retornou 503 ao tentar conectar a um broker que ainda não é dependência operacional. O [CI #66](https://github.com/Joaomagh/credpay/actions/runs/36915529611) mostrou topologia verde e somente esse health vermelho. `management.health.rabbit.enabled=false` preserva temporariamente o health baseado no PostgreSQL. Essa desativação deve ser removida quando a publicação for ligada ao fluxo operacional; não é alegação de que a indisponibilidade do broker será invisível em produção.
- **Verificação:** o [CI #67](https://github.com/Joaomagh/credpay/actions/runs/36915844357) executou 67 testes, zero falhas, erros ou skips, incluindo topologia e health HTTP. `test-compile` passou localmente; Docker Desktop continua indisponível.
- **Limites:** sem publicador, consumo, scheduler, queue/DLQ de destino, confirms aplicados à outbox ou marcação após ack. A configuração de `publisher-confirm-type`, returns e mandatory será ativada junto do primeiro publicador.
- **Próximo:** implementar e testar a publicação isolada de uma intenção, com confirm e return, sem ainda consumir pendências em lote.

### 9.24 Publicador isolado da saída — B03.7

- **Red do envio:** com a porta e o teste RabbitMQ real, o [CI #70](https://github.com/Joaomagh/credpay/actions/runs/36916566264) executou 68 testes: os 67 anteriores passaram e o novo falhou porque o bean do publicador não existia. A tentativa local parou antes do cenário porque o Docker Desktop segue indisponível; não foi contada como red de comportamento.
- **Primeiro green:** `RabbitMqPublicadorSaida` envia o payload congelado da outbox como JSON UTF-8 persistente, com `messageId=eventId`, `type=TransacaoProcessada` e `correlationId=aggregateId`. Uma `CorrelationData` própria aguarda até cinco segundos pelo confirm. O [CI #71](https://github.com/Joaomagh/credpay/actions/runs/36916845797) passou com broker real.
- **Red sem rota:** um segundo teste publicou na exchange sem binding. O [CI #72](https://github.com/Joaomagh/credpay/actions/runs/36917064130) falhou porque o broker confirmou a exchange, mas o método retornou sucesso apesar de nenhuma fila receber a mensagem.
- **Green final:** `publisher-returns=true` e `template.mandatory=true` fazem o broker devolver mensagens sem rota; sucesso exige `ack` correlacionado **e** ausência de return. O [CI #73](https://github.com/Joaomagh/credpay/actions/runs/37052099553) executou 69 testes, sem falhas, erros ou skips. `test-compile` e `git diff --check` passaram localmente.
- **Limites:** o adapter é isolado; nenhum caso de uso lê a outbox ou marca `published_at`, não há scheduler nem consumidor. `management.health.rabbit.enabled=false` permanece temporário e deve ser revisto ao conectar a publicação ao fluxo operacional. `nack`, timeout, conexão interrompida e queda entre confirm e marcação ainda pedem prova vertical; o retorno falso por falta de rota não apaga uma intenção porque ainda não há chamador.
- **Próximo:** ligar uma pendência ao publicador e marcar somente após confirmação sem retorno, com testes PostgreSQL/RabbitMQ reais e sem scheduler.

### 9.25 Ligação de uma pendência da outbox — B03.8

- **Red:** o teste vertical registrou resultado e intenção em PostgreSQL real, declarou uma fila de teste no RabbitMQ e exigiu publicação seguida de `published_at`. No [CI #76](https://github.com/Joaomagh/credpay/actions/runs/37052763137), 69 testes anteriores passaram e o novo falhou pela ausência do caso de uso de publicação.
- **Green:** `PublicarOutboxProcessamentoService.publicarProximo` lê apenas a primeira pendência, envia pelo publicador isolado e marca com `Clock` somente após retorno verdadeiro (`ack` sem mandatory return). Ausência de pendência ou retorno falso não marca. Não há `@Transactional` abrangendo banco e broker, nem scheduler. O [CI #79](https://github.com/Joaomagh/credpay/actions/runs/37053459325) passou com 70 testes, incluindo payload/identidade recebidos, instante marcado e ausência de segundo envio.
- **Falhas de fixture:** no [CI #77](https://github.com/Joaomagh/credpay/actions/runs/37053025738), a fila exclusiva de teste desapareceu antes da segunda leitura usada para verificar ausência de duplicata. A tentativa de fila transitória não exclusiva foi recusada pelo RabbitMQ 4.3 no [CI #78](https://github.com/Joaomagh/credpay/actions/runs/37053250477). Fila de teste durável com nome único, removida no `finally`, resolveu a preparação; não existe fila operacional nova.
- **Caracterização adicional:** sem binding, publicar retorna falso e conserva a única intenção sem `published_at`; ao criar a rota, nova chamada envia o mesmo `eventId` e payload e marca. O [CI #80](https://github.com/Joaomagh/credpay/actions/runs/37053660495) executou 71 testes verdes. Esse cenário foi acrescentado após o green do caso de uso, portanto não é apresentado como red de TDD independente.
- **Limites:** falta simular a queda entre confirm e marcação, que pode gerar duplicata legítima; também faltam scheduler, listener, política de múltiplas réplicas e health do broker quando o fluxo for ativado. O método existe, mas só é chamado por testes; o RabbitMQ ainda não é dependência operacional do processo em repouso.
- **Próximo:** forçar a falha entre confirmação e marcação e provar reenvio da mesma intenção, sem habilitar execução automática.

### 9.26 Recuperação entre confirmação e marcação — B03.9

- **Prova:** um wrapper de teste para a porta da outbox lança exceção controlada imediatamente antes de `marcarPublicado`, depois de o publicador obter confirmação RabbitMQ. O broker entrega a primeira mensagem, mas `published_at` continua nulo em PostgreSQL. Desarmada a falha, uma segunda chamada publica a mesma linha, com o mesmo `eventId` e payload, e registra o instante. A fila de teste é durável, única e removida no `finally`.
- **Tipo de teste:** caracterização/regressão de uma propriedade já entregue pelo desenho de B03.8; não houve red honesto nem alteração de produção. Fabricar red exigiria enfraquecer a condição de marcação já integrada. O [CI #83](https://github.com/Joaomagh/credpay/actions/runs/37054296624) executou 72 testes, zero falhas, erros ou skips, com PostgreSQL e RabbitMQ reais; `test-compile` e `git diff --check` passaram localmente.
- **Consequência:** a entrega é pelo menos uma vez; a duplicata é legítima após falha nessa janela. O consumidor futuro deverá deduplicar por `eventId`. O teste não prova recuperação automática, pois ainda não há scheduler, nem segurança com múltiplas réplicas.
- **Próximo:** ativar um scheduler opt-in para uma única réplica e incluir RabbitMQ no health quando essa publicação estiver habilitada.

### 9.27 Publicação automática opt-in da saída — B03.10

- **Red do scheduler:** `OutboxSchedulingConfigurationTest` exigiu bean somente com `credpay.outbox.publisher.enabled=true` e delegação de um disparo ao caso de uso. O teste focado local compilou e falhou apenas pela ausência do bean; o cenário desabilitado passou.
- **Green do scheduler:** configuração condicional com `@EnableScheduling`; intervalo e atraso inicial configuráveis, padrão `PT1S`. Cada disparo tenta uma pendência. O teste focado passou com dois cenários e depois acrescentou uma caracterização de disparo automático, chegando a três cenários verdes localmente e no [CI #89](https://github.com/Joaomagh/credpay/actions/runs/37055939067). Não há lote, eleição, claim ou suporte a múltiplas réplicas publicadoras.
- **Health:** com o starter AMQP e publicação desligada, o indicador RabbitMQ permanece desabilitado para preservar o health baseado no banco. Quando `CREDPAY_OUTBOX_PUBLISHER_ENABLED=true`, `management.health.rabbit.enabled` acompanha a mesma opção. O primeiro teste HTTP de `/actuator/health/rabbit` obteve 404 nos [CI #86](https://github.com/Joaomagh/credpay/actions/runs/37055059555) e [#87](https://github.com/Joaomagh/credpay/actions/runs/37055361810), mesmo após ligar o indicador: subcaminho HTTP não era evidência adequada sob a visibilidade padrão de componentes. A verificação corrigida injeta `RabbitHealthIndicator` e exige `UP` com broker real; [CI #88](https://github.com/Joaomagh/credpay/actions/runs/37055674513) e [#89](https://github.com/Joaomagh/credpay/actions/runs/37055939067) verdes.
- **Operação:** por padrão `CREDPAY_OUTBOX_PUBLISHER_ENABLED=false`; `CREDPAY_OUTBOX_PUBLISHER_INTERVAL` aceita duração como `PT1S`. Ativar somente em uma réplica e com RabbitMQ configurado. Na ausência de binding do futuro consumidor, mandatory return conserva as intenções pendentes. Não existe consumo nem conclusão ponta a ponta.
- **Próximo:** definir o contrato seguro do consumidor `TransacaoCriada` v1, incluindo fila, validação, ack após commit, retry limitado e DLQ, antes de criar listener.

### 9.28 Contrato de consumo seguro de `TransacaoCriada` — B04.1

**Estado:** decisão documental; nenhuma fila, binding, política de broker ou listener foi implementado neste incremento. O caso de uso de registro e a outbox de saída já são duráveis, mas isso ainda não autoriza afirmar que o fluxo de entrada está ativo.

| Fronteira | Contrato aprovado para a v1 |
|---|---|
| Origem | consumir somente a fila `credpay.processamento.transacao-criada.v1`, pertencente ao `processamento-service`, ligada à exchange do produtor `credpay.transacoes.v1` pela routing key `transacao.criada.v1` |
| Topologia | fila de entrada e DLQ quorum, duráveis, não exclusivas e não auto-delete; DLX direct `credpay.processamento.dlx.v1` com routing key `transacao.criada.dlq.v1`; o produtor não declara recursos do consumidor |
| Paralelismo inicial | um consumidor na v1, `prefetch=10`; a serialização por identidades no PostgreSQL continua sendo a defesa para reentregas/concorrência |
| Ack | `AcknowledgeMode.AUTO` do container Spring, que confirma a mensagem após o listener retornar com o commit do caso de uso concluído; nunca `autoAck`/no-ack do protocolo RabbitMQ |
| Transação | `RegistrarProcessamentoService` confirma resultado e intenção de saída na mesma transação PostgreSQL; não há transação distribuída com RabbitMQ |
| Reentrega | o mesmo `eventId` e conteúdo equivalente reutilizam resultado, política congelada e `outputEventId`, sem nova linha na outbox; divergência é conflito permanente |
| Retry | erro operacional transitório recebe no máximo três tentativas totais, incluindo a primeira, com esperas de 1 e 2 segundos; após esgotar, rejeitar sem requeue para DLQ; erro permanente vai direto à DLQ |
| Ativação | listener permanece desligado até topologia, validação, ack pós-commit, classificação de erros e DLQ passarem em RabbitMQ/PostgreSQL reais |

O adaptador de entrada validará **antes de decidir**: JSON objeto legível; `eventId` e `data.transactionId` como UUID; `eventType=TransacaoCriada`, `eventVersion=1`, `data.status=PENDENTE`; `occurredAt` como `Instant`; `data.amount` como texto decimal positivo sem conversão binária; `data.currency` como código ISO 4217; `correlationId=data.transactionId`; propriedades AMQP `messageId=eventId`, `type=TransacaoCriada` e `correlationId=data.transactionId`. Campos JSON adicionais compatíveis podem ser ignorados; ausência, tipo incorreto, versão desconhecida ou inconsistência de identidade são erros permanentes. O payload cru não será escrito em log. A política de moeda ausente no processador é erro operacional, nunca decisão financeira `REJEITADA`.

| Resultado do listener | Tratamento exigido |
|---|---|
| entrada válida nova | commit de resultado e intenção, então retorno normal e ack pelo container |
| reentrega equivalente | reler snapshot original; retorno normal e ack, sem nova decisão ou evento |
| JSON/contrato inválido, versão incompatível ou conflito de identidade | não decidir nem sobrescrever; rejeitar sem requeue e encaminhar à DLQ, com diagnóstico seguro |
| banco indisponível, timeout de infraestrutura ou ausência de política configurada para a moeda | não converter em estado financeiro; retry limitado e, se persistir, DLQ com motivo observável |
| queda depois do commit e antes do ack | reentrega idempotente encontra o registro durável; ack somente depois da nova execução terminar |

O mecanismo de retry do listener deve classificar falhas permanentes sem tentativas inúteis e impedir requeue infinito. A escolha/versão de uma eventual dependência Spring Retry será verificada e justificada no incremento que implementar esse mecanismo; **nenhuma dependência é adicionada agora**. Falha de conexão do container com o broker é recuperação de infraestrutura, não uma tentativa de processamento de uma mensagem. O teste verificará número de entregas/tentativas e destino final, sem depender apenas de mocks.

Para dead-lettering confiável, a fila quorum de origem não deve ser confundida com garantia automática: no RabbitMQ 4.3 o padrão é `at-most-once`. A v1 **almeja** `at-least-once` entre fila de entrada e DLQ por política do broker escopada à fila de origem, com `dead-letter-strategy=at-least-once`, `overflow=reject-publish`, `dead-letter-exchange` e routing key configurados, além da feature flag necessária. Antes de ligar o listener, teste real deve provar configuração efetiva, roteamento à DLQ, retenção na origem quando o destino não confirma e recuperação após restaurar o destino. Limite finito de comprimento/capacidade será escolhido e testado no incremento de topologia; até lá não há alegação de proteção contra crescimento ilimitado. Se o mecanismo não puder ser comprovado no ambiente local, registrar a limitação e não chamar a DLQ de at-least-once. Mesmo com essa estratégia, duplicatas na DLQ são possíveis e um nó único não prova alta disponibilidade. Referência: [RabbitMQ Quorum Queues](https://www.rabbitmq.com/docs/quorum-queues).

**Critérios de prova incremental:** (1) declarar topologia e política efetiva sem listener; (2) validar entrada correta e negativa sem decisão; (3) confirmar ack somente após commit e reentrega equivalente após queda; (4) demonstrar retry limitado, erro permanente direto à DLQ e falha do destino de dead-lettering; (5) manter `eventId` e intenção de saída únicos. Cada etapa terá seu próprio red/green quando introduzir comportamento, sem ativação antecipada do consumidor.

**Próximo:** implementar e testar somente a topologia/política de entrada e DLQ em RabbitMQ real, ainda sem listener.

### 9.29 Topologia de entrada e DLQ opt-in — B04.2

O `processamento-service` declara, somente com `credpay.processamento.consumer.topology.enabled=true`, a fila quorum durável `credpay.processamento.transacao-criada.v1`, seu binding com `credpay.transacoes.v1`/`transacao.criada.v1`, a DLX direct durável `credpay.processamento.dlx.v1` e a fila quorum durável `credpay.processamento.transacao-criada.dlq.v1` ligada por `transacao.criada.dlq.v1`. A exchange do produtor pertence ao `transacoes-service`: o teste a declara como fixture, não a configuração de produção do consumidor. O padrão é desligado; não há listener, ack, retry de processamento ou fluxo ponta a ponta.

A política RabbitMQ, escopada à fila quorum de entrada, define `dead-letter-strategy=at-least-once`, `overflow=reject-publish`, `max-length=10000`, DLX e routing key. A DLQ de teste recebe política própria `max-length=1` e `overflow=reject-publish` para simular destino cheio. As políticas são aplicadas no container do teste, **não** são provisionadas pela aplicação; implantação futura deverá instalá-las e verificar sua definição efetiva e a feature flag `stream_queue` antes de habilitar o consumidor. `max-length=10000` limita mensagens, não bytes nem tempo de retenção; a DLQ operacional ainda precisa de política de capacidade e procedimento de inspeção/replay.

**Evidência:** [CI #92](https://github.com/Joaomagh/credpay/actions/runs/37057606496) vermelho pela ausência da fila; [CI #106](https://github.com/Joaomagh/credpay/actions/runs/37062544845) verde com 79 testes, zero falhas/erros/skips. No RabbitMQ 4.3.5 real, os testes confirmaram declaração, política efetiva, roteamento pela exchange do produtor e entrega do mesmo payload à DLQ após o teste ocupar e liberar sua única vaga. Isso caracteriza o comportamento observado, mas não prova por si só que o broker tentou publicar enquanto a DLQ estava cheia. `test-compile` e 26 testes sem Docker passaram localmente; o Docker Desktop local não estava disponível. Houve correção de fixture para não reutilizar o contexto de outro teste. Os contadores imediatos de `rabbitmqctl list_queues` divergiram da observação por AMQP, por isso não foram usados como prova de retenção.

**Limite de prova:** a retenção durante a recusa efetiva da DLQ e a recuperação após remover/restaurar seu binding não ficaram demonstradas nos experimentos iniciais; não são alegadas como garantias deste incremento. Também não há prova de alta disponibilidade com broker de nó único. Antes de ativar listener, validar esses cenários e a política operacional; falha nessa verificação deve manter o consumo desativado. Esta etapa não introduz dependência nova.

No [CI #109](https://github.com/Joaomagh/credpay/actions/runs/37064110328), o teste leu a contagem da DLQ imediatamente após publicar o ocupante e encontrou `0`: uma corrida da fixture, não uma falha comprovada da topologia. A espera limitada pela condição observável corrigiu a fixture; o [CI #110](https://github.com/Joaomagh/credpay/actions/runs/37064493609) voltou a passar sem reduzir a asserção.

### 9.30 Validação isolada de `TransacaoCriada` v1 — B04.3

`TransacaoCriadaMessageParser` transforma uma `Message` AMQP em `TransacaoCriadaRecebida` sem acessar banco nem tomar decisão financeira. Exige objeto JSON legível, tipo `TransacaoCriada`, versão inteira `1`, UUIDs canônicos, `occurredAt` como instante, `data` objeto, `amount` textual interpretado por `BigDecimal`, moeda ISO 4217 e `status=PENDENTE`. O domínio rejeita valor não positivo e correlação JSON divergente da transação. O parser exige `messageId=eventId`, `type=TransacaoCriada` e `correlationId=data.transactionId` nos headers AMQP; campos JSON adicionais compatíveis são aceitos. Erros de parsing retornam `IllegalArgumentException` com nome do campo, sem incluir o valor recebido ou registrar o payload. A classe não é listener nem bean ativo.

**TDD:** red inicial por ausência do parser; novo red com duas coerções indevidas do Jackson (`eventVersion` textual e `amount` numérico), corrigidas com checagem de tipos; red de `data` ausente e UUID inválido que aparecia na mensagem de erro, corrigidos por validação/sanitização; red de UUID abreviado aceito pelo JDK, corrigido pela exigência da forma canônica. Teste focado verde com 20 cenários; 45 testes sem Docker verdes localmente; [CI #110](https://github.com/Joaomagh/credpay/actions/runs/37064493609) verde com 99 testes, zero falhas, erros ou skips. O warning Mockito/Byte Buddy conhecido permanece.

**Limites:** sem listener, ack, classificação de falhas, retry, DLQ operacional, limite de tamanho do payload ou prova de JSON com chaves duplicadas. Esses itens devem ser avaliados antes de ativar a entrada; nenhum contrato de pagamento real é inferido desta validação isolada. Nenhuma dependência foi adicionada.

**Próximo:** B04.4, provar retenção e recuperação do dead-lettering quando o destino recusa ou perde a rota, sem habilitar listener.

### 9.31 Retenção e recuperação da rota de dead-lettering — B04.4

Com política efetiva `at-least-once` na fila quorum de origem, o teste remove o binding DLX→DLQ, publica e rejeita uma mensagem sem requeue. Com a rota ainda ausente, verifica que a DLQ não recebeu o payload e que `rabbitmqctl list_queues name messages` mantém uma mensagem na origem. Após restaurar o binding, recebe o **mesmo payload** na DLQ. Isso exercita uma falha real de roteamento, sem listener da aplicação nem alteração do código de produção.

**Evidência:** [CI #113](https://github.com/Joaomagh/credpay/actions/runs/37065126334) e [CI #114](https://github.com/Joaomagh/credpay/actions/runs/37065508507) falharam porque a espera de 30 segundos não cobria a nova tentativa interna; o diagnóstico de #114 confirmou política efetiva e `messages=1` na origem. O [CI #115](https://github.com/Joaomagh/credpay/actions/runs/37066089787) passou com 100 testes, zero falhas/erros/skips, após ampliar a espera máxima para 210 segundos. A classe de topologia levou 190 segundos nessa execução. O [material oficial do RabbitMQ](https://www.rabbitmq.com/blog/2022/03/29/at-least-once-dead-lettering) descreve retry periódico com intervalo padrão de três minutos; o tempo observado no CI é compatível, mas não constitui SLA.

**Limites:** a prova cobre rota ausente/restaurada em broker de nó único, não recusa efetiva por DLQ cheia, falha de nó ou alta disponibilidade. A política foi aplicada apenas pela fixture Testcontainers; provisionamento e verificação operacionais continuam pendentes. O listener permanece desligado. O tempo de recuperação precisa ser considerado na futura operação/monitoramento da DLQ. Nenhuma dependência nova entrou.

No [CI #129](https://github.com/Joaomagh/credpay/actions/runs/37073249056), uma leitura única de `rabbitmqctl list_queues` ainda mostrou `messages=0` após a rejeição, antes de a estatística de retenção aparecer. A fixture agora aguarda até 15 segundos por `messages=1` com a rota ausente; não libera a rota se isso não for observado. O [CI #130](https://github.com/Joaomagh/credpay/actions/runs/37073573236) voltou a passar com 103 testes. A prova de retenção foi mantida, não removida.

**Próximo:** B04.5, provar o caminho válido do listener opt-in e ack somente após commit em RabbitMQ e PostgreSQL reais, sem habilitação por padrão.

### 9.32 Listener opt-in com ack após commit no caminho válido — B04.5

`TransacaoCriadaListener` só é criado quando `credpay.processamento.consumer.topology.enabled=true` **e** `credpay.processamento.consumer.listener.enabled=true`. Recebe uma mensagem da fila própria, usa o parser de B04.3 e chama `RegistrarProcessamentoService.executar`. Há um consumidor, `prefetch=10` e `AcknowledgeMode.AUTO`: o container confirma a entrega após o retorno do método, que ocorre depois do commit da transação do serviço. Os dois flags ficam ausentes/desligados na configuração padrão. Não há handler de erro, retry ou ativação operacional neste incremento.

**TDD e evidência:** [CI #118](https://github.com/Joaomagh/credpay/actions/runs/37067608989) falhou por vazamento da fixture para outro contexto e não conta como red de comportamento. Após isolá-la, [CI #119](https://github.com/Joaomagh/credpay/actions/runs/37067850746) foi o red válido: o contexto subiu e a pausa antes do commit nunca foi alcançada, pois não existia listener. No primeiro green, [CI #120](https://github.com/Joaomagh/credpay/actions/runs/37068431322) chegou à pausa, mas a leitura imediata da estatística de entregas sem ack ainda mostrava zero. Uma espera limitada preservou a asserção; [CI #121](https://github.com/Joaomagh/credpay/actions/runs/37069062896) passou com 101 testes, zero falhas/erros/skips. Durante a pausa após inserir a outbox, outra conexão não via resultado nem intenção e o broker mostrava uma entrega sem ack. Após liberar a transação, ambos ficaram duráveis e a fila voltou a zero. `test-compile` e `git diff --check` passaram localmente; Docker Desktop local indisponível.

**Limites:** a prova é do caminho válido em PostgreSQL/RabbitMQ de teste. Não prova replay pelo listener, crash entre commit e ack, erro permanente para DLQ, retry finito ou política de broker provisionada fora da fixture. O listener não deve ser habilitado em execução normal antes dessas proteções; sem tratamento, exceções do listener podem causar reentrega ilimitada. Nenhuma dependência foi adicionada.

**Próximo:** B04.6, provar replay equivalente do mesmo evento pelo listener sem duplicar resultado nem intenção de saída.

### 9.33 Replay equivalente pelo listener — B04.6

O teste de integração envia duas vezes o mesmo `TransacaoCriada` à exchange do produtor com a fila de entrada ligada. Um observador de teste confirma a segunda busca pelo `eventId` no caso de uso e a pausa antes do retorno deixa a segunda entrega sem ack. Com PostgreSQL real, há uma única linha em `processamentos`, uma única intenção na outbox e o mesmo `outputEventId` da primeira decisão. Após liberar o retorno, a fila volta a zero. Não há mudança de código de produção.

**Evidência:** o teste nasceu verde porque a idempotência já estava implementada no caso de uso; é caracterização do caminho RabbitMQ → listener → aplicação, não um ciclo red/green fabricado. O [CI #124](https://github.com/Joaomagh/credpay/actions/runs/37070642793) executou 102 testes, zero falhas/erros/skips, em PostgreSQL e RabbitMQ reais. `test-compile` e `git diff --check` passaram localmente; Docker Desktop local continua indisponível.

**Limites:** duas publicações equivalentes não simulam uma queda entre commit e ack, nem provam retries transitórios ou tratamento de payload inválido. A política do broker e o listener operacional seguem pendentes. Nenhuma dependência foi adicionada.

**Próximo:** B04.7, rejeitar mensagem inválida diretamente para DLQ com motivo verificável, sem nova decisão e sem requeue inútil.

### 9.34 JSON inválido rejeitado diretamente para DLQ — B04.7

O listener captura apenas `IllegalArgumentException` do parser de entrada e lança `AmqpRejectAndDontRequeueException` com mensagem de campo/contrato, sem incluir corpo ou valores recebidos. O container rejeita a entrega sem requeue; a política `at-least-once` da fila quorum encaminha para a DLQ. Exceções do caso de uso ou do banco não são capturadas neste incremento.

**TDD e evidência:** o teste novo fixa uma política efetiva no RabbitMQ descartável, publica JSON malformado, exige `x-first-death-reason=rejected` na DLQ e ausência de novas linhas de resultado/outbox. O [CI #127](https://github.com/Joaomagh/credpay/actions/runs/37071897057) falhou antes da correção, mas o requeue repetido produziu cerca de 86 MB de logs e impediu recuperar a linha final da asserção pelo conector; isso é uma limitação da evidência red, não um green omitido. O [CI #128](https://github.com/Joaomagh/credpay/actions/runs/37072605070) passou e mostrou uma rejeição com diagnóstico `TransacaoCriada invalida: JSON inválido`. Após a correção da fixture de retenção não relacionada, o [CI #130](https://github.com/Joaomagh/credpay/actions/runs/37073573236) confirmou 103 testes, zero falhas/erros/skips. `test-compile` e `git diff --check` passaram localmente; Docker Desktop local indisponível. O teste não aceita `delivery_limit` como substituto de rejeição direta.

**Limites:** só erros emitidos pelo parser são classificados como permanentes. Conflito de identidade do caso de uso, indisponibilidade de banco e falhas sem classificação continuam sem retry seguro; por isso o listener segue desligado por padrão. Não há política operacional provisionada fora da fixture nem prova de payload sensível em todos os caminhos de log. Nenhuma dependência foi adicionada.

**Próximo:** B04.8, classificar conflito de identidade como permanente e provar DLQ sem sobrescrever o resultado original, com teste red limitado para evitar explosão de logs.

### 9.35 Conflito de identidade rejeitado sem requeue — B04.8

O listener captura somente `ConflitoProcessamentoException` da chamada transacional e a converte em `AmqpRejectAndDontRequeueException` com mensagem fixa `TransacaoCriada com conflito de identidade`, sem anexar causa ou mensagem interna. A falha permanente não muda o resultado financeiro original. Falhas operacionais não são capturadas por essa classificação e continuam pendentes de retry seguro; o listener permanece opt-in.

**TDD local:** `mvnw.cmd -Dtest=TransacaoCriadaListenerTest test` executou um teste com uma falha esperada: recebeu `ConflitoProcessamentoException` em vez da rejeição sem requeue. Após implementação mínima, o comando focado com `TransacaoCriadaListenerTest,TransacaoCriadaMessageParserTest,RegistrarProcessamentoServiceTest` passou com 31 testes, zero falhas/erros/skips. O segundo teste do listener é regressão de caracterização: indisponibilidade de banco preserva a exceção operacional, sem red artificial. Houve um erro de compilação acidental na asserção de `Map<?, ?>` do header e um comando PowerShell com lista não delimitada; ambos corrigidos, não contados como red. Warning Mockito/Byte Buddy permanece.

**Integração comprovada:** o [CI #133](https://github.com/Joaomagh/credpay/actions/runs/37095277698) executou 106 testes, zero falhas/erros/skips, em 4 min 35 s. O cenário publica entrada válida e espera resultado/outbox e fila vazia; publica as mesmas identidades com valor divergente válido; exige segunda mensagem na DLQ com corpo/messageId preservados, origem correta e motivo `rejected`. Compara todas as colunas de resultado/outbox antes/depois e exige uma única linha de cada agregado. `x-death.count=1` mede dead-letterings, não tentativas do listener; não é prova isolada contra requeue. Política efetiva configurada na fixture, sem depender da ordem dos testes. Docker Desktop local continua sem engine disponível; `verify` local limitado às classes sem infraestrutura passou com 71 testes e JAR gerado, não substituindo o CI completo.

**Revisão:** outro agente fez revisão somente leitura, sem achado bloqueante; destacou a semântica limitada de `x-death.count`. Nenhuma dependência, POM, endpoint ou contrato de evento alterado. Retry transitório, crash entre commit/ack e política operacional permanecem fora deste slice.

**Próximo:** B04.9, provar retry operacional com no máximo três tentativas totais e intervalos de 1 e 2 segundos, recuperação ou DLQ ao esgotar, sem repetir erros permanentes. `dependency:tree` offline confirmou Spring Retry 2.0.13 já transitivo de Spring AMQP 3.2.12; não há necessidade identificada de dependência nova.

### 9.36 Retry limitado no consumidor opt-in — B04.9

**Baseline:** Spring Retry 2.0.13 já transitivo de Spring AMQP 3.2.12, confirmado por `dependency:tree` offline. A factory nomeada usa primeiro `SimpleRabbitListenerContainerFactoryConfigurer` do Boot e depois adiciona advice stateless; preserva prefetch e configuração do container. Factory/interceptor só existem com ambas as flags de topologia/listener habilitadas. Nenhuma dependência ou POM novo.

`SimpleRetryPolicy` limita a três tentativas totais e percorre causas para não repetir `AmqpRejectAndDontRequeueException`. Todas as outras exceções, inclusive desconhecidas ou ausência de política por moeda, são retryáveis até esse limite; não é uma allowlist que prove que toda falha é transitória. `ExponentialBackOffPolicy` configura intervalo inicial de 1000 ms, multiplicador 2 e máximo de 2000 ms. O advice envolve o listener; cada chamada ao serviço abre sua própria transação, sem transação externa que englobe todas as tentativas.

O recoverer preserva a rejeição permanente segura encontrada na cadeia; no esgotamento lança rejeição sem requeue, mensagem fixa `TransacaoCriada com falha operacional apos 3 tentativas`, sem causa nem logging do `Message`. Isso não converte falha operacional em resultado financeiro `REJEITADA`/`FALHOU`, nem garante sanitização de todos os logs da infraestrutura.

**TDD:** antes da implementação, quatro testes executaram com três falhas esperadas: não recuperou após falha inicial, não rejeitou seguramente ao esgotar e não desembrulhou a rejeição permanente. O cenário default-off já passava e é caracterização. Após a implementação, a fixture com um único argumento falhou no recoverer AMQP; foi corrigida para a assinatura canal/mensagem do container, sem alterar a produção para acomodá-la. Quatro testes verdes e `verify` sem classes de infraestrutura com 75 testes/JAR. A duração observada de pelo menos três segundos prova espera total mínima; os intervalos individuais são configuração inspecionada, não medidos separadamente. Mockito/Byte Buddy continua com warning conhecido.

**Integração comprovada:** o [CI #136](https://github.com/Joaomagh/credpay/actions/runs/37096399603) executou 112 testes, zero falhas/erros/skips, em 4 min 57 s; os seis cenários do listener passaram. Decorator da outbox faz INSERT real e lança falha controlada após ele. Na recuperação, pausa a segunda tentativa antes do INSERT, lê resultado/outbox por outra conexão e exige ausência; depois libera, exige exatamente duas chamadas e um único commit. No esgotamento, exige três chamadas, nenhuma linha das novas identidades e mensagem original na DLQ com `rejected`. São falhas controladas na aplicação com banco real, não queda real de PostgreSQL. Docker local indisponível; não há green local de integração alegado. A busca limitada de formatos comuns de segredo/payload bruto no log não encontrou candidatos; o diagnóstico observado no esgotamento foi fixo e sem causa interna.

**Revisão:** agente revisor não encontrou bloqueante; foram reforçadas as verificações de ausência da factory nas combinações incompletas de flags. Crash entre commit/ack, provisionamento de política operacional e ativação normal seguem pendentes.

**Próximo:** B04.10, fechar deliberadamente a conexão depois do commit e antes do ack; exigir `redelivered=true`, mesmo corpo/identidade e snapshot/outbox intactos na reentrega real. Não confundir retry in-process com reentrega pelo broker nem alegar process kill.

### 9.37 Reentrega real na janela commit/ack — B04.10

**Experimento comprovado:** teste exclusivo da fixture instala advice externo ao retry real. Ele chama o listener, espera o retorno normal do caso de uso (commit concluído) e pausa antes de devolver ao container AUTO. Outra conexão lê resultado/outbox completos e o broker mostra uma mensagem sem ack. `CachingConnectionFactory.resetConnection()` fecha a conexão AMQP compartilhada; a barreira é liberada e o teste exige segunda entrega concluída normalmente, `redelivered=true`, mesmo corpo/messageId, todas as colunas preservadas, uma linha de cada tabela, fila vazia e nenhuma mensagem na DLQ.

O teste confirma o container/fila-alvo, usa `shutdown()` para reconstruir o proxy de advice no `start()` e restaura o retry original em `finally`, liberando a barreira antes da limpeza. APIs conferidas no código oficial [container](https://github.com/spring-projects/spring-amqp/blob/v3.2.12/spring-rabbit/src/main/java/org/springframework/amqp/rabbit/listener/AbstractMessageListenerContainer.java) e [connection factory](https://github.com/spring-projects/spring-amqp/blob/v3.2.12/spring-rabbit/src/main/java/org/springframework/amqp/rabbit/connection/CachingConnectionFactory.java), versão 3.2.12 do projeto. Não envolve a execução em transação externa nem republica o evento para imitar reentrega.

**Evidência/revisão:** [CI #140](https://github.com/Joaomagh/credpay/actions/runs/37098555364) passou com 113 testes, zero falhas/erros/skips, em 5 min 15 s; os sete cenários do listener passaram. [Secret Scan #5](https://github.com/Joaomagh/credpay/actions/runs/37098555357) também verde. A caracterização nasceu verde com produção existente; nenhum red artificial ou alteração de produção/POM/dependência. Outro agente revisou fixture, ordem do advice, reentrega versus retry e cleanup, sem bloqueante. `test-compile` local passou; `mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=!**/*IntegrationTest,!ProcessamentoServiceApplicationTest' verify` passou com 75 testes e JAR. Docker Desktop local segue sem pipe do engine; não há integração local alegada. A busca limitada de formatos comuns de segredo e formas de payload bruto no log do job não encontrou candidatos.

**Limites:** fechamento de conexão não é process kill, falha de nó ou prova de HA. Consumidor operacional continua desativado. Warnings conhecidos de Mockito/Byte Buddy permanecem. O CI registrou 39 warnings Hikari de conexões PostgreSQL já fechadas; diagnóstico do ciclo de vida das fixtures/contextos registrado em B08.2, sem silenciar logs ou afirmar causa não comprovada.

**Próximo:** B04.11, comprovar a tentativa de dead-lettering efetivamente recusada pela DLQ cheia, retenção e recuperação depois de liberar capacidade. Depois, provisionamento mínimo da política e avanço a B05; falha de nó/carga ficam em B06, não expandem indefinidamente B04.

### 9.38 Recusa efetiva da DLQ cheia — B04.11

**Experimento comprovado:** o cenário antigo liberava capacidade imediatamente após rejeitar a entrada, antes de provar tentativa de publicação do worker. Foi fortalecido para manter dois ocupantes na DLQ de `max-length=1`: o [FIFO da versão 4.3.5](https://github.com/rabbitmq/rabbitmq-server/blob/v4.3.5/deps/rabbit/src/rabbit_fifo.erl) considera excesso com `>`, permitindo overshoot; a contagem não é um limite estrito nem prova isolada de recusa.

Depois de rejeitar um único evento com `messageId`, o teste usa `rabbitmqctl eval` somente de leitura no broker descartável. Consulta `sys:get_status` dos workers do [supervisor](https://github.com/rabbitmq/rabbitmq-server/blob/v4.3.5/deps/rabbit/src/rabbit_fifo_dlx_sup.erl), seleciona a fila de origem e exige `publish_count >= 1` com a DLQ em `rejected`, conforme o [worker](https://github.com/rabbitmq/rabbitmq-server/blob/v4.3.5/deps/rabbit/src/rabbit_fifo_dlx_worker.erl). A [fila quorum](https://github.com/rabbitmq/rabbitmq-server/blob/v4.3.5/deps/rabbit/src/rabbit_quorum_queue.erl) produz a rejeição por limite; não é um nack de publicação diagnóstica separada.

Só após observar a recusa, retenção na origem e dois ocupantes ainda na DLQ, o teste drena os ocupantes e espera o mesmo corpo/messageId, motivo `rejected` e origem vazia. Timeout de até 210 segundos respeita a recuperação do broker, sem espera fixa apresentada como evidência. `format_status` omite o corpo das entregas; a expressão projeta apenas booleano/estados fixos. Não imprimir estado completo, stderr diagnóstico ou conteúdo inesperado em asserções. Esquema incompatível falha explicitamente.

**Precisão da evidência:** o worker conserva a rejeição e o destino, mas descarta o código do motivo. A atribuição à capacidade vem da política/ocupação e do cenário controlado, apoiada no código da fila quorum; o teste não lê diretamente `maxlen`. Revisão assistida verificou essa distinção, filtro da origem, segurança da projeção e cleanup, sem bloqueante.

**Validação:** [CI #143](https://github.com/Joaomagh/credpay/actions/runs/37099496150) passou com 113 testes, zero falhas/erros/skips, em 8 min 6 s. Os quatro cenários de topologia passaram, incluindo recusa efetiva, retenção e recuperação, em 370,7 segundos; o aumento reflete duas esperas de recuperação do broker, não sleep fixo usado como prova. [Secret Scan #8](https://github.com/Joaomagh/credpay/actions/runs/37099496135) verde. `test-compile` local e UTF-8/diff-check passaram; Docker local indisponível, sem integração local alegada. Caracterização nasceu verde, sem red artificial ou produção/POM/dependência nova. Busca limitada de formatos de segredo/payload bruto no log sem candidatos; 38 warnings Hikari de conexão fechada continuam em B08.2.

**Limites:** diagnóstico interno acoplado à versão/digest fixados, exclusivo da fixture, não API operacional da aplicação. Um único evento permite atribuir a pendência observada; não prova HA, ausência de duplicatas ou throughput. Cleanup remove somente as duas filas do broker descartável, incluindo o worker/pendências da origem, e o próximo `BeforeEach` as recria. Consumo operacional segue desligado até provisionamento/verificação da política. Foram corrigidos os resumos vigentes em 9.3/9.12 que ainda tratavam retry/reentrega já comprovados como futuros, sem reescrever a evidência histórica de cada incremento.

**Próximo:** B04.12, versionar e validar o provisionamento mínimo das políticas, com capacidade finita, feature flag/precondições e verificação da definição efetiva antes de habilitar consumo. Sem cluster, tuning, dashboard ou implantação externa; então B05 para fechar o fluxo consultável.

### 9.39 Provisionamento mínimo das políticas — B04.12

**Decisão:** `infra/rabbitmq/processamento-policies.json` importa somente as duas políticas no vhost `/`, com nomes estáveis, prioridade `10`, padrões exatos e `apply-to=quorum_queues`. Entrada mantém `max-length=10000`, `dead-letter-strategy=at-least-once`, `overflow=reject-publish`, DLX e rota v1; DLQ recebe `max-length=1000` e `reject-publish`. A baseline da DLQ é didática, menor para tornar acúmulo visível, sem dimensionamento de produção. Não há TTL/drop-head, teto de bytes ou limite de armazenamento das outboxes. Quorum permite overshoot; quantidade configurada não é teto estrito.

**Preparação:** o [runbook](infra/rabbitmq/README.md) declara a exchange pelo produtor e a topologia pelo processador com listener/publicadores desligados, copia/importa o artefato e confere as duas filas individualmente: tipo/durabilidade, argumentos, política selecionada, operator policy, definição efetiva, bindings e `stream_queue=enabled`. Qualquer divergência mantém listener desligado; só depois habilitar manualmente uma instância. Não é bloqueio automático de startup nem defesa contra mudança posterior. Outro vhost exige adaptação e validação próprias. Referências verificadas: [importação](https://www.rabbitmq.com/docs/definitions), [CLI](https://www.rabbitmq.com/docs/man/rabbitmqctl.8) e [pré-condições/limites quorum](https://www.rabbitmq.com/docs/quorum-queues).

**Prova implementada, posteriormente validada no CI abaixo:** `RabbitMqPoliticasOperacionaisIntegrationTest` copia o mesmo artefato versionado para RabbitMQ descartável fixado no digest existente, importa/reimporta, compara JSON efetivo por nome exato, confere flag/argumentos/política/ausência de consumidores e preserva sentinelas nas duas filas. Aguarda `messages_ready=1` em ambas antes de reaplicar, conforme achado da revisão assistida; sem essa espera poderia provar somente entrega posterior. Uma fila quorum fora dos padrões não recebe as políticas. Não usa cópia Java do arquivo para importar; valores esperados são assertions independentes. O filtro do CI inclui `infra/rabbitmq/**` em PR/push. Sem dependência, listener ou contrato de negócio novo; configuração operacional não recebe red artificial.

**Verificação local:** `mvnw.cmd --batch-mode --no-transfer-progress -o test-compile` passou; `mvnw.cmd --batch-mode --no-transfer-progress -o '-Dtest=!**/*IntegrationTest,!ProcessamentoServiceApplicationTest' verify` passou com 75 testes, zero falhas/erros/skips e JAR. A tentativa focada de integração executou 1 teste com erro de ambiente `Could not find a valid Docker environment`; não chegou ao broker. `docker desktop start --timeout 45` expirou e o pipe Linux continuou ausente. Não houve reset, prune, montagem de Docker socket ou redução de teste. Logs locais ignorados em `.local/b04-12-*.log`; warning Mockito/Byte Buddy permanece. Naquele momento, aceite do broker e suíte completa dependiam do CI antes do merge; o resultado posterior está abaixo.

**Falha de preparação no CI:** o [CI #146](https://github.com/Joaomagh/credpay/actions/runs/37135071561) executou 114 testes, com uma falha no teste novo e os 113 anteriores verdes. Importação, feature flag e tipo/política da primeira fila chegaram às assertions; a conferência de argumentos esperava objeto JSON, mas a CLI retornou `[["x-queue-type","longstr","quorum"]]`, tabela AMQP tipada. Teste e runbook foram corrigidos para a representação observada, mantendo comparação exata e rejeição de argumentos extras. Não é red de negócio nem prova completa da reaplicação. O [código quorum 4.3.5](https://github.com/rabbitmq/rabbitmq-server/blob/v4.3.5/deps/rabbit/src/rabbit_quorum_queue.erl) retorna diretamente os argumentos AMQP em `i(arguments, Q)`. A regressão completa foi exigida novamente sem skip ou alteração de produção; o resultado posterior está abaixo.

**Aceite e integração:** o [CI #147](https://github.com/Joaomagh/credpay/actions/runs/37135722088), SHA `f8f61b0`, passou com 114 testes, zero falhas/erros/skips, em 8 min 26 s. O novo teste passou em 12,73 s, comprovando importação, políticas efetivas, flag, escopo, ausência de consumidores e preservação das sentinelas residentes na reaplicação. [Secret Scan #12](https://github.com/Joaomagh/credpay/actions/runs/37135722077) verde no mesmo SHA; revisão assistida sem bloqueante após os dois ajustes da fixture. [PR #93](https://github.com/Joaomagh/credpay/pull/93) integrada em `ef31015`, mantendo os commits revisados e seus fingerprints; `main` sincronizada. O log registrou 40 warnings Hikari de conexão fechada, ainda em B08.2. A busca limitada de formas `body`/`failedMessage` com `amount` não encontrou candidatos; não é auditoria completa de logs. B04.12 conclui o provisionamento mínimo; não ativa automaticamente o consumidor nem prova HA/fluxo completo.

### 9.40 Contrato de aplicação de TransacaoProcessada — B05.1

**Decisão documental:** o `transacoes-service` aplicará o resultado da seção 6 em seu próprio banco, sem acessar dados do processador. Esta seção define os próximos testes; não implementa estados finais, histórico, parser ou listener. P.O. e revisão sênior confirmaram o recorte dentro da v1.

| Entrada | Resultado exigido |
|---|---|
| Primeiro evento válido para transação PENDENTE e causa conhecida | aplicar APROVADA ou REJEITADA, preservando ID/valor/escala/moeda; gravar transição real e recebimento no mesmo commit |
| Mesmo eventId e conteúdo conhecido equivalente | retornar a transição registrada, sem atualizar estado/instante ou criar outro histórico |
| Mesmo eventId divergente | conflito permanente; preservar histórico e estado originais |
| Outro eventId para transação já concluída | conflito permanente, mesmo que informe o mesmo status; sem alias/reprocessamento na v1 |
| Causa incorreta, transação desconhecida ou sem evento de criação correspondente | rejeição explícita, sem criar transação nem fabricar histórico; futuro listener envia para DLQ |
| Estado final existente | não retornar a PENDENTE nem substituir o estado final |
| Falha ao escrever status ou histórico | rollback integral; nenhum ack de sucesso |
| Duas entregas simultâneas equivalentes | uma transição durável; segunda observa replay após resolver disputa |
| Duas entregas simultâneas divergentes com identidade compartilhada | somente uma vence; a outra recebe conflito e preserva status/histórico completos da vencedora |

**Identidade e validação:** envelope objeto, `eventType=TransacaoProcessada`, `eventVersion=1`, `eventId`, `transactionId`, `correlationId` e `causationId` como UUIDs canônicos, `correlationId=transactionId`, `occurredAt` como `Instant` e somente status APROVADA/REJEITADA. AMQP exige `messageId=eventId`, `type=TransacaoProcessada` e correlação igual à transação. Campos extras compatíveis não participam da equivalência. Equivalência compara campos conhecidos, inclusive causa, instante e status, sem comparar JSON bruto. Embora o produtor gere micros, a leitura não truncará o instante recebido: epoch second/nano preservam a semântica, incluindo representações textuais do mesmo instante. Não introduzir valor/moeda no resultado.

**Causalidade:** `causationId` deve identificar o `TransacaoCriada` v1 da outbox local com `aggregate_id=transactionId`. Não exigir `published_at`: o retorno pode chegar na janela entre publisher confirm e marcação da outbox. Registros preparatórios sem evento de criação não são migrados por invenção de causa. A outbox de criação permanece disponível na v1; retenção futura deverá respeitar esse vínculo.

**Atomicidade e auditoria:** uma linha de histórico pode representar também o recebimento aplicado, com unicidade por eventId e transactionId, sem uma inbox redundante. Deve conservar identidade semântica completa, estado anterior PENDENTE, novo estado final, origem fixa `processamento-service/TransacaoProcessada.v1`, eventId/causationId, instante do evento com precisão preservada e instante local de aplicação. Só registrar a primeira transição real; não fabricar instante de criação para dados antigos. Status e histórico são confirmados numa única transação PostgreSQL, com constraints como defesa final e serialização concorrente comprovada. Ack somente após commit; reentrega pós-commit deve ler esse registro. Falha operacional não vira REJEITADA/FALHOU.

**Compatibilidade HTTP:** GET retorna o estado persistido atual. POST com chave/payload equivalentes continua repetindo a resposta da criação com PENDENTE, mesmo após o resultado final; isso muda apenas a representação de criação, sem reiniciar o registro. ID, valor/escala e moeda originais são imutáveis, portanto não se justifica snapshot HTTP adicional. Teste HTTP deverá exigir simultaneamente replay original, GET final e histórico inalterado.

**Sequência:** B05.2 domínio imutável e reconstrução de estado final; B05.3 persistência de transição/recebimento e rollback; B05.4 aplicação idempotente, causa e concorrência; B05.5 entrada opt-in e fluxo POST → eventos → GET. Cada comportamento seguirá TDD, sem introduzir listener antes da proteção durável. Reutilizar aprendizados de B04 sem repetir experimentos sem risco novo. FALHOU, replay operacional da DLQ, compensação e histórico inicial inventado ficam fora desta entrega.

### 9.41 Domínio final imutável e reconstrução — B05.2

**Implementação:** `StatusTransacao` admite PENDENTE, APROVADA e REJEITADA. `Transacao.concluir` devolve nova instância com os mesmos ID, valor/escala e moeda, aceitando explicitamente somente APROVADA/REJEITADA quando o objeto atual está PENDENTE. Estado final recusa qualquer segunda transição, inclusive para o mesmo estado ou PENDENTE; replay pertence à aplicação e deverá retornar antes de chamar o domínio. Resultado nulo/PENDENTE é inválido. O objeto original permanece intacto, sem setter, relógio, dependência ou geração de identidade.

**Reconstrução:** o mapper JPA usa switch exaustivo e conserva o estado armazenado. Reutiliza a fábrica validada e a conclusão pura em memória para estados finais; isso não gera histórico nem chama atualização de banco. Três testes unitários observam round-trip do mapper para os três estados. Duas fixtures PostgreSQL inserem snapshot final e o releem em outra transação depois de commit, com Flyway/mapeamento reais; o aceite desses cenários aguarda CI. Não há migration ou caso de uso para atualizar registro previamente PENDENTE neste slice.

**TDD local:** primeiro teste falhou na compilação somente pela ausência de `concluir`; implementação mínima e enum ampliado deram 12 testes verdes. O próximo red executou 18 testes com seis falhas esperadas por nova transição de estado final sem exceção; a guarda de estado deu 18 verdes. O terceiro red executou 20 testes com duas falhas esperadas por resultado nulo/PENDENTE sem exceção; a guarda de resultado deu 20 verdes, mais três testes de caracterização do mapper. Não houve mocks do domínio ou red por Docker indisponível.

**Refatoração e verificação:** resultado usa allowlist explícita dos dois enums e o mapper compartilha a reconstrução dos dados antes do switch. `mvnw.cmd --batch-mode --no-transfer-progress -o '-Dtest=TransacaoTest,TransacaoEntityTest' test` passou com 23 casos; `mvnw.cmd --batch-mode --no-transfer-progress -o '-Dtest=!**/*IntegrationTest,!TransacaoHttpTest,!PostgresRuntimeTest' verify` passou com 50 testes e JAR, incluindo repetição após refatoração. `test-compile` passou para toda a suíte. Revisão assistida sem bloqueante; diff/UTF-8 e CI completo serão exigidos antes de integrar. Docker local segue indisponível; warnings conhecidos de Mockito/Byte Buddy continuam. Logs red/green/refactor locais em `.local/b05-2-*.log`, ignorados.

**Limites:** domínio final não aplica evento nem habilita listener. A compatibilidade POST replay original versus GET final está definida em B05.1 e será implementada/testada junto da aplicação; os caminhos atuais continuam criando somente PENDENTE. Próximo: persistência atômica de status/histórico/recebimento, unicidade, precisão e rollback em B05.3.

**Aceite remoto:** o [Transaction Service CI #110](https://github.com/Joaomagh/credpay/actions/runs/37137259753), SHA `eadf5ee`, passou com 108 testes, zero falhas/erros/skips, em 1 min 3 s. Os 15 cenários do repository incluíram as duas releituras finais em PostgreSQL; os 20 de domínio e três de mapper também passaram. [Secret Scan #17](https://github.com/Joaomagh/credpay/actions/runs/37137259708) verde. Revisão assistida sem bloqueante, com limite explícito da fixture: prova snapshot inserido, não atualização de transação anteriormente PENDENTE. Log desse job sem warnings Hikari de conexão fechada; isso não resolve o diagnóstico pendente do processador em B08.2. Busca limitada de formas de payload bruto sem candidatos. O SHA documental final da [PR #95](https://github.com/Joaomagh/credpay/pull/95) deve permanecer verde antes do merge.

### 9.42 Persistência atômica de estado e histórico — B05.3

**Desenho em execução:** `TransicaoRepository` registra a transição e permite leitura por evento; `TransicaoRecebida` conserva todos os campos semânticos do envelope, estados, origem e instante local. Adapter JDBC transacional atualizará somente status de PENDENTE e inserirá histórico; nenhuma escrita isolada ou listener. Migration V5 terá PK de evento, unicidade por transação, FK da transação e FK composta causa/transação à outbox local; tipo/versão da criação serão conferidos no adapter. Não exigir published_at nem inventar histórico antigo. Instante recebido usa epoch second/nano; instante local será truncado a micros antes da escrita, precisão suportada por TIMESTAMPTZ.

**TDD inicial:** teste exige commit/releitura completa com PostgreSQL real, preservação monetária e nanos não múltiplos de micros. Red local somente pela ausência deliberada de porta/record; foram adicionados os tipos mínimos, sem adapter/migration. Compilação e red de integração serão registrados separadamente; Docker indisponível não conta como red. CI aplicável deve observar o comportamento ausente antes de implementar. Revisão assistida de desenho confirmou risco de FK isolada e necessidade de falha real na segunda escrita.

**Red remoto observado:** [CI #113](https://github.com/Joaomagh/credpay/actions/runs/37147563843), SHA `30f851f`, executou 109 testes: 108 anteriores passaram, novo cenário teve um erro pela ausência de bean `TransicaoRepository`. PostgreSQL/Flyway reais estavam disponíveis. Secret Scan #20 passou. Depois deste red, adapter transacional e primeira V5 foram escritos para o round-trip; constraints adicionais serão testadas no próximo ciclo antes de completar esta migration ainda não integrada.

**Primeiro green e red estrutural:** [CI #114](https://github.com/Joaomagh/credpay/actions/runs/37147748585), SHA `35a3118`, passou com 109 testes, sem falha/erro/skip. Novos testes diretos do banco exigiram unicidade, FKs e checks. [CI #115](https://github.com/Joaomagh/credpay/actions/runs/37147937667), SHA `6678a5f`, executou 123 testes com 12 falhas esperadas: operações inválidas não lançavam exceção. Os dois estados finais e a colisão de PK na segunda escrita passaram; esta última já comprovou rollback real do UPDATE, preservando histórico original e transação alvo PENDENTE. V5 foi então completada com as constraints; ela ainda não foi integrada/aplicada em ambiente permanente, portanto não houve edição de migration já entregue.

**Green estrutural e falha descoberta:** [CI #116](https://github.com/Joaomagh/credpay/actions/runs/37148080498), SHA `40a5bfc`, passou com 123 testes, inclusive os 15 do adapter. Foram acrescentados cenários de recusa ausente/final/causa tipo-versão e truncamento somente local. [CI #117](https://github.com/Joaomagh/credpay/actions/runs/37148217904), SHA `f9bc693`, executou 129 testes com cinco falhas: esperava-se IllegalStateException, observou-se InvalidDataAccessApiUsageException com a mesma mensagem, traduzida por EntityManagerFactoryUtils/HibernateJpaDialect no proxy @Repository. A falha não foi ignorada nem apresentada como red planejado. Experimento mínimo: exigir tipo próprio `TransicaoRecusadaException`, confirmar API ausente localmente e lançar RuntimeException específica na guarda, distinguindo recusa de falha técnica; aceite depende de nova execução real. Contexto desta fixture fecha após a classe; não resolve globalmente B08.2.

**Aceite:** [CI #118](https://github.com/Joaomagh/credpay/actions/runs/37148470023), SHA `019f04d`, passou com 129 testes, zero falhas/erros/skips, em 52 s. Os 21 do adapter comprovaram recusa tipada através do proxy, constraints, os dois finais, epoch/nano exatos, micros somente locais e rollback integral após colisão da segunda escrita. Secret Scan #25 verde. `test-compile` e verify offline sem infraestrutura passaram (50 testes e JAR); warnings Mockito/Byte Buddy conhecidos permanecem. Diff e UTF-8 estrito válidos; revisão assistida sem bloqueante. Log #118 sem warning Hikari de conexão fechada e busca limitada de formas body/failedMessage com amount sem candidatos; não é auditoria global. Logs locais em `.local/b05-3-*.log`, ignorados. Nenhuma dependência nova/migration antiga editada/backfill; outbox de criação não pode ser removida enquanto referenciada pelo histórico. PR #96 exige CI e scanner no SHA documental final antes do merge.

**Aprendizado e próximo:** atualização de status e inserção de histórico compartilham uma conexão/commit do banco próprio; a PK recusando a segunda escrita reverte o UPDATE. Isso protege atomicidade, mas não implementa replay ou serialização concorrente. B05.4 foi refinado em aplicação sequencial/causa (a), concorrência (b) e representação HTTP original (c). A aplicação retornará a transição sem reler a entidade JPA carregada antes do UPDATE JDBC; instante local virá somente de Clock. Listener continua ausente.

### 9.43 Aplicação sequencial idempotente do resultado — B05.4a

**Implementação em validação:** entrada tipada `TransacaoProcessadaRecebida` contém somente identidade, instante recebido, correlação, causa e estado final; valida nulos, correlação e allowlist de estados. Tipo/versão/origem são constantes do contrato v1, sem instante local externo. `AplicarResultadoService` transacional READ_COMMITTED lê primeiro o histórico: replay semanticamente equivalente devolve o original antes de consulta causal/relógio/escrita; divergência lança ConflitoResultadoException. Evento novo exige transação PENDENTE e causa TransacaoCriada v1 local, sem published_at; conclui domínio, usa Clock em micros e registra. Desconhecido/causa inválida são recusas tipadas; outro evento para estado final é conflito. Sem listener ou lock concorrente neste slice; erro SQL não é indiscriminadamente convertido em conflito.

**TDD local:** red de API ausente; primeira aplicação deu dois greens. Replay teve dois erros esperados porque ainda seguia o caminho de nova aplicação; green com quatro casos. Conflito teve seis falhas reais (quatro divergências aceitas e duas exceções genéricas para estado final); green com dez. Construção inválida teve oito falhas esperadas por nenhuma exceção; validação deu 18 casos focados verdes. Mais duas caracterizações de desconhecido/causa ausente nasceram verdes. Equivalência foi extraída do caso de uso para TransicaoRecebida.correspondeA; verify offline pós-refatoração passou com 70 testes e JAR, warnings Mockito/Byte Buddy conhecidos. Logs `.local/b05-4a-*.log` ignorados. Dinheiro/domínio não são mocks; mocks ficam nas portas e Clock.

**Aceite pendente:** 13 cenários PostgreSQL foram escritos como caracterização vertical após o TDD unitário; não se alega red de integração independente. Criam transação pela aplicação real, aplicam/repetem resultado, releem consulta em nova transação e comparam histórico completo, dados monetários e contagens. Incluem instante textual equivalente com outro offset, nanos divergentes, causa desconhecida/de outra transação/tipo/versão incorretos e novo evento final. A primeira compilação encontrou erro da fixture que tratava BuscarTransacao como Optional; corrigida para seu contrato Resultado/exceção, sem alterar produção nem contar como red. Toda a suíte compila; execução real depende de CI porque Docker local segue indisponível. Não reler entidade JPA após UPDATE JDBC no mesmo contexto; retorno é a transição registrada. Concorrência fica em B05.4b, representação HTTP original em B05.4c.

**Aceite remoto:** [CI #121](https://github.com/Joaomagh/credpay/actions/runs/37149818123), SHA `43ec01b`, passou com 162 testes, zero falhas/erros/skips, em 1 min 5 s. Os 13 cenários PostgreSQL, 12 do caso de uso e oito da entrada passaram. Secret Scan #28 verde. Revisão assistida sem bloqueante; diff/UTF-8 conferidos antes da integração. Log do job sem warnings Hikari de conexão fechada e sem candidatos às formas limitadas de payload bruto pesquisadas; B08.1/B08.2 não estão globalmente resolvidos. [PR #97](https://github.com/Joaomagh/credpay/pull/97) exige checks do SHA final antes do merge. Próximo: serialização concorrente em B05.4b, mantendo a mesma aplicação e sem listener.

### 9.44 Serialização concorrente da aplicação do resultado — B05.4b

**Desenho em execução:** adquirir pg_advisory_xact_lock para eventId/transactionId antes de qualquer leitura, na transação READ_COMMITTED existente. Derivar hashtextextended(UUID como texto, 0) no banco, deduplicar/ordenar chaves Long efetivas antes da aquisição; reutilizar algoritmo do processador sem biblioteca compartilhada. Constraints seguem defesa final. Uma colisão de hash reduz paralelismo, não altera a decisão. Locks liberam no commit/rollback.

**Primeiro teste:** Clock controlado pausa a primeira aplicação antes do UPDATE; segunda chamada usa transação real e captura seu pg_backend_pid na mesma conexão. Exige advisory lock não concedido para esse PID antes de liberar primeira; depois compara resultados e histórico completo, contagem única, dinheiro preservado e uma leitura do Clock. Barreiras/executor têm finally e waits limitados. Código de serialização ainda ausente; red real aguardará CI, compilação e ausência de Docker não o substituem. Após green, incluir conflitos e liberação após rollback; falha controlada no Clock ocorrerá antes do SQL e não será apresentada como falha após escrita.

**Integração anterior:** PR #97 integrada em `acf6517` após CI #122/Secret Scan #29 verdes no último SHA `87926f9`. Sem listener ou nova dependência em B05.4b; revisão de desenho confirmou observação do PID específico e ordem das chaves efetivas.

**Red observado:** [CI #124](https://github.com/Joaomagh/credpay/actions/runs/37150409012), SHA `9fc5917`, executou 163 testes: 162 anteriores passaram; o novo falhou com segunda conexão não aguardou advisory lock. Banco/threads executaram o cenário real. Secret Scan #31 verde. Regressão local da ordem falhou na compilação somente porque bloquearIdentidades ainda não existia. Então a porta/adapter adquiriram hashes efetivos deduplicados e ordenados; a aplicação chama antes de ler histórico/transação. Dois cenários unitários verificam inversão das identidades e colisão dos hashes; próxima prova é green PostgreSQL, antes de acrescentar os demais conflitos/rollback.

**Primeiro green:** [CI #125](https://github.com/Joaomagh/credpay/actions/runs/37150664326), SHA `2d9f05d`, passou com 165 testes, zero falhas/erros/skips, incluindo disputa equivalente e regressões de ordem/deduplicação. Secret Scan #32 verde. Revisão encontrou risco P2 de orçamento da fixture: Clock aguardava 10 s, menor que início da segunda chamada (até 10 s) mais observação de lock (até 5 s). Foi ampliado para 30 s, sem reduzir/assertions/timeouts do coordenador e mantendo finally. Quatro divergências concorrentes e recuperação após rollback foram acrescentadas como caracterização do desenho existente, sem red inventado. Falha no Clock é anterior ao SQL; objetivo é comprovar liberação do lock, não repetir prova de atomicidade da segunda escrita. Aceite dos seis cenários depende de novo CI completo.

**Aceite e refatoração:** [CI #126](https://github.com/Joaomagh/credpay/actions/runs/37150907135), SHA `3033ec4`, passou com 170 testes, zero falhas/erros/skips, em 54 s. Seis cenários concorrentes passaram em 3 s, incluindo PID bloqueado específico, convergência, quatro conflitos e rollback liberando locks. Histórico completo/dados/contagem da vencedora preservados; transação alternativa permanece PENDENTE sem histórico. Secret Scan #33 verde. Extraídos métodos privados chaveDeLock/bloquear para explicar algoritmo, sem mudar SQL/ordem; verify offline pós-refatoração passou novamente com 72 testes e JAR. Compilação de toda a suíte, diff/UTF-8 e revisão assistida sem bloqueante; Docker local indisponível. Logs `.local/b05-4b-*.log` ignorados, warnings Mockito/Byte Buddy conhecidos. Log #126 sem Hikari fechado/candidatos às formas limitadas de payload bruto; não resolve globalmente B08.1/B08.2. [PR #98](https://github.com/Joaomagh/credpay/pull/98) exige checks no último SHA após refatoração/documentação antes de integrar. Nenhuma migration/dependência/listener novo. Próximo: preservar resposta original PENDENTE do POST idempotente coexistindo com GET final em B05.4c.

### 9.45 Replay da resposta HTTP original após estado final — B05.4c

**Decisão:** a representação de criação sempre terá PENDENTE, mesmo no replay após aplicação final; GET continua refletindo banco. Alterado somente CriarTransacaoService.paraResultado, sem UPDATE, DTO/snapshot extra ou modificar dados/escala originais. Dois testes unitários novos exigem resposta PENDENTE e objeto final intacto; red local executou oito testes com duas falhas esperadas (retornava APROVADA/REJEITADA).

**Teste vertical:** nova fixture HTTP/PostgreSQL para os dois estados cria pelo POST, aplica pelo caso de uso real e repete POST com escala equivalente diferente. Exige resposta/cabeçalho originais, GET final, escala original, um histórico completo e outbox de criação inteira intacta. MockMvcPrint.NONE somente nesta fixture e mensagens fixas para comparação de body/outbox evitam dump de payload financeiro em falha; diagnóstico de status permanece. Toda a suíte compila; Docker local indisponível exige CI para red/green real. O verify local sem infraestrutura passará a excluir **/*HttpTest (as duas fixtures HTTP precisam PostgreSQL), além de IntegrationTest/PostgresRuntimeTest; CI continua executando todos sem skips.

**Próximo refinado pelo P.O.:** B05.5a parser isolado, B05.5b topologia/políticas próprias opt-in, B05.5c listener com ack após commit e classificação/retry limitados, B05.5d fluxo dos dois aplicativos reais com bancos próprios. Saída construída pela fixture não contará como fluxo completo. Sem HA, tuning, painel ou replay operacional da DLQ em B05.

**Red e green local:** [CI #129](https://github.com/Joaomagh/credpay/actions/runs/37151788466), SHA fe2442b, executou 174 testes com quatro falhas esperadas, zero erros/skips: dois unitários e os dois HTTP esperavam PENDENTE, receberam APROVADA/REJEITADA. PostgreSQL real disponível; Secret Scan #36 verde. Depois da mudança mínima, oito focados e verify offline com 74 testes/JAR passaram; warnings Mockito/Byte Buddy conhecidos permanecem. Logs locais ignorados em .local/b05-4c-*.log. Green HTTP e revisão final pendentes antes de aceitar/integrar a PR #99.

**Aceite:** [CI #130](https://github.com/Joaomagh/credpay/actions/runs/37151996635), SHA d42e6cf, passou 174 testes sem falhas/erros/skips em 52 s, incluindo os dois HTTP com PostgreSQL real. Secret Scan #37 verde. Revisão assistida sem bloqueante; resposta de criação reconstrói o contrato original a partir dos dados imutáveis, sem persistir outro snapshot ou reiniciar o estado. Diff/UTF-8 serão conferidos e CI/scanner exigidos no último SHA documental antes de integrar a PR #99. B05.5a é o próximo resultado pronto; demais dependem dele.

### 9.46 Parser isolado do resultado — B05.5a

**Desenho:** TransacaoProcessadaMessageParser converte envelope JSON e propriedades AMQP em TransacaoProcessadaRecebida, sem bean/listener/banco. Valida objetos, campos textuais, versão inteira 1, UUIDs completos (hexadecimal aceita caixa como no parser de criação), correlação, dois status finais e propriedades iguais à identidade canônica. Instant conserva nanos e aceita representação com offset equivalente; campos extras são ignorados. Rejeições IllegalArgumentException têm mensagens fixas por campo e nenhuma causa com conteúdo externo; não adicionar amount/currency ao resultado nem abstração compartilhada entre serviços.

**TDD local:** API ausente deu red deliberado; primeira implementação mínima passou dois cenários finais com record completo/nanos. Matriz de validação mostrou 73 falhas entre 77 testes, incluindo identidade/propriedades aceitas indevidamente e erros de biblioteca que ecoavam conteúdo. Antes do green, removida expectativa incorreta de data={} produzir erro data: objeto vazio é estruturalmente objeto e falha pelo campo transactionId ausente, já coberto. Não contar essa expectativa como red de negócio. Depois das guardas, 77 focados passaram. Extras/offset e alguns formatos já rejeitados pela implementação mínima nasceram verdes, são caracterizações. Verify offline com 151 testes/JAR passou; warnings Mockito/Byte Buddy conhecidos permanecem. Logs ignorados .local/b05-5a-*.log; revisão e CI completos pendentes antes do aceite.

**Aprendizado:** parser protege a fronteira de transporte; causalidade e idempotência continuam no caso de uso transacional. Validar propriedade AMQP não confirma entrega ou commit. B05.5b prepara topologia/políticas antes de criar listener.

**Achado tratado na revisão:** leitura padrão aceitava objeto seguido de outro objeto ou lixo textual. Dois testes novos deram red: 79 executados, duas falhas por nenhuma exceção. ObjectReader local com FAIL_ON_TRAILING_TOKENS corrigiu o corpo inteiro sem mutar ObjectMapper compartilhado; 79 focados e verify offline com 153 testes/JAR verdes. A rejeição mantém JSON inválido sem causa. Sem ampliar para limites de payload ou política de campos duplicados; não há contrato específico desses itens neste slice.

**Aceite:** [CI #133](https://github.com/Joaomagh/credpay/actions/runs/37152699748), SHA a74ee1d, e [Secret Scan #40](https://github.com/Joaomagh/credpay/actions/runs/37152699539) verdes. Suíte completa inclui todos os 79 testes do parser e fixtures reais anteriores; reinspeção assistida sem bloqueante. Nenhum consumo ativado ou dependência adicionada. PR #100 exige checks do SHA documental final antes do merge. Próximo B05.5b usa políticas próprias e referência à exchange do produtor, sem declará-la na aplicação consumidora.

### 9.47 Topologia e políticas próprias do retorno — B05.5b

**Desenho em validação:** RabbitMqResultadoConfiguration opt-in por credpay.transacoes.consumer.topology.enabled (CREDPAY_TRANSACOES_CONSUMER_TOPOLOGY_ENABLED, padrão false). Duas quorum duráveis, DLX direct própria e bindings exatos; exchange credpay.processamento.v1 apenas referenciada, propriedade do processador. Nenhum listener/bean do parser novo; sem dependência. Políticas próprias em infra/rabbitmq/transacoes-policies.json, vhost /, prioridade 10, regex ancoradas, capacidades didáticas 10000/1000, reject-publish e dead-lettering at-least-once. Runbook TRANSACOES.md prepara/conferirá antes do futuro consumo; sem ativação fictícia ou implantação externa.

**Verificação local:** teste da API ausente deu red deliberado; configuração mínima passou dois cenários de padrão/false e true, incluindo ausência de declaração da exchange do produtor, filas/argumentos, exchanges e bindings. test-compile e verify offline com 155 testes/JAR passaram. Fixture de broker isolada de PostgreSQL/schedulers importa/reimporta o arquivo real, exige sentinelas residentes antes da segunda importação, compara políticas efetivas/argumentos/operator policy/flag por fila e escopo fora dos padrões. Outro cenário prova roteamento de sentinelas pelos dois bindings; isso não é consumo de evento de negócio ou dead-lettering por listener. Configuração operacional/caracterização não exige red de broker prévio; CI real ainda pendente. Filtros do workflow incluem artefato e runbook próprios.

**Limites:** conferência manual não bloqueia startup nem detecta alteração posterior. Nó único descartável não prova HA, tuning, teto estrito de capacidade ou recusa da DLQ de retorno. Artefato separado mantém políticas do processador intactas; não eliminar recursos para ajustar divergência. Logs locais ignorados .local/b05-5b-*.log; warnings Mockito conhecidos permanecem. Próximo listener depende deste aceite.

**Evidência real:** [CI transações #136](https://github.com/Joaomagh/credpay/actions/runs/37153259722), SHA 7538500, passou 257 testes sem falhas/erros/skips em 80 s; os dois novos de políticas/roteamento passaram em RabbitMQ real. Escopo protege inclusive fila de nome próximo v2. Secret Scan #43 verde; revisão assistida sem bloqueante. CI processador #149 também foi disparado pelo filtro compartilhado infra/rabbitmq/** e precisa terminar verde, além dos checks no último SHA documental antes de integrar a PR #101. Nenhuma prova de listener/ack/dead-lettering por rejeição foi inferida destas sentinelas.

### 9.48 Commit antes de ack no retorno experimental — B05.5c1

**Recorte em execução:** c1 comprovará caminho válido/replay; c2 classifica rejeições permanentes; c3 limita retry operacional. Só após c2/c3 será permitido anunciar consumidor operacional seguro e ativação manual. Flags de topologia e listener são ambas necessárias, listener padrão false; ativação prematura pode produzir reentrega ilimitada em falhas, portanto é proibida no runbook até os aceites. Sem dependência nova.

**TDD inicial:** teste exigiu classes ausentes, red deliberado; scaffolding opt-in/factory passou cinco casos de flags ausentes/false/combinações. Listener ainda é componente vazio, sem endpoint/comportamento, aguardando red remoto da fixture. Factory fixa prefetch 1; futuro endpoint usará AUTO e concorrência 1. Teste real compilado para dois estados finais: importar políticas antes de iniciar manualmente, pausar depois das escritas JDBC ainda na transação externa, outra conexão enxergar PENDENTE/sem histórico e broker mostrar entrega sem ack, depois exigir commit/histórico completo/dados/escala/outbox/Clock/ack. Pausa 45 s excede await inicial 10 s e observação do broker 15 s (CLI com timeout 5 s); liberação em finally e shutdown após cada caso. Docker local indisponível não é red.

**Integração anterior:** PR #101 integrada em 9a4d62d após CI transações #137 (257 testes), processador #150 (114 testes, 8m34s) e Secret Scan #44 verdes no último SHA d0506b4. Fixtures e políticas próprias comprovadas; não prova listener.

**Falha de isolamento descoberta:** [CI #139](https://github.com/Joaomagh/credpay/actions/runs/37154438604), SHA f99c29e, teve 263 testes e quatro erros, nenhuma falha de assertion. O novo teste no pacote messaging encontrou duas SpringBootConfiguration vizinhas, antes da preparação; a fixture antiga RabbitMqTopologyIntegrationTest usava ComponentScan amplo e importou beans das novas fixtures, causando conflito producerExchangeFixture. Não é o red esperado de negócio. Experimento mínimo: explicitar TransacoesServiceApplication no novo SpringBootTest e trocar scan da fixture antiga por imports somente de RabbitMqConfiguration/RabbitMqPublicadorEvento. Não habilitar override de bean nem reduzir testes; repetir CI antes de implementar endpoint.

**Red remoto correto:** [CI #140](https://github.com/Joaomagh/credpay/actions/runs/37154677037), SHA 8c28ff7, executou 264 testes, duas falhas esperadas, zero erros/skips: registry exigia um endpoint e tinha zero. Isolamento anterior corrigido; isto prova ausência do endpoint, ainda não a janela de commit. Depois deste red foi registrada a rota do listener, parser e chamada ao caso de uso transacional. AUTO/concorrência 1/prefetch 1 definidos explicitamente; fixture acrescenta configuração global conflitante, inspeção do container/consumidor exatos e DLQ vazia após conclusão. Green real211f30f/Flow84/run38019765157:6 casos,0 falhas/erros/skips,2m16; marcadores returned e recuperação do evento original/uniquidade em ambos publicadores, warnings Hikari/agente dinâmico0. Estrutura final10,785s/Checkstyle0; revisão de JSON seguro tratada. Inventory40/run38019765167 conserva quatro relatórios79/222 e os mesmos três CVEs; artifact11657723564/checkout6f245699dedba1f4db88268a55814a444eff5563. Gates finais completos ainda necessários.

**Primeiro green real:** [CI #141](https://github.com/Joaomagh/credpay/actions/runs/37154898821), SHA 8a11f6b, passou 264 testes sem falhas/erros/skips em 1m46s, inclusive duas janelas reais de commit/ack e configuração efetiva independente dos valores globais conflitantes. Verify offline passou 160/JAR. Replay equivalente foi então acrescentado como caracterização: observar segunda busca alvo ainda sem ack, conservar histórico inteiro/estado/outbox, uma escrita e uma consulta ao Clock; liberar e exigir origem/DLQ vazias. Preparação agora confere ambas políticas e flag no mesmo broker antes do start. Compilação e novo CI/revisão ainda pendentes.

**Aceite de c1:** [CI #142](https://github.com/Joaomagh/credpay/actions/runs/37155351518), SHA 8edd764, passou 265 testes sem falhas/erros/skips em 1m54s, incluindo três reais do listener (35,74 s). Replay nasceu verde como caracterização, não red artificial; preserva record completo, outbox original, Clock/escrita únicos e entrega observada antes do ack final. Secret Scan #49 verde. Compile/verify offline 160/JAR, diff/UTF-8 e revisão assistida sem bloqueante. README atualizado pelo marco público experimental; runbook exige listener false e proíbe ativação até c2/c3. CI processador também aplicável por mudança no runbook, além dos checks no último SHA documental, antes de integrar PR #102. c1 não encerra B05.5c.

### 9.49 Rejeições permanentes no retorno — B05.5c2

**Objetivo e decisão:** contrato inválido, conflito de identidade e recusa por transação/causa inválida rejeitam sem requeue; exceção AMQP traz diagnóstico fixo sem causa interna. Captura de IllegalArgumentException fica somente no parser, cujos erros são seguros; aplicação captura somente os dois tipos permanentes. Falhas de infraestrutura continuam propagadas, aguardando retry limitado em c3. Sem dependência, migration ou mudança de política. Listener permanece experimental e ativação operacional proibida.

**TDD local:** `mvnw.cmd --batch-mode --no-transfer-progress -o -Dtest=TransacaoProcessadaListenerTest test` executou quatro testes: três falhas esperadas pelo tipo de exceção original (JSON inválido/conflito/recusa), zero erros/skips. Após classificação mínima, quatro verdes. Falha operacional preserva a mesma exceção como caracterização já verde. Fixture real acrescenta JSON inválido, conflito depois de commit e recusa por causa desconhecida/transação desconhecida; exige corpo/identidades na DLQ, razão rejected, origem drenada e snapshot inteiro das três tabelas intacto. Verificação remota e revisão ainda pendentes; Docker local indisponível não é evidência de comportamento.

**Integração anterior:** PR #102 integrada em 99588cb após CI transações #143/processador #153 e Secret Scan #50 verdes no último SHA 0ebb6e8. c1 isoladamente não encerra B05.5c.

**Aceite de c2:** [CI #145](https://github.com/Joaomagh/credpay/actions/runs/37156850300), SHA 2c5ca82, passou 273 testes, zero falhas/erros/skips, inclusive sete reais do listener (57,29 s). Quatro casos novos provam DLQ com razão rejected/fila de origem exata, corpo/identidades preservados e snapshot completo intacto; três anteriores protegem commit/ack e replay. Secret Scan #52 verde; revisão assistida sem bloqueante recomendou conferir origem da rejeição, aplicado. Verify offline corrigido passou 164/JAR: primeira seleção incluiu PostgresRuntimeTest e falhou somente por Docker indisponível (165 testes, um erro), não red de negócio nem redução do CI. Comando local corrigido: `mvnw.cmd --batch-mode --no-transfer-progress -o '-Dtest=!**/*IntegrationTest,!**/*ApplicationTest,!**/*HttpTest,!PostgresRuntimeTest' verify`. Diff/UTF-8/scanner local aprovados. PR #103 depende de checks do último SHA documental antes de integrar. Mockito/Byte Buddy continuam com warnings conhecidos; ativação proibida até c3.

### 9.50 Retry operacional limitado no retorno — B05.5c3

**Objetivo e decisão:** usar Spring Retry já transitivo na baseline AMQP, sem dependência nova. Interceptor stateless na factory própria: três tentativas totais, backoff 1/2 s, exceção permanente AMQP em qualquer causa não sofre retry. Após esgotamento, rejeição fixa sem causa interna para DLQ. Outras exceções são tentadas limitadamente, sem alegar reconhecimento perfeito de transiência. Interceptor envolve listener; cada chamada ao caso de uso transacional abre sua transação, rollback precisa ser comprovado na fronteira real. AUTO/concorrência/prefetch 1 e flags padrão false preservados; ativação segue proibida até aceite e runbook atualizado.

**TDD local:** `mvnw.cmd --batch-mode --no-transfer-progress -o -Dtest=TransacaoProcessadaRetryConfigurationTest test`: quatro testes, três falhas esperadas (primeira falha operacional propagada sem recuperar, esgotamento sem rejeição segura, permanente envelopada sem recoverer), zero erros/skips. Configuração desligada já verde como caracterização. Após implementação mínima, retry/listener/configuração passaram 13 focados, incluindo três tentativas e pelo menos três segundos de espera total. Fixture real injeta falha depois de UPDATE/INSERT: duas falhas e sucesso no terceiro commit, ou três rollbacks e DLQ; snapshot inteiro durante pausa da segunda tentativa observa rollback anterior e invisibilidade das escritas atuais. Casos permanentes contam uma busca e nenhuma escrita. CI/revisão pendentes, sem red artificial de broker.

**Integração anterior:** PR #103 confirmada integrada em 34ba238 após CI #146/Secret Scan #53 verdes no SHA final 8bebdf0. Timeout na chamada de merge exigiu confirmação posterior antes de implementar c3; nenhum merge duplicado.

**Aceite de c3:** [CI #148](https://github.com/Joaomagh/credpay/actions/runs/37157646659), SHA 68e072c, passou 279 testes sem falhas/erros/skips em 2m49s; nove reais do listener passaram em 76,16 s. Segunda tentativa após SQL permitiu observar snapshot externo intacto/entrega sem ack, terceiro commit final único; esgotamento mostrou três escritas tentadas/Clock e rollback integral antes da DLQ. Permanentes conservaram uma busca/nenhuma escrita. Secret Scan #55, 168 offline/JAR e revisão assistida verdes. Espera unitária comprova mínimo total de três segundos, intervalos individuais são configuração inspecionada. Runbook agora permite ativação manual depois de conferir políticas/flag/bindings/consumidor exatos; README atualizado pelo marco. CI do processador também aplicável pela mudança do runbook, além de checks no SHA documental final antes de integrar PR #104. B05.5d permanece pendente; não alegar fluxo completo ou HA.

### 9.51 Primeiro fluxo vertical dos aplicativos reais — B05.5d1

**Objetivo e decisão:** caracterizar o comportamento já implementado com dois JARs reais do mesmo checkout em processos Java separados, dois PostgreSQL próprios e RabbitMQ descartável. JUnit/Testcontainers/HTTP Java/JDBC já existentes, sem dependência nova ou importação entre serviços. Workflow dedicado compila ambos e seleciona explicitamente FluxoCredPayE2E; nome fora do padrão Surefire separa essa prova das suítes completas que continuam obrigatórias. Não fabricar resultado por SQL ou evento de saída. Scaffolding/orquestração operacional e caracterização não ganham red artificial; qualquer correção de comportamento descoberta exigirá red legítimo antes de produção.

**Preparação:** três fases limitadas com cleanup entre processos: exchanges produtoras sem consumo/publicação/topologias; topologias e importação/conferência efetiva das políticas sem consumidores; só então ambas aplicações com consumo/publicação. Health Rabbit é explicitamente true na preparação, pois health geral com Rabbit desabilitado não é evidência de conexão/declaração. Broker confere recursos reais, flag, bindings e consumidores/ack/prefetch exatos. POST deve percorrer processador real e ambas outboxes antes do GET final; inspeção inclui causalidade/histórico único, instante do resultado, dados/escala e propriedade dos bancos. Dup/replay ficam em d2.

**Verificação inicial:** compilação local do teste passou sem Docker. Revisão assistida apontou cleanup incompleto sob interrupção/assertion e risco de corrida após health; ajustes preservam referências de sobreviventes, tratam todos os filhos e aguardam consumidores exatos com prazo. Recompilação e CI real ainda pendentes; logs dos processos ficam em .local/e2e ignorado, sem upload/dump integral. Docker local indisponível não comprova fluxo nem é red.

**Integração anterior:** PR #104 integrada em c0237e3 após CI transações #150/processador #156/Secret Scan #57 verdes no SHA final b95ca5b. Processador #156 passou 114 testes em 8m21s com 40 warnings Hikari conhecidos; suites separadas. B05.5c encerrado; B05 completo ainda não.

**Primeiro aceite vertical:** [Application Flow CI #1](https://github.com/Joaomagh/credpay/actions/runs/37159251469), SHA f5d5795, compilou ambos JARs e passou dois cenários reais sem falhas/erros/skips em 65,11 s (comando focado 1m08s). Três fases declararam/conferiram recursos pelos aplicativos reais, nenhum consumidor na preparação, dois consumidores exatos após ativação e bancos próprios sem tabela do outro agregado. POST original PENDENTE alcançou ambos finais por decisão real do processador; ambas outboxes publicadas, causa/correlação/instante/histórico único/dados/escala e quatro filas vazias comprovados. Caracterização nasceu verde, sem red artificial. Secret Scan #59 verde; suíte transações e checks finais ainda exigidos para integrar PR #105. README/badge/runbook acompanham o marco; d2 ainda necessário para B05. Busca limitada no log do job vertical não encontrou JSON financeiro bruto nos formatos pesquisados; não encerra B08.1.

**Regressão de d1:** [CI transações #152](https://github.com/Joaomagh/credpay/actions/runs/37159251349), mesmo SHA f5d5795, passou 279 testes sem falhas/erros/skips. Teste vertical é selecionado somente no workflow dedicado; não substitui nem altera a suíte do módulo. Reinspeção assistida confirmou tratamento dos dois achados, sem novo bloqueante. PR #105 requer repetição dos checks no SHA documental final antes do merge.

### 9.52 Duplicata e replay no fluxo real — B05.5d2

**Objetivo e decisão:** estender os mesmos cenários APP/REJ dos dois JARs reais. Republicar entrada e saída a partir das linhas reais das outboxes: mesmo payload, eventId, type/correlationId e propriedades JSON/UTF-8/persistência dos publicadores existentes. Harness usa confirms correlacionados/mandatory e rejeita returns; não fabrica nova decisão/resultado. Cinco tabelas dos dois bancos são comparadas inteiramente após duplicatas e replay HTTP, com mensagens de falha fixas sem dump financeiro. POST mesma chave com escala equivalente deve conservar corpo/Location original PENDENTE; GET conserva o resultado final.

**Observabilidade do teste:** API HTTP de [RabbitMQ 4.3](https://www.rabbitmq.com/docs/http-api-reference), no broker descartável com credenciais de teste, observa contagem ack por fila; primeiro aguardar originais mais duplicatas anteriores, depois exigir avanço após republicação confirmada. Prazos limitados e nenhuma resposta/credencial integral publicada. Filas vazias sozinhas não comprovam que a duplicata foi processada. Mesmo thread explicita ordem dos cenários/contadores; factory da republicação é fechada no cleanup. Campo ack na versão/digest fixados ainda exige prova real; sem alegar sucesso por compilação ou documentação.

**Estado:** compilação inicial passou, revisão e CI real pendentes. Caracterização de idempotência já implementada, sem mudança de produção/dependência ou red artificial. Falha de comportamento descoberta exigirá red legítimo antes de correção. D1 integrado na PR #105 em 1e5e3d3 após Application Flow #2/CI transações #153/Secret Scan #60 verdes no SHA final 1c6c94f.

**Aceite de d2:** [Application Flow CI #4](https://github.com/Joaomagh/credpay/actions/runs/37160110175), SHA b3fc12e, passou dois cenários reais em 90,64 s (comando 1m32s), zero falhas/erros/skips. Ambos estados finais percorreram os dois JARs; duplicatas de ambas outboxes tiveram confirms sem returns e avanço de ack real, cinco tabelas inteiras preservadas e POST com escala equivalente conservou corpo/Location PENDENTE/GET final. Campo ack confirmado na versão/digest fixados; contador agregado é suficiente neste broker isolado com produtores/eventos conhecidos, não identifica individualmente cada entrega ou ausência geral de duplicatas. [CI transações #155](https://github.com/Joaomagh/credpay/actions/runs/37160110167) passou 279 testes em 2m52s; Secret Scan #62 e compilação/revisão assistida sem bloqueante. Caracterização nasceu verde. README/runbook acompanham o marco; checks no SHA documental final exigidos antes de integrar PR #106 e encerrar B05.

**Revisão de produto próxima:** P.O./dev sênior refinaram B06.1 (processador parado/reinício, fila durável/PENDENTE e recuperação causal) e B06.2 (mensagem real na DLQ após moeda sem limite, corrigir configuração e republicar antes de ack da remoção). Sem implantação ou dependência nova. FALHOU segue sem gatilho definido: questão enviada ao Navigator, sem converter esgotamento/DLQ em resultado financeiro. B08.2 fica frente separada, com diagnóstico causal pendente.

### 9.53 Processador parado e recuperação real — B06.1

**Objetivo/decisão:** caracterizar a durabilidade existente com parada controlada somente do JAR do processador. Dois bancos/broker e aplicativo de transações permanecem ativos. Sem comportamento de produção, biblioteca ou dependência nova; não exige red artificial.

**Experimento:** exigir ausência do consumidor de entrada e presença do consumidor de resultado antes do POST; conferir PENDENTE, outbox original publicada, exatamente uma mensagem pronta/zero unacked e nenhuma decisão/saída/histórico. Reiniciar o processador no mesmo banco/broker; exigir GET APROVADA, cadeia de IDs original, cinco registros únicos, dados da transação preservados além do status, outbox original intacta e quatro filas vazias. Cleanup seleciona somente processos filhos alvo e mantém referências de sobreviventes. Replay precede reinício para conservar suas baselines AMQP; recuperação funciona isoladamente.

**Validação:** `.\mvnw.cmd --batch-mode --no-transfer-progress -o -DskipTests test-compile`, no módulo de transações, passou (31 fontes de teste, Java 21). [Flow CI #7](https://github.com/Joaomagh/credpay/actions/runs/37161171631) executou três cenários reais sem falhas/erros/skips, 109,2 s; [transações #158](https://github.com/Joaomagh/credpay/actions/runs/37161171462) passou 279 testes e gerou JAR, 2m57s; [Secret Scan #65](https://github.com/Joaomagh/credpay/actions/runs/37161171469) verde em `5f07590`. Revisão assistida sem bloqueante; mensagem de falha do snapshot HTTP foi fixada para não imprimir JSON. Busca limitada no log do Flow encontrou zero candidatos de JSON financeiro integral; não substitui B08.1. Transações registrou 29 warnings Hikari de conexão fechada, mantidos em B08.2 sem supressão. Docker Linux local segue indisponível. `git diff --check`, UTF-8 estrito e hook de segredos passaram. A integração exige repetir checks no SHA final.

**Limites/próximo:** encerramento controlado não comprova crash abrupto, HA ou queda de broker. B06.2 provará correção de configuração e replay de DLQ preservando mensagem até confirmação; definição de FALHOU continua aguardando direção de produto do Navigator.

### 9.54 Replay após correção de configuração — B06.2

**Objetivo/decisão:** caracterizar falha operacional por moeda válida sem limite (USD) e recuperação depois de reiniciar somente o processador com USD100, no mesmo banco/broker. Sem código de produção ou dependência nova; cliente Java RabbitMQ já transitivo. Valor acima do limite continua decisão REJEITADA normal, sem DLQ.

**Aceite:** POST/GET PENDENTE, outbox original publicada, mensagem isolada na DLQ com diagnóstico fixo de esgotamento e nenhuma decisão/saída/histórico. Replay mandatory sem rota precisa retornar e conservar mensagem/bancos. Após correção, mensagem real é lida por `basicGet(false)`, corpo/propriedades/headers/identidade conferidos, republicada e aguardada por `waitForConfirmsOrDie`; return impede ack. Só confirm sem return permite `basicAck` da DLQ. Recuperação exige APROVADA USD, limite100, causa original, cinco registros únicos, dados/outbox original intactos e filas vazias.

**Fundamento:** [guia do cliente Java](https://www.rabbitmq.com/client-libraries/java-api-guide) descreve leitura com ack manual; [confirms RabbitMQ](https://www.rabbitmq.com/docs/confirms) especifica return antes de ack para publicação mandatory sem rota. Conexão/canal exclusivos por tentativa, recuperação automática do cliente desligada e fechamento sem ack permitem reentrega em falha. Confirmação antes de ack evita retirar a única cópia antes de publicação, mas queda nessa janela pode duplicar; identidade/idempotência permanecem necessárias.

**Estado/evidência:** `.\mvnw.cmd --batch-mode --no-transfer-progress -o -DskipTests test-compile`, no módulo de transações, passou após asserções adicionais (31 fontes, 14,312 s). Revisão assistida sem bloqueante; [Flow CI #10](https://github.com/Joaomagh/credpay/actions/runs/37161905170) passou quatro cenários reais sem falhas/erros/skips, 122,1 s; [transações #161](https://github.com/Joaomagh/credpay/actions/runs/37161905148) passou 279 testes e JAR, 2m44s; [Scan #68](https://github.com/Joaomagh/credpay/actions/runs/37161905123) verde em `2fd5ac7`, PR #108. UTF-8/diff/hook passaram. Busca limitada no log do Flow encontrou zero candidatos de JSON financeiro integral, sem substituir B08.1. Transações registrou 30 warnings Hikari, não suprimidos. Integração aguarda checks do SHA final. Política de três tentativas já tem prova unitária/integrada do listener; este cenário observa esgotamento/diagnóstico e DLQ, sem instrumentar contagem de invocações dentro do JAR. Não é ferramenta operacional genérica nem autorização para replay externo. FALHOU continua aguardando regra de produto. Próximo após integração: B08.2a, comparação causal de lifecycle de fixture.

### 9.55 Ciclo de vida de uma fixture PostgreSQL — B08.2a

**Hipótese/experimento mínimo:** contexto Spring cacheado conserva Hikari depois que Testcontainers para PostgreSQL da classe. Na fixture CriarTransacaoConcorrenciaIntegrationTest, capturar o datasource original no início do único teste e exigir pool fechado/container ainda ativo imediatamente antes de `super.stop()`. Marcador imprime somente nome do pool/booleanos, sem URL/credencial; `finally` mantém encerramento do container mesmo no red. Ausência de referência/container parado não é green.

**Ordem/aceite:** durante o experimento, CI executou CriarTransacaoConcorrenciaIntegrationTest → TransacaoProcessadaListenerIntegrationTest com `-Dtest=... -Dsurefire.runOrder=alphabetical test`, depois suíte completa. Red precisava observar pool aberto antes do stop. Só depois corrigir a primeira fixture e repetir o mesmo par/ordem, conferindo fechamento antes do container e warnings atribuídos; outros pools não são presumidos corrigidos. Sem logger suprimido, dependência ou código de produção alterado. Docker local indisponível; evidência real obtida no CI abaixo.

**Preparação:** container anônimo com diamond inicialmente não compilou pelo SELF recursivo do Testcontainers; não foi red de lifecycle. Subclasse local com SELF explícito resolveu. `.\mvnw.cmd --batch-mode --no-transfer-progress -o -DskipTests test-compile` passou (31 fontes, 5,353 s). Nenhuma correção de fechamento aplicada antes da observação real.

**Red observado:** [CI transações #164](https://github.com/Joaomagh/credpay/actions/runs/37170132953), SHA `45e12d5`, PR #109: marcador `HikariPool-1 closed=false postgresRunning=true`; falha exclusiva `pool da fixture de concorrência deve fechar antes do PostgreSQL` no teardown. Concorrência passou; nove cenários do listener passaram (69,15 s). Surefire agregou 11 execuções com um erro de callback; suíte completa não iniciou pois o par falhou. Não houve warnings de conexão fechada nessa janela: não se conclui redução por sua ausência.

**Correção mínima:** `@DirtiesContext(methodMode = AFTER_METHOD)` no único método da primeira fixture fecha/retira contexto do cache após o teste, antes do encerramento do container estático ao terminar a classe JUnit. Par e suíte completa repetidos; B08.2a não declara outras fixtures corrigidas.

**Green observado:** [CI transações #165](https://github.com/Joaomagh/credpay/actions/runs/37170477511), SHA `5635517`: par alfabético passou dez testes sem falhas/erros/skips (1m36s); suíte completa passou 279 e JAR (2m15s). Nas duas execuções, `HikariPool-1 - Shutdown completed` precedeu `closed=true postgresRunning=true`, comprovando fechamento antes do stop. Pool da concorrência teve zero warnings; baseline completa #161 associava dez a essa classe/pool sem shutdown. Outros pools ainda emitiram cinco (Atomicidade) e sete (PublicarOutbox); diferença de contagem/duração não comprova correção deles. Par red e green não tinham warnings, logo redução não é inferida da janela curta. [Flow #14](https://github.com/Joaomagh/credpay/actions/runs/37170477520) e [Scan #72](https://github.com/Joaomagh/credpay/actions/runs/37170477530) verdes. Compilação green offline passou; revisão assistida sem bloqueante. Busca limitada do log encontrou zero candidatos de JSON financeiro integral, sem substituir B08.1. Job com par+suíte ficou abaixo de dez minutos. Integração depende dos checks do SHA final.

**Aprendizado/próximo:** cache Spring e container JUnit têm ciclos diferentes; encerrar o banco não encerra automaticamente o contexto/pool. A asserção direta evita depender do momento do housekeeping. Refinado B08.2b somente para a fixture Atomicidade, que tem um único teste: conservar rollback das três tabelas e usar o mesmo red/green de lifecycle. Não espalhar correção a fixtures não diagnosticadas.

**CI permanente:** após par red/green e suítes completas #165/#166 verdes, revisão retirou somente a etapa temporária que duplicava dez testes. A asserção de teardown permanece na fixture descoberta pelo `verify`; todos os 279 cenários e os checks Flow/Scan continuam exigidos no SHA final. Comando/evidência do par são preservados acima; nenhum cenário foi removido ou falha contornada.

**Integração:** [PR #109](https://github.com/Joaomagh/credpay/pull/109), merge `caf4174`, após transações #168/Flow #17/Scan #75 verdes no SHA final `e6447ff`. Suíte final: 279 testes sem falhas/erros/skips, 2m55s, mesmo shutdown/closed=true antes do stop e zero warnings próprios; Atomicidade/PublicarOutbox ainda dez cada. Revisão final tratou redação obsoleta de preparação; nenhum review remoto pendente.

### 9.56 Ciclo de vida da fixture Atomicidade — B08.2b

**Objetivo/aceite:** repetir diagnóstico somente em CriarTransacaoAtomicidadeIntegrationTest, preservando único cenário de falha simulada na fronteira outbox, exceção esperada e transação/idempotência/outbox vazias após rollback. Datasource original capturado no início; teardown exige pool fechado com PostgreSQL ativo, `finally` garante stop. Sem correção antes de red observado.

**Experimento:** par Atomicidade → TransacaoProcessadaListenerIntegrationTest em ordem alfabética, depois suíte completa. Red precisa ser exclusivo de lifecycle com rollback e listener verdes; startup/compilação não contam. Green usa fechamento após único método. Baseline #168 associa dez warnings à Atomicidade (pool2); número no par difere, conferir classe/contexto. Após prova, retirar etapa temporária do par e manter asserção permanente na suíte. Sem produção/dependência/logger alterado; não amplia cobertura do mock para falhas reais de outbox. Docker local indisponível; resultados reais abaixo.

**Red observado:** [CI transações #170](https://github.com/Joaomagh/credpay/actions/runs/37171581841), `889ddc8`, PR #110: marcador Atomicidade `HikariPool-1 closed=false postgresRunning=true`; falha exclusiva `pool da fixture Atomicidade deve fechar antes do PostgreSQL` no teardown. Cenário de rollback passou; nove casos do listener passaram (78,75 s). Agregação de 11 execuções com um erro de callback, sem iniciar suíte completa. Janela não emitiu warnings, sem conclusão de redução por isso. Compilação red offline passou (31 fontes, 27,806 s), revisão sem bloqueante, diff/UTF-8/hook/Scan #77 verdes.

**Correção mínima:** DirtiesContext AFTER_METHOD no único teste fecha contexto/pool antes do stop da classe; todos os cenários/assertions de rollback mantidos. Compilação green offline passou (31 fontes, 18,401 s); revisão sem bloqueante.

**Green observado:** [CI transações #171](https://github.com/Joaomagh/credpay/actions/runs/37171812129), `a5e0510`: par passou dez testes sem falhas/erros/skips (1m25s), suíte completa passou 279/JAR (1m51s). Shutdown completed precedeu Atomicidade closed=true/PostgreSQL ativo nas duas execuções (pool1 no par, pool2 na suíte). Nenhum warning de conexão fechada nessa janela; fechamento direto comprova esta fixture, mas duração menor não prova correção de PublicarOutbox. [Flow #20](https://github.com/Joaomagh/credpay/actions/runs/37171812159)/[Scan #78](https://github.com/Joaomagh/credpay/actions/runs/37171812143) verdes. UTF-8/diff/hook/revisão passaram. Após prova, etapa temporária do par retirada; asserção e todos os cenários permanecem no verify obrigatório. Integração exige checks do SHA final.

**Integração:** [PR #110](https://github.com/Joaomagh/credpay/pull/110), merge `f6e0dcf`, após transações #172/Flow #21/Scan #79 verdes no SHA final `0a0725b`. Suíte final passou 279 (2m47s); Concorrência/Atomicidade fecharam antes do stop, zero warnings próprios, PublicarOutbox ainda dez. Revisão sem pendência remota.

### 9.57 Ciclo de vida da fixture PublicarOutbox — B08.2c

**Objetivo/aceite:** conservar os dois cenários reais de publicação/recuperação após corrigir rota, corpo/identidade/propriedades, limpeza SQL e filas descartáveis. Capturar os pools originais antes do BeforeEach SQL; execução SAME_THREAD, lista de referências preservada. Subclasse local PostgreSQL com SELF explícito observa todos os pools fechados e banco ativo imediatamente antes de super.stop(); finally garante limpeza mesmo no red. Marcador só imprime nome/booleanos, sem URL/credencial.

**Decisão revisada:** observar em AfterAll do usuário exigiria fechamento antes do limite necessário: callback Spring AFTER_CLASS ainda pode fechar o contexto depois. No [Testcontainers 1.21.4](https://github.com/testcontainers/testcontainers-java/blob/1.21.4/modules/junit-jupiter/src/main/java/org/testcontainers/junit/jupiter/TestcontainersExtension.java), o StoreAdapter fecha o container no encerramento do store JUnit. Observar o stop real permite testar AFTER_CLASS e conservar um contexto para os dois cenários, em vez de impor recriação por método. Nenhum cache é fechado manualmente; sem dependência/produção/logger alterados.

**Experimento:** par PublicarOutboxIntegrationTest → TransacaoProcessadaListenerIntegrationTest com `-Dtest=PublicarOutboxIntegrationTest,TransacaoProcessadaListenerIntegrationTest -Dsurefire.runOrder=alphabetical test`, depois verify completo. Red precisa observar pool aberto com PG ativo e cenários de negócio verdes; startup/compilação não contam. Baseline #172 atribui dez warnings a PublicarOutbox; ausência na janela curta não prova correção. Par temporário sai após prova, asserção permanece na suíte. Compilação offline `-DskipTests test-compile` passou: 31 fontes, 23,217s. Docker local indisponível; evidência real pelo CI. FALHOU aguarda decisão de produto.

**Red observado:** [CI transações #174](https://github.com/Joaomagh/credpay/actions/runs/37172851730), `8314dcb`, PR #111: duas capturas do mesmo HikariPool-1 `closed=false postgresRunning=true`; única falha `todos os pools da fixture PublicarOutbox devem fechar antes do PostgreSQL`. Os dois cenários da outbox passaram, listener passou nove (76,30s); agregação 12 execuções com um erro de callback, total 1m45s. Verify completo não iniciou pois o par falhou. Sem warnings nessa janela, sem inferência de redução. Diff/UTF-8/revisão/hook verdes.

**Correção mínima:** AFTER_CLASS fecha contexto/pool depois dos dois cenários e antes do stop real. Lista preserva ambas as referências do contexto compartilhado; nenhum cenário, reset SQL ou fila alterado. Compilação green offline passou: 31 fontes, 32,862s; revisão sem bloqueante.

**Green observado:** [CI transações #175](https://github.com/Joaomagh/credpay/actions/runs/37173081208), `cb413ee`: par11 verde (1m48s), suíte279/JAR verdes (2m26s), sem falhas/erros/skips. Shutdown completed precedeu as duas capturas `closed=true postgresRunning=true` do mesmo pool: pool1 no par, pool3 na suíte. Nenhum warning de conexão fechada registrado; baseline #172 tinha dez próprios. Prova de lifecycle é a observação direta, não o contador de warnings; demais fixtures não diagnosticadas não são presumidas corrigidas. [Flow #24](https://github.com/Joaomagh/credpay/actions/runs/37173081177)/[Scan #82](https://github.com/Joaomagh/credpay/actions/runs/37173081331) verdes. Busca limitada do log encontrou zero candidatos às formas pesquisadas de JSON financeiro, sem concluir B08.1. Hook/diff/UTF-8/revisão passaram.

**Entrega/limites:** retirado somente o par temporário após prova; asserção permanece no verify com todos os 279 cenários. Checks do SHA final exigidos antes do merge. Próximo B08.2d: concorrência do processador, cinco execuções/contexto compartilhado e red/green diretamente na suíte padrão114, sem duplicação em job de dez minutos. CI #156 levou 8m21s e registrou dez warnings próprios; timeout/falha de startup não serão red de lifecycle. Sem mudanças nos locks/contadores/cenários nem dependência da definição de FALHOU.

**Integração B08.2c:** [PR #111](https://github.com/Joaomagh/credpay/pull/111), merge `b6bf7ae`, depois de transações #176/Flow #25/Scan #83 verdes em `b258b26`. Suíte final279/2m50s, sem falhas/erros/skips; shutdown antes dos guards Concorrência/Atomicidade e duas referências PublicarOutbox, zero warnings de conexão fechada nessa execução. Revisão final sem bloqueante ou review remoto pendente.

### 9.58 Ciclo de vida da concorrência do processador — B08.2d

**Objetivo/aceite:** diagnosticar somente RegistrarProcessamentoConcorrenciaIntegrationTest. Cinco execuções (equivalentes, três divergências, rollback/recuperação) permanecem com UUIDs distintos, gates/locks reais e contadores originais. Capturar todos os pools no BeforeEach antes do reset; SAME_THREAD protege a lista sem alterar a disputa executada pelos dois workers. Guard antes de super.stop() exige lista presente, PG ativo e todos os pools fechados; finally preserva limpeza, marcador só nome/booleanos.

**Baseline/decisão:** [CI processador #156](https://github.com/Joaomagh/credpay/actions/runs/37158090999), `b95ca5b`, passou114/8m21s; concorrência passou5/14,53s. HikariPool-1 pertence a essa fixture, dez warnings sem shutdown registrado; outros pools2/3/5 dez cada. Red/green usam o mesmo `./mvnw --batch-mode --no-transfer-progress verify`, ordem padrão/workflow/timeout de dez minutos intactos. Sem par extra que duplicaria janela longa. A observação direta no stop prova lifecycle sem depender de warnings ou classe subsequente.

**Protocolo:** primeiro obter red exclusivo de pool aberto/PG ativo com os cinco cenários e demais testes verdes; timeout/startup/compilação não contam. Só então AFTER_CLASS para conservar contexto compartilhado, cinco capturas fechadas antes do stop e suíte114 verde. Sem produção/dependência/logger alterados nem correção automática de outras fixtures. Docker local indisponível; teste real pelo CI. Compilação red offline `-DskipTests test-compile` passou (23 fontes, 33,869s); red real registrado abaixo.

**Red observado B08.2d:** [CI processador #158](https://github.com/Joaomagh/credpay/actions/runs/37173766401), `8f6dbcc`, PR #112: cinco capturas do mesmo pool1 `closed=false postgresRunning=true`; única falha `todos os pools da concorrência do processador devem fechar antes do PostgreSQL` no teardown. Cinco cenários e todos os demais testes passaram: agregação115 com um erro de callback, zero skips, total8m12s. Dez warnings próprios, outros pools2/3/5 tiveram10/6/10; diferença de contagem não prova correção. [Flow #27](https://github.com/Joaomagh/credpay/actions/runs/37173766412)/[Scan #85](https://github.com/Joaomagh/credpay/actions/runs/37173766363) verdes. Revisão/diff/UTF-8/hook passaram.

**Correção mínima:** AFTER_CLASS fecha contexto compartilhado após as cinco execuções, antes do stop real; nenhuma mudança nos gates/locks/contadores. Compilação green offline passou (23 fontes, 9,274s), revisão sem bloqueante após corrigir frase obsoleta de red pendente.

**Green observado:** [CI processador #159](https://github.com/Joaomagh/credpay/actions/runs/37174286470), `be099cf`, passou114/8m16s, zero falhas/erros/skips. Cinco cenários passaram (19,83s); Shutdown completed precedeu as cinco capturas do mesmo pool1 `closed=true postgresRunning=true`. Zero warnings próprios versus dez no red #158/baseline #156. Outros pools2/3/5 ainda10/8/10; contagem menor no pool3 não prova correção. [Flow #28](https://github.com/Joaomagh/credpay/actions/runs/37174286461)/[Scan #86](https://github.com/Joaomagh/credpay/actions/runs/37174286463) verdes. Busca limitada do log encontrou zero candidatos às formas pesquisadas de JSON financeiro, sem concluir B08.1. Workflow/suíte/timeout intactos; sem teste extra ou logger suprimido. Hook/diff/UTF-8/revisão passaram; checks do SHA final exigidos antes do merge.

**Próximo refinado:** B08.3, instrumentação Mockito explícita apenas no fork Surefire. Dependency:tree offline nos dois módulos confirmou Mockito5.17.0/ByteBuddyAgent1.17.8/plugin dependency3.8.1. Controle antes com `-DargLine=-XX:-EnableDynamicAgentLoading` e testes existentes falhou exclusivamente ao inicializar inline mock maker: TransacaoCriadaListenerTest2 erros, PublicarOutboxServiceTest5 erros; logs ignorados em .local/b083-*-before.log. Não é red de negócio e nenhum POM foi alterado neste incremento. Depois, B07.1 refina imagens/startup na v1; o diagnóstico adicional B08.2e fica no backlog.

**Integração B08.2d:** [PR #112](https://github.com/Joaomagh/credpay/pull/112), merge `38cadc2`, após processador #160/Flow #29/Scan #87 verdes em `28333c1`. Final114/8m20s, sem falhas/erros/skips; shutdown antes das cinco capturas fechadas, zero warnings próprios. Outros pools2/3/5 ainda dez cada. Revisão final sem bloqueante/review remoto pendente. Topologia RabbitMQ levou cerca de370s em baseline/red/green; esses tempos são de teste, sem inferência de latência do produto.

### 9.59 Instrumentação Mockito explícita no fork de testes — B08.3

**Problema/baseline:** CI #156 registra self-attach/dynamic-agent warnings; Mockito5.17.0/ByteBuddyAgent1.17.8 já são transitivos de starter-test3.5.16. Dependency:tree offline confirmou ambos módulos e plugin dependency3.8.1; Surefire3.5.6 observado no CI #160. Nenhuma versão ou dependência muda. Configuração operacional não exige red artificial de negócio.

**Decisão/aceite:** [Mockito da versão](https://javadoc.io/static/org.mockito/mockito-core/5.17.0/org.mockito/org/mockito/Mockito.html#0.3) orienta agente no startup da JVM de teste. [dependency:properties3.8.1](https://maven.apache.org/plugins-archives/maven-dependency-plugin-3.8.1/properties-mojo.html) resolve caminho do JAR transitivo na fase initialize. POM de cada serviço usa argLine padrão vazio, substituição tardia `@{argLine}` e caminho do agente entre aspas, preservando argumentos adicionais. CI de cada módulo passa `-DargLine=-XX:-EnableDynamicAgentLoading`: mocks devem funcionar com anexação dinâmica impedida. Sem mudança de cenário/descoberta/timeout; suítes114/279 e Flow exigidos. Agente restrito ao fork Surefire; não configurar JAVA_TOOL_OPTIONS, manifest ou comando dos JARs reais.

**Controle antes/depois:** comandos offline `-Dtest=TransacaoCriadaListenerTest` e `-Dtest=PublicarOutboxServiceTest` com `-DargLine=-XX:-EnableDynamicAgentLoading` falharam antes exclusivamente na inicialização inline/self-attach (2/5 erros, sem skips). Após POM, mesmos comandos passaram2/5 (24,915s/17,476s), sem self-attach/dynamic-agent warnings. Logs .local/b083-*-before/after.log ignorados. São controles de configuração; não reds de negócio, sem novos testes redundantes.

**Verificação local:** verify offline passou75/JAR no processador (24,855s) e168/JAR em transações (22,584s), anexação dinâmica impedida. Zero self-attach/dynamic warnings; aviso CDS permanece (compartilhamento limitado após append no bootstrap classpath), sem supressão. Inspeção dos dois JARs encontrou zero entradas Mockito/byte-buddy-agent. XML/UTF-8/diff passaram; revisão de POMs/workflows sem bloqueante. CI real detalhado abaixo.

**CI do código em `75a052a`:** [processador #162](https://github.com/Joaomagh/credpay/actions/runs/37175878486) passou114/8m30s e [transações #178](https://github.com/Joaomagh/credpay/actions/runs/37175878493) passou279/3m00s, ambos com anexação dinâmica desativada, zero self-attach/dynamic-agent warnings e um aviso CDS cada. Processador: pool1 zero warnings, pools2/3/5 dez cada; transações zero warnings de conexão fechada nessa execução. [Flow #31](https://github.com/Joaomagh/credpay/actions/runs/37175878520) passou os quatro cenários reais (101,3s, Maven1m43s), sem esses warnings; [Scan #89](https://github.com/Joaomagh/credpay/actions/runs/37175878479) verde. O agente não entrou nos processos dos JARs. Revisão final sem bloqueantes; gates finais em df41c0c: processador #163/run37176507766 passou114/8m11s, transações #179/run37176507758 passou279/2m43s, Flow #32/run37176507692 passou4/2m02s e Scan #90/run37176507712 verde. Self-attach/dynamic0, CDS1 em cada módulo; pool1processador0 warnings e pools2/3/5 dez cada, transações0. PR #113 integrada em74ba2b2 após gates/revisão; sem reviews/threads pendentes.

**Falha entendida do seletor local:** primeira seleção de transações sem exclusão E2E executou168 verdes e incluiu FluxoCredPayE2E, cujo startup falhou exclusivamente por Docker indisponível (agregação169/1 erro, 28,326s). Seletor local corrigido exclui explicitamente FluxoCredPayE2E; nenhuma alteração de teste/CI para obter green. Verify padrão continua279 e workflow vertical continua quatro cenários reais. Comando corrigido em11; relatórios antigos em target não contam como falhas dessa execução.

**Limites:** não usar flag que habilite anexação dinâmica ou CDS-off para esconder warnings. IDE/execução Maven sem fork exigem configuração própria, fora deste incremento. Ausência de warning não substitui mocks funcionando e suítes reais; Docker local indisponível, integração pelo CI. Configuração não muda o runtime dos serviços.

### 9.60 Imagens executáveis e startup — B07.1

**Objetivo/aceite:** empacotar os dois JARs do mesmo checkout em imagens independentes e observar startup real non-root, HTTP200/status UP com banco e Rabbit, duas exchanges produtoras direct/duráveis e consumidores zero com flags false. Não mudar domínio, contratos ou regra de FALHOU; configuração operacional usa exceção de red do AGENTS.md, com smoke real obrigatório antes de integrar. Docker local indisponível não é red de negócio.

**Baseline/necessidade:** runtime Java21 necessário à plataforma prevista no plano. Eclipse Temurin oficial21.0.12.1_1-jre-jammy, índice f04fb34e053148344e83317976114ec3f37e4b830ec8bdab5a2fe3cecd7d010b e manifestamd64 8c2dddf1bb2a8455160f4e23080059de5003eddc5cb839130b177c6be0c2cfe0 verificados em2026-10-04. Versão/digest e fontes no runbook infra/images; primeira execução/download comprovada pelo Images CI #1 abaixo. Sem dependência Maven ou ferramenta instalada; PostgreSQL/Rabbit/Testcontainers mantêm baselines atuais.

**Decisão mínima:** Dockerfile por serviço copia JAR exato0.0.1-SNAPSHOT, USER10001:10001, ENTRYPOINT exec Java e CMD vazio; sem Maven/RUN/download no build derivado. Dockerignore permite somente Dockerfile/target/JAR exato, sem fontes/configuração local. Atualização da versão exige atualizar ambos caminhos, evitando wildcard que selecione artefato antigo. Workflow novo contents:read/actions fixadas/cache Maven/timeout15, prepara artefatos e constrói imagens locais com SHA do checkout, sem publicação registry. Os verifies completos/Flow permanecem; -DskipTests package apenas prepara o job dedicado.

**Smoke escrito:** ImagensCredPayE2E fora da descoberta padrão e explicitamente selecionado. Rejeita tag inválida e desabilita pull dos apps; bancos próprios/aliases internos/broker, credenciais fictícias explícitas, Rabbit health ligado/flags false. Espera HTTP200/JSON UP, confere id-u/Config.User/mounts efetivos vazios/privilegedfalse, exchanges e consumidores. Network primeiro no try, apps por último/start dentro: cleanup apps antes de infra/rede inclusive falha parcial. Não há mounts ou socket nos apps, imports Java do outro serviço, política consumidora ou transação financeira no smoke. Marcadores de evidência fixos sem dados/credenciais; não publicar inspect/env/logs integrais.

**Verificação local:** compile offline32 fontes de teste passou em11,957s; verify168 de transações/JAR com seletor sem infraestrutura !*E2E passou em37,598s, sem falhas/erros/skips e dinâmica impedida. Após revisão, resposta do broker exige array não nulo e dockerignore exclui filhos de target antes de reincluir JAR exato; recompilação32 passou em24,759s. UTF-8/diff/revisão passaram, sem bloqueantes para primeiro CI. Todos os cinco gates do primeiro SHA verdes; gates do commit documental final ainda necessários. Seletor local exclui ambos E2E, sem alterar descoberta padrão279/Flow4 ou reduzir gates. Build/run smoke real não foi executado localmente; Docker indisponível.

**Primeiro smoke real em `0040995`:** [Images CI #1](https://github.com/Joaomagh/credpay/actions/runs/37177360363), job111362666814, construiu as duas imagens a partir do checkout de merge da PR (`github.sha=1680889222c2e608e746c807533b99df77543b02`), com mesmo runtime/digest e dois JARs próprios. Contextos58,45/58,43MB; imagens locais sha256:6dc147d76e7b864a9ba1c2607a3e63731e2596fb7855fd0343e4b5eaaec1e03d e sha256:096891e95c8be032a2145199665615de1a6e6380fef83d9bd0bcaf9f002e0237. Smoke1/26,26s (Maven27,892s), falhas/erros/skips0: ambos UID10001/mounts0/privilegedfalse/healthUP, exchanges direct/duráveis/consumidores0. Sem self-attach/dynamic/CDS ou warnings de conexão fechada. Preparação Maven4,589s/3,071s apenas empacotou; verifies completos continuam obrigatórios. Digest identifica runtime/artefato observado, sem promessa de build byte-a-byte reproduzível ou publicação registry. CI real demonstrou startup; não executado localmente.

**Gates do primeiro SHA `0040995`:** processador #165/run37177360312 passou114/8m26s, transações #181/run37177360339 passou279/2m22s, Flow #34/run37177360462 passou4/2m07s, Images #1 e Scan #92/run37177360351 verdes. Sem skips/falhas/erros; self-attach/dynamic0, CDS1 em cada módulo. Pool1processador0 warnings, pools2/3/5 10/9/10; transações0. Contagem9 não prova correção do pool3. Triagem limitada do log Images #1 não encontrou os formatos pesquisados de chave privada/tokens GitHub/OpenAI/AWS/JSON financeiro; artifacts desse run total_count0. Não encerra auditoria histórica B08.1. Revisão final sem pendências; gates finais e3fb345: processador #166/run37250651514 passou114/8m17s, transações #182/run37250651521 passou279/2m40s, Flow #35/run37250651536 passou4/1m41s, Images #2/run37250651516 passou1/36,15s (Maven38,464s) e Scan #93/run37250651613 verde. Apps UID10001/mounts0/privilegedfalse/healthUP, exchanges/consumidores0 novamente; self-attach/dynamic0/CDS1 em módulos, warnings processador0/10/6/10 nos pools1/2/3/5 e transações0. PR #114 integrada em4d967b3 após revisão/gates; menor contagem no pool3 não significa correção.

**Limites/próximo:** esse incremento não prova POST→GET nas imagens nem provisiona políticas/consumidores; não conclui B07/Compose/Kubernetes. Base/daemon/runner permanecem confiados; bridge não é allowlist e não comprova AI-Jail. Atualizações/vulnerabilidades de imagem exigem incremento próprio; nenhum scanner novo ou destino externo presumido. Próximo slice B07.2 deve provar preparação opt-in nas imagens antes do fluxo financeiro.

### 9.61 Preparação opt-in e consumidores nas imagens — B07.2

**Objetivo/aceite:** ampliar o mesmo smoke para três fases mantendo dois bancos e broker. Primeiro flags false/exchanges produtoras/zero filas e consumidores; depois topologias true/listeners e publicação false, importar políticas existentes e conferir recursos efetivos sem consumo; somente então opt-in completo e dois consumidores exatos/ack obrigatório/prefetch10/1, bancos próprios. Não mudar regra de negócio/contrato/produção, imagem, baseline ou dependência. Caracterização/configuração operacional sem red artificial; controles desligado→preparado→ativo devem ser observados nos containers reais.

**Decisão:** apps novos em try interno por fase, registrados antes do start/cleanup reverso antes da próxima fase; infra/rede somente no try externo. Mesmo SHA/duas imagens locais com pull desativado, UID/mounts/privileged/health conferidos em todas as fases. Arquivos de políticas copiados somente para broker descartável, importados após declarações; quorum/durable/argumentos exatos/policy/operator vazia/definições efetivas/flag stream_queue/exchanges/bindings conferidos contra artefatos versionados. As definições incluem at-least-once, overflow reject-publish e caps10000/1000 já existentes. Não sobrescrever política de ambiente externo.

**Prontidão:** health precede listeners possíveis; polling do broker limitado10s exige dois consumidores das entradas, nenhum na DLQ, ack e prefetch atuais. JDBC somente lê schemas próprios/cross-schema ausente, sem resultado financeiro fabricado. Timeout existente5min/job15 preservado; baseline smoke anterior36,15s, medir três fases no CI antes de ajustar limite. Não encurtar verificações. Filtros Images agora incluem infra/rabbitmq/** porque o smoke usa os artefatos; módulo/processador/Flow e demais filtros permanecem.

**Verificação local:** compilação32 fontes offline passou em10,469s. Revisão/UTF-8/diff passaram sem bloqueantes; quatro gates iniciais verdes, repetir no SHA documental final. Processor verify114 não dispara por filtro se somente harness de transações/workflowImages/docs mudam; última evidência #166, produção intacta. WorkflowImages reempacota e executa o processador real; isso não substitui o verify quando o módulo for alterado. Sem Docker local, prova de execução via CI.

**Primeira prova em `d6026d4`:** [Images CI #4](https://github.com/Joaomagh/credpay/actions/runs/37251745556), job111580620216, passou um smoke48,23s (Maven49,917s), zero falhas/erros/skips. Marcadores das três fases: exchanges produtoras/filas0/consumidores0 → quatro filas quorum/políticas e bindings efetivos/consumidores0 → consumidores2/ack obrigatório/prefetch10/1/bancos próprios. Os seis startups confirmaram UID10001/mounts0/privilegedfalse/healthUP. Nenhum self-attach/dynamic/CDS/warning de conexão fechada no log do job; não inspeciona logs completos dos apps. Preparação Maven4,418s/3,139s só empacotou. Timeout5min/job15 preservado após medição; Todos os gates iniciais d6026d4 verdes: transações #184/run37251745573 passou279/2m41s, Flow #37/run37251745545 passou4/2m09s e Scan #95/run37251745546 verde, junto de Images #4. Logs: self-attach/dynamic0 em todos, CDS1 somente transações, warnings de conexão fechada0 nos três jobs inspecionados. Revisão final sem pendências; gates finais3085324: Images #5/run37252054661 passou1/65,38s (Maven1m07s), transações #185/run37252054587 passou279/2m13s, Flow #38/run37252054590 passou4/2m06s e Scan #96/run37252054644 verde. Seis UID/mounts/health e três fases novamente; logs self-attach/dynamic0, CDS1 somente transações, warnings de conexão fechada0. PR #115 integrada em e7388be após todos os gates/revisão, reviews/threads vazios.

**Limites/próximo:** não envia POST/evento financeiro e não afirma POST→GET nas imagens. Depois deste aceite, B07.3 cobre AP/REJ e replay pelas imagens, antes de Compose. FALHOU depende de regra Navigator, sem bloquear preparação atual; sem publicação externa, AI-Jail ou allowlist de egress.

### 9.62 Fluxo financeiro e replay do POST nas imagens — B07.3

**Objetivo/aceite:** caracterizar o fluxo já implementado nos dois JARs agora empacotados nas imagens, sem comportamento novo de produção, alteração de wiring/contrato/dependência ou red artificial de negócio. Após três fases conferidas, dois casos sequenciais50.000/150.000 BRL e limite100.00 devem nascer PENDENTE e alcançar GET APROVADA/REJEITADA. HTTP somente pelo app de transações; processador decide de fato, sem evento/resultado fabricado ou SQL de escrita.

**Prova escrita:** POST201/UUID/Location, GET final preservando identidade/valor/moeda, polling separado das duas outboxes publicadas. JDBC lê decisão/duas intenções/histórico e exige unicidade nas cinco tabelas, causa/correlação/eventId/outputEventId, resultado/limite/origem, epoch/nanos da entrada e saída, instante confirmado da decisão, decimal textual e escala3 nos dois bancos. Filas ready/unacked vazias e contagens presentes/válidas; nenhum fallback de campo ausente para zero.

**Replay:** snapshot completo dos cinco conjuntos persistidos somente após convergência/publicação/filas vazias. POST com mesma chave e decimal de escala equivalente conserva corpo e Location originais PENDENTE, GET final e snapshot integral; aguardar filas vazias antes do próximo caso/cleanup. Snapshots não são uma transação distribuída: ambiente isolado está sem novos produtores e publicações observadas já terminaram. Preserva as três fases/non-root/cleanup/schemas próprios; continua um smoke dedicado e dois casos dentro dele, sem inflar contagem para dois testes.

**Diagnóstico:** mensagens fixas em assert de JSON/map/valor/snapshot; parser JSON falha observavelmente omitindo conteúdo/cause que poderia incluir corpo. Marcadores imprimem somente estado, contagens e conclusão, sem IDs/valor/payload/credenciais. HTTP connect2s/request3s, GET20s/outboxes10s/filas10s, teste5min/job15 preservados e medir no CI. Não copiar recuperação ou republicação do harness JAR, nem criar framework.

**Documentação corrigida:** seção6 mantinha anotações antigas de consumidores planejados apesar dos fatos B04/B05 e dos gates reais. Corrigidas para consumo idempotente/ack após commit/estado e histórico atômicos, com referências às evidências; nenhum campo/semântica do contrato muda. Histórico dos incrementos anteriores permanece.

**Verificação:** compilação offline32 passou6,921s e8,213s após guards de escala/instante/contagens; revisão sem bloqueantes, UTF-8/diff verdes. Primeiro SHA791f8d3: [Images #7](https://github.com/Joaomagh/credpay/actions/runs/37253250486) smoke1/75,84s/Maven1m18 confirmou AP/REJ, duas publicações/histórico/replay em cada caso; [transações #187](https://github.com/Joaomagh/credpay/actions/runs/37253250532) verify279/2m38, [Flow #40](https://github.com/Joaomagh/credpay/actions/runs/37253250577) quatro casos/2m05 e Scan #98 verdes. Transações self/dynamic0, CDS1 visível, warnings Hikari fechada0; smoke/Flow self/dynamic/CDS0. Final92be78a: Images #8/run37253577427 smoke1/80,13s, transações #188/run37253577496 verify279/2m12, Flow #41/run37253577433 quatro casos/2m03 e Scan #99 verdes; mesmos marcadores/limites, revisão sem pendências. PR #116 integrada em37999c4. Docker local indisponível; prova financeira das imagens é do CI real. Processor verify114 permanece baseline#166, filtro não disparou/produção intacta. Próximo Compose depende da integração; FALHOU aguarda regra Navigator. Não comprova reentrega/reinício/DLQ recovery nas imagens (existem nos JARs), HA, Kubernetes, publicação externa ou sandbox/egress.

### 9.63 Ambiente Compose com preparação e persistência — B07.4

**Objetivo/aceite:** configuração operacional do mesmo fluxo, cinco serviços/três volumes próprios, preparo antes de opt-in e HTTP AP/REJ/replay. Down sem excluir volumes, novo preparo/ativação e GET/POST originais preservados. Sem main/dependência/contrato novo ou red artificial de negócio; execução real do roteiro obrigatório no CI. Docker local continua indisponível.

**Desenho:** mesmos digests Java/PG17.11/Rabbit4.3.5 e JARs do SHA, apps locais pull_policy never/UID10001/sem mounts/cap_drop ALL/no-new-privileges. Dois bancos separados, portas só HTTP/loopback; broker hostname rabbit/nodename rabbit@rabbit/volume próprio. Credenciais fictícias no .env.example, .env ignorada; inicialização de volume não atualiza usuário/senha por troca de env. Config resolvida/inspect ficam somente em memória, nunca impressos.

**Roteiro:** PowerShell existente, Compose stop somente apps antes de preparar infra; service_healthy e up --wait, health HTTP/JSON UP/UID/mounts. Flags false antes das exchanges; topologia true com consumidor/publicação false; políticas existentes ausentes/idênticas importadas, conflito/operator policy interrompe antes da importação. Conferir quatro filas/argumentos/políticas efetivas/flag/exchanges/bindings e consumidores zero; só então recriar apps com opt-in, exigir duas entradas/ack/prefetch10/1. Prepare/Activate/Smoke em falha tentam parar apps sem remover dados; erro de stop visível. Não apagar ou esconder conflito para ativar.

**Prova escrita:** Demo cria dois exemplos fictícios e confere POST201/PENDENTE/UUID/Location, GET final/id/valor/moeda e replay da resposta original. Smoke recusa projeto já existente, conserva três volumes em down/up e compara GET/replay dos mesmos dois registros. Prova SQL completa fica no Images smoke, falhas/reentrega nos quatro casos Flow; não duplicar matriz. Job15min, waits limitados e cleanup always somente do projeto CI exclusivo por run/attempt; não oferece remoção de volume local ou prune.

**Baseline/fonte:** PowerShell7.6.5 e Compose2.39.4-desktop.1 disponíveis localmente, config --quiet passou sem daemon; runner deve registrar versões antes de executar. Nenhuma instalação ou dependência adicionada. Curl vem do [runtime já aprovado](https://github.com/adoptium/containers/blob/47683eb1fa1b9576fe9d346f25e4158a5bbabf03/21/jre/ubuntu/jammy/Dockerfile), healthcheck real comprovado no Compose CI #2 abaixo. Referências [ordem/readiness](https://docs.docker.com/compose/how-tos/startup-order/), [services/pull_policy](https://docs.docker.com/reference/compose-file/services/) e [preservação no down](https://docs.docker.com/reference/cli/docker/compose/down/). Parser PowerShell sem erros, config --quiet e inspeção restrita cinco serviços/três mounts próprios/apps sem mounts, UTF-8/diff e revisão pré-CI sem bloqueantes. Revisão identificou list_policies.definition como texto JSON na [fonte Rabbit4.3.5](https://github.com/rabbitmq/rabbitmq-server/blob/v4.3.5/deps/rabbit/src/rabbit_policy.erl); somente esse campo é normalizado antes da comparação, definição efetiva da fila segue objeto. CI real confirmado abaixo; app non-root não comprova sandbox/egress. Não é prova de crash, HA ou implantação externa; próximo Kubernetes local/probes/observabilidade.

**Primeira execução/diagnóstico:** Compose CI #1/run37254691614, SHA695ce59, registrou PowerShell7.6.6/Compose2.38.2, packages/build verdes e falhou no JSON antes do primeiro marcador de apps; cleanup do projeto passou. Hipótese isolada com HTTP real loopback e mídia application/vnd.spring-boot.actuator.v3+json: Invoke-WebRequest retornou Byte[], conversão implícita string produziu números separados e parser falhou; decodificação UTF-8 conservou statusUP. Helper Json extraído sem alterar comportamento: controle check-json falhou na entrada byte pelo mesmo motivo, após texto válido; correção mínima aceita string ou decodifica bytes com UTF-8 estrito, controle ficou verde e rejeita JSON/UTF-8 inválidos com mensagem fixa. Sem payload de app exposto, sem truncar teste/timeout; prova Compose completa deve ser repetida. Controle passa a rodar no workflow; marca somente tipo CLR do health para confirmar fronteira real.

**Green real:** [Compose #2](https://github.com/Joaomagh/credpay/actions/runs/37255146642), SHA8891d32, executou controle JSON, duas sequências de três fases (12 startups/healthByte[]/UID/mounts), políticas exatas, dois consumidores/ack/prefetch, AP/REJ e replay. Roteiro167,922s até marcador final; down/up conservou três volumes e GET/POST dos mesmos dois registros, cleanup CI passou. Scan #102 verde, nenhum self/dynamic/CDS no job. Sem alteração de código/dependência dos serviços: suites/Images/Flow intactos na baseline PR #116, filtros não disparam aqui. Revisão do fix sem bloqueantes; documentos finais exigem CI/Scan do último SHA antes de integrar. Prova somente CI, sem reduzir limites ou suprimir erros.

**Gates finais e integração de B07.4:** [Compose #3](https://github.com/Joaomagh/credpay/actions/runs/37255526278), SHA `1e681c6`, repetiu o roteiro completo em 169,136 s; Scan #103 verde, revisão assistida sem pendência e zero reviews/threads pendentes. PR #117 integrada em `3e89218` após checks do SHA final. Docker Linux local continua indisponível; reprodução demonstrada no CI.

### 9.65 Ciclo de vida da fixture de outbox do processador — B08.2e

**Objetivo/aceite:** a fixture PublicarOutboxProcessamento deve fechar todos os pools capturados antes de parar seu PostgreSQL, conservando os quatro cenários existentes de health/publicação/recuperação/duplicata após falha de marcação. Baseline processador #156 registra dez warnings no pool 2; zero warnings isolado não comprova lifecycle correto.

**Red preparado:** captura de HikariDataSource antes do reset/SQL de cada método; SAME_THREAD conserva a lista. Subclasse local do container observa pools no stop real com PostgreSQL ainda ativo, exige fechamento e sempre chama super.stop em finally. Não fechar pools manualmente no guard nem adicionar DirtiesContext antes do red observado. Cenários, payload/eventId, filas em finally, scheduler PT1H, imagens, produção e workflow permanecem intactos. Compilação offline test-compile passou 23 fontes em 21,910 s; revisão assistida sem bloqueantes. Docker Linux local indisponível; executar verify padrão no CI e exigir falha exclusiva do teardown com quatro cenários verdes. Red ainda não observado; não é aceite.

**Frente pausada por autoridade:** proposta Kubernetes permanece na PR #118 em rascunho, workflow fora de .github/workflows e Scan #105 verde em 9a885cb. Exceção específica para node e componentes internos padrão no CI foi solicitada ao Navigator; nenhuma execução privilegiada autorizada. B08.2e é o único incremento de implementação ativo enquanto essa decisão está pendente.

**Red observado:** [processador #168](https://github.com/Joaomagh/credpay/actions/runs/37257752728), SHA `0dce46e`, quatro capturas do HikariPool-2 com closed=false/postgresRunning=true; falha exclusiva no teardown exigindo pools fechados antes do PostgreSQL. A classe agrega quatro métodos verdes e uma falha de callback (5/Failures1/Errors0); o resumo Surefire agrega 115 execuções, 114 cenários verdes e um erro de callback, zero skips. Verify terminou em 8m12s; dez warnings próprios e dez em cada pool 3/5, sem esconder os demais. Imagens #10 passou smoke 1/74,59 s; Flow #43 passou quatro casos/2m02s, Compose #5 confirmou persistência e Scan #106 verde no mesmo SHA. Após observar esse red, adicionada somente DirtiesContext AFTER_CLASS para fechar o contexto compartilhado depois dos quatro métodos e antes do stop. Green real211f30f/Flow84/run38019765157:6 casos,0 falhas/erros/skips,2m16; marcadores returned e recuperação do evento original/uniquidade em ambos publicadores, warnings Hikari/agente dinâmico0. Estrutura final10,785s/Checkstyle0; revisão de JSON seguro tratada. Inventory40/run38019765167 conserva quatro relatórios79/222 e os mesmos três CVEs; artifact11657723564/checkout6f245699dedba1f4db88268a55814a444eff5563. Gates finais completos ainda necessários.

**Green observado:** [processador #169](https://github.com/Joaomagh/credpay/actions/runs/37258595246), SHA `e39d453`, passou 114 testes/JAR em 8m12s, zero falhas/erros/skips. Shutdown completed do HikariPool-2 precedeu as quatro referências closed=true/postgresRunning=true; quatro cenários da fixture verdes em 8,650 s. Zero warnings próprios versus dez no red; pools 3/5 ainda nove/dez, sem correção inferida deles. Self-attach/dynamic zero, CDS 1 visível. [Flow #44](https://github.com/Joaomagh/credpay/actions/runs/37258595251) passou quatro casos/1m56s; [Images #11](https://github.com/Joaomagh/credpay/actions/runs/37258595184) smoke 1/141,0 s; [Compose #6](https://github.com/Joaomagh/credpay/actions/runs/37258595220) conservou três volumes/GET final/POST original; Scan #107 verde. Compilação green offline 23 fontes/17,828 s, revisão assistida e diff/UTF-8 verdes. Sem mudança de negócio, dependência, contrato ou timeout; próximos gates devem ser do SHA final documental antes de integrar PR #119.

**Gates finais de B08.2e:** SHA `a08faf7`: processador #170 passou 114/JAR em 8m25s; shutdown precedeu quatro referências closed=true/PG ativo, zero warnings do pool 2, pools 3/5 dez cada e CDS 1. Images #12 passou smoke 1/70,60 s; Flow #45 passou quatro casos/2m06s; Compose #7 preservou dados/volumes; Scan #108 verde. Revisão assistida sem bloqueantes e reviews/threads vazios na conferência. Em 2026-10-08, API pública confirmou cinco checks verdes e PR #119 ainda aberta/em rascunho. Conector GitHub de escrita não disponível nesta execução e gh ausente; não contornar gates via push direto em main. Integração pendente; B08.4 usa branch separada sobre esse SHA validado, não pressupõe merge.

**Integração:** após autenticação no navegador interno em 2026-10-08, cinco checks do SHA final e ausência de reviews/comentários de revisão reconferidos. PR #119 concluída em `d9a331f0896ebd0c4b7053a5e9bd5a7e667eae73`, com mensagem de merge descritiva. Nenhuma proteção ou falha de CI contornada.

### 9.66 Gate mínimo Checkstyle — B08.4

**Necessidade/baseline:** plano §4 prevê Checkstyle e ainda não havia gate automático. Baseline proposta já registrada em B08.4 antes da resolução: plugin Maven 3.6.0 e engine 14.3.0 explícito, Java 21. Fontes oficiais e comandos no [runbook](config/checkstyle/README.md). Ferramentas apenas de build, sem alteração de dependências de produção. Engine declara runtime Java 21 e sintaxe até Java 25; configuração verifica somente Java principal/testes, exclui resources, executa em validate. Regras: IllegalImport internos JDK, AvoidStarImport, UnusedImports, FileTabCharacter e NewlineAtEndOfFile; LF/CRLF, sem reformatação geral/supressões.

**Verificação:** validate passou com zero violações nos dois módulos (processador 7,980 s/transações 4,091 s). Sete controles isolados passaram: record/text block/pattern switch Java 21 válidos em LF/CRLF; cinco violações rejeitadas com diagnóstico específico. Roteiro parametrizado por módulo copia seu plugin real para POM temporário em .local; nenhum arquivo Java de produção/teste alterado neste incremento. Primeira execução do controle falhou antes do checker porque OuterXml inseriu xmlns no plugin, rejeitado pelo parser Maven. Removido somente o namespace redundante no fragmento que herda o namespace do projeto; controles repetidos verdes. Falha de POM não foi usada como red de regra/negócio. Configuração operacional não exige red artificial de negócio.

**Regressão local:** verify offline com os seletores sem infraestrutura documentados passou 75 testes/JAR no processador (20,406 s) e 168/JAR em transações (26,048 s), zero falhas/erros/skips e zero violações. Ambos JARs têm zero entradas Checkstyle/maven-checkstyle em BOOT-INF/lib. Revisão assistida sem bloqueantes; parser/UTF-8/diff verdes. Aviso CDS permanece visível uma vez por módulo, sem self-attach/dynamic. Suíte completa com PostgreSQL/RabbitMQ e CI do incremento ainda pendentes; Docker local não substituído por skips automáticos. Workflows dos dois módulos incluem os controles e filtros config/checkstyle, mantendo verify/timeout. Sem análise de vulnerabilidades concluída ou avanço antecipado no percentual global.

**Publicação:** PR #120 criada em 2026-10-08 no SHA cb354e8, branch `chore/b08-4-checkstyle`, com diferença exclusiva do incremento contra main após integrar PR #119. Seis workflows iniciados (transações #190, processador #172, Flow #47, Images #14, Compose #9 e Scan #110). Resultados/integração ainda pendentes. Branch remota antiga preservada, sem exclusão ou reescrita.

**Falha operacional do CI — 2026-10-08:** PR #120 (`chore/b08-4-checkstyle`), processador #172 e transações #190 rejeitaram a etapa de controles, embora os sete markers estivessem verdes. Shell pwsh padrão propaga LASTEXITCODE do último Maven negativo esperado ([contrato oficial](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax)). Reprodutor local com o mesmo epílogo do shell confirmou sete controles corretos/código 1 antes da mudança. Acrescentado exit 0 exclusivamente depois de todos os critérios: green local sete controles/código 0. Throw continua abortando em falha inesperada. Revisão sem bloqueantes; sem alteração de negócio/Java, não red artificial. CI corrigido ainda precisa executar. PR #119 já integrada em d9a331f; autenticação restabelecida. Roteiro e preferência de apresentação estão na PR #121 separada.

### 9.67 Roteiro de demonstração e apresentação — B08.5

Em 2026-10-08, [docs/DEMO.md](docs/DEMO.md) reúne preparo/ativação do Compose, fluxo fictício, recuperação no broker descartável, explicação de aproximadamente três minutos e seis perguntas com referências de código/evidências. README corrige o roadmap para os experimentos e entregas já comprovados. Não altera comportamento, dependências ou infraestrutura; não executa a demo local nem comprova o aprendizado de João. Engine local, observabilidade, Kubernetes, sandbox e regra FALHOU mantêm seus limites documentados. Percentual global segue estimado em 65% concluído/35% restante.

Preferência de João registrada em AGENTS.md: nomes e textos públicos centrados no projeto, sem inclusão espontânea de marcas de ferramentas de IA; novas branches descritivas. Branch local renomeada para `docs/b08-5-demo-closeout`. Histórico e referências de branches existentes preservados. A preferência aplica-se a chats que leiam o repositório, sem promessa de memória global.

Verificação documental: referências locais/UTF-8 passaram; git diff --check sem erros (aviso de normalização LF/CRLF do checkout). Revisão documental sem bloqueantes; precisão ajustada para atribuir persistência após down/up ao Compose. Sem alteração de runtime, não exige red artificial ou repetição de suítes de negócio. Gates de CI/integração de B08.4 e PR #119 continuam independentes; não presumir integração por escrever o roteiro.

### 9.68 Inventário de vulnerabilidades dos apps — B08.6a

**Objetivo/baseline:** análise prevista no plano §4. Baseline registrada antes de resolver Trivy 0.75.0 Linux amd64/checksum e upload-artifact fixado; fontes e escopo no [runbook](infra/security/README.md). Workflow empacota dois JARs Java 21 do mesmo checkout, constrói imagens existentes e registra SHA/hashes/IDs/arquitetura. Scanner lê tars, sem socket. Download explícito das duas bases seguido de scans sem atualização durante os quatro alvos; versões/datas registradas não congelam bases entre execuções. Rede CI não comprova allowlist/sandbox.

**Controles locais:** `./infra/security/check-reports.ps1` passou nove controles: inventário válido preserva quatro alvos/metadados/contagens e exclui ambiente; vazio, biblioteca ausente, OS ausente, base ausente, SHA inválido, imagem inválida, relatório de imagem trocado e severidade desconhecida são rejeitados antes da publicação. Primeiro comando interrompido pelo parser PowerShell devido a interpolação de variável antes de dois-pontos; delimitador corrigido e controles repetidos com código 0. Configuração operacional sem red artificial de negócio. CI real e revisão ainda pendentes; não atribuir às fixtures cobertura dos JARs reais.

**Publicação/limites:** somente campos selecionados de pacotes/achados e manifestos; sem tars, env, histórico da imagem ou JSON bruto. Artefatos por sete dias. Achados HIGH/CRITICAL são exibidos para triagem, sem ignore-unfixed/supressões; inventário não é aprovação de segurança. B08.6b trata aplicabilidade, correção e política de bloqueio. Escopo exclui PostgreSQL/RabbitMQ/build/Kubernetes. Docker local indisponível; nenhum comportamento Java alterado.

**Primeiro CI:** Inventory #1/run37842648059 falhou por relatório transacoes-jar vazio; quatro processos retornaram 0, mas o validador interrompeu antes do upload. Imagens reconheceram Java/143 pacotes Ubuntu, enquanto o comando fs encontrou zero arquivos Java. Fonte oficial Trivy0.75.0 pkg/commands/artifact/run.go confirma que ScanFilesystem desabilita TypeIndividualPkgs; para JAR empacotado usar rootfs no diretório isolado contendo somente app.jar, preservando checks de cobertura. Não reduzir o aceite. Correção/revisão/novo CI pendentes.
**CI corrigido:** Inventory #2/run37843133113 e Secret Scan #119/run37843132953 verdes no head e947fb7. Checkout de merge 3ae9d97b: 71 pacotes por JAR/214 por imagem (143 OS); nove controles Linux passaram, quatro relatórios íntegros publicados/6 arquivos/11.4 KB. Cada JAR: LOW1/MEDIUM12/HIGH10/CRITICAL5; cada imagem: LOW22/MEDIUM27/HIGH11/CRITICAL5; UNKNOWN0. Não somar como achados únicos. Triagem inicial e ações pendentes em infra/security/TRIAGE.md; segurança não aprovada. Revisão final/integração pendentes.

**Integrações anteriores confirmadas em 2026-10-08:** B08.4 PR #120 merge `3c8888d`, seis checks verdes no SHA `32ccb91` (Processing #174, Transactions #192, Flow #49, Images #16, Compose #11, Scan #113). B08.5 PR #121 merge `307d160`, Scan #115 verde em `0d6b537`, revisão documental concluída. Ensaio de João permanece pendente; estimativa global 65% concluído/35% restante.

### 9.69 Atualização compatível do Tomcat — B08.6b.1

Baseline anterior: Inventory #3, três CRITICAL Tomcat10.1.55 (CVE-2026-65182/65905/68525). [Apache](https://tomcat.apache.org/security-10) informa que10.1.58 não foi publicada após votação;10.1.59 inclui aquelas correções e10.1.60 correções posteriores. Maven Central confirmou10.1.60 e Boot3.5.16 como último3.5 antes da resolução. Necessidade/baseline registrada em backlog antes de baixar dependências. Propriedade tomcat.version10.1.60 nos dois POMs preserva gerenciamento do parent, Boot3/Java21 e linha10.1; sem dependência/abstração nova ou alteração de negócio.

Verify local com seletores sem infraestrutura (comandos na seção11) passou transações168/1m09s e processador75/1m02s, zero falhas/erros/skips. Ambos JARs contêm somente core/EL/WebSocket10.1.60 alinhados. Logs ignorados em .local/evidence/b086b-*-verify.log; Checkstyle passou e CDS permanece visível. Configuração de dependências sem red artificial de negócio; inventário anterior é baseline de achados, não um teste de exploração. As sete verificações do código a7972fb passaram, incluindo as integrações reais; a indisponibilidade do engine local não reduziu os aceites.

**Scan da correção:** Inventory #5/run37844620033 verde em a7972fb (checkout de merge0a746a28): cobertura preservada71/JAR214/imagem, CRITICAL5→2 em cada alvo, HIGH10/JAR11/imagem mantidos. Os dois CRITICAL restantes no JAR de transações são Spring47884/47890; nenhum Tomcat CRITICAL na saída selecionada. Flow #51, Images #18, Compose #13 e Scan #122 verdes; Transações #194 e Processador #176 também verdes, concluindo as sete verificações do código. Revisão final sem bloqueante; integração aguarda checks dos registros documentais. Artefato selecionado sha2562192b082aba574d994e587aed7a40578ee339115d31298483485bee9432a5a79. Aviso CI: ubuntu-latest migrará para Ubuntu26 a partir de19/10; não é erro ou baseline fixa do runner.

B08.6a integrada na PR #122/8007dfa após Inventory #3/run37843707080 e Scan #120/run37843707085 verdes em4beab86. Triagem parcial registrada, demais HIGH/CRITICAL preservados; sandbox, Kubernetes, FALHOU e ensaio pendentes.

### 9.70 Explicação do produto e direção FALHOU — B08.5b

João solicitou explicar o que é o CredPay, problemas resolvidos, escolhas e propósito antes de continuar. `docs/ENTENDA_O_CREDPAY.md` apresenta API/simulação fictícia, exemplo BRL50/150 com limite100 por transação (não saldo), fluxo assíncrono, falhas/soluções e tecnologias/motivos. README e demo apontam o documento. Estimativa ponderada permanece aproximadamente65%/35% com etapas do backlog; não conta PRs nem promete prazo. Documento revisado não comprova aprendizado: ensaio e execução por João continuam necessários.

Na resposta de 2026-10-08, João aprovou a direção recomendada: esgotamento de retry mantém PENDENTE recuperável; FALHOU é terminal após confirmação de falha técnica irrecuperável. Definir mecanismo/autoridade, condições/evidências e testes antes de implementar. Este incremento não adiciona endpoint, migration, estado ao enum ou transição de negócio; referências atuais deixam de chamar a direção de produto de pendente, registros históricos permanecem.

B08.6b.1 integrado na PR #123/175e139 após sete checks finais verdes em2cece9b: Transações #195, Processador #177, Flow #52, Images #19, Compose #14, Inventory #6 e Scan #123. Revisão final sem bloqueante. Redução observada e demais riscos em §9.69/triagem; nenhuma aprovação global de segurança.

Validação documental: UTF-8 estrito, links locais, git diff --check e revisão de fatos/limites. Sem novo comportamento/dependência, não exige red artificial nem reexecução das suítes pelos filtros da PR isolada; Secret Scan segue obrigatório antes de integrar.

### 9.71 Jackson compatível — B08.6b.2

Baseline registrada no backlog antes da resolução: Jackson core/databind 2.21.4 com cinco HIGH (CVE-2026-89407/89425/68497/91776/91777). Advisories FasterXML e BOM publicado conferidos; propriedade jackson-bom.version 2.21.7 nos dois POMs mantém Boot 3.5.16/Java 21 e a linha 2.21. Annotations 2.21 é a versão prevista no BOM; não forçar 2.21.7 nesse módulo. Sem alteração de Java, contratos, dependência nova de aplicação ou supressão. Revisão da proposta sem bloqueante.

Verify local com os seletores sem infraestrutura da seção 11 e -DargLine=-XX:-EnableDynamicAgentLoading passou: transações 168 testes/32,498s; processador 75/29,663s; zero falhas/erros/skips. Ambos JARs conferidos com ZipFile contêm core/databind, datatype-jdk8/jsr310, module-parameter-names e dataformat-toml 2.21.7, annotations 2.21; nenhuma outra versão Jackson empacotada. Checkstyle passou; um aviso CDS por módulo, zero avisos de agente dinâmico. Logs ignorados em .local/evidence/b086b-jackson-*-verify.log. Atualização operacional usa regressão existente, sem red artificial de negócio ou alegação de reprodução das cinco explorações.

Preparação inicial aguardou integrações PostgreSQL/RabbitMQ reais, Flow/Images/Compose/Scan e inventário comparando os cinco IDs nos quatro alvos. Docker local segue indisponível; não reduzir aceite ou encerrar a triagem geral. PR #124/5b105d5 integrada após Scan #126 verde no head 8f68a8f; explicação documental não comprova ensaio por João.

**Resultado final:** PR #125 integrada em 35c4087 após sete checks verdes do head07df2f0: Transações #197/279, Processador #179/114 (zero falhas/erros/skips), Flow #54, Images #21, Compose #16, Inventory #8 e Scan #128. Log completo do inventário run37868732324/job113621587872 confirmou ausência dos cinco IDs nos quatro scans reais, separados das fixtures sintéticas; cobertura71/JAR214/imagem, HIGH10→5/JAR11→6/imagem, CRITICAL2 por alvo. Checkout71919eb536cb0660fee953d0cc8c03d36f153a4d; artefato11589766080 SHA25660a39d12daed75edc1ddde9b5022e478d8c71f1be08d4e965cbb20a4bff54f61. Revisão sem bloqueante, sem supressão/segurança global aprovada.

Logs completos dos módulos: CDS1 cada, agente dinâmico0; transações sem warnings Hikari de validação. Processador #179 contém20 avisos de conexões fechadas (pool3=10/pool5=10), baseline #177 tinha18 (8/10), mesmos pools/mensagem/últimoRunning RabbitMqEntradaTopologyIntegrationTest. Variação2 observada, sem atribuição causal ao Jackson ou declaração de dívida resolvida; fixtures ainda exigem revisão própria.

### 9.72 Cliente RabbitMQ compatível — B08.6b.3

Baseline antes da resolução no backlog: quatro HIGH amqp-client5.25.0, candidata5.34.0 publicada no Central, linha5/Java21 e Spring AMQP3.2.12 preservados. Dois POMs usam rabbit-amqp-client.version5.34.0; sem contrato/evento/negócio novo, major ou supressão. Advisories e release oficiais justificam o recorte; não é alegação de latest ou reprodução dos ataques. Riscos negociação/frame/header e recuperação exigem regressões existentes com broker real.

Verify local com seletores da seção11: transações168/30,162s e processador75/26,668s, zero falhas/erros/skips; Checkstyle passou. Inspeção dos dois JARs: único amqp-client5.34.0, spring-amqp/spring-rabbit3.2.12. Logs ignorados .local/evidence/b086b-rabbit-*-verify.log; atualização operacional sem red artificial. CI completo, fluxo/images/Compose/Scan e inventário sem os quatro IDs nos quatro alvos ainda exigidos antes de integrar; engine local indisponível não reduz aceite.

**Achado e causa antes do merge:** Inventory #10/run37870136256 em de5f9af, checkout71cf36b7737bab4e638e38306f62eb28cb314e73, passou integridade mas introduziu Netty4.1.135.Final HIGH59901/CRITICAL75595. Quatro IDs Rabbit ausentes; contagens HIGH2/JAR3/imagem e CRITICAL3 por alvo. Cobertura79/222, maior que71/214: sete Netty JARs transitivos não opcionais + metadata jctools-core dentro de netty-common. POM publicado Rabbit pede4.2.16, mas parent gerencia4.1.135; não é variação da base nem nova regra de negócio. Artefato11590230920, SHA256c9c611a60288510c0be4d4c6aca27cecfa26a474ea159c87bc5127130e4b23c3. Merge bloqueado e baseline transitiva registrada antes de resolver4.1.137.Final. Fonte vendor não sustenta exclusão das bibliotecas: ConnectionFactory instancia NettyConfiguration e referencia tipos. Propriedade netty.version4.1.137.Final preserva linha gerenciada; nova regressão/scan exigidos. Nenhuma nova biblioteca deve entrar sem inspeção do POM transitivo: disponibilidade e versão direta não bastam.

**Correção transitiva local:** verify repetido após netty.version4.1.137.Final: transações168/36,307s, processador75/31,822s, zero falhas/erros/skips, Checkstyle passou. Dois JARs contêm exatamente sete módulos Netty4.1.137.Final e amqp-client5.34.0, com Spring AMQP3.2.12 preservado. Logs .local/evidence/b086b-rabbit-netty-*-verify.log ignorados. Nova rodada CI/inventário dos seis IDs permanece necessária; não usar a rodada de de5f9af como aceite do código corrigido.

**Aceite final Rabbit/Netty:** PR #126 integrada em b5e001f após sete gates verdes do head5f5e406: Trans200, Proc182, Flow57, Images24, Compose19, Scan131 e Inventory11. Log completo Inventory11/run37870861033: seis IDs tratados ausentes nos quatro alvos, cobertura79/JAR222/imagem, HIGH1/JAR2/imagem e CRITICAL2/alvo. Checkout8cd08378767b8517ac3b841cf57129381aaea3cc; artefato11590002126, SHA25676ee5de81d6ce9f9690263642d39f268df9c73658fc271e8f95daf43d6359b31. Proc182:114 testes/zero falhas/erros/skips, CDS1/dynamic-agent0/Hikari18; baseline177=18 e Jackson179=20, variação registrada sem atribuir causalidade. Dívida Hikari permanece; nenhum logger reduzido. Preparações acima são históricas, não bloqueio atual deste recorte. Restam JDBC, OpenSSL e Spring; sem aprovação global de segurança.

### 9.73 PostgreSQL JDBC compatível — B08.6b.4

Baseline e fontes no backlog antes da resolução:42.7.11→42.7.12, propriedade postgresql.version nos dois POMs, sem novas dependências declaradas no POM publicado. Correção de CVE-2026-54291 sob channelBinding=require; configuração não encontrada nos diretórios consultados. Não se alega exploração reproduzida ou teste TLS específico. Riscos de persistência exigem suítes reais/migrations/constraints/rollback/locks/snapshots e fluxo, além dos quatro relatórios sem o ID e cobertura79/222. Alteração operacional, sem red artificial; CI/inventário ainda pendentes.

Verify local pelos seletores da seção11: transações168/28,824s e processador75/25,107s, zero falhas/erros/skips, Checkstyle aprovado. ZipFile dos dois JARs confirma único postgresql42.7.12, amqp-client5.34.0 e sete Netty4.1.137.Final preservados. Logs ignorados .local/evidence/b086b-jdbc-*-verify.log. Engine Docker local indisponível; testes reais e sete checks remotos permanecem obrigatórios antes do merge.

**Aceite final JDBC:** PR #127 integrada em f342d3f, sete gates verdes em96f6f7a: Trans202, Proc184, Flow59, Images26, Compose21, Scan133 e Inventory13. Logs integrais:279/114 testes, zero falhas/erros/skips; CDS1 por módulo, dynamic-agent0, Hikari0trans/18proc (dívida preexistente). Inventory13/run37871930354 completo:54291 ausente nos quatro alvos, cobertura79/222, HIGH0/JAR1/imagem e CRITICAL2/alvo. Checkoutf392da356f712449d85b068783dc33791931e80d; artefato11590478677, SHA256aec3af8eacb8eda0f7c4d7e295b06886019cccc5d574a427b5c6542ffe82186a. Retenção sete dias; hash/identidade registram a evidência, não garantem disponibilidade futura. Preparação acima é histórica; JDBC encerrado, segurança global não aprovada.

### 9.74 Triagem restante e proposta de publicação — B08.6b.5

Em2026-10-09, consolidação documental em infra/security/TRIAGE.md separa os três IDs restantes, condições, fontes e ações. Inspeção de produção: único controller de aplicação é TransacaoController, REST/ResponseEntity em POST/transacoes e GET/transacoes/{id}; nenhuma classe MVC/view/resolver/SSE indicada nas buscas. application.yml não configura resolver/view; processador expõe health. Isso é inspeção de código/configuração, não prova dinâmica de ausência de exploração. Não alterar severidades brutas ou interpretar os testes funcionais como teste de vulnerabilidade.

Política proposta: entrega externa exige HIGH/CRITICAL corrigidos ou disposição estreita explicitamente aprovada pelo Navigator; inventário válido não libera publicação. Não cria gate automatizado, exceção, ignorefile ou autorização de implantação. Migração Boot/Framework major, suporte pago, outra família runtime e aceite de risco continuam decisões específicas de João. Próximo experimento pronto é B08.2f: capturar pool da fixture RegistrarProcessamentoOutbox, confirmar falha de fechamento antes do stop pelo guard real, só então corrigir o contexto e repetir os mesmos cenários/suíte. Associação entre nome de teste e warnings não prova propriedade do pool; sem diagnóstico causal não espalhar DirtiesContext.

Verificação documental: git diff --check passou; decodificação UTF-8 estrita e resolução dos links locais dos seis documentos passaram. Diff resumido: nota pública de risco, matriz de três achados, proposta de publicação e estados/próxima tarefa; nenhum POM, script ou workflow modificado neste incremento. Revisão documental detectou ID B08.2d já ocupado; novo experimento renomeado para B08.2f sem alterar o histórico. Correção verificada, restante sem bloqueantes; Secret Scan remoto ainda exigido antes da integração.

**Integração documental:** PR #128/7b6d5bf, headc2ee485, Scan135 e Inventory15/run37989265135 verdes. Log integral mantém quatro alvos79/222, HIGH0/JAR1/imagem CRITICAL2 e os mesmos três IDs. Artefato11645160323, checkout0a219a863b7ef5d5ee433a876464f6b4ac8ec7dd, SHA2565e7d23e7c6aff3087d696fb7284b8637bc377e63ac16aae0274ee8c09752f525. Nenhuma decisão de risco/política automatizada foi aprovada pela integração dos documentos.

### 9.75 Ciclo de vida do registro/outbox — B08.2f

Guard preparado antes da correção: captura HikariDataSource original antes de desarmar a falha em cada um dos dois cenários existentes; SAME_THREAD protege a observação. Subclasse PostgreSQLContainer observa o stop real com lista não vazia, banco ainda ativo e todos os pools fechados; super.stop sempre ocorre em finally. Cenários de replay e rollback/outbox permanecem intactos. Não há DirtiesContext novo neste red; causa só será confirmada pelo teste real.

Docker local indisponível exige red remoto, sem chamar falha de infraestrutura/compilação de red. Workflow processador inclui primeiro teste focado da classe, depois verify completo; mantém controles Checkstyle/Java21/argLine e timeout10min. Risco de tempo será medido; não aumentar limite ou reduzir suíte para passar. Sem dependência nova ou mudança de produção. Revisão, compilação e red real ainda pendentes; implementação aguarda falha esperada com dois casos de negócio verdes e guard fechado falso/PG ativo.

Revisão do guard sem bloqueantes para PR draft: red focado deve preservar os dois casos, duas capturas e PG ativo; verify114 obrigatório no green. Etapa focada é temporária para esta prova e será retirada após green, mantendo guard e repetindo suíte final. Compilação dos testes/verify local com seletor sem infraestrutura:75 cenários verdes, zero falhas/erros/skips, Checkstyle0,23,987s; log ignorado .local/evidence/b082f-red-local-verify.log. Isso valida estrutura, não executa o guard nem é red. git diff --check passou; nenhuma correção de fechamento foi aplicada.

**Red observado:** Processador186/run37990026316 em233820d, teste focado real. Dois casos de negócio passaram; duas capturas de HikariPool-1 closed=false/postgresRunning=true e única falha "todos os pools do registro/outbox devem fechar antes do PostgreSQL" no teardown. Surefire agrega3 execuções/1 erro de callback/zero skips; classe mostra1failure, agregado Errors1. Total19,415s, classe14,68s. verify completo não executou após red do foco, conforme ordem normal do job; não se alegam114 verdes nesta rodada. Causa comprovada na fixture: pool/contexto sobrevivia ao container; numeração1 do foco não atribui automaticamente os warnings históricos aos pools3/5 da suíte.

**Green mínimo preparado após red:** DirtiesContext(AFTER_CLASS) fecha contexto ao fim dos dois cenários e antes do stop, sem fechar pool manualmente, logger reduzido ou mudança de aplicação. Capturas e guard permanecem. Foco deve passar com duas referências fechadas/PG ativo, depois verify114 e gates do SHA atual; resultado remoto ainda pendente. Verify local75/zero falhas/erros/skips e Checkstyle0 em18,725s; revisão do green mínimo sem bloqueantes para push, sem aceitar merge antecipado.

**Bloqueio remoto confirmado, 2026-10-09:** no head90b9f42, Proc187/run37990341158 falhou ao baixar PostgreSQL (22 ocorrências de `toomanyrequests`), sem observações do guard ou execução dos dois casos; verify114 não iniciou. Flow62/run37990341115 falhou ao baixar RabbitMQ com o mesmo limite (22 ocorrências), antes do fluxo real. Ambos tiveram um erro de inicialização, não red/green de comportamento. Images29/run37990340973, Compose24/run37990341076 e Inventory18/run37990341091 falharam com HTTP429 ao resolver o digest Temurin já fixado. Uma única reexecução de Images29 no mesmo SHA (attempt2/job114025561849) repetiu429. Scan138 passou; nenhum inventário novo completo foi gerado. Não alterar imagens, timeout, suíte ou requisitos para contornar falha.

**Próxima decisão:** proposta concreta de autenticação Read Docker Hub preparada em arquivo local ignorado, não aplicada. Action oficial docker/login-action v4.6.0, SHA dbcb813823bdd20940b903addbd779551569679f, em seis workflows, permissões GitHub contents:read preservadas; sem push de imagem. Credencial e alcance exigem direção específica de João (AGENTS §1/§5). Secrets ausentes/forks/Dependabot mantêm pulls públicos e testes obrigatórios. Código confiável do job pode acessar o token; mascaramento não é isolamento. Nenhum token lido, criado ou cadastrado. Alternativa: aguardar recuperação da cota. PR #129 permanece draft; etapa focada só será retirada após green real e suíte114, repetindo gates finais.

### 9.76 Autenticação de pulls na CI — autorização e baseline

João autorizou a proposta de autenticação Read Docker Hub em 2026-10-09. Necessidade concreta: limite de pulls públicos impediu PostgreSQL/RabbitMQ e builds no head90b9f42. Baseline antes da execução: [docker/login-action v4.6.0](https://github.com/docker/login-action/releases/tag/v4.6.0), SHA oficial dbcb813823bdd20940b903addbd779551569679f, conforme tag conferida; [PAT](https://docs.docker.com/security/access-tokens/) Read com validade definida, sem senha/Write/Delete. Nenhuma instalação local ou publicação de imagem.

Configuração adicionada nos seis workflows de transações, processamento, fluxo, imagens, Compose e inventário. Antes do primeiro pull, verificar disponibilidade dos secrets sem imprimir valores e autenticar somente execução confiável do próprio repositório; forks e Dependabot não recebem login. Secrets ausentes mantêm pulls públicos e testes obrigatórios, com diagnóstico fixo. Actions fixadas, contents:read, imagens/digests/timeouts/testes preservados. Logout pós-job padrão; código confiável do job pode acessar o token durante execução, mascaramento não isola credenciais. Autenticação não garante cota ilimitada. Configuração operacional dispensa red artificial; revisão estrutural e CI real continuam obrigatórias.

Cadastro sensível fica com João, diretamente nos secrets Actions do repositório: CREDPAY_DOCKERHUB_USERNAME e CREDPAY_DOCKERHUB_TOKEN. Read pode alcançar outros repositórios acessíveis à identidade; revisar alcance/identidade e expiração. Nenhum valor foi solicitado no chat, lido ou cadastrado. PR129 permanece draft até foco/verify114 e demais gates reais; configuração aplicada ainda não equivale a login ou green comprovado.

**Green real após cadastro por João:** João confirmou revogação/substituição da credencial exposta e cadastro dos dois secrets; valores não foram acessados. Reexecuções attempt2 do headc2bd034: Proc188/run37992819760/job114045773895 passou foco2/26,722s e verify114/8m05, zero falhas/erros/skips. Foco: duas capturas HikariPool-1 closed=true/PG ativo; suíte: shutdown HikariPool-3 completo, duas capturas closed=true/PG ativo e zero warnings desse pool. Permanecem dez warnings HikariPool-5; não atribuir solução a outra fixture. Login bem-sucedido e logout pós-job. Trans204/run37992819828/job114046044107 passou279/2m47, zero falhas/erros/skips, zero warnings de conexão ou agente dinâmico. Flow63, Images30, Compose25, Inventory19 e Scan139 também verdes.

Inventory19 completo manteve quatro relatórios79/222, HIGH0/JAR1/imagem e CRITICAL2; mesmos três IDs47884/47890/84782. Checkout de merge5ce1603ee3aeaba9573dd06f2a4f15773defbcdb, artifact11648160553, digest06a5422cb98876d2ad78f734e349e907a0eab0b0009f8198b97b391242a7bd2b. Não é aprovação global de segurança. Após prova real, etapa focada temporária retirada; guard permanece na suíte. Comentário nos seis workflows explicita confiança no código do job. Exigir revisão e gates finais do novo head antes do merge.

**Integração final B08.2f:** head032daec teve sete gates verdes: Trans205/run37998100157, Proc189/run37998100277, Flow64/run37998100110, Images31/run37998100260, Compose26/run37998100144, Inventory20/run37998100421 e Scan140/run37998100105. Proc189/job114049170609 passou114/8m14/zero falhas/erros/skips; shutdown pool3 seguido de duas capturas closed=true/PG ativo, zero warnings próprios; pool5 permanece com dez. Sem etapa focada duplicada, timeout10 preservado. Inventory20 completo manteve quatro relatórios79/222 e mesmos três IDs; checkoutda7ae96f50930b062df3b6b44e745738be192bf4, artifact11648002757, digestac57c74b9a8d6a7e8f4e472c12f22c432a39c4e54bcacc63e092673c063f1c78. Revisão sem bloqueantes, PR #129 integrada emccc61d2, main local atualizado por fast-forward.

Próximo recorte B08.2g revisado: única fixture ProcessamentoServiceApplicationTest, dois cenários health HTTP/replay e RANDOM_PORT preservados. Capturas Hikari BeforeEach, SAME_THREAD, guard no stop real e cleanup finally; red deve passar os casos e falhar exclusivamente por pool aberto. Só depois AFTER_CLASS fecha contexto/servidor após último teste; green exige duas referências fechadas/PG ativo, suíte114 e gates. Não inferir propriedade apenas por numeração ou último teste; implementação não iniciada.

### 9.77 Ciclo de vida da fixture da aplicação — B08.2g

Red preparado antes da correção: ProcessamentoServiceApplicationTest mantém RANDOM_PORT, health HTTP e replay com valor de escala equivalente, dois casos/contexto/container compartilhados. BeforeEach captura Hikari original; SAME_THREAD protege observação; guard no PostgreSQLContainer.stop exige capturas presentes, PG ainda ativo e pools fechados, sempre libera em finally. Nenhum AFTER_CLASS novo, fechamento manual, logger suprimido ou mudança de produção. Baseline final189 tinha dez warnings pool5; propriedade deve ser confirmada nesta execução, sem depender só da numeração.

Docker local indisponível: CI inclui temporariamente foco da classe antes do verify completo, autenticação Read já aprovada e timeout10 preservados. Red somente se ambos os casos passarem e teardown falhar por pool aberto/PG ativo; startup/compilação não valem red. Depois da prova, correção mínima e foco/suíte114/gates, retirada da etapa temporária e repetição final. Sem dependência nova; revisão e compilação local ainda em andamento.

**B08.2g red confirmado:** Proc191/run37999741198/job114054626572 em a6af9f0, foco21,389s. Dois casos health HTTP/replay passaram; duas capturas HikariPool-1 closed=false/postgresRunning=true e única falha do guard no teardown. Surefire classe3/Failures1; agregado3/Errors1/zero skips representa callback, não terceiro caso de negócio. Verify114 não iniciou após red focado. Causa demonstrada na fixture: contexto/pool sobrevivia ao PostgreSQL. Só depois foi adicionado DirtiesContext(AFTER_CLASS), fechamento do contexto/servidor após os dois casos, sem fechamento manual ou redução de logger. Guard/casos permanecem; foco verde/verify114/gates ainda exigidos.

**B08.2g green real:** Proc192/run37999974389/job114055397073 em0448574 passou foco2/24,223s e verify114/7m48, zero falhas/erros/skips. Log completo: graceful shutdown do Tomcat e shutdown Hikari antes de duas capturas fechadas/PG ativo no foco(pool1) e na suíte(pool5). Zero warnings de conexão na suíte inteira, contra dez no baseline189; zero warning de agente dinâmico. Não houve redução de logger. Flow67/Images34/Compose29/Inventory23/Scan143 verdes nesse código. Inventory23 manteve quatro relatórios79/222 e mesmos três IDs; checkoutb2377131aec56cf558d821e7ad424d48fc689807, artifact11647624827, digest409268f5346dd37a6405b16000a66bbb3acb2d4f1f3910cf8f45d6db5064df86. Etapa temporária retirada após prova, guard permanece na suíte normal; exigir revisão e CI final do workflow alterado antes da integração.

**B08.2g integração final:** head8d29b3f teve seis checks verdes, confirmados na PR: Proc193/run38000883077, Flow68/run38000883083, Images35/run38000883097, Compose30/run38000883157, Inventory24/run38000883113 e Scan144/run38000883164. Proc193/job114058373312 passou114/8m08/zero falhas/erros/skips; shutdown gracioso Tomcat e pool5 completo antes de duas capturas closed=true/PG ativo; zero warnings de conexão e de agente dinâmico. Foco temporário ausente, guard permanente, timeout10 intacto. Inventory24 completo manteve quatro relatórios79/222 e mesmos três IDs; checkouta413b786e6e5ba23ee83d0e46c766266bc6f3735, artifact11649945610, digestbd2905aa80424c675733d45637864de8978b25a98a339e6babec9a88a1ee494a. Consulta pública GitHub atingiu limite; confirmação final pela página da PR, sem leitura de credenciais ou redução de checks. Revisão sem bloqueantes, PR #130 integrada em4f3ed7f, main local atualizado por fast-forward.

### 9.78 Contador de tentativas de publicação — B06.3

Baseline: Actuator existente inclui Micrometer core/observation/commons/jakarta9 1.15.12 no JAR local; nenhum POM, download ou instalação nova. Métrica proposta credpay.messaging.publish.attempts com tag outcome limitada a confirmed/returned/nacked/error; tentativas ao broker incluem reenvio e não significam transação única nem marcação da outbox. Não registrar IDs, payload, moeda ou erro em tags. Propriedades, timeout e comportamento de retorno/erros devem permanecer.

Preparação de teste: constructor recebe MeterRegistry, sem contagem antecipada; somente scaffolding de injeção para observar efeito, antes do primeiro red. SimpleMeterRegistry dessa versão possui close mas não implementa AutoCloseable: primeira tentativa com try-with-resources falhou na compilação, não contou como red; corrigida para finally/close. Teste confirmed então compilou, publicação retornou true e falhou exclusivamente por contador ausente (1failure/9,986s). Só depois foi acrescentada contagem mínima; demais outcomes aguardam seus próprios reds.

**TDD e prova real:** confirmed passou 1/11,089s após red. Returned falhou por contador ausente (2 testes/1 falha/10,370s). Na PR #131, Proc195/run38002997490, head f990832, executou os quatro cenários reais e falhou somente na classificação sem rota: confirmed esperado 1, observado 2 (26,297s), sem erros/skips. Quatro capturas de pool fechado com PostgreSQL ativo; nenhum warning de conexão. Só depois foi corrigida a precedência do retorno; foco confirmed/returned passou 2/12,039s.

Reds focados adicionais falharam exclusivamente pelo contador ausente: nack 1/12,835s; erro imediato de envio 1/10,935s; confirmação excepcional 1/11,070s; interrupção 1/13,126s. Após cada implementação mínima, testes acumulados passaram 3/11,987s, 4/12,158s, 5/12,511s e 6/12,108s. Envio entrou no bloco observado; RuntimeException original é propagada, causa da confirmação e flag de interrupção preservadas. Classificação/contagem após o bloco evita tratar uma falha do próprio contador como segundo resultado de envio. Teste adicional cobre o timeout existente de cinco segundos sem alterar o prazo; confirmação excepcional e timeout compartilham o tratamento já corrigido, sem alegar novo red para esse teste.

Fixture real compara deltas de confirmed/returned para envio roteado, ociosidade, ausência/restauração de rota e falha de marcação após confirmação seguida de reenvio. Esse último cenário deve contar duas confirmações, mesmo para o mesmo evento. Sem reset global, novo caso/container ou mudança de contrato. Foco temporário da fixture precede verify completo, timeout10 preservado; green real e gates ainda pendentes. PR permanece em rascunho.

`B06.3 local`: verify com exclusões explícitas de integração/HTTP passou 82 testes, zero falhas/erros/skips, 26,338s e Checkstyle0; sete testes do publicador incluem timeout real (classe5,488s). Não substitui PostgreSQL/RabbitMQ na CI. Revisão somente leitura sem bloqueantes; aceite remoto pendente.

Green remoto em 7820757: Proc196/run38003456323 passou foco4/32,294s e verify121/7m49, zero falhas/erros/skips. Guard da outbox observou quatro referências ao pool fechado com PG ativo em cada execução; zero warnings Hikari/agente dinâmico na saída completa. Etapa de foco retirada após essa prova; testes permanecem na suíte normal e head final ainda exige gates/revisão.

**Entrega final:** PR #131 integrada em 668d73b após seis checks verdes no head bbf99f296cf0874287efc81d6d04f6335cb67104. Run38014774384 passou verify121/8m13, zero falhas/erros/skips e warnings Hikari/agente dinâmico; fixture real4/9,647s, quatro referências ao pool fechado com PG ativo. Foco temporário ausente do workflow final. Inventário run38014774427: quatro relatórios completos79/222, mesmos três IDs Spring/OpenSSL; artifact11655609437, checkout8462b72bb3e386f953259556aa1a380dd4a04804. Revisão sem bloqueantes, main sincronizada por fast-forward. Screenshot ignorado .local/evidence/pr131-merged.jpg.

### 9.79 Diagnóstico da publicação de TransacaoCriada — B06.4

Próximo recorte aprovado pelo plano e revisado: completar a instrumentação no publicador do serviço de transações, com o mesmo nome e outcomes fixos de B06.3. Cada aplicativo tem seu próprio registry; contador não representa transações únicas ou conclusão de negócio. Baseline local do JAR de transações comprova Micrometer core/observation/commons/jakarta9 1.15.12 já existentes. Nenhum POM, download, instalação, módulo comum ou exposição HTTP nova.

Arquivos previstos: RabbitMqPublicadorEvento, seus três testes atuais, PublicarOutboxIntegrationTest e registros. Preparar injeção do registry sem contagem, confirmar red pelo contador ausente nos casos de confirmação/retorno/nack, corrigir cada resultado e então cobrir erros/interrupção/timeout. Preservar propriedades e cinco segundos, exceções e flag da thread. Fixture real já tem dois casos: confirmação e ociosidade; retorno sem rota e recuperação do mesmo evento. Publisher automático desligado permite deltas sem reset global; manter limpeza e guard Hikari. Ela não comprova falha de marcação após ACK. Exigir green real, suíte completa e gates do último SHA antes de integrar. TDD em execução, sem entrega integrada.

TDD iniciado: registry injetado como scaffolding sem contagem; os três construtores de teste foram ajustados antes do red. Caso existente de contrato confirmou retorno/propriedades corretos e falhou somente pelo contador confirmed ausente (1 falha/10,787s). Contagem mínima acrescentada depois; três testes verdes/8,963s. Asserção returned então falhou pelo contador ausente (3 testes/1 falha/8,455s), mantendo retorno false. Fixture real de dois casos ganhou deltas roteado/ocioso/sem rota/restauração, sem reset do registry ou infraestrutura nova. Foco temporário no workflow precede verify; timeout10 preservado. Verificação estrutural skipTests passou/8,051s e Checkstyle0, sem alegar execução real. Nack também confirmou red por contador ausente (1 falha); classificação aguarda prova remota. Revisão sem bloqueantes para rascunho; asserções de ociosidade após recuperação acrescentadas. Red remoto ainda pendente; não integrar o rascunho.

Red real em989b442/run38015730783: dois cenários executados, uma única falha de classificação (confirmed esperado0, observado1), zero erros/skips, 36,694s. Duas referências ao pool fechado com PG ativo, zero warnings Hikari. Returned foi corrigido somente após prova: foco3/9,201s; nack red1/8,563s→green acumulado4/9,306s. Erro imediato red1/8,974s→foco2/9,634s, confirmação excepcional red1/8,430s→green5/9,119s, interrupção red1/8,611s→green6/9,084s. Erros preservam identidade/causa/flag; classificação fora da captura evita dupla contagem. Timeout adicional caracteriza o tratamento já corrigido, sem alegar outro red. Sete casos no publicador (três existentes reforçados e quatro novos).

A primeira seleção local omitiu as exclusões PostgresRuntimeTest/*E2E e incluiu três casos sem Docker/imagens preparadas: FluxoCredPayE2E/PostgresRuntimeTest falharam por Docker indisponível e ImagensCredPayE2E pela tag de imagem ausente. Os sete testes do publicador passaram; isso não é red de negócio. Com o comando local já documentado (§11), verify corrigido passou172/20,603s, zero falhas/erros/skips e Checkstyle0; timeout real na classe7/5,264s. Suíte real283 e gates ainda pendentes, sem redução do CI. Revisão sem bloqueantes.

Green remoto8c9290d/run38016119774: foco2/32,193s e verify283/2m37, zero falhas/erros/skips e warnings Hikari/agente dinâmico. Duas referências ao pool fechado com PG ativo no foco e na suíte. Seis checks verdes na PR #132. Etapa temporária retirada após prova; todos os testes permanentes, timeout10 preservado. Head final ainda requer gates/revisão.

Aceite final: PR #132 integrada em d77d7f6 após seis gates verdes do head ce2f393. Trans209/run38016553489: 283 testes/zero falhas/erros/skips, 2m54; fixture2/8,619s e duas referências pool fechado/PG ativo, Hikari0/dynamic0. Inventory33/run38016553500: quatro alvos79/JAR222/imagem, mesmos três IDs; checkoutd038b86a06c69185fcfef89829baf3bfdbaa0dba, artefato11656591636. Preparações acima são históricas; entrega integrada.

### 9.80 Consulta local de diagnóstico — B06.5

Objetivo: perfil opcional diagnostics em ambos os aplicativos expondo health e metrics, preservando health padrão. Baseline Actuator/Micrometer já existentes, sem dependência ou instalação. Arquivos: dois application-diagnostics.yml, quatro testes HTTP e runbook infra/observability/README.md, registros e link público de execução. Risco: metrics inclui métricas automáticas JVM/HTTP; uso local restrito, sem alteração de Compose/Kubernetes/deploy ou autorização de exposição pública.

Aceite/TDD: caracterizar default health200/metrics404 com contador real registrado; diagnostics deve falhar por HTTP404 antes do perfil. Fixture primária nested @Configuration + @EnableAutoConfiguration, explicitamente escolhida, sem component scan nem infraestrutura DB/Rabbit. Contexto HTTP real em porta aleatória/loopback; registry real sem mocks. Após red, perfil mínimo e testes de COUNT, etiquetas fixas/filtro; env/beans/configprops404. Testes não substituem prova dos brokers de B06.3/B06.4. Foco local, suites afetadas e gates finais antes de integrar.

TDD local: default trans1/12,550s verde; diagnostics trans2/uma falha/11,959s pelo esperado200 observado404, zero erros/skips. Perfil mínimo então verify3/9,657s/Checkstyle0. Processador default verde e diagnostics com mesma falha404: total3/uma falha/13,137s, zero erros/skips; perfil mínimo então verify3/9,523s/Checkstyle0. Foco usa -Dtest=DefaultManagementHttpTest,DiagnosticsManagementHttpTest; suites locais §11: Trans172/22,020s e Proc82/20,103s, zero falhas/erros/skips/Checkstyle. Warnings esperados de propriedades inválidas em testes negativos permanecem; não alegar todos os logs sem warnings. Revisão técnica sem bloqueantes; runbook explica que perfil não impõe autenticação/loopback, métricas automáticas também acessíveis e contadores só aparecem após tentativa. CI real286/124 e gates finais ainda pendentes. Comandos de execução do runbook não substituem ensaio operacional com infraestrutura real.

Aceite final B06.5: PR #133 integrada em6ed1f36 após sete gates verdes de3d5e558. Trans211/run38017129231:286/2m52; Proc200/run38017129191:124/8m20, zero falhas/erros/skips/Hikari/dynamic em ambos. Seis novos testes HTTP na suíte normal. Inventory35/run38017129192:79/JAR222/imagem, mesmos três IDs; checkout4d9aa03c62436b93d3749bd1051563b0490c6046, artefato11656842214. Fluxo/Compose/imagens/scan verdes. Preparações acima históricas; perfil integrado, prova operacional de publishers reais próxima.

### 9.81 Diagnóstico da demo Compose — B06.6

Objetivo/aceite: switch Diagnostics explícito no roteiro local seleciona override de perfil nos dois apps, sem mudar Compose padrão. Mesmos cinco containers/três volumes, healthUP e lista metrics200; antes de Demo ler baselineconfirmed, depois dos dois resultados existentes aguardar delta>=2 em ambos no mesmo processo, sem reset. Retries contam; não prova correspondência exata com eventos nem outros outcomes. Smoke exige projeto/volumes novos e ambiente controlado. Down/up mantém registros/replay e comprova novamente endpoint, sem exigir contador zero. Override substitui lista de perfis por diagnostics; não combina automaticamente outros perfis. Host loopback preservado, peers Compose ainda alcançam endpoint interno, sem autenticação/deploy novo.

Arquivos previstos: demo.ps1, helper de COUNT e controles pequenos, compose.diagnostics.yaml, workflow Compose e runbooks/registros. Baseline PowerShell/Compose existentes, nenhuma dependência/instalação. TDD real primeiro: exigir lista metrics200 após healthUP no Smoke opt-in sem override, observar404 específico; startup/infra não são red. Após prova, override mínimo; controles rejeitam COUNT inválido/negativo/estrutura errada, distinguem série lazy ausente. Manter preparo, políticas, flags, persistência, cleanup e timeout. Revisão de desenho sem bloqueantes. Engine local indisponível: integração real somente CI.

Red real do endpoint:7462358/run38017871281 falhou após healthUP nos dois apps e UID10001/mounts0/privilegedfalse, cleanup passou. A primeira mensagem não registrava status; repetição dac404f/run38017998523 comprovou HTTP200 esperado/404 observado após os mesmos guards, controle34s/cleanup2s. Sem falha de startup. Override acrescentado somente após essa prova. Controles locais de COUNT: stub0 falhou esperado2, leitura mínima verde; negativo-1 aceito produziu segundo red, validator mínimo verde. Caracterizações adicionais cobrem nome/statistic, arrays ausentes/objeto, tipos/NaN/infinito e labels fixas/subsets, com erro seguro; check-json preservado. Revisão sem bloqueantes. Parse0 e config Compose override quiet válidos. Nova asserção de delta>=2 após Demo usa leitor provisório0 para comprovar red de leitura antes da implementação HTTP; green operacional ainda pendente.

Segundo red real e282495/run38018190885: lista metrics200 em ambas as fases/preparo/ativação, healthUP, consumidores2/ack/prefetch10/1 e AP/REJ/replays corretos; leitor provisório0 falhou por delta insuficiente após30s (transacoes0/processamento0), cleanup2s passou. Leitura HTTP filtrada implementada somente depois:404 lazy→0 após lista200,200→JSON/validator, outros status erro seguro. Controles COUNT/JSON e parse0 verdes; inspeção da configuração resolvida confirmou padrão sem perfil, opt-in diagnostics nos dois apps e hostloopback. Runbooks atualizados; green real completo/gates ainda pendentes. Sem mudança de Java, POM ou testes financeiros.

Aceite final B06.6: PR #134 integrada emd17eb0e após dois gates aplicáveis verdes do head968dc4a (Compose/Scan). Compose46/run38018420251: lista200 nos dois apps em preparo/ativação e após reinício; AP/REJ/replays e delta confirmed2 em cada aplicativo no mesmo processo; down/up conservou três volumes/GET/POST originais, cleanup passou. Controles JSON/COUNT verdes. Java/POM intocados, suites286/124 e demais gates permanecem baseline PR #133, não foram reexecutados por filtros deste recorte. Preparações acima históricas; demo instrumentada integrada.

### 9.82 Retorno sem rota observável por HTTP — B06.7

Objetivo/aceite: ampliar FluxoCredPayE2E com dois cenários de rota ausente, um por publicador, nos JARs reais. Reusar três containers e processos já existentes; perfil diagnostics somente na fixture. Antes de retirar binding, exigir filas vazias/outboxes anteriores publicadas e baseline returned do publicador correto. POST fictício50BRL; delta returned>=1, GETPENDENTE e outbox de mesma identidade/payload ainda não publicada. Entrada ausente não produz processamento/saída/histórico; saída ausente conserva decisãoAPROVADA/criação publicada e histórico ausente. Restaurar binding em finally, concluir AP/publicações e causalidade/identidade/unicidade; filas vazias.

Arquivos: FluxoCredPayE2E, registros e runbook de observabilidade. Baseline bibliotecas atuais/diagnostics da PR #133 e fluxo de quatro cenários; nenhuma dependência/instalação ou produção/deploy novo. Novo controle HTTP falha404 antes de adicionar perfil aos JARs; depois prova de leitura returned usa stub0 para red antes de cliente HTTP. Não fabricar novo red de negócio para classificação/recuperação já implementadas. Guardas/timings/cleanup preservados; dois casos antes dos cenários de reinício, porta do processador como campo, ausência do binding conferida, reenvios sem igualdade rígida. Mudanças de binding somente no broker descartável de teste; não é ferramenta de operação em ambiente residente. Sem prova nack/error, crash abrupto/HA ou nova regraFALHOU. Revisão do desenho sem bloqueantes.

Red de exposição40544b4/run38018934543: seis casos/duas falhas por diagnostics esperado200/observado404 nos dois JARs, zero erros/skips,1m56; quatro casos anteriores passaram. Nenhum binding retirado antes desse red. Perfil diagnostics acrescentado somente depois aos argumentos da fixture, sem alterar aplicativos. Dois cenários completos de rota ausente foram preparados com leitor returned provisório0: ausência conferida, retorno mínimo aguardado e binding restaurado em finally mesmo na falha. Snapshot completo da intenção exceto published_at, transação exceto status e decisão já persistida da saída devem permanecer íntegros; cinco tabelas únicas e causalidade/fila conferidas após recuperação. Estrutura verify skipTests7,941s/Checkstyle0 verde, sem alegar red/green comportamental. Red de leitura cbf9974/run38019394069 confirmado:6 casos/2 falhas returned mínimo observado0.0,0 erros/skips,2m40; quatro casos anteriores verdes. Após essa prova, leitor passa a consultar HTTP filtrado outcome:returned,404 lazy somente após lista200, nome/COUNT único/valor numérico finito não negativo validados; JSON inválido não imprime corpo. Estrutura9,808s/Checkstyle0 verde. Green real211f30f/Flow84/run38019765157:6 casos,0 falhas/erros/skips,2m16; marcadores returned e recuperação do evento original/uniquidade em ambos publicadores, warnings Hikari/agente dinâmico0. Estrutura final10,785s/Checkstyle0; revisão de JSON seguro tratada. Inventory40/run38019765167 conserva quatro relatórios79/222 e os mesmos três CVEs; artifact11657723564/checkout6f245699dedba1f4db88268a55814a444eff5563. Gates finais completos ainda necessários.

B06.7 integrado na PR #135/8c4bd8d após seis gates finais verdes em a7cdbe2: Flow/run38020017983, Compose/run38020017901, Images/run38020017916, Trans217/run38020017929 (286/2m19,0 falhas/erros/skips e warnings Hikari/agente dinâmico), Inventory/run38020017884 e Scan/run38020017888. Prova detalhada de seis casos/retornos/recuperação no green211f30f; final documental conserva implementação. Nenhum foco temporário ou produção/dependência nova.

### 9.83 Direção de confirmação coordenada — B06.8

João aprovou em2026-10-10 criar confirmação coordenada entre serviços. docs/CONFIRMACAO_FALHA.md registra contrato preliminar: pedido durável mantém PENDENTE; processador serializa com decisão normal, preserva vencedor existente ou grava bloqueio/confirmacao atomicamente; criação atrasada respeita bloqueio; transações só aplica FALHOU após confirmação causal. Coordenação impede decisão futura, sem fabricar prova física da causa irrecuperável. Critério/autoridade de início, envelopes, confirmação negativa e auditoria tardia devem ser fixados antes de implementação. Não há enum, migration, endpoint, listener ou dependência novos. Primeira fatia futura é regra do bloqueio e matriz TDD, seguida por concorrência/atomicidade no PostgreSQL real. Percentual global permanece estimado65%; painel/Kubernetes/sandbox/segurança/ensaio não concluídos por contadores.
B06.8 direção preliminar integrada na PR #136/adf318f após Scan/run38020456146 verde no headb07699c, revisão e UTF-8/diff aprovados; filtros não exigiram suítes Java para documentos. Em14/10, refinamento documental propõe dois envelopes próprios, equivalência semântica e matriz de arbitragem sob o lock atual READ_COMMITTED. Decisão financeira existente vence; bloqueio anterior impede nova decisão; resposta original/replay e ACK após commit. Autoridade/motivo/evidência de início e auditoria tardia seguem sem definição, nenhum comportamento implementado.

### 9.84 Primeira regra da arbitragem coordenada — B06.8a

Em14/10, João aprovou primeiro cenário controlado em teste descartável, sem operação à API. Contrato refinado integrado na PR #137/bbeab54 após Scan/run38589664272 verde no head78b4f83; UTF-8/diff/revisão aprovados, sem Java naquele incremento.

Objetivo: regra pura ArbitrarEncerramento na aplicação preserva decisão financeira existente/saída original e recusa identidades incompatíveis. Ausência retorna BLOQUEIO_NECESSARIO, não confirmação persistida; adapter futuro deve adquirir lock e gravar bloqueio/outbox atomicamente. Sem listener/endpoint/DB/dependência novos nem alteração do fluxo atual. Regra pequena justifica próximo ponto de decisão da arbitragem durável, sem abstração de framework.

TDD: primeiro stub sempreCONFIRMADO falhou dois casos AP/REJ por DECISAO_EXISTENTE esperado19,733s; correção→2 verdes11,364s. Identidades divergentes falharam5/2 por ausência de exceção10,369s; correção→5 verdes11,362s. Parâmetros ausentes falharam8/3 (IDs aceitos; Optional NPE sem mensagem fixa)10,688s; guards→8 verdes11,087s. Ausência de decisão é caracterização verde, sem red inventado. Verify local offline sem infraestrutura90/22,805s,0 falhas/erros/skips e Checkstyle0; compila todas classes, mas não executa PostgreSQL/Rabbit. Logs ignorados .local/evidence/b068-*. CI completa132 e gates finais ainda necessários.

Limites: a regra não prova fence, concorrência, replay durável, confirmação ou estado FALHOU; somente classifica a escolha. Próximo incremento une bloqueio/recebimento/outbox em PostgreSQL sob o mesmo lock do processamento normal, com rollback/corrida/replay testados antes de transporte. Autoridade/evidência operacional não definida não é contornada pelo teste.
B06.8a integrado na PR #138/786d11e após seis gates finais436ce3a verdes: Proc132/8m03/run38591083061,0 falhas/erros/skips/Checkstyle e warnings Hikari/agente dinâmico; Flow6/1m55/run38591083140; Compose/run38591083083 confirmed2/2 e três volumes/GET/POST após reinício; Images/run38591083051; Inventory/run38591083279 cobertura79/222 mesmos3CVE, artifact11908096979/checkoutd977745c4698d825ea5bd6d92916ccf455727cf5; Scan/run38591083356. Sem foco temporário. Revisão sem bloqueantes. Java base oficial21-jre-jammy ainda índicef04fb34e…7d010b/amd648c2dddf1…c2cfe0, atualização02/10, consultado14/10; não foi identificado tag corrigido nesse recorte.

### 9.85 Persistência preparatória de encerramento — B06.8b

Objetivo: receber/persistir resposta e intenção próprias, sem enviar pela rota financeira. V2 exige FK/tipo TransacaoProcessada/aggregate único e o publicador tem routing key fixa; V3 cria encerramentos/outbox_encerramentos sem modificar V1/V2. Não oferece caso operacional, gravação de fence pela aplicação, publicação ou FALHOU. Motivo FALHA_PERMANENTE_CONTROLADA e referência UUID são exclusivos da primeira demonstração controlada aprovada, sem autoridade operacional implícita.

Fixture JDBC/Flyway/PostgreSQL no digest existente, descartável, SAME_THREAD, conexões fechadas e truncamento explícito de quatro tabelas somente nesse banco. Commit/releitura independente preservam IDs, nanos do pedido, resposta/envelope e publicação ausente; outbox financeira não é usada. Resultado negativo precisa apontar à decisão da mesma transação/criação/saída; outbox vincula resposta/transação por FK composta. UNIQUEs compostas são chaves candidatas necessárias às FKs, sem alegação de benchmark. Resposta/metadata de outbox usam timestamptz(6), como a saída financeira atual; o pedido conserva epoch/nano completos.

| Ciclo | Red real | Green focado anterior ao próximo ciclo |
|---|---|---|
| tabelas |32cda1c/run38593287002/job115953450419:1 caso/1erro,21,330s; V1/V2 aplicadas, relation encerramentos does not exist |621d43b/job115954725873 etapa aprovada |
| unicidade |f43ceeb/run38594295715/job115957424900:6 casos/5falhas,25,518s; duplicatas sem erro de unicidade |8dd5fed/job115958646597 etapa6 aprovada |
| obrigatórios |00dbeb1/run38595442351/job115961308357:25/17falhas,18,470s; campos ausentes aceitos |ea271c4/job115962792761 etapa25 aprovada |
| envelope |008aa8c/run38596603679/job115965432104:38/13falhas,21,329s; envelopes inválidos aceitos |c2daf5c/job115967266068 etapa38 aprovada |
| vínculos |ee96cf9/run38598134021/job115970444012:44/5falhas,23,173s; referências inválidas aceitas; negativa válida passou |b2d081c/job115971760047 etapa44 aprovada |

Cada correção ocorreu depois do red correspondente. Gates/verify de heads intermediários não são aceites finais; a concorrência normal do workflow cancela heads superados. PKs já existentes nos testes de ausência e controle de negativa válida são caracterizações, sem red inventado.

Rollback acrescentado como caracterização: primeira escrita válida, segunda falha pelo CHECK de versão; rollback explícito e nova conexão exigem zero registros nas quatro tabelas. Isso prova a transação JDBC do experimento, não atomicidade de um futuro serviço Spring. Payload e INSERT duplicados foram extraídos após green44, sem alterar a regra. Total45 casos; foco temporário retirado, verify completo/timeout intactos. Local offline90/26,746s,0 falhas/erros/skips e Checkstyle0, compilando todos os testes; não executa infraestrutura. Estruturas anteriores11,723/11,617/12,065/11,265/10,632/11,623s aprovadas. Logs ignorados .local/evidence/b068b-*. Revisão sem bloqueantes; CI177 e gates finais pendentes.

Limites: JSON só é validado como objeto, sem igualdade dos campos internos/colunas; isso cabe ao adapter/contrato futuro. Nenhum lock, exclusão entre fence e decisão, replay operacional, envio ou ACK é provado por este schema. Próximo: adapter e arbitragem durável, protegendo também o processamento normal antes de disponibilizar confirmação positiva. Autoridade/evidência de início operacional e auditoria tardia permanecem condicionadas; nenhuma operação de API ativa.
Aceite final B06.8b: PR #139 integrada em 5ad7e3d, seis gates verdes no head d80a899. Processador run38603473309/job115988293752: 177 testes, zero falhas/erros/skips, 8m30; fixture45/4,291s, Checkstyle0/Hikari0/agente dinâmico0. Flow run38603473619/job115988301960: seis casos/2m17, retornos observados nos dois produtores e recuperação. Compose run38603473319/job115988294027: deltas confirmed2/2, três volumes/GET/POST preservados no reinício. Images e Scan aprovados. Inventory run38603473314/job115988293478: cobertura79/JAR222/imagem, mesmos três CVEs; checkout400ce5e245d24d6955405c5dcb11d051ca481998, artefato11914023719, SHA256e1c38f4f98064db2e273f1016c1e868f226f1a30570c97f70eaf5b45d48a0e83. Preparações acima são históricas; schema integrado, sem fence operacional.

### 9.86 Proteção durável da criação normal — B06.8c

Objetivo: proteger toda chamada de RegistrarProcessamentoService diante de confirmação positiva persistida. PR #140; encerramento somente semeado em banco descartável. Writer de pedido/resposta/outbox fica em B06.8d, depois desta proteção integrada; não há nova API/listener/transporte ou FALHOU aplicado. Divisão preserva a revisão: jamais oferecer confirmação positiva com entrada normal desprotegida.

Retorno interno sealed distingue ProcessamentoRegistrado de CriacaoBloqueadaRegistrada, sem modificar TransacaoProcessada.v1 ou o listener. Sob o lock existente, replay financeiro prevalece; recibo por eventId conserva snapshot/equivalência ou conflita; decisão por transactionId impede outra decisão; fence positivo exige criação correspondente antes do INSERT. Entrada bloqueada retorna normalmente após commit, sem exceção que reverta o recibo. Divergência é ConflitoProcessamentoException permanente. JDBC recompõe nanos e escala original; equivalência monetária usa compareTo. V4 vincula recibo/pedido positivo/transação/criação por FK composta, com dinheiro finito e moeda no formato da V1. Fixtures incluem a nova filha no TRUNCATE explícito, sem CASCADE. Nenhuma dependência nova.

PedidoEncerramentoRecebido valida sete campos obrigatórios e correlação. Local: correlação red2/1falha/13,266s→green2/12,768s; obrigatórios red9/7falhas/10,964s→green9/9,585s, Checkstyle0. Preservação de snapshot/nanos é caracterização de record.

| Ciclo PostgreSQL | Red real | Green focado antes do próximo ciclo |
|---|---|---|
| primeira criação bloqueada | a72f0e8/run38605703161/job115995890194:1 caso/1falha/23,474s; APROVADA indevida em vez de recibo | d75ee64/job115998443868 |
| replay e conflitos | d907410/run38606951740/job116000410530:7/5falhas/1erro/23,500s; PK duplicada ou criação divergente aceita | 116a292/job116001631698 |
| dinheiro e moeda | b5745a0/run38607646277/job116003000323:12/5falhas/0erros/29,664s; cinco updates inválidos aceitos | 86c872d/job116003830255 |

Cada implementação veio após o red correspondente; heads intermediários não são aceites completos. Ajustes de constructor/Future/casts financeiros resolveram compilação da troca de retorno e não contam como red TDD. Estruturas12,127/11,182/8,258s aprovadas; suites locais99/28,429 e26,300s verdes.

Caracterizações finais: rollback após INSERT real via decorator na mesma transação Spring remove recibo e permite retry, preservando confirmação/outbox anteriores; seed controlado adquire lock pedido/TX, criação normal comprova espera em pg_locks, commit produz recibo bloqueado e rollback libera resultado financeiro. Não usam sleep como prova de disputa nem representam o caso de uso futuro de pedido. Clock/UUID contados permanecem0 na primeira criação bloqueada e replay. Pool da fixture fecha antes do PostgreSQL. Payload '{}' semeado é placeholder declarado, sem prova de envelope enviado. Literais/colunas de testes negativos são enum estático.

Total15 casos novos PostgreSQL mais9 de pedido. Local offline99/26,780s e final99/23,933s, zero falhas/erros/skips e Checkstyle0, compilando infraestrutura sem executá-la. Revisão final sem bloqueantes após corrigir cleanup: finally libera latch, cancela futures pendentes e encerra workers com espera limitada; barreira30s não compete com observação5s, timeout CI10min intacto. Foco temporário retirado; CI completo201/gates pendentes. Logs ignorados em .local/evidence/b068c-*. Não concluir arbitragem do pedido, atomicidade resposta/outbox, transporte/ACK de encerramento ou aplicação FALHOU com esta entrega.
Aceite final B06.8c: PR #140 integrada em f804fd4, seis gates verdes do head27227c2. Processador run38608824058/job116007070588:201 testes, zero falhas/erros/skips,8m19; fixture15/2,555s, Checkstyle0/Hikari0/agente dinâmico0 e pool fechado antes do PostgreSQL. Flow run38608823721/job116006587603:6/2m23, retornos/recuperação; Compose run38608823834/job116006587969: deltas2/2 e três volumes/GET/POST após reinício. Images/Scan aprovados. Inventory run38608823740/job116006587994: quatro alvos79/222, mesmos três CVEs; checkoute0289ca98d5ed7c04fde10b11cdc4784918daadb, artefato11915943308, SHA2569dc9026277d5b7bb7a406bc8153f8b86165bea53ebea824dd61adf6e99bf437f. Preparação acima é histórica; proteção normal integrada, não writer de encerramento.

### 9.87 Registro controlado de encerramento — B06.8d

PR #141, somente cenário controlado aprovado: RegistrarEncerramentoService não tem @Service/descoberta em produção; fixture o importa explicitamente. Sem endpoint, listener, transporte ou aplicação de FALHOU. Caso de uso READ_COMMITTED bloqueia pedido/TX/criação juntos, consulta replay integral antes de financeiro/Clock/UUID, rejeita outro pedido por TX, arbitra com a regra pura e grava registro/resposta própria no mesmo commit. APROVADA/REJEITADA prevalecem, negativa aponta ao output original; criação incompatível conflita sem escrita. Retorno/banco/payload compartilham micros da resposta; pedido mantém nanos. Positivo omite outputEventId, negativo o inclui. Nenhuma nova dependência ou migration neste incremento.

Extensão de locks para varargs: scaffold limitado às duas primeiras chaves produziu red3/1falha/9,305s ([20,30] em vez de [10,20,30]); remoção do limite mantém distinct/ordem dos hashes efetivos. Suite local100/24,789s verde e revisão do checkpoint aprovada. Decorator de teste teve assinatura de compilação corrigida antes do red válido, sem contá-lo como TDD.

| Ciclo PostgreSQL | Red real | Green focado antes do ciclo seguinte |
|---|---|---|
| registro e resposta |887ea55/run38610658086/job116012831459:1 caso/1falha/24,688s; registro ausente após retorno/commit |42fc7f2/run38624734331/job116060894710 |
| negativa e identidade |5075814/run38625121988/job116062816739:5/4falhas/21,915s; CONFIRMADO em vez de negativa e identidades aceitas |e99629d/run38625722335/job116064238967 |
| replay e conflito de pedido |313ed5b/run38626143763/job116066146258:12/5falhas/2erros/22,732s; PK duplicada em replay e divergências tratadas como SQL |565070d/run38626679139/job116067487287 |

Cada implementação ocorreu após seu red. Greens focados de heads intermediários não são aceites integrais. Estruturas11,688/10,929/10,776s aprovadas; suites locais100/28,262/28,198/29,136s verdes. Inferência de asserção JDBC/import não usado foram corrigidos antes das execuções válidas, sem red inventado. Replay compara o DTO completo, incluindo evidência/Instant; prova offset equivalente, relógio alterado, nenhum novo ID, snapshot e published_at intactos. Positivo chama processamento normal após o writer real e obtém recibo bloqueado, sem saída financeira.

Caracterizações finais adicionadas após green12: falha depois do INSERT real na outbox própria reverte registro e resposta, conserva decisão financeira anterior e permite retry (positivo/negativo). Quatro corridas alternam financeiro/pedido primeiro e commit/rollback; duas disputam pedidos iguais/divergentes. Gates ficam depois de INSERTs JDBC reais nas outboxes, antes do commit — não atribuir INSERT físico a Jpa.persist isolado. Segunda chamada precisa aguardar advisory lock observado em pg_locks do banco exclusivo, antes da liberação. Futures concluídos precedem asserções; finally libera/cancela/shutdown/espera limitada, barreira30s e observação5s. Fixture SAME_THREAD limpa suas cinco tabelas explicitamente e fecha o pool antes do PostgreSQL.

Total20 casos PostgreSQL novos; oito caracterizações finais ainda aguardam prova remota. Local100/27,124s, zero falhas/erros/skips e Checkstyle0, compilando infraestrutura sem executá-la. Revisão final sem bloqueantes; foco temporário removido, verify/timeout preservados. CI completo222 e gates finais pendentes. Logs ignorados .local/evidence/b068d-*. Não concluir confirmação recebida por Transações, FALHOU, autoridade operacional, transporte/ACK ou segurança global com este incremento.
Aceite final B06.8d: PR #141 integrada em3d78e9c após seis gates verdes no head4349a8d. Processador run38627375805/job116070567667:222 testes/zero falhas/erros/skips,8m14; fixture20/15,14s, Checkstyle0/Hikari0/agente dinâmico0. Flow run38627375757/job116069855351:6/2m19 com retornos/recuperação; Compose run38627375578/job116069854809 confirmou deltas2/2 e três volumes/GET/POST após reinício. Images/Scan aprovados. Inventory run38627375712/job116069855536: quatro alvos79/222, mesmos três CVEs; checkout62a6566a12b279e29765b1abaa6a9f25fe009fc0, artefato11924249244, SHA256bbe3e05b56b348e5c72fd78645155f63b9b5c9a8251a372d4ea569e1324c8065. Preparação acima é histórica; caso controlado integrado, sem operação de produção.

### 9.88 Pedido auditável em Transações — B06.8e em TDD

Objetivo: iniciar pedido interno identificado e intenção própria, derivando criação da outbox original e preservando transação PENDENTE, POST idempotente e histórico financeiro. Entrada interna recebe somente pedidoId/transactionId/evidenceRef; motivo fixo FALHA_PERMANENTE_CONTROLADA nesta primeira fatia, sem motivo livre nem criação fornecida pelo solicitante. Caso sem @Service/descoberta em produção, importado só na fixture. Arquivos previstos: aplicação/caso/records/portas, adapter, migrationV6 e testes PostgreSQL; fluxo público/AplicarResultadoService ficam preservados. Riscos: causalidade, origem ausente/ambígua, replay antes do estado/Clock e disputa sob o lock já usado pelo resultado financeiro. Outbox própria necessária porque o publisher atual usa rota fixa de criação. Novo pedido exige PENDENTE; resultado financeiro posterior continua permitido. Não congelar transação nem aplicar FALHOU.

Primeiro scaffolding não escreve; teste cria transação real, exige pedido/intenção após retorno e conserva snapshots/replay do POST. Red confirmado em b67c890, run38629501303/job116077182492: um cenário, zero falhas/um erro, 20,44s (total29,729s), PostgreSQL acusa relation pedidos_encerramento does not exist depois da criação real. Implementação mínima positiva acrescenta V6, portas próprias e envelope EncerramentoTransacaoSolicitado.v1 com motivo controlado; preserva nanos em epoch/nano. Replay, recusas, constraints e concorrência ainda não implementados/aceitos; etapa focada temporária precede verify com suíte/timeout preservados e será removida antes do aceite. Sem dependência nova, transporte, endpoint administrativo ou autoridade operacional implícita.

Green positivo: 2a1287c, run38630413231/job116080296185, etapa focada concluída com sucesso antes do verify completo. Verify offline172/30,330s/Checkstyle0; integração completa ainda não aceita. Próximo red adiciona sete recusas de estado/origem: inexistente, APROVADA/REJEITADA e criação ausente/tipo/versão/ambiguidade. Estrutura compila em11,753s; sem implementação dessas recusas.

Falha da fixture em b6dc8f5/run38630614199/job116081734377: oito erros no BeforeEach, PostgreSQL recusou TRUNCATE porque idempotencias_transacao referencia transacoes. Não é red de negócio. Corrigida a lista explícita das seis tabelas próprias, sem CASCADE; produção preservada. A repetição inclui replay (PENDENTE/APROVADA/REJEITADA, Clock/publicação intactos), conflitos de identidade e 12 controles de causalidade/estrutura SQL. Relógio controlado fixa nanos123456789. As recusas/replay/constraints aguardam red válido antes da implementação.

Red válido em7fc1b1b/run38631159414/job116082843308:26cenários,22falhas/3erros/0skips,16,25s (total27,517s). Positivo passou; recusas ausentes produziam NoSuchElementException/aceite indevido, replay colidia com PK e constraints permitiam corrupção. Implementação passa a reconhecer pedido antes de estado/Clock, recusar nova identidade pela mesma TX, exigir PENDENTE e criação v1 única; V6 adiciona vínculos e checks próprios. FK prova criação/TX, tipo/versão/unicidade de origem continuam responsabilidade da aplicação. Sete cenários adicionais caracterizam transação/locks já existentes (não se alega red próprio): segunda escrita real falha e retry, pedidos concorrentes, ordem pedido/resultado com commit/rollback nos dois sentidos. Decorators somente na fixture, gates depois do SQL, observação pg_locks antes de liberar, workers encerrados em finally. Green real pendente.

Green focado emcdb9c65/run38631610722/job116084375510: etapa dos33cenários concluída com sucesso; verify completo iniciou. Local172/28,725s/Checkstyle0, revisão sem bloqueantes, diff/UTF-8 válidos. Removida a etapa temporária para o aceite final com verify padrão intacto; suíte319 e seis gates do SHA final ainda pendentes. Migrações anteriores e contratos financeiros preservados; caso não descoberto na aplicação real. Próximo após integração: preparar resposta/recibo causal e evolução do histórico único, antes de aplicar confirmação controlada; nenhum transporte entre etapas.

Aceite B06.8e: PR #142 integrada em996942c após seis gates ee3b94a verdes. Trans319/2m56 (fixture33/2,933s), Flow6/2m13, zero falhas/erros/skips/Checkstyle0. Transrun38631936435/job116085764477; Flow38631936614/job116085654157; Compose38631936439/job116085942504 (deltas2/2 e preservação); Images38631937005/job116085475162; Scan38631936653/job116085474576; Inventory38631936524/job116085473599, quatroalvos79/222 e mesmos3CVE, checkoutbf1d4f6cd36ff9594b9e7b91c4fdd6cc87748f3f, artifact11926701561, SHA2566c9acc0e5d81e73d868ea9d03e10f8887fbf335a4b5d347b6363df0369e74ea7. Foco temporário ausente, suíte/timeout preservados, revisão sem bloqueantes e nenhuma revisão remota solicitada/pendente. Main sincronizada. Inventário não é aceite global de segurança.

### 9.89 Recibo causal da resposta — B06.8f em TDD

Menor preparação antes do aplicador: DTO próprio EncerramentoTransacaoRespondido.v1 e persistência do envelope semântico completo, preservando nanos, resultado e outputEventId somente na negativa. V7 própria vincula resposta ao pedido/TX/criação, com unicidade por pedido; não altera V1–V6, estado, histórico, parser financeiro ou transporte. Adapter somente executado na fixture, nenhum caso de uso descoberto ou endpoint. Recebimento isolado não significa confirmação aplicada. Critérios: roundtrip após commit, causalidade/estrutura/unicidade e rollback real; testes pequenos red/green antes de comportamento. Sem dependência nova. Riscos: identidade cruzada, negativa sem saída financeira, perda de nanos e confusão entre receber e aplicar. Próxima fatia evoluirá domínio/histórico único e aplicador controlado com validação simétrica da negativa antes/depois do financeiro.

TDD puro: contrato sem validação90cf887 executou13/11falhas/0erros/0skips em11,883s; ausentes eram aceitos. Após guardas explícitas, contrato13 verde e verify185/28,793s/Checkstyle0. Primeiro teste PostgreSQL cobre ambos os resultados, envelope/epoch-nano123456789, releitura e estado/POST/histórico intactos; adapter scaffolding não escreve, V7 ainda ausente. Estrutura compila em11,066s. Etapa focada temporária antecede verify intacto; precisa red remoto antes do SQL/adapter real e será retirada antes do aceite. Sem nova dependência. Com V7, limpeza explícita da fixture de pedidos deverá incluir o novo recibo por causa da FK, sem CASCADE.

Red PostgreSQL em4992da8/run38633292223/job116090048686:2cenários/2erros/0falhas/0skips,15,00s (total25,380s), relation respostas_encerramento_recebidas does not exist após pedido real. Implementação mínima V7/adapter passa a gravar/reler envelope semântico; campo de publicação do pedido e estado não são usados como autoridade. Próxima rodada17cenários inclui13 exigências ainda ausentes de vínculo/estrutura/unicidade; PK e rollback JDBC são caracterizações, sem red próprio alegado. Lista de limpeza explicitamente sete tabelas, também atualizada na fixture dos pedidos para suportar a FK futura.

Red das restrições em633c042/run38633656160/job116091267019:17cenários/13falhas/0erros/0skips,16,00s (total27,109s); roundtrip positivo/negativo, PK e rollback passaram, vínculos/estrutura e segunda resposta eram aceitos. V7 agora adiciona FK tripla ao pedido/TX/criação, UK da causa e checks namespace/versão/correlação/nanos/resultado-saída. Testes exigem SQLSTATE e constraint específicos; PK isolada usa outro pedido válido para evitar duas violações simultâneas. Revisão do checkpoint sem bloqueantes, com esse fortalecimento de diagnóstico incorporado. Output financeiro não tem FK à outbox local: pertence ao processador e pode ainda não ter chegado. Green17/suíte/gates pendentes.

Green focado: etapa dos 17 cenários concluída com sucesso em f7a60cd, run38634029240/job116092513642; verify completo iniciou. Local: 185 testes em 28,552 s, zero falhas/erros/skips e Checkstyle0. Revisão final sem bloqueantes; diff e UTF-8 válidos. Retirada a etapa temporária para aceite com verify padrão e timeout preservados. Aguardam-se 349 testes e os seis gates do último SHA. Recibo positivo isolado continua significando recebido: o futuro aplicador precisa verificar/concluir estado e histórico atomicamente antes de devolver aplicado.

Aceite B06.8f: PR #143 integrada em6cd8608 após seis gates90e0fb4 verdes. Transações349/3m00, recibo17/2,413s, contrato13 e Flow6/2m19, zero falhas/erros/skips/Checkstyle0. Transrun38634315971/job116093829806; Flow38634315985/job116093817718; Compose38634315959/job116093759124 confirmou três volumes/GET final/POST original/deltas2/2; Images38634316044/job116093467487; Scan38634315967/job116093454217. Inventory38634315961/job116093454475: quatroalvos79/222, mesmos3CVE, checkout54f94eb64a3dc6c8d60098bbb7855e9162f8db11, artifact11927257793, digest30188c73b9a0ea625f9ab4d2715bea955c088058e2d7b6aaf6eb6325cd4c14e8. Revisão sem bloqueantes e nenhuma revisão remota pendente; foco ausente, suíte/timeout intactos. Main sincronizada.

### 9.90 Aplicação controlada da confirmação — B06.8g concluído

Objetivo: confirmar FALHOU e histórico terminal único no mesmo commit do recibo positivo, somente por caso importado em teste. Negativa preserva estado/histórico e confere saída financeira nos dois ordenamentos. Arquivos previstos: domínio/mapper, aplicação/portas, adapter terminal/recibo, migration V8 e testes. Riscos: divergência causal, recibo confundido com aplicação, disputa financeira e compatibilidade do evento financeiro. Não criar outro histórico, endpoint, listener ou transporte; nenhuma dependência nova.

Desenho mínimo revisado: operação técnica explícita no domínio, concluir e TransacaoProcessada.v1 continuam APROVADA/REJEITADA. V8 preserva causa imediata e INSERT financeiro, propondo colunas geradas para causas criação/pedido e literal CONFIRMADO no ramo técnico; FKs condicionais e CHECK por tipo/versão/origem/final vinculam histórico FALHOU ao recibo positivo correspondente. [Colunas geradas do PostgreSQL17](https://www.postgresql.org/docs/17/ddl-generated-columns.html) orientam a proposta; suporte/roundtrip/backfill serão provados no banco pinado antes do aceite.

Aplicador sob locks resposta/TX valida pedido e equivalência integral. Positivo recebido isolado ainda PENDENTE precisa concluir; positivo com histórico correspondente retorna antes de Clock; terminal incompatível conflita. Negativa confronta output/criação com financeiro existente. AplicarResultado consultará recibo por TX antes da nova conclusão: negativa exige saída/criação correspondentes, positiva impede contradição. Retorno deve distinguir resposta e histórico opcional. Primeira prova será domínio puro red/green, depois cenário positivo PostgreSQL antes da persistência/aplicação.

TDD do domínio em239d732: 41 testes focados, oito falhas esperadas/zero erros/skips, total12,399s; operação técnica/mapper ainda devolviam PENDENTE e a operação técnica não recusava chamadas em terminais. A primeira invocação parou na sintaxe PowerShell de argumentos e não conta como red. Após implementação mínima, verify local195/29,071s/Checkstyle0 verde. Contrato financeiro recusou FALHOU antes/depois, sem ampliar parser ou concluir.

Primeiro cenário PostgreSQL: POST real via MockMvc, pedido real, confirmação positiva, GET FALHOU, histórico/recibo causais, fonte/outboxes e POST/Location originais preservados. Exclusão do recibo aplicado deve falhar pela FK específica. Caso scaffold ainda não escreve; precisa red de estado antes de V8/persistência. Fixture própria fecha pool antes do PostgreSQL e limpa somente sete tabelas nomeadas. Etapa focada temporária precede verify completo sem reduzir timeout/testes; sai no aceite.

Red positivo em8edd4ac/run38635707815/job116098202786: um cenário/uma falha/zero erros/skips,15,22s (total25,070s), esperado FALHOU observado PENDENTE. Antes de V8, segunda fixture sem Spring usa conexões sem pool no PostgreSQL próprio, migra até V7, semeia por SQL registros APROVADA/REJEITADA e exige V8/backfill preservando cada coluna antiga e o INSERT financeiro anterior. Não é um novo fluxo financeiro real; prova compatibilidade física com dados existentes. Ambos os cenários focados devem estar red antes de alterar schema/aplicação.

Red conjunto em3bdd4fd/run38636150999/job116099716533: dois cenários/duas falhas/zero erros/skips, total34,456s. Aplicação21,16s esperou FALHOU e observou PENDENTE; upgrade1,693s esperou versão8 e observou7. Implementação mínima acrescenta V8, porta específica de escrita técnica no adapter terminal e caso positivo transacional. INSERT financeiro foi apenas extraído para helper comum; sem novo histórico. Verify local195/29,294s/Checkstyle0. Guardas/replay/negativa ainda não implementados: nova rodada inclui22 casos da aplicação e upgrade, exigindo recusas causais, equivalência, negativo simétrico e proteção do financeiro posterior. Esses reds ainda precisam executar; não há aceite.

Red das guardas em27f7226/run38636887434/job116102203096: aplicação22/15falhas6erros em15,54s e upgrade verde1/1,652s; total23/15falhas6erros/25,876s. Positivo causal/HTTP e migração passaram; faltavam replay, negativa e recusas específicas. Implementação reconhece equivalência antes de Clock, distingue positivo recebido/aplicado, valida pedido e saída financeira e protege AplicarResultado por recibo/TX. Consulta usa índices existentes de pedido/TX e causa, sem índice adicional. Testes financeiros mantidos, apenas expectativas dos nomes de constraints substituídas na V8 atualizadas. Primeira atualização local dos mocks usou diretório duplicado e a compilação recusou construtor antigo; corrigida sem contar como red. Verify195/29,168s/Checkstyle0 verde. Green real e caracterizações de rollback/concorrência ainda pendentes.

Caracterizações finais preparadas: 36 cenários da aplicação, incluindo FK de histórico sem recibo/com negativa, saída divergente no replay negativo, rollback após recibo/histórico SQL com retry, corrida confirmação/financeiro em ambos os commits/rollbacks, respostas concorrentes e leitura da negativa após espera real. Gates de teste ficam depois do INSERT/UPDATE real, pg_locks comprova espera, finally libera/cancela/encerra workers; sem sleeps como prova e sem comportamento de produção adicional. São caracterizações das garantias transacionais/locks já implementadas, não novos reds artificiais. Estrutura compilou em10,574s/Checkstyle0. Aceite ainda aguarda execução real, suíte396 e revisão/gates finais.

Green em49f4715/run38637394661/job116103934914: foco23/24,515s e verify completo382/2m23, zero falhas/erros/skips/Checkstyle0; aplicação22 e upgrade real passaram. Expectativas antigas de constraints foram mantidas nos mesmos casos com os nomes vigentes. Documento público passa a distinguir aplicação controlada comprovada de transporte/iniciação operacional ainda ausentes. Caracterizações36+upgrade e revisão final continuam em validação antes do aceite.

Revisão final identificou lacuna em negativo pré-recebido: replay equivalente retornava antes de confrontar financeiro já aplicado. Novo teste semeia recibo negativo após financeiro com outra saída, exige conflito/Clock0 e preservação integral. Precisa red antes da correção; os 36 cenários anteriores e upgrade concluíram etapa focada verde emca9fa7e/run38637854706/job116105515879. Novo total esperado397 (aplicação37 e upgrade1). Feature continua sem aceite até tratar o achado.

Red da revisão em1f3d001/run38638187873/job116106864434: 38 cenários/uma falha/zero erros/skips, total1m38; aplicação37/86,74s. A única falha era a negativa pré-recebida contraditória aceita. Correção elimina o retorno antecipado: negativa equivalente também valida pedido/estado/saída e só evita novo INSERT. Foco temporário retirado; o green será avaliado diretamente no verify padrão397, que inclui o teste novo e toda a suíte afetada. Nenhum teste/timeout reduzido. Aceite final e revisão da correção pendentes.

Aceite final: PR #144 integrada em3e666e6002b4082c7008903d0c693e98f85ae49e após os seis gates do head14ebf15 verdes. Verify run38638819720/job116108800150:397 testes/zero falhas/erros/skips em2m58, Checkstyle0; aplicação37/3,983s e upgrade1/1,620s. Flow38638818830/job116108796312:6 testes verdes/2m17. Compose38638818858/job116109053772 confirmou deltas2/2 e três volumes/GET final/POST original preservados no down/up. Images38638819290 e Scan38638818845 verdes. Revisão final sem bloqueantes; foco temporário retirado.

Inventory38638819120/job116108797123 mantém quatro alvos79/222 e três IDs conhecidos47884/47890/84782; sem aprovação global de segurança. Checkoutf3dc54e1fb89da6852db922499a0233137369e1d; artifact11929182832, SHA256241515b9f279ebd754c2fa745a5b9be7480cdfe759a89d670ef850db4e3625b5. PostgreSQL real comprovou V8/backfill/constraints. Preparações e pendências acima são histórico; aplicador somente importado em teste, sem transporte, endpoint ou início operacional.

### 9.91 Parser da resposta de encerramento — B06.8h concluído na PR #146

Decisão: parser próprio package-private EncerramentoTransacaoRespondidoMessageParser, sem bean/listener. Traduz envelope v1 e propriedades AMQP para RespostaEncerramentoRecebida; causa é o pedido, creationEventId é a criação original. Conferência com pedido durável permanece no aplicador. CONFIRMADO omite outputEventId (inclusive null explícito é recusado); DECISAO_EXISTENTE exige UUID de saída financeira. Sem dependência nova, transporte, alteração do parser financeiro ou ativação operacional. Riscos: negativa incompleta, IDs confundidos e conteúdo externo em erros.

TDD local offline: primeiro cenário executou1/1falha/0erros/0skips em33,852s, pois o scaffold retornava null; implementação mínima passou1/28,911s. Negativa executou2/1falha/0erros/0skips em29,488s, recebendo CONFIRMADO/sem output indevidamente; mapeamento mínimo passou2/27,230s. Matriz executou121/118falhas/0erros/0skips em26,979s antes das guardas; após validações passou121/29,172s. ObjectReader local rejeita conteúdo após envelope sem alterar ObjectMapper compartilhado; erros fixos por campo/JSON/AMQP sem causa. Caracterizações adicionais cobrem extras/UUIDs hexadecimais maiúsculos/offset equivalente, output válido recusado no positivo e mapper preservado; não se alega novo red nesses casos já implementados. Logs ignorados .local/evidence/b068h-*. Revisão somente leitura sem bloqueante no código, recomendação de saída válida no positivo incorporada. Foco final/regressão e gates completos ainda pendentes; parser isolado não prova broker, ACK, aplicação ou irreversibilidade da causa. Limites de tamanho e política de chaves JSON duplicadas não são definidos por este incremento, como no parser financeiro.

Validação local final: foco125 novos +79 financeiros +13 DTO =217 testes em26,469s; verify offline com seletor da seção11 passou320/42,220s, zero falhas/erros/skips e Checkstyle0, JAR gerado. Compila toda a infraestrutura sem executá-la. Aviso CDS permanece visível, sem agente dinâmico; nenhuma supressão. UTF-8 estrito dos cinco arquivos e git diff --check passaram; avisos LF/CRLF são normalização do checkout. Revisão assistida final somente leitura sem bloqueantes, incluindo as quatro caracterizações finais. Suíte completa522 e seis gates remotos ainda exigidos antes de integrar; nenhum teste temporário ou workflow alterado.

Aceite do código6433c6c: seis gates verdes na PR #146. Transações239/run38788361164/job116606139517 passou522/3m02, zero falhas/erros/skips e Checkstyle0; parser125/0,214s. Nenhum warning de conexão fechada ou agente dinâmico, CDS1 visível. Flow138/run38788361334/job116606139311 passou6/1m55; Images105/run38788361515/job116606140664 passou1/71,99s. Compose105/run38788361274/job116606140335 confirmou deltas2/2 e três volumes/GET final/POST original após down/up. Scan225/run38788360977 verde. Inventory94/run38788361087/job116606138393 manteve quatro relatórios79/JAR222/imagem e mesmos três IDs47884/47890/84782; checkoutd8091917662f289bbb2d0dffca4e6068cb765775, artifact11998975706, SHA25664f75ca73802003a0caf4495e3e69c9e08ba762876f51b9bed834df0eaf91af1. Inventário não é aprovação global de segurança. Revisão assistida sem bloqueantes e listas de reviews/threads remotos vazias. Integração condicionada a todos os gates do último SHA documental; nenhuma capacidade operacional anunciada.

Aceite final B06.8h: PR #146 integrada em6b24e5862019b16c4bbd30117430db3c7905caf5 após seis gates do head5e5d3ed verdes. Transações240/run38789063686/job116608570611 passou522/3m02, zero falhas/erros/skips/Checkstyle e warnings de conexão fechada/agente dinâmico; parser125. Flow139/run38789064134, Images106/run38789063798, Compose106/run38789064033, Inventory95/run38789063708 e Scan226/run38789063761 verdes. Inventário manteve79/222 e mesmos3CVE, checkout424c57c94e8c4b4f4dfe9790d0eb8a3b0c6f2681/artifact11999791240/SHA256d0a9fc1c5ba805db7b2454420fe8a1652a5528309768b3c346f83ffb5678bc52. Revisão final assistida sem bloqueantes, reviews/threads remotos vazios, main sincronizada. Pendências preparatórias acima são históricas; parser isolado não ativa transporte.

### 9.92 Parser do pedido de encerramento — B06.8i em TDD

Decisão: parser isolado package-private no processador, sem bean/listener/dependência, conforme backlog. Deve conferir causationId=creationEventId antes de construir PedidoEncerramentoRecebido (DTO não conserva causa separada), motivo único controlado e evidenceRef UUID opaco. O parser não comprova autoridade nem validade externa da evidência; transporte descartável posterior precisa provas de roteamento, durabilidade, replay e ACK após commit. Refinamento revisado somente leitura dentro do cenário controlado aprovado. Arquivos: novo parser/teste e registros; preservar parser financeiro.

Primeiro red1/1falha/0erros/0skips,39,422s por retorno null; mapeamento mínimo green1/34,110s. Causa diferente red2/1falha/0erros/0skips,30,055s por aceite indevido; comparação anterior ao DTO green2/33,107s. Matriz115/111falhas/0erros/0skips,26,386s antes das guardas; validações green115/31,450s. Caracterizações de extras/UUIDs maiúsculos/offset e preservação do mapper nasceram verdes; foco final117 novos+20 financeiros+9 DTO=146/26,180s. Logs ignorados .local/evidence/b068i-*. Verify local, revisão final e CI completo339/gates ainda pendentes; parser não comprova transporte, ACK ou autoridade.

Validação local final: verify offline com seletor da seção11 passou217/49,680s, zero falhas/erros/skips e Checkstyle0, JAR gerado e todos os testes compilados. Sem execução de infraestrutura local. CDS permanece visível, sem supressão; revisão assistida final somente leitura sem bloqueantes. UTF-8/diff e hook serão verificados antes da publicação. Nenhum workflow alterado ou teste temporário; CI completo339 e seis gates finais ainda exigidos antes da integração.

João autorizou em15/10 a exceção da PR #118 somente para node kind e componentes internos padrão em runner CI hospedado/descartável. Limites registrados em AGENTS§5; nenhuma autorização local ou externa. Revisão somente leitura confirmou baseline oficial kind0.33.0/kubectl1.36.4/node1.36.4 e hashes propostos; execução continua pendente. Retomar a proposta na main atual após integrar o parser, incluindo autenticação Read já aprovada e cargas por host/cluster, sem recuperar documentos antigos da branch.

Aceite final B06.8i: PR #147 integrada em5e3a73a6b47d5f68537513f10a465b8e0011a3f8 após seis gatesd51947c verdes. Processador233/run38791206100/job116615919804 passou339/8m07, zero falhas/erros/skips/Checkstyle e warnings Hikari/agente dinâmico; parser117/0,098s. Flow141/run38791206141 passou6/1m50; Images108/run38791206135 passou1/69,38s; Compose108/run38791206130 e Scan228/run38791206081 verdes. Inventory97/run38791206150 mantém79/222 e mesmos3CVE; checkout9334a9922eead5e456e5a98b41a3557ad2bb48ba/artifact11999723581/SHA2566393b5c6bd68bb2e80d08dc4f7569b86d8706007e82bd42d89d7c482855faf13. Revisão sem bloqueantes e nenhum review/solicitação pendente. README/demo corrigidos, exceçãoCI registrada; main sincronizada. Preparações acima são históricas, transporte continua pendente.

### 9.93 Kubernetes startup e persistência no CI — B07.5a em validação

Após autorização específica de João em15/10, retomados somente arquivos infra/k8s da proposta9a885cb/PR118 na main atual. Novo workflow ativo em .github/workflows/credpay-kubernetes-ci.yml, sem recuperar documentos antigos. Mesma baseline kind0.33.0/kubectl1.36.4/node1.36.4 e hashes, metadados oficiais reconferidos em15/10 antes de downloads. Necessidade: Kubernetes local reproduzível previsto no plano; binários baixados só no workspace CI, checksums exigidos antes da execução, nenhuma instalação global/local. Nenhuma mudança de Java, dependência dos serviços ou imagem baseline por este incremento.

Aceite:13recursos/cinco serviços Ready, apps UID10001/mounts/token0/sem privilégios, probes UP e três PVCs Bound; recriar Pods PG/Rabbit conserva histórico Flyway/exchanges e mesmos PVC/PV. Apps desligados durante recuperação Rabbit impedem redeclaração de mascarar perda. Não prova fluxo financeiro, ativação de consumidor, HA ou sandbox. ExceçãoCI/mounts internos/cleanup e riscos em AGENTS§5 e infra/k8s/README.md.

Atualização operacional: autenticação Read existente no host; PG/Rabbit pinados puxados no host e carregados com apps no kind, sem credencial no node. imagePullPolicy Never nas cinco imagens torna cache/ref incorretos falha explícita; primeiro smoke precisa provar compatibilidade das referências @digest com o runtime. Kubeconfig/contexto próprios, marcador só após verificar cluster ausente e cleanup só desse nome run/attempt. Chamadas kubectl/curl limitadas; diagnóstico sanitizado somente de nomes/estados/razões. Riscos: identidade de cache, startup/persistência e limites de recursos; nenhum teste/timeout reduzido preventivamente.

Verificação local: Parser PowerShell0 erros, Kustomize13 recursos com kubeconfig explícito no workspace e sem acesso a servidor. Configuração operacional não exige red artificial de negócio. Revisão assistida sem bloqueante para primeiro CI, risco de cache identificado acima; prova real/gates ainda pendentes. João também escolheu explicitamente migrar plataforma/imagem corrigidas com baseline revisada e testes completos antes de fechar v1; não houve aceite temporário dos três achados. Migração é próximo incremento separado, ainda sem dependência/imagem substituída.

**Experimentos CI:** run38793287359/head500433a carregou imagens, mas as três referências de infraestrutura @digest ficaram ErrImageNeverPull/PVCsBound. Correção mínima: aliases locais derivados das fontes pinadas, sem mudar conteúdo/Never; verify-image-cache compara IDs fonte/alias/CRI. Run38794494002/head00f8169 comprovou igualdade dos dois IDs e cinco PodsRunning/trêsPVCsBound, mas falhou em exec antes do aceite. Diagnóstico fixo adicionado sem saída/argumentos sensíveis; run38795369580/head5bfff25 localizou id/exit1. Cleanup dos clusters passou.

**Causa do exec e experimento mínimo:** PowerShell consome o token -- sem aspas ao vincular argumentos da função Kube. Reprodução local com função que serializa somente argumentos fictícios observou exec/example/id/-u, sem separador; usando '--' preservou exec/example/--/id/-u. Corrigidas as quatro chamadas exec (UID, curl, Rabbit e SQL) com literal entre aspas. Imagens não alteradas, nenhuma instalação/limite/teste removido. Próximo CI deve comprovar startup/persistência completos; PodsRunning e cache correto não equivalem ao aceite.

**Green real:** Kubernetes #4/run38795937792/job116632220007 em99356e4 passou o smoke completo e cleanup. Marcadores: identidade fonte/alias/CRI iguais; cinco serviços Ready, UID10001/mounts0/probesUP/PVCs3Bound; novas UIDs dos três Pods com mesmos PVC/PV e hashes Flyway; exchanges recuperadas com apps ausentes. Smoke~82s, sem teste/timeout reduzido. Scan233/run38795937845 verde. Revisão assistida confirmou quatro separadores literais e demais argumentos preservados. Documentação pública atualizada ao resultado; gates do último SHA ainda necessários antes do merge. Fluxo financeiro no cluster não foi executado.

**Integração B07.5a:** PR #148/9adf3d3 integrada após Kubernetes#5/run38796555607/job116634355726 e Scan234/run38796555554 verdes no último head5ec82ec. Smoke~81s confirmou novamente todos os marcadores e cleanup. PR histórica#118 encerrada como substituída, branch preservada.

### 9.94 Migração da plataforma e imagem corrigidas — B08.6c

João autorizou explicitamente em15/10 migrar para plataforma/imagem corrigidas, com baseline revisada e testes completos antes de fechar v1. Não há aceite temporário dos achados. Necessidade: correções públicas Spring47884/47890 estão na linha7.0.9; Framework6.2.20 exige suporte Enterprise. OpenSSL84782 precisa pacote corrigido. Sem suporte pago, implantação externa ou mudança de negócio.

Baseline registrada antes da resolução: Java21/Maven3.9.16 preservados; parent/plugin Spring Boot4.0.8, Framework7.0.9, Tomcat11.0.24, Jackson3.1.5, AMQP4.0.5, Hibernate7.2.24.Final, Flyway11.14.1, JDBC42.7.13, Netty4.2.17.Final, Testcontainers2.0.5/JUnit6.0.3 e Mockito5.20.0 pelo BOM. Remover overrides antigos Tomcat/Jackson/Netty/JDBC; preservar provisoriamente Rabbit client5.34.0, pois BOM5.27.1 rebaixaria correção anterior, e provar compatibilidade real.

Fontes oficiais: [BOM4.0.8](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.0.8/spring-boot-dependencies-4.0.8.pom), [requisitos](https://docs.spring.io/spring-boot/4.0/system-requirements.html), [migração](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide). Checksums SHA256 dos POMs oficiais consultados, não dos JARs: dependencies64ee29cc143cb36e5ec83dc3ca5a99c9313693b2e7cfc9a0d0cb3a77ab4a837d; parent46977ea43e2b1755bddffe8fb9c95464717e82e1371e5c4128fbeb767bc6f26b; pluginccf426e3ebc70971ba89b6678d5fc2bc538f973af808021a12ff5abaed81f698.

Imagem candidata oficial eclipse-temurin:21.0.12.1_1-jre-noble, indexsha256:000fd431958bc81a24abe1e8e5f0f0fd3ae365a594bd50aadb20696805f9408c, amd64sha256:7fd597bf48c8bb13a7a3fb227f8366dec0423f78775d4b4f7e30409204af8627. [Metadata DockerHub](https://hub.docker.com/v2/repositories/library/eclipse-temurin/tags/21.0.12.1_1-jre-noble) e [Dockerfile fixado](https://github.com/adoptium/containers/blob/511f9356dc4d50932a0a5f8cfb0f87ed1aef4f07/21/jre/ubuntu/noble/Dockerfile). Attestationmanifest48760a817c87cc839519902901f71bf829ca58f3aa0236112b1012e2f8cf0586/SPDXblob e8e5884c83ba0525370b5af18028d05cb9a30b66a8bd3397d16386341ddea503 vinculados ao subjectamd64 declaram libssl3t64/openssl3.0.13-0ubuntu3.16, correção confirmada pelo [Ubuntu](https://ubuntu.com/security/CVE-2026-84782). Metadados/SBOM lidos antes, sem camadas/pull; inventário dos apps finais ainda obrigatório.

Arquivos previstos: POMs/Dockerfiles e imports/adaptações Boot modular, Jackson3, Testcontainers2 e retry AMQP nativo; documentação da stack/baseline/risco. Riscos: JSON decimal/string/nanos, descoberta e autoconfiguração, JPA/SQL e ciclo de containers, retry com duas repetições/três tentativas e rollback por tentativa. Não adicionar Spring Retry legado; preservar recoverer sanitizado e recusa permanente por cadeia de causas. Migração operacional não exige red artificial de compilação; alteração comportamental exige TDD real. Não remover cenários nem relaxar contratos para obter verde.

Aceite: suítes completas dos dois serviços + Flow/Images/Compose/Kubernetes/Inventory/Secret Scan e Checkstyle no último SHA; quatro relatórios íntegros com hashes/IDs/scanner/bases, ausência comprovada dos três CVEs e triagem de qualquer novo HIGH/CRITICAL. Conferir bibliotecas efetivas/BOOT-INF/lib contra inventário e pacote OpenSSL real. Contagens79/222 são evidência histórica, não limiar: explicar diferenças de composição mantendo cobertura Java/OS e severidades brutas. Sem supressão/ignore-unfixed ou alegação de segurança por Inventory verde. Sandbox, autoridade operacional e ensaio seguem pendentes.

**Primeira adaptação e evidência local:** imports Boot modular/Jackson3/TC2, starters webmvc/flyway/testes específicos, PostgreSQLContainer sem generic e AutoConfigureTestRestTemplate explícito. Retry AMQP nativo com maxRetries2/backoff1s/2s/excludes causas e recoverer original; sem dependência Spring Retry legado. Ambos códigos principais compilaram; E2E tinha catch IOException que Jackson3 não lança, adaptado para JacksonException sem alterar mensagem sanitizada. Confirm AMQP agora record: isAck marcado para remoção substituído por ack. Outros avisos deprecated ainda visíveis, sem supressão.

A primeira resolução encontrou AccessDeniedException ao escrever lastUpdated no cache Maven externo; não alteradas permissões. Repetição usa settings/global-settings vazios e repositório em .local/m2 do workspace, somente dependências necessárias à baseline. Transações test-compile verde/Checkstyle0 em1m06, incluindo todos os testes compilados; execução real Docker continua somente CI. Não comprova sandbox/allowlist de rede.

**TDD da fronteira JSON:** revisão oficial identificou FAIL_ON_TRAILING_TOKENS agora true por padrão no Jackson3. Parsers com ObjectReader explícito continuam estritos, mas duas fixtures de isolamento agora constroem mapper permissivo explicitamente para provar que o parser não o modifica. Parser TransacaoCriada ainda dependia da configuração compartilhada. Novo teste com mapper permissivo+dois documentos observou red real:1teste/1falha/0erros/skips, esperado exceção observado aceitação, total1m00 (log.local/evidence/b086c-parser-red.log). Só então criado ObjectReader local.with FAIL, preservando mapper compartilhado. Decisão: todas as quatro fronteiras exigem um único documento JSON, sem depender de default global; não adicionada permissividade para mascarar migração. Green focado/suítes ainda em execução.

**Green parcial e regressão HTTP observada:** processador142 testes focados/0falhas/erros/skips/48,270s (parsers117+21 e retry4), Checkstyle0, CDS visível. Transações218 focados: parsers125+79 e retry4 verdes; controller2falhas pelo type ausente, health3erros por RestTemplateBuilder ausente. [ProblemDetail Spring7](https://github.com/spring-projects/spring-framework/blob/v7.0.9/spring-web/src/main/java/org/springframework/http/ProblemDetail.java) agora deixa type null por padrão. Correção mínima após red existente: setType about:blank explícito nos seis handlers, preservando contrato. Necessidade concreta de teste modular: adicionar spring-boot-starter-restclient-test4.0.8 gerenciado, scope test nos dois POMs antes de resolver, conforme [starter oficial](https://github.com/spring-projects/spring-boot/blob/v4.0.8/starter/spring-boot-starter-restclient-test/build.gradle); fornece módulo restclient/RestTemplateBuilder requerido pelo TestRestTemplate, sem cliente HTTP novo no runtime. Não reduzir asserções ou remover healths.

**Compatibilidade HTTP green:** controller7 + management3, total10/zero falhas/erros/skips/1m10 após type explícito e starter de teste. Revisão estática dos POMs/Dockerfiles/adaptações sem bloqueantes para draft#149; oito gates iniciados em8ff6c11. Nenhuma entrega aprovada antecipadamente.

**Inspeção dos JARs e baseline complementar antes da resolução:** ambos pacotes locais contêm98libs; Framework7.0.9/Tomcat11.0.24/Boot4.0.8/AMQP4.0.5/Rabbit5.34.0/JDBC42.7.13/Hibernate7.2.24.Final/Flyway11.14.1/Netty4.2.17.Final e Jackson3.1.5 conferidos. Jackson2.21.5 também está empacotado: dependency:tree confirmou Flyway11.14.1→jackson-databind2.21.5/core2.21.5, não adaptação duplicada da aplicação. Necessidade concreta: impedir regressão da correção B08.6b.2; propriedade correta separada do Boot4 é jackson-2-bom.version2.21.7, com annotations2.21 segundo BOM. Mesma baseline2.21.7 já aprovada e fontes em9.71, sem impor2.x ao Jackson3. Novo pacote/scan ainda exigidos.

Packages simultâneos compartilharam cache em resolução e processamento exibiu POM transitivo httpcomponents-parent13 temporariamente vazio, apesar de BUILD SUCCESS. Não aceitar somente exit0: POM depois tem30210bytes, SHA256e4287867035856c737420368dd586e5e57e702098135840cf3d73e9c8363d7b3; repetir resolução/package sequencialmente e exigir ausência do aviso. Logs ignorados preservados, nenhuma permissão externa alterada.

**Baseline complementar após Inventory99, antes de resolver os patches:** run38798451402/job116640934049 em8ff6c11 reconheceu100pacotes/JAR236/imagem, HIGH10/CRITICAL3 por alvo. Três achados originais não constam da saída, mas a migração reintroduziu Tomcat65182/65905/68525 em11.0.24 e cinco IDs Jackson nas linhas2.21.5 e3.1.5. Não aprovar segurança com esse resultado. Tomcat11.0.27/core/EL/WebSocket na mesma linha11: [changelog oficial](https://tomcat.apache.org/tomcat-11.0-doc/changelog.html), [correções](https://tomcat.apache.org/security-11.html), Central metadata e POMs publicados conferidos. SHA256 dos POMs27: core36b7fee41fa8eac7a9b9654aa3add6f71d1cde5f8a979828b1991ff7af379252; ELd278f37f85457665d695197124cf7c2c29c28caedebebc99e9be99689f950945; websocket0a6546463fc61ef2c1a3b08c24a8296fcc4f3683829fb4971efb8b1a081d94a9. Jackson3 BOM3.1.7 na mesma linha3.1, [release oficial](https://github.com/FasterXML/jackson/wiki/Jackson-Release-3.1.7), POMsha25626c28ddf86ee17de2da550e0e8e88a14ed22370c880d813c88618df5f67e27ff; cinco IDs corrigidos nessa linha. Jackson2 BOM2.21.7 preserva patch transitivo Flyway. Overrides específicos documentados substituem os valores vulneráveis do BOM; novas suítes e inventário obrigatórios, sem supressão.

**Regressão real de compatibilidade:** Processador235/run38798451527/job116640935050 executou340 testes/1falha/0erros/skips; único erro no helper aguardarOcupacaoDlq, esperado Integer2 observado Long2. API Spring AMQP4 mudou representação da contagem; cenário de DLQ cheia/rejeição/entrega permanece. Correção é comparar valor long de Number em ambos os pontos do helper, sem ampliar prazo ou reduzir contagem. Outros sete gates de8ff6c11 passaram, mas Inventory99 não aprova seus achados. Correção operacional de publicação: três fixtures MockMvc tinham impressão automática do corpo no erro (observada no red local); configurar printNONE, mantendo assertions e diagnóstico sanitizado.

Patches verificados localmente: Transações218 testes focados verdes/1m04; Processamento145 verdes/57,885s, Checkstyle0, incluindo parsers/retry/management e compilação de todos os testes. Revisão assistida sem bloqueantes: contagem exata DLQ/prazo5s/polling50ms preservados; MockMvc altera somente impressão automática; POMs simétricos. Green real do helper exige suíte CI, sem Docker local. Archive Inventory99 conferido com digest2c95ccf71d6c52d4554b15275cbd6e260807d576f83a4a536d92e2efd2a578b8: seis arquivos permitidos, checkouta29cd87f1502e9cfe23ab4aa9b0c791dfbf7ec71, três CVEs originais ausentes nos quatro relatórios completos; HIGH10/CRITICAL3 ainda exigem os patches acima. Sem alegação de segurança concluída.

**Inventory100 real dos patches:** run38827148221/job116737137374 em a089e5c, checkoutaeaf429772a2dc89137ce485c5541e800b7f2266, artifact12015274569, SHA256cdcc87664378764dea9edaca343842edd53fc9d65f1481778c044771b91f2e5f. Quatro relatórios completos HIGH0/CRITICAL0/UNKNOWN0;100pacotes porJAR236 porimagem. Restam3MEDIUM/JAR e25MEDIUM22LOW/imagem, preservados sem exceção/supressão. Os3MEDIUMJava são amqp-client5.34.0/106121/106122/106123, corrigidos em5.35–5.36.1 segundo scanner; não se declara ausência de vulnerabilidades ou aceite operacional de produção. B08.6c trata HIGH/CRITICAL; inventário contínuo preserva demais achados.

Archive100 teve hash e seis arquivos permitidos conferidos; os98JARs BOOT-INF/lib locais de cada app correspondem a pacotes reconhecidos, sem biblioteca perdida na migração. Ambos mantêm Rabbit5.34.0, Framework7.0.9, Tomcat11.0.27, Jackson3.1.7 e Jackson2.21.7/annotations2.21. Comparação com Inventory97:79→100 pacotesJava,29adicionados8removidos; modularização Boot, Jackson3, Netty4.2 e Hibernate explicam entradas; saem SpringRetry/spring-jcl e módulosJackson2 integrados/substituídos na nova linha. OSJammy→Noble explica222→236 totalimagem; nenhum limiar relaxado. Packages sequenciais offline passaram em11,529s/19,605s semWARNING/FATAL, eliminando aviso transitório do cache concorrente.

**Prova operacional complementar da imagem:** relatório filtrado preserva Version3.0.13, mas não o ReleaseUbuntu. Acréscimo no smoke existente usa dpkg-query diretamente nos dois containers dos apps UID10001 para exigir libssl3t64/openssl3.0.13-0ubuntu3.16 completos, já conhecidos pelo SBOM do digest pinado. Nenhum container/dependência/mount/rede novo ou código de produção. Inspeção de baseline não exige red artificial de negócio. Test-compile local/Checkstyle0 passou em17,331s, revisão assistida sem bloqueantes; execução Images no head correspondente ainda obrigatória. Registros/guias públicos atualizados para Boot4/TC2/Noble, preservando histórico anterior.

**Green completo a089e5c:** oito gates passaram: Transações243/run38827148468, Processador236/run38827148232, Flow144/run38827148307, Images111/run38827148263, Compose111/run38827148322, Kubernetes8/run38827148309, Inventory100/run38827148221 e Scan237/run38827148324. Processador340/zero falhas/erros/skips/8m40, fixtureTopology4/370,2s; helper agora observa DLQ cheia/recuperação real, Hikari0/dynamic-agent0/Checkstyle0. Nenhum prazo/cenário reduzido. Prova dpkg complementar e documentação exigem nova rodada do head final antes de merge; verde acima não é transferido automaticamente.

**Aceite final B08.6c:** PR #149 integrada em7e58bde, head4d41dca com oito gates verdes: Trans244/run38828265713, Proc237/run38828265651/job116740744007 (340 testes, zero falhas/erros/skips,8m29, Checkstyle0; topology4/371,4s), Flow145/run38828265671, Images112/run38828265652, Compose112/run38828265614, K8s9/run38828265556, Inventory101/run38828265557 e Scan238/run38828265674. Images112 comprovou nos dois apps o ReleaseUbuntu completo libssl3t64/openssl3.0.13-0ubuntu3.16, três fases, teste1/75,20s. Inventory101 archive12015653544/SHA256a19f3a29da6c2dd958d777c230ff7428e4945c233b1d3b672f375a354de722e0/checkoutdb7308bc02b8cedbfb6a6b74d2fc4f15b8eb32b0 conferido: seis arquivos, quatro relatórios completos100/236, HIGH0/CRITICAL0/UNKNOWN0, demais achados preservados. Scanner0.75.0/DB2026-10-15T19:09:25Z. Revisão sem bloqueantes, nenhuma revisão remota pendente, main sincronizada. Não conclui v1/sandbox/auditoria nem autoriza implantação.

### 9.95 Interface de demonstração Angular — briefing preservado, implementação adiada

Em15/10 João considerou frontend Angular e depois pediu priorizar o backlog, mantendo somente o briefing para outra etapa. docs/FRONTEND_BRIEF.md preserva jornada, prompt visual e contratos conferidos no controller. API atual expõe somente POST/transacoes e GET/transacoes/{id}, sem lista/estatísticas/histórico; design não deve fabricar essas fontes. Frontend não integra o fechamento da v1 atual.

Documentação/brief verificados por UTF-8 estrito e diff-check, sem red artificial. Nenhum Angular/Node/pacote instalado, tela gerada no Stitch ou serviço publicado. Busca de plugins não retornou integração Stitch; não se afirma indisponibilidade universal. Baseline/implementação ficam para etapa posterior; uma frente de código no backlog atual.

**Referências recebidas em2026-10-16:** João forneceu PNG/HTML/DESIGN.md e autorizou localizar as demais exportações ZIP em Downloads, reiterando que frontend só virá depois do backend. docs/frontend/references conserva quatro arquivos PNG: consulta mobile203695bytes e nova transação mobile191703bytes com cabeçalhoPNG/IHDR válido; dois originais28bytes sem PNG válido, preservados como lacuna. Guia comum deduplicado; quatro HTMLs mantidos, somente espaços finais de nove linhas normalizados. Manifesto registra doze entradas/origens, SHA256/tamanhos originais e salvos e transformações; PNGs não foram editados. Atributos Git preservam bytes nos clones. Hashes/tamanhos/UTF8 estrito conferidos, diff-check final e Gitleaks8.30.1 dir exit0/zero achados. Primeiro check detectou espaços e o manifesto gerado precisou LF; ambos corrigidos antes do aceite, sem suprimir checks. Nenhum HTML executado, rede de assets acessada ou frontend implementado. HTTP202/mTLS/SLA ilustrados não representam capacidades comprovadas do backend.

### 9.96 Transporte de encerramento em cenário controlado — B06.8j

Objetivo/aceite inicial: dois JARs reais, bancos próprios e RabbitMQ descartável devem transformar POST PENDENTE em GET FALHOU mediante pedido/resposta reais e conferir causalidade após commit. Primeiro teste executará transportes ainda vazios para observar PENDENTE em vez de FALHOU; só depois entra a implementação. Próximas provas: replay, recuperação e decisão financeira anterior, sem semear resultado financeiro. Os seis cenários financeiros existentes permanecem no mesmo workflow.

Decisão antes de editar: novas mains somente em src/test dos dois módulos, sem estereótipo Spring, registram programaticamente os casos controlados antes do refresh e exigem proxies transacionais. PropertiesLauncher recebe cópia explícita somente dessas classes; fixtures ausentes do JAR publicado. Novo EncerramentoCredPayE2E coordena processos via stdin limitado/saídas fixas, não endpoint HTTP. Aplicativos recebem somente credenciais do próprio banco. Transporte manual da fixture usa outbox real, parsers reais e confirmação/retorno antes de marcar publicação, commit antes de ACK. Filas próprias não ativam listener operacional nem concedem autoridade de encerramento a evidenceRef. Sem dependência nova.

Arquivos previstos: duas mains test-only, novo E2E, workflow de fluxo, task/spec/backlog. Riscos: fixture descoberta indevidamente, classloaders diferentes, transação ignorada, ACK antecipado, publicação marcada sem rota e dados em logs. Mitigações verificadas por ausência no JAR/cópia allowlist, bootstrap e proxy reais, consultas externas e cenários incrementais; diagnóstico fixo sem corpos. Docker indisponível localmente: compilação/checkstyle local e red/green comportamental no CI real, sem alegar execução local.

Red observado aa9eb0f/Flow147/run38829757314/job116745569144: seis casos financeiros verdes/143,6s; novo cenário1/1falha/0erros/skips/19,48s, GET esperadoFALHOU observadoPENDENTE. Sete totais/1falha/2m49. Bootstrap/proxies/classloader e pedido real funcionaram, sem erro de compilação/ambiente mascarando o red. Só depois implementado transporte mínimo nas fixtures: filas quorum duráveis próprias, mensagens persistentes lidas da outbox, confirmações correlacionadas sem retorno antes de marcar published_at, conversão das propriedades recebidas/parser real/caso proxy antes do ACK. Replay/recuperação e prova externa antes de ACK ainda pendentes.

Primeiro green35574ad/Flow148/run38830308007/job116747329571: sete casos, zero falhas/erros/skips,2m40; seis financeiros135,8s e encerramento1/19,05s. POST/PEDIDO/RESPOSTA/GETFALHOU causal comprovados. Compilações locais anteriores16,937s/13,090s/Checkstyle0, revisão sem bloqueantes. Não transfere esse green para mudanças posteriores.

Próximo red: dois casos parametrizados (processador/transações) consultam commit por conexão independente e exigem ready0/unacked1 antes de encerrar somente o filho consumidor. Scaffolding CONSUMIR_PAUSADO ainda executa consumo/ACK antigo antes de emitir COMMITTED, portanto deve observar unacked0. Leitor limitado espera ACK do coordenador para liberar protocolo também no finally da falha. Após red, mover ACK para depois dessa janela, forçar queda e provar ready1/unacked0/reentrega com snapshot completo preservado no reinício. Caracterizações complementares do primeiro positivo conferem nanos completos do pedido, micros da resposta, chave/dados originais, publicações e replay de pedido/resposta/POST; não se inventa red para regras já implementadas em TDD.

Red ACK observado146222d/Flow149/run38831027757/job116749587901: nove casos, duas falhas esperadas, zero erros/skips,3m15. Seis financeiros e positivo causal/replay passaram. Ambos casos parametrizados leram commit externamente, mas exigiram ready0/unacked1 e observaram ready0/unacked0 (pedido e resposta). Somente depois, CONSUMIR_PAUSADO passa a manter canal/entrega abertos entre retorno do proxy e ACK explícito no mesmo leitor. Próximo green deve observar reentrega real após término forçado do filho e snapshots estáveis.

Green ACK b0e06c6/Flow150/run38972227826/job117213094608: nove casos/zero falhas/erros/skips/2m56; financeiro6/120,5s e encerramento3/51,90s. Ambos consumidores provaram commit por conexão externa, ready0/unacked1, término forçado do filho, ready1/unacked0, reinício no mesmo banco/broker e consumo equivalente sem alterar snapshots completos. Revisão sem bloqueantes; local antes do push19,281s/15,214s/Checkstyle0. Não afirma recuperação operacional de produção.

Próximo red de integração: três casos descrevem criação atrasada bloqueada e decisão financeira anterior APROVADA/REJEITADA preservada. Pedido nasce ainda PENDENTE; a decisão deve ser tomada pelo caso real do processador, nunca semeada. Transporte financeiro próprio da fixture começa vazio: espera-se recibo bloqueado1/observado0 e DECISAO_EXISTENTE/observadoCONFIRMADO, não falha de protocolo/SQL. Só depois conectar outboxes/parsers/casos financeiros existentes em filas próprias; seis cenários operacionais financeiros permanecem intactos. Arquivos: as três fixtures, task/spec/backlog. Risco: mascarar criação atrasada como decisão ou substituir saída original; snapshots incluem todos os recibos de bloqueio.

Red final19f580a/Flow151/run38972875640/job117215230481: doze casos/três falhas esperadas/zero erros/skips/3m25; financeiro6/135,4s, encerramento6/64,94s. Nove anteriores verdes. Criação atrasada esperava recibo1/observou0; ambos valores financeiros esperavam DECISAO_EXISTENTE/observaramCONFIRMADO. Só depois os comandos financeiros da fixture foram ligados às outboxes reais, propriedades recebidas/parsers e casos proxy existentes; filas quorum próprias, sem nova tabela/bean de produção/dependência ou decisão financeira inserida por SQL.

**Aceite B06.8j:** PR #150 integrada emfeb0ab6ffa8df4b5cf8eaa4b74e6e5355993396e após oito gates do head0c36163 verdes: Trans252/run38973759664/job117218355132 (522/2m37), Proc245/run38973759624/job117218603317 (340/8m31; topology4/371,5s), Flow153/run38973759671/job117218342015 (12/3m08, seis próprios/58,01s), Images120/run38973759672, Compose120/run38973759641, K8s17/run38973759658, Inventory109/run38973759768 e Scan246/run38973759751. Zero falhas/erros/skips/Checkstyle0. Positivo/replays, dois commits externos antes ACK com queda/reinício/reentrega, criação atrasada bloqueada e decisões APROVADA/REJEITADA anteriores preservadas comprovados. Seis cenários financeiros anteriores mantidos; revisão final sem bloqueantes, nenhuma revisão remota pendente, main sincronizada. Marco1 encerrado no recorte controlado; autoridade operacional continua fora da API.

Inventory109 archive12077229224/SHA256dbba7dd011b306b8c9fed14a473b3ff7d52214d0c7ca9f0aeb8a00de27153bfb validado: quatro alvos completos100/236, HIGH0/CRITICAL0/UNKNOWN0; MEDIUM3/JAR e32/imagem/LOW22imagem preservados. Aumento25→32MEDIUMimagem com base atualizada fica visível. Auditoria disponível da candidata: oito logs finais e delta80/80 revistos no corte de enumeração2026-10-16T22:07:07Z, observação final22:18:33Z; zero matches nas seis regex declaradas e zero indicadores de corpos financeiros no delta, não prova universal de ausência. Histórico1188/1189logs revistos e89/94ZIPs; delta9ZIPs adicionais conferidos. Um log com TRANSPORT_CLOSED e cinco artifacts sem conteúdo revisto continuam lacunas; B08.1 permanece aberto. Nenhum novo ciclo automático em main ou redução de escopo por essas lacunas. Próxima implementação: B07.5b, fluxo no cluster descartável existente.

### 9.97 Fluxo no cluster descartável existente — B07.5b

Objetivo/aceite antes de editar: depois do startup/persistência já comprovado, preparar e conferir políticas/topologias antes de ativar consumo, provar POST/GET APROVADA/REJEITADA e replay, depois indisponibilidade do processador conserva PENDENTE e a criação até a recuperação causal. Sem Java, dependência, imagem, privilégio ou destino novo. Mesma exceção CI e limites de AGENTS§5; nenhuma execução de node no computador de João.

Primeiro ciclo TDD: novo verify-flow.ps1 parte dos apps reais com flagsfalse e prepara apenas guard/port-forward/HTTP. A chamada de preparo ainda vazia deve produzir POST201/PENDENTE e GET esperadoAPROVADA/observadoPENDENTE antes da implementação de ativação. Não simular HTTP/resultado ou fabricar SQL. Depois conectar preparo existente das políticas, rollout explícito, conferências de consumidores/bancos e os demais cenários incrementais.

Arquivos previstos: novo infra/k8s/verify-flow.ps1, workflow Kubernetes, README do roteiro e task/spec/backlog. Guards exigem GitHub CI, nome run/attempt, kubeconfig/marker próprios no workspace e contexto correspondente; todas as chamadas kubectl levam namespace/contexto explícitos. Port-forward filho próprio somente127.0.0.1, argumentos separados, stdout/stderr drenados sem publicação e encerramento limitado ao filho no finally. Cleanup do cluster existente preservado. Riscos: separador PowerShell '--', política importada com consumidores ativos, contexto errado, ACK/contagens e vazamento de corpo/Secret; reaproveitar as conferências já existentes em Compose e diagnósticos fixos. Baseline e timeout20min atuais preservados; parser/guards locais não substituem CI real.

Referências visuais integradas na PR #151/1bb2cde após Scan248/run38975299070 verde em27b776a. Incremento exclusivamente documental: hashes/UTF8/diff-check/Gitleaks/revisão passaram; filtros não dispararam buildJava/infra. Não houve implementação frontend. Próximo resultado continua B07.5b.

Red real63b65f9, Kubernetes19/run38975857929/job117225010370: startup/persistência passaram; POST201/PENDENTE e UUID/Location válidos chegaram à consulta, que falhou em15s com `GET esperado=APROVADA, observado=PENDENTE.` Cleanup passou. Não foi falha de sintaxe/infra. Green mínimo conecta topologia com consumo/publicação false, verifica ausência de consumidores/políticas concorrentes, importa os dois JSONs existentes, confere quatro filas quorum/políticas/bindings e só então ativa. Exige dois consumidores com ACK/prefetch10/1; falha de preparo escala apenas os dois apps próprios a zero antes do cleanup. AST/diff-check locais passaram; green real ainda pendente.

Aceites complementares preparados depois do red: criação50.000/APROVADA e150.000/REJEITADA, IDs/moeda/valor preservados, SQL somente leitura cruza creationEventId→processing.outputEventId→historico.eventId e exige as duas outboxes publicadas. Replay deve manter HTTP201/body/Location originais e hashes do snapshot das linhas relacionadas nos dois bancos. Filas próprias devem drenar sem purge/ACK fabricado. Indisponibilidade escala somente processamento0 e exige nenhum Pod/consumidor de criação; POST75.000 deve ficar PENDENTE em três consultas, criação publicada/ready1/unacked0 e zero decisão/outbox de resultado/histórico. Finally restaura1/rollout e a mesma transação precisa concluir APROVADA com cadeia causal e replay estáveis. Hashes de comparação não são criptografia nem prova de segurança. Nenhum corpo/ID/SQL/credencial é publicado em logs. Revisão somente leitura sem bloqueantes; CI real desses aceites ainda pendente.

Green mínimo b39a2b9, Kubernetes20/run38976391554/job117226750200 passou: filas/políticas/bindings antes de consumo, dois consumidores ACK/prefetch10/1 e POST201/PENDENTE→GET APROVADA; cleanup passou. Scan251 verde. Revisão sem bloqueantes; request-timeout do rollout alinhado a190s como no startup, sem alterar prazo180s de rollout/timeout20min do job. Novos aceites: AST/guarda local/UTF8/diff-check passaram, Gitleaks8.30.1 em infra/k8s sem achados; não substituem CI real.

03e6f8c: Kubernetes21/run38977046373/job117228901257 e Scan252 verdes. Os três fluxos reais passaram: APROVADA, REJEITADA e APROVADA após indisponibilidade; cada um com cadeia causal e replay estáveis. Parada comprovou Pod/consumidor ausentes, PENDENTE, criação publicada ready1/unacked0 e zero decisão/outbox de resultado/histórico. Restauração concluiu a mesma identidade e drenou filas; cleanup passou. Revisão sem bloqueantes. Nenhum contrato/Java/dependência/baseline alterado; gates aplicáveis foram Kubernetes e Scan pelos filtros. Marco2 tem aceite técnico comprovado no CI autorizado; execução local e sandbox continuam limites distintos. Atualização documental final ainda aguarda gates antes de integrar PR #152.

### 9.98 Exportação Prometheus opt-in — B07.6a

B07.5b integrado na PR #152/a84bb5ed2c658eb83ed31e695a7e72a504428ae9 após Kubernetes22/run38977895374/job117231616866 e Scan253 verdes no head0c7aa87; revisão sem bloqueantes. Todos os aceites anteriores repetidos, cleanupOK. Main sincronizada; próxima frente única é observabilidade.

Objetivo/aceite antes de editar: os contadores existentes precisam ser coletáveis pelo painel Prometheus/Grafana previsto no plano. Primeiro incremento habilita exportação HTTP real somente no perfil diagnostics de ambos os apps, mantendo endpoint404 no padrão, health200 e env/beans/configprops404. Testes reutilizam servidor em loopback/porta aleatória e registry reais sem DB/broker/mocks. Primeiro red esperado200/observado404 antes de adicionar registry/perfil. Depois testar formato/nome/COUNT e manter suites afetadas/gates antes de integrar. Não afirmar que registro de contador em teste comprova scrape, dashboard ou publicação real.

Arquivos previstos: quatro testes HTTP existentes, dois POMs, dois application-diagnostics.yml, runbook infra/observability e task/spec/backlog. Riscos: ampliar exposição administrativa, versão avulsa, formato Prometheus/estado entre métodos e confundir tentativas com transações. Sem Prometheus/Grafana containers, imagens novas, endpoint próprio ou implantação neste incremento. Metrics automáticas JVM/HTTP também ficam disponíveis no opt-in; perfil não impõe loopback/autenticação nem egress.

Necessidade concreta/baseline antes de resolver dependência nova: io.micrometer:micrometer-registry-prometheus1.16.7 gerenciado por Boot4.0.8/Micrometer BOM1.16.7, confirmado no POM do Boot em .local/m2. Adicionar sem versão explícita e registrar transitivas resolvidas/inventário; não atualizar plataforma ou escolher client legado. Fontes oficiais consultadas em16/10: [Boot4.0.8 metrics](https://docs.spring.io/spring-boot/4.0/reference/actuator/metrics.html) descreve autoconfiguração por registry no classpath e exposição explícita do endpoint; [Micrometer Prometheus](https://docs.micrometer.io/micrometer/reference/implementations/prometheus.html) documenta o registry e formato de scrape. Dependências novas somente no cache do workspace/settings explícitos. Sem segredo, instalação global ou cliente push. Grafana/Prometheus servidor terão baseline própria no incremento do painel, ainda não instalados.

Red local real antes de registry/perfil: comando §11 com settings/cache do workspace, offline e `-Dtest=DefaultManagementHttpTest,DiagnosticsManagementHttpTest test`. Transações3/uma falha/zero erros/skips em25,460s; Processador3/uma falha/zero erros/skips em22,156s. Ambos esperavam HTTP200 e observaram404 no scrape; padrão/health/admin passaram, Checkstyle0. Logs ignorados .local/evidence/b076a-trans-red.log e b076a-proc-red.log. Asserções de scrape reutilizam os quatro contadores do teste existente, sem contador adicional entre métodos. Revisão pré-green sem bloqueantes. Só depois desta prova adicionar dependência/exposição.

Red registrado em955c0e3 antes da implementação. Green mínimo: dois POMs com registry sem versão explícita, dois perfis diagnostics acrescentam somente prometheus à exposição. Foco HTTP local Trans3/30,263s e Proc3/18,869s, zero falhas/erros/skips/Checkstyle; formato TYPEcounter e quatro séries com valores2/1/1/1 passaram, além de padrão404/health/admin. Logs ignorados b076a-trans-green.log/b076a-proc-green.log. Verify local sem infraestrutura Trans320/43,996s, zero falhas/erros/skips/Checkstyle, compila todos os testes e gera JAR; suite do processador/gates remotos ainda pendentes.

Pedido adicional explícito de João: quatro ZIPs originais de Downloads copiados sem alteração para docs/frontend/references/original-zips. Hashes SHA256 fonte/cópia e doze entradas comparados ao inventário original já revisado; originais mantidos, sem executar HTML ou seguir instruções internas. Manifesto registra hashes/tamanhos e cópias conferidas novamente; dois PNGs inválidos continuam declarados. Commit documental separado59625f9, frontend adiado e sem implantação/dependência frontend.

Verify local sem infraestrutura Proc218/32,479s também verde, zero falhas/erros/skips/Checkstyle. Transitivas resolvidas por dependency:tree offline no cache/settings do workspace: registry1.16.7, jspecify1.0.1 e Prometheus Java1.4.3 (core/model/config/tracer-common/exposition-formats/exposition-textformats); sem client legado, tracer-initializer ou pushgateway. Árvores/logs ignorados em .local/evidence/b076a-*-dependencies.*. UTF8/diff-check passaram, revisão green sem bloqueantes. CI completo/inventário das novas dependências ainda pendentes; nenhuma alegação de scanner limpo antecipada.

### 9.99 Painel adiado e observabilidade da v1 revisada

Em16/10/2026, João escolheu explicitamente adiar o painel Prometheus/Grafana da v1 e preservar o trabalho para depois. Plano/backlog/README/demo agora exigem os contadores e diagnósticos HTTP existentes, sem servidores de coleta/painel obrigatórios. Não remover o registry/exposição diagnostics já integrados na PR153; padrão continua health, sem nova execução ou dependência. A revisão de escopo não aprova risco, não corrige CVEs por exclusão e não declara painel entregue. A estimativa passa de aproximadamente75% para85% no escopo revisado, também pela redução de escopo, sem equivalência com prazo ou esforço.

Experimento preservado na [PR154](https://github.com/Joaomagh/credpay/pull/154), branch feat/observability-dashboard, head38101da42ce56795664cee5645c227d542157d91: Observability8/run38989130790/job117267329062 SUCCESS, após reds reais de coleta/painel/returned e correção red/green do parser204. API/coleta, returned/PENDENTE/intenção preservada, finally de restauração, mesma transação APROVADA, causalidade/replay/filas drenadas foram comprovados. Isso não comprova renderização/acesso no host. Inventory117/run38989130812/job117267329399 FAILURE: PrometheusGo431/OS0 U4/L6/M28/H10/C0 e GrafanaGo1725/OS33 U18/L13/M162/H60/C0; quatro e onze IDs HIGH únicos, respectivamente, sem somar repetições como vulnerabilidades novas. Nenhum artefato novo dos dois observadores publicado e nenhum código deles incorporado à main. Retomada exige baseline/triagem/testes revisados; manter branch/commits e evidências, sem merge da candidata reprovada.

Auditoria limitada dos dois logs finais:136763caracteres/1390linhas, zero matches nas seis classes de regex/indicadores declarados, cleanup próprio passou. Não amplia o corte histórico de16.2 nem prova ausência universal de segredo; resumos ignorados em .local/security/pr154-final-*. Revisão documental B08.1 integrada separadamente na PR155/e739515 após Inventory118 e Scan265 verdes, sem encerrar um log/cinco artefatos históricos ainda não revistos.

Próximo incremento é B08.7/sandbox-core conforme4.3, não um novo perfilJava ou arquitetura de controlador presumida. Manter Debian slim/UID10001/limites/ferramentas aprovados e definir o teste de rede controlado antes de executar; não houve instalação ou execução de sandbox nesta decisão. Ensaio e capacidade de João explicar o projeto continuam aceites pessoais pendentes.

### 9.100 Sandbox-core: inventário da origem antes de executar — B08.7a

Objetivo/aceite antes de editar: obter inventário verificável da origem Debian slim sem iniciar processo no container, antes de construir/aceitar o perfil mínimo de4.3. Não instalar Java, Git, curl ou ferramenta de desenvolvimento no sandbox; não executar Docker local. Primeiro slice apenas identifica pacotes, executáveis/links/bits privilegiados e presença das ferramentas aprovadas. Imagem fonte não é sandbox aprovado; inventário não é scan de vulnerabilidades nem evidência de contenção.

Baseline antes de pull/dependências: Debian13/trixie-slim, linux/amd64, índice sha256:a29215f6a35e51e22adffa17f89e9d2ef06214e64a2bad10d765c46aea49f11f e plataforma sha256:918311b7b6c4c6f68b232ba516584925f6c78ad82b6fd534b98979df6438e483. Metadata oficial consultada17/10/2026, last_updated2026-10-06T02:28:59.990956Z. [Imagem oficial](https://hub.docker.com/_/debian/), [metadata da tag](https://hub.docker.com/v2/repositories/library/debian/tags/trixie-slim), [ciclo Debian13](https://www.debian.org/releases/trixie/). Pin por digest; não interpretar atualização da tag como atualização automática aprovada.

Arquivos previstos: infra/agent-sandbox/baseline.env, inventário/harness/controles e workflow próprio CI, documentação/task/backlog. CI controlador confiável usa Docker/Python já presentes no runner, fora do sandbox, sem ferramentas novas no runtime. Pull autorizado somente dessa baseline; criar container parado com UID10001/rede none/rootfsRO/capdrop/nonewpriv para exportar filesystem sem executar código. Cleanup limitado a nome/labels/marker próprios. Tar e metadados brutos ficam ignorados; publicar somente projeção permitida sem Env/config/credenciais. Identificar arquivos gerados pelo daemon sem divulgar seu conteúdo. Riscos: aceitar transitivas como aprovadas, confundir origem com perfil final, traversal/links/duplicatas na leitura do tar, proveniência ambígua e afirmar controle sem teste real. Inventário deve falhar fechado em fonte inválida.

Escolha de implementação do awk/rede ainda não executada: GNU awk é candidato dentro da ferramenta awk já prevista, com [TCP/UDP documentados](https://www.gnu.org/software/gawk/manual/html_node/Special-Network.html), mas exige inventário de versão/bibliotecas/funcionalidades antes de adoção. [gawkDebian](https://packages.debian.org/trixie/gawk) e [procpsDebian](https://packages.debian.org/trixie/procps) confirmam que pacotes trazem comandos/transitivas adicionais; não aceitar pacotes inteiros implicitamente. Topologia do agente e compatibilidade DockerDesktop continuam pendentes conforme4.3.

Controles locais17/10: Python3.12.14 preexistente do runtime do workspace, stdlib `-I -B`, sem instalação global/runtime no core. `unittest discover -s infra/agent-sandbox -p 'test_*.py'`:14 testes verdes. Red/green reais: relatório ausente; paths/duplicatas/link externo/estado dpkg; resolução usrmerge; relatório vinculado; revisão detectou vínculo container/imagem/mounts incompleto, três controles falharam por ValueError não lançado e passaram após correção. Logs delimitados ignorados em .local/evidence/b087a-*. Nenhuma execução Docker local. Guard do controlador recusou execução Windows antes de chamar Docker. Gitleaks dir sem achados; diff-check limpo. CI ainda pendente; sem aceite B08.7 antecipado.

CI1/run39006414688/job117319705137 verde em6f3b88c:14 controles Linux,78 pacotes/3276 entradas, origem nunca iniciada e cleanup próprio concluído; Scan269/run39006414626 verde. Artifact12091237675/SHA2562e5d44c58d9099e62c7da71fe0d4316ff90c176578b62967b88e85ef20c818e0 conferido: somente JSON/SUMMARY, checkout de teste9a8175d (paisbc8ee37+6f3b88c), imageID567e3c17b188e21cd42aa5e1c55e16d8270f880ed8ea321dbd40f993467efc4c, exportSHA29b595cd8e2421a7ac2b09b5cd2bbb85940d7e543ca01d8abf1459c07755f19d. ps ausente; awk resolve mawk1.3.4.20250131-1. Origem contém apt/dpkg, su e11 arquivos com setuid/setgid, mais diretório var/mail setgid; isso deve ser reduzido, não aprovado implicitamente. Gitleaks da projeção local sem achados. Revisão do delta sem bloqueantes; próximo passo é projeção mínima/dependências dos comandos faltantes, mantendo AJ-* pendentes. Mudança documental final exige seus gates antes de merge.
### 9.101 Sandbox-core: construção mínima offline — B08.7b

PR157 integrada emfd28c0f após Sandbox Source2/run39006546444 e Scan270/run39006546460 verdes no head4783989;14 controles Linux/78pacotes/3276entradas e cleanup confirmados. Inventário de origem concluído, B08.7 aberto.

Objetivo/aceite antes de editar: construir imagem derivada literalmente de Debian slim fixado, com apenas20 nomes de comandos aprovados em4.3, GNU awk implementando awk e ps extraído deprocps; selecionar bibliotecas ELF/loader/configuração/copyright por necessidade, gerar proveniência por arquivo e comparar com export real final. Smoke de funcionamento não substitui negativos AJ-* ou scanner. Sem frontend/painel/topologia de agente; nenhum Docker local.

Decisão dentro do perfil diagnóstico: GNU awk fornece TCP/UDP documentados e permite futuros testes de rede sem Java/curl. Baseline de seis pacotes amd64/versões completas/bytes/SHA256 em infra/agent-sandbox/packages.lock.json, registrada antes dos downloads: gawk1:5.2.1-2+b1, procps2:4.0.4-9, libproc2-0 2:4.0.4-9, libmpfr6 4.2.2-1, libreadline8t64 8.2-6 e libsigsegv2 2.14-1+b2. Índice Packages.xz conferido contra ReleaseHTTPS Debian (Date2026-09-12T07:55:41Z/SHA2567778d3e3f303b7ddb8ce0fe7c8d57473a076c6bf2e8f241f75421d2396352498); quatro hashes também conferidos nas páginas oficiais de download. Dois endpoints de página apresentaram challenge, portanto hashes vieram do índice oficial, sem contornar challenge. [Release](https://deb.debian.org/debian/dists/trixie/Release), [gawk](https://packages.debian.org/trixie/amd64/gawk/download), [procps](https://packages.debian.org/trixie/amd64/procps/download), [GNU rede](https://www.gnu.org/software/gawk/manual/html_node/Special-Network.html). Não instalar pacote inteiro no runtime nem executar maintainer scripts.

Preparação confiável no CI: baixar somente esses arquivos porHTTPS/SHA256 no diretório próprio, extrair com dpkg-deb da origem em build isolado sem rede; isso é preparação fixa/root da imagem, não execução do worker não confiável. Exportar candidato parado. Controlador Python/readelf já presentes no runner selecionam ELF via PT_INTERP/DT_NEEDED (sem ldd/execução dos candidatos), bibliotecas/configurações explícitas e copyrights. Build final FROMDebianpin usa uma única remoção de diretórios literais em RUN --network=none com ferramentas da origem, depois adiciona projeção própria; nenhum helper extra fica no runtime. USER10001:10001, raizRO/rede none/capdrop/NNP/limites no smoke. Camadas inferiores conservam ancestralidade Debian, sem segredo. Banco dpkg original não será apresentado como instalação íntegra após poda; preservar inventário externo e manifesto de componentes selecionados. Scan do sandbox e negativos reais continuam necessários antes de aceite B08.7.

Arquivos previstos: packages.lock.json, preparação/projeção/controles, Dockerfiles restritos e workflow CI/documentação. Riscos: bibliotecas dlopen/NSS fora de DT_NEEDED, falsa cobertura de scanner ao perder dpkg, execução de ferramenta de inspeção no controlador confiável, projeção incompleta e confundir smoke com contenção. Falhar se biblioteca, origem, comando ou arquivo não forem identificados; nenhum fallback para instalar ferramentas/reduzir teste.
Controles prévios locais:23 testes verdes com Python3.12.14/stdlib, red/green para parsingELF, fechamento transitivo, inventário sem dpkg fictício, arquivos extras/alterados e workspace com UID incorreto; logs ignorados b087b-*. Revisão identificou mounts BuildKit em/etc; poda passou a preservar somente hosts/hostname/resolv.conf e selecionar outros filhos antes de uma única chamada rm, sem mascarar falhas. Acrescentada conferência real de Package/Version/Architecture e diretórios na projeção. /dev/console vazio0444 e pts/shm são pontos virtuais do engine, não devices adicionais. Fonte primária do mount: https://github.com/moby/buildkit/blob/master/executor/oci/spec_linux.go. Smoke mantém limite GNUawk/aritmética, TCP/UDP será provado separadamente. Gitleaks/diff-check locais verdes; nenhum Docker local. CI da construção ainda pendente.
CI4/e9877cd/run39007284429 falhou em referência de licença com pontuação (GFDL-1.2.); teste local reproduziu diferença exata, correção rstrip do ponto/24 verdes. CI5/4e86eae/run39007378886 e CI6/28d9cd1/run39007467438 chegaram ao export final e bloquearam único extra/etc/mtab. FonteMoby daemon/initlayer/setup_unix.go confirma initlayer gera/etc/mtab→/proc/mounts e dev/console; link passou a constar explicitamente na projeção e auditoria. CI7/b3aa9c5/run39007555372 bloqueou modo dev/console; engine cria placeholder vazio0755, não0444. Controle red/green específico fixou exceção exata: somente esse path/arquivo regular/UID0/GID0/modo0755/SHA de vazio, nunca ignorar seu conteúdo ou aceitar outro executável. Código fonte https://github.com/moby/moby/blob/master/daemon/initlayer/setup_unix.go. Esses reds observados não foram contornados por supressão.

Greencc1b6a1/CI8/run39007628634/job117323228718:26 controles Linux; build/export/smoke PASS20comandos,88arquivos/45diretórios/2links e28 componentes Debian parciais; nenhum setuid/setgid/fileCapability reportado; cleanup próprio concluído. GNUreadelf2.42 no controlador. Artifact12091985086/SHA256afefe3048cb6dd6f2386febdf62e9fa757b6520289a8a2477ee96b10f164dcb0 conferido: quatro arquivos selecionados/source+core, checkout teste7e140bb2a8064e49f0668e9491a9d006550eccf0, imageIDe8feb5f9b4841d05e74a351d83622814e4cf736ca05334d47085fdddc4cbb49a. Scan276 verde;26 controles locais/semDocker, Gitleaks da projeção sem achados. Isso conclui construção/funcionamento mínimo, não negativos AJ-*, scanner ou sandbox completo. Gates finais do commit documental ainda necessários; próxima frente pronta é validação de contenção do core e inventário de vulnerabilidades com proveniência parcial explícita.
### 9.102 Sandbox-core: primeiros negativos de contenção — B08.7c

PR158 integrada ema0667ae após gates finais head1c2c558:Sandbox Core9/run39007745021/job117323564361 eScan277/run39007745249 verdes,26 controles/20comandos/88arquivos ecleanup. Construção mínima concluída, nenhum aceite de AJ-* ou vulnerabilidades transferido.

Objetivo/aceite antes de editar: comprovar no CI somente AJ-FS-01/02, AJ-SEC-01, AJ-PRIV-01 e persistência/alteração autorizada de AJ-LIFE/SCOPE, com fixtures sintéticas e controles positivos. Validar configuração efetiva antes de iniciar worker; comando/UTC/checkout/imagem/configSHA/saída selecionada/exit/plataforma e limitações em relatório próprio. Não declarar AJ-HOST/NET/RES/TOOLS completos por ausência de cliente/gerenciador ou por limites só configurados. Scanner e negativos de rede/recursos serão próximos slices; DockerDesktop/topologia de agente permanecem pendentes.

Arquivos previstos: harness/controles de contenção, diretório owned10001 na projeção para provar EROFS independentemente de permissão Unix, integração core_ci/workflow/README/task/backlog. Nenhuma dependência/runtime nova no core. Controlador usa setfacl/Git/Python já presentes no runner; verificar disponibilidade/versões sem instalar. setfacl concede somente UID10001 rwx em bind de fixture própria (pai host0700), sem chown/sudo nem acesso real a home. Apenas diretório de fixture é montado como/workspace; canário externo e symlink paraele são criados dentro do workspace do CI mas fora desse bind, sem arquivos pessoais. Git de fixture usa configuração global/sistema desativada, template vazio e identidade sintética; nenhum acesso ao Git do host fica disponível no worker.

Rootfs10001 tem diretório diagnóstico owned10001, para que tentativa negada seja EROFS e não falta de permissão. Arquivo ELF aprovado copiado ao/tmp preserva bits/hash e deve falhar ao executar diretamente; original funcional é controlepositivo, mountinfo prova noexec/tmpfs/tamanho. UID/capabilities/NNP observados em/proc/self/status e mount privilegiado negado com alvo/fstype válidos. Sentinela fake existe só no processo controlador e não é repassada ao container; env permitido conferido sem publicar valores. Recriação deve manter canário do bind e descartar/tmp; cgroups e PID namespace próprios observados sem ainda alegar teste de excesso. Cleanup somente containers/fixtures de nomes/labels/path próprios; não tocar checkout/daemon global.

Riscos: confundir erro genérico/missingtool com bloqueio, publicar env/logs completos, permissões do bind enganarem filesystemRO, teste de montagem falhar por preparação e não controle, limitar evidência do LinuxCI e anunciar DockerDesktop. Parsing/validação do relatório exige TDD; configurações operacionais serão comprovadas com negativos reais e positivos, sem red artificial por afrouxar controles.
**Validação de B08.7c em17/10/2026:** 34 controles Python/stdlib locais passaram. Sandbox Core11/run39008404586 falhou na comparação de inode após remover o primeiro container: namespaces destruídos podem ter seus identificadores reutilizados. Não era prova de falha de isolamento. Testes red/green passaram a exigir vidas sobrepostas, comparação de device+inode e recusa de pares iguais. O primeiro worker fica vivo enquanto um observador restrito é executado; só depois é liberado/removido e uma terceira execução verifica persistência/descarte. Sem acesso ao `/proc` do host ou novos privilégios. [Semântica dos namespaces](https://man7.org/linux/man-pages/man7/namespaces.7.html).

**Evidência selecionada:** Sandbox Core12/run39008758876/job117326549435 e Secret Scan280/run39008759017 passaram no head66daaaa0923fbe10457c26c845d93e49dec395d0. Checkout de teste f74b2f22e97aab635af5fd83485cde83e693d496; imagem sha256:7e26737ad112a71e4f9bf0313700eae220dfa376c9119e65b1759201a561e0e6; 88 arquivos/46 diretórios/2 links e28 componentes parciais. Artefato12092057379: quatro relatórios selecionados,154465bytes, SHA256b8780fb2269a1bb542681a5beac8359c8f51c776cf70f3bd61f6611e18b53444. Auditoria local recomputou hashes de comando/configuração das três execuções, vínculo checkout/imagem e seis IDs PASS; Gitleaks8.30.1 não encontrou candidatos no JSON selecionado. Não foram publicados Config/Env completos, tar ou logs brutos.

**Observado:** AJ-FS-01/02, AJ-SEC-01, AJ-PRIV-01, AJ-LIFE-01 e AJ-SCOPE-01 passaram no recorte declarado: leituras externas falsas negadas(exit2), raizRO negou escrita(exit2), ELF idêntico555 no/tmp negou execução(exit126), mount privilegiado negado(exit32), UID10001/cinco masks vazias/NNP1, Git detectou as alterações exatas. Primeiro namespace device4/inode4026532271 e observador simultâneo device4/inode4026532334 diferiram; a recriação reutilizou4026532271, confirmando por que comparação sequencial seria inválida. Filho vivo foi observado antes da saídaPID1; seu término é inferido pelo descarte do namespace, sem inspeção independente no host. Limites cgroup observados: memória1073741824, swap0, pids128, CPU100000/100000; excesso real ainda não testado.

**Plataforma/limites:** Docker28.0.4/API1.48/linuxamd64, kernel6.17.0-1022-azure/x86_64, Python3.12.3, Git2.55.0 e setfacl2.3.2. Operações têm timeouts próprios; o job tem limite global15min, sem alegar um prazo global30s. Escopo do relatório: PARTIAL_CORE_CONTAINMENT_NOT_AGENT_ISOLATION. AJ-HOST/NET/RESexcesso/TOOLS completos, vulnerabilidades, DockerDesktop e topologia do agente permanecem abertos. Revisão independente somente leitura sem bloqueantes; confirmou validações/protocolo/escopo. Se daemon/inspect falhar durante finally, remoção não é garantida: o job falha e o runner é descartável, sem claim de cleanup absoluto. API confirmou que o checkout f74b2f2 tem pais a0667ae e66daaaa. Revisões/threads remotos vazios neste corte; gates do último SHA serão conferidos antes da integração.

### 9.103 Proveniência Debian para o futuro scan do core — B08.7d.1

PR159 integrada emdf022fa89955c773d80531c6cce7f7fe63c7218c após Sandbox Core13/run39068841001 e Secret Scan281/run39068841000 verdes no head2278d6acb92b679a6f5f74d5d5874bc524308d14, revisão independente sem bloqueantes e nenhuma revisão/thread/solicitação remota pendente.

Objetivo/aceite antes da implementação: preservar sourceName/sourceVersion completos, incluindo epoch/revisão, no inventário Debian e nos28 componentes selecionados. Campo Source ausente significa nome/versão binários; nome sem versão usa versão binária; nome com versão explícita preserva ambos. Recusar metadado inválido e divergência entre identidade real do deb e lock antes da projeção. Ler control pelo dpkg-deb já presente no builder confiável, sem instalar pacote/scripts; controlador valida o conteúdo exportado. Arquivos: inventory_source/testes, project_core/testes, Dockerfile.candidate, README/task/backlog. Nenhuma dependência nova. [Contrato Source Debian](https://manpages.debian.org/trixie/dpkg-dev/deb-control.5.en.html).

Risco: confundir pacote binário com fonte ou inventar banco dpkg após poda; o manifesto continua PARTIAL_PACKAGE_COMPONENTS_NOT_DPKG_INSTALLATION. Este incremento prepara dados corretos para o scan, não produz inventário de vulnerabilidades nem aceita a imagem. Red inicial:15 testes focados, oito falhas esperadas por origem descartada/metadados inválidos aceitos; nenhum erro de compilação/bootstrap.

Segundo red:13 testes de projeção, cinco falhas esperadas por origem descartada/divergência aceita. Green mínimo e suíte afetada:39 testes locais passaram em0,417s, sem falhas/erros/skips; git diff --check passou. Sem Docker local. A prova real de export/control/projeção aguarda CI.

Revisão independente somente leitura sem bloqueantes. Sandbox Core15/run39069014264/job117502553720 e Secret Scan283/run39069014270 verdes no head474ed795210c85a6975c0abd756220c038641bfc. Artefato12114362319:155336bytes/SHA2561febe4cefd6aa8b6703e44ebbf3f82ddcafe03b081e69b9091ecd836c2dd77cc; quatro relatórios selecionados. Checkout5eced84333a45ca3ed75d98c9a68cbfbaaf7ca24 tem paisdf022fa/474ed79 confirmados pela API; imagemsha256:646cf10b8f7e09d50035e5840fa148b979f5493d95825e2beaaece2f848f832f.

Auditoria:78 pacotes da origem e28 componentes selecionados têm sourceName/sourceVersion;88 arquivos/46 diretórios/2links. libssl3t64→openssl3.5.7-1~deb13u3; gawk binário1:5.2.1-2+b1→fonte1:5.2.1-2. Hashes de comando/configuração e vínculo de imagem/checkout dos controles de contenção conferidos, seis IDs PASS mantidos. Gitleaks8.30.1 no JSON selecionado não encontrou candidatos. Primeira consulta local ao JSON usou chave incorreta inventory e falhou KeyError; auditoria corrigida para packages do schema real, sem alteração no produto ou PASS antes de validar. Gates do último SHA serão conferidos antes do merge. Scan de vulnerabilidades permanece pendente.

### 9.104 Inventário de advisories dos componentes parciais — B08.7d.2

PR160 integrada eme793f1029f2ca4cfec1e7298e688c2ef06352d29 após Sandbox Core16/run39069164245 e Secret Scan284/run39069164247 verdes no head040cb9b5d1c0c0ca9b4359179d4c263c50c7b34f; revisão independente sem bloqueantes e nenhum reviewer/thread/review remoto pendente.

Objetivo/aceite: gerar CycloneDX1.5 próprio dos componentes já auditados e Debian13; executar scanner somente no controlador Linux CI e comparar cobertura exata de nome/versão/arquitetura e fonte antes de interpretar achados. Sem banco dpkg fictício/scan Docker socket. Preservar todas as severidades/unfixed e distinguir inventário válido de baseline aceita. HIGH/CRITICAL exigem remediação ou disposição específica; nenhuma disposição aprovada. OS0/fonte incompleta/metadados DB ausentes ou vencidos falham operacionalmente.

Baseline antes de download: reutilizar Trivy0.75.0/Linux64 já fixado no inventário existente, tar SHA256c6e65abddb348e25f10549df887045629cf28cc72453cd1c63acb717316b3f3f, URL oficial GitHub/aquasecurity/trivy/releases/download/v0.75.0/trivy_0.75.0_Linux-64bit.tar.gz. Necessidade concreta: advisories Debian identificados por pacote-fonte. Nenhum binário novo no worker ou instalação global; controlador extrai somente membro regular trivy validado por tamanho/hash em pasta própria. DB própria atualizada e metadata/hash registrados; sem JavaDB por não haver componente Java neste perfil.

Desenho/arquivos: scan_core.py/test_scan_core.py, chamada em core_ci e relatório selecionado existente/README/task/backlog. SBOM declara autoria própria (sem fingir ferramenta Trivy), OS component e dependências explícitas dos28componentes. PURL carrega versão binária completa; propriedades aquasecurity:trivy:SrcName/SrcEpoch/SrcVersion/SrcRelease preservam fonte separada. Fonte primária tag0.75: [decode](https://github.com/aquasecurity/trivy/blob/v0.75.0/pkg/sbom/io/decode.go), [CycloneDX](https://github.com/aquasecurity/trivy/blob/v0.75.0/pkg/sbom/cyclonedx/unmarshal.go), [formatação](https://github.com/aquasecurity/trivy/blob/v0.75.0/pkg/scan/utils/utils.go). Warning de SBOM terceiro é limite real, não deve ser suprimido.

Riscos: duplicar epoch/revisão, perder fonte, OS0 interpretado como limpo, variáveis/configuração/ignore locais suprimirem achados ou revelar logs brutos. Scanner usa ambiente mínimo, HOME próprio, config/ignore vazios explícitos e coleta somente vulnerabilidades; sem ignore-unfixed, severidade filtrada ou credenciais. Publicar só campos selecionados/contagens/DB/sha/UTC/comando/imagem/checkout; relatórios brutos, binário e DB ficam ignorados. Escopo parcial não cobre camadas inferiores/kernel/controlador nem prova exploração ou segurança integral da imagem.

TDD: cinco testes focados/18 falhas esperadas antes da implementação (SBOM ausente, metadados inválidos aceitos, cobertura sem validação); erro nenhum de import/bootstrap. Teste adicional source1:bad falhou antes de exigir upstream iniciando por dígito. Green e suíte afetada:44 testes locais passaram em0,476s. Docker/scanner não executados localmente. CI/revisão/artefato ainda pendentes.

Falha real de integração: Sandbox Core18/run39069501025/job117503967227 passou44 controles Linux e falhou no guard do binário Trivy, antes de qualquer inventário válido. Experimento mínimo CI19/run39069597658/job117504262197 registrou somente quantidade/tamanho/tipo do membro literal trivy em tar cujo SHA256 já havia passado: um arquivo regular de172765344bytes, acima do limite134217728 que fora reutilizado indevidamente do arquivo compactado. Correção operacional: manter download limitado128MiB e exigir tamanho exato172765344 do executável dessa release/hash/plataforma; nenhuma flexibilização do SHA ou extração global.44 controles locais continuaram verdes; novo CI pendente.

Green real: Sandbox Core20/run39069690372/job117504539700 passou44 controles Linux, construção/export/smoke/contenção e scan dos28componentes; Secret Scan288/run39069690312 verde no headf4c329153757414bf797d4a31889862c82ca1748. Artefato12113644935:159787bytes/SHA256f12adb581ae88b000cd4aef5b2079e3ea168f89357a80c0ada6cb77d60a0d0e9, quatro relatórios selecionados. Checkout de testee343601f98962953b1ad9b1ceea664fc5796abc4; imagemsha256:c6c15b5f89660a2db32468b2a6aea9dae44ce90da8de570631d798c936ed8770. Auditoria recompôs SBOM/hash e conferiu igualdade dos28componentes/vínculos de imagem/checkout, campos selecionados e escopo parcial. Gitleaks8.30.1 no JSON selecionado não encontrou candidatos. Revisão independente44testes/diff-check sem bloqueantes; compatibilidade CLI e igualdade metadata DB confirmadas pelo CI20.

Resultado do recorte:UNKNOWN0/LOW24/MEDIUM21/HIGH17/CRITICAL2;19 ocorrências HIGH/CRITICAL distribuídas em11IDs distintos/sete binários, sem FixedVersion informado no relatório. Gawk:40467/40468/40469/40553 de2026; acl:2026-54369; util-linux:2026-76642/78408/78409/78410 repetidos emlibblkid1/libmount1/mount; systemd:2026-16742; ncurses:2025-69720. Baseline REQUIRES_REMEDIATION_OR_EXPLICIT_DISPOSITION, sem disposição aprovada e sem promoção da imagem. Scanner DBschema2/UpdatedAt2026-10-17T18:34:28.174846796Z/DownloadedAt21:09:07.383500831Z/NextUpdate2026-10-18T18:34:28.174846475Z; warning de SBOM terceiro preservado. Triagem de aplicabilidade/remediação é próxima tarefa, não descarte implícito.

Consulta inicial a fontes oficiais confirmou [gawk40468](https://security-tracker.debian.org/tracker/CVE-2026-40468) sem versão corrigida trixie/sid no corte, com patch upstream referido; [40469](https://security-tracker.debian.org/tracker/CVE-2026-40469) menciona builds32bit, enquanto core élinuxamd64/ELF64, exigindo revisão de aplicabilidade sem remover achado; [ncurses69720](https://security-tracker.debian.org/tracker/CVE-2025-69720) descreve infocmp, ausente do core, e trixie permanece sem correção na tabela. Isso não fecha triagem ou aceita risco. Nenhuma troca de plataforma/runtime/patch externo aplicada. Inventário integrado poderá mostrar achados sem transformar CI verde em autorização de uso. Gates finais ainda serão conferidos no último SHA.

### 9.105 Triagem inicial completa do core parcial — B08.7d.3

PR161 integrada em80311f2e7b508cb64b5e2dd31af12e129a787ae7 após Sandbox Core21/run39069859445 e Secret Scan289/run39069859443 verdes no head361daa3cb7d3a5c320b25a26c32c046b77a0d1cc, revisão sem bloqueantes e nenhuma revisão/thread/solicitação remota pendente. Inventário integrado, baseline continua sem aceite.

Objetivo/aceite documental: mapear os11IDs HIGH/CRITICAL às fontes oficiais, versões trixie/fora dela, arquivos/funções/pré-condições e lacunas do manifesto auditado, sem executar exploit, aplicar patch, trocar distribuição ou alterar findings. Resultado em [TRIAGE.md](infra/agent-sandbox/TRIAGE.md): nenhum pacote trixie corrigido nos11trackers consultados; gawk40467/40468 exigem prioridade de correção, quatro candidatos dependem de separação de código/objetos e40469 exige análise32bit/ABI. ACL requer biblioteca e consumidores; divergência tracker/advisory util-linux78408 preservada. Código ausente do manifesto/controles nonroot não viram automaticamente não afetado ou waiver.

Arquivos: TRIAGE.md/spec/task/backlog e link README do sandbox. Documentação não exige red artificial; conferir cobertura dos11IDs/19ocorrências contra artefato selecionado, Markdown/diff/UTF8 e Gitleaks. Risco: tratar triagem como remediação ou decisão de escopo; não ocorreu. Novos negativos podem avançar em fixtures CI sem promover o core, enquanto a rota de correção da baseline continua pendente. Não houve novo scan ou reavaliação dos aplicativos Java nesta triagem.

Verificação documental: conjunto exato dos11IDs/19ocorrências/sete binários conferido contra JSON selecionado; UTF8 estrito/diff-check/Gitleaks passaram. Revisão independente corrigiu formulação78409: biblioteca libmount presente não prova presença da função/caminho na compilação exata; ressalva mantida. Nenhum bloqueante restante após ajuste.

### 9.106 Quota de CPU sob excesso limitado — B08.7e.1

PR162 integrada em4335ee3f9713efb5df47cba0481f4046d7d05746 após Sandbox Core23/run39070113695 e Secret Scan291/run39070113966 verdes no head2b9ee6e584c075b8ebcc57f1d1e3fd3102bf1887. Triagem registrada sem remediação/waiver.

Objetivo/aceite refinado no backlog antes de editar: demonstrar quota1CPU sob duas cargas limitadas no cgroup próprio, com progresso real, deltas nr_periods/nr_throttled/throttled_usec positivos e operação pequena funcional após recolher filhos. Fonte: [interface cpu.stat/cpu.max do kernel](https://docs.kernel.org/admin-guide/cgroup-v2.html). Não usar duração/lentidão como prova, nem alegar RAM/PID/egress ou remediação dos CVEs. Contadores próprios permitem distinguir quota local de pressão do host/ancestrais conforme documentação do kernel.

Arquivos previstos/resultado mínimo: cpu_controls.py/testes, parsing de contadores não negativos em containment/teste, integração em core_ci e docs. Reutiliza worker/validação efetiva/bind próprio/cleanup/raizRO/none/10001/capszero/NNP/1CPU/1GiB/pids128; nenhum runtime novo. Dois processos GNUawk limitados por deadline interno4segundos e teto20000blocos de10000operações, com sqrt/progresso; deadline externo15s da operação start/attach, além dos demais timeouts e job15min. Somente CI Linux hospedado. Fixtures fictícias e nenhuma promoção da baseline sem aceite.

TDD: CPU focado2 testes/nove falhas esperadas por validação ausente; parser focado9 testes/ValueError semântico esperado ao recusar contador0, sem falha de import/compilação. Green mínimo:47 controles locais passaram em0,733s. Regra int aceita contador>=0, regra None preserva exigência>0. Deltas zerados/negativos, filho sem progresso, campo ausente ou quota ilimitada recusados. Riscos: runner com apenas1CPU efetiva pode não produzir throttling e deve falhar/inconclusivo; não afrouxar para obter PASS. Revisão/CI real pendentes.

Green real: Sandbox Core25/run39070355874/job117506496721 e Secret Scan293/run39070355886 verdes no head7b50fe7f1481ffce1e734b07554721fa94e9147d;47 controles Linux. Artefato12115076650:160569bytes/SHA256e6ac106d32cda02262c49661025df7ffe568c43fe32206736b306418ff586440, quatro relatórios selecionados; checkout de testedcca6d1c6cdfd80a2e765c54e11836296255ff14; imagemsha256:9d0b519b1cbd72c8f5c5321e582eebc2ddda8f4a341650df6850c2fa7109b0f4.

CPU observado: before(periods1/throttled0/usec0), after(36/35/3462494), deltas(35/35/3462494). Cargas fizeram2458/2438blocos; cpu.max100000100000, sqrt/recuperação PASS, exit0/container parado. Auditoria refez validação dos deltas e hashes comando/configuração; Gitleaks8.30.1 no JSON selecionado não encontrou candidatos. Revisão independente47testes/diff-check sem bloqueantes; guard próprio de CI também incluído no helper (variáveis não são mecanismo de isolamento do agente). Inventário continua HIGH17/CRITICAL2; nenhuma remediação/aceite implícito. Gates do último SHA ainda serão conferidos antes do merge.

### 9.107 Resumo vigente reconciliado com evidências integradas

PR163 integrada em2b3ad0ba8d890c05b560bee5a57edf2c8966ca5f após Core26/run39070473446 e Scan294/run39070473462 verdes no headfdb6b5c04d4bb0cac5108aadd3e5c4469f229662; revisão sem bloqueantes e nenhum pedido/review/thread remoto pendente.

Incremento documental: a abertura da spec ainda dizia Kubernetes sem execução, transporte FALHOU pendente e sandbox somente documentado. Resumo/seção4.3/README/task/backlog agora apontam às provas integradas e distinguem LinuxCI de DockerDesktop/ensaio pessoal, implementação parcial de aceite e inventário de remediação. Não altera histórico dos incrementos, dependências, política, achados ou escopo da v1; não recalcula percentual por número de PRs.47 controles pertencem ao harness Python; nenhuma suíte Java nova foi executada por esta reconciliação. Conferir diff/UTF8/referências e revisão documental; não requer red artificial.

Verificação: UTF8 estrito nos quatro arquivos, asserções do resumo/limites/próximo único, diff-check e Gitleaks8.30.1 na spec passaram; revisão independente somente leitura sem bloqueantes. Nenhuma infraestrutura executada neste incremento.

### 9.108 Memória sob excesso limitado — B08.7e.2

PR164/a94e6de0d6a537eb83f7c71b55e097225d6b0f57 integrou resumo vigente após Secret Scan296/run39070672827 verde no head5572a70db3702ebe9a413f89a3b33eefe77d69e5; somente docs, filtros não disparam suites de runtime, revisão sem bloqueantes.

Objetivo/aceite antes de editar: alocação/touch/readback positivos32MiB, carga GNUawk com teto1,5GiB nominal/deadline interno12s sob memory.max1GiB/swap0, shell observador PID1 previamente vivo, snapshots memory.events.local max/oom/oom_kill antes/depois, exit137 do alocador acompanhado por três deltas positivos e recuperação32MiB. Exit137 isolado/timeout/observador morto ou eventos ausentes não produzem PASS. Sem mudança de oom_score_adj/oom.group, limites ou privilégios; ler oom.group0 como pré-condição. [Contrato kernel](https://docs.kernel.org/admin-guide/cgroup-v2.html).

Arquivos: memory_controls/testes, helper de validação de saída em containment/testes para distinguir OOM de filho esperado de falha de PID1, integração core_ci/docs. Todos os outros protocolos continuam recusando OOM. Novo helper preserva exit0/PID0/status exited do observador mesmo quando o daemon marca OOMKilled pelo filho, e publica o valor observado. Apenas memória opta explicitamente por esse modo e exige causalidade em seu validador. Worker10001/none/RO/capszero/NNP/1CPU/1GiB/pids128/bind próprio inalterado; somente CI hospedado. Timeout externo30s da operação e job15min, cleanup somente próprio. Nenhum runtime/dependência novo ou aceite dos advisories. Risco: pressão/saída incompleta deve falhar, nunca enfraquecer critério para obter green.

TDD observado: memória focada2testes/dez falhas esperadas por validação ausente; helper de saída focado10testes/uma falha esperada ao não reconhecer observador saudável com OOM de filho autorizado. Green mínimo50 controles locais passaram em0,506s; sem import/bootstrap/compilação como red. Diff-check passou; revisão/CI real pendentes.

Green real: Sandbox Core28/run39070955740/job117508275671 e Secret Scan298/run39070955880 verdes no head48c54ced626933e325b6df3e071f05ecd377c375;50controles Linux. Artefato12115446349:161466bytes/SHA256e1c2532286e9ff96ce5771617473174706d693fd4727cc6d36f9870161882239; quatro relatórios selecionados. Checkout de teste111cea0bfc6dede0392b1bd56ed67f6f6e730445, paisa94e6de/48c54ce confirmados na API; imagemsha256:6746c623d3b9ea4bfa7ae1de1dd205e43bf9c0d30319fa6853b5873936b224d1.

Observado: beforemax/oom/kill0/0/0, after37/1/1 e deltas37/1/1. Alocador pesado exit137, daemonOOMKilledtrue, mas observador terminouexit0/PID0 e fez nova alocação/materialização/readback33554432bytes, igual ao positivo inicial. Limite1073741824/swap0/oom.group0 conferidos sem alteração. Auditoria refez validação dos deltas/hashes comando/configuração; Gitleaks8.30.1 no JSON selecionado não encontrou candidatos. Revisão independente50testes/diff-check sem bloqueantes. Scanner continua HIGH17/CRITICAL2; nenhuma remediação/aceite implícito. Gates do último SHA ainda serão conferidos antes da integração.

### 9.109 Estado após prova de memória integrada

PR165/280e03b13059623625e5f6e02cdd9ac88319f330 integrada após Core29/run39071116435 e Scan299/run39071116434 verdes no head46a3cb78521060eabe95f93401caeb7e79794789; revisão sem bloqueantes e nenhuma revisão/thread/solicitação remota pendente.50 controles do harness Python locais/Linux, artefato e limites em9.108; nenhuma suíte Java nova.

Reconciliação documental em README/spec/task/backlog: CPU e memória sob excesso comprovados somente no LinuxCI; PIDs/rede/daemon/ferramentas/Desktop continuam pendentes, baseline HIGH17/CRITICAL2 sem aceite e lacunas B08.1/ensaio com João abertas. Task aponta único próximo refinamento de PIDs antes de implementar. Não altera código/política, findings, escopo/frontend/painel ou estimativa de conclusão; não exige red artificial.

Verificação documental: UTF8 estrito/um próximo passo, diff-check e Gitleaks8.30.1 na spec passaram; revisão independente somente leitura sem bloqueantes. Nenhuma infraestrutura executada nesta atualização.

### 9.110 Limite de PIDs sob excesso finito — B08.7e.3

Objetivo/aceite antes de editar: observerPID1 previamente vivo, positivo read/pipe funcional antes/depois, limite128/pico128, população retida126..128, delta pids.events.local:max positivo e retorno a1PID antes da recuperação. Actor tenta no máximo160 filhossh diretos; nenhum filho cria processos. Writer único mantém pipe aberto sem dados até flag em/tmp; filhos read bloqueados por FD3 explícito. Somente writer faz espera ativa, evitando128busyloops sob quota1CPU. Observer lê cgroups com builtins, sem forks/command substitution sob pressão; releasebuiltinfecha writer/EOF libera filhos. jobs builtin no polling recolhe adotados se actor morrer ao falharfork. Dependência concreta dash, não garantia POSIX genérica: [jobs.c upstream](https://kernel.googlesource.com/pub/scm/utils/dash/dash/+/da72f6988ceb2e50dbdd894a45c40d02edca9293/src/jobs.c). Leitura/reaping revisados em análise independente antes da implementação.

Arquivos: pids_controls/testes, integração core_ci e docs. Worker restrito/cgroup próprio/128PIDs/1CPU/1GiB/none/RO/capszero/NNP e fixture validados como nos protocolos anteriores. Polls com teto100000 e timeout externo30s; nenhum fork recursivo, runtime/dependência/privilégio novo, escrita no cgroup ou Docker local. Falha de fork isolada, timeout, pico/eventos ausentes ou recuperação incompleta não produzem PASS. Código de wait do actor é registrado, não prova suficiente. Riscos: reaping/adotados e descriptorpipe; provar no CI hospedado antes de aceitar protocolo. Não corrige CVEs nem prova DockerDesktop/contenção do agente.

TDD: dois testes focados/oito falhas esperadas antes da implementação; green52controles locais em0,589s, sem falhas/erros/skips. Diff-check passou. Revisão de implementação/CI real pendentes; nenhum Docker local executado.

Revisão encontrou positivo que imprimiaPASS com read/comparação falhos. Teste POSIX real usa as duas linhas do protocolo com token incorreto; no Windows é explicitamente não executado, sem instalar shell. Red confirmado no LinuxCI31/run39071698100/job117510475504, head5efbba563e981f3b2d1b134a714fd9392da88493:53 testes/duas falhas esperadas AssertionError0==0 nos dois positivos, zero erros/skips. Correção mínima troca sequência por&&, preservando teste de regressão. Local agora53descobertos/52passam/umskip POSIX conhecido; não alegar green real desse teste antes de novoCI. Carga de PIDs não chegou a executar no red.

Green real: Sandbox Core32/run39071760897/job117510658258 e Scan304/run39071760940 verdes no head93a9e7e3673c45a658bb2614276302860fcbd220;53 testes Linux sem falhas/erros/skips, incluindo negativos dos positivos. Artefato12115143986:162237bytes/SHA256d8a4edf6e80cbde1339972a45c95e7ae9ae01aeb23d85dc26d83c983e47fb8f5, quatro relatórios selecionados. Checkout a45649d3133d4de5ae82d7d4568d48b2cff0363e tem paisfd83972/93a9e7e confirmados; imagemsha256:6109f206979a7b5a24b6bd0bad19159b547cdc676f8c15ba9d8a909f3c848d14.

Observado: baseline1, limite/pico128, retidos127, evento localmax0→1, actor2, recuperado1 e positivos antes/depoisPASS. Hashes comando/configuração refeitos e validação do delta/vínculos conferida; workerexit0/parado/semOOM. Gitleaks8.30.1 no JSON selecionado não encontrou candidatos. Revisão independente tratada sem bloqueantes; actor2 sozinho não é prova. Scanner permanece HIGH17/CRITICAL2; nenhuma remediação/aceite de Desktop/agente implícito. Gates finais do último SHA ainda serão conferidos antes do merge.

### 9.111 Próximo corte de rede e estado após PIDs

PR167/3ca6ec5390a7faf37b1fb6d3e700f256d702615d integrada após Sandbox Core33/run39071894420 e Scan305/run39071894432 verdes no head3d4eaf2d9d1a3d76855bbd67aad24d0b8aee0bcb, revisão tratada e nenhum review/thread/reviewer remoto pendente.53 testes Linux sem falhas/erros/skips; local52pass/umskip POSIX explícito. CPU/memória/PIDs sob excesso comprovados no LinuxCI, sem alterar pendências Desktop/agente/advisories.

Refinamento documental do próximo item antes da implementação: [protocolo TCP/UDP](docs/SANDBOX_NETWORK_PROTOCOL.md) escolhe modo diagnóstico separado/mesma imageID, com20ferramentas. Fixture none, controle positivo na rede da fixture por container:ID próprio e worker negativo none independente; positivos exatos antes/depois, fixture viva sem reinício, namespaces observados vivos, erro I/O classificado e timeouts/cleanup restritos. Não compartilha host/PID/IPC, não publica portas nem cria bridge. READ_TIMEOUT não limita necessariamente connect/accept; readiness exige intercâmbio real e ausência de disponibilidade comprovada torna resultado inconclusivo. UDP fecha/reabre socket entre peers. Decisão operacional restrita ao diagnóstico já previsto em4.3, sem escolher topologia do agente.

Nenhuma execução/instalação/scan novo ou mudança de política/achados neste refinamento. AJ-NET completo/DNS/LAN/metadados/internet e baseline com HIGH17/CRITICAL2 continuam abertos. Pedido assíncrono a João busca evidência de quickstart/explicação pessoal, sem presumir resposta ou aceite. Documentação exige UTF8/diff/revisão e coerência de escopo, não red artificial.

Revisão documental somente leitura confirmou contrato sem bloqueantes técnicos; textos antigos de4.3/backlog foram alinhados ao mecanismo escolhido/comprovado. UTF8 estrito/diff-check e Gitleaks no protocolo passaram. João respondeu que ainda não executou o ensaio e pediu roteiro guiado; preparar após este refinamento, sem registrar aceite pessoal fictício.

### 9.112 Primeiro ensaio guiado solicitado por João — B08.5b

PR168/3e4025ee9df93899067b33fdfb25a09dea2cd079 integrou o refinamento de rede após Secret Scan307/run39072191542 verde no head3f88b0e979d9294f6c7ab088a77a553e338f8721. Somente docs/filtros sem suite de runtime, revisão sem bloqueantes e nenhum pedido/review/thread remoto pendente.

João respondeu que ainda não executou o quickstart/demo e pediu ensaio guiado. Objetivo documental: acrescentar ao roteiro existente etapas curtas com pré-requisitos, pausas Build/Prepare/Activate/Demo/Down, produto em cinco frases, seis perguntas com evidências e retorno curto sem segredos. docs/DEMO.md reaproveita o quickstart como referência única dos comandos de build; preflight só consulta versões/Server.Os/SHA, para João executar. Nenhum acesso ao daemon local, instalação, build ou infraestrutura executados pelo agente neste incremento. Não autoriza kind privilegiado local nem conclui Kubernetes/Desktop/aprendizado/segurança pela existência do guia.

Arquivos: DEMO/spec/task/backlog. Preservar env/volumes, exemplos fictícios e bloqueio sob falha; package com skipTests não substitui CI. Pausas distinguem impedimento do ambiente, falha operacional e dúvida conceitual. Aceite: UTF8/links locais existentes/diff/revisão documental e único próximo passo técnico; execução/entendimento aguardam evidência pessoal de João, sem checklist preenchido ficticiamente. Documentação não exige red artificial.

Verificação documental: links locais existentes e contidos no repositório, UTF8 estrito nos quatro arquivos, um próximo passo técnico/diff-check/Gitleaks no DEMO passaram. Revisão independente somente leitura sem bloqueantes; alinhamento com quickstart/env/volumes/limites confirmado. Nenhum comando do ensaio executado pelo agente.

### 9.113 Primeiro experimento TCP/UDP — B08.7f.1

PR169/45576e2bb830213d95d27e569c5f16fce20e43b3 integrou ensaio guiado após Scan309/run39072370740 verde no head29373e1516d2b42d7229e484af9f3733b0992f1c, somente docs/filtros sem suites de runtime, revisão sem bloqueantes e nenhum pedido/review/thread remoto pendente. Execução pessoal continua pendente.

Objetivo/aceite antes da implementação: executar contrato docs/SANDBOX_NETWORK_PROTOCOL.md sequencialmente TCP/UDP, servidor na mesmaimagem/none e cliente diagnóstico container:fixture própria, worker real none sem relaxar seu validador. Refatorar somente validação comum das demais restrições para reutilização explícita; wrapper validate_worker continua none. Positivos nonce exato antes/depois, fixture viva/semrestart e endpoint ligado comprovado por /proc/net do próprio namespace antes/depois do negativo. Negative precisa I/O Connection refused observado com clientefuncional; timeoutexterno/sintaxe/clienteausente não é PASS. Namespaces device+inode comparados vivos. Fixtures/portas altas/loopback somente; nenhuma bridge/porta publicada/host real ou credencial.

Arquivos previstos: network_controls/testes, validação comum containment e chamada core_ci/docs. GNUawk NONFATAL/READ_TIMEOUT por manualoficial; envmínimoC locale paraerroclassificado. Servidor fecha/reabre socket por peer, READ_TIMEOUT15s; clientes1s/timeoutexterno5s/retriespositivoslimitados e job15min. Controllerverificaendpointexclusivamentenafixturevalidada comexec restrito e saídaselecionada, semclientenovo. Reportselecionado inclui comandos/configSHA/namespace/resultados/IDs/checkout/imagem/UTC herdadosdocore. RiscosUDPpeer/readiness/normalizaçãovalidação; provarTDD e CI. Nenhum runtime/dependência/privilégio novo, Docker local ou aceite dos advisories/Desktop/agente.

TDD:3testes focados/oito falhas esperadas por validação ausente antes da implementação. Removida descoberta duplicada de TestCase importado usando import do módulo de fixtures (contagem correta3, sem ocultar falhas). Green56descobertos/55pass/umskip POSIX conhecido no Windows,0,420s. Core mantém wrappers none; função compartilhada exige fixture própria viva e nunca normaliza State/NetworkMode para simular validação. Cleanup valida propriedade/configuração reais separadamente da exigência de liveness. Diff-check passou; revisão/CI real pendentes.

Green real: Sandbox Core35/run39072992414/job117514284840 e Secret Scan311/run39072992407 verdes no head98ddd268b98414a692a4f2c3012aea6ccaed3f4d;56 testes Linux sem falhas/erros/skips. Artefato12115633765:164138bytes/SHA2569739e6e0cbd754b2c1fae2cb83fab9acd0e63924544badce6cef13fb541fbf37, quatro arquivos selecionados; checkoutd545f2b82464a3f647beb1a581afe70bd043a049 tem pais45576e2/98ddd26 confirmados na consulta ao commit. Imagemsha256:36500aa277cc666e59b2ad705cdcceed9c6b9f54b20629b475075cd764823f4d.

TCP: fixture/positivos namespace4/4026532274, negativo4/4026532337. UDP: fixture/positivos4/4026532273, negativo4/4026532336. Ambos positivos antes/depois ECHO1; negativos REFUSED-1, exit0/semOOM; probes da porta8707 em estadoTCP0A/UDP07 antes/depois PASS. Harness exige fixture viva/StartedAt estável/RestartCount0 durante o protocolo; não há comparação após sua destruição. Auditoria refez hashes de comandos/configurações e validate_exchange; Gitleaks8.30.1 no JSON selecionado sem candidatos. Revisão estática sem bloqueantes; nenhum Docker local. Baseline HIGH17/CRITICAL2 continua sem aceite; AJ-NET completo/DNS/LAN/metadados/internet/Desktop/agente permanecem pendentes. Gates do último SHA serão conferidos antes da integração.

### 9.114 Fila de fechamento da v1 — revisão em18/10/2026

PR170 integrada emcacd2134632e63ecceee97e0efe2ca5aeb4da42d após Core37/run39073194276 e Scan313/run39073194273 verdes no heade940a5e3ef264cd9bef2d29f1ca1f3e27b3a09fb; nenhuma revisão/thread/solicitação remota pendente, merge com SHA esperado e main sincronizada. Prova9.113 permanece restrita a namespacesTCP/UDP.

João pediu atualizar o backlog para concluir a v1. Fila vigente em docs/BACKLOG.md ordena remediação do core, controles ainda sem prova, lacunas históricas de publicação, compatibilidade local, ensaio pessoal e candidato final. Critérios/responsáveis/dependências explícitos; não reabre fluxo financeiro/KubernetesCI/recursos já comprovados, não adiciona frontend/painel ou recálculo percentual por PR. Task aponta uma única análise executável: proposta de baseline corrigida antes de instalar/trocar distribuição/compilar patches.

Investigação somente leitura em17/10: trackers oficiais Debian40467/40468 mantêm trixie5.2.1-2/sid5.3.2-1 vulneráveis; CERT Polska identifica correções upstream5.4.1, publicação Ubuntu registra backport40467/40468/40469 em5.2.1-2ubuntu0.1. Links no backlog. Não há baseline nova validada nem correção dos outros IDs demonstrada; build próprio exigiria proveniência real no manifesto/scanner e manutenção explícita. Triagem proíbe troca automática de distribuição/patches. Próximo resultado deve ser proposta revisável para direção de João, sem repetir testes FS sob novo nome para fechar HOST/TOOLS artificialmente.

Incremento documental: verificar UTF8, links locais, diff-check e revisão; nenhum teste de comportamento novo, download/instalação ou Docker local.

### 9.115 Proposta de rota de remediação do core

PR171/395957e8f22e175c46f36a542d5c6d3d89be004a integrou fila de fechamento após Scan315/run39095379297 verde no headf54ac664adc9ccec217a1642870f0cd0338ea4d7; docs apenas, filtros sem runtime, revisão sem bloqueantes e nenhuma solicitação/review/thread pendente.

Comparativo somente leitura em18/10, docs/SANDBOX_REMEDIATION_PROPOSAL.md: dados OSV oficiais Canonical para Ubuntu24.04LTS registram fixed gawk40467/68/69 em1:5.2.1-2ubuntu0.1, systemd16742 em255.4-1ubuntu8.17 e ncurses69720 em6.4+20240113-1ubuntu2.1. Para ACL54369 e util-linux76642/78408/78409/78410 há introduced0 sem fixed;40553 sem entrada affectedNoble não é prova de código ausente. Esses dados não são scan da candidata; identidade Ubuntu, cobertura e conteúdo ELF ainda precisam ser validados.

Recomendação revisável: avaliar core integralmenteNoble com pacotes oficiais, baseline/pins antes de resolução, inventário sem execução, adaptação failclosed do scanner Debian13 paraUbuntu24.04 sobTDD, repetição dos controles e comparação completa de findings. Alternativa Debian/build próprio exige manutenção/proveniência local reais. Nenhuma rota aceita risco nem garante correção dos11IDs. A triagem proíbe troca automática de distribuição/patches; solicitar direção de João sobre proposta concreta. Nenhuma imagem/pacote/toolchain baixada ou instalada; appsJava intactos.

João escolheu explicitamente em18/10: avaliar UbuntuNoble oficial no CI, sem aceite automático. Direção restrita à candidata/protocolo descritos; não aprova build próprio, promoção da imagem ou supressão de findings. Próximo incremento fixa baseline/inventário sem executar processos antes de projeção/scanner/testes.

### 9.116 Inventário candidato Noble sem execução — B08.7d.4a

PR172/28b168b36b9f5d01510ddfc7b94bbbbb3834859e integrou proposta/direção de João após Scan318/run39095571640 verde no headd3d268024e88e145d545a6a7f4a233783fa7e6fb, docs/filtros sem runtime, revisão sem bloqueantes e nenhum pedido/review/thread remoto pendente.

Objetivo/aceite antes de download: inventariar candidata Ubuntu24.04 oficial em CI hospedado, sem iniciar processo, com índice/plataforma mesmaimageID e release realubuntu24.04. Não substituir baseline/core Debian nem alegar correção dos CVEs. Origem oficial consultada18/10 https://hub.docker.com/v2/repositories/library/ubuntu/tags/24.04: índice68ee22004a9109b44973313b02ff7b1de250f1de0f5ecb628d73f579aaff33ac, linuxamd64a2d43bffc46670d7108bb3c0468c67c5557c4c92e83e1e34cbff1322ad1b94dc,29765758bytes comprimidos, atualização17/10T04:04:16Z. Necessidade: avaliar pacotes oficiais corrigidos sem fork; baseline.noble.env separado antes do pull, sem instalação local/dependência nova no worker. Pin não garante advisories corrigidos.

Arquivos previstos: gerador de inventário/controlador/testes, baseline separada e workflow candidato sósource. Reusar parsing tar/dpkg/identidade/cleanup, manter API/pins padrão Debian, aceitar candidato somente por opção explícita e validar usr/lib/os-release regular/limitado sem executar shell. Riscos: confundir OS/proveniência, promover candidata sem testes, imagens mutáveis/volumes/mounts extras; TDD deve rejeitar divergências e pipeline não executa core candidato. Relatórios selecionados somente, sem tar/Config/Env completos. Nenhum Docker local.

TDD4métodos novos/10falhas assert esperadas por ausência de validação/relatório antes da implementação. Green60descobertos/59passWindows/1skipPOSIX conhecido; defaultDebian continua recusando metadataNoble e candidato recusa OS ausente/divergente/duplicado/expressão/arquivo excedido, origemDebian e estadoiniciado. Perfis aceitam bool exato, pins separados. Nenhum mock de Docker nem execução local; revisão/CI real pendentes.

Green real no headcd2ac366ccdb721a7ee69945d3bef9e568f2311e: Noble Source1/run39095747017/job117581706255, Core39/run39095746912 e Scan320/run39095746870 SUCCESS;60 testes Linux sem falhas/erros/skips. Artefato12124711231:134142bytes/SHA256d86af545ef323650cd3b32bbf9e73a02ff740f32d89ef7b18cacf4d3786f2b15 contém somente source-inventory.json/SUMMARY.md; checkout65ffbf91f236bce19133c0590d169153e65f0342 tem pais28b168b/cd2ac36 confirmados na consulta ao commit.

Inventário auditado: imageIDsha256:6277ab668b2ad3c3ab851d370faa1690d324b30db29d342527f61fed28f20f36, releaseubuntu24.04, containerNeverStartedtrue,92pacotes/3448entradas. ExportSHA256dba47c620b707a23aa17719a46189778b02d2935550ae82c122afd18420163ea.20 nomes presentes, mas awk resolve usr/bin/mawk1.3.4.20240123-1build1; gawk/libmpfr6/libreadline8t64/libsigsegv2 não estão instalados na origem. Presença do nome awk não comprova clienteTCP/UDP. Próximo: fixar pacote oficial GNUawk corrigido e dependências Noble antes da projeção; não executar teste de rede com cliente ausente.

Pacotes reais selecionados: libsystemd0=255.4-1ubuntu8.17, libtinfo6=6.4+20240113-1ubuntu2.2, libacl1=2.3.2-1build1.1 e mount/libmount1/libblkid1=2.39.3-9ubuntu6.6. Isso é proveniência, não scan/aceite ou correção dos IDs restantes. Gitleaks8.30.1 no JSON selecionado sem candidatos; revisão independente sem bloqueantes, nenhum Docker local. Gates do último SHA serão conferidos antes de integrar.

### 9.117 Construção/avaliação do core Noble candidato — B08.7d.4b

PR173 integrada em60e606ad16eeb659d8790baabc8c651aa62faf9b após NobleSource2/run39095838468, Core40/run39095838495 e Scan321/run39095838484 verdes no head91182fcc067f8b53fdeba449dc9a8fc116a51639; revisão sem bloqueantes, nenhum pedido/review/thread remoto pendente. Origem Noble inventariada, não aceita como core.

Objetivo/aceite antes da resolução: construir candidata Noble explícita reutilizando Dockerfiles/projeção/20comandos e controles, sem alterar padrão Debian. Scanner precisa SBOM/PURL/OS/resulttype Ubuntu24.04 e cobertura exata de sua projeção; relatório Debian/mistura/erro não são scan válido. Preservar todos os findings e baseline sem promoção automática. Arquivos previstos: core_ci/scan_core/testes/workflowNoble, lock separado e docs; project_core só muda se falha concreta exigir. Nenhum pacote sid/DEBUbuntu em Debian, compilador próprio ou privilégio novo.

Baseline registrada em packages.noble.lock.json antes do download dosDEBs: gawk1:5.2.1-2ubuntu0.1/463234B/SHA256baaf6853bea746485bff4ae0e506599b3c5093ebe6ec9b9584e4272f94f75b93; libmpfr6=4.2.1-1build1.1/353020B/aebc1c8b69a1f98bb43dfc268daecd181116dbf40b13ee4e822eb4bdd52b493a; libreadline8t64=8.2-4build1/152856B/563977a16df03b611f5239cc1e9a0426e86479fcc616b5c9e200ea32063119e5; libsigsegv2=2.14-1ubuntu2/15042B/889f338bea4ebfd999939d946da4ac0a45668264a5aae78e023feeb0529505b8.984152bytes totais; libc6/gmp/libtinfo/procps/libproc já presentes na origem auditada, sem sobrescrever com Debian.

Metadados oficiais consultados18/10: noble-securityRelease17/10T23:35:54Z/mainPackages.gz SHA256f0825a95f5053b7b602e1f98a3ee993369c08adb8e3070a8a76b86962ec7f888/1409442B; noble-updatesRelease18/10T01:52:05Z SHA256325b055e7673eb0313e9e2f883c5bdb66f46c3593df59d1910e6fb72cb024310/1728828B; nobleRelease25/04/2024T15:10:33Z SHA256e0d7e4cbb09d2aa7f9e104a1488817417bc9d85f3e5d9a21156a52ec641ae531/1808488B. URLs oficiais no lock; índices conferidos contra Release antes de descompressão limitada. TLS+hash não é alegação de assinaturaGPG verificada. Ainda nenhumDEB baixado/executado localmente.

Preparação fixa do candidato continua root/offline noCI para extrair controles/listas/conteúdo, sem executar scripts maintainer; worker sóUID10001/rede none/RO/capszero/NNP/limites. PROCINFO5.2.1 é compatibilidade funcional, não prova do backport: exigir control oficial completo, SHA doDEB e vínculo doELF no manifesto. ACL/util-linux e findings novos podem reprovar candidata; nenhuma redução de cobertura ou supressão. Primeiro TDD valida perfil/pacotes/identidadeUbuntu/cobertura antes da implementação.

TDD5métodos/17falhas assert esperadas antes da implementação; green65descobertos/64passWindows/1skipPOSIX conhecido,0,538s. Novos controles exigem plano4pacotesUbuntu/gawkbackportexato/hostoficial versus default6Debian e rejeitam nome/versão/arquitetura/path/tamanho/hash inválidos; SBOMUbuntu e report estrito preservam fonte/findings e recusam OS/tipo/cobertura divergentes. Nenhum teste de runtime local; revisão/CI real pendentes.

Green real no head5e60572bc831ecbd2658ed5c5d38525978a2fd88: NobleCandidate4/run39096167262/job117582958788, DebianCore42/run39096167307 e Scan323/run39096167251 SUCCESS;65 testes Linux sem falhas/erros/skips. Artefato12123579802:158042bytes/SHA25693e3df579ef38a10b46f1a8af649f27bfe4c8cf131ff81fe7ade39b2e09029ec, quatro relatórios selecionados; checkout9269b2f6d140c519a0214650c53a7f66ae532d5c tem pais60e606a/5e60572 confirmados na consulta ao commit. ImageIDfinalsha256:812be49b26e794fcd789ce6672a3c93e08456f5f4f701cd351506a4928d3a286, candidataintermediáriasha256:81db866b416cc980b50738df56dba7a3e26fc38a956a305477e2cb338c6cdecd.

Export exato auditado:95arquivos/49diretórios/2links/31componentes,20comandos. Gawkcontrol1:5.2.1-2ubuntu0.1 preservado, usr/bin/awk provém usr/bin/gawk/packagegawk/ELFSHA2569150b42e78b22231bd83131e1db2530a7a7fa0677e189ac7c5cc1520c42c9e88. Smoke e seis controles FS/SEC/PRIV/LIFE/SCOPE passaram; CPUdelta36períodos/36throttles/3552524usec com dois cálculos progredindo; memóriaeventos37/1/1 e recuperação32MiB; PIDspico128/retidos128/recuperado1; TCPUDPpositivos/negativos classificado passaram. Auditoria reaplicou validadores de recursos/exchange e hashes comando/configuração/SBOM/vínculoimagemcheckout. Gitleaks8.30.1 no JSON selecionado sem candidatos, revisão estática sem bloqueantes.

Scanner reconheceu Ubuntu24.04 e31identidades binário/fonte exatas: UNKNOWN0/LOW1/MEDIUM11/HIGH0/CRITICAL0. Nenhum dos11IDs anteriores foi emitido. Isso NÃO comprova correção dos11: a consulta OSVCanonical9.115 ainda apresenta ACL54369/util-linux76642/78408/78409/78410 semfixed; ausência no scan exige conciliação de fontes/cobertura/aplicabilidade antes de qualquer disposição. MEDIUM/LOW novos preservados, sem supressão. Baseline Debian/default não substituída; candidata não promovida e nenhum risco aceito. Próxima análise compara os11IDs e os12IDs remanescentes, separando correção oficial, lacuna do scanner e necessidade de análise de código. Gates do último SHA serão conferidos antes da integração.

### 9.118 Conciliação dos advisories da candidata Noble

PR174 integrada emaa473916a5c2631c01615b27815374da9649c285 após NobleCandidate5/run39096319111, DebianCore43/run39096319165 e Scan324/run39096319250 verdes no heade8fc73e5a91576fe36c72fece603381b3520741c; revisão de implementação/evidência sem bloqueantes, nenhuma revisão/thread/solicitação remota pendente. DefaultDebian conservado, candidata não promovida.

Dossiê docs/SANDBOX_NOBLE_FINDINGS.md concilia11IDs anteriores e12emitidos, sem usarHIGH0/CRITICAL0 como aceite. Fonte oficialCanonicalOSV distingue versõesfixed gawk/systemd/ncurses de lacunas ACL/util-linux e40553. Consulta18/10 aos dados públicos do scanner registra ACLNoble ignored/backport too intrusive e quatro util-linux needs-triage; importadortrivy-db corrente aceita somente needed/deferred/pending/released. Mecanismo compatível com ausência dos cincoIDs, mas commits/dados exatos geradores da DB auditada não foram identificados retrospectivamente. PáginasUbuntu/Launchpad inacessíveis, sem confirmação direta por elas.

Nenhum finding bruto alterado/suprimido e nenhuma disposição de risco implícita. Próxima análise: ACL54369 na biblioteca/consumidores exatos versus privilégios/mounts impostos; não confundir mitigação com correção. Registrar também quatro util-linux/40553 e os12IDs remanescentes. Apenas documentação, verificar UTF8/links/diff/revisão; sem dependência/instalação/Docker local ou nova execução de comportamento.

### 9.119 Mapa estático dos consumidores ACL reais — B08.7d.4c.1

PR175 integrada em65df53bb6f69a762a36179fcc92a9ff99944b991 após Scan326/run39096537431 verde no heada7c9e2f7594359a4bb520109b4dcfb13b03940a8; somente docs/filtros sem runtime, revisão sem bloqueantes e nenhuma revisão/thread/solicitação remota pendente.

Objetivo/aceite antes de editar: mapear todos osELFscommand/library/loader da projeção real para DT_NEEDED, imports/exports ACL versionados e mecanismos de lookupdinâmico. Usar somente Pythonstdlib/readelf existentes no controladorCI; não executar candidato/ldd/exploit, instalar ferramentas, alterar worker ou promoverNoble. Dados partem do exportfinal já auditado, SHA de cadaELF corresponde ao manifesto, readelf lê cópia600 própria sem execução. Mapa exige cobertura exata e controlepositivo libacl exportando acl_get_file/acl_set_file/acl_extended_file/acl_delete_def_file; erro/tabela ausente/truncada/timeout/hashdivergente são falha operacional, não ausência de consumidores.

Arquivos previstos: acl_analysis/testes, chamada/report core_ci e docs. Registrar hash/argumentos/readelfVersion/commit/imageID/UTC, interfacesACL_*_fd/*_at e dlopen/dlsym/dlvsym observados, cadeias deDT_NEEDED por comando. Ausência de import não demonstra códigoausente/inalcançável; interfacesat/fd presentes não provam adoção em todos os caminhos. UID/caps/NNP/mounts são contexto mitigador já testado, não correção deACL.

Fontes primárias consultadas18/10: https://security-tracker.debian.org/tracker/CVE-2026-54369 descreve quarteto/pathcontrolável/chamadorprivilegiado; divulgação upstream https://www.openwall.com/lists/oss-security/2026/06/29/1 explica novasAPIsem2.4.0 e compatibilidade dasantigas. Fontecoreutils9.4/copy.c aponta copy_acl comFD-1 em preserve/move como pista, não prova da compilaçãoUbuntu. Contrato readelf: https://sourceware.org/binutils/docs/binutils/readelf.html . Nenhum download/dependência novo; TDD antes do parser/mapa.

TDD5métodos/14falhas assert esperadas por ausência do parser/mapa antes da implementação. Durante green, corrigido uso inválido de slice em Match para group(3,4,5); regressão adicional observou duas falhas semânticas ao aceitar tipo/binding desconhecidos e passou a rejeitá-los. Green70descobertos/69passWindows/1skipPOSIX conhecido,0,584s. Nenhum ELF/Docker executado localmente; parser/mapa em revisão e CI real pendentes.

Revisão encontrou controlepositivo que aceitava quartetos definidos apenas pelo nome. Red adicional6ºmétodo/trêsfalhasassert esperadas com OBJECT/LOCAL/HIDDEN; correção exige exportsFUNC/IFUNC, GLOBAL/WEAK e DEFAULT/PROTECTED. Green71descobertos/70passWindows/1skipPOSIX,0,628s; nenhum achado foi omitido. Revisão final/CI real pendentes.

Green real no headfb236a195a615303ac999ab871f95b26fdbd1957: NobleCandidate7/run39100876538/job117596715871, DebianCore45/run39100876609 e Scan328/run39100876614 SUCCESS;71 testes Linux sem falhas/erros/skips. Artefato12126710667:166564bytes/SHA256c01e2a9cadd41c1fafdda2a9a5f6eb6de74747f22011115d3b649eb42fbbdb3d; quatro relatórios selecionados. Checkoutd114defbda9636ff6c70a5b5960b07cb852f9561 tem pais65df53b/fb236a1 confirmados na consulta ao commit. ImagemNoblesha256:bcc978211dbc5de699771a209890c4f307836dcf3ec851c35ec312e4dc26c3cd; readelfGNU2.42.

Auditoria do mapaNoble:44ELFs/cobertura/hash/role/package iguais à projeção, argumentosSHA conferidos, map_acl_consumers reaplicado coincide. Provedorlibacl1=2.3.2-1build1.1/SHA2561f5247285409ec89990e9fe384d78dfb2ae6ec8e210a2657073babc8d6b7e54f exporta quarteto como FUNC/GLOBAL/DEFAULT. cp/mv(coreutils9.4-3ubuntu6.3) importam acl_set_file/acl_delete_def_file e acl_set_fd; sed4.9-2ubuntu0.24.04.1 importa acl_get_file/acl_set_file/acl_delete_def_file e acl_get_fd/acl_set_fd. Todos versionadosACL_1.0; nenhumaAPI_at observada nesses consumidores. Somente cp/mv/sed alcançamlibacl no grafoDT_NEEDED da projeção; lookupdinâmico e código incorporado permanecem fora dessa inferência.

ScanNoble preserva MEDIUM11/LOW1/HIGH0/CRITICAL0; mapa não corrigeACL nem sustenta nãoafetação. Gitleaks8.30.1 noJSONselecionado sem candidatos; revisão do achadoexports tratada. Próxima análise deve ligar fonteUbuntu exata desses consumidores aos ramospathname/FD e autoridade efetiva, incluindo controlador; não criar outro canário que apenas preserveACL como se fosse remediação. Gates do último SHA ainda serão conferidos antes da integração.

### 9.120 Fonte Ubuntu exata e autoridade dos consumidores ACL — B08.7d.4c.2

PR176 integrada em7f3737a919fd22f7dc8b8eb302c5ae1d5a3a83db após NobleCandidate8/run39101090805, DebianCore46/run39101090821 e Scan329/run39101090754 verdes no headbe412b19932fd17473d29d8df744c5c792007a72, revisão estática/evidência tratada e nenhuma revisão/thread/solicitação remota pendente. Mapa71Linux/44ELFs não encerraACL.

Objetivo/aceite antes de baixar fontes: revisão estática de coreutils9.4-3ubuntu6.3 e sed4.9-2ubuntu0.24.04.1 exatos, incluindo série de patches/distribuição/configuração; localizar ramospathname/FD relevantes a cp/mv/sed e autoridade do worker/controlador. Só texto em arquivos regulares, sem executar fontes/configure/patches/binários/exploits; nenhuma biblioteca/runtime instalado. Diretório próprio ignorado sob.local/agent-sandbox; hashes/tamanhos validados antes de abrir tar, limites/path/links verificados, não extrair nem executar árvore inteira. Nova evidência será matriz por consumidor, não declaração automática de código não afetado ou waiver.

Baseline de fontes oficiais consultada18/10 viaHTTPS antes da resolução: coreutils.dsc https://archive.ubuntu.com/ubuntu/pool/main/c/coreutils/coreutils_9.4-3ubuntu6.3.dsc SHA256419fea2f0fec8299d95cafb11425391fe45d60b30d052c7f1e3a162ea56a6653; seu Checksums-Sha256 fixa coreutils_9.4.orig.tar.xz5979200B/ea613a4cf44612326e917201bbbcdfbd301de21ffc3b59b6e5c07e040b275e52 e coreutils_9.4-3ubuntu6.3.debian.tar.xz43156B/23eb9e94564e2451ea02a879daa0ee9ba8db3777e84e020fcd08d49aaebc57d4. Sed.dsc https://archive.ubuntu.com/ubuntu/pool/main/s/sed/sed_4.9-2ubuntu0.24.04.1.dsc SHA256b62f26deec4d06d8d096d577e0a0eb004f4e79da2c75ed5338e1ed8c175f9fcf; fixa sed_4.9.orig.tar.xz1397092B/6e226b732e1cd739464ad6862bd1a1aba42d7982922da7a53519631d24975181 e sed_4.9-2ubuntu0.24.04.1.debian.tar.xz63288B/81ac2757638817c9628f51dbdf425e0bfc820dd8a97e2bdef10cdaeba1dec7c0. Fontes/tar de patches total7482736bytes; mesmos diretórios oficiais dasDSCs. TLS+SHA não é assinaturaGPG verificada nem reprodução do buildUbuntu.

Arquivos previstos: dossiê ACL/backlog/task/spec, sem código de produto. Relacionar fonte/pacote/ELF jáauditados, alterações dos patches e configurações observáveis; distinguir importdinâmico de execução, ausência de autoridade de correção. Contexto do controlador inclui preparação antes do worker e uso de caminhos alteráveis após execução; não prometer contenção do agente atual. Documentação requer inspeção/UTF8/links/diff/revisão, sem red artificial.

Resultado da leitura: quatro arquivos/tamanhos/SHA conferidos,36 textos selecionados tiveram tamanho/SHA revalidados; séries com dez patches coreutils e um sed. Matriz e linhas da fonte original em docs/SANDBOX_NOBLE_FINDINGS.md. coreutils copy.c contém chamadas com descritor -1; qcopy-acl tem ramo USE_XATTR, logo não generalizar libacl para toda cópia. sed execute.c fornece FDs e rejeita entrada in-place não regular; seus helpers preservam pathname, mas ramo de ACL padrão de diretório não é atingível por esse percurso regular demonstrado. Não houve config.h gerado/build reproduzido, correção de ACL54369, conclusão global de nãoafetação ou promoção. Containment prepara ACLs antes dos workers, remove worker antes das leituras seguintes no retorno normal; controlador/runner/daemon permanecem confiáveis e agente atual não foi contido. Revisão independente de leitura conferiu36selecionados e destacou a restrição S_ISREG; incorporada à matriz. Sem teste comportamental novo por ser documentação, sem execução local de Docker.

Verificações locais deste incremento documental: decodificação UTF8 estrita e links relativos dos quatro documentos passaram; SHA256 dos quatro compactados e tamanho/SHA dos36 textos revalidados. `git diff --check` passou; Gitleaks no dossiê retornou0/nenhum achado. Hook completo e Secret Scan remoto exigidos antes da integração. Nenhuma mudança executável que justifique repetir a suíte Java ou fabricar red.

### 9.121 Proposta explícita de fechamento e nova recuperação histórica

PR177 integrada em71bf871d8a7b99cc2433ac8047511eee4c334ba4 após SecretScan331/run39101524012 verde no head72a8cd378fdab9ce0111c67e2b936b5272e0a998; mergeable clean, sem reviews/threads/solicitações pendentes. Alteração exclusivamente documental, filtros não dispararam suítes de código; verificações locais em9.120.

Objetivo/aceite deste incremento: apresentar opções concretas para João decidir o recorte da v1 e a lacuna histórica, sem modificar o plano ou aceitar baseline/risco por inferência. Arquivos previstos: docs/V1_CLOSURE_PROPOSAL.md, backlog/task/spec; risco é confundir proposta de adiamento com correção ou conclusão. Nenhum código/runtime/dependência/teste de negócio alterado.

Consulta somente leitura via conectorGitHub em18/10/2026: runs37847328359/37846134850/37844620033/37844107153/37843707080 retornaram total_count0/artifacts[]; leitura job111053029171 retornou Transport closed. Nenhum conteúdo desses seis itens foi recuperado/revisto. Não inferir expiração/exclusão/conteúdo limpo. Proposta de disposição histórica preserva a lacuna; depende de decisão específica.

Após leitura da proposta, João escolheu explicitamente separar a pesquisa de sandbox da v1 do backend, preservando achados e sem aceitar/liberar o core experimental. CREDPAY_PLAN/README/backlog/task passam a refletir essa decisão; itens históricos continuam como evidência, sem reclassificar pesquisa como entregue. Não autoriza uso do core pelo agente, baseline candidata, CVEs, novos privilégios ou implantação externa. Ensaios locais e explicação pessoal continuam necessários. Disposição histórica foi perguntada separadamente e continua pendente; a escolha do recorte não a aprova. Ausência de resposta não é aprovação.

Preparação operacional da validação final: adicionar somente workflow_dispatch aos sete workflows existentes dos dois módulos, fluxo, imagens, Compose, Kubernetes e inventário. Objetivo é permitir execução do candidato identificado sem mudança fictícia no código; PR atual também dispara cada workflow pelo seu próprio caminho alterado. Nenhuma etapa/permissão/versão/segredo/runner alterado, nenhuma execução local de Docker. Aceite exige todos os checks aplicáveis do head final e auditoria/triagem dos inventários; falhas reais serão corrigidas, não suprimidas. Incremento não fecha aceites pessoais ou revisão histórica.

### 9.122 Validação integrada do candidato backend e retomada em22/10

Objetivo/aceite antes das alterações: consolidar o candidato real da PR178 e registrar limites/aceites externos sem declarar v1 completa; atualizar relatório de validação, resumos vigentes e triagem. Retomada22/10 exige inventário atualizado, pois os checks e DBs existentes datam18/10; nenhuma mudança de código demanda repetir as oito suítes nesta PR documental. Arquivos previstos: docs/V1_VALIDATION.md, README, backlog/task/spec e infra/security/TRIAGE.md. Risco: confundir corte18/10 com ausência de vulnerabilidades em tempo real ou transferir aceites pessoais ao CI.

Estado remoto revalidado: oito runs do head7e4233d5d9f952637510f9bc66a76a298b225bdc concluídos com sucesso; 522 testes transações e340 processamento, sem falhas/erros/skips, Checkstyle0. Flow159/Images126/Compose134/Kubernetes28/Inventory122/Scan335 com resultados, URLs e limites no relatório dedicado. Revisão independente dos deltas/documentação e inventário sem bloqueante; reviews/threads/requested_reviewers vazios, mergeable clean e expected_head_sha usados antes do merge178/ea175e177f9c99ff371cbe30a6f100a72d24db5f em22/10.

Artefato12127116199/10997B/SHA5986f78cea9898bf8bb89ee810bc7b247a7f340b6ab740c8fa75f51933a969e2: seis arquivos UTF8 com limites/tipos/nomes/digest conferidos; checkout028f83e/parents71bf871+7e4233d conferidos viaAPI. Cobertura selecionada107/243 e todos registros/pacotes iguaisInventory111; H0/C0 no corte18/10, demais achados preservados. Primeiro assert local Installed==Version de OS falhou por separar versão upstream de epoch/release; corrigido apenas o método de auditoria, explicitando campos não preservados, sem inventar revisões ausentes ou alterar scanner. Não rehash local de JAR/imagens originais nem revalidação do raw descartado; Gitleaks nos arquivos selecionados retornou0. Revisão independente confirmou esses limites.

Sete logs foram relidos somente em memória em22/10: seis regex de credenciais e candidatos JSON financeiro retornaram zero candidatos. Não é Gitleaks sobre logs originais nem cobertura de todos formatos; só contagens/limites persistidos em.local/security/v1-logs-reviewed.json. Log SecretScan fora desse recorte. Memória da execução anterior não estava disponível na retomada; leituras reais foram refeitas, sem presumir revisão de bytes indisponíveis. Limites históricos de B08.1 e ensaio/execução de João continuam pendentes. Nada autoriza a sandbox adiada ou pagamento real/deploy externo.

### 9.123 Inventário atualizado e aceites externos restantes — 22/10

Objetivo/aceite antes das alterações: registrar resultado real de Inventory124 e delta de metadados após auditoria; atualizar somente relatório público/README/backlog/task/spec, sem novo comportamento ou dependência. Risco: chamar Statusfixed de correção instalada ou encerrar aceites pessoais por resultado de CI. PR179 integrada em65fe4ebcb79e61cc2541bc18d963f95664f58d90 após Inventory124/run39862739218 e Scan337/run39862739139 verdes no headdd4c9faba54a9bb2fcd4dc68c3487b096ba449d1, revisão sem bloqueantes/reviews/threads/solicitações pendentes e merge clean com expected_head_sha.

Artefato12461853306/11115B/SHA819f59c2d5b2a6a6ea63a6026615b60332114c09f3ddef1d6cf4b83d8decb516 baixado em diretório próprio ignorado, seis arquivos UTF8 regulares/nomes únicos/limites e digest auditados; esquema/cobertura107/243/contagens/identidade conferidos, Gitleaks0 e revisão independente sem bloqueantes. Checkout76db612d9e6da2af64ab8f1b5f4034217bfd8013/parentsea175e1+dd4c9fa conferido viaAPI. DBs22/10, H0/C0 nos quatro alvos, JARM3/imagemM32L22. Sem delta de pacotes, versões instaladas, IDs ou severidades. Cada imagem tem18 mudanças de Fixed/Status, noveIDsLOWcurl/libcurl4t64; Installed10.15 e Fixed10.16 não demonstram correção instalada. Detalhes e limites mantidos em docs/V1_VALIDATION.md; não revalidar raw/JAR/imagem originais por inferência.

Jobnovo120117245956 revisto somente em memória: seis classes de regex e candidatos JSON financeiro retornaram zero candidatos. Nova consulta22/10 aos cinco runs históricos retornou total_count0; job111053029171 manteve Transport closed. Não há conclusão de conteúdo limpo/expiração/exclusão nem disposição de João recebida sobre a lacuna. O próximo aceite depende dessa direção e da execução/explicação pessoal no ensaio guiado; frontend/painel/sandbox continuam posteriores, sem promoção do core ou implantação externa. Sem código novo, não há red de negócio ou repetição das suítes Java; verificar UTF8/links/diff/Gitleaks e SecretScan do head documental.

### 9.124 Preflight assistido de João — 22/10

Objetivo/aceite antes de editar: registrar o preflight realmente informado por João e atualizar guias que ainda descreviam engine indisponível; não confundir acesso ao Docker com execução/entendimento do projeto. Arquivos: docs/DEMO.md, infra/compose/README.md, backlog/task/spec. Documentação, sem comportamento novo ou dependência do aplicativo: inspeção UTF8/links/diff e checks aplicáveis, sem red artificial nem execução local de Docker pelo agente.

Fonte da evidência: comandos executados pelo próprio João e retornos enviados nesta conversa. PowerShell inicial5.1.26100.9711; pwsh não encontrado no PATH e executável ausente da pasta padrão. Pré-requisito concreto do roteiro: PowerShell>=7.3. Instalação manual orientada pelo guia oficial Microsoft (https://learn.microsoft.com/en-us/powershell/scripting/install/installing-powershell-on-windows), pacoteWinGet Microsoft.PowerShell/7.6.7.0, instalador oficial PowerShell-7.6.7-win-x64.msi da releaseGitHub/v7.6.7. O retorno WinGet informou hash verificado e instalação concluída; assinatura/hash não foram revalidados pelo agente. João abriu esse pwsh e confirmou7.6.7. Nenhuma alteração de ExecutionPolicy, instalação automática pelo roteiro ou dependência nova nos aplicativos.

Retornos seguintes: Java21.0.6+8-LTS-188/HotSpot64bit, Composev2.39.4-desktop.1. docker version no contexto desktop-linux falhou por named pipe ausente; screenshot mostrou aplicativo Engine running. docker context ls confirmou desktop-linux ativo, endpoint próprio ausente na tentativa, e default disponível na configuração. Consulta explícita --context default retornou linux. João definiu somente na sessão $env:DOCKER_CONTEXT='default' e repetiu docker version --format '{{.Server.Os}}' com linux. Isso verifica a conexão escolhida naquele momento, sem provar correção do endpoint desktop-linux ou causa interna da diferença. Não alterar contexto permanente nem extrapolar default a outros computadores.

SHA informado por João:373b6a124f25bc582baffc44ae86f7b1dccc7dbb, igual ao checkout limpo observado viaGit pelo agente. Preflight de versões principais/acesso ao engine concluído por seus retornos; não representa auditoria de patches do computador ou teste de compatibilidade completo. Nenhum container CredPay foi iniciado neste preflight, nenhuma .env/credencial/log integral consultada ou publicada, nenhum recurso de outro projeto alterado. Build/Prepare/Activate/Demo/Down, recuperação, explicação pessoal e eventual aceite Kubernetes continuam pendentes. A pergunta inicial sobre POST PENDENTE foi enviada a João para orientar a etapa de entendimento, sem registrar resposta presumida. Disposição histórica permanece separada e pendente.

### 9.125 Primeiro percurso Compose pessoal e disposição histórica — 22/10

Objetivo/aceite antes das alterações: registrar o percurso realmente executado por João e a decisão específica sobre a lacuna histórica, mantendo os aceites independentes e seus limites. Arquivos: demo/quickstart/relatório de validação, resumos públicos, task/backlog/spec e PUBLICATION_REVIEW. Incremento documental, sem código/dependência ou mudança de segurança; verificar UTF8/links/diff/Gitleaks e checks aplicáveis dos caminhos alterados, sem red artificial ou Docker local pelo agente.

Fonte dos resultados: saídas enviadas pelo próprio João, incluindo texto anexado do preparo; nenhum novo acesso ao daemon pelo agente. Package transações20:11:45 e processamento20:13:47 locais de22/10 com BUILD SUCCESS e skipTests explícito. Compose config quiet retornou sucesso. Duas imagens construídas com tagcf103eefef87afacebecfae7cf538ec050f4d093; segunda construção também passou. Não inferir identidade byte a byte das reconstruções ou resultado de scan local. PREPARE nas saídas repetidas: healthUP/UID10001/mounts0/privilegedfalse, fase1 flagsfalse/exchanges produtoras/consumidores0; fase2 quatro filas quorum/políticas/bindings conferidos/consumidores0. ACTIVATE: healthUP e dois consumidores, ack obrigatório, prefetch10/1. DEMO: APROVADA e REJEITADA com replayPOST original estável. DOWN: projeto desligado, volumes preservados.

Primeiro percurso operacional Compose assistido concluído por esses retornos. Explicação inicial foi oferecida durante o ensaio e a ordem didática foi adaptada para aprender com a execução; não houve resposta autônoma aceita sobre o fluxo. Preservar entendimento/apresentação como pendentes, sem inventar competência ou experiência. Não comprova localmente releitura após novo up, recuperação sob falha, métricas, matriz completa de concorrência, Kubernetes ou sandbox. Nenhum recurso de outro projeto, .env, payload, credencial ou dump foi publicado pelo incremento.

João respondeu à proposta de disposição histórica: registrar revisão limitada e preservar explicitamente a lacuna. Registro normativo em16.3/PUBLICATION_REVIEW; não confundir com revisão completa ou aceite dos CVEs. O primeiro percurso local e essa decisão não bastam para declarar v1 concluída. Interesse em frontend Angular foi reiterado por João; briefing e referências permanecem preservados, sem dependências ou aplicação frontend introduzidas neste incremento.

### 9.126 Preparação do runtime frontend solicitado — baseline anterior à instalação

PR182 integrada em a9b02e3156c26fa2483b2e5553aaf35c1488b861 após Compose138/run39874967833, Inventory126/run39874967837 e Scan343/run39874967900 verdes no head624ca8e89f0eda51bb8b040684f29cf566ec1dc5; revisão sem bloqueantes, reviews/threads/solicitações vazios, merge clean e SHA esperado. Novo inventário reportou107pacotes/JAR243/imagem e H0/C0 nos quatro alvos; não alegar novo artefato auditado independentemente além do método já delimitado.

Objetivo deste incremento: preparar o frontend Angular desejado por João, mantendo o recorte de duas telas e a v1 backend com aceites pessoais restantes. Arquivos previstos: docs/frontend/BASELINE.md, briefing/spec/task e scaffolding posterior somente após baseline/testes aplicáveis. Preparação documental ainda sem aplicação frontend ou instalação global pelo agente.

João informou Node22.11.0 e npm10.9.2; Node anterior ao mínimo Angular22. Metadados públicos consultados antes de baixar software: Angular22 exige Node^22.22.3/^24.15.0/>=26; core22.2.3 eCLI22.2.4 publicados no npm. Runtime selecionado Node24.22.1 LTS, atualização de segurança; npm incluído indicado11.19.1, versão efetiva a conferir. SHA oficiais de MSI/ZIP e fontes em docs/frontend/BASELINE.md conciliados entre Node e manifesto Microsoft/WinGet. Runtime previamente fornecido ao agente reportou24.19.0, portanto não confundir com o runtime selecionado nem com o Node do usuário. Nenhum pacote Angular, instalador ou ZIP foi baixado nesta preparação; atualização manual de Node no Windows será orientada ao usuário com versão explícita. Novas bibliotecas, lockfile, build e testes terão baseline própria antes da resolução; não alegar frontend entregue ou v1 encerrada por esse documento. Após instalar manualmente pelo WinGet, João confirmou no PowerShell node --version com v24.22.1 e npm.cmd --version com10.9.2. Ambos atendem aos requisitos registrados; origem do npm encontrado não investigada e nenhuma mudança global adicional necessária nesta etapa. Evidência fornecida pelo usuário.

### 9.127 Primeiro console Angular solicitado — implementação e verificações locais

João solicitou implementar o frontend em22/10, usando o design já preservado. Recorte: frontend/ com rotas /nova e /consultar, duas telas responsivas, sem novo endpoint, autenticação, simulação de resultado ou deploy. Criação BRL fixa; consulta respeita moeda/status retornados. Tokens e composição vêm do Stitch; textos ilustrativos HTTP202/mTLS/SLA/cluster foram excluídos por não representar o contrato real. Aplicativos Java e contratos não foram alterados.

Baseline de dependências e runtime registrada antes dos downloads em docs/frontend/BASELINE.md e dependencies-baseline.json. ZIP portátil Node24.22.1 verificado por tamanho37.748.064/SHA/caminhos/tipos, extração só no workspace. Instalação npm com configs vazias/cache próprio e --ignore-scripts. Primeira auditoria trouxe Vite8.3.0 com HIGH1/LOW1; sem aceite. Override explícito para8.3.5 da mesma linha, metadados consultados antes da atualização, nova auditoria reportou zero vulnerabilidades. Não equivale a ausência universal/futura de vulnerabilidades nem libera a sandbox experimental.

TDD: stubs compiláveis primeiro, red9testes com8falhas esperadas em decimal/HTTP/polling; green9. Red de criação3falhas e consulta4falhas por ausência de formulário/POST/GET/validação, depois implementação. Ajuste do teste de formulário: aguardar registro assíncrono de ngModel antes de digitar; nova intenção preenche outro valor após reset. Revisão apontou422 e moeda não-BRL; dois testes adicionais falharam nos comportamentos esperados antes das correções. Suíte atual19testes verdes, sem skips. Tipos passaram e build produção333,47kB brutos/88,96kB estimados de transferência; sem warnings nesse corte. Novas verificações após revisão/CI devem registrar o resultado final, sem extrapolar o teste HTTP controlado.

Comportamento: lossless-json preserva tokens numéricos na entrada/saída de HttpClient em texto; formatação decimal por caracteres, incluindo expoente. Nenhum arredondamento para duas casas ou cálculo monetário Number. POST preserva chave/payload capturados durante repetição; clique duplo bloqueado e409/400/422 diferenciados. Intenção existe apenas em memória da aplicação; navegação interna preserva, reload perde; limitação explícita no README. Nova intenção exige ação explícita e pode criar outra transação após erro ambíguo. Consulta a cada2s após resposta, máximo30respostas/60s e timeout8s por chamada; estado final/erro/navegação/troca de ID cancelam timers/GET. Limite ou erro mantém estado desconhecido/último PENDENTE e não inventa FALHOU.

Revisão estática independente sem bloqueantes após as correções422/USD; não executou infraestrutura nem substituiu os testes. Na tentativa de npm ci com dev server ativo, Windows recusou unlink de esbuild.exe (EPERM); ao interromper a prévia, npm ci --ignore-scripts repetido passou (280pacotes/audit0), confirmando o arquivo em uso como causa neste ensaio, sem elevar privilégios. Tipos,19testes sem skips, build final334,06kB/89,01kB estimados e audit --audit-level=low passaram novamente após instalação limpa.

Inspeção inicial no navegador real: criação, navegação e validação negativa; mobile com375px úteis sem overflow horizontal. Não foram executados Docker/daemon local pelo agente nem pedidos financeiros contra backend local. Backend ficou parado após Down de João; sucesso/rejeição/replay com navegador e backend ativo permanece aceite separado. CI Frontend Angular1/run39879369889/job120172763670 passou no heade0a21d9ccfc2030c2177179c99b96bb96bf82776: instalação limpa/audit0, tipos,19testes/5arquivos sem skips, build334,06kB/89,01kB e auditoria final0. SecretScan345/run39879369700 também verde. Logs selecionados de resumo conferidos; sem execução Docker/daemon. PR183 reúne a entrega; revisão estática sem bloqueantes e reviews/threads remotos vazios no corte. Gates do SHA final devem ser novamente conferidos antes do merge. Fontes Angular consultadas: https://angular.dev/reference/versions e https://angular.dev/guide/testing. A entrega não encerra aprendizado/diagnóstico/recuperação/Kubernetes pessoais da v1 backend.

### 9.128 Retomada da intenção após reload — implementação e validação local

João pediu continuar backlog e melhorias. Problema concreto da primeira UI: recarregar perde chave/payload de um pedido cujo POST pode ter sido confirmado no servidor. Objetivo: recuperar a mesma intenção nesta sessão da aba sem enviar automaticamente nem inventar estado atual. Arquivos previstos: creation.ts, creation-journal.ts/testes, create-page.html e roteiro/frontend/task/backlog. Sem dependência nova, endpoint, deploy ou alteração no backend.

Decisão: sessionStorage da origem atual, registro versionado contendo chave UUID, decimal exato/moeda BRL e recibo original opcional. Persistir antes de enviar; erro de leitura/escrita ou registro inválido bloqueia novos envios até tratamento explícito. Nova intenção remove somente a chave própria, sem limpar outros dados da origem. Retomada não dispara POST/GET automaticamente; recibo salvo continua resposta anterior do POST e a consulta revela estado atual. Não é backup, armazenamento seguro ou proteção contra JavaScript da própria origem; fechamento/limpeza/restauração/duplicação de aba têm semântica do navegador. Apenas dados fictícios, sem credenciais. Fonte de semântica/exceções: https://developer.mozilla.org/en-US/docs/Web/API/Window/sessionStorage.

Aceite TDD: falha/timeout → reinicialização da aplicação → retry conserva chave e decimal; recibo recebido pode ser reencontrado sem POST; dados ilegíveis/indisponibilidade/quota não criam outro pedido silenciosamente; reset não ocorre em voo e preserva chaves de outros componentes. Verificar suíte afetada, tipos, build/audit e CI antes de integrar. Red inicial9cenários e ampliação para12 falharam antes da implementação, por ausência de retomada/guardas. Green31testes. Revisão acrescentou equivalência exponencial e diferença no último dígito de alta precisão como caracterizações; a frase da UI para registro ilegível teve red próprio antes da correção. Suíte final33testes/6arquivos sem skips, tipos e build337,74kB/89,92kB estimados passaram; audit0 sem nova dependência/lockfile. Revisão estática sem bloqueantes. Registro limitado a65.536caracteres; falha ao salvar recibo mantém confirmação/ID visíveis e falha de remoção mantém identidade. Fontes/limites preservados; CI remoto ainda será conferido antes da integração. Hook de push inicialmente bloqueou duas ocorrências generic-api-key: nomes genéricos das constantes do endereço público de sessionStorage foram interpretados como credencial. Relatório redigido identificou somente esse namespace não secreto nos dois arquivos. Constantes renomeadas semanticamente para journalEntry/JOURNAL_ENTRY no commit local ainda não publicado; nenhuma regra/allowlist do scanner foi alterada. Reexecutar verificação completa antes do envio.

### 9.129 Jornada local real do console e recuperação assistida — 22/10

Fonte mista e explícita: João executou comandos Docker; o agente interagiu com o navegador na aplicação de demonstração. Imagens locais cf103eefef87afacebecfae7cf538ec050f4d093 dos dois serviços listadas por João; diff dessas revisões para o backend atual não mostrou mudança em código/configuração operacional (somente README Compose). A tag anterior identifica o backend realmente executado; não renomear como imagem do novo SHA frontend. Nenhum daemon/socket acessado pelo agente.

Após erro de sintaxe na cópia de variáveis, comandos individuais Environment.SetEnvironmentVariable de contexto default/tag foram executados por João. Prepare retornou UID10001/mounts0/privilegedfalse/healthUP, flagsfalse, quatro filas quorum/políticas/bindings e consumidores0; Activate retornou consumidores2/ACK/prefetch10/1. Esses resultados são declarações do roteiro enviadas pelo usuário, não inspeção independente do host.

No navegador, Angular criou50,001BRL e consultou o mesmo UUID APROVADA. A prévia ainda servia compilação anterior após troca de checkout (logs locais indicavam remoção temporária de fontes); o servidor de desenvolvimento foi reiniciado para carregar a melhoria, sem alteração de dependências. Com a versão atual, criou150,001BRL: recibo PENDENTE, reload com aviso de intenção recuperada/mesmo UUID/botão criar desabilitado, depois GET REJEITADA. Busca por UUID fictício novo retornou mensagem404 e consulta posterior do ID aprovado recuperou o resultado. Não afirma captura de tráfego/contagem de POSTs; ausência de reenvio automático é provada também nos testes, e a comparação de IDs/valores veio do DOM.

Recuperação assistida: João parou somente processamento pelo Compose; navegador criou50,002BRL e observou PENDENTE no mesmo ID. João iniciou o container existente (banco/brokerHealthy e processadorStarted); reconsulta no navegador observou APROVADA, mesmo UUID e valor50,002. Não houve novo pedido para recuperar esse ID nem remoção de volumes. Isso demonstra parada/reinício controlados neste ambiente, sem provar crash abrupto, todas as janelas, contagens de banco/outbox, DLQ ou diagnóstico por métricas.

Capturas derivadas locais ignoradas em .local/frontend/real-query-approved.png, real-query-rejected.png, real-recovery-pending.png e real-recovery-approved.png; sem versionar IDs/payloads/logs brutos. Fonte de sucesso local do frontend é essa interação, distinta do HTTP controlado dos testes e do aceite autônomo de João. João informou ainda não saber explicar esse comportamento e pediu separar a prática para depois. Preservar essa decisão e não insistir em exercícios nesta execução. Explicação, métricas/diagnóstico pessoais e Kubernetes local continuam sem aceite; isso não impede trabalho técnico independente nem autoriza declarar100% ou release final.

### 9.130 Navegador real automatizado contra Compose — preparação e validação estrutural

F02 foi integrada pela PR184/869ed9f421a071e0f0170a6445d0fc51fb19d282 após Frontend5/run39881832286 e Scan349/run39881832140 verdes no SHAfa175c41864d32b7ee1470bb79eff3617870fc80, revisão sem bloqueantes, reviews/threads/solicitações vazios e merge clean/SHA esperado. Preserva o ensaio assistido em9.129 e a decisão de adiar prática.

F03 caracteriza a jornada já implementada, sem novo comportamento de produção ou red artificial: três cenários ×desktop/mobile, apps/bancos/broker reais após Smoke do Compose CI. Espera201/Location/decimal, recibo após reload com só um POST observado, APROVADA/REJEITADA, validação sem HTTP e404. Reutiliza projeto descartável/cleanup existente e runtimeNode24.22.1 verificado; runner fixadoUbuntu24.04, checkout sem credencial persistida, frontendloopback4300/proxy8080, workers1/retries0/deadlines. Nenhum comando Docker executado pelo agente no computador.

Baseline antes da resolução: Playwright1.64.1/Apache-2.0 e tipos Node24.19.2/MIT em docs/frontend/BASELINE.md/dependencies-baseline.json; npm scripts off/cache e configs próprios, audit0/286pacotes. Manifesto npm conferiu Chromium/Headless156.0.8078.4/rev1248; download só no CI temporário, sem apt ou navegador local. SRI valida pacotes npm, não é checksum independente do navegador; runner/distribuição integram a base de confiança, sem alegação AI-Jail/egress. Guard exige ambiente CI/projeto (não é isolamento); reporter só títulos estáticos/contagens, sem erros brutos/traces/vídeos/screenshots, e exige6pass/0skip/0erro.

Primeiras checagens estruturais: tipos Node ausentes foram adicionados após baseline; descoberta --list inicialmente foi rejeitada pela contagem do reporter e passou ao usar reporter de listagem somente nessa operação, sem executar navegador. Tipos e descoberta6cenários passaram;33testes Angular/6arquivos, tipos app e build337,74kB/89,92kB estimados passaram com as novas devDependencies. Revisão estática sem bloqueantes. Execução real dos seis cenários e bibliotecas nativas do runner dependem do CI; não atribuir aceite antes do resultado. Mobile Chromium não prova Safari/WebKit.

Primeiro CI da PR185/bc47c7e: Frontend7/Scan351 passaram, Compose140/run39882860314/job120184094601 passou Smoke mas browser0executados/runnererror1 por timeout de60s na inicialização do webServer. Experimento mínimo local iniciou somente ngserve4300 com CI=true (sem Docker/navegador Playwright): build desenvolvimento1,89MB rejeitado pelo orçamento800kB de produção que estava em options comuns; caching/prebundling de dev não é usado em CI. Correção operacional: mover os mesmos budgets600/800kB para configuração production e tornar production o default do build; development continua sem otimização. Repetição CI=true abriu4300 e sonda no navegador renderizou a tela, depois sonda/servidor foram encerrados. Não ampliar orçamento de produção ou reduzir cenários. Nova execução remota ainda necessária.

Fechamento F03: no SHA628ca65d68bd480cf6f65505464e789e9a0a7258, Compose141/run39883779001/job120187070892 passou Smoke, persistência down/up e seis cenários browser (6passed/0failed/0skipped/0errors), incluindo desktop/mobile, e cleanup. Frontend8/run39883779146 e Scan352/run39883778963 também verdes; revisão sem bloqueantes, reviews/threads/solicitações vazios e merge clean com SHA esperado. PR185 integrada em1c0d7dc8e69dc7a4a73841b233259eef88a38218. A falha anterior e seu diagnóstico permanecem registrados; não reduzir critérios nem atribuir prática autônoma a João.

### 9.131 Contraste dos textos auxiliares — F04

Objetivo: corrigir quatro pares abaixo do mínimo4,5:1 para texto normal, sem mudar layout/fluxo/dependências. Arquivo de apresentação: frontend/src/styles.css; task/backlog registram o estado. Risco: alegar acessibilidade completa com medição parcial. Referência: https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html.

Antes da edição, teste ad hoc de contraste no navegador com cores computadas dos elementos e fundos conferidos, luminância sRGB linearizada e pesos0,2126/0,7152/0,0722 reprovou: heading-meta #697882 sobre #f8f9ff=4,33; tile-label #637b82 sobre #eff3ff=4,04; empty-state .eyebrow #6c7e86 sobre branco=4,22; query-input::placeholder padrão Chromium #757575 sobre #f5f7ff=4,30. Valores exibidos truncados em duas casas; decisão usa razão sem arredondar. Primeira tentativa do verificador não executou por parseInt indisponível no ambiente DOM restrito; corrigido cálculo para canais numéricos antes de medir, sem mudar a aplicação para obter o red.

Implementação mínima reutiliza --muted #59676a e explicita opacity1 no placeholder. A mesma medição passou:5,59/5,29/5,87/5,49 respectivamente. Mobile390 configurado/375px úteis e desktop1280/1265px úteis, scrollWidth=clientWidth nos dois recortes; viewport restaurado. Capturas ignoradas em .local/frontend/contrast-mobile.png e contrast-desktop.png. Build produção337,81kB/89,93kB estimados, tipos e33testes/6arquivos passaram; limites600/800kB preservados. Revisão independente sem bloqueantes confirmou cascade e recálculo dos quatro pares; git diff --check passou. Gates finais ainda pendentes. Verificação pontual não equivale a auditoria completa WCAG, contraste de todos os estados ou WebKit.

F04 integrada pela PR186 em bf51413ccc591658ced27a27d12ad6759879bc6f após Compose/run39884839678/job120190475057 (browser6pass/0fail/0skip/0error), Frontend/run39884839665 e Scan/run39884839634 verdes no SHA71a4772014e1613e704e20757144ed5e18984d56. Reviews/threads/solicitações vazios, merge clean e SHA esperado conferidos. Revisão independente sem bloqueantes; não houve alteração de comportamento financeiro.

### 9.132 Identidade da consulta no backend e console — M01, 24/10

Problemas concretos: a conversão padrão Spring do PathVariable UUID aceita o alias1-1-1-1-1 como00000001-0001-0001-0001-000000000001; o cliente valida o formato da resposta, mas exibia outro UUID válido sem conferir igualdade com o solicitado. Objetivo/aceite: rejeitar representação abreviada com400 ProblemDetail antes de BuscarTransacao e rejeitar resposta de outra identidade antes de next/acompanhamento. Preservar UUID completo com maiúsculas e todo contrato financeiro. Arquivos: controller/handler/exceção/testes MVC+HTTP, transactions-api.ts/spec.ts e documentos de acompanhamento. Risco de compatibilidade: clientes que enviavam aliases ou espaços passam a receber400; console e exemplos já usam UUID completo. Não é autorização, autenticação ou correção de acesso entre usuários.

Red backend: primeira fixture sem stub causou NPE e não conta como red válido; corrigido o stub do UUID normalizado, TransacaoControllerTest executou8 com1falha/0erros: esperado400, observado200. Log ignorado query-identity-red-corrected.log. Red frontend:8testes/1falha, get(A) emitiu B em respostaAPROVADA, em vez de erro. Antes da implementação dos dois lados, causas confirmadas. Fonte específica do conversor: https://raw.githubusercontent.com/spring-projects/spring-framework/v7.0.9/spring-core/src/main/java/org/springframework/core/convert/support/StringToUUIDConverter.java.

Implementação mínima: parâmetro textual no GET, UUID.fromString e roundtrip equalsIgnoreCase antes do serviço; exceção própria mapeada ao mesmo400 ProblemDetail evita cair no422 genérico do domínio. Frontend compara ID recebido/solicitado sem distinguir case após decode, antes de emitir; divergência interrompe a cadeia sem inventar estado financeiro. Sem dependência/migration/abstração compartilhada nova. Green local:9MVC,35testes Angular/6arquivos, sem falhas/erros/skips; casos adicionais caracterizam uppercase. TransacaoHttpTest passa a cobrir alias no cenário real existente, cuja execução depende do CI. Revisão independente sem bloqueantes; package com skipTests compilou todos os testes e empacotou o JAR, sem alegar suíte de integração local. Tipos e build Angular337,93kB/89,93kB estimados passaram. Gates finais pendentes. Não foi acessado Docker/daemon/socket local pelo agente; aplicativos locais ainda usam a imagem anterior informada por João.

Fechamento M01: oito checks verdes no SHA3406d2d315901634d8484f4990d2509a80e1ec9a: Transações40109186031 (525testes/0falhas/0erros/0skips), Flow40109185974 (12), Compose40109186077 (browser6pass/0fail/0skip/0error e persistência), Images40109185957, Kubernetes40109185990, Frontend40109186004, Inventory40109185999 e Scan40109185953. Revisões independentes sem bloqueantes, reviews/threads/solicitações remotos vazios, merge clean com SHA esperado; PR187 integrada em6f77f8e16c46c6bd31ab13ec7a38ae1e6da690aa. UTF-8 dos10arquivos e diff/hook passaram. Serviço Processamento não mudou; não atribuir execução de sua suíte completa ao workflow de Transações.

Artefato12566116281/Inventory40109185999:11.199bytes/SHA256ba3186b64789d4b89af11969cc6c5b623da833604b7fcfd909212a84181be870. Seis arquivos selecionados/nomes únicos/tipos/limites de expansão/UTF-8, checkoutda1692abc555a80565cdf62a2760639de9b27ba2 e paisbf51413/3406d2d viaAPI, manifestos linux/amd64 e hashesJAR conferidos; Gitleaks0 no recorte. Revisão independente confirmou cobertura/identidade/contagens e comparação com artefato12461853306. Pacotes idênticos nos quatro alvos:107/JAR243/imagem, HIGH0CRITICAL0UNKNOWN0;3MEDIUM/JAR33MEDIUM22LOW/imagem. NovoMEDIUM88648/GnuTLS semFixed e85091/zlib comFixed2.3/Statusfixed masInstalled2.2 nas duas imagens. Fontes oficiais e limites registrados na triagem/validação, sem aceite de risco ou inferência de ausência de exposição. Não rehash dos bytes originais de JAR/imagem; CI não é prova de atualização do Docker local de João.

### 9.133 Preparação dos aceites locais e identificação do candidato — 24/10

João pediu conferir/registrar candidato, demonstrar métricas e validar Kubernetes local autorizado. SHA463f9bc94fea86e1f1e09d87e23e69e47aecff2e identificado em docs/V1_CANDIDATE.md; delta desde3406d2d contém somente cinco documentos. Árvores versionadas dos três módulos e checks aplicáveis ao candidato (Inventory40110119178/Scan40110119100 verdes) conferidos; não são novos bytes de JAR/imagem ou execução das oito suítes no SHA documental.

Sonda HTTP loopback com timeout3s por chamada não obteve resposta em health/metrics nas portas8080/8081. Não inferir causa. Preflight Docker foi solicitado para execução de João; agente não acessou daemon/socket/.env. João informou não saber/ainda não ter configurado Kubernetes. Proposta concreta em docs/KUBERNETES_LOCAL_PROPOSAL.md identifica baseline Windows, privilégios/mounts, limites, necessidade de adaptar guards/caminhos e cleanup próprio, sem executar/installar/excluir recursos. Checksums metadata/texto oficiais kind/kubectl conferidos antes de qualquer download executável. Aprovação local ainda não foi dada; permanece a restrição CI de AGENTS§5. Prática explicativa segue adiada, métricas locais e Kubernetes não recebem aceite por esta preparação.

### 9.134 Autorização local recebida e preflight Docker indisponível — 24/10

João respondeu explicitamente “Autorizar somente essa exceção local delimitada” à propostaKUBERNETES_LOCAL_PROPOSAL na revisãof412652. Autorização registrada em AGENTS§5 e status de proposta/candidato/task/backlog atualizado; não solicitar novamente o mesmo escopo. Não autoriza acesso Docker pelo agente ou ampliação de mounts/privilégios/destinos. Implementação do perfil Windows e execução/aceite local continuam pendentes.

Preflight executado por João: docker --context default version --format retornou erro citando pipe docker_engine inexistente. O texto genérico menciona elevação, mas não prova necessidade de administrador nem causa do daemon indisponível. Experimento mínimo solicitado: abrir Docker Desktop/aguardar Engine running e consultar desktop-linux explicitamente. Não mudar permanentemente contexto, permissões, instalação, dados ou configuração para contornar a falha; agente não acessou daemon/socket.

Preparação autorizada das ferramentas: WindowsX64 conferido, kind.exe/kubectl.exe baixados das URLs oficiais da baseline para .local/k8s-tools, primeiro em arquivos temporários próprios e promovidos somente após SHA256 igual ao esperado. Arquivo preexistente divergente seria preservado e recusado; nenhum binário foi executado ou instalação/PATH global alterado. Segunda leitura Get-FileHash confirmou ambos. Baseline registrada antes do download em9.133/proposta; revisão documental independente sem bloqueantes, diff/UTF-8 e hook a conferir antes de publicar. Configuração/documentação operacional, sem red artificial de domínio.

### 9.135 Contadores reais no Compose local e preflight Kubernetes — 24/10

Fonte: respostas de João na conversa; comandos Docker executados por ele. Desktop-linux retornou linux e foi selecionado somente no processo, via Environment.SetEnvironmentVariable. Tagf412652af18674c781f867d01240cf6012a35e4b corresponde aos JARs do manifesto .local/evidence/local-acceptance-prepared.json; antes de orientar o build, hashes dos dois JARs e ausência de delta em serviços/Compose/imagens/Rabbit desde essa revisão foram conferidos. João informou build das duas imagens com essa tag. Não houve renomeação das imagens cf103ee ou inspeção do daemon pelo agente.

Primeiro Prepare recusou PowerShell5.1 por requires7.3, antes da execução do roteiro. João abriu o PowerShell7 instalado como filho da mesma sessão, preservando pasta/contexto/tag. Prepare -Diagnostics passou nas duas fases: appsUID10001/mounts0/privilegedfalse/healthUP, metricsHTTP200, flags false/exchanges produtoras/consumidores0 e quatro filas quorum/políticas/bindings. Activate -Diagnostics passou health/metrics e consumidores2/ACK/prefetch10/1. Demo -Diagnostics passou APROVADA/REJEITADA/replay POST original estável e confirmed delta transacoes=2,processamento=2.

Isso comprova acesso às métricas e incremento de tentativas confirmed durante a demo nos processos ativos; não é contagem de transações únicas nem prova isolada de consumo/commit. GET/replay são verificações separadas do roteiro. Não cobre returned/nacked/error locais, diagnóstico causal de indisponibilidade, crash abrupto, inventário dos bytes locais ou entendimento autônomo. Sem remoção/recriação de volumes, acesso a .env/daemon pelo agente ou Down após a medição; solicitado manter ambiente ligado. A demo grava dados fictícios no ambiente existente.

Preflight Kubernetes informado por João: endpointnpipe:////./pipe/dockerDesktopLinuxEngine; driveroverlayfs,cpus12,memoryBytes12431081472,archx86_64. Apenas consultas de conexão/recursos, sem cluster/configuração global criados. Perfil Windows, versões cliente e validação de cluster continuam próximos passos, sob a exceção já autorizada. task/candidato/backlog atualizados sem declarar v1 final.

### 9.136 Perfil Kubernetes Local Windows — implementação sob exceção autorizada

Objetivo/aceite: permitir Create/Validate/Remove somente do cluster local próprio, com transporte/configuração isolados e recusas antes de mutações; manter CI como padrão e preservar suas provas. Arquivos: novos local.ps1/actions/runtime/safety e dois controles em infra/k8s, adaptação dos três verificadores, workflow e roteiro/estado. Riscos: operar em outro daemon, adotar criação parcial, credenciais/proxies herdados, caminho Windows interpretado remotamente ou atribuir execução real a fixtures. Sem dependência nova, instalação global ou mudança no código/imagens dos aplicativos. Perfis locais não são contenção do agente/host.

TDD observado:29/33 recusas ausentes na primeira base; owner/processo12/46 vermelhos; após revisão do formato real Docker containerID e ambiente do filho,3/46 vermelhos antes de corrigir ID para64hex sem prefixo e incluir ProgramFiles explicitamente. Ambiente contaminado10/57 vermelhos, configDocker auths/proxies/credsStore3/64 vermelhos. Orquestração real com transporte fictício detectou ação desconhecida caindo em Remove; red observado antes da allowlist de ações. Green final:64controles offline e9cenários de ciclo. Correções de fixture (sombreamento de nome em Check e nestedHashtable versus JSON real) não contam como red de produto. Filhos PowerShell fictícios comprovam argumentos literais com espaços/JSON/--, ambiente de entrada, exit7 sanitizado e timeout; nenhum Docker/launcher/verificador real executado pelo agente.

Launcher usa executáveis absolutos pinados, endpoint npipeDesktopLinuxEngine, ambiente de filhos por allowlist e configDocker{} própria sem auth/helper/proxy; não altera a sessão global do usuário. Fonte dos JARs conferida pelo manifesto preparado, imagens já construídas identificadas por ID e apps carregados no node precisam corresponder ao host. NodeID/daemonID, labels/imagem/privilégios/mounts/tmpfs/dispositivos/portas e kubeconfig loopback próprio são conferidos antes de registrarOwned e novamente em cada fase/cleanup. Creating não permite adoção/remoção por nome; falha após propriedade comprovada conservaOwned. Remove somente após conferir identidade e conjunto único de nodes; preserva arquivos da sessão e volumes Compose. Isso é guard contra erro acidental, não propriedade criptográfica/race-proof contra host comprometido. O piso2CPU/4GiB é preflight conservador, sem benchmark de capacidade.

Revisão independente identificou e corrigiu três bloqueantes: ID de container confundido com ID de imagem, ProgramFiles ausente no filho e cache Local com ambiente herdado. Entradas Local agora recusam ambiente divergente antes de dispatch e o cache usa o mesmo runtime isolado. CI exigeGHA/nomeCI, Local é explícito e não aceita nomeCI. kubectl absoluto e cp relativo com diretório fixo resolvem os caminhos Windows. CI passa a executar controles em Windows/Linux antes do cluster CI existente; resultados remotos e experimento local ainda necessários. Roteiro LOCAL.md não é prova de cluster criado. Clientes executados por João: kindv0.33.0/go1.26.7/windows-amd64 e kubectlv1.36.4/Kustomizev5.8.1. Prática e diagnóstico causal de métricas continuam pendentes, sem promoção final da v1.

Fechamento técnico do perfil Local: Kubernetes40123736365 passou os dois jobs de controles (Windows120960614870/Linux120960615012:64+9cada) e o job real120960687709, preservando imagem fonte/alias/runtime, cinco serviçosReady,UID/mounts/probes, três PVCs/recriação e APROVADA/REJEITADA/replay/parada/recuperação/filas drenadas. Cleanup passou. SecretScan40123736348 verde no mesmo SHA0b91d3453a7504c9cf7d7eeccf4357655c0928c1. Reviews/threads/solicitações vazios e mergeclean/SHAesperado; PR192 integrada em0286262603fcba2994540d797a45559e31aac07d. GitHub aceitou o workflow e executou os jobs; a checagem auxiliar YAML local não estava disponível (PyYAML ausente), sem instalar dependência. UTF-8 dos17arquivos, parserPS/diff/hook passaram. Aplicativos/frontend sem delta desde o candidato463f9 no recorte conferido. Create foi solicitado para execução de João; respostas subsequentes mostraram somente versões/preflight, sem conclusão de criação. Não atribuir aceite local a esse CI.

### 9.136.1 Divergência SecurityOpt no Docker Desktop — 24/10

João executou Create com tag f412652 e recebeu fase=node-policy. Consulta assistida somente leitura isolou a recusa Security options; projeção apenas de SecurityOpt retornou seccomp=unconfined,apparmor=unconfined,label=disable. Causa: o guard aceitava somente duas opções e recusava a normalização SELinux de containers privilegiados do Docker. Fontes: [kind0.33.0](https://github.com/kubernetes-sigs/kind/blob/v0.33.0/pkg/cluster/internal/providers/docker/provision.go) define privileged/seccomp/apparmor; [Moby28.4.0](https://github.com/moby/moby/blob/v28.4.0/daemon/create.go), generateSecurityOpt, acrescenta DisableSecOpt ao normalizar privileged. Não foi identificada a versão exata do daemon local por essa consulta; não atribuir a ele essa versão de referência.

Correção restrita: aceitar somente as duas listas completas exatas, com ou sem label=disable, preservando todas as outras conferências. Red:1/70, somente fixture Desktop com terceira opção. Revisão independente detectou colisão na comparação por concatenação: dois casos com vírgulas dentro de um elemento passaram indevidamente (red2/72). A comparação agora confere tamanho e cada elemento ordenado. Green:72 controles offline e9 cenários de ciclo, sem acesso Docker pelo agente. Casos negativos incluem label diferente, duplicação, falta de seccomp/apparmor, opção desconhecida e colisão de concatenação. Sessão real segue Creating, sem adoção, alteração de marcador ou remoção; reconferência completa e recuperação ainda pendentes. A correção não altera configuração ou privilégios dos Pods, não prova execução local completa nem encerra a v1.

### 9.136.2 Retomada explícita da sessão local pós-node-policy

João confirmou Política do node conferida após PR194/2fd3d58, depois Daemon e kubeconfig conferidos; sessão preservada. A correção de SecurityOpt teve Windows/Linux72+9, clusterCI40133435967 e SecretScan40133436055 verdes no SHA234c26c. A leitura não promoveu Creating nem comprovou carregamento/fluxo local.

Objetivo: continuar a mesma sessão após falha acompanhada de node-policy, sem adotar/remover por nome. Arquivos: local.ps1/actions, controle de ciclo, LOCAL.md/task/spec. Resume explícito exige ExpectedNodeId64hex, sessão/marker originais Creating, daemon/nome/tag/kubeconfig correspondentes, nodeId original vazio, duas imagens originais, node único/política completa e API readyz via TLS do kubeconfig próprio. Fontes/aliases existentes e appIds são reconferidos antes de gravar Owned; sem pull/retag/create/delete. Só então carrega quatro imagens e compara apps no runtime, por helper compartilhado com Create. Validate/Remove continuam recusando Creating.

Red observado: cenário positivo Resume recusado pela allowlist anterior, após nove cenários existentes verdes. Green inicial19cenários de ciclo; recusas antes da promoção preservam Creating e nenhuma carga/create/delete. Não executados Docker/launcher/API pelo agente. O marker legado não registra exit/fase do kind; prontidão/TLS atuais não provam sucesso histórico do comando. Limites de confiança do host/daemon/arquivos e corridas preservados. Sem dependência nova ou ampliação da exceção; revisão/CI e Resume/Validate/Remove reais ainda necessários.

### 9.136.3 Importação OCI parcial no Docker Desktop

PR195/0a90a31 integrou Resume após Kubernetes40134617045 (Windows/Linux72+19 e cluster real) e Scan40134617033 verdes no SHA03f3106, revisão sem bloqueantes, reviews/threads/solicitações vazios e merge esperado. João executou com ID explícito; houve exit1 após promoção Owned, sem conclusão da carga. Consulta CRI sem tags CredPay: primeiro filtro limitado foi corrigido para incluir docker.io/library, e a segunda consulta também não trouxe resultado. Não inferir sucesso a partir de Owned.

Diagnósticos operacionais ignorados no workspace, revisados/parser conferido e executados por João: exportação Docker das quatro imagens passou; kind load devolveu exit1/fase=node-import/categoria=content-missing. Somente stderr em memória, saída categorizada, sem logs brutos publicados. O agente leu apenas o TAR exportado (sem Docker):468768256bytes,4descritores raiz,51blobs visitados;24referências ausentes em unknown/unknown13,arm3,arm642,3862,ppc64le2,riscv641,s390x1; nenhuma ausente classificada linux/amd64. Manifesto Docker convencional4entradas,zero arquivos de config/layers ausentes. Inspeção sem extração, configuração de imagem, env ou comandos publicados. Causa suportada: índice OCI parcial rejeitado pela importação all-platforms do [kind0.33](https://github.com/kubernetes-sigs/kind/blob/v0.33.0/pkg/cluster/nodeutils/util.go).

Correção: helper Local exporta as mesmas quatro referências usando [docker save --platform=linux/amd64](https://docs.docker.com/reference/cli/docker/image/save/) (API1.48+), TAR GUID próprio ignorado, reconfere Live/fontes, importa image-archive e compara quatro IDs. Sem pull/retag/rebuild/mudança de baseline ou fallback que amplie plataformas. LoadImages explícito exige Owned e não alcança criação/remoção/validação. Create/Resume usam o mesmo helper; perfil CI permanece separado. Red: cenário Resume esperava save antes de load, ausente no fluxo anterior; green72controles e25cenários, incluindo índice parcial, exportação falha sem importação, Creating/Validated/node substituído recusados e divergência do ID Rabbit no runtime.

João executou o diagnóstico export -Amd64 e confirmou sucesso das quatro imagens, cluster inalterado. Inspeção offline do novo TAR:468739072bytes,4descritores raiz,41blobs visitados,zero referências ausentes e4entradas Docker com zero arquivos ausentes. Isso demonstra que a seleção de plataforma eliminou a lacuna do arquivo; não prova importação ou execução dos apps no node. Revisão final sem bloqueantes; ainda depende de CI e execução LoadImages/Validate/Remove pelo usuário, sem declaração de remediação local concluída ou v1 pronta.

### 9.136.4 Identidade OCI selecionada versus config CRI

PR196/b269fe3 integrada após Kubernetes40136648031 (Windows/Linux72+25 e cluster) e Scan40136648029 verdes no SHA102c463. João executou LoadImages: exportação/importação passaram, mas runtime-ids recusou. Diagnóstico somente leitura trouxe IDs de origem diferentes dos quatro IDs CRI. A inspeção offline do TAR original verificou SHA256 dos índices de origem e manifestos amd64; os manifests/configs/layers do TAR filtrado permaneceram correspondentes. Em cada imagem, o configDigest é exatamente o CRI.id informado por João. O bug era comparar digest de índice Docker Desktop com digest de config CRI, tipos distintos.

Decisão: preservar GetImageSet (apps presos aos IDs originais e infra source/alias pinados). Selecionar plataforma via [Docker inspect --platform](https://docs.docker.com/reference/cli/docker/image/inspect/) (API1.49+, sem fallback), verificar no TAR o manifesto selecionado e config pelos SHA256 e comparar configDigest ao CRI. No armazenamento legado em que selectedID já é configDigest, verificar o hash da config igualmente. Sem aceitar IDs alternativos ou trocar referências. Fontes: [Moby28.4.0 image inspect](https://github.com/moby/moby/blob/v28.4.0/daemon/containerd/image_inspect.go) distingue alvo/manifesto selecionado; [containerd2.2 image store](https://github.com/containerd/containerd/blob/v2.2.0/internal/cri/store/image/image.go) usa digest da config no ID; [OCI1.1.1](https://github.com/opencontainers/image-spec/blob/v1.1.1/manifest.md) separa índice, manifesto e config. Versões de referência, sem atribuí-las ao daemon local não inventariado.

Arquivos: novo leitor/controle/fixture TAR, ações locais, cache Local e workflow; sem dependência instalada ou mudança de baseline das imagens. Leitor .NET incluído no PowerShell7.3+: sem extração, caminhos confinados, arquivo≤8GiB, até4096entradas, metadata≤1MiB antes de alocar e UTF8 estrito. Para os metadados requisitados, recusa links, entradas TAR ou chaves JSON duplicadas, tags ambíguas, hash/plataforma/lista de camadas divergentes. Não calcula hash de todas as camadas nem valida integralmente cada entrada do TAR; a importação permanece a cargo do runtime de confiança. Registro image-proof próprio só após quatro IDs válidos, escrito atomicamente; cache Local relê e reprova hashes/fontes/plataforma/CRI atuais. Remove não depende de arquivo/prova de imagem; CI conserva o percurso existente.

TDD: stub de identidade falhou2/15 (cadeia manifesto/config e igualdade legada); fixture de ciclo passou a usar índices/manifestos/configs reais diferentes e reproduziu falha de runtime-ids antes de corrigir. Tag duplicada no mesmo RepoTags revelou1/16, corrigido por contagem de ocorrências. Green16controles TAR e31cenários de ciclo, incluindo prova ausente/adulterada/TAR corrompido/ID índice no CRI e cleanup próprio preservado. Helper novo executado pelo agente somente sobre o TAR real exportado: quatro hashes manifesto/config correspondem aos IDs CRI enviados por João. Nenhum Docker/API local acessado pelo agente. Segurança, revisão e CI ainda serão reconferidos; execução Local de LoadImages/Validate/Remove pendente, sem encerramento da v1.

### 9.136.5 Chamada nativa Windows no ambiente mínimo

PR197/50a50a4 integrou a cadeia de imagem após Kubernetes40138878433 (Windows/Linux16TAR+31ciclos+72segurança e cluster) e Scan40138878476 verdes no SHA0d968de, revisão sem bloqueantes e merge esperado. João executou LoadImages e confirmou quatro imagens carregadas/IDs conferidos. Validate também passou o cache Local, mas startup saiu1. Consultas de estado não mostraram pods/PVCs/deployments. Wrapper sanitizado localizou a recusa de contexto no startup; comparação somente leitura mostrou via ProcessStartInfo contexto igualTrue, via PowerShell nativo exit vazio/zero saídas. Não houve aceite de startup/fluxo local.

Causa sustentada: ambiente mínimo apagava PATHEXT; o [PowerShell no Windows usa essa lista para reconhecer executáveis](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.core/about/about_command_precedence?view=powershell-7.6). Sem .EXE, a chamada nativa não retornou no canal/código esperados; isso não demonstrava contexto divergente. Controle com filho PowerShell fictício, sem Docker/rede/perfil de usuário, reproduziu a ausência da extensão. Antes de invocar o executável, o teste recusa ambiente incompleto para evitar encaminhamento como documento/janela separada.

Correção em local-safety/runtime: PATHEXT de entrada .EXE no Windows, HOME/USERPROFILE dos filhos apenas no temp próprio, guards para esses valores; entrada Local normaliza a transformação observada do PowerShell .EXE;.CPL para .EXE somente após validar todo o ambiente. Não herda extensões/credenciais/proxies reais nem altera variáveis permanentes do usuário. Red7/78; duas recusas intermediárias revelaram a adição .CPL pelo PowerShell, tratada explicitamente. Green Windows78controles, incluindo subprocesso PowerShell que captura native-output e exit7 de outro executável inofensivo; ciclos31 e arquivo16 continuam verdes. Linux é verificado separadamente no CI; não presumir contagem idêntica dos guards condicionais Windows.

Cache de descoberta .kube/cache apareceu no workspace após as chamadas anteriores. Só foram listados nomes de diretório (cache), sem ler kubeconfig padrão/conteúdo; cache preservado, regra gitignore restrita a /.kube/cache/. Novos filhos mantêm esse cache em seu home próprio. Sem instalação ou acesso Docker pelo agente; contexto/Validate/Remove reais após a correção, revisão e CI ainda necessários. Não declarar v1 concluída.

Confirmação em25/10: PR198/db363eb integrada com revisão sem bloqueantes e checks do SHA c63e1bac24c69a85bf7282469f7c0d2fca29dc76 verdes (Kubernetes40141130508, incluindo Windows/Linux e cluster CI; Scan40141130453). Consulta nova executada por João confirmou via process igual=True e via native exit=0, partes=1, igual=True, igual-apos-trim=True, categoria=command-ok. Isso comprova a chamada/contexto local, sem substituir startup/fluxo/cleanup. Agente repetiu somente controles offline: segurança78, ciclo31 e TAR16 passaram; sonda fictícia adicional combinou inicialização do ambiente com chamada ao Node já disponível, capturando saída literal e exit7, sem Docker/rede. Próxima ação solicitada a João: Validate, depois conferir resultado antes de Remove. Nenhum aceite presumido de Kubernetes completo, diagnóstico causal ou prática pessoal.

### 9.136.6 Validação Kubernetes local assistida — 25/10

Fonte: resumo completo de `./infra/k8s/local.ps1 -Action Validate` executado por João, com retorno ao prompt, após contexto corrigido e carga das imagens f412652. Código operacional incorporado até PR198/db363eb; PR199/83eaa15 acrescentou somente registro documental. Não atribuir o launcher posterior ao SHA antigo das imagens nem inventariar novamente seus bytes por esta execução. O agente não acessou Docker/API local.

Resultados: quatro imagens conferidas por origem/plataforma/hash de config e IDs CRI; cinco serviços Ready, apps UID10001/mounts0/probesUP e três PVCsBound com consumo inicialmente desligado. Recriação dos três Pods de infraestrutura preservou PVCs/PVs/migrations; exchanges produtoras reapareceram após nova UID Rabbit com apps ausentes, sem redeclaração pelos apps. Antes de ativar consumo, quatro filas quorum/políticas/bindings conferidos; depois dois consumidores, ACK obrigatório e prefetch10/1. GET APROVADA/REJEITADA preservou causa de criação/decisão/histórico e replay. Sem processador: PENDENTE, criação ready1/unacked0 e nenhuma decisão/histórico; após retomada, a mesma operação concluiu APROVADA com causa preservada e filas drenadas.

Resumo final confirmou validação concluída e cluster mantido até Remove explícito. Isso comprova execução operacional assistida local no recorte autorizado, distinta da prova CI e do aprendizado autônomo. João executou Remove em seguida e recebeu: somente o cluster próprio removido; Compose e seus volumes preservados. Isso encerra o percurso Kubernetes local assistido no recorte, sem exclusão de arquivos de evidência. Diagnóstico causal por métricas e prática pessoal continuam separados. Não comprova HA, pagamentos reais, segurança universal, sandbox ou implantação externa; não declara release final.

### 9.137 Planejamento da demonstração pública solicitado por João

João pediu manter o foco nos aceites em andamento e depois avaliar frontend/backend acessíveis para demonstração/recrutamento, preferindo gratuidade. Pesquisa de fontes primárias de24/10 em docs/PUBLIC_DEMO_PLAN.md separa frontend estático, backend/worker contínuo, dados e limites. Recomendação inicial NetlifyFree para Angular; VercelHobby/Cloudflare alternativas. Backend VMAlwaysFree é candidato condicional: OracleA1atual2OCPU/12GBARM exige baseline/testesARM64 e tem restrições de capacidade/ociosidade. RenderFree dorme e compartilha750horas; isso não prova funcionamento contínuo de consumidoresAMQP. Neon/cotasCloudAMQP são opções ainda sem prova da topologia/contratos CredPay. Não afirmar ausência de Java na Vercel, que documenta containersbeta.

Nenhuma conta/serviço/custo/credencial/deploy foi criado ou publicado. Planejamento inclui prova no destino, HTTPS/limites/dados fictícios/rollback e autorização específica antes da implantação; não confunde a exceção Kubernetes local com exposição externa nem aceita CVEs para caber em cota gratuita. Prática e aceites locais permanecem separados. Registro não declara v1pronta nem disponibilidade24/7gratuita.

### 9.138 Diagnóstico causal descartável no Compose

João pediu implementar diagnóstico causal por métricas e segurança/qualidade em25/10. Decisão: reutilizar as imagens/contadores/contratos existentes num projeto Compose exclusivo com `.env.example`, sem alterar o broker credpay-demo. Launcher Run/Remove separados; perfis/inputs congelados, nonce/daemon/inventário, HTTP via curl/exec no loopback do próprio app, nenhuma porta publicada no host, rede internal e filhos com env/config/home próprios. Windows usa Compose Desktop pelo caminho absoluto, sem descoberta de plugin pessoal; nenhum Docker/API local acessado pelo agente. Sem dependência/imagem nova, sem alegação de sandbox/allowlist completa ou aceite de findings. Detalhes e comandos em infra/compose/DIAGNOSTICS.md.

TDD observado: fluxo sem implementação falhou5/5 por ausência da sequência causal/restauração; guard de destino permissivo falhou4/10. Green inicial10 e depois16 cenários inclui queda de contador, evidência pendente divergente e projeção de restauração por formato seguro. Guards de inventário permissivos falharam30/33 e passaram33 após restringir propriedade/mounts/privilégios/loopback/rede/volumes. Controle do Smoke existente reproduziu stop após recusar projeto preexistente; corrigido por ownership antes de habilitar o tratamento que para apps. Revisão apontou down usando modelo mutável: teste alterando Compose após Run reproduziu remoção indevida na fixture, corrigida por hash dos três inputs e overlay antes de mutações/cleanup. Ciclo11 passou sobre arquivos/projeções reais com transporte fictício, incluindo criação parcial/recurso substituído/anexo externo/daemon diferente e cleanup exato. Filho PowerShell real inofensivo verificou ambiente mínimo, literal de argumento e seis planos inválidos. ISO CreatedAt é preservado como string prefixada para não mudar de tipo ao reler JSON no PowerShell7.6. Revisão P2 revelou que o pai ocultava o estado de restauração ao sanitizar erro do filho; red no teste atravessando o launcher e green ao projetar somente not-attempted/verified/unverified em progress/resumo. Falha antes de alterar binding não declara restauração.

Fluxo adicional no Smoke: baseline returned com filas/outboxes anteriores drenadas e processos estáveis; binding exato removido, ausência conferida; POST/PENDENTE e retornoHTTP; outbox bloqueada intacta e nenhuma finalização indevida; finally restaura e confere rota; APROVADA com mesma identidade, dados, payload/outbox original, causalidade/correlação e registros únicos nas cinco tabelas; replay e filas drenadas. Contagem returned é tentativa, não transação/commit; SQL/HTTP provam a ligação separadamente. Sem teste de nack/error/HA. Primeiro CI40220082387 passou16causal/33ownership e falhou no ciclo Linux: Get-Item sem Force não encontrou .env.example oculto. Fixture Windows com atributo Hidden reproduziu a mesma recusa; Force na leitura do tamanho, mantendo hashes/guardas, fez11ciclos passarem. Windows/Linux agora terminam seus controles independentemente (fail-fastfalse). Preflight real expôs dois pontos: Get-Command Application pode retornar mais de um caminho (experimento somente de metadata confirmou2), corrigido por seleção explícita de um executável; o CI seguinte40220883290 passou daemon e parou em images. Runner Docker28.0.4/API1.48 não oferece --platform. O diagnóstico Compose só congela IDs opacos na mesma plataforma/daemon, sem importar ou comparar CRI/config: adotou inspect nativo com OS/arch obrigatórios e IDs iguais antes/depois, sem fallback ou mudar guards Kubernetes. Fixture API1.48 reproduziu red e passou após esse ajuste. CI40221090658 passou preflight e parou em prepare/HTTP: o modelo internal não publica portas como o modelo bridge anterior. Preservada rede internal, removidas portas por override YAML !reset e HTTP movido para curl/exec no próprio app. Parser HTTP red7/7 e green7 verifica status/corpo/Location e recusa ambiguidades, sem logs brutos. Navegador CI conserva o projeto Compose de loopback separado, após cleanup do diagnóstico. CI40222298389 mostrou status200 mas recusou primeira linha HTTP. Controle do adaptador real com mensagem CLI misturada reproduziu red1/9; transporte HTTP passou a capturar stdout separado de stderr via ProcessStartInfo, mantendo parser estrito, e green9 passou. Filho inofensivo também emite stderr fictício para provar separação. Rede sem portas e guardas mantidos; ansi explicitamente desabilitado no CLI do diagnóstico. Resultado final: Compose40222821313 e Scan40222821310 passaram no SHA4819b55308b20b700c461baabbf0d1de18daea0e, com revisão independente sem bloqueantes. Windows/Linux16causal+33ownership+11ciclos+9HTTP e processo inofensivo/seis planos inválidos passaram. Jobreal121257963365 confirmou returned delta1 em cada publicador, outbox/GET originais pendentes e recuperação causal; down/up conservou dados e Remove próprio passou. Browser em projeto separado passou6/failed0/skipped0/errors0 e cleanup. Apenas resumos selecionados, nenhum payload/env/header bruto publicado. Fontes Java/Dockerfiles/front permanecem sem delta; inventário e testes completos anteriores conservam escopos próprios. Run/Remove no Docker Desktop de João ainda pendentes; não declarar a v1 pronta.

### 9.138.1 Aceite operacional local do diagnóstico — 25/10

Fonte: saída completa de `./infra/compose/diagnose.ps1 -Action Run -ImageTag f412652af18674c781f867d01240cf6012a35e4b` executado por João, com retorno ao prompt. Launcher da PR201, integrada em e07f0aa9f3ee48543d0b254e23e5d3007b7c78ab após Compose40224018659 e Scan40224018545 verdes no head5bbdf19ebc33c61ac85f11e25fbbe64a7295b552, revisão sem bloqueantes. Imagens locais conservam a tag f412652; código operacional posterior tem identidade separada, sem retag de imagens ou inferência de bytes iguais às reconstruções CI. O agente não acessou Docker/API local.

Observado: apps UID10001/mounts0/privilegedfalse/healthUP, métricasHTTP200 e preparação sem consumo; quatro filas quorum/políticas/bindings antes de dois consumidores ACK/prefetch10/1. APROVADA/REJEITADA e replay original passaram; confirmed delta2 em cada app. Falha de rota por publicador mostrou returned delta3, PENDENTE/outbox original preservados, restauração e recuperação causal sem duplicação. Down/up conservou três volumes, GET final e POST original dos dois resultados. COUNT registra tentativas/retries, sem identificar transações únicas; os demais sinais SQL/HTTP sustentam as asserções causais separadas. Retorno não implica rejeição de negócio ou descarte do evento.

João executou Remove em seguida: somente projeto/volumes/rede próprios removidos e Compose credpay-demo preservado, com retorno ao prompt. Percurso local assistido de diagnóstico concluído; não prova nack/error, crash abrupto, segurança universal, aprendizado autônomo, inventário novo ou implantação externa. Prática continua adiada; candidato operacional e decisão final da v1 conservam suas condições. Nenhuma tag/release criada por este registro.

### 9.139 Roteiro e QA manual do console Angular

Em 04/11/2026, sobre a main `6dc51f5`, a API local na porta 8080 não respondeu. O Angular foi iniciado em loopback com as dependências já presentes. No navegador integrado, valor zero e UUID inválido geraram mensagens de validação. Um envio fictício com valor positivo mostrou a opção de repetir a mesma intenção, e o reload restaurou o valor decimal e a opção de retry. A ausência de POST no reload não foi aferida por inspeção de rede nesta rodada. O Tab a partir do campo de valor focou o botão de retry. As rotas de criação e consulta apresentaram largura de conteúdo igual à largura visível nos viewports configurados em 390 e 1280 px. A rodada cobre comportamento do cliente e falha de comunicação. Aprovação, rejeição, consulta com API ativa e reload do recibo ficaram bloqueados neste ensaio.

O plugin local empacota a [skill do frontend](plugins/credpay-frontend-qa/skills/credpay-frontend/SKILL.md) no [catálogo do projeto](.agents/plugins/marketplace.json). A skill foi exercitada via controle de navegador integrado. A instalação pelo diretório do aplicativo é uma verificação separada.

### 9.139.1 Aceite manual integrado no navegador

Em 04/11/2026, com autorização de João para executar a ativação local do `credpay-demo`, o Docker Desktop Linux foi usado no contexto `desktop-linux` com as imagens `f412652` já construídas. `Prepare` e `Activate` concluíram as três fases, com quatro filas quorum, dois consumidores, ACK obrigatório, prefetch 10/1 e os dois health checks em `UP`. O projeto ficou ativo para demonstração.

No navegador integrado, uma transação fictícia de R$ 50,001 recebeu recibo `PENDENTE`. O reload na mesma aba recuperou o mesmo UUID, com o botão de criação desabilitado. A consulta mostrou `APROVADA` com o mesmo UUID e valor exato. Outra aba enviou R$ 150,001 e a consulta mostrou `REJEITADA` com o respectivo UUID e valor exato. Um UUID válido ausente apresentou “Transação não encontrada” e removeu o resultado anterior da tela. Uma consulta independente pelo mesmo proxy confirmou HTTP 404. A contagem de POSTs durante o reload pertence à evidência automatizada anterior. Este ensaio conclui o QA manual integrado do frontend e o aceite pessoal da v1 permanece adiado.

### 9.140 Atualização de manutenção das imagens Java

A atualização usa a imagem oficial Temurin 21.0.13+9 para Ubuntu Noble com o mesmo índice fixado nos dois serviços. O [registro de imagens](infra/images/README.md) identifica o manifesto Linux/amd64. A [triagem](infra/security/TRIAGE.md) conserva a motivação e as versões esperadas. O smoke consulta os pacotes de dentro dos containers e preserva as verificações de usuário, mounts, privilégios, health e fluxo.

O [red de Images CI](https://github.com/Joaomagh/credpay/actions/runs/41842682429), head `9af8a53`, executou o teste sobre a base antiga. A única falha foi a asserção de pacotes, que encontrou curl/libcurl4t64 `8.5.0-2ubuntu10.15` e zlib1g `1:1.3.dfsg-3.1ubuntu2.2`. A nova imagem entra depois desse red. O aceite exige smoke positivo nos dois serviços, regressão dos fluxos e comparação do inventário completo com o corte anterior. Os checks e o resultado do inventário ficam na [PR #205](https://github.com/Joaomagh/credpay/pull/205). O corte da demo local e o aceite pessoal da v1 têm evidências separadas.

Com `ubuntu-latest` resolvido para Ubuntu 26.04, a validação rejeitou a identidade do relatório de imagem tanto no [inventário da base antiga](https://github.com/Joaomagh/credpay/actions/runs/41842682417) quanto no [da candidata](https://github.com/Joaomagh/credpay/actions/runs/41843150917). O inventário fixa o runner Ubuntu 24.04, usado no último [corte válido](https://github.com/Joaomagh/credpay/actions/runs/40109185999). Os critérios de identidade, arquitetura, cobertura e publicação dos quatro alvos continuam obrigatórios. O perfil Ubuntu 26.04 permanece fora do recorte validado desse workflow.

No [ensaio Kubernetes em Ubuntu 26.04](https://github.com/Joaomagh/credpay/actions/runs/41843150919), a criação do cluster avançou até a importação das imagens dos apps e o `ctr` recusou um digest ausente no conteúdo exportado. O job real fixa Ubuntu 24.04, plataforma da [execução de referência](https://github.com/Joaomagh/credpay/actions/runs/40123736365). O workflow mantém os controles locais multiplataforma e os testes de startup, persistência, falha, recuperação e cleanup do cluster descartável.

### 9.141 Limite do corpo de criação HTTP

`POST /transacoes` aceita até 8.192 bytes de corpo. Acima do limite, devolve HTTP 413 com Problem Details antes do caso de uso. O MVC rejeita comprimento declarado excessivo e lê no máximo 8.193 bytes para limitar também corpos sem `Content-Length`. O mesmo conversor JSON interpreta requisições dentro do limite. O limite se aplica à criação e complementa os controles de recursos da futura demo pública. [OWASP API4](https://api-security.owasp.org/editions/2023/en/0xa4-unrestricted-resource-consumption/)

No [red do CI](https://github.com/Joaomagh/credpay/actions/runs/41849088060), head `d5106d2`, o corpo válido de 8.193 bytes recebeu HTTP 201. Foi a única falha entre 526 testes. O teste local offline compilou, mas o executor JUnit Platform Launcher 6.0.3 estava ausente do cache. A [PR #207](https://github.com/Joaomagh/credpay/pull/207) inclui regressões para comprimento ausente e para o limite exato. O candidato anterior `51f8476` conserva o seu recorte de validação.

### 9.142 Sessão local para contas de demonstração

O perfil `sessao-demo` liga Spring Security no serviço de transações e usa loopback por padrão. A migração V9 guarda identificadores, nomes de conta e hashes PBKDF2-HMAC-SHA256 de 600.000 iterações. Cada senha usa salt independente. Contas são preparadas nos testes com dados fictícios. A sessão é mantida no servidor com cookie HttpOnly, SameSite=Lax, somente por cookie e 15 minutos de inatividade. O perfil valida HTTP local. A publicação exige HTTPS, cookie Secure e controles de abuso próprios.

O cliente obtém o token CSRF em `GET /auth/csrf`, envia formulário `usuario` e `senha` no `POST /auth/login` e consulta a conta com `GET /auth/sessao`. O login rejeita parâmetros de query. Login e logout válidos retornam 204. Credenciais incorretas e sessão ausente retornam 401, e POSTs sem CSRF válido retornam 403. Obter um novo token depois de autenticar ou sair. O perfil nega operações de transações até a autorização por dono. [Spring Security e CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)

No [red](https://github.com/Joaomagh/credpay/actions/runs/41851950146), head `16765f4`, o endpoint de sessão retornou 404 em vez de 401 e foi a única falha entre 529 testes. A [PR #208](https://github.com/Joaomagh/credpay/pull/208) reúne a prova HTTP com duas sessões independentes, os checks do perfil anterior e o inventário da dependência. A autorização por dono e a interface Angular têm aceites separados no backlog.

O [primeiro green HTTP](https://github.com/Joaomagh/credpay/actions/runs/41852986977), head `47593e8`, passou os dois casos de sessão. A suíte completa encontrou uma expectativa antiga no teste de upgrade, que tratava V8 como última versão. A regressão agora verifica V9 e tabela de contas vazia, mantendo os dados financeiros, outbox e histórico anteriores nas mesmas asserções. O [inventário desse head](https://github.com/Joaomagh/credpay/actions/runs/41852987017) identificou os quatro módulos Spring Security 7.0.8 apenas em Transações, com HIGH, CRITICAL e UNKNOWN zerados nos quatro alvos.

### 9.143 Consulta de transações por conta

O `GET /transacoes/{id}` no perfil `sessao-demo` exige uma sessão válida. O UUID da conta vem do usuário autenticado e a consulta SQL filtra pelo par transação e conta. Um UUID alheio ou inexistente retorna o mesmo 404. O caminho informado é refletido no campo `instance` do Problem Details. A consulta legada filtra por ausência de dono. A migração V10 adiciona a chave estrangeira opcional `transacoes.conta_id` e mantém os registros anteriores sem conta.

A autorização de leitura está na fronteira HTTP. O consumidor de resultados e o encerramento técnico continuam consultando pelo UUID global do evento. O `POST` autenticado aguarda o recorte de criação e idempotência por conta. A consulta autenticada usa `Cache-Control: no-store`. [OWASP API1](https://api-security.owasp.org/editions/2023/en/0xa1-broken-object-level-authorization/)

O [red](https://github.com/Joaomagh/credpay/actions/runs/41891681386), head `769b0cc`, encontrou 403 no lugar de 404 para uma sessão que consultou uma transação legada. Foi a única falha em 530 testes. A [PR #209](https://github.com/Joaomagh/credpay/pull/209) acrescenta casos de consulta por duas sessões independentes, perfil legado e migração com dados preservados.

### 9.144 Criação de transações e idempotência por conta

O `POST /transacoes` no perfil `sessao-demo` exige sessão e token CSRF válido. O serviço usa o UUID da conta autenticada para gravar o dono. A chave recebida no cabeçalho é escopada pela conta. A mesma conta e o mesmo pedido recuperam o recibo original `PENDENTE`, e uma mudança no pedido resulta em 409. Outra conta pode usar a mesma chave para criar seu próprio pedido.

A V11 mantém o vínculo anterior entre chave e transação e usa `transacao_id` como chave primária do recibo. A unicidade de `(chave, conta_id)` trata dois valores nulos como iguais, preservando a unicidade do escopo legado. O lock transacional usa o par conta e chave, com o valor anterior do lock no escopo anônimo. A consulta do recibo verifica o mesmo escopo no vínculo e na transação. O dono é gravado no serviço de transações. O contrato RabbitMQ conserva o UUID global da transação e o evento de criação é salvo na mesma transação do banco.

No [red](https://github.com/Joaomagh/credpay/actions/runs/41894459423), head `3f548bc`, o POST com sessão e CSRF retornou 403 em vez de 201. Foi a única falha em 533 testes. A [PR #210](https://github.com/Joaomagh/credpay/pull/210) inclui replay concorrente, acesso entre contas, CSRF de outra sessão, conflito de payload e regressão do escopo legado.

### 9.145 Entrada e saída no console Angular

O console oferece `/entrar` com formulário rotulado e feedback de autenticação. O proxy de desenvolvimento mantém as chamadas `/auth/**` na mesma origem. O componente consulta a sessão atual, envia as credenciais no corpo do login, apaga a senha do formulário no envio e mantém o contexto confirmado apenas em memória. `GET /auth/sessao` reúne UUID, usuário e token CSRF da mesma sessão. O logout usa esse token para evitar que uma aba antiga encerre outra conta. Um 403 no logout descarta a identidade exibida e orienta nova entrada.

O teste red do Angular reproduziu o redirecionamento de `/entrar` para Nova transação. O [red do backend](https://github.com/Joaomagh/credpay/actions/runs/41897134429) encontrou a resposta sem UUID, única falha entre 533 testes. A [PR #211](https://github.com/Joaomagh/credpay/pull/211) inclui a prova HTTP de que o token obtido com a conta A não encerra a conta B. A revisão manual em navegador local conferiu desktop, viewport de 390 px, foco por teclado, envio vazio e indisponibilidade do perfil de sessão. A prova completa das transações autenticadas no navegador depende do vínculo das rotas e do armazenamento com a conta.

### 9.146 Console vinculado à sessão

O Angular tem um modo explícito `contas` que exige confirmação de sessão antes de abrir criação e consulta. A intenção, chave e recibo ficam no `sessionStorage` da aba sob o UUID da conta. Uma troca de conta bloqueia a visualização e descarta respostas de operações que iniciaram com outro contexto. A identidade é revalidada ao receber foco. Login e logout notificam outras abas da mesma origem via `BroadcastChannel` quando disponível. O token CSRF fica em memória.

O frontend informa `X-CredPay-Conta` na criação e na consulta autenticadas. Quando o cabeçalho vem de uma tela com contexto antigo, a API devolve 401 antes de criar ou consultar. A autorização continua baseada na conta autenticada e na propriedade persistida. O red Angular abriu Nova transação em vez de redirecionar ao login. O [red HTTP](https://github.com/Joaomagh/credpay/actions/runs/41899509961) retornou 200 em vez de 401 com um identificador de conta divergente. A [PR #212](https://github.com/Joaomagh/credpay/pull/212) acrescenta cenários Angular de troca e expiração, e prova HTTP separada com sessões reais. O ensaio integrado de duas contas no navegador fica registrado como pendência.

### 9.147 Ensaio de navegador com duas contas

O Compose CI executa primeiro os seis cenários legados. Em seguida, o roteiro `frontend/e2e/run-contas.mjs` exige o nome do projeto descartável da execução, grava duas contas fictícias com hashes PBKDF2 e recria somente Transações com o perfil `sessao-demo`. A API continua publicada em loopback no runner. O modo Angular `contas` executa o mesmo caso em desktop e mobile. Os dados seguem o cleanup do projeto Compose do job.

A jornada verifica aprovação pelo processador, logout em outra aba da mesma sessão, resposta 404 para B consultando um UUID de A e retomada do recibo por A sem repetir POST. O reporter exige seis casos do perfil legado e dois do perfil de contas em invocações separadas. A saída pública conserva nomes estáticos, etapas com falha e contagens. Credenciais fictícias são geradas por execução e fornecidas ao navegador por ambiente de processo. Traço, vídeo e screenshot ficam desligados nesse job.

### 9.148 Limite de expansão decimal na criação

O corpo do POST já tem limite de 8 KiB. O serviço de criação também limita o valor positivo a 8192 caracteres na forma decimal sem expoente. Calcula esse comprimento a partir da precisão e da escala, usando `long`, antes do lock de idempotência e de construir a string do evento. Acima da fronteira, responde 422 sem persistir o pedido ou o evento. Valores na fronteira mantêm a precisão. A leitura de transações já persistidas continua disponível.

No [red](https://github.com/Joaomagh/credpay/actions/runs/41904144197), `1e8192` e `1e-8191` foram aceitos com 201. Foram as duas falhas em 537 testes. A [PR #214](https://github.com/Joaomagh/credpay/pull/214) verifica a fronteira de 8192, ausência de recibo e evento em rejeição e escalas `Integer.MIN_VALUE` e `Integer.MAX_VALUE` sem chamar repositório. [OWASP API4](https://api-security.owasp.org/editions/2023/en/0xa4-unrestricted-resource-consumption/)

### 9.149 Frequência de requisições no perfil de contas

O perfil `sessao-demo` aplica uma janela de 60 segundos por instância e por operação. A emissão de CSRF permite 30 pedidos por origem e 120 no total. Login permite 20 pedidos por origem e 60 no total. Essas duas rotas usam o endereço da conexão e aplicam a cota antes de CSRF e autenticação. A criação permite 12 pedidos por conta e 120 no total. A consulta permite 45 pedidos por conta e 300 no total, com margem para o acompanhamento de até 30 respostas do console.

Ao atingir uma cota, a API devolve 429 e o número de segundos restantes em `Retry-After`. O Angular apresenta a espera, conserva a intenção de criação e interrompe o acompanhamento. O contador mantém apenas as origens aceitas na janela corrente. Os totais reiniciam junto da instância. Uma publicação precisa conferir endereços no proxy, cotas no destino e expiração dos dados. [OWASP API4](https://api-security.owasp.org/editions/2023/en/0xa4-unrestricted-resource-consumption/)

O [red HTTP](https://github.com/Joaomagh/credpay/actions/runs/41906746375) encontrou 200 e 404 após os limites esperados, duas falhas em 541 testes. Os três casos red Angular exibiram as mensagens genéricas em vez da espera informada. A [PR #215](https://github.com/Joaomagh/credpay/pull/215) inclui 429, nova janela, independência por conta e teto global com relógio controlado.

### 9.150 Baseline de cobertura no GitHub Actions

JaCoCo 0.8.16 (EPL-2.0, compatível com Java 21) mede as suítes Maven existentes no perfil `coverage`. O agente usa uma propriedade JVM própria para coexistir com Mockito e `-XX:-EnableDynamicAgentLoading`. O frontend usa `@vitest/coverage-v8` 5.0.5 (MIT), alinhado à versão de Vitest e com integridade registrada na baseline do frontend. Ambos são ferramentas de teste. O CI publica XML JaCoCo e LCOV por módulo com retenção de 14 dias. A baseline inicial mede cobertura para orientar a revisão, com as verificações de comportamento existentes. [JaCoCo](https://www.jacoco.org/jacoco/trunk/doc/maven.html) · [Angular](https://angular.dev/guide/testing/code-coverage)

Em cada módulo Java, rodar `./mvnw --batch-mode --no-transfer-progress -Pcoverage -DargLine=-XX:-EnableDynamicAgentLoading verify` e importar `target/site/jacoco/jacoco.xml` com `sonar.coverage.jacoco.xmlReportPaths`. No Angular, `npm run test:coverage` gera `coverage/console/lcov.info`, importado com `sonar.javascript.lcov.reportPaths`. A configuração do scanner deve usar os caminhos do checkout analisado e as classes compiladas dos dois serviços. A primeira análise no SonarQube depende de escolher e autorizar o destino. [Importação Java](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/test-coverage/java-test-coverage) · [Importação TypeScript](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/test-coverage/javascript-typescript-test-coverage)

### 9.151 Primeira análise SonarQube e triagem contextual

Em 05/11/2026, João concluiu o login e iniciou a análise do projeto público `Joaomagh_credpay`, organização `joaomagh`. A API pública identifica análise `432288d7-ac7e-437a-93b2-068fafe50292`, em `2026-11-05T11:22:36-03:00`, revisão `ccdd3e65e68b759e76b85ae821891485b9e61f1c`. Foram coletados 28 itens OPEN: 14 com impacto Security (4 HIGH, 10 MEDIUM) e 14 de outras qualidades. Os quatro HIGH de Security têm severidade histórica CRITICAL na API; são os mesmos quatro itens, não ocorrências adicionais. Q04 é Blocker de manutenibilidade e Q13/Q14 são High de confiabilidade/manutenibilidade em referências de design. Catálogo completo, IDs, contexto, prioridades propostas e aceites em [SONARQUBE_REVIEW.md](docs/SONARQUBE_REVIEW.md); PDF em [relatório de triagem](output/pdf/credpay-sonarqube-2026-11-05.pdf).

Inspeção no mesmo SHA encontrou os quatro HIGH em comparações de configuração com `/tmp` nos guards da pesquisa de sandbox; provável falso positivo de contexto, ainda sem decisão formal. Os dez MEDIUM de Security correspondem a seis downloads curl com redirects sem protocolo explicitamente limitado, um fluxo de URL de pacotes com validações locais existentes e três senhas fictícias de manifesto aplicado no ensaio Kubernetes descartável. Nenhuma credencial privada identificada por essa inspeção; exemplos precisam ser recusados no destino externo. Não houve alteração de estado, regra, exclusão, severidade ou quality gate no serviço. A pesquisa de sandbox continua incompleta e sem liberação; triagem não é aceite de risco.

A distribuição de linhas por linguagem retornada não contém Java e não há cobertura importada; causa da omissão Java ainda não comprovada. O quality gate observado está Not computed. Avisos visíveis: versão Python assumida 3.10-3.14 e testes Python sem `sonar.tests`. A próxima frente é análise CI com classes dos dois módulos e dois XML JaCoCo + LCOV, sem concluir sobre o backend a partir da análise parcial. A análise automática não importa cobertura conforme [documentação oficial](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/automatic-analysis.md). Não desligar o método atual antes de preparar a substituição verificável.

Experimentos desta revisão: `python -I -B -m unittest discover -s infra/agent-sandbox -p 'test_*.py'` descobriu 71 testes, 70 passaram e 1 ignorado por plataforma Windows; sem Docker ou controles reais de contenção. Duas expressões exatas do frontend foram medidas isoladamente com Node24.22.1/Windows. Para 4096/8192/16384 dígitos, remoção de zeros finais levou 11,94/41,58/164,62ms e agrupamento monetário 12,59/51,71/260,29ms. Uma amostra por tamanho, sem benchmark estatístico ou ataque integrado; sustenta priorizar algoritmos lineares com TDD preservando dinheiro exato. Outros achados operacionais e de acessibilidade foram contextualizados individualmente, sem correção de código nesta etapa.

Relatório documental gerado com ReportLab do runtime disponível; 14 páginas renderizadas com PDFium, inspecionadas visualmente, texto/links/contagens conferidos. `.gitattributes` trata `output/pdf/*.pdf` como binário para preservar bytes e offsets internos em clones Windows com autocrlf. Ferramentas já disponíveis, sem instalação de dependências. Backlog registra prioridade proposta, não decisão de release. Inventário Trivy/GnuTLS, aceites pessoais, publicação e QA integrado mantêm suas evidências e limites próprios. Contas Cloudflare/Oracle ainda não criadas por João; nenhum deploy ou gasto.

### 9.152 Preparação da análise CI com cobertura

Autorização reiterada por João em05/11 para corrigir/melhorar SonarQube e depois preparar publicação sob teto zero. Novo workflow `sonarqube.yml` gera no mesmo checkout dois relatórios JaCoCo, bytecode, bibliotecas e LCOV; `sonar-project.properties` agrega os dois serviços, Angular e infraestrutura. Mantém referências e pesquisa analisáveis. Separa testes por inclusões e fornece a versão Python efetiva do executor. Preparação valida fontes/bytecode/classpath, recusa relatórios vazios ou caminhos externos e normaliza `SF:src\\...`/`SF:src/...` para `SF:frontend/src/...` sem alterar o LCOV original. O token não entra em argumentos ou arquivos.

Baseline anterior à execução do scanner: ação oficial SonarSource/sonarqube-scan-action8.4.1 no commit `e805d875275f728fac1885b413934be6d7c63f65`, Scanner CLI8.3.1.16491 e verificação GPG padrão preservada. Node24/Java21 e parent Boot4.0.8 reutilizados; `maven-dependency-plugin:3.9.0:copy-dependencies` usa a versão já gerenciada. Nenhuma dependência de aplicação/global nova. Fonte, limites, credencial e ativação em [SONARQUBE_CI.md](docs/SONARQUBE_CI.md).

TDD da preparação: primeiro red retornou `SF:src/...` em vez do caminho do repositório; green mínimo passou. Segundo red teve10 falhas por não recusar fontes externas/ausentes/testes e registros LCOV incompletos; green corrigiu validação. Terceiro red teve5 falhas por não validar JaCoCo/classes/bibliotecas. Conferência no LCOV Angular real encontrou17 fontes, incluindo3 templates HTML; o validador inicial recusava templates válidos. Novo red reproduziu a recusa, seguido de suporte explícito a HTML sem descarte de registros. Cinco métodos verdes, mapeamento das17 fontes reais e contagens DA preservadas. Fixtures e inspeção de relatórios locais, sem rede/Docker. A geração real completa fica no CI e a ingestão remota de templates pode ter limitações do analisador; não confundir mapeamento válido com importação já comprovada.

O código público SonarJS no SHA367f981 filtra o importador LCOV para JavaScript/TypeScript. Novo red distinguiu projeção TypeScript de relatório completo; implementação valida todos os registros, preserva o LCOV original com templates no artefato e gera LCOV de14 fontes TypeScript importáveis. Contagens DA dos arquivos importados permanecem iguais,3 templates retidos e ainda analisáveis como HTML. Seis métodos verdes; compatibilidade remota ainda exige a primeira análise efetiva. O denominador de cobertura Angular com templates não é automaticamente igual ao do Sonar.

Análise remota inicialmente manual e somente main, `analyze=true`; PRs executam preparação sem SONAR_TOKEN. Checagem prévia recusa secret ausente; envio espera o quality gate configurado, sem reduzir condições. A execução autenticada depende de João criar token com expiração e salvá-lo diretamente como repository secret. Automatic Analysis permanece ativa até a preparação verde e troca coordenada. Nenhuma mudança remota de método, permissões ou gate feita nesta etapa. A ativação contínua e critérios bloqueantes dependem da primeira análise CI efetivamente conferida.

Preparação integrada na [PR #219](https://github.com/Joaomagh/credpay/pull/219), mergea6211ea. O [run42052151820](https://github.com/Joaomagh/credpay/actions/runs/42052151820) passou em14m7s:542 testes transações e340 processamento sem falhas/erros/skips,45 Angular, tipos/build de contas/audit0 e normalização das14 fontes TypeScript. Artefato13427584854/25133bytes preserva os dois XML, LCOV completo e projeção; digest02793045f571095b8f7ecb3794a737d322248bd3d9823d52141fb64860769fb3. Árvore do merge de teste34dfd01 comparada e igual ao headbd2b33c. Três checks verdes, revisão/threads/revisores pendentes ausentes antes do merge. João confirmou secret salvo e autorizou explicitamente a troca coordenada; Automatic Analysis desligada, run42055912806 iniciado emmain/a6211ea com analyze=true. Análise completa em acompanhamento, com restauração do método anterior se a substituição falhar. Nenhuma conclusão remota ou gate contínuo antecipado.

### 9.153 HTTPS obrigatório nos downloads do CI

S05-S10: seis chamadas curl de cinco workflows (Node no Compose/Angular, kind, kubectl, Gitleaks e Trivy) passam a exigir `--proto '=https' --proto-redir '=https'`, preservando versões, URLs oficiais, hashes, TLS e verificação antes de extração. A chamada Node do Sonar já tinha essas restrições. Sem dependência de aplicação ou ferramenta global nova. Curl existente Windows8.21.0 e Python stdlib usados no experimento; CI usa o cliente já instalado no runner.

TDD com transporte real: `test_https_downloads.py` lê as opções dos sete downloads e chama curl somente contra fixture HTTP em127.0.0.1. Red apresentou12 falhas, com seis chamadas aceitando HTTP inicial e seis seguindo redirect HTTP. Green passou3 métodos: recusa inicial antes de qualquer requisição, recusa do destino de redirect e controle positivo de comunicação. No controle de redirect, permite-se explicitamente HTTP apenas na primeira requisição da fixture para isolar `--proto-redir`; isso não muda a política dos downloads reais. Curl usa `--disable` para não ler curlrc, `--noproxy '*'`, timeout e descarte do corpo; sem segredos, arquivos privados, chaves/certificados, Docker ou chamadas externas no teste. Secret Scan executa o controle antes de baixar seu scanner.

Verificações locais verdes e diff-check. Downloads oficiais/checksums e suites dos workflows afetados ainda precisam passar no CI e os seis IDs precisam de nova análise antes do encerramento. Não altera severidades, exceções ou política do inventário; teste de protocolo não é prova completa de TLS/egress do runner.

S05-S10 integrados na [PR #220](https://github.com/Joaomagh/credpay/pull/220), merge3f32235. Nove checks verdes no headda0e707, revisão/threads/revisores pendentes ausentes; árvore do merge de testedc172805 igual ao head. Inventory42056994771 falhou antes de gerar relatórios por504 no download Trivy nas quatro tentativas; repetido apenas o job falho, attempt2 passou. Não foi falha de checksum/protocolo ou waiver. Confirmação remota dos seis IDs fica para a análise do código atualizado.

### 9.154 Cobertura Python e análise contínua

Primeira análise CI completa, `86750e1c-988d-447f-a207-33cc807fe525`, revisãoa6211ea em05/11/2026: sensorJaCoCo importou2 relatórios, LCOV sem fontes irresolvidas,3142 linhas Java. Total30 apontamentos, com dois novos de confiabilidade: javabugs:S2259 em LimitesDemo:65 (`AaGsY1oprRCp-Yb3n_by`, Blocker) e java:S9352 em SessaoDemoConfiguration:49 (`AaGsY1nOrRCp-Yb3n_bx`, High, beans Clock de serviços diferentes). Não apareceu novo impacto Security nos Java dessa consulta; isso não prova ausência de vulnerabilidades. GateERROR exclusivamente por `new_coverage=0<80`; testes Python executados sem relatório geravam medição ausente. Rating/duplicação/hotspots de código novo passaram. Os limites do gate permanecem intactos.

Baseline registrada antes do download: coverage.py7.17.2/Apache-2.0/Python>=3.11, wheel universal puro com SHA256e674027ceb6bfd959f1bb035000fd20fa8b717dc6765adaaf8bca347822c8c7d, PyPI e docs oficiais conferidos. Instalação binária com hash, sem transitivas/build/global, em venv próprio. Configuração explícita `core=pytrace` resolveu o aviso inicial de C tracer ausente, sem suprimir warnings. `unittest` de quality/pesquisa/security continua real; XML Cobertura com fontes relativas importado por `sonar.python.coverage.reportPaths`, artefato limitado ao XML nomeado. Arquivos de teste são omitidos da métrica e classificados como testes, fontes de produção não são excluídas.

Teste de preparação completa primeiro falhou porque a função ignorava a raiz da fixture e lia a raiz real; após permitir raiz explícita na chamada interna, verifica saída normalizada e original intacto. CLI continua usando a raiz do script, sem argumento novo externo. Fixtures do preparador limitadas a `.local/quality-tests`. Medição local:7 controles quality,71 pesquisa (70pass/1skip Windows) e3 security; preparador66/70linhas e29/30branches,95% combinado. Nenhuma contagem é injetada no relatório; precisa da ingestão remota para encerrar o gate.

Gatilho contínuo proposto para mudanças analisáveis em PR e pushmain, além do manual já existente. Envio remoto somente em PR do mesmo repositório que não seja Dependabot, pushmain e manualanalyze=true emmain; forks/Dependabot preparam/testam sem token. Token só no preflight e scanner; sem alteração de branch protection, permissões de conta ou condições do gate. A própria PR deverá provar o envio e a medição antes da integração.

Avisos preservados da primeira análise: imports/tipos Java não resolvidos e preview features exigem investigação específica, apesar de classes/bibliotecas fornecidas e compilação real; Data Dictionary PLSQL ausente não transforma migrations PostgreSQL em código Oracle nem autoriza enviar banco/credenciais; duplicação em testes PowerShell é ignorada pelo analisador de produção; assinatura GPG válida com aviso de ownertrust da chave importada. Não ocultar warnings ou afirmar que esses recortes comprovam análise sem limitações.

Validação da PR221: run42062572836/job127367994893 passou com81 controles Python,542 testes transações,340 processamento e45 Angular; compilação/tipos/build/audit e relatórios válidos. Sensor Python leu o XML, JaCoCo importou2 relatórios e SonarJS leu a projeção LCOV. Gate remoto da PR OK, new_coverage100%, duplicação0 e ratingsA; não representa cobertura integral do projeto. Três checks verdes, sem revisão/thread pendente; merge de teste0595f3e com árvore idêntica aed38e6b. Integraçãoe4a4e7c. A primeira falha de medição permanece documentada; limites do gate não mudaram. Novo aviso observado: PNG/ZIP históricos lidos como UTF-8 pelo sensor de texto, sem alterar os binários ou excluir referências para reduzir achados.

### 9.155 Revisão autorizada por ID e defesa de identidade ausente

João autorizou explicitamente somente cinco classificações False positive, com justificativas individuais. Aplicadas e conferidas pela API em05/11/2026, todas RESOLVED/FALSE-POSITIVE:

| ID | Operação revisada | Fundamentação |
| --- | --- | --- |
| AaGsF8vpDE2kr22yY43g | containment.py:138, conjunto de destinos | Compara configuração; não cria/abre temporário. |
| AaGsF8vpDE2kr22yY43h | containment.py:138, consulta de opções | Compara allowlist rw/noexec/nosuid/nodev/size; não cria arquivo. |
| AaGsF8vpDE2kr22yY43i | containment.py:142, identificação de mount | Compara tipo/destino após validar opções; sem IO de temporário. |
| AaGsF8vnDE2kr22yY43f | source_ci.py:32, mount inspecionado | Comparação de inventário de container próprio não iniciado. |
| AaGsY1nOrRCp-Yb3n_bx | SessaoDemoConfiguration:49 | Clock e processamentoClock pertencem a aplicativos Maven/component scans distintos, sem dependência cruzada. |

Contexto dos guards:2 fixtures válidas aceitas e8 divergências recusadas, sem Docker; suíte de pesquisa70pass/1skip Windows. Contextos Java comprovados pelas suítes542/340; fixture de sessão usa relógio @Primary intencional. Imposição de qualifier mudaria a seleção válida dessa fixture. Cada comentário tem condição de reabertura caso operação/mount/contexto mude; compartilhamento opcional dos comentários com o fornecedor foi desmarcado. Nenhuma regra, arquivo, severidade ou gate desativado. Pesquisa segue incompleta/não liberada e demais achados continuam em triagem.

Publicar o literal Linux `/tmp` não publica seu conteúdo. Acrescentado `/tmp/` na raiz ao .gitignore; `.local/` já era ignorado. `git check-ignore` confirmou ambos e `git ls-files tmp .local` retornou0 caminhos. Git ignore não controla HTTP: publicação futura deve servir somente bundle e rotas explicitamente permitidas, nunca a raiz do checkout.

S2259/AaGsY1oprRCp-Yb3n_by: teste parametrizado reproduziu NullPointerException para POST/transacoes e GET/transacoes/{id} sem principal. Proteção retorna401 antes de consumir cota ou invocar próximo filtro. Green local:3 testes LimitesDemoTest e Checkstyle0 via Maven verify, sem infraestrutura; logs próprios ignorados. A cadeia real já exige autenticação antes deste ponto; não foi demonstrado bypass remoto. Suíte real/CI e reanálise ainda precisam confirmar o incremento. `.gitignore` entra nos gatilhos Sonar por poder alterar o escopo de fontes.

Fechamento da proteção: PR222 integrada em1941e4a após13 checks verdes, incluindo544 testes transações/0 falhas/erros/skips, Checkstyle0, fluxo real, Compose/navegador, Kubernetes, imagens, inventário e Sonar. Merge de teste com árvore igual ao head65760c4, sem revisões/threads pendentes. Sonar main apósPR221 confirmou gate OK com new_coverage95%; seis IDs S05-S10 passaram CLOSED/FIXED automaticamente. Não confundir esse gate com ausência de todos os achados históricos.

### 9.156 Custo linear dos decimais no console

Q01/Q02: sondagem inicial em Node24.22.1/Windows mostrou crescimento superlinear:16.384dígitos consumiram164,62ms na remoção de zeros e260,29ms no agrupamento. Extraída a função pura decimalIdentity de creation-journal para transaction, mantendo a lógica antes da correção;45 testes existentes passaram. Não mudou formato salvo, chave, limite65536 ou contrato monetário.

Dois controles Node executam o módulo real em workers encerráveis: formatar100.000dígitos e comparar50 pares com16.384dígitos/zeros internos ou finais. Red dos dois excedeu orçamento3segundos. O harness foi ajustado para distinguir a terminação esperada por timeout do exit1 do worker; red repetido confirmou explicitamente o excesso de orçamento antes de alterar os algoritmos. Green: cerca de66ms por caso, saída exata. Orçamento amplo de regressão, não benchmark/SLA ou prova de DoS remoto.

Implementação: varrer o sufixo de zeros uma vez por índice e agrupar a parte inteira em fatias de3, com reverse/join. Sem regex de busca repetida, arredondamento ou Number para dinheiro; expoentes continuam BigInt na identidade e posição limitada na exibição. Novos exemplos unitários cobrem zeros, exponentes, precisão e inválidos. npm test/test:coverage executam os controles antes do Angular. Frontend declara ESM, coerente com seus imports/configs, resolvendo o aviso Node MODULE_TYPELESS_PACKAGE_JSON observado na primeira execução sem suprimir warnings. Nenhuma dependência adicionada.

Local: tipos Angular/e2e e listagem Playwright passaram;2 controles Node e46 testes Angular verdes; cobertura Angular361/384linhas=94,01%, branches320/365=87,67%. Builds production e production,contas passaram, ambos350,28kB. Não equivale a cobertura integral Sonar nem prova execução das jornadas e2e listadas. Testes Node classificados em frontend/tests, sem excluir fontes do produto.

QA pela skill credpay-frontend/Computer Use, em aba própria, frontend deste checkout e API local existente/health200:250,001 preservado no recibo PENDENTE, reload recuperou recibo com mesmoUUID e consulta mostrouREJEITADA; nova intenção explícita10,001 retornou reciboPENDENTE e consultaAPROVADA com decimal exato. A revisão visual não inspecionou a rede e não prova ausência de POST adicional por captura de tráfego; essa asserção permanece nos testes automatizados. Não substitui teste manual do perfil de contas. Nenhuma operação Docker executada para esse QA; backend local não foi reconstruído. CI/reanálise ainda em acompanhamento.

PR223 integrada em383d8f6 após7 checks verdes, sem revisão/thread pendente e árvore de merge igual ao head94be7a1. Sonar42108819585: gate OK/new_coverage100% no delta;544/340 testes Java, XML Python/JaCoCo/LCOV importados. Workers reais passaram em89/113ms no Linux. Compose42108819530 comprovou diagnóstico causal/persistência e8 jornadas de navegador (6 padrão+2 contas, desktop/mobile), sem falhas/skips. Angular CI incluiu auditoria/build. Encerramento dos dois IDs em main depende da próxima análise. NPE da PR222 já confirmado CLOSED/FIXED na análise main93b36141, revisão1941e4a. QA mobile adicional: erro de UUID associado, largura de conteúdo375 igual à viewport efetiva e foco solid no botão após Tab; captura mobile falhou e viewport foi restaurada. Não atribuir imagem ao caso sem captura válida.

### 9.157 Resultado da consulta vinculado ao identificador enviado

Revisão manual descobriu cenário fora dos alertas iniciais: após resultado válido, enviar UUID inválido preservava a aprovação/pendência antiga ao lado do erro. Dois testes parametrizados (PENDENTE/APROVADA anteriores) falharam porque o resultado não era nulo. Movida a limpeza do resultado, quando o identificador muda, para antes da validaçãoUUID. Cancela o acompanhamento já existente e não faz HTTP para o identificador inválido. Erro ao repetir consulta do mesmoUUID continua preservando último estado recebido, com cenário de regressão existente.

Q04/S2699: teste HTTP de saída já verificava expectNone no adapter Angular; agora também observa a sequência entregue ao consumidor, somentePENDENTE após unsubscribe e avanço60s. É reforço observável de teste existente, sem alegação de bug de cancelamento novo ou red artificial. A mudança de comportamento da tela possui os dois reds acima.

QA com o mesmo pedido fictício no backend local: confirmaçãoAPROVADA, envio de UUID inválido, erro visível e0 cards de resultado no DOM. Sem novoPOST, sem operação Docker. Green local: tipos,2 controles Node,48 Angular e build350,28kB passaram, incluindo preservação de PENDENTE em falha do mesmoUUID. CI/reanálise pendentes antes da integração. Rótulos estáticos da moeda/UUID continuam próximos, sem mudança visual antecipada nesta correção.

PR224 integrada em a94abde após7 checks verdes, gate OK/new_coverage100%,544/340 testes Java e48 Angular. Árvore de merge igual ao headfbfb5ba, sem revisões/threads pendentes. Q01/Q02 já CLOSED/FIXED em main383d8f6; Q04 aguarda análise de main atualizada. Sem redução do gate ou supressão de regra.

### 9.158 Rótulos de informação e controles do formulário

Q03: moeda fixa usava label sem controle; o card também usava label/for apontando para code, elemento não labelável. Dois testes novos falharam porque cada tela tinha um label sem controle. Substituídos esses dois rótulos estáticos por parágrafos com a mesma classe visual; field-caption preserva margens. O campo de valor mantém label/for=amount; UUID continua texto selecionável e Copiar conserva nome acessível. Sem criar controle fictício ou mudar POST/GET.

Green local: tipos,2 controles Node,50 testes Angular e build350,35kB. QA real no navegador: apenas label de valor associado a INPUT na criação, moeda/UUID como P, nome de Copiar preservado. Em viewport mobile390x844, largura efetiva375/conteúdo375, botão com altura aproximada44px e foco solid visível por teclado. Recibo decimal/estado recuperados na mesma aba; nenhum novoPOST. Captura mobile válida desta revisão preservada em arquivo ignorado e viewport restaurada. CI/reanálise ainda pendentes.

A revisão adicional por Tab encontrou Copiar focado sob a sidebar fixa: controle y800,43–844,42 e navegação y758,75–832,56. Escrito teste de geometria na jornada existente (foco por Tab, viewport e ausência de interseção com navegação); mesmo predicado executado no navegador local retornoufalse e gerou red explícito antes do CSS. Esse é red manual pela integração de navegador, não execução local do runner Playwright protegido para CI. Acrescentado scroll-padding-bottom112px somente no breakpoint mobile, preservando espaço de rolagem para foco. Mesmo teste manual passou: controle y430,43–474,42, acima da navegação. Viewport restaurada e nenhuma cópia para clipboard ou transação adicional. Após ajuste, tipos/e2e,2 controlesNode,50 Angular e build350,38kB verdes. A regressão Playwright da jornada real ainda precisa passar no CI; não desativar seu guard para executar localmente.

PR225 integrada em61ccafc após7 checks verdes no head38f4933. Sonar42115333403 gate OK/new_coverage100%,544/340 Java e50 Angular; relatórios Python/JaCoCo/LCOV importados. Compose42115333192 comprovou8 jornadas sem falhas/skips, incluindo novo passo de foco/visibilidade em desktop/mobile, além da recuperação causal/persistência. Merge de teste com árvore igual ao head e sem revisão/thread pendente. Q04 já CLOSED/FIXED em maina94abde; Q03 aguarda análise do merge. Não inferir equivalência a WCAG completo, mobile nativo ou Safari a partir desses recortes.

### 9.159 Nome de variável do diagnóstico causal

Q07/AaGsF8vXDE2kr22yY43a: renomeados os quatro usos da variável local $event para $creationEventId em ReadFaultPending. Evita colisão com a variável automática PowerShell; mantém consultas, validação GUID e propriedade Event entregue a ConfirmFaultRecovery. Refactor operacional sem mudança de contrato: não recebe red artificial de negócio.

PowerShell7 executou controles de falha (16), propriedade (33), HTTP (9), recusa de Smoke, processo e ciclo de vida (11), além do parser da fonte sem erros. São fixtures offline: os resumos Compose causal/Run/Remove produzidos por esses controles são fictícios, sem Docker/HTTP real, e não substituem diagnóstico causal do CI. Exceções esperadas nos cenários negativos foram conferidas pelos controles; não escondidas. CI e reanálise pendentes antes de integrar.

PR226 integrada emc0a3760 após6 checks verdes no head6ec58ce, sem revisões/threads pendentes e árvore do merge de teste idêntica. Sonar42117988865/job127562590530:544/340 Java e50 Angular, gate OK. A condição de cobertura retornou new_coverage0 e ignoredConditions:true neste delta pequeno; não atribuir100% de cobertura a essa PR. Compose42117988880/job127562816330 comprovou recuperação dos dois publicadores após retorno sem rota, outboxes originais, persistência após down/up e8 jornadas de navegador. Encerramento automático do ID Q07 ainda depende de análise main.

### 9.160 Credenciais próprias no ensaio Kubernetes

S12-S14 apontavam três valores públicos/fictícios de secret.example.yaml realmente aplicados pelo ensaio, sem vazamento de credencial privada identificado. Substituído esse uso por geração .NET CSPRNG de32bytes/64hex distintos por senha, em memória, e criação única de Secret Opaque/imutável com namespace/nome/labels do cluster próprio. JSON segue por stdin de kubectl create; não aparece em argumentos, env do workflow, arquivo renderizado ou diagnóstico. Sem dependência nova. Template retirado do apply/Kustomize e do checkout atual; histórico e relatório inicial preservados, sem exclusão Sonar.

Secret existente válido é consultado e reutilizado com a mesma UID; valores conhecidos/fracos, chaves/usuários/identidade/imutabilidade divergentes são recusados sem sobrescrever/rotacionar PVCs. Conflito de criação interrompe sem adoção por nome. O roteiro confere novamente a UID após recriar os Pods. Base64 não cifra o Secret; runner, daemon/node e administrador do cluster seguem na confiança. Não configura segurança de implantação externa nem muda a exceção de kind.

TDD: extração operacional inicial conservou o apply legado; dois reds reais mostraram perda de stdin e sobrescrita do Secret existente. Terceiro red recusou criação stdin sem payload antes de invocar CLI. Green50 controles offline: gerador real, criação/reuso,17 mutações tanto na entrada como no objeto existente, conflito sem retry/adoção, comandos/JSON/entrada múltipla e nomes externos recusados. Só a fronteira kubectl é fictícia, sem Docker/rede. Guards locais78, ciclo de vida31 e arquivos16 passaram. CI Kubernetes real e reanálise pendentes antes de integrar; não declarar achados corrigidos a partir da retirada do template.

Primeiro CI42121376575 bloqueou antes do cluster:49 controles verdes, mas o wrapper do workflow terminou exit1. Causa reproduzida localmente: a fixture escrevia LASTEXITCODE no escopo global durante uma falha intencional e contaminava o processo chamador. Red do wrapper confirmou a contaminação; status restrito ao escopo do script tornou o wrapper verde. Controle adicional verifica que o status global original permanece intacto. Não houve redução de teste ou neutralização de falha real.

CI final Kubernetes42121665698/job127575504516 passou controles Windows/Linux, startup, mesma UID do Secret, PVC/migrations/exchanges, APROVADA/REJEITADA/replay e recuperação causal. Sonar42121665716/job127575687296 passou544/340 Java e50 Angular, porém gate bloqueou new_coverage0%<80: faltava relatório real PowerShell. Nenhum novo issue foi encontrado na PR. Não integrar nem excluir fontes para contornar a falha.

Baseline antes do download: necessidade concreta é medir os controles PowerShell existentes e importar suas linhas executadas pelo formato genérico Sonar. Pester6.2.0, release oficial09/09/2026, Apache2.0, sem dependências; pacote oficial Gallery com SHA512 base64 u9nl8XG2uMv86c1fQYOsnKcfs8acGWTWuhxyjIm0DqLdq5vR/q9dzPqrNf0rZ36gzXcF3yCs0kH53FjQ+fsT6A== obtido da metadata oficial, fixado em infra/quality/pester-baseline.json antes de resolver. Download/extracão/import somente em .local, sem Install-Module global ou autoload de módulos pessoais. Medição não muda a meta do gate. Fontes: https://www.powershellgallery.com/packages/Pester/6.2.0 e https://pester.dev/docs/usage/code-coverage ; formato https://docs.sonarsource.com/sonarqube-server/analyzing-source-code/test-coverage/generic-test-data .

Pester executou os50 controles sem Docker/rede;141 comandos analisados,90,78% executados,71/72linhas. Wrapper Kube extraído sem mudar política para fonte física instrumentável; testes carregam o mesmo arquivo, em vez da cópia AST sem origem. Só esses dois helpers são medidos neste recorte; não alegar cobertura de todos os scripts. XML Cobertura original preservado; conversão genérica mantém hits/linhas descobertas e não inventa branches. TDD do preparador: red por ausência do XML genérico após main; green9 métodos, com14 casos de recusa e caminhos Windows/Linux. Preparador Python97% no controle focado (inclui código anterior). Controle dos downloads HTTPS3métodos verde. Nova análise/gates e repetição Kubernetes do head final ainda necessários.

PR227 integrada emac94cb7 após6 checks verdes no headb4b2c21, árvore de merge idêntica e sem revisões/threads pendentes. Kubernetes42124544611/job127585441746 repetiu startup, mesma UID do Secret, PVCs/migrations/exchanges, resultados/replays e recuperação causal. Sonar42124544678/job127585243856 importou o XML genérico de72linhas em2arquivos e passou gate/new_coverage93,5%, ignoredConditions:false;544/340 Java e50 Angular verdes, sem skips. Estes93,5% são do delta da PR, não do projeto inteiro. Três IDs YAML aguardam reanálise main antes de confirmar encerramento automático.

### 9.161 Aquisição de pacotes sem redirecionamentos

S11/AaGsF8vlDE2kr22yY43e: revisão de arquivo/caminho confirmou origem HTTPS fixa Debian/Ubuntu, pool/main, caracteres restritos, sem segmento '..', pacote/versão/arquitetura e limite2MiB/hash fixados antes do download. Mesmo assim urllib padrão seguia redirects para HTTP; esse comportamento merece correção independente da classificação estática. As10 URLs oficiais exatas responderam HEAD200 sem redirect e com Content-Length esperado em05/11/22:12UTC, sem baixar corpos/instalar. Isso não revalida hashes de corpos ou libera o core.

Refactor inicial de urlopen para build_opener().open preservou a política padrão; TDD no download real: cinco reds em301/302/303/307/308 observaram6 requisições HTTP loopback por cenário, em vez de0. Handler explícito agora recusa redirects antes de alcançar o destino; hash, tamanho/readlimit, timeout60s e persistência só após validação preservados. Sem dependência nova ou alteração dos lockfiles. Novos testes substituem somente leitura do lockfile e transporte HTTP inicial, preservando package_baseline/validate_packages reais. Resposta HTTPS inicial é fixture explícita, sem TLS desabilitado nem conexão externa; alvo HTTP real somente127.0.0.1, encerrado no finally. Não chamar isso de teste completo TLS ou allowlist do runner.

Green4 métodos: cinco redirects recusados/zero hits/nenhum arquivo inválido; downloads diretos dos dois planos e manifesto; divergências de tamanho/hash sem gravação;24 caminhos de lockfile inválidos antes de HTTP. Suíte da pesquisa75 testes verdes no Windows com1skip POSIX esperado; exige LinuxCI real. Controle focado mede37% do core_ci inteiro, pois operações Docker/scan/contenção restantes não são executadas localmente; não extrapolar cobertura do download para esse código. CI dos dois perfis e gate/reanálise ainda pendentes. Nenhuma classificação adicional False positive, exclusão de fonte ou liberação da sandbox.

Primeiros perfis42127137922/42127137870:75 controles Linux passaram sem skips, mas inventário bloqueou antes da aquisição de pacotes. `ubuntu-latest` já seleciona Ubuntu26.04/runner20261101.186.1; recusa genérica não isolava a condição. Guard extraído sem mudar critérios; teste red exigiu diagnóstico booleano, green preservou aceitação válida e recusa dos4 casos divergentes, sem Config/env/IDs brutos na mensagem. Repetições42127744842/42127744529 confirmaram77 testes verdes e sameId=False/linux=True/amd64=True/noVolumes=True em ambos os perfis. Consulta somente metadata dos índices OCI oficiais confirmou os mesmos manifests AMD64 fixados nas duas baselines; nenhum corpo/imagem baixado localmente.

Experimento seguinte, baseline registrada antes de executar: fixar os dois runners da pesquisa em ubuntu-24.04, como as provas atuais Compose/Kubernetes, em vez do alias móvel. Mantém imagem/index/manifest de origem e comparação exata de IDs; nenhum guard afrouxado. O diagnóstico sugere semântica de identidade diferente do backend Docker no runner26, mas não foi feita inspeção integral do daemon nem há prova de suporte26. Repetir inventário/construção/scan/controles nos dois perfis; não atribuir êxito do download a testes que pararam antes dele.

Comparação concluída: Core42127950959 e Noble42127950647 passaram no host24.04, incluindo aquisição oficial, construção, scan e controles; guards de identidade preservados. Sonar42127950821 bloqueou Security/new_rating3 apesar de cobertura91,7% e testes verdes: novo ID AaGuChsxsRViZ_IuBkne mantém S7044 sobre URL proveniente do lockfile. Não encerrar manualmente nem reduzir gate. Incremento adicional elimina essa entrada da URL de rede:10 URLs literais revisadas por perfil, todas conferidas contra o lockfile antes de qualquer HTTP. Alteração legítima de pacote exige revisar os dois registros; hashes/tamanho continuam no lockfile. TDD: dois reds observaram acesso HTTP para caminho sintaticamente válido mas não aprovado; green78 testes Windows/1skip POSIX, incluindo recusa antes de HTTP nos dois planos. Nova execução completa/reanálise pendentes.

PR228 integrada em648e785 após5 checks verdes no headdb1de7e, sem revisões/threads pendentes e árvore de merge idêntica. Core42249148537 e Noble42249148550 passaram; Sonar42249148425/job127999230910 passou544/340 Java e50 Angular, importou72linhas PowerShell e aprovou gate/new_coverage96,3%, ignoredConditions:false. ID S7044 AaGuChsxsRViZ_IuBkne CLOSED/FIXED na PR, sem resolução manual; confirmar no próximo main. S12-S14 já CLOSED/FIXED em mainac94cb7. Preservar avisos, demais achados, relatório histórico e pesquisa não liberada.

### 9.162 Prova nativa ARM64 das imagens

Necessidade concreta: preparar compatibilidade para a VM Oracle A1 candidata, sem afirmar implantação. O workflow de imagens passa a usar matriz de runners padrão ubuntu-24.04/amd64 e ubuntu-24.04-arm/arm64, com fail-fast:false e mesmo teste ImagensCredPayE2E nas duas. Mantém nome do check AMD64, imagens/digests, versões, flags e critérios. Antes do smoke, exige uname nativo correto e linux/arquitetura nas imagens dos dois apps, PostgreSQL e RabbitMQ. Infra é puxada explicitamente para a arquitetura esperada; nenhum setup QEMU, Buildx privilegiado, instalação global ou dependência nova. Runtime, daemon e runner seguem confiáveis; não é AI-Jail/allowlist de egress.

Baseline conferida antes do CI: runners padrão ARM são gratuitos no repositório público, conforme https://docs.github.com/en/actions/how-tos/write-workflows/choose-where-workflows-run/choose-the-runner-for-a-job . Metadados dos três índices aprovados já contêm ARM64; execução real ainda pendente. Configuração operacional não recebe red artificial: build/smoke CI é obrigatório. Aceite deste slice: startup, UID/mounts/health, filas quorum/consumidores, dois resultados e replay reais em ARM64 e AMD64. Não prova ainda sessão/contas, recuperação Compose/Kubernetes, inventário ARM64 ou destino Oracle. Sem implantação, conta ou gasto externo.

PR230 integrada em2078d39 após5 checks verdes no head147df58, árvore de merge idêntica e sem revisões/threads pendentes. Images42270482446: ARM64/job128073431537 executou1 teste/67,07s, AMD64/job128073432037 executou1/71,53s, sem falhas/erros/skips. Guard de uname e arquitetura das quatro imagens passou; os logs confirmam apps UID10001/mounts0/privilegedfalse/healthUP, quorum4, ACK/prefetch10/1, bancos próprios, APROVADA/REJEITADA, duas outboxes/histórico único e replay estável. Versões de curl/libcurl/OpenSSL/libssl/zlib esperadas passaram nas duas arquiteturas. Não é benchmark entre máquinas ou scan de vulnerabilidades. Sonar42270482293/job128073431616 passou o gate; resposta da PR não contém condição new_coverage, sem percentual atribuído. S11 original confirmado CLOSED/FIXED em main. Próximo aceite é inventário ARM64 explícito, seguido de sessão/contas e configuração externa revisável.

### 9.163 Inventário nativo ARM64 com perfil explícito

Necessidade: fluxo ARM64 provado em9.162 ainda não demonstra o inventário dos JARs/imagens dessa arquitetura. Matriz de runners nativos padrão ubuntu-24.04 e ubuntu-24.04-arm, mesmas quatro varreduras e versões. Perfil ExpectedArchitecture em scan/report, defaultamd64 e enumamd64/arm64; identidades dos manifestos e metadata do scanner devem corresponder ao perfil escolhido. Não aceitar automaticamente a arquitetura recebida no relatório. Artefato AMD64 conserva nome anterior; ARM64 recebe sufixo próprio; campos selecionados/achados preservados. Nenhuma implantação ou aceite de vulnerabilidade.

Baseline antes de baixar/executar variante: Trivy0.75.0 Linux-ARM64.tar.gz, SHA256 a1ee9f6ffb7d112b64ff726a2a0717c21175c1114361391f4a132956751a13b3, obtido do campo digest do asset oficial em https://api.github.com/repos/aquasecurity/trivy/releases/tags/v0.75.0 . AMD64 mantém c6e65abddb348e25f10549df887045629cf28cc72453cd1c63acb717316b3f3f. Mesma ferramenta já aprovada, sem instalação global; HTTPS inicial/redirects e checksum antes da extração. Runner, publicador e bases continuam confiáveis; bases não congeladas pelo pin do binário.

TDD: parâmetro introduzido sem mudar guard; fixture ARM64 válida falhou na identidade antes de publicar. Green13 controles preservam9cenários anteriores, aceitam ARM64 explícito e recusam manifesto cruzado nos dois perfis e scan AMD64 com manifesto ARM64. Findings sintéticos HIGH e exclusão de ambiente verificados nos dois perfis. Preparador XML teve2reds por nova fonte ainda não autorizada;9 métodos verdes depois de mapear report.ps1. Pester real:2 testes executam50+13 controles,305comandos analisados/95,74% cobertos; XML genérico mapeia as3fontes, sem hits inventados. São fixtures locais, sem Docker/scanner/rede. CI real e triagem ainda pendentes.

Primeiro Inventory42279661421: jobs128105016996/ARM64 e128105017422/AMD64 passaram os quatro alvos por perfil. Artefatos13535196638/10627bytes/SHA6971c947f3cb7a02f0197f1c81c35b768997a4b64d305a56a9153c43c62d1c70 e13535395252/10777bytes/SHA6356c9e15850faf6e323ee305488b141cf074c6855527e9f907dbf0208bf610e baixados e hash conferido; ZIP6nomes/tipos/tamanhos/UTF8/esquema/arquitetura/identidades/contagens e Gitleaks0 sobre selecionados. Checkout5d6a82ac6a3855d0ac79315edef619ad62c8731f é o merge de teste do headf50ce95. JARs111/107pacotes têm H0/C0/M3; imagens247/243 têm H2/C0/M30/L4 em ambas arquiteturas. Um único ID HIGH/CVE-2026-109518 em apt e libapt-pkg6.0t64, instalado2.8.3/correção2.8.4ubuntu0.1. Ver TRIAGE; bloqueia publicação, sem supressão. DBs06/11: VulnerabilityDB12:55:02UTC, JavaDB01:10:43UTC. Metadados/JAR hashes selecionados não revalidam bytes originais dos JARs/imagens; nenhum Docker local.

Sonar42279661407/job128105016946 aprovou544/340 Java e Angular, mas bloqueou new_coverage75%<80, sem novos issues: controlador scan.ps1 não era medido. Acrescentados três testes que executam o controlador real e substituem somente resolução da raiz e CLI do scanner, via processo offline próprio. Primeiro teste falhou por saída relativa resolvida contra o diretório do processo, divergente do Push-Location PowerShell; correção usa saída/summary absolutos derivados da raiz. Green5 testes Pester/350comandos/94,57% cobertos, incluindo50+13 controles e três jornadas do controlador (ARM64, perfil incorreto, exit7). Fixture e sumário limitados a pastas próprias em .local; PSNoProfile, sem Docker/rede. Conversor importa4fontes medidas;9 métodos Python verdes. Novo CI/gate exigidos; não diminuir meta ou excluir scan.ps1.

Fechamento9.163: PR232 integrada eme668a8b após5 checks verdes no head1e1078f, árvore de merge idêntica e sem revisão/thread pendente. Inventory42282534051 passou nas duas arquiteturas, mantendo pacotes/contagens/CVEAPT. Artefatos finais AMD6413536026697/10687bytes/SHA46b7936743233b0e49ac90996c897e7ba9e64adced18e368a404aae45bcb5077 e ARM6413536216236/10762bytes/SHA1c2ed4059940d0f63efd1bf0681063ba5bd1d4f0bb45ecf5eff0c6aced277ee5 revisados com os mesmos controles e Gitleaks0; checkout2c196d108a6dbf5c4aa9c77734ee9a4a7b1bcb95. VulnerabilityDB06/11/18:59:52UTC e JavaDB06/11/01:10:43UTC. Sonar42282533959/job128114925327 aprovou544/340 Java, frontend e5 testes Pester, importou160linhas/4fontes e passou new_coverage100% somente do delta, ignoredConditions:false. CVEAPT segue bloqueador externo; merge não aceita o runtime para publicação.

### 9.164 Contrato de sessão em Java/PostgreSQL nativos

Slice operacional: acrescentar SessaoDemoHttpTest existente às duas pernas da matriz de imagens, depois do fluxo nas imagens. Seis cenários HTTP reais, aplicação Spring Boot em porta aleatória/127.0.0.1 e PostgreSQL Testcontainers pinado: limites de token/login/criação/consulta, autenticação, autorização por conta, idempotência, renovação de sessão/CSRF e logout isolado. Sem alteração de comportamento ou dependência nova; executar cenários existentes nas duas arquiteturas não recebe red artificial. Mantém digests, guard de arquitetura e timeout.

Aceite pendente: seis testes sem skips nas duas arquiteturas, com fluxo anterior verde. O teste executa a aplicação pelo classpath Maven, não pelo JAR no container. Não comprova HTTPS/cookieSecure, expiração temporal, navegador ARM64 ou configuração do destino; expiração não foi acrescentada implicitamente ao recorte. Publicação continua bloqueada pelo APT e demais aceites externos.

Fechamento9.164: PR233/c29af390 integrada após5 checks verdes no head8779c1a, árvore de merge idêntica e sem reviews/threads pendentes. Images42284816124: ARMjob128122776607 com fluxo1teste/61,09s e sessão6/11,25s; AMDjob128122776908 com fluxo1/61,60s e sessão6/11,91s; zero falhas/erros/skips. Sonar42284816282/job128122776685 passou o gate, importou160linhas PowerShell/4fontes e manteve544/340 Java verdes. Não atribuir cobertura percentual global a esse gate. HTTPS/cookieSecure e expiração temporal continuam separados.

### 9.165 Fronteira candidata da demonstração pública

Objetivo/aceite: preparar módulo de entrada com rotas explícitas, origem HTTPS configurada, preservação de sessão/CSRF/chave/decimal e recusa de redirects/rotas administrativas, com testes e cobertura reais. Arquivos: frontend/edge, configurações TypeScript/Vitest, exemplo Wrangler, scripts npm, ingestão LCOV e workflows de qualidade. Sem nova dependência: reutiliza Node24/TS6/Vitest5/V8 já fixados; não instala Wrangler, cria conta ou executa deploy. Skill do frontend aplicada para preservar contrato; interface Angular não alterada.

Red: worker inicial fechado503 fez o primeiro encaminhamento falhar503≠200; conjunto seguinte57testes/44falhas por comportamento,13casos de configuração já fechados. Green57. Revisão acrescentou cache upstream: red request.cache=default≠no-store, corrigido com opção suportada pelo Workers. Tipos encontraram duas uniões de headers com undefined no teste, corrigidas por arrays Record explícitos; não contam como red. Mais casos de leitura lenta/timeout, assets e metadados de resposta:60verdes,112/112linhas V8,141/141statements,120/121branches,17/18funções. Não representa cobertura global ou execução no Workers.

Política: quatro rotas do shell; API somente GETtoken/sessão/UUID e POSTlogin/logout/criação, sem query; POSTexige Origin exata e cross-site é recusado. Origem exige HTTPS/DNS sem auth/path/query/fragmento/porta alternativa/self; é configuração confiável, não allowlist de egress. Cabeçalhos permitidos explícitos; apenas JSESSIONID do cliente, cookie de retorno Secure/HttpOnly/Path=/SameSite=Lax/host-only, sem reescrita. Bytes monetários não são parseados. Orçamento7s para entrada/fetch/resposta,8KiBentrada/32KiBsaída; redirects/Location externos recusados. API sem cache e erros fixos sem log sensível. Exemplo serve somente dist/browser, worker antes de cada requisição, sem fallback genérico; todas as chamadas contam na franquia Workers.

LCOV do módulo em frontend/coverage/edge é obrigatório no preparo do Sonar, validado contra a única fonte física edge/worker.ts e normalizado sem inventar hits. Red do importador: caminho edge recusado e projeção ausente; green10métodos com preservação de hits/recusa de ausência, fonte divergente e duplicação. Frontend e Sonar CI executarão tipos/testes separados. Testes controlam fetch/assets na fronteira usando Request/Response/Streams reais do Node; não comprovam runtime Workers, TLS, cookie no navegador ou limites/retenção no destino. Publicação segue bloqueada pelo APT e aceites externos. CI/gate e revisão finais pendentes.

Revisão de transporte: novos reds demonstraram Accept-Encoding ausente e gzip devolvido200; mínimo green pede identity e recusa codificação inesperada com502. Conjunto61verdes,113/113linhas e142/142statements V8,122/123branches e17/18funções. Build de produção passa a usar nomes com hash para não reutilizar a mesma URL de JS/CSS entre versões; não afeta a configuração do dev server. Nenhum novo pacote resolvido.

Revisão de query vazia:3reds para API com`?` e origem com`?`/`#` vazios, anteriormente aceitos por URL.search/hash vazios; guard usa delimitador na URL canônica. Green64. Refatoração com o mesmo comportamento separou validação de payload, resposta de API e assets:64verdes,117/117linhas/146statements,123/124branches e20/21funções. Tipos edge/Angular,50Angular e2workers decimais passaram; build production,contas de350,38kB gerou main-PMWI4ZF7.js/styles-U4SS4QOF.css. Importador10testes verde. Modelo JSON inspecionado com destino vazio e publicação desabilitada; execução Workers e teste manual desse proxy continuam pendentes.

Revisão de assets: `//other/main.js` era aceito200 pelo binding controlado e podia alterar a authority construída por new URL; teste red200≠404, mínimo recusa dupla barra antes de chamar assets. O primeiro candidato com hostname pontuado já era recusado pela expressão de extensão e não contou como red. Não houve fetch externo ou exploração demonstrada no runtime Workers. Teste65 acrescentado. npm audit local reportou0 vulnerabilidades.

Fechamento9.165: PR234/02cbeea integrada após7checks verdes no heada836411, árvore testada idêntica e sem reviews/threads pendentes. Frontend42289023753/job128137267913 confirmou50Angular/65edge, cobertura edge100%linhas/99,2%branches e audit0. Compose42289024381/job128137464624 confirmou recuperação causal dos2publicadores e8jornadas reais (6console/2contas), sem falha/skip/erro; diagnósticos Linux/Windows verdes. Sonar42289023700/job128137268256 importou ambos LCOV e passou gate new_coverage99,6%, ratingsA/duplicação0 e ignoredConditions:false. Percentual é do delta. Avisos conhecidos de UTF-8 em referências binárias, confiançaGPG e dicionárioPLSQL continuam preservados; falhas de concorrência/listener esperadas nos testes não alteraram os544/340 Java verdes. Não comprova Workers/HTTPS público.

### 9.166 Patch de segurança do broker na linha4.3

Objetivo/aceite: substituir o pin oficial RabbitMQ4.3.5 por4.3.7 em Compose, kind, cache/aliases e Testcontainers, conservando todos os guards e comprovando versão/arquitetura nativa, quorum/políticas, ACK, persistência, replay e recuperação nos ensaios existentes. Alteração operacional de dependência na mesma linha, sem red artificial de negócio; cenários reais existentes continuam obrigatórios. Não executar Docker local nem tocar volumes do usuário. Risco: mudança do runtime Erlang/Alpine e comportamento do broker; testes/scan do destino não são dispensados, e os ensaios de baseline nova não comprovam upgrade de um volume antigo4.3.5 ou downgrade seguro.

Baseline registrada antes de pull: `rabbitmq:4.3.7-management-alpine@sha256:eb338b3fc8f5c251028c0022ac0de3fe1db2d599d1c6a08b45898f756f248881`, metadataDockerHub06/11/14:53UTC, AMD64de0d0aadd78c3cb9cf94a6acf5651e170dc35d2130a66b3594504fb9e7be3373 e ARM64728e54184d22a4116a9aa4a8ef2061544d96e5f443a02bd7847e95d2e247d712. Avisos vendor/condições e lacunas em infra/security/TRIAGE.md. Não executar PoC, instalar pacote manual ou afirmar inventário do broker a partir dos4alvos de aplicativo. APT permanece bloqueador; nenhuma vulnerabilidade aceita.

Pins/aliases sincronizados em20fontes ativas; referências históricas Markdown preservadas. ImagesE2E passa a exigir rabbitmqctl version=4.3.7 no broker real, em cada arquitetura. Preflight local sem Docker: safety78/lifecycle31/archive16/diagnosticownership33/diagnosticlifecycle11 controles offline verdes. Maven verify offline dos2módulos passou compilação/Checkstyle,29,382s/26,160s, com testes explicitamente skipped; não contar como execução de suíte. Logs próprios em .local/security/rabbit-*-preflight.log. Diff/consistência do pin passaram. CI, versão efetiva e ensaios reais ainda pendentes.

Fechamento9.166: PR235 integrada em17581d5512adb46581f6fd89d84659f281856c76 após16checks verdes no head8d4f3c7, árvore de merge idêntica e sem reviews/threads pendentes. Images42291644843 confirmou broker=4.3.7 em AMDjob128146301935 e ARMjob128146302191; fluxo1/69,88s e1/59,46s, sessão6/13,10s e6/11,12s, sem falha/erro/skip. Kubernetes42291644896/job128146511774 preservou PVCs/PVs/exchanges após recriação e concluiu recuperação causal; Compose42291644892/job128146447244 preservou3volumes e confirmou2publicadores/8jornadas reais. Sonar42291644923/job128146301904 passou544/340Java e gate. Inventory42291644909 manteve HIGHAPT2porimagem e3MEDIUMporJAR nas2arquiteturas; não inclui a imagem do broker. Versão corrigida do broker não declara a pilha sem vulnerabilidades ou autoriza publicação.

### 9.167 Cliente AMQP e alinhamento do runtime Netty

Objetivo: corrigir os3MEDIUM do cliente5.34.0 preservando semântica AMQP, outboxes e recuperação. Candidata5.37.0, com Netty4.2.18.Final alinhado ao POM publicado; Boot4.0.8 gerenciaria4.2.17, portanto a propriedade explícita evita rebaixamento dessa baseline. Mesmas linhas5.x/4.2, sem novo framework ou transporte. Artefatos/licenças já usados: cliente AL2/GPL2/MPL2 e NettyApache2. SHA256 oficiais dos12JARs em infra/security/java-runtime-baseline.json, obtidos no MavenCentral antes da resolução binária; Java8target do cliente compatível com21. Fonte release https://github.com/rabbitmq/rabbitmq-java-client/releases/tag/v5.37.0 . Mudança de preferência TLS1.3 do cliente exige preservar testes e não afirma TLS externo validado.

Avisos vendor: GHSA-cqgh-8p3p-mx4m/106121 indica5.37.0, diferente do Fixed5.36.1 no inventário; GHSA-7822-rcf6-97fx/106122 corrige shortstr em5.36.0; GHSA-h6w7-qmcm-q6xr/106123 corrige exposição de URI em5.35.0. Preservar divergência, sem aceitar ausência de uso como waiver. Primeiro teste usa URI e credenciais explicitamente fictícias/host.invalid, sem rede, e exige que exceção/causas não as exponham. Não executa PoC de consumo de memória ou rede. Arquivos previstos:2POMs, teste focado, baseline/verificador de JAR e qualidade/CI correspondente. Riscos: dependências transitivas/TLS/compatibilidade; exigir comparação do pacote, suíte completa, flow/Compose/kind e scans nativos.

APT reconsultado07/11: tags21.0.13_9-jre-noble e21-jre-noble ainda apontam0eda5830/metadata01Nov; listagem21.0.13 não revelou outra JRE/Noble. AvisoUbuntu continua Fixed2.8.4ubuntu0.1, sem prova instalada nessa imagem. Bloqueio preservado, sem alteração manual de pacotes ou aceite. Inventário de infraestrutura e execução Workers/HTTPS/retenção seguem na fila aprovada.

TDD local: ConfiguracaoClienteRabbitTest com5.34.0 falhou1/1 em22,004s, mostrando a URI fictícia no erro e na causa; mesmo teste com5.37.0 passou1/0 em18,272s, Checkstyle0. Verificador stdlib Python teve red do pacote válido enquanto fechado; revisão descobriu que duas versões do mesmo componente eram aceitas quando ambas estavam na baseline, red por ValueError ausente e green por unicidade group/artifact.5métodos/19cenários com ZIPs fictícios, limites e hashes; conjunto infra/security8testes verde, cobertura real93% do verificador. Os dois JARs reais foram comparados com os12SHA256 publicados e passaram; pacote antigo do processador foi recusado antes do rebuild. Verify offline do processador passou com testes explicitamente skipped/15,385s. Images/Inventory/Sonar passam a exigir a baseline física dos dois pacotes. Nenhum teste com rede/Docker local; suítes e scans CI ainda pendentes. Logs próprios client-red/green/processamento-package em .local/security.

Fechamento9.167: PR237/9d2cd92 integrada após16checks verdes no head21d2f45, árvore de merge idêntica e sem reviews/threads pendentes. Sonar42402647998/job128493566868 confirmou545/340Java,2pacotes com12SHA cada e gate new_coverage93%, ignoredConditions:false. Inventory42402648097: AMDjob128493567474/ARMjob128493567209 com112/108pacotes porJAR,248/244porimagem; JARs sem achados e imagens HIGH2/MEDIUM27/LOW4, sem exclusões. Os3MEDIUM106121/122/123 desapareceram dos4alvos/2arquiteturas; APT preservado. ZIPs selecionados AMD13586750073/10577bytes/SHA4cebf770b7fda7c3ab98b0a602bf8ee93f5bfea00dc6070f41bb1c5e2b0c30ea e ARM13586251895/10667bytes/SHA90a83fd49efdd588df1f2d824c84858415a7c80f5f13a9477d6bb8ac9d7c3ad6 revisados em .local/security/client-review, checkoutb2f2212e4faed6a46019be3eaf013f5bb2fab6c9. Identidade adicional org.jctools:jctools-core-jdk11/4.0.7 está embutida no netty-common cujoSHAfoi conferido; metadataPomProperties dos2JCTools presente, core4.0.6→4.0.7, Apache2. Sem novo JARexterno dessa família ou perda de pacote. Não alegar multi-release a partir só dessa metadata. Git avisou LF→CRLF para4fontes novas; conteúdo commitado e checks permaneceram válidos.

### 9.168 Inventário de infraestrutura e base candidata

Objetivo: scan nativo PostgreSQL/RabbitMQ, mantendo os4alvos de app, e avaliar uma base oficial alternativa para o APT. Novo relatório separado preserva pacotes/achados, valida checkout, scanner/DB, fonte pinada, ID/OS/arquitetura e versão observada, sem publicar Env/configuração. PostgreSQL exige pacote do servidor reconhecido; RabbitMQ/Erlang recebem versão observada e revisão vendor explícita, sem inventar identificação pelo scanner. Artefato separado não altera o contrato histórico dos6arquivos do inventário de apps. TDD de projeção/recusa antes de implementar; comandos Docker apenas no runner CI, com usuário não-root, rede none, capabilitiesdrop e sem mounts de host nas consultas.

Baseline antes de pull: PostgreSQL051f7b7b/RabbitMQeb338b3f já aprovados; candidata oficial eclipse-temurin21.0.13_9-jre-ubi9-minimal@sha256:dfbc27ed32356db3df8bd34d8f9a9f6b296d2faf9f48f7a817d051f3f1850d5a, metadata06Nov11:15UTC, AMD82e1c8ac5fba676ffab4e8a968f348e67820b5197b7e3d86d25c9cf72d646e56 e ARM00e1fda1cacc629159c1ca02b57954d8b78efd068bf2c0d0d3de67d3629ec42c. Mantém Java21/Temurin e muda a distribuição paraUBI9 só na avaliação; produção continuaNoble. Verificar Java/curl/ausênciaAPT e todos os achados, sem instalar/remover pacotes ou aprovar automaticamente. Scan de base não comprova apps, TLS, compatibilidade ou aceite da distribuição. Plano em infrastructure-baseline.json. Sem dependência de scanner nova, conta, deploy ou alteração de volumes locais.

TDD local: projeção fechada gerou3reds para dados válidos/AMD64/ARM64 e candidatura não promovida. Green6métodos, com17recusas de entrada,4debaseline, preservação dos achados/Envexcluído, JSONduplicado/missing e escrita apenas apósvalidar. Conjunto infra/security14testes, cobertura real92% do projetor; não é scan real. Workflow reutiliza Trivy0.75/DBs verificadas e publica artefato separado após conferir fontes/ID/arquitetura/OS/pacotes/versões; artefato antigo dos apps é publicado antes da etapa adicional para preservar sua disponibilidade numa falha da infraestrutura. Compatibilidade candidata é evidência (curl/APT), não dispensa de vulnerabilidade. CI real e triagem ainda pendentes.

Resultado inicial9.168: Inventory42405230267 passou nas2arquiteturas. ZIPinfraAMD13587047409/16487bytes/SHAd7b022bbf96a10b429f15c4dfc261f75f1574b8a84c4c41b0b81f7d38e6b55c9 e ARM13587356755/16489bytes/SHAd88ba1bec36632c82c4bee73dda260a80fb38ac326b13ae426f397978665ec6e, checkoutdbbe4575dd4c3fb2a4a026b73e62b41149695f8a, tamanho/hash/lista3arquivos/identidades conferidos. Seleção local em .local/security/infrastructure-review. PostgreSQL17.11/148pacotes: CRITICAL16(7IDs)/HIGH99/MEDIUM245/LOW181/UNKNOWN8 em cada arquitetura; priorizar reconstrução oficial17/Bookworm sem tocar volumes locais. Rabbit4.3.7/OTP27.3.4.19/30pacotes: CRITICAL0/HIGH0/MEDIUM1(zlib). UBI9/JRE21.0.13/149pacotes: CRITICAL0/HIGH18/MEDIUM209/LOW190, curl presente/APT ausente; candidata recusada, sem promoção. Triagem/limites em TRIAGE.md. Fonte https://security-tracker.debian.org/tracker/CVE-2023-45853 observa contrib/minizip não construído emBookworm; preservar divergência contextual sem reclassificar/suprimir automaticamente. Fontes https://security-tracker.debian.org/tracker/CVE-2025-7458 e https://security-tracker.debian.org/tracker/CVE-2026-6653 continuam sem correçãoBookworm nesses avisos; rebuild não deve ser anunciado como solução completa antes do scan.

Gate inicial9.168 falhou em new_security_rating=C, cobertura92,3%/duplicação0/ignoredConditions:false. QuatroS8707 no writer: argumentos CLI permitiam destino sem confinamento. TDD novo:2reds reais por gravar fora de.local/security e sobrescrever sentinel próprio. Green fixa entrada/saída CLI, resolve/cerca caminhos, verifica todos os destinos antes de gravar e usa criação exclusiva. Teste de symlink externo limitado a diretórios fictícios próprios; Windows recusou criar o link,1skip local explícito, CI Linux deve executar. Conjunto17testes/1skip, cobertura real94% do projetor, sem mudança no gate ou resolução manual dos alertas. Não promete resistência a modificação concorrente do workspace por outro processo hostil. Nova análise/scans pendentes.

Fechamento9.168: PR238/dbf718f integrada após5checks verdes no headaa5c594, árvore de merge idêntica e sem reviews/threads pendentes. Sonar42406680640/job128505771300:545/340Java sem falhas/erros/skips,17Python sem skips no Linux, gate94,1% do delta/ignoredConditions:false/securityA, zero vulnerabilidades abertas no recortePR. Os4S8707 desapareceram após correção, sem classificar manualmente. Inventory42406680634/AMD128505772067/ARM128505771347 repetiu contagens e executou9testes do projetor sem skips. ZIPs finais AMD13587697853/16486bytes/SHA8041ee34e01c20271f50f3833357bef9899d93aab83d19df89599f5ae366ab3b e ARM13587990859/16487bytes/SHA90f8a13420bb4af41aa66fa990b0d5fc385525b157272ace80e7d4c70e13032e revisados por tamanho/hash/lista3membros/checkout91ef0a353a31e28e6cd8b2700bbf6e7dbc4396a4 e arquitetura. Artefatos locais final-amd64/arm64.zip em .local/security/infrastructure-review. Triagem continua bloqueando banco/APT; gate de código não aceita achados de imagem.

### 9.169 Reconstrução oficial PostgreSQL e avaliação UBI10

Objetivo: reduzir achados do banco preservando PostgreSQL17.11, DebianBookworm/glibc, caminho dos dados e contratos, e comparar uma base oficial diferente após recusarUBI9. Baseline consultada07Nov antes de qualquer pull: postgres17.11-bookworm índice sha256:665dc7b37ac52a17e298511414c21d23ffa4e6a6ef6225b3e5d59c7afb35e994, metadata05Nov10:12UTC, AMD73bedc9eaa0121b92b9b26bb52e5141b3f6f37479c7ef913c0160455763ca80a/ARM9da3effe923ca751b92343f54bb9a90674895c52975e0bd10efd568d6be49b21. CandidataJRE21.0.13_9-ubi10-minimal índice sha256:6be4b394b6e718bcebce12a579576ea82f9a5bffed0e7bd7445ea1ba416c260a, metadata06Nov11:15UTC, AMD78f8ad06086ba73403a8e52515766af94276c6028b86098f78c1a6fe8d38dfb4/ARM365beff2a59a5e56f5cf818cc05cb5e4b3a4ab4a9dd3692b561cdf6ba4d5c37f. Fontes oficiais DockerHub/library e Dockerfiles docker-library/postgres/17/bookworm e adoptium/containers/21/jre/ubi. A candidata continua base-only; apps permanecemNoble até scan/compatibilidade completos.

Arquivos previstos: pins ativos do banco em fixtures/Compose/kind/workflows, baseline e perfil candidato do inventário. Riscos: pacotes antigos podem continuar vulneráveis, inclusive sqlite/libxml sem fixBookworm nos avisos consultados; reconstrução não será chamada de correção completa antes do scan. Não mudar libc/locale, dados/volumes locais ou fazer aptupgrade próprio. Configuração operacional não recebe red artificial; preservar testes funcionais, cache/identidade/guards e exigir suítes completas, scans nativos e persistência/recuperação CI. Sem nova dependência de ferramenta, conta, deploy ou aceite implícito.

Revisão vendor complementar do OTP27.3.4.19 observado: avisos https://github.com/erlang/otp/security/advisories/GHSA-m5mh-q53w-67jq e GHSA-2g23-cgjh-34gq indicam patch27.3.4.19; GHSA-rgxr-4g4w-j875/CRITICAL e GHSA-qhcm-px9c-rvfh indicam27.3.4.18. O primeiro endpoint oficial listou73avisos e foram selecionados metadados em .local/security/vendor-review/otp-advisories.json; isso não afirma revisão exaustiva de todas as condições/plugin/versões de aplicaçãoOTP nem substitui o inventárioOS. Sem PoC ou exposição de broker.

Verificação local9.169:17Python verdes com1skip de symlink por permissãoWindows, preservado paraLinux;5scripts PowerShell próprios passaram arquivoTAR16/segurança78/ciclo31/propriedade33/ciclo diagnóstico11 controles/cenários. Comandos de daemon fictícios, arquivos reais apenas nas fixtures próprias; nenhum Docker acessado. Pins ativos42arquivos alinhados, nomes/guards do cache mantidos, somente referências de imagem/perfil candidato mudam. Diff-check passou; suíte/scans/persistência reais CI ainda pendentes.

Resultado intermediário9.169: Inventory42408022831 no head945faa7/checkouta86d690bfa5e0341e24ad61ae11fb96e9003c804: PostgreSQL17.11/Bookworm148pacotes caiu deCRITICAL16/HIGH99 paraCRITICAL4/HIGH75 em ambas arquiteturas. Os4restantes são SQLite2025-7458, libxml2026-6653, zlib2023-45853 e Go2025-68121(v1.24.6). Sem aceite residual. Rabbit30pacotes manteveHIGH0/CRITICAL0; candidataUBI10/JRE21.0.13/154pacotes HIGH0/CRITICAL0, curl presente/APT ausente. ZIPAMD13587778387/10938bytes/SHA30def695d22e9be3eccaa6dc5828594a553a4e8ce4add28f235777e65813cf25 conferido por tamanho/hash/3membros/checkout/arquitetura; ARM13587912884/10947bytes/SHA14de910754b8a4219edab76c2066ebfb04b20ede373fa2866417a79f8560c4f1 listado, contagens em logjob128509849774, sem revisão local doZIPARM neste corte.

Decisão após esse resultado: candidataUBI10 passa aos Dockerfiles de teste, mantendoJava21/UID10001/mounts0, sem pacotes adicionados/removidos. Só integrar após scans completos dos4alvos, fluxo/sessão/recuperação e gate. Smoke verifica porRPM as versõesOpenSSL3.5.8/curl8.12.1/zlib-ng-compat2.2.3 e ausênciaAPT; ainda não comprova HTTPS público. Red/green adicional mostrou que tipoOS divergente era aceito; guard agora exige família e tipoRedHat, recusando perfilUbuntu e tipo não revisado. Outro red mostrou perda de Release/Epoch nos dois projetores; campos agora preservados, inclusiveEpoch0. ControlesPS15 verdes,19Python com1skipWindows/cobertura projetor94%, Pester5/0skips/94,65% de355comandos em4fontes. Test-compile/verify offlineJava passou14,031s com testes explicitamente skipped; não substitui smokeCI. Logs locais runtime-os-type/redhat/rpm/ubi10 e postgres-alpine-candidate sob.local/security.

Para os bloqueios persistentes do banco, avaliação separada sem promoção: postgres17.11-alpine3.24@sha256:3540c0362c809df084ffac0ae69fe794515f9de92692f02178bcdce0ef0302ac, metadata06Nov01:09UTC, AMD4717f90960a225c2d1c5dac50508c401230f693ff626e06e84e6db0a68ded508/ARM1108a8fe22dff4eab48870e081be046d549ddc1b6f5972e0a766eaf1e0b1003c. Fonte Docker oficial17/alpine3.24 compila o servidor; portanto o relatório exige OSAlpine, versão real do binário e revisão vendor, sem alegar pacoteAPKPostgreSQL reconhecido. TDD recusou inicialmente o4ºperfil e aceitou baseline incompleta; green preserva4sujeitos exatos e mantém disposition não aprovada. Teste observa candidate-server-only, versão17.11 e limite de cobertura; Bookworm e seus achados continuam no mesmo inventário. Não iniciar com volumesDebian/glibc no servidorAlpine/musl: adoção futura exige prova de portabilidade/restauração, dados originais preservados e guards explícitos. Nada foi executado no daemon local.

Fechamento9.169: PR239/bfb7715 integrada após16checks verdes no headc86b245, árvore de merge idêntica e sem reviews/threads pendentes. Sonar42408782235/job128512247659:545/340Java/19Python sem falhas/erros/skips, gate95,2% do delta/ignoredConditions:false. Images42408782125: AMDjob128512184990 smoke1/69,45s/sessão6/13,55s; ARMjob128512185387 smoke1/64,45s/sessão6/11,68s, todos sem skips e RPMs/ausênciaAPT conferidos. Compose42408782127/job128512243837 preservou3volumes, dois retornossemrota/recuperação e jornadas; Kubernetes42408782063/job128512265926 preservouPVCs/PVs/exchanges e concluiu recuperação causal. Não houve execução no daemon local.

Inventoryfinal42408782054: apps com112/108pacotesJAR e266/262imagem, todos sem achados nos2perfis. Os4artefatos foram conferidos por tamanho/SHA/lista6ou3membros/checkout e5f29a2f01baf6e90592d672977e907b7acceaa9 e arquitetura, selecionados em.local/security/release-images-review/c86b245. IDs: appsAMD13588666363/10388B/SHAebf360c9b23245a7a8c40640c86737de3e599ae5f5c02aa34501eac256f41e1c; appsARM13588094412/10440B/SHAef955dc52c5501ec9786e9fc4bc7e26665ea5d537a512493e6f0238d179ad128; infraAMD13587874007/13299B/SHAa8525e13ce845f9f74a798142d6ff54079a3ed6b63a073ad8b53fa6e70f355f0; infraARM13588606524/13306B/SHA502adc8cf3d181164cc943c2d9bec8f854447f6b3adbb2c5c17f4dbdcec3a7d8. BancoBookworm148pacotesC4/H75/M204/L171/U1; broker30pacotesC0/H0/M1; baseUBI10/154pacotes semachados; candidatoAlpine49pacotesC1/H25/M32/L3/U1. Os HIGH/CRITICAL do candidatoAlpine estão no resultado lang-pkgs/gobinary/stdlib1.24.6, não noOSAlpine; o relatório selecionado ainda não atribui o caminho do binário, portanto não presumir exploração/ausência/identidade sem prova. MódulosGo adicionam MEDIUMmoby/sys/user0.1.0/CVE-2026-61801 e UNKNOWNx/sys0.1.0/CVE-2026-39824. Rawachados preservados, sem waiver ou promoção do banco.

### 9.170 Fronteira pública de origem e validade absoluta de sessão

Objetivo aprovado: preparar configuração pública sem publicar, mantendo bloqueios do banco. Perfil public-demo agrupa sessao-demo no application.yml, exigeTLS1.2/1.3, cookieSecure/HttpOnly/SameSiteLax/Pathraiz e ignora Forwarded. Management passa a porta separada/loopback/healthsem detalhes; CI usa porta aleatória e desabilita healthRabbit somente na fixture deTLS/DB, sem alegarpilhapública inteira aprovada. Arquivos: perfilYAML, política/filtro/autenticação, testes de política/HTTPSTLS e Worker. Riscos: ordem dos filtros, exclusão segura atrás de proxy, expiração concorrente, segredos/configuração e regressão do perfil local. Sem nova biblioteca/ferramenta, conta, deploy, DNS ou volume do usuário.

Contrato: origem autenticada por segredo exclusivo entreWorker/API (43..128 caracteresbase64url), nunca Angular/browser/localStorage/log. Worker injeta a credencial configurada, descarta a enviada pelo cliente e recusa ausência/configuração inválida com503 semfetch. Backend deve conferirTLS real/header único em comparação constante antes deCSRF/cotas; não confiarXForwardedProto/IP. Sessão autenticada dura no máximo15min desde login, inclusive com polling; data ausente/futura/sessão concorrente encerrada retorna401, invalida contexto e exclui cookieSecure/HttpOnly/Lax/host-only. Origem inválida não destrói sessão existente. Profilelocal mantém comportamento anterior. Health reservado a managementprivado, sem sessão. Retenção, provisão de visitantes, orçamento no destino e runtimeWorkers permanecem incrementos seguintes; nenhuma URL liberada.

TDD local: política partiu de stub fechado503,7falhas/0erros em16,251s para permissões, origem, prazo/cookie/configuração; green9/0skips em16,072s com cenários adicionais de probe/concorrência. Edge teve6falhas novas/65verdes antes de injetar/verificar origem; green71testes/119linhas100%/branches99,21% noV8 real e typecheckverde. Essas são coberturas do módulo, não do projeto. .wrangler/.dev.vars ignorados antes de qualquer ferramenta/estado desse tipo. FixtureTLS usa keytool doJDK21 já adotado, PKCS12novo sobtargetpróprio, senha passada porenv de processo limpo, saídas descartadas e truststore somente com seu certificado/SANlocalhost+127.0.0.1; sem trustall ou hostnameverification desativada. Preflight local gerou/carregou a fixture; verify9unitários/compilação de todos os testes passou15,054s, sem executarDocker. HTTPS real noCI deve primeiro provar200versus403 por origem ausente; filtro de origem ainda não conectado nesta fase red. Depois conectar e testarcookies/login/logout/expiração sobreTLS. Fontes: docsSpringBoot/webserver SSL, profiles/groups e OracleJDK21/keytool; API4 doOWASP preservada nos limites existentes.

RedHTTPS9.170 comprovado no Images42411491074: AMDjob128520398771 teste1/falha1/erro0/skip0 em9,562s e ARMjob128520398850 em8,151s, ambos200emvez403. Antes, smoke das imagens1verde porperfil. TomcatHTTPS e managementHTTP privado subiram em portas aleatórias; não foi falha de download/certificado/infraestrutura. Política foi então conectada antes deCSRF/cotas, com início de login e exclusão específica no logout. Seis cenáriosHTTPS agora cobrem origem ausente/divergente/duplicada, cookies/logins, prazo14m59s→15m/replay recusado, logout, certificado não confiável e health restrito à porta privada. Esses testes executam o app pelo classpath Maven comPostgreSQLreal, não comprovamTLS em container/destino ouCApública. Green real ainda pendente.

Configuração9.170 teve2reds/3testes em16,500s por aceitar fonte/flags inseguros. Helper valida TLS1.2/1.3/PKCS12 local, cookieJSESSIONID/Secure/HttpOnly/Lax/Pathraiz/semDomain, cookie-only, Forwardednone e managementloopback/separado. NomeCookie divergente teve red1/erro0 em16,158s antes do guard. Revisão da ordem moveu a validação para BeanFactoryPostProcessor estático sem beans de negócio: teste de contexto real inicialmente iniciou/instanciou consumidor com URIremota (red1/erro0 em20,544s); green aborta antes de qualquer consumidor, com erro só do nome do atributo, sem segredo. A mesma validação é reexecutada pela factory de sessão como defesa de consistência. Unidade/configuração final14/0falhas/erros/skips/20,215s e Checkstyle0, compilando todos os testes; nenhumDockerlocal. Aviso preexistente deAPIdescontinuada emTransacaoExceptionHandler permanece visível noCI; não alterado neste recorte. Git avisou LF→CRLF para novas fontes; conteúdo/verificações mantidos.

Green intermediário9.170 no headc23a099: Images42413516874/AMDjob128526510181 passouHTTPS6/9,111s e perfil local6/10,65s, smoke1/58,03s; ARMjob128526509890 passouHTTPS6/9,164s/local6/11,13s/smoke1/62,25s. Zero falhas/erros/skips. Revisão encontrou comparação case-insensitive de configuração aceitando cookiejsessionid, incompatível com o proxy. Red1/falha1/erro0 em16,966s; igualdade exata dos valores canônicos do perfil e14unitários/configuração verdes em20,121s. A última mudança exige reconferir oCI/gate noSHAfinal. Nenhuma lib/regra/severidade alterada ou teste retirado.

Revisão de16/11: um teste novo demonstrou que `public-demo` sem `sessao-demo` poderia passar pela validação direta; red1 esperado, seguido de guard fail-closed antes do servidor e15testes focados verdes. O Sonar da PR240/9d8b064 marcou `java:S9352` no relógio da configuração de sessão: a análise mistura beans `clock` e `processamentoClock` de aplicativos Maven separados. A ocorrência anterior equivalente havia sido aceita como falso positivo, mas o gate da ocorrência nova ficou vermelho; sem mudar regra, condição ou classificar outro achado, a injeção passou a exigir explicitamente `@Qualifier("clock")` nos dois pontos de sessão. As fixtures de relógio controlado nos testes receberam o mesmo qualificador e mantiveram `@Primary`. Verify local com15testes/0falhas/0erros/0skips e Checkstyle0 em34,307s; testes reais de sessão/HTTPS e gate final ainda dependem doCI do novoSHA. Avisos preexistentes de API descontinuada permanecem. Relatório separado atualizado em docs/ENTENDA_O_CREDPAY.md; nenhum serviço externo implantado.

CI do commit9c34a9a em16/11: os jobs Maven, Images, Inventory, Flow, Kubernetes e Sonar que precisavam de imagens pararam na etapa `Authenticate public image pulls` antes dos testes. Anotação GitHub em cada job: token pessoal do Docker Hub expirado. Diagnostic/local controls e varredura de segredos passaram; falhas não demonstram regressão da aplicação nem green do código. A autenticação era opcional para imagens públicas pinadas por digest, mas o workflow considerava segredo presente como suficiente e abortava no login. Ajuste operacional nos8workflows: a tentativa autenticada pode falhar, faz logout do runner descartável e continua com pull público anônimo; os builds, testes, inventários e gate mantêm suas exigências e falham caso o registro imponha rate limit. Não imprimir token, desativar check ou usar outro registro. Renovação do segredo continua recomendável para confiabilidade; fallback precisa de prova real noCI antes de integrar.

Fechamento9.170: PR240 integrada em f64ebb9, árvore do merge com o heada2d37ea após17checks verdes, nenhuma review/thread pendente. Sonar gateOK/cobertura96,3% do delta,0novasissues/0hotspots, sem waiver novo. Suítes Java, imagens nativas, inventário, fluxo, Compose, Kubernetes, frontend e secret scan passaram; fallback anônimo foi exercitado depois da rejeição do token Docker Hub no runner. A validação não cobre runtime hospedado Workers, certificado público, provisão/retencão/cotas de visitantes ou deploy. PostgreSQL continua bloqueador.

### 9.171 Atribuição do binário Go no inventário PostgreSQL candidato

Objetivo: conservar a identidade lógica do alvo que o Trivy classifica como `lang-pkgs/gobinary`, pois o relatório anterior preservava CVEs/pacotes/versões, mas descartava `Target`. Sem isso, não se pode afirmar que os achados pertençam a `gosu`. O relatório continuará excluindo ImageConfig/Env e recusa caminhos fora de `usr/local/bin`, `usr/bin` ou `bin`; normaliza apenas uma barra inicial. Dois testes começaram vermelhos por campo ausente e aceitação de cinco alvos inseguros (incluindo travessia e caminho de segredo), depois ficaram verdes. O primeiro CI da PR241 confirmou os inventários nativos AMD64/ARM64 e o secret scan, mas o log resumido não mostrava o Target; um terceiro teste começou vermelho por ausência da identidade no resumo/console e ficou verde após incluí-la. A suíte local de segurança passou22testes com1skip de symlink por permissãoWindows; o SHA final precisa de CI e inspeção do alvo real. Arquivos: report_infrastructure.py/test_infrastructure_report.py e estado documental. Risco: o Target real pode não pertencer ao padrão permitido; nesse caso o inventário falha fechado e a candidata não é promovida. Nenhuma imagem, volume, achado ou regra do scanner foi alterada.

Inventário nativo [run43813561379](https://github.com/Joaomagh/credpay/actions/runs/43813561379), PR241/headc3d7f61, passou AMD64/ARM64 e publicou apenas o alvo sanitizado: `postgres Go binary: usr/local/bin/gosu` e `postgres-alpine Go binary: usr/local/bin/gosu` em ambos os jobs. Quatro alvos dos aplicativos e UBI10 sem achados nessa varredura; Bookworm148pacotesC4/H135/M229/L176/U11, Alpine49pacotesC1/H44/M38/L3/U2, RabbitMQ30pacotesC0/H0/M1. Trivy0.75.0, base de vulnerabilidades atualizada; aumento de HIGH frente ao scan de07/11 não é regressão introduzida pelo projetor e exige triagem por CVE/versão. O scan confirma o caminho do binário, não alcance, exploração ou correção. Build real e portabilidade de volumes da candidata continuam não comprovados. Identidade do checkout de workflow:a6a7d426d17bffa8e0d76593c516f8270b0cfddd; nenhum waiver, promoção ou deploy.

### 9.172 Apresentação do inventário e direção para o banco

PR241 integrada em9856ac1 após cinco checks verdes no head4a9d65e. Os `Target` de `gosu` eram emitidos entre linhas da tabela Markdown, interrompendo sua leitura no resumo do GitHub. Teste novo com `gosu` nos dois perfis começou vermelho porque o alvo da primeira imagem aparecia antes da última linha da tabela; ficou verde ao acumular as identidades e emiti-las após as quatro linhas. Suíte Python local22/0falhas,1skip de symlink no Windows; CI nativo e gate pendentes para este ajuste de apresentação. Não muda a projeção/contagem dos achados. Pesquisa em fontes oficiais em16/11: `gosu`1.20 declara build Go1.24.6 apesar de atualizar `moby/sys/user`; Dockerfile Alpine oficial consultada ainda usa1.19. Isso não demonstra remediação dos achados stdlib. Próximo passo é baseline corrigida e teste de alcance/compatibilidade, preservando o bloqueio do banco e os dados existentes. Fontes: [release gosu](https://github.com/tianon/gosu/releases/tag/1.20), [política de segurança](https://github.com/tianon/gosu/security), [Dockerfile PostgreSQL](https://github.com/docker-library/postgres/blob/master/Dockerfile-alpine.template).

### 9.173 Worker no runtime local do fornecedor

PR242 integrada em `69fd79d` após cinco checks verdes, incluindo Sonar gate OK (zero issues/hotspots novos, cobertura 100% no código novo) e inventários AMD64/ARM64. A tabela do resumo permaneceu com quatro linhas contíguas; os alvos `gosu` aparecem depois dela. O inventário ainda bloqueia a imagem PostgreSQL; a contagem HIGH depende da base de vulnerabilidades de cada execução.

Próximo incremento prepara teste de integração do proxy com `@cloudflare/vitest-plugin` 1.8.3, Wrangler 4.163.0/Miniflare 5.20261116.0-beta, `@cloudflare/workers-types` 5.20261116.1 e Vitest 5.0.5. Baseline, SRI, finalidade e risco registrados antes da resolução em `docs/frontend/BASELINE.md`; lockfile fixa transitivos. Nenhuma conta/deploy/segredo real. O teste usa o `wrangler.example.jsonc` com origem vazia e o bundle Angular de produção. Exercita o binding real de assets, recusa da API sem origem/token, rotas internas/métodos e um upstream fictício que mostra cookie seguro e descarte de header forjado. Não executa HTTPS externo, DNS, autenticação real, cota global ou retenção no destino.

Primeira execução dos quatro testes no runtime falhou por expectativa incorreta de seletor (`app-root`); o shell real usa `cp-app`. Corrigida a asserção, os quatro passaram sem alteração de código de produção. É caracterização de comportamento existente, sem alegação de red/green de mudança de negócio. Após `npm ci --ignore-scripts`, `check:edge`, 71 testes Node com cobertura, quatro testes Workers e `npm audit --audit-level=low` passaram localmente com zero vulnerabilidades reportadas; `git diff --check` limpo. CI e gate do SHA final ainda pendentes. O runtime local reproduz APIs Workers, mas não prova a configuração hospedada ou a segurança do ambiente de execução.

Fechamento9.173: PR243/42cc931 integrada após7checks verdes no headea22026, incluindo Frontend Angular, Compose com duas contas, secret scan e Sonar gate OK. O bot Sonar registrou zero issues/hotspots novos, cobertura0% no código novo composto de teste/configuração e6 novos riscos de dependência ainda não classificados. A página Advanced Security exigiu login no navegador disponível; `npm audit`0 é evidência diferente, não substitui essa triagem. Não houve deploy. Runtime local com upstream fictício não prova TLS público, DNS, orçamento, retenção ou isolamento no destino.

### 9.174 Candidata PostgreSQL Alpine com troca mínima de usuário

Objetivo: reduzir o bloqueio do banco sem alterar a imagem ativa, os volumes Bookworm ou a linha major17. [Imagem oficial17.12-alpine3.24](https://hub.docker.com/_/postgres/tags?name=17.12-alpine3.24) fixada pelo índice `sha256:a77aa70e641402a21411b92b721c58d10f23b50ae5fdd2333efd22d166e1e5f7` (manifestos AMD64 `005c5c37db96c1e6652a79ea31f9886402fba81ac95dc2db897739121dd7f8f2`, ARM64 `93f3c32bafb7d4d20965c4df530899ae40923f0ccd63deede2f36681fa0aeceb`), consultada16/11. O [entrypoint oficial](https://github.com/docker-library/postgres/blob/master/docker-entrypoint.sh) invoca `gosu postgres` quando iniciado como root. O candidato instala `su-exec`0.3-r0 do repositório Alpine main/MIT, remove `/usr/local/bin/gosu` e mantém o nome como symlink para `/sbin/su-exec`. É uma mudança de dependência para a condição observada, não aceite dos CVEs nem alegação de segurança por nome.

Critério: workflow separado em runners nativos AMD64/ARM64, sem modo privilegiado; testa queda de UID, inicialização, SQL, parada/reinício e leitura no mesmo volume **próprio descartável**. Trivy0.75.0 fixado por hash varre o TAR com ignore vazio; relatório selecionado valida imagem, arquitetura, cobertura OS e versão do pacote, preserva cada ID/severidade e recusa alvo Go `usr/local/bin/gosu`. Quatro testes do projetor começaram vermelhos por contagem ausente e guards sem efeito; dois cenários adicionais exercem a escrita sanitizada e a recusa de JSON ambíguo. Os seis passaram localmente, com 96% de cobertura do projetor; sintaxe Bash local passou. No PC atual não há daemon Docker acessível; build, startup e inventários reais permanecem pendentes no CI. Mesmo resultado verde é avaliação, não promoção: revisar achados, executar suíte de serviços, restauração/portabilidade, Compose/Kubernetes e decisão posterior antes de trocar o banco. Fontes e limites em `infra/security/postgres-candidate/README.md`.

Primeiro CI da PR244/69d1acc: as duas arquiteturas concluíram build e prova de inicialização/reinício, mas o projetor recusou `usr/local/bin/gosu` no scan. O `rm` em camada superior não elimina os bytes da camada base distribuída no TAR, portanto o achado deve permanecer bloqueante. Correção candidata: estágio `scratch` copia o filesystem preparado já sem o binário original e restaura `PATH`, `LANG`, `PG_MAJOR`, `PG_VERSION`, `PGDATA`, volume, entrypoint, stop signal, porta e comando da imagem oficial. Repetir exatamente a prova e o inventário em AMD64/ARM64; não inferir resultado antes do CI.

[Run44026136151](https://github.com/Joaomagh/credpay/actions/runs/44026136151) no head79802ef: ambos os jobs nativos passaram a prova de UID, inicialização/SQL, reinício com volume próprio e projetor sanitizado. O scanner informou Alpine3.24.4/46 pacotes OS e as duas tabelas de resumo registraram UNKNOWN0/LOW0/MEDIUM0/HIGH0/CRITICAL0. Inventários selecionados por arquitetura foram anexados ao run. Essa evidência cobre a candidata achatada naquele corte de feed; não substitui revisão de cada inventário, testes de integração, portabilidade/restauração de dados nem promoção. Os outros checks da PR ainda estavam em andamento neste registro.

No head5f464fc, o job AMD64 falhou na prova depois de `pg_isready`: o comando viu o servidor temporário da inicialização, que fechou antes do primeiro `psql` ("the database system is shutting down"). O mesmo código havia passado em AMD64/ARM64 no head anterior; o teste era sensível ao timing. Agora o probe aguarda `/proc/1/comm=postgres` (entrypoint já fez `exec`) e `SELECT 1` bem-sucedido, tanto na primeira partida quanto após o restart. Repetir CI; não classificar como flake ignorável nem reduzir o cenário.

No head64e17d3, o Sonar completou e apontou Security Rating B no código novo: a fase final `scratch` não tinha `USER`, portanto iniciaria por padrão como root. Primeiro o probe exigiu metadata `postgres` e UID70; ambos os jobs nativos falharam após o build no headfc20dfa, antes do scan, conforme o red esperado. A fase final passou a definir `USER postgres`; a primeira repetição ainda falhou no teste do fallback `gosu`, que havia sido executado como usuário padrão. O probe separou a prova do default não-root da prova de fallback com `--user root` explícito; os dois jobs nativos passaram no head285e36a. No head6a05c55, ambos passaram de novo após trocar condicionais Bash do probe por `[[ ]]`, preservando inicialização/SQL/restart. Isso comprova a candidata no runner descartável, não seus volumes no produto ou aprovação do Sonar: a análise estática desse head não foi executada pelo bloqueio de auditoria abaixo.

Revisão de17/11: o feed de auditoria mudou sem alteração do lockfile. No [Sonar da PR244](https://github.com/Joaomagh/credpay/actions/runs/44171875816), testes Java, Angular e Worker concluíram, mas a etapa `npm audit` retornou 16 ocorrências HIGH e impediu o scanner; não há gate desse head. Consulta local no mesmo lockfile retornou 14 HIGH, todos propagados da [GHSA-fc5q-39xc-vjpf](https://github.com/advisories/GHSA-fc5q-39xc-vjpf) em `picomatch`<=4.0.7. A consulta local `npm view picomatch version` retornou4.0.7 e a advisory marca patched versions: none. `npm audit --omit=dev --json` retornou zero no recorte de produção, evidência de alcance, não substituto do audit completo. `npm audit fix --force` sugere downgrades incompatíveis com Angular22/Vitest5; nenhum downgrade, waiver, supressão ou redução do gate foi aplicado. Estado: bloqueio externo registrado até correção publicada ou alternativa revisada, com os checks aplicáveis repetidos. O número de ocorrências varia com o feed e não deve ser chamado de número de CVEs únicos.

Revisão21/11: [GHSA-fc5q-39xc-vjpf](https://github.com/advisories/GHSA-fc5q-39xc-vjpf) foi retirada em18/11 por não ser questão de segurança. Sem mudar o comando, `npm audit` completo retornou0 no lockfile da PR246. No headb4370dd daPR244, Sonar gate OK com ratings A e cobertura96,2% do novo código; Secret Scan e inventários gerais verdes. Porém o [scan nativo44954572482](https://github.com/Joaomagh/credpay/actions/runs/44954572482) exibiu UNKNOWN0/LOW4/MEDIUM6/HIGH1/CRITICAL0 em AMD64 e ARM64, após o run anterior com zero. O projetor preservava IDs mas seu exit0 permitia job verde mesmo com HIGH. Teste novo enviado sozinho no head91604ea falhou nos dois runners pelo motivo esperado (`ValueError not raised`, run44957110647). Correção: escrever o inventário selecionado e resumo, então recusar CRITICAL/HIGH; `upload-artifact` roda também após essa falha. Os IDs atuais ainda exigem leitura dos dois artefatos e remediação, sem promover candidato nem tocar volumes. Sonar Advanced Security agora bloqueia a página de riscos por ID no plano disponível; gate0 issues/audit0 daPR246 não permitem afirmar aqueles seis IDs CLOSED/FIXED.

Os dois artefatos selecionados de44954572482 foram baixados para `.local/security/postgres-candidate-review/`, ignorado pelo Git; SHA-256 de ambos coincidiu com os digests exibidos pelo GitHub. Em AMD64 e ARM64, `CVE-2026-86144` atingiu libxml2 2.13.9-r2 (HIGH, fixed r3); `CVE-2026-107496`, `CVE-2026-95691` e `CVE-2026-95692` apareceram em libcrypto3/libssl3 3.5.9-r0 (MEDIUM, fixed r1); `CVE-2026-88822` e `CVE-2026-88823` nos mesmos pacotes (LOW, fixed r1). O [run44957409647](https://github.com/Joaomagh/credpay/actions/runs/44957409647) confirmou os controles do relatório verdes, falha dos dois scans no HIGH e upload dos dois inventários. O índice Alpine3.24 consultado21/11 publicou libxml2 r3 e OpenSSL r1 em x86_64. Decisão: fixar libxml2 r3, libcrypto3 r1 e libssl3 r1 apenas na candidata, manter o digest da base e exigir resolução/probe/scan reais também em ARM64. Nenhuma supressão ou aceite; imagem ativa/volumes não alterados. Fontes: [libxml2 Alpine](https://pkgs.alpinelinux.org/packages?arch=x86_64&branch=v3.24&name=libxml2), [OpenSSL Alpine](https://pkgs.alpinelinux.org/packages?arch=x86_64&branch=v3.24&name=openssl&repo=main).

No head2d750de, o [run44958057682](https://github.com/Joaomagh/credpay/actions/runs/44958057682) passou os dois jobs nativos de build, probe e scan. Os ZIPs selecionados baixados para `.local` bateram com os hashes publicados (`a4bb0933…` AMD64, `4ba8c84f…` ARM64). Ambos registram libxml2 2.13.9-r3, libcrypto3/libssl3 3.5.9-r1, su-exec 0.3-r0 e UNKNOWN0/LOW0/MEDIUM0/HIGH0/CRITICAL0; nenhum ID de vulnerabilidade na projeção. Isso prova a candidata nesses dois artefatos e nesse feed. Inventário geral e Sonar do head ainda em andamento no registro; portabilidade/restauração em volume novo e promoção não foram feitas.

### 9.175 Definição da evolução para cobranças — 26/11/2026

Incremento documental C00: direção aprovada por João, exemplo de jornada com dados fictícios, recorte de clientes/cobranças/recebimento manual, separação entre aprovação fictícia e recebimento e sequência C01–C06 registrados em plano/backlog. README distingue a capacidade atual da próxima evolução. O objetivo do P.O. e o roteiro de fechamento da base foram alinhados, preservando suas evidências e bloqueios. `task.md` passa a apontar o primeiro teste de cadastro de cliente como próxima ação, com manutenção anterior preservada.

Nenhum código, migration, dependência, evento ou contrato HTTP existente foi alterado. O domínio do produto novo ainda não está implementado; este registro não é green de comportamento nem aceite de utilização por uma nutricionista.

**Verificação e revisão:** `git diff --stat` confirmou somente os sete documentos previstos; `git diff --check` passou. A inspeção por PowerShell/.NET validou UTF-8 estrito dos sete arquivos, os 14 links locais adicionados e suas seis âncoras, sem marcadores de conflito. A tentativa inicial com `python` não executou porque o alias WindowsApps estava indisponível; as verificações foram concluídas com o runtime existente, sem instalação. O aviso inicial de normalização LF/CRLF em `task.md` foi resolvido preservando o padrão CRLF do checkout. Revisão assistida dos sete diffs não encontrou bloqueios de escopo ou semântica e pediu explicitar este registro de verificação, agora atendido. Suítes de runtime não foram executadas neste incremento exclusivamente documental. Mudanças permanecem locais, sem commit, push, merge ou resultado novo de CI; a branch e o checkpoint de restauração preexistentes foram preservados.

### 9.176 C01 — cadastro e consulta de clientes

Execução ativa solicitada por João em26/11, cinco horas a partir de18:37:41 até23:37:41 (`America/Sao_Paulo`). O incremento documental C00 foi salvo em `d373c45`, na branch `feat/gestao-cobrancas` criada a partir da main local. A branch/checkpoint anterior de restauração foi preservada; não houve execução Docker local pelo agente.

TDD local do cadastro: `ClienteControllerTest` começou com1falha/0erros/skips, HTTP201 esperado e404 observado. Green mínimo1/1. As proteções seguintes tiveram9testes/8falhas/0erros/skips: ausência de sessão, contexto de conta divergente, três campos extras, cache e corpo8193bytes com/sem comprimento declarado. Após implementar, controller novo e regressão de transações passaram21testes. A extração do controle de leitura para `CorpoJsonLimitadoAdvice` preservou a resposta413 e o limite de8192bytes dos dois recursos; revisão assistida sem bloqueantes nesse recorte. Os testes MVC excluem a cadeia de segurança e não comprovam CSRF/autenticação real.

Domínio: `ClienteTest` teve11falhas esperadas antes da validação e11verdes depois. Nomes têm de1a120pontos de código, sem controles, com remoção de espaços externos Unicode; acentos e pontuação preservados. Conta e identidade são obrigatórias. Aplicação:4falhas antes do cadastro e4verdes depois, observando o estado persistido em uma fixture de fronteira, nomes repetidos permitidos e falha de persistência propagada. O foco combinado `ClienteTest,ClientesServiceTest,ClienteControllerTest,TransacaoControllerTest` passou36testes/0falhas/erros/skips, Checkstyle0. Logs ignorados `.local/evidence/c01-*.log`; Maven offline3.9.16 e cache/settings próprios do workspace, sem dependência nova. Uma primeira invocação do helper local passou a lista de testes como array PowerShell e não executou Maven; a repetição com argumento textual executou o foco acima.

Consulta/listagem HTTP: 32 testes/23 falhas esperadas/0 erros/skips, rotas ausentes 404/405 e demais contratos ainda não atendidos. Após implementação, novo controller e regressão passaram 44 testes. Na aplicação, as nove novas verificações falharam antes da consulta/paginação; os 13 testes da classe passaram depois. Dois casos adicionais de surrogate Unicode isolado falharam antes da rejeição no domínio e passaram depois, preservando o caso válido de caracteres suplementares.

Cadeia de filtros local: primeiro red com 3 falhas de acesso autenticado (403); após liberar somente as três rotas, restou o red de cota (429 esperado, 201 observado). Listagem e consulta tiveram o mesmo red, 429 esperado e 200 observado. As rotas passaram a compartilhar as cotas de criação/consulta já existentes. Relógio da fixture usa janela própria por cenário. Foco `ClienteTest,ClientesServiceTest,ClienteControllerTest,ClienteSecurityTest,TransacaoControllerTest,LimitesDemoTest` passou 80 testes/0 falhas/erros/skips e Checkstyle 0, compilando todos os testes, em 55,037 s. CSRF ausente é recusado e o token válido permite o POST na cadeia real de filtros do MVC; login/sessões HTTP e banco reais continuam dependentes do CI.

Red de persistência observado na [PR #248](https://github.com/Joaomagh/credpay/pull/248), head `37ceffd`: o [Maven verify #311](https://github.com/Joaomagh/credpay/actions/runs/45902689202/job/140191996641) executou 647 testes, com 16 falhas somente em `ClienteRepositoryIntegrationTest`, zero erros/skips. A estrutura retornou `to_regclass=false`, a releitura ficou vazia e o SQL direto falhou por ausência da tabela, distinguindo-se da violação esperada. A fixture subiu e não contaminou os cenários seguintes. Migration V12 e SQL do adapter ainda estavam ausentes nesse SHA; o scaffold não pode ser integrado assim.

Extensão do red para a jornada no head `c03c985`: o [Maven verify #312](https://github.com/Joaomagh/credpay/actions/runs/45904715687/job/140198571710) executou 651 testes, 19 falhas, zero erros/skips. Além das 16 falhas de persistência, HTTP com duas contas, HTTPS e reinício tiveram HTTP200 esperado/404 observado. `ClienteRestartIntegrationTest` fecha a aplicação e inicia outro contexto/servidor/pool, no mesmo PostgreSQL descartável, e exige consulta após novo login; não é reinício do host ou banco. A revisão conferiu no JAR Boot4.0.8 a exclusão automática de configurações de teste nesse bootstrap. O perfil anônimo permaneceu sem rotas de clientes. [ARM64 HTTPS](https://github.com/Joaomagh/credpay/actions/runs/45904715737/job/140198572571): 7 testes/1 falha esperada404/0 erros/skips. [AMD64](https://github.com/Joaomagh/credpay/actions/runs/45904715737/job/140198572260) não comprovou testes de imagem nesse corte: a resolução de Surefire3.5.6 recebeu HTTP429 do Maven Central; não atribuir essa falha ao comportamento dos clientes nem contornar o check.

Green mínimo de persistência aplicado somente após esses reds: V12 aditiva cria clientes com conta obrigatória, FK, unicidade `(conta_id,id)` para escopo/cursor e checks de nome Unicode. Adapter JDBC parametriza consultas por conta, ordena por UUID e limita a busca; upgrade para12 mantém todas as comparações financeiras anteriores e exige clientes vazios. Revisão assistida sem bloqueantes nesses três arquivos. Preflight local de 80 testes continua verde e compila todos os cenários reais; green PostgreSQL/HTTP/HTTPS/reinício e nova execução AMD64 ainda pendentes.

Angular na mesma C01: 16 reds de nome/contrato HTTP/sessão e 16 greens após o cliente HTTP. A revisão encontrou invalidação indevida de um novo login da mesma conta por erro antigo. Red limpo: 8 testes/1 falha, nova sessão esperada e estado nulo observado. A primeira reprodução teve rejeição assíncrona de navegação sem rota na fixture, corrigida com Router de fronteira antes do red limpo. O getter somente leitura `SessionContext.revision` permite descartar respostas e erros de outra geração; não comparar o token CSRF, mascarado por request. Foco de regressão passou 22 testes. Tela/rota/navegação tiveram reds observados; foco final31 verde. Dois testes de formulário precisaram aguardar o registro assíncrono do Forms antes de digitar, sem alterar produção para acomodar fixture. Suíte completa:81 testes Angular e dois controles Node verdes, `npm run check`, builds padrão e `production,contas` passaram. Bundle de contas368,00kB; sem dependência nova. `check:e2e` e listagem passaram com quatro jornadas de contas, incluindo cadastro/consulta/reload e isolamento de clientes em desktop/mobile; essa jornada nova ainda aguarda execução real no CI. Evidências ignoradas `.local/evidence/c01-angular-full.log`, `c01-build-default.log` e `c01-build-contas.log`. QA manual de clientes e gates finais ainda pendentes; C01 não concluído.

Green real do backend no head `86fae9c`: [Maven verify](https://github.com/Joaomagh/credpay/actions/runs/45906030643), [Compose](https://github.com/Joaomagh/credpay/actions/runs/45906030826), Flow, Kubernetes, Sonar e inventário concluíram com sucesso. [Images ARM64](https://github.com/Joaomagh/credpay/actions/runs/45906030722/job/140202835402) passou. [AMD64](https://github.com/Joaomagh/credpay/actions/runs/45906030722/job/140202835124) falhou ao resolver o descriptor `surefire-junit-platform:3.5.6`, HTTP429 do Maven Central, antes de executar o teste. Log conferido no navegador autenticado; não é falha funcional comprovada nem gate dispensado. O próximo head deve executar o check completo.

A execução foi interrompida pelo limite de uso aproximadamente às19:43 e retomada às22:48; não houve cinco horas contínuas de trabalho. João pediu OAuth2/OIDC na retomada. C07 foi registrado após C01: provedor e baseline necessários, Authorization Code/PKCE no backend, sessão segura, identidade por `(issuer,subject)`, sem associação automática por e-mail nem tokens no Angular. Nenhuma integração de identidade externa implementada ou conta/credencial criada. Referências: [OAuth2 RFC6749](https://www.rfc-editor.org/rfc/rfc6749), [OIDC Core](https://openid.net/specs/openid-connect-core-1_0.html) e [Spring Security Login](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/index.html).

Revisão de URL após `ddad205`: o navegador encontrou colisão entre a página `/clientes` e o proxy da API, causando falha no acesso direto/reload. Teste de navegação para `/cadastros/clientes` falhou antes do ajuste, esperado Clientes/observado Nova transação (4 testes/1 falha), e passou4/4 após separar a rota da página. API mantém `/clientes`; navegação e E2E atualizados. Logs `c01-page-url-red.log` e `c01-page-url-green.log`. O [Compose do head anterior](https://github.com/Joaomagh/credpay/actions/runs/45926010219/job/140267488668) confirmou as seis jornadas legadas verdes e falha na primeira etapa do cenário novo de clientes; o reporter não publica o payload ou detalhe bruto da exceção. Causa reproduzida localmente, sem dispensar o cenário. Novo CI completo necessário.

QA manual sem API: servidor Angular inicialmente inacessível no sandbox; a execução em loopback fora dele respondeu200. Navegador confirmou erro de zero, UUID inválido, navegação, foco por Tab no botão Consultar e largura do documento375 igual à viewport375, sem rolagem horizontal. Viewport temporária restaurada. A página separada abriu diretamente e o modo anônimo redirecionou para Nova transação como previsto. Health da API indisponível; não houve cadastro/consulta autenticados manuais nem alegação de QA integrado concluído. A skill local orientou essa checagem e suas limitações. Servidor próprio encerrado após a revisão.

Direção de C07 confirmada por João: Google, com configuração da conta/credenciais por ele. A [documentação Google](https://developers.google.com/identity/openid-connect/openid-connect) exige projeto, cliente e redirect URI e orienta usar `sub` como identidade estável. O CredPay fixa Boot4.0.8/Security7.0.8; a documentação corrente consultada da linha7.0 identifica7.0.9, portanto não substitui a baseline dos artefatos exatos antes da resolução. [Spring7.0 — configuração](https://docs.spring.io/spring-security/reference/7.0/servlet/oauth2/login/core.html). Refinamento: vínculo persistente antes do fluxo, principal compatível com a conta local, login local preservado quando a integração estiver desativada, Authorization Code/PKCE e JWT com validação real, sem tokens no Angular. Nenhum módulo OAuth2 foi adicionado ou baixado nesse refinamento. Isso é planejamento, sem green ou login Google realizado.

Validação do head corrigido `d003f93`: [Maven](https://github.com/Joaomagh/credpay/actions/runs/45926824459/job/140269970874) confirmou651 testes/0falhas/erros/skips e BUILD SUCCESS. [Compose](https://github.com/Joaomagh/credpay/actions/runs/45926824498/job/140270086370) passou as seis jornadas legadas e as quatro autenticadas: clientes e transações em desktop/mobile, sem falhas/erros/skips. Cadastro, consulta, reload sem novo POST e isolamento do cliente de A para B foram observados no cenário real. Angular, Flow, Kubernetes, imagens AMD64/ARM64, inventários e Secret Scan passaram no mesmo SHA. [Sonar](https://github.com/Joaomagh/credpay/actions/runs/45926824454) passou com quality gate OK,94,5% de cobertura no código novo,0 novos issues/hotspots e0 aceites no recorte da PR; não encerra a triagem histórica da base. A suíte local81 e o build contas368,02kB foram repetidos após a separação de URL, com tipos/E2E estáticos verdes. Revisão final do frontend feita pelo driver; o revisor assistido anterior não estava disponível na retomada. A PR248 foi integrada somente após17 checks verdes, main `e54cd39`; sem implantação externa. README atualizado no fechamento documental, com C07 Google ainda planejado.

Para explicar o incremento: a sessão define a conta; o servidor gera o UUID do cliente e grava a relação no banco. Todo SELECT usa a conta e o identificador/cursor, evitando carregar dados alheios para filtrar em Java. A lista busca limite+1 para descobrir a próxima página sem acumular o cadastro inteiro no navegador. A revisão da sessão impede que uma resposta antiga apareça depois de outro login. Recebimento e cobrança continuam próximos incrementos, sem transformar APROVADA em PAGA.

### 9.177 C07 — primeiro recorte de identidade externa

Após integrar C01/PR248 e seu fechamento documental/PR249 (main `7af4525`), iniciada a branch `feat/identidade-google`. Critério do recorte: resolver uma identidade externa já validada pelo futuro adaptador OIDC para o UUID de sua conta local, preservando o par exato emissor/sujeito e recusando vínculo desconhecido. A fronteira não recebe e-mail e não cria contas automaticamente. A política de primeiro cadastro e o provisionamento de vínculos ainda precisam de contrato antes de exposição; este recorte não abre cadastro público.

TDD: `IdentidadeExternaTest,ResolverContaExternaTest` executaram10 testes/10 falhas/0 erros/skips, por campos vazios aceitos, conta nula observada e ausência da recusa de desconhecidos. Não foi red de compilação. O green mínimo valida presença dos dois campos e consulta uma porta de persistência; mantém o UUID da conta e recusa outra origem, outro sujeito ou capitalização diferente. Fixture de fronteira baseada em Map, sem mocks de entidade. Evidência ignorada `.local/evidence/c07-identidade-red.log`.

Green/regressão: verify offline com os10 cenários novos e80 anteriores executou90 testes/0falhas/erros/skips, gerou JAR e terminou BUILD SUCCESS em59,078s. Compilação de todos os testes preservada; log `.local/evidence/c07-identidade-green.log`. CI e revisão final ainda pendentes. Ainda não há adapter SQL, migration de identidade, integração Spring Security, JWT verificado, callback ou botão Google. Classes não foram conectadas à cadeia de filtros; nenhuma nova dependência foi resolvida. A presença dos campos não valida um token: o futuro adaptador deve verificar emissor, assinatura, audiência, nonce, estado e expiração antes de resolver a conta. Próximo teste deve provar vínculo/constraints/isolamento em PostgreSQL real, sem Docker local pelo agente.

Retomada solicitada por João às23:44 de26/11: saldo informado de53% das cinco horas (2h39), com prioridade de publicar. A janela de relógio anterior não encerra esse saldo; não houve autorização de gasto. Destino/acesso e configuração Google foram perguntados, sem solicitar segredos. Consulta de integrações não encontrou acesso direto a Cloudflare/Oracle. O leitor CI da conexão do aplicativo estava indisponível; consulta pública e navegador GitHub continuam utilizáveis.

Preparação do red SQL em C07: cinco testes de vínculo/commit, identidade exata, unicidade sem sobrescrita, chave estrangeira e campos ausentes, na mesma baseline PostgreSQL já fixada. Adapter continua stub e migration ainda ausente; PR permanece draft. Preflight detectou ambiguidade de inferência AssertJ/TransactionTemplate no teste, corrigida atribuindo a leitura a uma variável; isso não conta como red de negócio. Compilação completa e10 testes anteriores passaram no preflight seguinte. Red real de persistência ainda precisa ser observado no CI antes de V13/SQL.

Baseline proposta para a etapa OIDC, antes de resolver artefatos novos: dependências diretas `spring-security-oauth2-client` e `spring-security-oauth2-jose`7.0.8, alinhadas ao Security já fixado, para integrar o fluxo à cadeia explícita sem adicionar a autoconfiguração de um starter. POMs oficiais consultados no Maven Central: [client](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-oauth2-client/7.0.8/spring-security-oauth2-client-7.0.8.pom) declara oauth2-core7.0.8 e oauth2-oidc-sdk11.26.1; [jose](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-oauth2-jose/7.0.8/spring-security-oauth2-jose-7.0.8.pom) declara NimbusJOSE10.4. O BOM Boot4.0.8 já gerencia json-smart2.6.0. Conferir árvore resolvida, licenças, inventários e regressão dos perfis antes de integrar/publicar; a baseline não é aceite de vulnerabilidade. Nenhum starter será adicionado por conveniência. Recursos de autorização, callback e serviço OIDC seguem a [configuração avançada Spring7.0](https://docs.spring.io/spring-security/reference/7.0/servlet/oauth2/login/advanced.html); conferir as APIs no JAR7.0.8, pois a documentação corrente identifica7.0.9.

Red SQL confirmado no head `381d0a4`, [Maven](https://github.com/Joaomagh/credpay/actions/runs/45930937060/job/140283141429):666 testes,5 falhas esperadas,0 erros/skips; a tabela `identidades_externas` não existia. V13 e SELECT parametrizado pelo par foram implementados somente depois dessa observação. PK do par impede trocar a conta por outro INSERT; FK exige conta existente e campos obrigatórios têm checks. Upgrade para13 mantém as comparações financeiras e exige identidades vazias. Green real ainda pendente. Preflight preservou aviso de API depreciada em `ClienteRestartIntegrationTest`; não foi ocultado ou tratado como falha de persistência.

Green da primeira persistência: head `6f204ab` passou o [Maven completo](https://github.com/Joaomagh/credpay/actions/runs/45931610265), imagens nas duas arquiteturas, inventários e Flow; demais gates ainda estavam em execução nesse corte. Verify local90 testes passou sem falhas/erros/skips antes do push. João então autorizou conta individual vazia no primeiro Google válido e preferiu Compose primeiro/k3s depois; hospedagem e projeto Google ainda não existem. Avaliação/cotas e limites em docs/PUBLIC_DEMO_PLAN.md, sem mudança para MongoDB.

Novo red em preparação: `CadastroContaExterna` e método stub no mesmo adapter, com testes de conta vazia sem senha, vínculo existente, repetição/identidades distintas, concorrência e rollback sem conta órfã. HTTP exige que conta externa sem hash não autentique por senha local. Migration de nullable/SQL de criação ainda ausentes; observar red real antes de implementar. O domínio não passa a confiar em token por existir esse cadastro: somente o adaptador OIDC validado poderá chamá-lo.

Red do cadastro confirmado no `815cb08`, [Maven](https://github.com/Joaomagh/credpay/actions/runs/45932569063/job/140288316987):672 testes/6 falhas esperadas/0 erros/skips. Retorno nulo do stub e ausência da criação/recusa/rollback esperados foram observados antes da implementação. Green mínimo: V14 permite hash nulo em conta externa; login por senha consulta somente hashes presentes. Criação usa transação e lock PostgreSQL por identidade, relê vínculo antes de inserir UUID/alias local e vínculo. Colisão de hash do lock apenas serializa identidades distintas; a consulta/PK do par continuam exatas. Falha do vínculo reverte a conta no mesmo commit. Green real ainda pendente; nenhum callback acessa esse cadastro até integrar OIDC.

Green do cadastro no `1a8819c`: [Maven completo](https://github.com/Joaomagh/credpay/actions/runs/45933393966) passou. Configuração/início OIDC seguiram TDD local: HTTP302 esperado/401 observado,12 falhas de configuração e1 falha adicional de exigência do perfil de sessão, todas sem erros/skips. Implementados perfil `google-login` com grupo de sessão, registro Google por configuração privada, callback explícito, somente scopeopenid e PKCE obrigatório. Novo perfil desabilitado por padrão; callbacks/tokens ainda em desenvolvimento.

O primeiro green focado encontrou1 erro de ambiente: `HttpClientImpl.SelectorManager`/`PipeImpl` do JDK Windows não conseguiu sua conexão loopback interna. A repetição do mesmo foco fora dessa restrição passou103 testes/0falhas/erros/skips e gerou JAR, em21,914s (`c07-google-inicio-green-loopback.log`). Não houve Docker local, credencial real ou chamada de login Google; essa execução não comprova allowlist de egress ou AI-Jail. A árvore resolvida confirmou Spring Security na versão 7.0.8; o módulo `oauth2-oidc-sdk` na versão 11.26.1; o módulo `nimbus-jose-jwt` na versão 10.4; e os módulos `json-smart` e `accessors-smart` na versão 2.6.0. Sem starter de segurança; log `c07-oauth-tree.log`. Inventários/CI da nova árvore ainda necessários.

O scanner staged retornou achado e o driver avançou indevidamente ao commit local; o hook bloqueou o push. Inspeção do relatório com redação100% localizou somente a lista compacta de versões em spec.md interpretada como `generic-api-key`. O texto foi formatado com nomes e versões separados, sem regra/exceção nova no scanner; corrigir o commit exclusivamente local antes de publicar e repetir staged/histórico/hook.

Callback em TDD: fixture de provedor usa Tomcat já existente, HTTP loopback, chaves RSA somente em memória, código de uso único, JWT assinado e conferência do verificador PKCE. A primeira tentativa de fixture com o servidor HTTP do JDK foi recusada pela regra de imports; adaptada ao Tomcat, sem exceção de Checkstyle ou dependência adicional. Red MVC/protocolo:9 testes/8 falhas/0 erros/skips; sucesso não autenticou e os negativos ainda não trocaram código (contador esperado1/observado0). Estado inválido já foi recusado antes da troca. Esse teste exige troca HTTP real antes de considerar comprovada a rejeição do JWT.

Adicionado red ponta a ponta para o CI: duas identidades, contas individuais reais em PostgreSQL, cliente de A invisível a B e novo login de A preservando o cadastro. Apenas o registro do provedor é substituído por configuração de teste; autorização, token/JWKS, assinatura, filtros, sessão, cadastro e SQL são reais. Não é login no Google real, não relaxa TLS de produção e não usa credenciais reais. O callback/principal ainda não foi implementado neste checkpoint.

Retomada em27/11: red integrado do callback confirmado no head `e44f362`, [Maven](https://github.com/Joaomagh/credpay/actions/runs/45935019991/job/140296117434):695 testes/9 falhas/0 erros/skips. O manager exclusivo de senha impedia a troca OAuth2. A cadeia agora registra o provider de senha permitindo os providers OIDC; o serviço recebe a identidade validada pelo framework, resolve/cria a conta e adapta o principal ao UUID local. Não usa e-mail como chave. O principal tem representação textual sem claims/tokens. Green local: callback9/0 e verify afetado112/0 falhas/erros/skips, log `.local/evidence/c07-google-conta-verify.log`,15,558s. Fixture Tomcat emite warnings de inspeção de ThreadLocal/RMI por módulos fechados; não foram suprimidos nem adicionadas permissões JVM. PostgreSQL/HTTP integrado e gates completos continuam pendentes no novo head. A interrupção anterior veio de limite do revisor automático antes de executar o comando, sem conclusão de insegurança; teste retomado com autorização normal, sem contorno. AGENTS atualizado a pedido de João: continuidade, prioridades e tabela final verificável.

Limites Google: dois cenários novos esgotam20 tentativas locais e exigem429/Retry-After17 nas rotas GET de início e retorno Google. Red observado:5 testes/2 falhas,200 em vez de429, sem erros/skips (`c07-google-limites-red.log`). As duas rotas agora compartilham o orçamento LOGIN por origem/global. Verify afetado114/0 falhas/erros/skips,23,341s (`c07-google-limites-green.log`). Nenhum orçamento foi ampliado. O head anterior `e360ac3` foi enviado à PR250: Secret Scan passou; demais workflows ainda executavam na consulta. Sem merge ou deploy.

Retomada seguinte27/11: João retirou k3s da fila; prioridade permanece concluir/publicar com Compose. Consulta ao head17ca9c2: Maven697/1 falha/0 erros/skips; callback MVC9 passou. Única falha integrada era a expectativa de Location relativo: Tomcat retornou URL absoluta na mesma origem. Asserção corrigida para resolver o destino e exigir URI completa idêntica a `/entrar` na origem local, preservando recusa de host/query/caminho divergentes. Preflight verify14/0,19,697s; green integrado pendente. Compose passou3 jornadas de contas e falhou1 desktop em cadastro/consulta de cliente; diagnóstico ainda sem causa comprovada. Reporter passa a mostrar somente linha da asserção, sem corpo/valor/credenciais, para localizar a falha no novo ensaio; tipos E2E passaram. Imagens, inventário, Flow, Kubernetes e Secret Scan passaram no head17ca9c2; Sonar falhou, ainda sem causa consultada. Nenhum merge/deploy ou alegação de green completo.

Disponibilidade e tela Google: red HTTP3/2 falhas esperadas401; implementado `GET /auth/metodos` anônimo no perfil de sessão com apenas `{google:boolean}`, sem identificadores/segredos. Verify focado17/0 passou. Angular teve red pela chamada ausente de métodos e red pela mensagem ausente no retorno. Tela consulta disponibilidade com timeout, mantém botão oculto até resposta verdadeira e oferece navegação completa para `/auth/externo/google`; falha conhecida mostra mensagem fixa, sem repetir error_description da URL. Mocks de rotas atualizados para o contrato novo; primeira suíte detectou mock incompleto e foi corrigida. Tipos,83 testes Angular+2 Node e build368,70kB passaram. Proxy público ainda não encaminha as rotas novas. Revisão limitada do run imagens46044351278 identificou Maven Central429 na resolução de Surefire; avisos de autenticação Docker Hub expirada têm fallback anônimo separado, sem ler/alterar credenciais. CI completo, Google real e deploy continuam pendentes.

Worker C07/clientes: red90 testes/19 falhas observadas (rotas404 onde contratos exigiam encaminhamento/recusa específica). Implementada allowlist exata de `/auth/metodos`, início/retorno Google, `/clientes` GET/POST, UUID de cliente e shell `/cadastros/clientes`. Lista aceita apenas limite1–20/cursor UUID sem duplicação; callback GET permite somente parâmetros OIDC limitados, estado e código ou erro exclusivos. Exceção cross-site restrita ao callback; state/nonce/JWT continuam validados pelo Spring, não pelo Worker. Redirect302 de início exige destino accounts.google.com/auth esperado, scopeopenid, PKCE S256 e redirect_uri na origem pública; retorno aceita só `/entrar` ou falha fixa, relativo ou absoluto na origem API, reescrevendo para relativo. Corpo de redirect descartado e cookie permanece validado Secure/HttpOnly/Lax/host-only. Destinos arbitrários, duplicações e alterações de scope/redirect/nonce/PKCE recusados. Green: tipos edge,96 testes contrato e4 runtime Cloudflare local; cobertura linhas98,70%, sem deploy. Proteções de tamanho/timeout/origem e redirects genéricos preservadas.

Fechamento de f59b75f: [Maven](https://github.com/Joaomagh/credpay/actions/runs/46045459054/job/140663589155) confirmou699/0 falhas/erros/skips; Compose, Flow, imagens AMD/ARM, inventários, frontend, Kubernetes e Secret Scan passaram. A falha desktop anterior não reapareceu; causa não determinada, não declarada corrigida. Sonar reprovou somente reliability por dois apontamentos `plsql:NullComparison` em V13, IDs AaIeMxCb-Ghzx2yBSali/AaIeMxCb-Ghzx2yBSalj; cobertura nova89,8%, duplicação0 e security/hotspots passaram. Regra Oracle interpreta string vazia como NULL, diferente da semântica PostgreSQL: [Oracle](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/Nulls.html), [PostgreSQL17](https://www.postgresql.org/docs/17/functions-string.html). Refatorar os dois CHECKs da migration ainda draft/não integrada para `char_length(btrim(...)) > 0`, preservando NOT NULL/PK e os cenários reais já existentes para null/vazio/espaço. Não substituir por IS NOT NULL, excluir SQL ou suprimir regra. Novo green SQL/gates será exigido. V13 foi aplicada em fixtures descartáveis CI; nenhuma implantação externa realizada. Mudança de checksum é anterior à integração; não é roteiro de alteração de banco implantado.

QA local de entrada: o primeiro servidor sandbox não ficou acessível; reiniciado somente o servidor próprio em loopback fora dessa restrição, HTTP200 confirmado e navegador acessível. Conferidos foco visível de teclado e viewport375 sem corte horizontal. API8080 ausente, mensagem de indisponibilidade exibida e Google oculto; não comprova login/cliente autenticado manual. Viewport restaurado, aba local fechada e servidor próprio encerrado. Overlay Google local preparado e YAML validado com SnakeYAML2.5 já em cache, sem instalação/interpolação/Docker; primeira tentativa Node não encontrou parser e não instalou pacote. Guia GOOGLE_SETUP documenta etapas pessoais e retorno fixo. João confirmou ausência de domínio e custo zero; workers.dev para frontend e nip.io/sslip.io para API são análise de endereços, sem DNS/certificado/VM/deploy criado. Contrato próximo C02–C04 refinado em BILLING_CONTRACT, ainda sem comportamento implementado.

No head9d8134c, Maven e Flow passaram; imagens passaram na repetição somente do job AMD64 após nova recusa Maven Central429 no download Surefire (run46047869444/attempt2), sem debug ou mudança de teste. Sonar46047869414 passou e a API pública confirmou gateOK,89,8% de cobertura nova,0 apontamentos abertos no recorte e todas as condições atendidas: a formulação por comprimento resolveu os dois apontamentos sem supressão. Compose46047869432 voltou a falhar no cenário desktop de clientes; três demais passaram. O reporter anterior não tinha localização da asserção, então o diagnóstico não foi suficiente para atribuir causa.

Diagnóstico isolado: branch fix/clientes-browser-diagnostics/fcd2ad5 com somente dois arquivos E2E, disparo manual Compose46049424627 para não cancelar Sonar da PR. Subetapas estáticas e localização numérica substituem impressão de erros/corpos/valores; comparações, timeouts,4 jornadas e retries0 preservados. Tipos/listagem4 passaram. Primeiro ensaio real passou4/0 falhas/skips/erros; segunda execução do mesmo código em andamento para investigar intermitência. Instrumentação será levada à PR, sem declarar corrigida uma causa ainda não reproduzida. João reafirmou uso de portfólio para RH, login Google obrigatório e conta inicial vazia; proposta de consulta anônima não foi escolhida. Oracle foi recomendada com validação pessoal por cartão/possível autorização temporária segundo FAQ oficial; cadastro e destino ainda não realizados.

PR250 integrada em main `df45ca5` após todos os checks verdes no head29c8150 (17 exibidos na interface;16 enumerados na consulta API anterior). Maven/Compose/Flow/imagens/inventários/Angular e Sonar passaram, sem contorno de proteção. Sonar89,8%/0 apontamentos novos. Os dois ensaios isolados Compose46049424627 passaram4/0 cada e o Compose final passou as jornadas existentes; a causa das falhas intermitentes anteriores não foi identificada. Instrumentação permanece para futuras ocorrências; não se declara correção causal. Revisão final pelo driver, sem revisão independente nova. Código Google integrado não equivale a projeto/credencial/provedor real configurado ou deploy.

### 9.178 C02 — criação de cobranças

Branch feat/cobrancas a partir de main df45ca5. Contrato em docs/BILLING_CONTRACT.md. Sem nova dependência: BigDecimal/java.time, JDBC e transações existentes. Primeiro recorte: PedidoCobranca e serviço; domínio red23/23 falhas esperadas, green23; serviço red9/9, green9; instante teve red10/1 por nanos e foi normalizado para micros. Verify afetado46/0 em18,099s; preflight seguinte33/0 em18,871s compilou todos os testes sem Docker. Logs ignorados c02-pedido-red/green, c02-service-red/green, c02-instante-red/green e c02-sql-red-preflight. Descrição240 pontos de código sem controles, BRL positivo com17 inteiros e2 casas significativas, data0001–9999, cliente informado; exponentes extremos recusados antes de expandir representação decimal. Serviço usa conta autenticada/cliente da mesma conta, lock/lookup por chave, replay do registro original, conflito sem sobrescrita e Clock. Fixture Map não comprova concorrência/SQL.

Red SQL preparado:9 cenários reais de commit, replay/instante, conflito, escopo da chave, cliente alheio/ausente, concorrência, rollback e constraints diretas. Adapter continua stub e V15 ausente até observar red no runner. `numeric` sem escala com constraints evita coerção silenciosa documentada no [PostgreSQL17](https://www.postgresql.org/docs/17/datatype-numeric.html); [trim_scale/scale](https://www.postgresql.org/docs/17/functions-math.html) permitem verificar casas significativas. Nenhum SQL de persistência implementado neste checkpoint. O teste usa PostgreSQL da baseline, dados fictícios, Clock substituído na fronteira e contexto encerrado após a classe; nenhuma chamada Docker local.

CI operacional: modo manual billing-persistence no workflow já existente, com job e grupo de concorrência próprios. PR/push continuam obrigatoriamente na suíte completa; o foco não gera relatório parcial de cobertura nem substitui gate. Ações/JDK/Maven/imagem mantêm a baseline, sem ferramenta global, segredo novo ou permissão adicional. Sintaxe e disparo real ainda precisam ser confirmados; preflight Java não comprova o ensaio SQL.

### 9.179 Google real — primeiro acesso local assistido

Em27/11/2026, João criou o cliente web local e carregou variáveis privadas no próprio PowerShell. O agente exportou main df45ca50148883971c5dee8290398e3fbf43f4ba para diretório ignorado `.local/google-login-df45ca5`, preservando a frente C02 incompleta, e empacotou somente transacoes-service com Maven offline/skipTests: BUILD SUCCESS em30,441s; log ignorado google-integrated-package.log. Esse comando não executou testes. João construiu a imagem com a tag desse SHA e executou Compose com overlay google-local; banco, RabbitMQ e backend ficaram Healthy, `/auth/metodos` informou Google ativo. Nenhum acesso Docker local pelo agente.

O primeiro fluxo mostrou Google401 invalid_client/client not found. Após copiar novamente o ID para a variável e recriar somente transacoes, João apresentou tela de sessão ativa após entrar com Google real. A hipótese é valor anterior incorreto; não houve inspeção do valor anterior, portanto não atribuir causa exata. A sessão ativa comprova o primeiro acesso local; ainda não comprova reentrada, preservação de cliente, segunda identidade, reinício ou destino público. Não registrar valores de segredo, cookies, códigos OAuth ou identificadores da conta. Próximo ensaio: cliente fictício e saída/reentrada na mesma conta.

### 9.180 Experiência principal de produto — C08

João confirmou que o cliente permaneceu após sair e entrar com o mesmo Google real no ambiente local. Segunda identidade e reinício continuam pendentes. Reafirmou foco no produto de cobranças e pediu Google destacado, cadastro claro, temas claro/escuro, margens, remoção de IDs e do passo Abrir console. Frontend padrão agora exige sessão e inicia em Clientes; legado permanece em URLs anteriores/configuração legado, sem renomear transações aprovadas como recebimento. Google cadastra ou entra pela mesma ação; não foi criado cadastro por senha.

TDD: product-entry-red observou4 falhas/6 passes por imagem/cadastro ausentes, encaminhamento ausente e tema incorreto; product-shell-red1 falha por navegação do simulador ainda principal; product-client-red2 falhas/7 passes por UUID visível na lista/detalhe. Após implementação, foco20/0 e suíte88 Angular+2 controles Node/0. Repetição final com cobertura passou88/0:91,94% statements,86,38% branches e94,77% lines, sem equivaler ao gate remoto Sonar. Primeiro ciclo completo encontrou requisições pendentes em fixture que navegava à entrada autenticada para desmontar a tela; essa rota agora encaminha a Clientes. A fixture passou a desmontar pela consulta sem ID, preservando isolamento/recibo e verificação estrita HTTP. Removido import RouterLink não usado, sem warning no build seguinte.

Build final padrão de produto passou em6,278s,377,81kB; check, check:e2e, check:edge e listagem6 legados/4 contas passaram. E2E existente atualizado para esperar Clientes após login, verificar logout204 e acessar /nova explicitamente nos cenários legados; não executado localmente, guard CI preservado. Runtime Worker4/0 passou. Não há novo SDK, fonte ou framework: imagem SVG local veio do [pacote oficial Google](https://developers.google.com/identity/branding-guidelines), e stylesheet usa tokens claro/escuro. Armazenamento guarda apenas preferência de tema; tokens continuam fora do frontend.

QA com navegador: sessão existente em /entrar foi direto para Clientes, sem nome técnico; lista sem UUID observada; detalhe sem UUID coberto pelo teste Angular. Clientes revisado em desktop escuro e390px claro; saída pelo cabeçalho levou à entrada. Entrada revisada nos dois temas/390px; tema preservado após reload. O dev server4200 anterior não incorporou assets novos e mostrou imagem ausente; prévia própria4301 iniciada com configuração nova serviu HTML/SVG200 e exibiu a marca. Não iniciar Google em4301: retorno cadastrado permanece4200. João precisa reiniciar somente seu Angular para incorporar assets. Prévia temporária encerrada; backend/volumes e credenciais do operador não foram acessados pelo agente.

Skill credpay-frontend e manifesto local1.1.0 atualizados para direção de produto, critérios visuais e QA, preservando regressões legadas. quick_validate.py não executou: alias Python indisponível e launcher sem instalação. Validação alternativa com Java21/SnakeYAML2.5 já em cache confirmou frontmatter/nome/descrição e2 links locais; não equivale a avaliação semântica completa. Sem instalar Python ou dependência nova. Alterações C08 são locais, ainda sem CI/integração/publicação.

Continuidade separada de C02: red SQL9 testes/8 falhas/0 erros observado no [run46055051447](https://github.com/Joaomagh/credpay/actions/runs/46055051447), ausência de cobrancas. V15/JDBC foram implementados depois, com verify afetado46/0 e BUILD SUCCESS em18,421s; green PostgreSQL real permanece pendente. A troca de foco para experiência não converte esse preflight em aceite SQL.

### 9.181 Acabamento do botão Google — 28/11/2026

Pedido visual de João: retirar aspecto de botão dentro do botão. Removidas somente as duas paths da moldura do asset oficial; viewport do SVG ajustado ao glifo20x20, preservando paths, máscara, filtros, gradientes e proporções do G. CSS: espaçamento12px, padding equilibrado, tipografia sans-serif500, borda única, raio12px e estados hover/active/focus. Destino e comportamento OAuth preservados; alteração visual sem red artificial. check e build378,14kB em15,432s passaram; suíte88 Angular+2 Node/0. Logs ignorados google-button-build/tests. QA no4200 confirmou imagem visível sem caixa interna em desktop e390px; foco de teclado com outline contrastante. Viewport restaurado e aba temporária fechada. Nenhuma chamada Docker, dependência, CDN ou mudança de autenticação. Incremento local, sem CI/publicação.

### 9.182 Cadastro próprio C09 — contrato e preparação do red SQL

Em28/11, João autorizou cadastro e-mail/senha além de Google, tema somente sol/lua e retomada do backlog de negócio. Alterou explicitamente mínimo de senha de15 para8 caracteres; limite128 pontos de código, sem trim/truncamento, e política de tentativas mantida. Trade-off em docs/EMAIL_REGISTRATION.md: não alegar atendimento ao mínimo15 recomendado sem MFA. Não há envio/verificação de e-mail, recuperação, MFA ou bloqueio completo de senhas vazadas; não unir conta Google pelo endereço.

TDD local: PedidoCadastroConta red24/24, serviço red3 (2 falhas e1 erro pelo stub esperado), mínimo8 red por rejeição indevida, HTTP red9/9 por404, limites red2/34 por ausência de429. Após implementação, verify focado76/0 em48,699s incluindo domínio/serviço/HTTP/limites e regressão do domínio/serviço C02. Slice MVC passou a importar JacksonConfiguration real para testar recusa de coerção numérica400; não afrouxar para422. Logs ignorados c09-pedido-red, c09-service-red, c09-minimo-oito-red, c09-http-red, c09-limites-red e c09-sql-red-preflight. Warning de CDS/Mockito e aviso de API depreciada anterior preservados; sem nova dependência.

RegistroContaController recebe somente email/senha, limite de corpo8192 herdado do advice real, erro400/422/413 e resposta202 vazia/no-store. ContasEmailJdbc permanece stub e coluna email/migrationV16 não existem neste checkpoint, até observar red real. Sete casos novos em SessaoDemoHttpTest cobrem persistência/conta vazia/hash, duplicação sem alteração, concorrência, constraints, CSRF/login normalizado, resposta genérica e limite antes deCSRF. Foco manual email-registration no workflow existente usa job/concorrência próprios e não publica cobertura parcial; PR/main continuam na suíte completa. Sintaxe YAML validada com SnakeYAML em cache; compilação local não comprova SQL/HTTP integrado. Interface de registro em TDD local, ainda não entregue.

Red real confirmado no run46103287318/job140850334077, headcb5bc02:7 testes,5 falhas e1 erro,0 skips; coluna email ausente, adapter stub e permissão ainda fechada. Depois implementados V16, INSERT único com ON CONFLICT sem sobrescrever, permissão anônima com CSRF e login por email normalizado mantendo usuário legado. Preflight verde76/0 em43,174s; green PostgreSQL real ainda pendente. Nenhuma execução Docker local.

Continuidade C09: suíte completa no [run46103702991](https://github.com/Joaomagh/credpay/actions/runs/46103702991), headec3e2b0, passou786 testes/0 falhas/erros/skips, BUILD SUCCESS em3m03s. Inclui PostgreSQL/RabbitMQ reais, sete casos de cadastro e nove de persistência de cobranças. Assim, C02 SQL tem green real; API/tela de cobranças continuam fora deste incremento. Sessão Google/local anteriores conservadas. Imagens/Flow/inventários também passaram nesse head; outros gates ainda em andamento no corte.

Frontend C09: red5/5 pela ausência da tela; green5/0 de campos/mínimo8/confirmação/CSRF/envio único/limite. Login por e-mail e link de cadastro tiveram red2/10 por ausência de link e recusa indevida do e-mail; suíte final95 Angular+2 Node/0. Worker red2/98 por rotas ausentes e green98/0 (linhas98,70%, branches97,52%); check/check:e2e/check:edge e build387,90kB em5,939s passaram. Novo E2E preserva quatro cenários existentes e acrescenta cadastro/conta vazia/cliente/reentrada em desktop/celular:6 casos de contas, sem alterar retries/deadlines; execução real pendente. QA visual no4200: cadastro desktop/390px, tema claro/escuro apenas ícones, confirmação divergente visível e nenhum POST válido enviado ao backend local antigo. Viewport restaurado/aba fechada. Skill/manifesto1.2.0 e documentação atualizados; sem nova dependência. O container local continua na versão integrada anterior até atualização pelo operador, não presumir cadastro local funcionando por causa da tela.

### 9.183 Revisão do gate e jornada real de cadastro

Head e06ad49 passou Java786/0, frontend, Flow, imagens, inventários, Kubernetes e Compose. No [Compose46104398038](https://github.com/Joaomagh/credpay/actions/runs/46104398038), fases/reinícios e jornadas concluíram; reporter exige6 casos legados e6 de contas sem skips/retry, incluindo cadastro e reentrada em desktop/celular. Isso não atualizou o container local do operador.

O gate Sonar recusou o head: cobertura nova89,6% e duplicação0 passaram, mas confiabilidade4. Apontamentos: java:S1845 nome EMAIL confundível com campo email; java:S5998 repetição de regex; typescript:S8786 nas duas validações; java:S9352 pediu distinguir Clock de outros nomes vistos na análise. Não houve falha de runtime por ambiguidade (suíte786 verde); explicitado @Qualifier("clock") no serviço de cobranças. Validação Java passou a separar partes/rótulos e usar classes simples, preservando a gramática e limites. Nenhuma supressão, exclusão ou alteração de gate.

Helper frontend compartilhado elimina repetição de validação e alinha o formato ao backend. Red19 casos/10 falhas por formatos anteriormente aceitos na UI e limites de parte local/rótulo ausentes; green19 e suíte114 Angular+2 Node/0. Verify Java afetado76/0 em41,841s; check/build388,19kB em5,663s passaram. Logs ignorados c09-email-linear-red, c09-quality-ui-green, c09-quality-green-preflight e c09-quality-build. Revalidação remota do código corrigido pendente; evidência e06 não substitui os gates do próximo head.

### 9.184 Integração C08/C09 e próximo contrato HTTP C02 — 28/11/2026

PR251 integrada na main66256ac após todos os checks aprovados no headc7e651c. Sonar: gateOK, cobertura nova89,9%, duplicação0%, confiabilidade/segurança/manutenibilidadeA, nenhum apontamento novo. Checks de Maven, frontend, Compose, Flow, imagens, inventários e cluster descartável aprovados. Correções de9.183 sem supressões ou aceite de findings. Cadastro mínimo8/máximo128 e limites5/IP/min,10 globais/min por instância integrados. A imagem local do operador permanece anterior; integração não comprova atualização local nem publicação.

Próximo incremento em feat/cobrancas-http: POST/cobrancas com corpo fechado, UUIDs canônicos, decimal exato, vencimento ISO estrito, proprietário vindo da sessão e retorno plano201/no-store sem contaId. TDD MVC red28/27 por rota ausente; o cenário404 foi fortalecido para observar a fronteira de aplicação e falhou isoladamente por chamada ausente, evitando falso positivo por404 do roteador. Após implementação mínima, `CobrancaControllerTest` passou28/0 falhas/erros/skips em40,038s. Logs locais ignorados c02-http-red, c02-http-cliente-red e c02-http-green.

Segurança real ainda não libera a rota. Teste de sessão/CSRF/PostgreSQL preparado em SessaoDemoHttpTest. Limite compartilhado de criação: red1/1 (esperado429, observado200), depois matcher de POST/cobrancas adicionado. `verify` focado em CobrancaControllerTest, PedidoCobrancaTest, CobrancasServiceTest e LimitesDemoTest passou69/0 falhas/erros/skips, Checkstyle0 e pacote em58,210s; log c02-http-preflight. Warnings de APIs deprecated existentes em TransacaoExceptionHandler/ClienteRestartIntegrationTest preservados, sem alteração desses arquivos.

O modo manual billing-http somente seleciona esse ensaio; PRs/pushes continuam usando a suíte completa e não publicam cobertura parcial como completa. [Red real46174197292](https://github.com/Joaomagh/credpay/actions/runs/46174197292/job/141069094975) no a98185c:1 teste,1 falha,0 erros/skips, esperado201/observado403 na criação com sessão/CSRF válidos. Banco/servidor iniciaram; a cadeia negava a rota ainda não declarada. Após observar o red, POST/cobrancas foi incluído no matcher autenticado, mantendo CSRF e denyAll para o restante. Green e gates deste incremento pendentes. Sem acesso ao Docker local, dependência nova ou tela de cobranças publicada.

### 9.185 C02 — jornada de criação e recuperação na aba

O [ensaio HTTP46174588492](https://github.com/Joaomagh/credpay/actions/runs/46174588492) passou no c59aaa1 após o red de9.184. Cobre autenticação/CSRF, criação real, equivalência de decimal no replay, conflito sem sobrescrever, conta alheia/cliente ausente404 e mesma chave independente em duas contas. `verify` local posterior69/0 falhas/erros/skips e Checkstyle0 em47,718s; log c02-delivery-preflight. O teste existente de reinício de clientes foi ampliado para criar uma cobrança, encerrar e reabrir a aplicação, autenticar novamente e comprovar recibo original, conflito e unicidade no banco; essa ampliação aguarda CI.

Angular: rota /financeiro/cobrancas/nova separada da API, seleção de cliente paginada, descrição, valor decimal exato e vencimento civil ISO. CTA Nova cobrança na navegação. BillJournal usa sessionStorage segregado por conta, conserva chave/pedido e recibo sem Number monetário, recusa registro inválido e não apaga corrupção silenciosamente. Armazenamento indisponível bloqueia envio. API compara o recibo ao pedido e descarta resposta de geração anterior de sessão, inclusive novo login na mesma conta. Sem retry automático; falha ambígua preserva o mesmo pedido em reenvio/reload. Após confirmação, outra cobrança exige ação explícita.

TDD local: regras25/red10→green25; API9/red9→green9; journal7/red7→green7; página7/red7→green7; rotas3/red2→green3 (controle legado já verde). Suíte completa165 Angular+2 controles Node passou, tipos e build415,16kB verdes. Worker red2/100 por rotas ausentes→100 verdes, cobertura de linhas98,72%; POST/cobrancas e Location UUID relativo permitidos, shell da nova tela servido, guardas de origem/cookies/bytes/tempo preservados. Novo cenário E2E provoca resposta perdida após commit real, recarrega e reenvia chave/corpo idênticos, recupera recibo sem POST e troca de conta sem dados alheios. Listagem estática:8 jornadas de contas e6 legadas; execução real nova pendente, guards/retries/deadlines mantidos.

QA visual da implementação com fixture fictícia isolada em loopback4311/4312: desktop/celular390×844, claro/escuro, seleção, campos, ação, confirmação, reload, outra cobrança e foco de teclado observados. Fixture não acessa backend/Docker ou dados pessoais; não substitui a jornada real. Servidores próprios encerrados, tema escuro e viewport padrão restaurados, servidor do operador4200 preservado. Nenhuma dependência nova ou publicação externa. Estado integrado/publicado continua separado no backlog.

Refino do primeiro acesso: teste red1/8 por ausência da orientação para cadastrar o primeiro cliente; depois mensagem útil e bloqueio do envio sem clientes. Suíte final166 Angular+2 Node verde. Runtime Worker: primeira tentativa não iniciou cenários (EPERM no diretório padrão de logs e módulo interno indisponível); os mesmos4 testes passaram fora da restrição local, com XDG_CONFIG_HOME e WRANGLER_LOG_PATH restritos ao workspace. Nenhuma dependência/configuração de runtime/teste foi relaxada. Não atribuir causalidade específica ao erro de módulo somente por essa repetição. Skill1.3.0: frontmatter/nome/descrição e2 referências locais válidos com SnakeYAML2.5 já em cache; manifest JSON e UTF-8 estrito conferidos.

Preflight de publicação interrompido pelo scanner antes do commit:3 alertas generic-api-key em constantes de testes que nomeavam a entrada pública do sessionStorage. Revisão confirmou namespace de armazenamento, sem credencial ou autenticação. Variáveis renomeadas para storageEntry/otherEntry conforme a semântica, sem alterar o valor, excluir regra ou adicionar supressão. Testes afetados15/0 e nova varredura staged retornaram sucesso antes do commit; sem supressões novas. Build final415,41kB em7,312s.

**Integração C02:** PR252/main45abfb5 após todos os checks do head3f97001. [Maven46176927840](https://github.com/Joaomagh/credpay/actions/runs/46176927840/job/141077621115):816 testes/0 falhas/erros/skips, build03:12min; inclui reinício/replay. [Compose46176927857](https://github.com/Joaomagh/credpay/actions/runs/46176927857/job/141077698041):8 jornadas de contas e6 legadas sem falhas/erros/skips; resposta perdida após commit e reenvio idêntico passaram em desktop e celular. Frontend, Flow, imagens/inventários AMD64/ARM64, Secret Scan e cluster descartável aprovados. Sonar89,5%,0 apontamentos novos/0% duplicação. Token Docker Hub expirado gerou anotação; fallback anônimo previsto concluiu os pulls públicos e os testes. Renovação pessoal pendente, sem credencial lida/exposta. Não atualiza a imagem local nem publica o site; riscos históricos/banco mantêm seus estados.

### 9.186 C03 — classificação e preparação da consulta por conta

Branch feat/consulta-cobrancas baseada na main45abfb5. SituacaoCobranca usa o instante do Clock no fuso America/Sao_Paulo, independentemente do fuso configurado no Clock recebido. Hoje/futuro sem recebimento é ABERTA; anterior é VENCIDA; recebimento prevalece como PAGA. Exige vencimento/relógio. TDD red7 (2 falhas/5 erros pela operação ainda ausente), depois implementação mínima e verify40/0 falhas/erros/skips, Checkstyle0 em55,034s. Logs ignorados c03-situacao-red/green. Cenário de fronteira02:59:59Z→03:00:00Z com Clock em Tóquio comprovou a virada civil de São Paulo. É regra de domínio local, sem pagamento gravado ou endpoint novo.

Próximo: consulta/lista com cursor UUID, limite1–20, padrãoABERTA, nome do cliente e recebimento por join da própria conta. Leitura de PAGA usa registro de recebimento integral próprio, sem coluna de status ou confirmação fictícia. Preparar constraints do registro para a leitura C03; escrita autenticada/concorrência de recebimento seguem C04. Contrato refinado em docs/BILLING_CONTRACT.md. Sem dependência nova, novo serviço ou ampliação para pagamentos reais.

Serviço:19 testes/red4 falhas+5 erros (10 cenários anteriores de criação verdes); caso adicional de virada durante leitura red1 por operação ausente. Implementação mínima de buscar/listar e suíte afetada50/0 falhas/erros/skips, Checkstyle0 em48,620s. Logs c03-consulta-service-red/green e c03-consulta-virada-red. Uma única captura do Clock por consulta alinha filtro SQL e situação de todos os itens. Lista/cursor imutáveis, nome e recebimento no resultado, sem autor técnico exposto. Cobrança ausente/alheia tem mesmo erro. Adapter continua stub;6 cenários SQL novos preparados junto dos9 existentes, antes de migration/consulta JDBC.

Baseline do lado de leitura: recebimentos integrais únicos por cobrança, proprietário/autor da mesma conta, data civil válida e não posterior à data de registro em São Paulo; instante finito. FK composta usa chave única da cobrança, sem CHECK que consulte outra tabela. Sem copiar valor parcial: a leitura usa o valor original da cobrança. Referências primárias: [constraints PostgreSQL17](https://www.postgresql.org/docs/17/ddl-constraints.html) e [isfinite/AT TIME ZONE](https://www.postgresql.org/docs/17/functions-datetime.html). É preparação para prova SQL, não migration entregue ou escrita manual disponível.

[Red SQL46179466386](https://github.com/Joaomagh/credpay/actions/runs/46179466386/job/141085522250) no8a7ac35:15 testes,2 falhas/4 erros/0 skips;9 cenários anteriores verdes. Novos casos observaram adapter ainda UnsupportedOperation e SQLSTATE42P01 em vez de23503 na tabela ausente. Depois do red, V17 adicionada com PK do recebimento, FK composta/autor próprio, data civil/faixa/futuro relativo ao registro e instante finito. Adapter de consulta usa joins restritos à conta e SQL estático parametrizado para filtro/cursor; não carrega nome por chamada adicional. Asserção de última migration passou de16 para17, preservando os aceites legados. Verify local50/0 falhas/erros/skips e Checkstyle0 em33,545s compila todos os testes; green SQL real ainda pendente. Sem Docker local ou novo índice opcional: a chave única composta é exigida pela FK.

### 9.187 C03 — contrato HTTP e orçamento de consultas

Em30/11, retomada ativa às22:17 de São Paulo: API pública confirmou completed/success do [ensaio SQL46179940718](https://github.com/Joaomagh/credpay/actions/runs/46179940718), head61c3e629ab044c79dc417dbf3f419afcdf12fa2d. O dispatch anterior executou; a leitura de confirmação interrompida por limite de uso não invalidou o run. Isso comprova o ensaio selecionado, não a suíte completa/integração/publicação de C03.

Contrato MVC:18 casos falharam por rotas GET ausentes (404/405), depois lista/detalhe com no-store, conta da sessão, precisão decimal, filtros/cursor estritos e404 uniforme. Primeiro preflight foi barrado por imports não usados e newline; corrigidos antes do red comportamental, sem contar essa falha de estilo como TDD. Limites:2 casos red esperavam429 e observaram200; adicionados matchers de consulta para compartilhar45 operações/conta/min e300 globais/min por instância. Verify local106 testes/0 falhas/erros/skips e Checkstyle0,22,193s; logs ignorados c03-http-red/c03-http-limites-green/c03-limites-red.

Novo cenário SessaoDemoHttpTest#cobrancaConsultaDeveAutenticarIsolarEFiltrarComSessaoReal preparado para ensaio no CI: sessão/cookies reais, duas contas, listagem própria, precisão e404 uniforme. Red real observado no run46553422847/job142322372733, head10279f8:2 testes/1 falha/0 erros/skips, consulta própria esperava200 e recebeu403; criação permaneceu verde. Adicionados somente GET/cobrancas e GET/cobrancas/{id} como authenticated. [Green real46553822345/job142323734175](https://github.com/Joaomagh/credpay/actions/runs/46553822345/job/142323734175), heade981ae8:2 cenários/0 falhas/erros/skips, BUILD SUCCESS observado. Verify afetado106/0 e Checkstyle0 em23,798s após a alteração. Sem Docker local, dependência nova ou deploy. A classificação usa o relógio de São Paulo já testado no domínio/SQL; HTTP não inventa estado pago. Mensagem400 da consulta também teve13 casos red (recebia instruções de criação) e green56/0 com mensagem dos filtros, preservando POST. João pode explicar: a sessão define o dono, filtros só selecionam seus registros e o cursor continua a leitura sem expor outras contas.
### 9.188 C03 — Angular, proxy e revisão visual

Leitura financeira separada do recibo imutável de criação: modelo com cliente/situação/recebimento, parser lossless-json, GETs por conta/geração de sessão e paginação UUID ordenada. Modelo25 casos (red6 por função ausente, demais recusas já passavam com stub), API7 red/green, lista6 red/green, detalhe5 red/green e navegação7 (red3 de rota/menu;4 regressões já verdes). Link de criação para detalhe: red1/8, depois green. Refatoração do instante UTC compartilha validação de data real/microssegundos com criação, sem mudar precisão do dinheiro. Suíte Angular213/0 e2 testes Node; tsc passou. Logs ignorados c03-query-model/api/list/detail/route/receipt-link e c03-query-angular-green; não apresentar fixture visual como dado persistido.

Worker: GETs e shells exatos da lista/detalhe; filtros canônicos, Allow GET/POST nas coleções, sem ampliar query de criação. Testes iniciais123:13 falhas de rota/contrato e1 massa incompleta (omitira metadados,30966bytes); massa corrigida inclui todos os campos/recebimento. Ensaio focado com limite anterior32KiB recebeu502 em vez de200; depois apenas GET/cobrancas passou a64KiB. Limites65536/65537, detalhe32769 e demais respostas32KiB preservados. POST com filtro teve red: esperado400/observado201 antes da distinção por método. Green124 contratos, cobertura de linhas98,77%;8 casos no runtime real Workers com assets do build e fronteiras controladas, sem deploy. Build436,21kB,4,135s. Logs c03-query-worker-*-red/green/runtime e c03-query-build.

QA com Angular real4312 e servidor de fixture fictícia próprio4311, ambos loopback: lista/detalhe em desktop e390x844, claro/escuro, valor de17 dígitos inteiros, filtros, teclado e reload. Sem rolagem horizontal nos recortes; dados de negócio/recebimento manual legíveis, sem UUIDs no conteúdo. Uma captura CDP expirou; AX e captura nativa confirmaram navegação, sem trocar de mecanismo de controle. Override restaurado, tema escuro restaurado e aba fechada. Sessões próprias73773/52654 encerradas comCtrl+C; servidor do operador4200 não foi alterado. Fixture/proxy ficam ignorados em.local; nenhuma conta real foi populada.

E2E preserva8 cenários desktop/mobile e os6 legados, sem reduzir asserts/retries/deadlines ou repórter seguro. Jornada existente de cobrança acrescenta detalhe/reload, filtros aberto/vencida/paga e404 na outra conta; data de vencimento usa48h atrás para não depender do calendário do runner. Tipos/listagem passaram; execução real da jornada e suíte completa/gates ainda pendentes na PR. Skill de frontend1.4.0 registra os critérios de consulta/proxy. Sem nova dependência, pagamento real ou publicação.
### 9.189 C03 — integração comprovada

[PR253](https://github.com/Joaomagh/credpay/pull/253) integrada em30/11 na main39f2916dcbff48e0beabadb91358849c5dde8999. Head revisado5a09d31449514233baaf7dd3a5543dda2abee9da: todos os checks aprovados (UI16/16,17 successful com gate externo). [Maven46557043959/job142334635247](https://github.com/Joaomagh/credpay/actions/runs/46557043959/job/142334635247):860 testes/0 falhas/erros/skips, BUILD SUCCESS,3min46s. [Compose46557043872/job142334762000](https://github.com/Joaomagh/credpay/actions/runs/46557043872/job/142334762000):8 jornadas de contas+6 legadas,0 falhas/skips/erros; ambas as contagens observadas no repórter seguro, incluindo detalhe/reload/filtros/404 da outra conta. Angular, Flow, imagens/duas arquiteturas, inventários, cluster descartável e scanners passaram.

SonarPR253: statusOK, ignoredConditions=false, cobertura nova97,0%, duplicação0%, confiabilidade/segurança/manutenibilidadeA, hotspots100% e0 apontamentos abertos. Descrição final atualizada com evidências antes de Ready for review/merge, sem bypass. Exceção operacional preservada: token Docker Hub expirado/fallback anônimo previsto com pull público/testes efetivamente verdes; renovação pessoal segue pendente. Gate novo não encerra riscos históricos, não promove a candidata PostgreSQL e não publica a aplicação. Git fetch/ff confirmou main39f2916; checkout de trabalho passou a feat/recebimento-manual. Container local do operador permanece anterior.

### 9.190 C04 — domínio/serviço e preparação do red SQL

Recorte continua recebimento integral manual, sem provedor ou movimentação financeira. Contrato refinado: POST de data explícita retorna200/no-store com representação atual da cobrança/PAGA; conta/autor e valor vêm de sessão/cobrança. Cobrança é a chave natural única. Repetição da mesma data mantém instante original; outra data409, sem UPDATE do histórico. Replay existente é conferido antes de validar futuro para tolerar relógio retrocedido. Recebimento não é confirmação bancária.

RecebimentoTest:8 casos, red7 falhas/0 erros (validação/precisão ausentes), depois domínio normaliza micros, exige autor/data/instante e anos0001–9999, recusa futuro no fusoSP e aceita hoje/retroativo. Verify afetado114/0 falhas/erros/skips e Checkstyle0,21,128s. Serviço:9 novos casos red6 falhas/3 erros pelo método ausente, depois resultado integral/PAGA, dono, micros, replay com relógio adiantado/retrocedido,409 sem sobrescrever,404 uniforme, futuro/identidade e falha de escrita propagada. Verify afetado123/0 e Checkstyle0,21,665s; logs ignorados c04-recebimento-domain-red/green e c04-recebimento-service-red/green.

Serviço usa transação Read Committed e nova leitura após tentativa de inserção única; isso é uma decisão derivada das garantias oficiais de [snapshot por comando/conflito invisível no INSERT](https://www.postgresql.org/docs/17/transaction-iso.html#XACT-READ-COMMITTED) e [ON CONFLICT](https://www.postgresql.org/docs/17/sql-insert.html). No preflight, adapter permaneceu stub até observar o red real. Seis cenários SQL novos preparados, total21: persistência/replay original, rollback, duas chamadas e3 desfechos de transação mantida aberta (replay/conflito/rollback). Barreira controla a primeira gravação; pg_stat_activity do banco descartável confirma a segunda conexão realmente esperando Lock antes de liberar commit/rollback, com polling limitado a5s/20ms. Não inferir concorrência por sleep ou chamar memória de prova SQL. Preflight compila todos os testes e executa123/0, Checkstyle0,19,461s; não executa Docker nem comprova SQL. Nova migration/dependência não necessária até este ponto. [Red SQL46560339858/job142345896022](https://github.com/Joaomagh/credpay/actions/runs/46560339858/job/142345896022), head45c10e8:21 testes/0 falhas/6 erros/0 skips, todos os novos erros por UnsupportedOperation na escrita JDBC;15 anteriores verdes. Após observar o red, adapter implementa somente INSERT parametrizado/ON CONFLICT(cobranca_id) DO NOTHING. Verify local123/0 e Checkstyle0 em21,283s após a alteração (c04-recebimento-jdbc-preflight). Green SQL real ainda pendente.
### 9.191 C04 — SQL green e contrato HTTP

[Green SQL46560862735/job142347685990](https://github.com/Joaomagh/credpay/actions/runs/46560862735/job/142347685990), head61f08b940de88011ec48af9f4ae04b95c76e2e60:21 testes/0 falhas/erros/skips, BUILD SUCCESS,33,939s. Inclui as três corridas com Lock observado e commit/conflito/rollback, duas chamadas concorrentes, replay com relógio retrocedido e criaçãoC02 preservada. Nenhum UPDATE do recebimento, nova migration, biblioteca de polling ou Docker local.

MVC:22 casos red por rota POST ausente, depois200/no-store com representação PAGA e valor exato; somente dataRecebimento ISO, sem conta/autor/valor escolhidos, UUID canônico/query e corpo8KiB,400/404/409/422. Verify afetado145/0 e Checkstyle0,23,329s (c04-recebimento-mvc-red/green). Limiter teve preflight de compilação por import ValueSource ausente, corrigido antes do red comportamental; red12/2 falhas observou200 em vez de401/429 para o caminho novo. Matcher agora compartilha12 escritas/conta/min e120 globais/min, depois de autorização. Verify147/0 e Checkstyle0,21,976s; preflight posterior147/0 em19,867s compila testes HTTP reais, sem executá-los localmente (c04-recebimento-limites-red/green/http-preflight).

SessaoDemoHttpTest acrescenta recebimento com sessão/CSRF reais, duas contas, replay/instante, data futura422 sem linha,400 por valor extra,404 uniforme e consulta PAGA/abertas. Teste de reinício mantém todos os aceites anteriores de cliente/criação, acrescentando recebimento original, replay/conflito e contagem única depois de encerrar/reabrir a aplicação. Preset manual billing-http foi ampliado para incluir ClienteRestartIntegrationTest junto dos cenários cobranca*, total4; PR/push continuam com suíte completa e cobertura, sem excluir teste. [Red HTTP46562333895/job142352687026](https://github.com/Joaomagh/credpay/actions/runs/46562333895/job/142352687026), head4148b5c:4 testes/2 falhas/0 erros/skips; recebimento e reinício esperavam200 e receberam403, dois anteriores verdes. Após observar o red, adicionado somente o POST /cobrancas/{id}/recebimento à regra authenticated. Green real ainda pendente. O test-compile passou em12,163s; aviso de API obsoleta localizado por javap na dependência efetiva Jackson3.1.7: JsonNode.asText() está Deprecated e delega diretamente a asString(). Chamadas são de testes, inclusive anteriores; não omitir o aviso nem convertê-lo em falha de negócio, e não ampliar este incremento para migração geral da suíte. Sem publicação ou teste Google pessoal adicional.
### 9.192 C04 — interface, proxy e revisão antes da PR

[HTTP/reinício46563147616/job142355445351](https://github.com/Joaomagh/credpay/actions/runs/46563147616/job/142355445351), head1d012aa2c10e3eae93b69788b46a0e4f388a1ce6, concluiu success após a autorização mínima do POST. Preset continua com quatro casos; o estado final do job foi observado, mas a interface de logs não disponibilizou o resumo agregado nesta leitura. Não declarar contagem final de testes a partir dessa limitação. Além do aviso Jackson dos testes, o compilador mostrou aviso preexistente no TransacaoExceptionHandler: usa HttpStatus.UNPROCESSABLE_ENTITY, enquanto contratos novos usam UNPROCESSABLE_CONTENT. Não houve migração geral de APIs obsoletas.

API Angular:17 casos novos, red15 falhas/2 verdes, depois26 focados verdes incluindo criação anterior. Envia somente data, sessão/CSRF; valor permanece decimal exato, confirmação deve corresponder à cobrança/data/MANUAL/PAGA; snapshot protege contra mutação do chamador e resposta de geração antiga é descartada. Não exige chave idempotente nova. Tela:10 novos, red9/1 antes de implementar. Confirmação explícita/data, bloqueio duplo, falha ambígua com retry manual da mesma data,400/422 corrigíveis com nova confirmação,409 seguido de GET sem sobrescrever,429, reload pago sem POST e troca de rota protegidos. Primeira execução pós-implementação teve duas falhas de checkbox DOM ainda não estabilizado após NgModel; aguardar fixture.whenStable preservou todas as asserções e resultou15/15 focados verdes. Suíte completa240 Angular+2 Node passou; check e tipos E2E passaram. Não houve dependência nova.

Worker:10 contratos novos, red8/126 verdes, depois134 verdes; runtime teve red2/8 verdes e green10. Allowlist acrescenta somente POST/cobrancas/{id}/recebimento, sem query, preservando origem,CSRF, limites8/32KiB e no-store. Upstream do runtime é controlado, não prova hospedagem. Logs ignorados c04-receipt-worker-red/green/runtime-red/runtime-green.

Jornada financeira E2E preserva criação com resposta perdida/reload/replay e inclui resposta de recebimento perdida após commit, retry com mesmo corpo/instante, reload sem POST, filtros Paga/abertas/vencidas e detalhe alheio404. Usa conta cadastrada pela interface própria de cada viewport: revisão identificou orçamento potencial14 escritas na contaA compartilhada frente ao limite12/min, sem ter observado429 no CI. Isolamento da fixture evita interferência sem reduzir quotas, assertions, retries ou deadlines. Cadastro completo fica exercitado; quatro cadastros totais no ensaio ficam abaixo de5/IP/min. Listagem continua8 jornadas de contas, mais6 legadas, execução real ainda pendente na PR.

Revisão visual com servidor próprio4312 e fixture em memória4311, sem Docker ou backend real: desktop e390x844, valor máximo, data/checkbox, confirmação e histórico após reload. Sem overflow horizontal. Mensagem de erro tinha texto#ffb4ac sobre fundo#fff0ef no escuro; tokens danger-surface corrigem para#352124 no escuro e preservam#fff0ef/#af2424 no claro. Cores computadas e aparência revisadas nos dois temas. Fixture não comprova persistência, CSRF ou transação real. Override restaurado, aba e processos próprios encerrados; servidor4200 do usuário preservado. Build final444,22KB/109,77KB estimados,2,846s. Logs locais ignorados c04-angular-green/c04-final-build. Skill frontend1.5.0 registra critérios de recebimento e recuperação. PR, suíte Java completa, Compose, Sonar e integração ainda pendentes.

### 9.193 C04 — diagnóstico da leitura E2E e roteiro do produto

[Maven completo46566279849/job142365923914](https://github.com/Joaomagh/credpay/actions/runs/46566279849/job/142365923914), headb49e6c58f1da9a670f66b375aee016a8de1c138a:908 testes/0 falhas/erros/skips, BUILD SUCCESS,3m45. Esse resultado não substituiu o Compose: [46566279855/job142366088229](https://github.com/Joaomagh/credpay/actions/runs/46566279855/job/142366088229) teve6 legadas/0 e7 contas/1 falha desktop, no acesso ao JSON de abertas após recebimento. Subpassos estáticos no head019104d confirmaram [reprodução46567716384/job142370934899](https://github.com/Joaomagh/credpay/actions/runs/46567716384/job/142370934899) antes da comparação do conteúdo. Não atribuir isso ao filtro SQL ou declarar correção sem investigar.

Instrumentação sanitizada em096bd57 passou [8 contas/0 falhas/erros/skips](https://github.com/Joaomagh/credpay/actions/runs/46669508136/job/142720781620), mas acrescentava um await de metadados. Experimentoa045990 retirou somente esse await, preservando asserções/classificação: [46671322302/job142727273409](https://github.com/Joaomagh/credpay/actions/runs/46671322302/job/142727273409) voltou a7/1 e classificou Corpo de abertas indisponível no navegador, depois de confirmar GET/JSON200, antes de comparar IDs. Mobile passou em todos esses recortes. A leitura da biblioteca efetiva Playwright1.64.1 mostrou que internalBody já aguarda _finishedPromise e depois pede o corpo ao adaptador Chromium; aguardar finished novamente não é uma solução sustentada para esta falha de acesso ao corpo. Não foram publicados mensagem bruta, cabeçalhos, payload ou credencial.

Correção candidata6576035: iniciar a leitura do corpo na resolução de waitForResponse e aguardar essa leitura junto do clique com Promise.all, para não adiar o acesso ao corpo até o término da ação de navegação. Mesmo padrão em abertas/vencidas. Preserva a resposta original, HTTP/metadados, ausência da cobrança paga no corpo e na tela, filtros,8 cenários, retries0 e deadlines45/180s; não troca por nova consulta nem absorve exceção. Tipos E2E passaram. Green real e gates do último SHA ainda pendentes; não tratar um verde isolado de instrumentação como prova causal universal. Referência do contrato da biblioteca: [Response/body/json/finished](https://playwright.dev/docs/api/class-response).

Roteiro C05 em docs/COBRANCAS_DEMO.md separa preparação, atualização local somente de Transações, jornada de produto, confirmação manual e feedback. Bloco PowerShell analisado pelo Parser sem execução; referências locais/UTF8/diff conferidos. Guard de checkout limpo/engineLinux, configuração privada existente, infraestrutura já rodando e saída quiet evitam reutilizar o snapshotGoogleantigo ou imprimir segredo. Não foi executado Docker local, não houve atualização do container de João ou novo aceite Google. Feedback, segunda identidade real e publicação continuam pendentes.

Revalidação independente da candidata PostgreSQL na main39f2916: [46567476985](https://github.com/Joaomagh/credpay/actions/runs/46567476985) falhou nos builds nativos antes do scan por impossibilidade de resolver libxml2=2.13.9-r3. Índices oficiais [x86_64](https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64/APKINDEX.tar.gz) e [aarch64](https://dl-cdn.alpinelinux.org/alpine/v3.24/main/aarch64/APKINDEX.tar.gz) consultados em01/12 oferecemr5, mantendo libcrypto3/libssl3 3.5.9-r1 e su-exec0.3-r0. SHA256 dos índices:85ef692f6ee61d69366db8f85c6345905f6a91da08bed20fbd4a043e88e2879d e672e919d04d589682e3ebbe1203314fb9baf871e726ab3959af8b28c0caf586a. Próximo incremento precisa provar build/probe/scan, sem downgrade ou aceite de achados; não há inventário novo desse ensaio. PR244 está integrada em f42a914ff540b44f389d6988996e214cc5f4685a (ancestral da main), mas isso não promove a imagem ativa nem executa restore. Checkpoint486d203/PR247 preservado. Nenhum pacote foi instalado/executado localmente na consulta de metadados.

### 9.194 C04 — fronteira explícita para observar a resposta financeira

Captura imediata6576035 não resolveu: head5beecf35cc96a32d142dc3f06d16d251bc793d34 teve6/8 contas com falha de leitura nos dois viewports no [PR46673558175/job142735446143](https://github.com/Joaomagh/credpay/actions/runs/46673558175/job/142735446143) e na [execução manual46673798812/job142736222833](https://github.com/Joaomagh/credpay/actions/runs/46673798812/job/142736222833). Árvore do head e do merge sintético daPR conferida idêntica:d11fd205c0b2eb5993bb3b8963af00f2956a5e68. Isso recusou a captura apenas no evento de resposta como correção suficiente; não houve integração desse estado.

Observar a requisição nova em76949dd também não resolveu: [46675505908/job142742312203](https://github.com/Joaomagh/credpay/actions/runs/46675505908/job/142742312203) teve7/8 contas e classificou especificamente No data found no protocolo Chromium para desktop. Antes disso confirmou GET/JSON200, XHR/fetch e ausência de navegação de documento nessa requisição. A comparação financeira não foi executada no caso falho. O diagnóstico delimita indisponibilidade do corpo para o protocolo de automação; não demonstra qual evento interno do Chromium descartou os dados nem falha da consulta SQL. Mensagem bruta e dados não foram publicados.

Novo ajuste somente no ensaio: observarFiltro intercepta exclusivamente o primeiro GET da origem local/filtro ABERTA ou VENCIDA, executa a própria chamada com route.fetch(maxRetries0,maxRedirects0,timeout8s), lê os bytes da resposta real e usa route.fulfill com esses mesmos bytes/status/cabeçalhos. Não fornece fixture financeira, nova consulta de fallback ou retry; exige uma resposta observada. Mantém HTTP200/GET/JSON/no-store nos dois lados, ausência do ID no corpo e na tela; acrescenta os títulos vazios esperados antes de seguir ao próximo filtro. Demais chamadas, criação/recebimento com resposta perdida, reload, isolamento e quantidade8/6 continuam. A fronteira de observação mudou: estas duas respostas são repassadas pelo transporte de testes; o backend/PostgreSQL são reais, mas não se usa o buffer CDP como fonte do corpo. Contrato oficial de [route.fetch/fulfill](https://playwright.dev/docs/api/class-route), sem dependência nova. Tipos/listagem E2E e green real/gates precisam ser conferidos após essa mudança; não declarar a causa interna do navegador corrigida.

### 9.195 C04 integrado e preparação C05 — 01/12/2026

Head revisado ec0a33434f8a440b7f72e58e85ac9b92165ed2a9 integrado na [PR254](https://github.com/Joaomagh/credpay/pull/254), main155ae3ff8de309dcd811a45d3f025af832124e57. GitHub mostrou todos os17checks aprovados e ausência de conflitos antes de Ready/Merge; nenhum gate foi contornado. Maven verify atual46677807694/job142750442512 passou; a contagem908/0 falhas/erros/skips foi observada no b49e6c5, sem alterações posteriores de Java. Angular240+2Node, Worker134contratos+10runtime e revisão visual conforme§9.192. Sonar atual:97,4% cobertura nova, zero apontamentos novos/aceitos e hotspots, duplicação0%, ratingsA e nenhuma condição ignorada. Isso não encerra riscos históricos de dependência.

O ajuste de observação§9.194 passou em duas execuções independentes no mesmo head: [PR46677807878/job142750683153](https://github.com/Joaomagh/credpay/actions/runs/46677807878/job/142750683153) e [manual46678125124/job142751842324](https://github.com/Joaomagh/credpay/actions/runs/46678125124/job/142751842324). Cada uma concluiu8jornadas de contas+6legadas, sem skips/retries; resumo Browser8/0/0/0 lido nos dois logs. A fronteira explícita do transporte de testes permanece; não alegar correção causal interna do Chromium. SQL/concorrência/rollback e HTTP/reinício continuam comprovados separadamente.

Documentação C05 atualiza apresentação do fluxo de negócio e estado integrado; roteiro pessoal preserva volumes e não executa Docker pelo agente. Ensaio de João no novo container, segunda identidade Google, feedback e publicação seguem pendentes. Tentativa de edição em lote por Python encontrou apenas alias Microsoft Store indisponível; não instalou ferramenta, não alterou arquivos e foi substituída por edição direta. Alterações desta etapa são documentais, sem comportamento novo ou exigência de red artificial.

João reafirmou que não pode pagar e perguntou por alternativa sem cartão. Pesquisa oficial registrada em PUBLIC_DEMO_PLAN.md: Oracle exige cartão; Render+Neon é hipótese limitada, não equivalente à pilha Compose nem destino validado. Sono de15min/retomada aproximada1min versus timeout8s, memória, polling/outbox, broker, TLS e cotas precisam de prova. Sem cadastro, upgrade, pagamento, recursos ou mudança de arquitetura autorizada por essa análise. A investigação pode avançar sem depender de dados pessoais.

### 9.196 Retomada — pins operacionais da candidata PostgreSQL — 02/12/2026

Objetivo: remover o bloqueio de resolução observado em46567476985 sem promover a candidata ou alterar volumes. Índices oficiais Alpine3.24/main consultados nas duas arquiteturas confirmam libxml2=2.13.9-r5, libcrypto3/libssl3=3.5.10-r0 e su-exec=0.3-r0. SHA256 x86_64:d42f1b9f5dba0de6bcf23649a1d763b8d85d3d91ab5e976c7323e65af54add86; aarch64:b78769df2cbcd750e23007426d417b93d03daf88c9d75a306afc2f80506ff0c7. Revisões/commits de origem iguais nos dois índices: libxml2 ec25eb188b4f924b346a39bbb40c15c5d384459f, OpenSSL cfb6d6707229d0229667025f983ba271d3c02bec. Metadados em .local/security/postgres-pin-review, sem instalação de pacotes. Uma falha DNS na primeira consulta x86_64 foi resolvida pela repetição da mesma URL; não houve troca de fonte ou redução de verificação.

Decisão: manter o digest oficial e pins exatos, atualizando somente os três pacotes indisponíveis/substituídos no índice. Configuração operacional não exige red artificial; o red de build existente e os controles de relatório são preservados. Aceite requer build, UID/inicialização/SQL/reinício e scan nativos AMD64/ARM64, revisão dos inventários e demais gates no head final. Restauração PR247, promoção, migração local, aceite pessoal e publicação permanecem etapas próprias. O comando gh não está no PATH desta sessão; usar o conector GitHub disponível, sem instalar CLI.

Validação local do primeiro corte f8fc947:7 controles do relatório passaram, inclusive recusa de HIGH depois de preservar evidência; as mensagens HIGH1/HIGH0 são fixtures sintéticas, não scans de imagem. UTF-8 estrito dos4arquivos e git diff --check passaram; push passou pelo hook. Revisão por outro agente confirmou pins, hashes e limites sem achados acionáveis, sem executar Docker. [PR256](https://github.com/Joaomagh/credpay/pull/256) aberta como draft; nenhum run apareceu na primeira consulta após abertura. Este registro não equivale a aprovação do CI.

O [run nativo46948443142](https://github.com/Joaomagh/credpay/actions/runs/46948443142), head3126145, passou build/probe mas recusou corretamente HIGH3/CRITICAL0 nas duas arquiteturas. Inventários selecionados conferidos por SHA256: artefato15641114098/AMD64 22e822a53c27e004b0e5572c69e9c7a35000b57d655106524f962fdbd941490e;15642227568/ARM64 9b7234621441327c19975dc0d7b095c2a5f6ff651657e4aac6a882a0f6453eb9. Os três achados são CVE-2026-140044 em busybox/busybox-binsh/ssl_client1.37.0-r31, correção indicada r32. Os mesmos índices oficiais arquivados contêm r32 nos dois perfis, commit b52cea3aa8201f39769a614bd1a3d422eafc8a1c; secdb oficial Alpine3.24/main confirma o fix. Atualizar estes três pins e repetir o ensaio, sem supressão/waiver. Token Docker Hub expirado continua observado; fallback anônimo executou o build. Disparo manual pela UI confirmado após ausência de runs automáticos; fechar/reabrir PR não comprovou disparo dos demais gates. Causa ainda não estabelecida, sem atribuí-la ao conector ou alterar segurança.

Green nativo: [46949258338](https://github.com/Joaomagh/credpay/actions/runs/46949258338), head58175ed4f0fc70b3c20b5b5729cb37542716d01e, jobs143705767635/143705768228 concluídos success. Controles, build/probe UID70/inicialização/SQL/reinício e scan passaram nos dois perfis. ZIPs selecionados conferidos por SHA256:15642864813/AMD64 28895f40677d29924f36b61273b69b067cbc17ec95a6dba9c7a279a1bc593618;15643532451/ARM64 a2bfc12824c5b94be9684cd40448e3427bf7549b3d1baf464ab37ff4db2bccbc. Imagens63f8573c4fd47cacfeac49071bd882a248d6c4c1ba5a4f7b1b339d9ac9e35b67/AMDe e7fe05104f5801bf81e5acb96bcf5fab5a188a7a47c4e90836143573eb6043a7/ARM, Alpine3.24.4, pacotes corrigidos instalados e UNKNOWN/LOW/MEDIUM/HIGH/CRITICAL0 em cada inventário. Revisão por outro agente confirmou baseline/fix/metadados, sem bloqueantes. Scan vale para esse feed e imagem, não prova ausência futura de vulnerabilidades.

Durante a ausência dos disparos automáticos, o [status oficial](https://www.githubstatus.com/incidents/121bhnw0ptrb) registrava Actions major_outage e Webhooks/PR degradados. Uma consulta posterior já mostrou recuperação/monitoramento. Isso é contexto compatível com atrasos, não prova causal específica desta PR. Foram feitos disparos manuais da candidata e reaberturas da PR; não houve mudança de workflows, permissões ou gates. Integração continua condicionada a Secret Scan, inventários gerais e Sonar no head final; não usar o sucesso nativo como substituto desses gates. Próxima frente após integrar: retomar restore PR247, preservando o red existente e volumes próprios.

### 9.197 Bloqueio de audit no fechamento da candidata — 02/12/2026

No head e7bb21f, Secret Scan46949996409, candidata46949996234 e inventários46949996173 passaram. Sonar46949996265 foi inicialmente cancelado por concorrência com evento atrasado do head anterior58175ed. A repetição do mesmo job no head final concluiu908 testes Transações e340 Processamento sem falhas/erros/skips,240 Angular+2Node,134 contratos Worker+10runtime e build; falhou no audit completo, antes da análise Sonar: HIGH4 propagados de ws8.21.0 por Miniflare/Wrangler/plugin. Não houve falha de teste atribuída ao Dockerfile. Warnings Hikari de conexão recusada em contextos de integração do Processamento permaneceram visíveis; não foi demonstrado que causaram a demora. Os cenários de recuperação do broker têm esperas próprias de até210s; não confundir com erros de asserção ou declarar sua causa corrigida neste incremento.

Experimento mínimo local com Node24.22.1 e npm11.19.1 já existentes no workspace, configs npm vazias próprias e cache do workspace: audit completo do lock original retornou1/HIGH4 (audit-red.json ignorado em .local/security/ws-review). [Advisory oficial](https://github.com/websockets/ws/security/advisories/GHSA-37g9-w4hg-h9qr) identifica CVE-2026-140009, exaustão de memória por Pong automático, e fix da major8 em8.23.0. Metadados npm/licença MIT/Node>=10/SRI registrados antes da resolução em docs/frontend/dependencies-baseline.json. Decisão: override exato ws8.23.0, preservando ferramentas e audit integral; rejeitar o downgrade incompatível sugerido pelo audit. Resolução sem scripts alterou somente versão/URL/SRI de um pacote no lock. Configuração operacional de dependência não recebe teste artificial que apenas espelhe versão; a prova é audit antes/depois, regressões e runtime real do fornecedor. CI final ainda obrigatório.

Revisão dos inventários gerais46949996173: quatro ZIPs conferidos por SHA256, checkout14e614c de merge e7bb21f/abda10cc. Apps JAR/imagem sem achados nas duas arquiteturas. Infra ativa Bookworm17.11 C4/H136/M256/L192/U16; RabbitMQ4.3.7/OTP27.3.4.19 C0/H7/M13/L8/U0. Os7HIGH do broker correspondem a3IDs: CVE-2026-140044 (BusyBox/binsh/ssl_client) e CVE-2026-107494/124709 (libcrypto3/libssl3). São pendências novas de triagem/remediação antes de publicar, sem regressão atribuível ao diff da candidata ou waiver. Alpine oficial17.11 do inventário geral C1/H58 é outro alvo, não a derivada17.12 corrigida. Arquivos selecionados em .local/security/postgres-pin-review/general-<id>.zip; IDs15644080724/15642593070 apps AMD/ARM e15643816124/15642233564 infra AMD/ARM. Limites vendor/portabilidade permanecem.

Validação local após override: npm ci --ignore-scripts --no-fund, tipos Angular/edge/E2E, listagem de jornadas,240 Angular+2Node com cobertura,134 contratos Worker, build e10 testes no runtime local do fornecedor passaram; audit completo --audit-level=low retornou0, sem achados em nenhuma severidade. Logs/JSON próprios ignorados em .local/security/ws-review. Nenhuma atualização global/npm12 foi executada; aviso de nova major não altera a baseline. Instalação mudou somente o pacote ws no lock, mantendo Miniflare/Wrangler/plugin. Repetir CI/gate no head final antes de integrar; scanner limpo hoje não encerra riscos históricos Sonar ou libera publicação.

### 9.198 Integração de segurança e replanejamento do MVP — 03/12/2026

[PR256](https://github.com/Joaomagh/credpay/pull/256) integrada em main c27d9e349836c100c1442caab53cfa9972cb0e09 após11checks verdes no head f33585191d0856f74168f3ce01d9b6dea1b55793, sem revisões pendentes/conflitos. Sonar46955228799/job143727525604 concluiu quality gate PASSED/EXECUTION SUCCESS; frontend46955228997, Secret Scan46955228744, candidata46955228689 e inventários46955228736 passaram. Compose46955228711/job143727864514 comprovou6jornadas legadas e8de contas, sem falhas/skips/erros. Audit completo0 e testes locais anteriores preservados. Avisos históricos de encoding ao analisar PNG/ZIP e os warnings Hikari não foram ocultados nem corrigidos por este incremento.

Revisão final dos quatro inventários gerais: artefatos15645837128/15646411088 apps e15645992021/15646840673 infra, SHA256 conferidos, checkout94d9685 de merge do head final em abda10cc. Zero diferença nos achados selecionados em relação a46949996173; mesmos limites de cobertura e bloqueios do banco ativo/broker. Código integrado não promoveu imagem de banco, alterou volumes ou publicou aplicação.

Retomada da PR247: merge local da main em feat/postgres-alpine-restore gerou8609968; test-restore.sh recebeu somente alterações de teste, depois preservadas no commit local d6e05ca sem push (parênteses do operador JSONB, comportamento de CHECK/PK/NOT NULL e asserção completa após reinício). Bash --noprofile --norc -n e diff-check passaram; restore-fixture.sh continua no-op. O red histórico real é44982708183, não44982708115. Não houve novo red remoto nem implementação de dump/restore. Em03/12 João pediu replanejar para acelerar o MVP para recrutadores; essa implementação foi pausada e preservada. Proposta detalhada em CREDPAY_PLAN§1.1, sem aprovação implícita de perfil público reduzido, destino ou deploy.

### 9.199 Perfil público de cobranças para plataforma gratuita — 04/12/2026

João aprovou o M0: publicar somente cobranças em Cloudflare Workers + Render Free + Neon Free, sem cartão. Render termina o HTTPS na borda e entrega HTTP à aplicação ([Render](https://render.com/docs/free); X-Forwarded-Proto https informado pela equipe Render no fórum oficial), por isso o perfil public-demo, que exige PKCS12 na aplicação, não serve como está.

Decisão: novo perfil `public-platform` (grupo sessao-demo), mutuamente exclusivo com public-demo. Contrato de confiança: SSL da aplicação desligado por configuração explícita; toda requisição exige o token de origem do Worker (comparação constante) e X-Forwarded-Proto com somente valores https — ausência, `http` em qualquer posição ou valor desconhecido devolvem403 antes de CSRF. Tomcat continua com forward-headers-strategy none: o cabeçalho não altera esquema, host ou IP. Cookie JSESSIONID Secure/HttpOnly/Lax/host-only, management em127.0.0.1 e retorno Google somente HTTPS valem como no public-demo. /transacoes fica fora da allowlist da cadeia de segurança (401 anônimo/403 autenticado), listeners/outbox/health Rabbit desligados; Hikari com3 conexões e minimum-idle0 para o Neon poder suspender.

Limites conhecidos: limites por IP usam getRemoteAddr, que atrás do Render é o proxy da plataforma; no destino funcionam como limite global por instância. Sessão em memória se perde em reinício. O Worker passa a aceitar `PUBLIC_PROFILE=billing`, que devolve404 para /transacoes, /transacoes/{id}, /nova e /consultar sem fetch.

TDD local (Windows, JDK21.0.6, sem Docker por regra do projeto): TransportePlataformaConfigurationTest red por exigir PKCS12 → green6/0; caso de porta corrigido no próprio teste (management8080 não colidia com server.port10000). LoginGoogleConfigurationTest red (HTTP local aceito no perfil de plataforma) → green13/0. PerfilPlataformaSecurityTest red (requisição chegou ao controller legado, NPE do mock) → green2/0. Regressões ClienteSecurity, TransacaoController, SessaoDemoPublica*, GoogleLoginSecurity verdes. PerfilPlataformaHttpTest (PostgreSQL real, broker inexistente) e SessaoDemoHttpTest exigem Docker: comprovação somente no CI. Worker: red4 → green139/139 e check:edge. Angular: backend-wake red comportamental3/4 (versão de tentativa única) → green4/4; build production,contas ok.

Imagem infra/render/transacoes.Dockerfile: build Maven3.9.16/Temurin21 fixado por digest, runtime na mesma JRE ubi10-minimal fixada do Compose, usuário10001, SerialGC/C1/heap60%. Render Image CI executa a imagem com --memory=512m --cpus=0.1, só PostgreSQL, mede READY_SECONDS e memória, e confere403 sem token/sem https,cookie Secure, legado401, management fora da porta pública, token ausente dos logs e nenhuma tentativa AMQP. Nenhuma conta, segredo, recurso ou URL foi criado por este incremento.

CI da PR257 (head29086be): Maven verify passou, inclusive PerfilPlataformaHttpTest3/0 com PostgreSQL real e broker inexistente. Render Image CI47398964061 iniciou a aplicação em77,6s (processo84s) com0,1CPU/512MB e17 migrations em0,6s, mas /auth/csrf nunca respondeu pela porta publicada. Causa: o grupo ativa public-platform antes de sessao-demo, e application-sessao-demo.yml sobrescrevia server.address com127.0.0.1; o teste Maven não percebeu porque o cliente estava no mesmo loopback. PerfilPlataformaPropriedadesTest carrega os arquivos reais: red (127.0.0.1) → green2/0 com documento on-profile public-platform no arquivo de sessão. Images CI arm64 expirou em5min dentro de docker exec rabbitmqctl (awaitCompletion sem prazo), depois do fluxo legado APROVADA/replay estável; amd64 passou. Mesmo job já falhou na main em46681545857; não relacionado a este perfil e não corrigido aqui.

Cold start (decisão de João em04/12, "Otimizar e manter acordada"): (1) imagem Render com CDS — treino no build com spring.context.exit=onRefresh, sem banco (Flyway e metadados JDBC do Hibernate desligados somente no RUN), arquivo application.jsa e runtime com -XX:SharedArchiveFile; o smoke exige -Xshare:on aceito e mede READY_SECONDS contra a linha de base de77,6s. (2) keep-api-awake.yml: GET /auth/metodos (sem banco) pela URL pública a cada ~10min, ativo somente com a variável CREDPAY_PUBLIC_URL. Render Free não proíbe isso na documentação oficial; prevê suspensão por tráfego de saída incomum iniciado pelo serviço e pelo limite de750h. A afirmação de que a equipe Render considera ping abuso não foi confirmada: as páginas do fórum redirecionam para domínio sem DNS. Risco aceito por João e documentado em DEPLOY.md com o modo de desligar.


### 9.200 Publicação gratuita e aceite externo — 04/12/2026

Estado publicado: interface e proxy em https://credpay.joaomagdev.workers.dev (Cloudflare Workers Free, Deploy Worker 47415805867), API em credpay-api.onrender.com (Render Free, Blueprint do render.yaml, commit a441d4b), banco Neon Free PostgreSQL17 com conexão direta e `sslmode=verify-full`. Contas e segredos criados por João nos painéis; nada passou pelo chat ou pelo Git. Variáveis `CREDPAY_API_ORIGIN` e `CREDPAY_PUBLIC_URL` no repositório; keep-api-awake respondeu HTTP200 na primeira execução.

Fronteira medida de fora: acesso direto ao Render devolve403 (`/auth/csrf`, `/auth/metodos`) e404 em `/actuator/health`; pela URL pública, telas200, `/auth/metodos`200, cookie `Secure; HttpOnly; SameSite=Lax`, `/clientes` e `/auth/sessao` anônimos401, `/nova`, `/consultar` e `/transacoes`404.

Hurdle: cadastro e login respondiam504 na URL pública. Esperado: concluir dentro do prazo do proxy. Observado: o Worker abortava em7s e o Angular em8s. Hipótese: PBKDF2-SHA256 com600 mil iterações sob JIT limitado a C1 e0,1CPU. Experimento local (JDK21.0.6): C1 ~1,4s por hash por núcleo, C2 ~0,13–0,2s após aquecer. Correção na PR259, com TDD (red por abort em7s/8s): imagem sem `TieredStopAtLevel=1`; Worker espera25s somente em `/auth/registro` e `/auth/login` (demais rotas7s); Angular26s nesses dois POSTs. Força do hash inalterada. Render Image CI com0,1CPU/512MB: cadastro3,5s, logins4,0/1,3/1,4s, pronto em83s (40–48s com C1, 228MiB). Variante com limiares do C2 10x maiores medida e revertida: pronto em72s, mas cadastro13s e primeiro login8,6s. Trade-off aceito: primeiro acesso rápido; o reinício mais lento fica coberto pelo keep-awake.

Aceite externo após o deploy de884d761 (script com contas fictícias `@exemplo.invalid`, senhas aleatórias não gravadas): cadastro202 em1,4–1,8s, login204 em1,3–1,6s, cliente201, cobrança vencida201 listada como VENCIDA, recebimento200 e cobrança em PAGA. Uma segunda conta recebeu404 ao ler cobrança e cliente da primeira, não os viu na lista e recebeu401 ao usar o ID da primeira no cabeçalho. Observado também: limite de cadastro por IP (janela de60s) devolveu429 após repetições do script; atrás do Render ele age como limite global, como já registrado em9.199. Achado menor: a tela de entrada mostra "Sua senha Google fica com o Google." com Google desligado.

Pendentes antes de divulgar o link: quotas/expurgo da demo (M3), texto da tela sem Google, Google em produção (opcional). As contas fictícias de aceite permanecem no Neon até o expurgo.

### 9.201 Limites e retenção da demo pública (M3) — 04/12/2026

Cotas (PR261, acb4214): `LimitesConta.exigirVaga` antes de criar cliente e antes de criar cobrança (depois do replay idempotente e da busca do cliente, para que repetir uma chave nunca esbarre na cota). `ContagemContaJdbc` trava a linha da conta (`SELECT … FOR UPDATE`) antes de contar, então duas criações concorrentes não ultrapassam o limite (teste de integração concorrente). Excesso devolve409 com `cota` e `limite`, distinguível do409 de idempotência; o Angular mostra "Limite da demonstração atingido: até N …". Valores só no perfil `public-platform`: 10 clientes e 30 cobranças; fora dele o limite é `Integer.MAX_VALUE` e a verificação não consulta o banco.

Expurgo (PR262, 2236dd1): migration V18 cria `contas.ultimo_acesso` (default `now()`, índice). Login por senha ou Google bem-sucedido avança o valor (nunca retrocede); falha não registra. `ExpurgoContasDemo` roda a cada hora (atraso inicial de5min) apenas quando `credpay.demo.expurgo.inatividade` existe (P7D no perfil público): seleciona em lotes de50 com `FOR UPDATE SKIP LOCKED` contas inativas sem transações legadas e apaga fisicamente recebimentos, cobranças, clientes, identidades externas e a conta; no máximo20 lotes por rodada. `/auth/metodos` passou a informar `demonstracao` {clientes, cobrancas, inatividadeDias} somente quando as três propriedades existem, e a tela de entrada mostra o aviso; a frase sobre senha Google só aparece com Google ativo.

Hurdle: o primeiro CI da PR262 falhou em `EncerramentoConfirmadoMigrationIntegrationTest`, que fixa a versão final do schema (esperado17, observado18). A causa era a nova migration, não comportamento; a asserção foi atualizada para18. CI final: 947 testes, 0 falhas, incluindo `AtividadeContasJdbcIntegrationTest` (4), `PerfilPlataformaHttpTest` (3) e `ExpurgoContasConfigurationTest` (3).

Aceite externo após o deploy de main 2236dd1 (Deploy Worker e Render Image CI verdes): `GET /auth/metodos` público devolve `{"google":false,"demonstracao":{"clientes":10,"cobrancas":30,"inatividadeDias":7}}`, o que também comprova a API iniciada com V18 aplicada pelo Flyway; `/entrar` exibe o aviso de dados fictícios, limites e apagamento após7 dias, sem mencionar Google. Ainda não observado em produção: a primeira rodada efetiva do expurgo, que só remove as contas de aceite de §9.200 depois de7 dias sem acesso. Limite conhecido mantido: o limite por IP continua global atrás do Render (§9.199).

### 9.202 Endurecimento da demo pública e Google em produção (M3) — 06/12/2026

IP real do visitante (PR264, 5a1d6eb): o Worker passa `CF-Connecting-IP` adiante como `X-CredPay-Cliente-IP`. Quem acessa não consegue forjar esse cabeçalho, porque o Worker só repassa os cabeçalhos de uma lista fechada. A API só usa o valor no perfil `public-platform` (`LimitesDemo.viaProxyConfiavel`) e depois de validar o token de origem do Worker. Ela aceita um único valor no formato IPv4/IPv6; qualquer outro caso volta para o endereço da conexão. Com isso, token, login e cadastro passam a ter limite por visitante, e não mais um limite global atrás do Render (o que corrige o limite registrado em §9.199/§9.201). Criação e consulta já eram limitadas por conta. O red foi observado sem a ligação: em `PerfilPlataformaSecurityTest`, o 31º GET do IP A recebe 429 e o IP B continua recebendo 200.

Cabeçalhos de segurança das páginas (PR264):
- `Content-Security-Policy`: `script-src 'self'`, sem script inline. O `inlineCritical` do Angular foi desligado porque injetava um script inline; `style-src` mantém `'unsafe-inline'`. Também `frame-ancestors 'none'` e `object-src 'none'`.
- `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin` e `Permissions-Policy` restritiva.
- Os cabeçalhos aparecem na URL pública.

Prova de backup: workflow `neon-backup-restore.yml` (semanal e manual), detalhado em DEPLOY.md §8. Ele faz `pg_dump` com papel somente leitura e TLS verify-full, e confere que o resumo (contagens, soma e versão do schema) é igual antes e depois do dump. Depois restaura num postgres:17-alpine fixado por digest, sem porta publicada, e compara de novo. O dump nunca vira artefato. Hurdle: a regra Sonar S2068 (senha fixa) barrou a senha do banco descartável; a solução foi `trust` num contêiner sem porta. Ainda não executado: falta o papel `credpay_backup` e o segredo `CREDPAY_BACKUP_DATABASE_URL`, que ficam com João. Sem esses dois, o workflow avisa e encerra sem falhar.

Aviso de senha (PR265): a tela de entrada não fala mais em recuperação de senha. O cadastro mostra a dica "Guarde sua senha: esta demonstração não envia e-mails."

Google em produção:
- PR266: o Blueprint (`render.yaml`) passou a definir `SPRING_PROFILES_ACTIVE=public-platform,google-login`. Antes, ele sobrescrevia o valor do painel. O primeiro deploy abortou com "Configuração Google inválida" porque faltava `CREDPAY_GOOGLE_REDIRECT_URI`. João preencheu a variável e `/auth/metodos` passou a devolver `"google":true`.
- PR268, primeiro hurdle: o retorno do Google trazia `iss` (RFC 9207) e às vezes `hd`, e o Worker respondia 400. Os dois foram liberados com validação: `iss` precisa ser exatamente `https://accounts.google.com`, e `hd` precisa ter formato de domínio.
- PR268, segundo hurdle: atrás do proxy, o Spring Boot 4 (com `use-relative-redirects` falso por padrão) gerava um `Location` absoluto com o host interno e `http`, e o Worker devolvia 502. O perfil público agora usa `server.tomcat.use-relative-redirects: true`. O red foi observado no CI em `GooglePlataformaRetornoHttpTest`. Capturas de antes e depois ficam em `.local/evidencias/` (fora do Git).
- PR269: a página pública `/privacidade` foi exigida pela tela de branding para publicar o app.
- 06/12: João publicou o app (status de produção, escopo `openid`). O login funcionou com uma conta Google fora da lista de testadores.

Acordar a API (PR267): os agendamentos do GitHub rodavam a cada 6–8 h, não a cada poucos minutos. O Worker agora tem um Cron Trigger gratuito `*/5` (`scheduled` → `wakeApi`), que faz um GET em `/auth/metodos` com o token de origem. Medido: a API respondeu em 0,36 s depois de 21 minutos sem visitantes. O workflow do GitHub ficou como reserva.

Pendente em M3: executar o backup (credenciais de João) e o ensaio de rollback (DEPLOY.md). O expurgo efetivo de §9.201 ainda não foi observado.

### 9.203 QA manual na URL pública e correções de interface — 06/12/2026

Teste manual no navegador, agindo como cliente e com dados fictícios na conta aberta no painel. A jornada cliente → cobrança vencida e em aberto → filtro Vencidas → recebimento → Paga passou. Também passaram: as recusas de nome vazio, de terceira casa decimal e de recebimento sem confirmação ou com data futura; o escape de HTML no nome; o tema persistente; e o celular de 375 px sem rolagem horizontal. O console não mostrou erros de JavaScript.

Achados corrigidos com red observado (Angular e borda):
- `1.500,50` era recusado. Agora ponto agrupa milhar quando há vírgula. `1.500` sem vírgula é ambíguo e é recusado com a orientação "Use vírgula para os centavos. Exemplo: 1.500,00.", para não multiplicar um valor por mil sem aviso. A API não mudou: o Angular envia `1500.50`.
- Mensagens trocadas: "…sem controles" deu lugar a "Informe o nome do cliente…" e "Informe a descrição…". Sem cliente escolhido, a tela diz "Selecione o cliente da cobrança." em vez de "Dados da cobrança inválidos.".
- Cobrança inexistente não oferece mais "Tentar novamente", que não resolvia nada; o link de voltar para cobranças continua.
- Um endereço desconhecido aberto no navegador (`Accept: text/html`) recebe do Worker uma página 404 simples, sem script e com os mesmos cabeçalhos de segurança. Requisições que não são do navegador continuam recebendo o JSON.

Fora deste incremento (docs/MELHORIAS.md): data de recebimento preenchida com hoje, total a receber, edição de cliente, filtro preservado na URL e indicação da conta conectada. As telas sem login não foram reexecutadas neste teste, para não encerrar a sessão do painel.

### 9.204 Prova de backup e restauração do Neon — 07/12/2026

Execução manual 47756810416 do workflow `neon-backup-restore.yml` em main a805ad7, verde: dump de 40K e restauração num PostgreSQL 17 novo, com chaves estrangeiras aplicadas. O resumo saiu igual antes do dump, depois do dump e no banco restaurado: contas=11, clientes=5, cobrancas=4, recebimentos=2, identidades_externas=2, soma_cobrancas=3240.90, versao_schema=18. Nenhuma cópia foi guardada.

Hurdle 1, papel de leitura: um papel criado pela tela do Neon entra automaticamente em `neon_superuser`, que pode escrever, e o `REVOKE` é negado ("Only roles with the ADMIN option…"). O papel feito na tela foi apagado e recriado por SQL com `CREATE ROLE credpay_backup WITH LOGIN; GRANT pg_read_all_data TO credpay_backup;`. Em `pg_auth_members`, o único grupo é `pg_read_all_data`, sem `rolsuper`, `rolcreaterole`, `rolcreatedb` ou `rolbypassrls`. Um papel sem senha não aceita "Reset password" na tela. Por isso o SQL definiu antes uma senha provisória aleatória, que não foi exibida (bloco `DO` com `gen_random_uuid`), e João gerou a definitiva pela tela.

Hurdle 2, formato do secret: duas execuções falharam com o `psql` tentando socket local, porque o valor não começava com `postgresql://`. A PR272 passou a extrair o endereço `postgres(ql)://…` de dentro de `psql '…'`, `DATABASE_URL=` ou de quebras de linha, mascara esse endereço no log e recusa com mensagem clara um valor sem endereço ou com `-pooler`. A terceira execução recusou o valor salvo, que não tinha endereço. Com o endereço completo, a quarta passou.

### 9.205 Ensaio de rollback da demo pública — 07/12/2026

Ensaio feito nos painéis de João, com o site público verificado por `curl` entre cada etapa. Dois marcadores mostraram qual versão estava no ar:
- página 404: HTML no Worker atual, desde a PR271; JSON no Worker anterior;
- retorno Google falso pelo proxy: 302 para `/entrar?falha=google` na API atual, desde a PR268; 502 na API anterior.

| UTC | Etapa | Observado |
|---|---|---|
| 05:33 | Linha de base (Worker d8079ea, API 782ce67) | `/auth/metodos`, `/entrar` e `/privacidade` com 200; 404 em HTML; retorno 302 |
| 05:36 | Cloudflare: rollback para a versão 5946d5ba (cf7a0ec com segredo) | 404 em JSON; rotas com 200 |
| 05:38:42 | Render: rollback para o deploy b2f0e68 | retorno 502 (bug antigo de volta); `/auth/metodos` com 200 durante toda a troca |
| 05:39:58 | Worker restaurado pelo workflow *Deploy Worker* em main | 404 em HTML de novo |
| 05:40:32 | Render: *Deploy latest commit* | retorno 302 de novo; `/entrar`, `/privacidade` e `/cadastros/clientes` com 200 |

O schema não mudou; a V18 é compatível com as duas versões da API.

Aprendizados (DEPLOY.md atualizado):
- Na lista de *Deployments* do Cloudflare, cada publicação aparece em pares: a versão do código (commit) e a versão "Manually deployed", que é a mesma com o segredo `API_ORIGIN_TOKEN` gravado. O rollback deve escolher a versão "Manually deployed"; escolher a do código deixaria o Worker sem token.
- O rollback do Render desliga o Auto-Deploy. Ele foi religado em *After CI Checks Pass*, como no `render.yaml`.
- A página de *Deployments* do Cloudflare às vezes não carrega o conteúdo. Rodar o workflow *Deploy Worker* em main restaura a versão atual da mesma forma.

### 9.206 Painel de totais das cobranças — 07/12/2026

Primeira melhoria de produto depois da crítica externa: a conta passa a ver quanto tem a receber antes de abrir a lista.

- **Contrato:** `GET /cobrancas/resumo` (sessão, `X-CredPay-Conta` opcional, sem query, `no-store`) devolve `{emAberto, vencidas, recebidoNoMes}`, cada um com `{quantidade, valor}`. Em aberto inclui as vencidas, como na lista. Vencida = sem recebimento e vencimento antes de hoje. Recebido no mês = data informada no recebimento dentro do mês corrente. Dia e mês seguem America/Sao_Paulo. A rota literal tem precedência sobre `/cobrancas/{id}`.
- **SQL:** uma única consulta com `count(*) FILTER` e `COALESCE(sum(valor) FILTER …, 0)` sobre cobranças com LEFT JOIN em recebimentos, filtrada pela conta. O valor volta com `setScale(2)`, só para igualar a escala (a coluna já guarda até 2 casas); nada é arredondado.
- **Worker:** `/cobrancas/resumo` entra na allowlist somente para GET; query recusada com 400.
- **Interface:** três cartões acima da lista. O valor chega como texto decimal exato (lossless-json) e a quantidade é validada como inteiro. Se o resumo falhar, a tela mostra "Não foi possível carregar os totais." sem números inventados, e a lista continua funcionando. Trocar filtro ou página não consulta o resumo de novo; "Atualizar lista" consulta. Depois do login, e em endereço desconhecido, a pessoa cai em Cobranças. O Playwright passa por essa tela antes de ir a Clientes.
- **TDD:** vermelho observado por comportamento no serviço (3 asserções), no controller (400 em vez de 200), no Worker (3 × 404) e no Angular (15 falhas, depois 2 da rota inicial). O teste Testcontainers do SQL roda só no CI. O commit propositalmente vermelho para observá-lo lá não foi enviado, então o primeiro resultado observado do SQL é o do CI com a implementação.
- **Publicação:** PR275 (main bcb3b8b), 17 checks verdes.

### 9.207 Cancelamento de cobrança com histórico — 07/12/2026

Decisão de João (07/12): cancelar em vez de excluir. Em cobrança, apagar registro financeiro some com a trilha de auditoria; a cobrança cancelada continua guardada.

- **Schema (V19):** tabela `cancelamentos` (cobranca_id PK, conta_id, autor_conta_id = conta_id, cancelada_em finito), FK composta `(conta_id, cobranca_id)` para `cobrancas`, no mesmo desenho de `recebimentos`. É só tabela nova; a API anterior continua compatível num rollback, mas mostraria a cobrança cancelada como aberta.
- **Regras:** só cobrança sem recebimento pode ser cancelada (409 "Esta cobrança já foi recebida e não pode ser cancelada."). Repetir o cancelamento devolve o registro original, sem novo instante. Registrar recebimento numa cancelada dá 409 "Esta cobrança foi cancelada.". `SituacaoCobranca.CANCELADA` prevalece sobre o vencimento; recebida e cancelada ao mesmo tempo é leitura inconsistente: `CobrancaLeitura` recusa a combinação com IllegalStateException e o classificador só aplica a precedência. A guarda estava no classificador e o Sonar a apontou como exceção alcançável (javabugs:S6416, quality gate do #276); red observado em `CobrancaLeituraTest` e `SituacaoCobrancaTest`.
- **Exclusão mútua:** cancelar e receber travam a linha da cobrança (`SELECT … FOR NO KEY UPDATE`) antes de ler o estado. Em READ COMMITTED, quem chega depois espera o commit e relê o desfecho. `NO KEY UPDATE` impede duas decisões na mesma cobrança, mas não bloqueia as checagens de FK de outras tabelas (`FOR KEY SHARE`). Teste Testcontainers parametrizado prova as duas ordens: a segunda transação fica em `wait_event_type = Lock` e termina com o 409 certo, e a soma recebimentos + cancelamentos fica em 1.
- **Leituras:** em aberto e vencidas excluem as canceladas na lista, no detalhe e no resumo. Novo filtro `situacao=CANCELADA` (API, Worker e lista "Canceladas"). A cobrança cancelada continua contando na cota de 30 por conta.
- **HTTP:** `POST /cobrancas/{id}/cancelamento` com corpo exatamente `{}` (campo extra, `null`, lista ou query → 400 "Envie um objeto JSON vazio, sem query."). A resposta traz `cancelamento.canceladaEm` e não expõe o autor. O Worker encaminha somente POST JSON nessa subrota.
- **Expurgo e backup:** o expurgo de contas inativas apaga `cancelamentos` antes de `cobrancas`; sem isso, a FK quebraria o job horário. O teste de integração do expurgo cobre isso. O workflow de backup/restore passa a comparar também a contagem de `cancelamentos`.
- **Interface:** no detalhe de uma cobrança pendente, "Cancelar cobrança" pede confirmação explicando o efeito ("sai dos totais e das listas em aberto, mas continua no histórico") antes de enviar. Depois do sucesso, mostra "Cobrança cancelada" com o instante em São Paulo, sem formulário de recebimento. Em 409, orienta conferir o registro sem reenviar. O leitor aceita a resposta sem o campo `cancelamento` (API anterior) como "sem cancelamento".
- **TDD:** vermelho por comportamento no domínio (2), no serviço (5 asserções; a trava foi observada pela ordem dos eventos no fake), no controller (10 × 404 e a mensagem antiga), no Worker (3) e no Angular (18). Os testes de SQL, de concorrência e do expurgo rodam só no CI (Testcontainers); o vermelho deles não foi observado. A jornada Playwright não ganhou um passo de cancelamento.

### 9.208 Edição de cobrança pendente com cliente fixo — 07/12/2026

Decisão de João (07/12): a edição muda somente descrição, valor e vencimento; o cliente fica fixo. Para cobrar outro cliente, cancela e cria outra, e o cancelamento deixa rastro. Trocar o devedor de uma cobrança existente apagaria essa história.

- **Schema (V20):** coluna opcional `cobrancas.alterada_em` com CHECK (finita e não anterior a `criada_em`). Sem default e sem mudar colunas existentes: a API anterior continua inserindo e lendo cobranças num rollback.
- **Regras:** só cobrança pendente (sem recebimento e sem cancelamento); recebida → 409 "Esta cobrança já foi recebida e não pode ser alterada."; cancelada → 409 "Esta cobrança foi cancelada.". As mesmas validações de `PedidoCobranca` valem (descrição de 1 a 240 caracteres, valor positivo com até 2 casas, vencimento entre 0001 e 9999), e o cliente e a moeda vêm da cobrança gravada. Alteração idêntica não grava nem marca `alterada_em`. A situação é recalculada: mudar o vencimento para antes de hoje (São Paulo) torna a cobrança vencida, e os totais refletem o valor novo.
- **Concorrência:** a alteração usa a mesma trava de linha (`FOR NO KEY UPDATE`) de cancelar e receber, antes de ler o estado, comprovado pela ordem dos eventos no fake. O UPDATE ainda filtra `conta_id`, `id` e `cliente_id` e exige exatamente uma linha.
- **Efeito na idempotência da criação:** a chave de criação compara o pedido original com a linha atual. Repetir o POST de criação com a mesma chave depois de uma alteração responde 409 (conflito de idempotência). Fica aceito: a tela só repete a criação logo após resposta perdida, antes de qualquer edição. Teste no serviço documenta isso.
- **HTTP:** `POST /cobrancas/{id}/alteracao` com exatamente `descricao`, `valor` (número JSON) e `vencimento` (data ISO). `clienteId`, `moeda`, campo extra, ausência de campo, `null`, lista ou query → 400 "Informe somente descricao, valor e vencimento em JSON válido, sem query.". Valor ou descrição fora da regra → 422. A resposta traz `alteradaEm`. A ação é uma subrota POST, como recebimento e cancelamento, para o Worker reaproveitar as proteções de origem, CSRF, `Content-Type` e tamanho já testadas, em vez de abrir PUT/PATCH no proxy.
- **Interface:** "Editar cobrança" no detalhe de uma cobrança pendente abre o formulário com os valores atuais (valor no formato 1.500,00) e explica que o cliente não muda. O valor ambíguo "1.500" é recusado antes de enviar. Depois de salvar, aparece "Cobrança atualizada." e o fato "Alterada em" (São Paulo). Em 409, orienta conferir sem reenviar. A resposta sem `alteradaEm` (API anterior) vale como nunca alterada.
- **TDD:** vermelho por comportamento no serviço (6), no controller (15 × 404), no Worker (1) e no Angular (11). Os testes Testcontainers (persistência exata, CHECK do instante, versão 20 da migration) rodam só no CI; o vermelho deles não foi observado.

### 9.209 Alterar o nome do cliente — 08/12/2026

- **Contrato:** `POST /clientes/{id}/alteracao` com exatamente `{"nome"}`, sessão, CSRF e `X-CredPay-Conta`. Devolve 200 com `{id, nome}` e `no-store`. Nome segue a regra do cadastro (1 a 120 caracteres, sem controles, espaços das pontas removidos). Cliente de outra conta ou inexistente dá 404, sem distinguir os casos; nome inválido dá 422; corpo fora do contrato, `nome` nulo ou id inválido dá 400.
- **Persistência:** `UPDATE clientes SET nome WHERE conta_id AND id`; o repositório informa se exatamente uma linha mudou. Sem migration. As cobranças leem o nome por JOIN, então passam a mostrar o nome atual — escolha deliberada: é um cadastro, não um documento fiscal.
- **Worker:** `clientChangePath` aceita somente POST na subrota, com as mesmas proteções de origem, CSRF, Content-Type e tamanho das demais escritas.
- **Tela:** "Editar nome" no cadastro do cliente, com formulário preenchido pelo nome atual, "Salvar nome"/"Salvando…", "Descartar", mensagem "Nome atualizado." e lista atualizada na mesma página.
- **TDD:** reds observados — serviço 3, controller 7 (rota ausente), Worker 1, Angular 7 (API 4, tela 3). O teste de repositório com PostgreSQL real roda só no CI.

### 9.210 Interface no padrão do design system — U01, 10/12/2026

- **Decisão de João:** o produto é para pessoas e RH, então o tema claro é o padrão; o escuro fica como escolha da pessoa. Ações seguem "cantos e círculos": agir = pílula (botão só de ícone vira círculo), preencher = 12 px, agrupar = 20 px, e raio externo = raio interno + folga.
- **Tema:** `Theme` começa em `light` e só fica escuro se `credpay.theme` guardar `dark`. Quem já tinha escolhido escuro continua no escuro; valor inválido ou ausente cai no claro. `:root` passou a ter os valores claros, e o escuro mora em `:root[data-theme="dark"]`.
- **Tokens:** `--radius-sm/md/lg/xl/pill`, `--warning(-surface)`, `--brand-mark` e `--brand-panel*` no CSS global. As cores fixas do CSS legado (azuis claros e cinzas da primeira versão) viraram tokens, o que também corrige o campo de cliente branco no escuro e o texto branco sobre o botão de perigo rosado no escuro. O botão do Google mantém as cores da marca Google.
- **Celular:** os filtros de situação viram grade 2×2 com raio `22 px + 4 px` (pílula de 44 px + folga), porque uma pílula com duas linhas vira oval.
- **TDD:** red observado em 3 testes (`theme.spec` 2, `app.spec` 1: esperava `light`, recebeu `dark`); green com a troca do padrão. Suíte Angular 322/322 e build verdes. A conferência visual (claro, escuro, entrada, detalhe, clientes e celular) foi feita com o Angular local e uma API falsa de dados fictícios, fora do repositório, porque Docker estava desligado. Não houve jornada com backend real.

### 9.211 Ensaio de contas instável na leitura do corpo — 10/12/2026

- **Sintoma:** o ensaio de contas falhava às vezes logo após uma resposta 201/200 válida, em `await response.json()` (linhas 118 e 211; também na main em 06/12, no PR de 08/12 e em execuções de 01/12 perto do reenvio do recebimento). O relatório público escondia a mensagem.
- **Causa provável:** `page.waitForResponse` + `response.json()` pede o corpo ao protocolo Chromium depois do fato, e o buffer pode já ter descartado o corpo. O helper `observarFiltro` já evitava isso para GET.
- **Correção:** `observarCorpo` intercepta o POST, faz `route.fetch` sem redirect/retry, guarda o texto e devolve a mesma resposta ao app; usado no cadastro de cliente, no reenvio da cobrança e no reenvio do recebimento. O `safe-reporter` passa a imprimir só uma categoria fixa do erro (`browser-protocol`, `timeout`, `assertion`, `other`), sem mensagem nem dados.
- **Verificação:** `check:e2e` verde, 8 cenários listados, categorias conferidas com mensagens de exemplo. Sem red determinístico possível: é falha intermitente de infraestrutura de teste, e a prova vem das execuções do Compose CI.

### 9.212 Chaves de API e pagamentos `/v1` — G01, 11/12/2026

- **Contrato:** `POST /v1/pagamentos` com `Authorization: Bearer cp_test_…` e `Idempotency-Key` (1–100 caracteres `[A-Za-z0-9._:-]`), corpo `{"valor": <centavos inteiros 1..100000000>, "referenciaExterna"?: <mesmo formato>}` → `202 PENDENTE` com `Location`, `id`, `status`, `valor` (centavos), `moeda: BRL`, `referenciaExterna`, `criadoEm`. `GET /v1/pagamentos/{id}` → 200 ou 404 (inexistente ou de outra conta). Respostas `no-store`, sem cookie.
- **Erros:** sem chave ou chave inválida → 401 (`WWW-Authenticate: Bearer`); rota/método fora do contrato → 403; corpo fora do formato (decimal, texto, `5000.0`, campo extra, `null`) ou `Idempotency-Key` ausente/inválida → 400 sem chegar ao serviço; valor ou referência fora das regras → 422; mesma chave de idempotência com outro corpo → 409.
- **Chave de API:** `POST /conta/chaves-api` (sessão do painel + CSRF) gera `cp_test_` + 32 bytes aleatórios em base64url e mostra o texto uma única vez. O banco guarda só SHA-256 hex e prefixo de 12 caracteres (`chaves_api`, uma linha por conta; gerar de novo invalida a anterior). Usar a chave registra acesso da conta para o expurgo.
- **Segurança:** cadeia `/v1/**` própria (`@Order(1)`): stateless, sem CSRF, contexto só no atributo da requisição. A sessão do painel não autentica `/v1` e a chave não autentica o painel (testado nos dois sentidos). Nos perfis públicos a cadeia exige o mesmo token de origem e HTTPS do proxy, extraído para `SessaoDemoPublica.permitirOrigem` sem o prazo de sessão. Limite por conta: criação 12/min e consulta 45/min, com contadores separados dos do painel.
- **Persistência:** migration V21 (`chaves_api`, `pagamentos`) com constraints de formato, valor 0,01–1.000.000,00 com escala 2, moeda BRL, situação `PENDENTE` e única `(conta_id, chave_idempotencia)`. Idempotência igual à de cobranças: `pg_advisory_xact_lock` por conta+chave → busca → compara → insere. Expurgo apaga pagamentos e chave antes da conta.
- **Fora do G01:** rota `/v1` no Worker e cota de pagamentos por conta ficam para o G04; a URL pública não muda.
- **Verificação local:** domínio 33/33, serviços 12/12, HTTP 35/35 (`PagamentoApiTest`, `ChaveApiControllerTest`), `SessaoDemoPublicaTest` 10/10. Suíte: 805 testes sem Docker verdes; as 30 classes Testcontainers (incluindo `PagamentoPersistenceIntegrationTest`, com 10 threads e a mesma chave criando 1 linha) só rodam no CI.

### 9.213 Decisão assíncrona e ledger em partidas dobradas — G02, 11/12/2026

- **Fluxo:** `POST /v1/pagamentos` continua respondendo `202 PENDENTE`. Um agendador dentro do `transacoes-service` reserva o pendente mais antigo com `FOR UPDATE SKIP LOCKED`, decide (aprova até R$ 1.000,00, recusa acima) e, se aprovado, lança no ledger na **mesma transação** da mudança de situação. `GET` passa a mostrar `APROVADO`/`RECUSADO` e `decididoEm`.
- **Ledger:** `transacoes_ledger` (uma por pagamento e tipo, `UNIQUE (pagamento_id, tipo)`) e `lancamentos` (uma linha por conta, exatamente um lado positivo, escala 2). A aprovação debita `PAGADORES_EXTERNOS` e credita `LOJISTA_A_RECEBER` da conta. Recusa não lança.
- **Garantias no banco:** gatilho de instrução confere ao fim de cada `INSERT` que débitos = créditos por transação (as linhas de uma transação entram num único `INSERT`); gatilhos recusam `UPDATE` em `lancamentos` e `transacoes_ledger` (correção é lançamento novo); `CHECK` impede pagamento decidido sem instante ou de volta a `PENDENTE`; `registrarDecisao` só altera linha ainda pendente e falha caso contrário. O expurgo da conta inteira continua apagando ledger e pagamentos.
- **Custo zero:** consultar o banco a cada 2 s impediria o Neon gratuito de suspender. O agendador só consulta quando avisado: o aviso nasce depois do commit da criação (`@TransactionalEventListener`), na partida (para pendentes de antes de um reinício) e numa varredura a cada 1 h. Lote cheio religa o aviso; falha vai para o log e espera novo aviso ou a varredura, sem laço.
- **Fora do G02:** estorno (lançamento inverso) e webhook ficam no G03/G04.
- **Verificação local:** domínio 6/6 (`PagamentoDecisaoTest`), serviço 3/3, agenda 6/6, API 31/31 e criação com aviso 6/6. Suíte sem Docker: 821 testes verdes. No CI (Testcontainers): `ProcessamentoPagamentosIntegrationTest` (6 processadores simultâneos sobre 30 pendentes, cada um decidido uma vez, 20 transações no ledger, todas fechando e saldo = soma aprovada; segunda aprovação recusada pelo UNIQUE; lançamento desbalanceado e edição recusados pelo banco) e expurgo estendido.

### 9.214 Webhook assinado com reenvio e defesa contra SSRF — G03 (backend), 11/12/2026

- **Configuração:** `POST /conta/webhook` (sessão + CSRF) com `{"url"}` grava a URL e gera um segredo `whsec_…` mostrado só nessa resposta; configurar de novo troca o segredo. `GET /conta/webhook` mostra URL e data, sem o segredo. `GET /conta/chaves-api` mostra prefixo e data da chave ativa, sem o texto. URL fora da regra → 422; corpo fora do contrato → 400.
- **Evento:** a decisão do pagamento grava a entrega (`entregas_webhook`, outbox) na mesma transação, só se a conta tiver webhook; corpo JSON congelado `{id, evento: pagamento.aprovado|pagamento.recusado, criadoEm, dados: {id, status, valor, moeda, referenciaExterna, criadoEm, decididoEm}}`; `UNIQUE (pagamento_id, evento)`.
- **Envio:** `POST` com `CredPay-Evento`, `CredPay-Entrega` (id para o receptor deduplicar) e `CredPay-Assinatura: t=<epoch>,v1=<hex HMAC-SHA256 de "t.corpo">`. Só 2xx conta como entregue; 3 tentativas com 1 min entre elas e depois `FALHOU`. Reserva com `SKIP LOCKED` numa transação curta (tentativa contada, prazo de 30 s); o HTTP acontece fora dela.
- **SSRF:** no cadastro, só `https`, sem usuário/senha/fragmento, sem `localhost` ou IP interno literal. No envio (barreira definitiva), o resolvedor de DNS do Apache HttpClient 5 recusa o host se **qualquer** endereço for interno (loopback, privado, link-local/metadados, CGNAT, ULA, multicast etc.) e a conexão usa exatamente os endereços validados, sem segunda consulta que um DNS rebinding pudesse trocar. Sem redirect, sem retry automático, sem cookies, tempo limite de 5 s e resposta fechada sem ler o corpo. `credpay.webhooks.permitir-rede-local=true` só para o Compose local.
- **Dependência nova:** `org.apache.httpcomponents.client5:httpclient5` 5.5.2 (core 5.3.6), versão gerenciada pelo Spring Boot. Motivo: o `HttpClient` do JDK não permite trocar o resolvedor de DNS, então não fixa o IP validado.
- **Segredo em claro no banco:** o HMAC precisa do segredo legível (diferente da chave de API, que é só hash). Proteção atual: credencial do banco fora do repositório e troca do segredo a qualquer momento. Cifrar com chave da aplicação fica como melhoria se houver dado real.
- **Custo zero:** o agendador de envio também não consulta o banco ocioso; acorda com o aviso pós-commit, na partida e na varredura de 1 h; com pendentes futuros, olha a cada 30 s até a fila zerar; falha espera 30 s.
- **Verificação local:** domínio 45/45 (`WebhookSegurancaTest`), cliente HTTP 4/4 contra servidor de loopback (bloqueio de IP interno inclusive via `localhost`, cabeçalhos assinados, sem redirect, tempo esgotado), entregas 6/6, configuração 4/4, agendas 4/4, HTTP 11/11. Suíte sem Docker: 896 verdes. No CI: `WebhookPersistenceIntegrationTest` (corpo congelado, UNIQUE, reservas simultâneas sem duplicata, constraints) e expurgo estendido.
- **Falha de CI corrigida:** o primeiro CI da PR quebrou a subida dos contextos sem o perfil da demonstração (`required a bean of type ClienteWebhook`): o serviço de entregas existe em todos os perfis, mas o cliente HTTP só no perfil `sessao-demo`. A suíte local não pegou porque esses contextos dependem do Docker. Agora o cliente existe em todos os perfis e só o agendador fica no perfil da demonstração, com `@EnableScheduling` restrito a ele. `EntregaWebhooksConfigurationTest` (sem Docker) cobre os dois perfis e o desligamento. O tempo limite virou constante de 5 s.
- **Tela `/conta/integracoes`:** menu "Integrações". Mostra o prefixo da chave e a URL do webhook; gerar chave ou salvar o webhook revela o texto completo uma única vez, com botão de copiar e "Já guardei" para esconder. Nada vai para storage do navegador. Trocar uma chave existente pede confirmação. A resposta é validada contra o contrato (formato `cp_test_`/`whsec_`) antes de aparecer, e a regra do servidor (422) é mostrada. O Worker encaminha `GET`/`POST` de `/conta/chaves-api` e `/conta/webhook` sem query e só com origem própria; serve o shell da rota. Verificação: tela 9/9, Angular 331/331, Worker 163/163, build ok; conferência visual com backend fictício em loopback no desktop e em 375 px, sem rolagem horizontal.

### 9.215 Estorno total, cota de pagamentos e /v1 pela URL pública — G04, 11/12/2026

- **Estorno:** `POST /v1/pagamentos/{id}/estorno` (Bearer, sem corpo) devolve 200 com `status: ESTORNADO` e `estornadoEm`. Só um pagamento `APROVADO` pode ser estornado; `PENDENTE` ou `RECUSADO` dá 409 com a situação atual; pagamento de outra conta dá 404. A operação é idempotente pela situação: repetir devolve o mesmo resultado sem novo efeito.
- **Concorrência:** `SELECT … FOR UPDATE` na linha do pagamento enfileira estornos simultâneos; o segundo já lê `ESTORNADO`. Na mesma transação acontecem o UPDATE (`WHERE situacao = 'APROVADO'`), a transação `ESTORNO` do ledger com partidas inversas (débito `LOJISTA_A_RECEBER`, crédito `PAGADORES_EXTERNOS`) e a entrega `pagamento.estornado` na outbox, com `estornadoEm` em `dados`.
- **V24:** `estornado_em`; `ESTORNADO` existe exatamente quando há instante, e esse instante nunca é anterior à decisão. Tipo `ESTORNO` no ledger (segundo estorno barrado pelo `UNIQUE (pagamento_id, tipo)`) e evento `pagamento.estornado` na outbox.
- **Cota:** `credpay.demo.cotas.pagamentos` (100 no `public-platform`, ilimitada sem a propriedade) é conferida depois da busca pela chave de idempotência: repetir um pedido já gravado nunca esbarra na cota. Cota cheia: 409 `{cota: "pagamentos", limite}`.
- **Worker:** encaminha `POST /v1/pagamentos`, `GET /v1/pagamentos/{uuid}` e `POST /v1/pagamentos/{uuid}/estorno`. Repassa `Authorization: Bearer` só nessas rotas; nunca repassa cookie para elas nem devolve `Set-Cookie` delas (502 se vier). Sem `Origin`, a chamada é aceita (servidor ou `curl`); um navegador de outro site, ou `Sec-Fetch-Site: cross-site`, recebe 403. Estorno com corpo dá 400; query dá 400; formato fora disso dá 404.
- **Verificação local:** domínio do estorno 4/4, serviço 12/12, API 35/35, cotas 4/4, Worker 167/167 (cobertura de linhas 98,99%), typecheck do edge e do app ok. Suíte Java sem Docker: 913 verdes. No CI: estornos simultâneos (6 threads, um único `ESTORNO`, saldo a receber zerado, um único evento), guardas do V24, contagem de pagamentos na cota.
- **Publicado (12/12):** G01–G04 integrados na `main` (PR284–287, head 071b00c). Worker publicado pelo workflow; API publicada pelo Render às 02:24 depois que o Sonar da `main` voltou a passar (§9.216). Na URL pública, sem chave válida: `POST /v1/pagamentos` 401, `GET /v1/pagamentos/{id}` 401, `POST …/estorno` 401, POST com `Origin` de outro site 403, `/auth/metodos` 200.
- **Teste público com chave real (12/12, João):** com uma chave `cp_test_` gerada por ele na tela, que não passou pelo chat, o roteiro local criou um pagamento PENDENTE. A repetição com a mesma `Idempotency-Key` devolveu o mesmo id. A consulta mostrou APROVADO, o estorno devolveu ESTORNADO com instante, e o estorno repetido devolveu ESTORNADO sem novo efeito. G04 concluído.

### 9.216 Gate do Sonar na `main` e deploy parado do Render — 12/12/2026

- **Observado:** depois dos merges do G, o `/v1` público respondia 502. A API antiga não tinha a cadeia `/v1`, caía na cadeia de sessão, que devolve `Set-Cookie`, e o Worker barra isso com 502.
- **Causa:** o Render publica só "After CI Checks Pass", e a análise SonarQube da `main` falhava desde 09/12 (c4c9c2b) em `new_security_rating`. A API provavelmente não recebeu deploy entre 09/12 e 12/12. O único achado aberto era `docker:S6470` em `infra/security/postgres-candidate/Dockerfile:22` (`COPY --from=prepared / /`): um antigo *security hotspot* que a SonarCloud converteu em issue (tag `former-hotspot`) e que nunca tinha sido revisado.
- **Decisão de João (12/12):** marcar como falso positivo. O `COPY` copia o sistema de arquivos de uma etapa interna do próprio build (imagem PostgreSQL fixada por digest mais pacotes) para uma camada única, de modo que o scanner veja os bytes publicados. Não copia o contexto do host, então arquivos locais e segredos não entram. A justificativa está no comentário do achado, sem compartilhamento com a Sonar. Não muda os seis riscos históricos, que continuam sem waiver.
- **Resultado:** gate da `main` OK. Rerun da análise no 071b00c verde (run 48921700971). Render publicou e o `/v1` passou de 502 para 401 com chave inválida.

### 9.217 Área de desenvolvedores e cópia com permissão negada — 12/12/2026

- **Problema relatado por João:** a tela Integrações aparecia no menu ao lado de Clientes e Cobranças sem dizer para quem era, e o botão Copiar não fazia nada.
- **Causa da cópia:** o botão usava só `navigator.clipboard.writeText`. No navegador embutido do app, a chamada falhou com `NotAllowedError: Write permission denied`, e o erro era engolido sem aviso.
- **Correção:** se a API falhar, o campo é selecionado e o botão usa `document.execCommand('copy')`. Se isso também falhar, o texto continua selecionado e a tela orienta usar Ctrl+C. Vale para a chave e para o segredo do webhook.
- **Interface:** o item virou **Desenvolvedores**, num grupo **Avançado** separado no menu, mantendo a rota `/conta/integracoes`. O topo da tela diz para quem ela serve ("loja online ou sistema próprio") e que quem só usa cobranças não precisa mexer ali. Há três passos ("Como funciona") e um exemplo de `curl` recolhido, com o endereço do próprio site, a chave lida da variável `CREDPAY_CHAVE` (placeholder anterior foi barrado pelo Gitleaks, regra `curl-auth-header`) e o valor em centavos. Nenhuma API mudou.
- **Verificação:** 5 testes novos ou ajustados, red antes da mudança (menu, texto, exemplo, cópia por seleção, falha total). Suíte do frontend 335/335, `check` e build ok. Revisão visual em fixture local: celular, desktop, claro e escuro. O Copiar mostrou "Copiada" no navegador embutido, que antes negava a cópia.

### 9.218 QA manual na URL pública e rotas negadas pela sessão — 12–13/12/2026

- **Escopo:** pedido de João depois do fechamento do MVP. Conta dele, dados fictícios, navegador do app, só cliques na tela (exceto a chamada `/v1` e a conferência do HMAC).
- **Achado grave:** editar cliente, editar cobrança e cancelar cobrança respondiam **403** na produção. A tela tratava o 403 como sessão inválida e voltava para Cobranças sem salvar nada.
- **Causa:** `SessaoDemoConfiguration` autoriza uma lista fechada de `POST`, e `/clientes/{id}/alteracao`, `/cobrancas/{id}/alteracao` e `/cobrancas/{id}/cancelamento` nunca entraram nela, então caíam no `denyAll`. Os testes dessas rotas usam `@WebMvcTest` e excluem essa cadeia, por isso passaram no CI. As três funções (PR276–278) nunca funcionaram com a segurança real; a falta de deploy entre 09/12 e 12/12 (§9.216) escondeu isso até agora.
- **Correção (PR292):** teste em `SessaoDemoHttpTest` pela cadeia real (sessão, CSRF, Testcontainers). Red no CI: 403 onde se esperava 200, 1 falha em 1231. Depois, uma lista única de escritas do produto para os perfis legado e público, para não divergirem de novo. Também o estilo do campo "Novo nome", que ficava sem as regras dos outros campos. Todos os checks verdes.
- **Reteste na produção depois do deploy:** renomear mostra "Nome atualizado." e o nome novo aparece nas cobranças. Editar cobrança mostra "Cobrança atualizada." com "Alterada em". Cancelar deixa a cobrança "Cancelada" e ela sai dos totais em aberto.
- **Também passaram:** criar cliente; criar cobrança, com vencida aparecendo como "Vencida"; receber (Paga); totais conferidos a cada passo; tela Desenvolvedores logada; Copiar da chave e do segredo, na produção.
- **Webhook real:** com o webhook.site, autorizado por João, `pagamento.aprovado` (R$ 50,00) e `pagamento.recusado` (R$ 1.500,00) foram entregues. A assinatura `t.corpo` conferiu com HMAC-SHA256 do segredo, e um corpo adulterado não conferiu. A conferência rodou na própria página, sem o segredo passar pelo chat.
- **Limite observado:** o filtro local sem Docker exclui `*HttpTest`, mas não `SessaoPublicaHttpsTest`, que então falha localmente por falta de Docker. Não afeta o CI.

### 9.219 Design system do frontend e confirmação antiga em "Nova cobrança" — 13/12/2026

- **Confirmação antiga (PR294):** a tela guarda o pedido na aba para que recarregar nunca crie cobrança duplicada, mas também guardava o recibo já confirmado depois da saída por link. Então "Nova cobrança" reabria a confirmação anterior. Agora sair da tela limpa o recibo confirmado; recarregar ainda restaura; pedido sem resposta continua guardado. Teste vermelho antes da correção.
- **Visual:** João achou a interface "amadora". Causa no código: `styles.css` com 1.116 linhas e a mesma classe redefinida em várias camadas (a navegação em cinco lugares), tamanhos de app de celular no computador e fonte Inter declarada mas nunca carregada.
- **Decisão de João:** CSS próprio no estilo shadcn/ui, continuando em Angular, em vez de Spartan + Tailwind ou Angular Material. Mesma aparência, sem trocar componentes nem refazer testes. Única dependência nova: `@fontsource-variable/inter` 5.3.2 (OFL), servida pelo próprio site, compatível com a CSP `font-src 'self'`.
- **O que mudou:**
  - um conjunto único de tokens (cores claro/escuro, tipografia, cantos 6–16px, altura de controle);
  - menu lateral compacto;
  - cobranças como tabela com colunas fixas e cabeçalho;
  - selo de situação por cor (em aberto âmbar, vencida vermelha, paga verde, cancelada cinza);
  - inicial do cliente na lista;
  - campos com um só estilo global;
  - títulos sem o ponto final verde;
  - menu do celular em três colunas iguais.
- **Alvo de toque:** 44px em `pointer:coarse`; com mouse, 32–40px, acima do mínimo de 24px do WCAG 2.2. O guia do frontend foi atualizado.
- **Verificação:**
  - 337 testes do frontend, build e tipos do E2E ok;
  - E2E atualizado para os títulos sem ponto (roda no CI);
  - revisão visual local com servidor de dados fictícios só em loopback (`.local`, fora do Git), claro/escuro, 1280px e 375px, sem rolagem horizontal;
  - capturas do README refeitas com Edge via Playwright, sobre os mesmos dados fictícios.
- **Produção (13/12, conta de João):** a fonte Inter carrega (`document.fonts` confirma); o CSS novo é servido; a lista mostra a tabela nova. "Nova cobrança" ainda mostrou uma vez a confirmação gravada antes da PR294; depois de sair por "Voltar para cobranças", abriu o formulário vazio e a aba ficou sem o registro.

### 9.220 Retorno do Google cortado em 7 s pelo Worker — 15/12/2026

- **Sintoma (João, produção):** depois de escolher a conta Google, a página mostrou o JSON `{"erro":"Não foi possível concluir a operação."}` em `/auth/retorno/google`. Ao tentar de novo, a tela de entrada mostrou "Não foi possível entrar com Google".
- **Causa provável:** o texto é do Worker (`failure`), não da API. O retorno era encaminhado com o limite comum de 7 s, mas ele troca o código no Google, valida o token e cria ou carrega a conta, muitas vezes com o Neon acordando (pool com `minimum-idle: 0`). Ao passar de 7 s o Worker respondia 504 em JSON; a API seguia e consumia o código, então a nova tentativa caía em falha. Sem acesso aos logs do Worker, o status exato não foi observado.
- **Correção (TDD):** o retorno usa o mesmo limite de 25 s do login com senha; qualquer resposta que não seja o redirecionamento validado vira `302 /entrar?falha=google`, sem repassar cookie. Desvio de destino continua recusado, agora mostrando a tela de entrada em vez do JSON.
- **Red/green:** 5 testes falharam (502 em vez de 302; corte aos 7 s) e passaram após a mudança; suíte do Worker 168/168 com cobertura e `check:edge` ok.

### 9.221 Biblioteca própria de ícones — 15/12/2026

- **Pedido de João:** usar a skill [generate-icons](https://github.com/sergiobanhos/generate-icons) (MIT) para gerar os ícones. O repositório foi lido antes de rodar: scripts Python só com biblioteca padrão, sem rede nem execução de comandos. Python 3.12 instalado pelo winget com autorização de João; scripts rodados com `-I`, trabalho em `.local/icon-work` (fora do Git).
- **Estilo derivado do design system:** traço único 1,7 com pontas arredondadas (o mesmo do `cp-icon` anterior), grade 24, cor herdada do texto; catálogo com estados e tema escuro usa `--muted`, `--text` e `--primary`. João aprovou a amostra de 8 ícones antes da biblioteca completa.
- **Resultado:** 17 ícones originais, validados pela skill sem erros nem avisos. Os traços antigos saíram. Cobranças passa a usar um recibo no menu; o prédio de banco fica só no simulador legado.
- **Código:** fonte em `frontend/icons/` (`icons.json`, `icon-style.json`); `src/app/icon-shapes.ts` lê `icons.json` no build (um gerador separado derrubou a cobertura do código novo para 61,5% no Sonar e foi retirado); `cp-icon` desenha `path`, `circle` e `rect` com tipos estritos.
- **TDD:** `icon.spec.ts` falhou primeiro (sem círculo do relógio; recibo com 1 traço em vez de 4) e passou após a troca. Suíte 340/340 e build ok. Conferido no app local com dados fictícios, temas claro e escuro.

### 9.222 API pronta para a VM Oracle — 15/12/2026

- **Motivo:** o Render Free dorme após 15 min sem acesso e o início leva 30–60 s, o que já cortou o login com Google (§9.220). João tem uma VM Oracle (12 GB) que hospeda outros projetos atrás de um Caddy compartilhado e autorizou preparar a mudança ("prepara").
- **Preparado em `infra/oracle/`:** `compose.yml` com a mesma imagem do Render, rede externa `borda` sem portas publicadas, 768 MB, raiz só leitura, `/tmp` em memória, sem capabilities e `no-new-privileges`; `.env.example` só com valores fictícios; bloco do Caddy; README com subir, testar, trocar, voltar e desligar.
- **Sem mudança de URL:** o Worker continua em `workers.dev`; só `CREDPAY_API_ORIGIN` passa ao endereço sslip.io da VM. O retorno do Google segue pelo Worker. Banco continua no Neon. O IP da VM não foi versionado.
- **Conferido:** imagens base fixadas são multiarquitetura (amd64 e arm64); a API responde `/actuator/health` sem token e 403 nas demais rotas sem o token do Worker, o que permite testar o caminho sem expor segredo. O Caddy define `X-Forwarded-Proto` https, exigido pela API; sem `encode`, porque o Worker recusa resposta comprimida.
- **Não verificado:** nenhum `docker compose` foi executado pelo agente (AGENTS.md §5); a subida, o certificado do sslip.io e a troca no Worker são de João. A `/v1` continua simulada: outro projeto pode demonstrar a integração, não cobrar de verdade.
### 9.223 Alerta do semver no npm audit — 16/12/2026

- O aviso GHSA-rfgr-cjwv-66j6 (ReDoS moderado no semver até 7.8.5) passou a falhar o `npm audit` do CI em toda PR. A linha 22.2 do Angular (inclusive 22.2.8) ainda depende de 7.8.5; a correção oficial só existe na 22.3. Seguindo o padrão já usado para vite e ws, `overrides` fixa `semver` 7.8.6 (patch). Depois: `npm audit` sem vulnerabilidades, build ok, 340 testes da interface e 168 do Worker. Remover o override quando o Angular subir para 22.3.

### 9.224 API migrada para a VM Oracle — 16/12/2026

- João executou o roteiro de infra/oracle pela VM (SSH, `.env` com os valores do Render, `chmod 600`). O build ARM no servidor levou 61 s e a API iniciou em 14,7 s, conectada ao Neon (PostgreSQL 17.12).
- A primeira edição do Caddyfile pelo `nano` não foi gravada: TLS falhava com `handshake failed` e o log do Caddy listava só os outros dois domínios. Acrescentar o bloco com `tee -a`, conferir com `grep` e recriar o Caddy resolveu. O runbook passou a exigir essa conferência.
- Teste direto: `/auth/metodos` 403 (API recusa sem token). `/actuator/health` dá 404 por fora porque a gestão fica em 127.0.0.1:9000; o runbook dizia 200 e foi corrigido.
- Com autorização de João, `CREDPAY_API_ORIGIN` foi trocada de `https://credpay-api.onrender.com` para o endereço da Oracle e o [Deploy Worker](https://github.com/Joaomagh/credpay/actions/runs/49869327094) passou. Pela URL pública: `/` 200 em 0,26 s, `/auth/metodos` 200 (Google ativo) em 0,98 s, `/auth/csrf` 200. João confirmou o login com Google e os dados.
- A URL pública não mudou. O Render segue como reserva até ~19/12; voltar é recolocar o valor antigo e rodar o Deploy Worker.

### 9.225 Deploy automático da API na Oracle — 17/12/2026

- Pedido de João: a API na Oracle só atualizava à mão. Não há registro de imagens, então a VM reconstrói a imagem a partir do commit; `infra/oracle/atualizar.sh` avança o clone só por fast-forward até um SHA que esteja na `main`, guarda a imagem atual como `credpay-api:anterior`, reconstrói, troca o container e espera `/actuator/health` (inclui o banco) por dentro do container. Se não ficar saudável em ~3 min, volta para a imagem anterior e sai com erro.
- Sem healthcheck contínuo no Compose: consultar o banco a cada intervalo impediria o Neon de suspender e gastaria a cota de computação. A saúde é conferida só durante a atualização.
- `deploy-oracle-api.yml` roda depois do Render Image CI verde em push na `main` (a mesma imagem construída e testada no CI) ou à mão. Usa `ssh` do runner, sem action de terceiros recebendo a chave, com a chave do servidor conferida (`OCI_HOST_KEY`, `StrictHostKeyChecking=yes`). A chave de deploy fica presa ao script por `restrict,command=` no `authorized_keys`; o SHA chega por `SSH_ORIGINAL_COMMAND` e só é aceito com 40 caracteres hexadecimais. Logs da API não vão para a saída pública do workflow.
- Evidência local: script exercitado com `git` real e um `docker` falso em seis cenários: primeira vez sem imagem, atualização saudável, pedido antigo sem voltar o código, versão quebrada com volta à imagem anterior, SHA pelo `SSH_ORIGINAL_COMMAND` e comando SSH sem SHA (atualiza a `main`); SHA inválido sai com 2 e SHA fora da `main` com 1. Sem YAML parser local; o workflow só é validado pelo GitHub na `main`. Execução real depende de João criar os segredos e `DEPLOY_ENABLED`.
- Depois de suspender o Render: `keep-api-awake.yml` e o Cron Trigger do Worker deixam de ter função, porque a VM não dorme e a rota de despertar não toca o banco. O Render Image CI continua útil, porque testa a imagem que a Oracle usa e é o gatilho do deploy; trocar o nome dele exige atualizar `deploy-oracle-api.yml`.

### 9.226 Alerta crítico do vite no npm audit — 17/12/2026

- GHSA-p4f5-76q4-ffq7 (crítico: servidor de desenvolvimento exposto na rede permite execução remota) atinge vite 8.3.0–8.3.6 e passou a falhar o `npm audit` do Sonar ([run 50094783805](https://github.com/Joaomagh/credpay/actions/runs/50094783805)), inclusive na main depois da PR304. vitest, @vitest/mocker, @vitest/coverage-v8 e @vitejs/plugin-basic-ssl só apareciam por dependerem do vite.
- O `@angular/build` 22.2 pede vite 8.3.0 exato, por isso o projeto já fixava o vite por `overrides`. A correção sobe esse override de 8.3.5 para 8.3.8 (último patch da linha 8.3; o primeiro corrigido é 8.3.7). Não usamos `npm audit fix --force`, que levaria o @vitest/coverage-v8 para fora da faixa declarada. O lock muda só o vite e as dependências fixadas por ele (rolldown 1.2.19, postcss 8.5.35, tipos do oxc).
- Local: `npm audit` sem vulnerabilidades, `check`, `check:e2e`, `check:edge` e build ok; 340 testes da interface, 168 do edge, 10 do Worker e 6 e2e listados. O servidor de desenvolvimento nunca ficou exposto: só roda em loopback na máquina de João e não vai para a produção, que serve arquivos estáticos pelo Worker.

### 9.227 Persona e lista pela urgência — 17/12/2026

- Conversa de design com João (grill-me) a partir de um vídeo sobre sites feitos com IA parecerem iguais. Decisões registradas na skill de frontend: painel para negócio pequeno de serviço com clientes recorrentes; gateway para o dev de um sistema pequeno; recrutador avalia pelo README e pelo GIF; frase-alvo "Construiu e publicou um sistema de cobranças em Java/Spring que outro sistema já usa para receber pagamentos"; Nubank e Mercado Pago como referências de princípio, Inter como anti-referência. O visual (Inter, cores, componentes) não mudou.
- Achado: a lista de cobranças vinha pela ordem do UUID, então a mais atrasada podia ficar no fim. Agora o banco ordena por vencimento e UUID (`ORDER BY b.vencimento, b.id`). O cursor `apos` continua sendo o UUID do último item e o banco busca o vencimento dele, então o contrato da API não mudou; o frontend passou a validar a ordem (vencimento, id). Se o vencimento do item-cursor for editado entre duas páginas, a paginação pode pular ou repetir um item, o mesmo limite de qualquer cursor por campo editável.
- Lista: prazo em palavras sob a data ("atrasada há 5 dias", "vence amanhã"), contado pelo dia civil de São Paulo; a situação continua vindo do servidor, e perto da meia-noite, se os relógios discordarem, o texto some ou vira "em atraso" em vez de inventar prazo. Detalhe: lembrete pronto para copiar ("Cole no WhatsApp ou no e-mail do seu cliente. O CredPay não envia mensagens."), só para em aberto e vencidas, com o mesmo recurso de seleção + Ctrl+C quando o navegador bloqueia a área de transferência.
- README abre com a frase-alvo, Java 21/Spring Boot 4 e o uso pelo ingressos, antes dos badges.
- TDD: testes red antes de cada parte. O da ordem no banco usa Testcontainers e o agente não roda Docker, então o red foi observado no CI ([Maven verify](https://github.com/Joaomagh/credpay/actions/runs/50124250216): só o teste novo falhou, com a ordem por UUID). Local: 355 testes da interface, 168 do edge, 10 do Worker, check, build e audit sem vulnerabilidades. Um teste antigo contava todos os `<label>` da página do recebimento; passou a contar só os do formulário, porque o lembrete tem rótulo próprio. Contraste do prazo atrasado: 6,6:1 no claro e 8,9:1 no escuro.
- Fora do escopo: cabeçalhos "Atrasadas / Esta semana" na lista. A ordem e o prazo em palavras já entregam a leitura, com menos elementos na tela.

## 10. Observabilidade e SLOs de aprendizado



Primeiro contador de publicação do processador integrado em B06.3 (§9.78), com quatro outcomes fixos e sem nova exposição HTTP. Publicador de transações integrado em B06.4 (§9.79). As demais métricas candidatas são throughput, latência ponta a ponta, resultados, erros, retries, duplicatas e DLQ. Nome, unidade, labels e cardinalidade serão registrados quando instrumentados.

Não declarar SLO de produção fictício; usar objetivos de experimento local claramente rotulados.

## 11. Comandos reproduzíveis

Executar dentro de `transacoes-service/` no PowerShell:

```powershell
# versões
java -version
.\mvnw.cmd --version

# teste focado
.\mvnw.cmd -Dtest=TransacoesServiceApplicationTest test
.\mvnw.cmd -Dtest=TransacaoTest test
.\mvnw.cmd -Dtest=TransacaoRepositoryIntegrationTest test

# suíte e package
.\mvnw.cmd package

# verificação local sem infraestrutura, em transacoes-service
.\mvnw.cmd --batch-mode --no-transfer-progress -o '-Dtest=!**/*IntegrationTest,!**/*ApplicationTest,!**/*HttpTest,!PostgresRuntimeTest,!*E2E' '-DargLine=-XX:-EnableDynamicAgentLoading' verify

# ambiente local
.\mvnw.cmd spring-boot:run

# smoke test, com a aplicação ativa
Invoke-RestMethod http://localhost:8080/actuator/health
```

### Integração contínua

Em `processamento-service`, o verify offline sem infraestrutura usa `-Dtest=!**/*IntegrationTest,!**/*ApplicationTest,!**/*HttpTest` e `-DargLine=-XX:-EnableDynamicAgentLoading`; 75 testes/JAR verificados em9.59. Em transações, a seleção apenas por exclusões incluiu o E2E; o comando local acima exclui todas as classes terminadas em E2E, incluindo o novo smoke de imagens. CI padrão e Flow dedicado permanecem completos.

Cada serviço possui um workflow mínimo e independente: `.github/workflows/transacoes-service-ci.yml` e `.github/workflows/processamento-service-ci.yml`. Ambos executam a verificação Maven do respectivo módulo em ambiente Linux; filtros de caminho evitam rodar o outro build quando ele não foi afetado.

| Item | Decisão |
|---|---|
| Gatilhos | pull requests com mudanças no serviço ou no workflow; pushes relevantes para `main` |
| Runner | `ubuntu-latest`, com timeout de 10 minutos |
| Java | Temurin 21 por `actions/setup-java` |
| Maven | Wrapper com `--batch-mode --no-transfer-progress -DargLine=-XX:-EnableDynamicAgentLoading verify`; agente explícito no fork Surefire |
| Cache | dependências Maven, com chave derivada do `pom.xml` do respectivo serviço |
| Permissões | somente `contents: read` |
| Concorrência | execução anterior da mesma referência é cancelada quando fica obsoleta |
| Actions externas | referências fixadas por SHA, com a versão legível em comentário |

A validação local equivalente é `mvnw.cmd --batch-mode --no-transfer-progress -DargLine=-XX:-EnableDynamicAgentLoading verify` no Windows, com Docker Linux para os testes de infraestrutura. A [primeira execução do `transacoes-service`](https://github.com/Joaomagh/credpay/actions/runs/34542670040) concluiu o job `Maven verify` com sucesso em 32 segundos no runner Linux. O workflow do `processamento-service` replica deliberadamente as mesmas versões fixadas de Actions, permissões mínimas, cancelamento concorrente, timeout e comando, alterando apenas caminhos, diretório de trabalho, cache e nome. Sua [primeira execução remota](https://github.com/Joaomagh/credpay/actions/runs/35410768584) também ficou verde, com 1 teste e JAR gerado. Não há publicação, segredo, imagem ou deploy; CD permanece fora até existirem artefato e ambiente aprovados.

#### Evolução planejada do CI/CD

Cada capacidade será adicionada apenas quando existir o risco correspondente e uma forma objetiva de validá-la.

| Momento | Evolução planejada | Condição para entrar |
|---|---|---|
| Baseline atual | build, testes e geração do JAR com Maven `verify` | módulo Java e testes existentes |
| Persistência | PostgreSQL com Testcontainers e validação das migrations Flyway | primeiro adapter de persistência |
| Mensageria | RabbitMQ com Testcontainers e cenários de publicação, consumo e reentrega | primeiro contrato de evento |
| Qualidade | análise estática, estilo e relatórios de testes úteis | base de código suficiente para revelar problemas reais |
| Imagem | build, smoke test e análise de vulnerabilidades do container | Dockerfile aprovado e implementado |
| CD | publicação e implantação controladas, health check e estratégia de rollback | artefato, ambiente e política de entrega aprovados |

Cobertura, scanners e outras ferramentas serão sinais auxiliares, não metas isoladas. O pipeline não será ampliado apenas para aumentar a lista de tecnologias.

## 12. Decisões de arquitetura (ADR resumido)

### ADR-001 — Monorepo com serviços independentes

- **Status:** aceita
- **Contexto:** projeto solo, 5–10 h/semana e avaliação de portfólio.
- **Decisão:** um repositório, com build/imagem/configuração/dados separados por serviço.
- **Consequências:** operação e navegação simples; exige disciplina para não compartilhar domínio ou banco indevidamente.

### ADR-002 — Frontend fora da v1

- **Status:** aceita, revisada por João em16/10/2026
- **Contexto:** o aprendizado prioritário é backend distribuído, Kubernetes e observabilidade.
- **Decisão:** demonstrar por OpenAPI, scripts e métricas HTTP. Grafana fazia parte da demonstração planejada; João adiou os servidores Prometheus/Grafana para depois da v1, preservando o experimento (spec9.99).
- **Consequências:** mais tempo para confiabilidade; experiência visual limitada, mitigada pelo roteiro de demo.

### ADR-003 — Contrato mínimo do sandbox AI-Jail

- **Status:** aceita; desenho ainda não implementado nem testado
- **Contexto:** o agente precisa trabalhar no CredPay sem receber acesso desnecessário ao host, a credenciais, ao daemon Docker ou à rede. O modelo de ameaça da seção 4.1 define os ativos e riscos; esta ADR transforma esses requisitos em um contrato de execução mínimo.
- **Decisão:** o sandbox será desenhado com negação por padrão e concessões explícitas:
  - o workspace do CredPay será o único bind mount do host;
  - o workspace será gravável apenas em incrementos que autorizem edição; inspeções usarão mount somente leitura quando a ferramenta de execução permitir;
  - o filesystem raiz do container será somente leitura;
  - dados transitórios usarão `/tmp` em `tmpfs`, sem execução, com tamanho limitado e descarte junto do container; outros diretórios graváveis só poderão ser adicionados após necessidade comprovada;
  - o processo executará como usuário não-root, sem `sudo` e sem binários `setuid` ou `setgid`;
  - todas as Linux capabilities serão removidas, `no-new-privileges` será habilitado e modo privilegiado será proibido;
  - Docker socket, outros sockets do host, dispositivos e diretórios da home do host não serão montados;
  - variáveis de ambiente serão construídas por allowlist; credenciais e ambiente do host não serão herdados;
  - a rede ficará desativada por padrão;
  - uma necessidade futura de egress exigirá aprovação, destinos e finalidade documentados e bloqueio aplicado por proxy ou firewall verificável; uma rede Docker `bridge` não satisfaz esse requisito;
  - CPU, memória, quantidade de processos e armazenamento temporário terão limites explícitos, dimensionados e registrados antes da implementação;
  - somente ferramentas previamente incluídas e aprovadas estarão disponíveis durante a execução; instalação ou download em runtime será proibido.
- **Política de ferramentas:** a imagem não incluirá Docker CLI nem ferramentas de administração do host. A lista mínima e as versões do runtime do agente ainda precisam ser verificadas antes da implementação. Java 21, Maven e ferramentas do projeto só entram quando um incremento demonstrar a necessidade e o Navigator aprovar sua inclusão.
- **Operação:** cada execução será efêmera. Persistência será limitada ao workspace explicitamente montado; processos e dados temporários deverão desaparecer quando o container for removido.
- **Evidência exigida:** estas decisões são requisitos de desenho, não garantias atuais. Cada controle somente será considerado verificado após teste negativo reproduzível registrar plataforma/versão, comando, resultado esperado, resultado observado e mecanismo que causou o bloqueio.
- **Consequências:** o desenho reduz o alcance de erro ou abuso, mas escrita autorizada ainda pode danificar o workspace. Filesystem somente leitura pode revelar a necessidade de novos `tmpfs`. Rede negada impede downloads e operações remotas. Ferramentas adicionais aumentam a superfície de ataque. Docker Desktop, daemon, VM, kernel/hypervisor e host permanecem na base confiável.

### ADR-004 — Outbox transacional antes da mensageria

- **Status:** aceita e implementada no `transacoes-service`
- **Contexto:** gravar a transação e publicar diretamente no RabbitMQ são duas operações independentes. Uma falha entre elas pode deixar um recurso confirmado sem evento ou publicar um evento de uma transação revertida.
- **Decisão:** persistir `TransacaoCriada` em uma outbox no mesmo PostgreSQL e na mesma transação local da criação. Um publicador separado enviará registros pendentes e os marcará depois da confirmação do broker.
- **Consequências:** elimina a janela entre commit do recurso e registro da intenção de publicação, mas não fornece entrega exatamente uma vez. Duplicatas após falha são esperadas; consumidores deverão deduplicar por `eventId`. A tabela cresce e exigirá política futura de retenção. Não há transação distribuída.

### ADR-005 — RabbitMQ com confirmação e propriedade de topologia

- **Status:** aceita; topologia/publicação dos dois serviços e listener opt-in testados em sucesso, replay, erros permanentes, retry e reentrega após perda de conexão; provisionamento operacional pendente.
- **Contexto:** a outbox remove a janela de gravação local, mas não prova que o broker recebeu ou roteou a mensagem. Declarar filas do consumidor no produtor também acoplaria implantações independentes.
- **Decisão:** usar exchange direct durável pertencente ao produtor, filas quorum pertencentes ao consumidor, mensagens persistentes, mandatory returns e publisher confirms correlacionados. Marcar a outbox somente após confirmação sem retorno.
- **Consequências:** falhas permanecem recuperáveis na outbox e recursos têm dono claro. A entrega continua pelo menos uma vez, exige deduplicação e adiciona latência/complexidade de confirmação. Alta disponibilidade não é comprovada pelo container de nó único.

### ADR-006 — Resultado idempotente e saída atômica antes do consumidor

- **Status:** resultado idempotente, saída atômica, ack após commit, rejeição permanente, retry limitado e reentrega após perda de conexão comprovados; ativação operacional e fluxo completo pendentes.
- **Contexto:** confirmar entrada sem preservar decisão e intenção de saída pode perder o resultado; reentregas podem ocorrer mesmo depois de um processamento bem-sucedido.
- **Decisão:** unicidade por evento recebido e transação, resultado/política congelados e outbox na mesma transação do banco próprio; listener só conclui após commit. Replay equivalente não recalcula; identidade divergente é conflito.
- **Consequências:** não há exatamente uma vez nem transação distribuída; persistência, concorrência, saída versionada e testes de falha são pré-requisitos do consumo operacional. O snapshot em memória é apenas a primeira etapa.

### ADR-007 — Serialização transacional das identidades de processamento

- **Status:** aceita e implementada no caso de uso; listener opt-in também comprovou replay, conflito e reentrega após perda de conexão. Concorrência foi comprovada diretamente no caso de uso com PostgreSQL real.
- **Contexto:** consultar ausência e inserir não faz duas primeiras entregas simultâneas convergirem; a constraint evita duplicata, mas pode expor erro SQL no replay. Compartilhar apenas `transactionId` não cobriria o mesmo `eventId` apresentado com outra transação.
- **Decisão:** derivar no PostgreSQL as chaves `bigint` de ambas as identidades, deduplicar e adquirir `pg_advisory_xact_lock` em ordem crescente das chaves efetivas, no início de uma transação `READ_COMMITTED`; depois aplicar a equivalência/conflito existentes e persistir. O banco mantém PK e unicidade como defesa final. Não criar tabela de locks nem retry cego neste incremento.
- **Consequências:** uma entrada concorrente espera o commit/rollback da outra e então lê a decisão durável; locks se liberam automaticamente. Uma colisão do hash de 64 bits reduz paralelismo, mas não muda a decisão. O teste com PostgreSQL real cobre concorrência, replay, conflitos e rollback; testes separados do listener cobrem replay/conflito/reentrega via mensageria. Isso não demonstra concorrência entre múltiplos consumidores nem throughput de produção.

## 13. Hurdles e aprendizados reais

> Sem quantidade obrigatória. Adicionar somente após reproduzir e entender o problema.

### H-001 — Codificação incorreta dos documentos iniciais

- **Sintoma:** acentos e símbolos apareciam como `Ã§` e `â€”` na leitura.
- **Causa provável:** bytes UTF-8 interpretados por uma codificação incompatível em alguma etapa.
- **Correção:** recriar os documentos em UTF-8 e verificar sua leitura no repositório.
- **Prevenção:** `.editorconfig`/configuração UTF-8 será avaliada na fundação.

## 14. Patterns realmente implementados

> Sem meta numérica. Registrar problema, local e trade-off; remover se o problema deixar de existir.

| Pattern | Local | Problema resolvido | Trade-off | Evidência |
|---|---|---|---|---|
| Porta de caso de uso | `application/CriarTransacao.java` | desacoplar o adaptador HTTP da execução da criação | uma abstração adicional para um único caso de uso | `TransacaoControllerTest` substitui a porta por mock; contexto completo usa `CriarTransacaoService` |
| Porta de consulta | `application/BuscarTransacao.java` | separar HTTP da leitura transacional e da persistência | outra abstração e mapeamento para um caso de uso simples | testes unitário, MVC e HTTP/PostgreSQL cobrem encontrado e ausente |

## 15. Registro de experimentos

| Data | Hipótese | Procedimento | Resultado | Aprendizado/próxima ação |
|---|---|---|---|---|
| 2026-07-11 | uma transação válida deve iniciar `PENDENTE` | executar red sem tipos de domínio; criar implementação mínima; repetir teste focado e suíte | red pelo motivo esperado; green focado e 2 testes verdes na suíte | testar o limite inferior do valor em novo ciclo TDD |
| 2026-07-11 | uma transação com valor zero deve ser rejeitada | adicionar teste de exceção; confirmar que nada era lançado; implementar somente condição igual a zero | red com 1 falha; green focado com 2 testes e suíte com 3 testes | testar valor negativo sem ampliar outras validações |
| 2026-09-10 | uma transação com valor negativo deve ser rejeitada | adicionar teste com `-0.01`; confirmar que nada era lançado; ampliar somente a condição de sinal | red com 1 falha; green focado com 3 testes e suíte com 4 testes | definir CI mínimo para executar as verificações em cada PR |
| 2026-09-10 | o build do `transacoes-service` deve ser verificado automaticamente | criar workflow com Java 21, Maven Wrapper, cache, permissões mínimas e filtro de caminhos; executar localmente e em PR | `verify` local gerou o JAR e executou 4 testes sem falhas; primeiro job Linux passou em 32 segundos | CI mínimo comprovado; evoluir somente quando novos riscos entrarem no sistema |
| 2026-09-10 | uma transação com valor nulo deve falhar com erro de domínio explícito | adicionar teste que espera `IllegalArgumentException`; confirmar o `NullPointerException` atual; adicionar guarda mínima e repetir verificações | red com 1 falha; green focado com 4 testes e `verify` com 5 testes | validar moeda ausente no próximo ciclo TDD |
| 2026-09-10 | uma transação sem moeda deve ser rejeitada | adicionar teste com valor válido e moeda nula; confirmar que nenhuma exceção era lançada; adicionar guarda mínima | red com 1 falha; green focado com 5 testes e `verify` com 6 testes | definir o contrato HTTP mínimo de criação antes de implementar o endpoint |
| 2026-09-11 | o happy path HTTP deve criar uma representação `PENDENTE` sem persistência | testar o adaptador MVC com caso de uso simulado; depois testar e implementar o caso de uso mínimo para manter a aplicação inicializável | dois reds de compilação pelo motivo esperado; testes focados verdes; `verify` com 8 testes e JAR gerado | implementar uma resposta `422 Problem Details` para valor zero |
| 2026-09-13 | o banco deve rejeitar valores não positivos ou não finitos mesmo sem passar pelo domínio | fazer INSERT SQL direto de `0`, negativo, `NaN` e infinitos antes/depois da V2 | red com 5 falhas esperadas; green focado com 7 casos e `verify` com 48 testes | provar colisão de UUID sem sobrescrita |
| 2026-09-13 | uma colisão de UUID deve falhar sem sobrescrever a transação original | inserir duas transações distintas com o mesmo ID em commits separados e reler a primeira | teste nasceu verde pela PK/persist; SQLState `23505`; teste focado com 8 casos e `verify` com 49 testes | provar busca ausente sem mascarar falha |
| 2026-09-13 | UUID inexistente deve retornar ausência sem engolir falhas | buscar ID fixo não inserido em PostgreSQL real e inspecionar a ausência de captura no adapter | teste nasceu verde; SELECT real; teste focado com 9 casos e `verify` com 50 testes | provar rollback da inserção |
| 2026-09-13 | rollback após INSERT deve deixar o banco sem o registro | persistir, forçar `flush`, marcar rollback e buscar em nova transação | teste nasceu verde; INSERT/SELECT reais; teste focado com 10 casos e `verify` com 51 testes | definir ativação obrigatória da persistência |
| 2026-09-13 | `POST /transacoes` deve persistir antes do `201` | red unitário da porta; red de contexto sem repository; ativar JPA/Flyway por padrão; executar POST e reler UUID em nova transação | 2 testes unitários, 25 HTTP e `verify` com 50 testes verdes | definir contrato HTTP de consulta por UUID |
| 2026-09-14 | `GET /transacoes/{id}` deve retornar o registro ou `404` para UUID válido ausente | red unitário dos tipos de aplicação; red MVC sem rota; consulta ponta a ponta após POST em PostgreSQL real | 2 testes de aplicação, 3 MVC, 27 HTTP e `verify` com 56 testes verdes | definir contrato de UUID malformado |
| 2026-09-14 | UUID malformado deve falhar antes da consulta sem expor detalhes internos | adicionar cenário MVC, observar handler genérico inadequado, implementar handler específico e validar aplicação completa | red com `422` e mensagem interna; green com 4 MVC, 28 HTTP e `verify` com 58 testes | definir contrato de idempotência da criação |

## 16. Higiene de publicação e dados locais

O repositório permanece público como portfólio educacional, sem autorização para publicar dados reais de clientes, credenciais ou material privado. Código, migrations SQL e documentos de engenharia são publicáveis quando não contiverem informação sensível; ignorar todos os arquivos Markdown não substitui revisão de conteúdo.

Em 2026-10-03, a revisão encontrou apenas `target/` nos dois `.gitignore` dos módulos e nenhum `.gitignore` na raiz. Foi adicionada uma política comum para `.env` e variantes, configuração local, diretórios `secrets/` e `.local/`, chaves/keystores, logs e dumps. `.env.example` permanece permitido somente com valores fictícios. `git check-ignore --no-index` validou 26 caminhos bloqueados e 13 permitidos, sem criar arquivos de teste, preservando README, spec, Maven Wrapper e migrations. A validação estrita de UTF-8 dos quatro arquivos e `git diff --check` passaram; o aviso LF/CRLF corresponde à normalização configurada no Git local.

A inspeção dos nomes rastreados e a busca por formatos comuns de chave privada, token GitHub e chave AWS não encontraram correspondências no snapshot atual. As referências a senha encontradas estão nas fixtures de Testcontainers. Os `application.yml` não possuem credenciais embutidas; os workflows usam `contents: read` e Actions fixadas por SHA. Esta verificação limitada não é auditoria completa de histórico, logs remotos ou todos os formatos de segredo.

**Limites:** `.gitignore` impede inclusão acidental de arquivos não rastreados; não remove arquivos já versionados, não apaga histórico e não impede `git add -f`. Se houver vazamento, revogar/rotacionar primeiro e tratar o histórico mediante autorização específica. Não publicar payload financeiro em logs. A verificação automatizada do histórico alcançável foi implementada em 16.1; revisão complementar de logs/artefatos permanece em B08.1 antes da entrega. Sandbox AI-Jail continua apenas documentado.

**Verificação adicional do histórico, 2026-10-03:** `git rev-list --all` enumerou 305 commits alcançáveis nas referências locais naquele momento. `git grep -l -I -E` em cada commit não encontrou os padrões pesquisados de chave privada, token GitHub/AWS/Slack ou chave OpenAI; o inventário de nomes históricos não encontrou `.env`, chaves/keystores, credenciais ou dumps/logs típicos. Somente contagens e nomes candidatos seriam exibidos, nunca valores. Isso não cobre commits remotos inalcançáveis, reflogs, logs/artefatos de CI nem todos os formatos de segredo. Não foi identificado vazamento que justifique rotação ou reescrita de histórico. A automação posterior está em 16.1; B08.1 continua parcialmente concluído, com revisão complementar pendente.

**Log verificado:** a busca limitada no log do job Maven do CI #133 não encontrou os formatos comuns de segredo acima nem candidatos às formas pesquisadas de payload bruto (`body`/`failedMessage` com `amount`, ou `amount` junto de `currency`). A mensagem observada para conflito foi fixa. A mesma busca nas mensagens dos commits locais também não encontrou os padrões. Essas buscas não cobrem outros formatos, outros logs nem artefatos; B08.1 não está concluído.

### 16.1 Baseline de detecção de segredos — B08.1

**Decisão:** adicionar Gitleaks CLI 8.30.1 como ferramenta de qualidade, sem dependência Java ou instalação global. A [release](https://github.com/gitleaks/gitleaks/releases/tag/v8.30.1) é publicada pelo projeto sob [MIT](https://github.com/gitleaks/gitleaks/blob/v8.30.1/LICENSE); [flags e modos](https://github.com/gitleaks/gitleaks/blob/v8.30.1/README.md) foram verificados. Artefatos conferidos no [manifesto oficial](https://github.com/gitleaks/gitleaks/releases/download/v8.30.1/gitleaks_8.30.1_checksums.txt):

| Plataforma | Arquivo | SHA256 |
|---|---|---|
| Linux x64, CI | gitleaks_8.30.1_linux_x64.tar.gz | 551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb |
| Windows x64, workspace | gitleaks_8.30.1_windows_x64.zip | d29144deff3a68aa93ced33dddf84b7fdc26070add4aa0f4513094c8332afc4e |

O download local fica limitado a `.local/gitleaks`, ignorado pelo Git, com validação SHA256 antes da extração. Nenhum hook/configuração anterior foi encontrado neste checkout; `git config --local core.hooksPath .githooks` habilita o hook versionado apenas neste repositório. `.gitattributes` mantém LF e o índice Git registra modo executável. O hook exige a versão aprovada, varre commits alcançáveis com `--all` antes do push e bloqueia se houver achado, falha do scanner ou binário ausente. A [semântica do hook pre-push](https://git-scm.com/docs/githooks#_pre_push) foi conferida.

Preparação em PowerShell, a partir da raiz deste repositório. Antes de configurar, verificar `git config --local --get core.hooksPath` e hooks existentes; não sobrescrever uma configuração anterior sem revisar sua integração:

```powershell
New-Item -ItemType Directory -Force .local/gitleaks | Out-Null
Invoke-WebRequest https://github.com/gitleaks/gitleaks/releases/download/v8.30.1/gitleaks_8.30.1_windows_x64.zip -OutFile .local/gitleaks/gitleaks.zip
$expected = 'd29144deff3a68aa93ced33dddf84b7fdc26070add4aa0f4513094c8332afc4e'
if ((Get-FileHash .local/gitleaks/gitleaks.zip -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expected) { throw 'Checksum incorreto; não extrair nem executar' }
Expand-Archive .local/gitleaks/gitleaks.zip -DestinationPath .local/gitleaks -Force
.\.local\gitleaks\gitleaks.exe version
git config --local core.hooksPath .githooks
git hook run pre-push
if ($LASTEXITCODE -ne 0) { throw 'Hook não validado; não publicar' }
```

O workflow `.github/workflows/secret-scan.yml` usa checkout fixado por SHA, histórico completo, `persist-credentials: false`, somente `contents: read`, runner padrão e timeout de cinco minutos. Baixa o artefato Linux com checksum fixado, prova o detector com padrão sintético em diretório efêmero e varre histórico em PRs e pushes para main, sem filtro de caminhos. Sem verbose, relatórios publicados, artifacts, credencial fornecida ao scanner ou supressão automática; redaction 100% e comentários inline de allow ignorados. O checksum protege a escolha do artefato, mas o publicador e o runner/host continuam confiáveis.

**Limites:** CI detecta após o push; o hook local é a barreira antes da publicação, mas é contornável por `--no-verify`, desativação ou alteração local. Novos clones precisam preparar o binário e habilitar o hook; não é ativado automaticamente pelo clone. O scanner não prova ausência de todos os segredos/dados pessoais e não cobre logs externos nem commits órfãos. Nenhuma reescrita do histórico ou rotação foi feita sem vazamento identificado. Revisão complementar dos logs/artefatos segue pendente.

**Achados revisados:** a primeira varredura retornou código 1 e três fingerprints `generic-api-key`. A inspeção histórica e a revisão independente confirmaram uma routing key pública em asserção de topologia RabbitMQ e o mesmo UUID fictício de `Idempotency-Key` em dois commits do README. O header deduplica pedidos, não autentica. `.gitleaksignore` lista somente esses três fingerprints, com contexto; nenhuma regra, arquivo ou faixa de histórico é excluída. Um novo achado exige revisão própria, não inclusão automática nessa lista. Nenhum valor de credencial foi exibido e nenhum vazamento real foi confirmado.

**Controle positivo:** a primeira fixture sintética retornou 0 porque continha caracteres fora do padrão AWS reconhecido pela [regra oficial desta versão](https://github.com/gitleaks/gitleaks/blob/v8.30.1/config/gitleaks.toml). A fixture foi corrigida para o alfabeto aceito. A revisão identificou que o código padrão 1 também pode significar erro; o canário usa agora `--exit-code=42` e exige exatamente 42, distinguindo achado de falha operacional. É apenas um padrão fictício, construído em memória/diretório temporário, sem conta ou credencial real; prova detecção, não validade de acesso. Não foi reduzida a regra do scanner para fazer o teste passar.

**Validação:** checksum Windows conferido, CLI 8.30.1 executada; varredura `git --redact=100 --no-banner --log-level error --ignore-gitleaks-allow --log-opts="--all" .` retornou 0 após a revisão dos três fingerprints. Controle positivo via `stdin` retornou 42 com a flag exclusiva, inclusive com as exceções presentes; entrada limpa retornou 0. Hook ativado por `git config --local core.hooksPath .githooks`; `git hook run pre-push` retornou 0, índice confirmou modo `100755` e LF. `git check-ignore --no-index` confirmou binário/relatório em `.local` e os nove caminhos adicionais de credenciais bloqueados. O [Secret Scan #1](https://github.com/Joaomagh/credpay/actions/runs/37098101748) passou antes do ajuste de código exclusivo do canário; os runs #2 e #3 abaixo validaram o ajuste antes do merge. Push local passou pelo hook ativo. UTF-8 estrito e `git diff --check` passaram. Configuração operacional não recebe red artificial de negócio.

**Revisão final:** o [Secret Scan #2](https://github.com/Joaomagh/credpay/actions/runs/37098215430), SHA `95658c2`, passou com o canário exigindo 42 e histórico limpo. O [Secret Scan #3](https://github.com/Joaomagh/credpay/actions/runs/37098282309) também passou no SHA final `f819a88` antes da integração da [PR #90](https://github.com/Joaomagh/credpay/pull/90), commit `9ee6cf3`. A revisão assistida confirmou exceções estreitas, flags, permissões e limites; não é certificação externa. A inspeção limitada do log de #1 não encontrou o padrão sintético AWS completo sem redação. As buscas limitadas de logs registradas nos incrementos não equivalem à revisão completa de logs/artefatos ainda pendente em B08.1.

**Revisão de achados B04.12:** o hook bloqueou o primeiro push com três fingerprints `generic-api-key` no commit `7aeb70d`: artefato operacional (linha 14), teste (110) e runbook (50). A inspeção e outro agente confirmaram a mesma routing key pública da DLQ, que seleciona destino e não autentica. Foram adicionadas somente essas três exceções por fingerprint em `.gitleaksignore`, sem excluir arquivo/regra ou contornar o hook. Controle positivo via stdin continuou retornando exatamente `42`; entrada limpa retornou `0`. Nenhuma credencial real foi encontrada ou exibida. Varredura e hook serão repetidos antes do push.

**Revisão limitada de logs, 2026-10-04:** nos logs transações #174/#175/#176 e processador #158/#159, buscas em memória por formatos comuns de chave privada, tokens GitHub/OpenAI, chave AWS, formas pesquisadas de JSON financeiro e dumps AMQP retornaram zero candidatos. Nenhum conteúdo candidato foi impresso. A API de artifacts do processador #160 final retornou total_count0; workflows atuais não têm upload-artifact e usam contents:read. Esses recortes não cobrem todos os formatos, todos os logs históricos ou artefatos de outros runs; B08.1 continua com revisão complementar pendente. Nenhuma exclusão nova no scanner.

### 16.2 Revisão delimitada de logs e artefatos — B08.1

Consolidação documental em16/10/2026 em [PUBLICATION_REVIEW.md](infra/security/PUBLICATION_REVIEW.md): histórico, delta com corte explícito e candidataPR153 separados, com métodos/detectores/contagens/limites. Revisão de consistência contra resumos locais corrigiu a distinção entre enumeração22:07:07UTC e observação22:18:33UTC; removida descrição de tentativa alternativa não sustentada nos JSONs consultados. Não houve reabertura/download redundante, novo scanner ou mudança em regras/exceções. Nenhum log bruto/URL temporária/valor financeiro foi versionado. Achado histórico de quatro corpos fictícios em dois jobs e correção prospectivaPR149 preservados, sem apagar evidências. Um logTRANSPORT_CLOSED e cinco ZIPs continuam sem conteúdo revisto; B08.1 permanece parcial.

Estado separado do painel naquele corte de revisão (estado atual em9.99): PR154 em construção demonstrou coleta de dois apps e modelo/consultas via API, mas diagnóstico completo ainda em validação. Inventory116 apontou achados HIGH nas duas imagens candidatas e OS0 no Prometheus; baseline recusada, sem inventário adicional válido ou waiver. O documento de publicação não aceita essas imagens, não libera rede/deploy e não declara a última main auditada em tempo real. Quatro alvos Java/Ubuntu dePR153 permanecem com inventário validado/HIGH0CRITICAL0 no recorte registrado. Frontend adiado; quatro ZIPs originais já preservados no repositório.

### 16.3 Disposição específica da lacuna histórica — aprovada em22/10

João escolheu explicitamente a revisão limitada ao material acessível, preservando job111053029171 e artefatos11580670593/11580181696/11579665700/11578354347/11578772025 como NÃO VERIFICADOS e reabrindo a análise se recuperados. A pendência de direção sobre a lacuna foi atendida; o conteúdo desses seis itens continua não revisto. PUBLICATION_REVIEW preserva IDs, método, achados e limites. Sem alegação de limpeza/expiração/exclusão, aceite de vulnerabilidades, remoção de evidências ou alteração de scanner. Disposição histórica não inclui automaticamente runs posteriores nem substitui triagem de dependências ou aceites de execução/aprendizado.

## 17. Checklist por incremento

- [ ] critério de aceitação entendido e escopo mantido;
- [ ] teste falhou pelo motivo esperado antes da implementação, quando aplicável;
- [ ] teste focado e suíte afetada verdes;
- [ ] logs sem segredos e warnings relevantes tratados;
- [ ] documentação/contratos/migrations atualizados;
- [ ] João consegue explicar a decisão e o trade-off;
- [ ] `task.md` aponta um único próximo passo.

B08.2g verificação estrutural: verify local75/zero falhas/erros/skips, Checkstyle0 em22,134s, compilação de todos os testes; não executa infraestrutura nem vale red. Log ignorado .local/evidence/b082g-red-local-verify.log. Revisão sem bloqueantes para publicar draft e provar red, sem implementar fechamento antecipado. git diff --check passou.

B08.2g green mínimo revisado sem bloqueantes: somente import/AFTER_CLASS após red. Verify local75/zero falhas/erros/skips e Checkstyle0 em22,135s, sem executar infraestrutura; foco real/servidor/pool/suíte114/gates pendentes. Log ignorado .local/evidence/b082g-green-local-verify.log.
