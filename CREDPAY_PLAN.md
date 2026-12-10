# CredPay — Gestão de cobranças e acompanhamento de recebimentos

> Plano do produto e de sua evolução com XP e TDD. O `spec.md` distingue decisões de funcionalidades comprovadas; o `task.md` contém apenas o trabalho próximo. A base existente foi construída como simulador e ainda executa esse fluxo.

## 1. Objetivo e critério de sucesso

**Direção aprovada por João em 26/11/2026:** evoluir o CredPay para gestão de cobranças e acompanhamento de recebimentos de profissionais e pequenos negócios, sem limitar o produto a uma profissão. Uma nutricionista é o possível primeiro caso de uso; ainda não há entrevista, necessidade validada, piloto ou adoção comprovados.

O primeiro resultado de produto será permitir que uma conta organize clientes e cobranças, registre recebimentos manualmente e acompanhe o que está em aberto, vencido ou pago. O aprendizado e as evidências de engenharia continuam objetivos do projeto. A direção aprovada não significa que essas funcionalidades já existem.

**Refinamento de experiência em27/11:** a entrada padrão deve apresentar o produto, com Google como ação principal para criar conta ou entrar, sem tela intermediária de sessão ou identificadores técnicos. A primeira área útil é Clientes enquanto cobranças e recebimentos são concluídos. O simulador permanece compatível como legado fora da navegação principal. Temas claro/escuro, responsividade e clareza de cadastro fazem parte da experiência; isso não amplia o escopo para cadastro por senha, pagamentos reais ou implantação externa.

### Primeiro MVP de cobranças

**Ampliação autorizada em28/11:** permitir cadastro próprio com e-mail/senha além de Google. Login continua obrigatório, com escolha do método; Google é principal. C09 cobre conta vazia, senha com hash, unicidade, CSRF, limites e interface, conforme docs/EMAIL_REGISTRATION.md. Não vincular contas por e-mail. Confirmação de e-mail/recuperação precisam de fluxo e serviço próprios; não fingir que existem.

Jornada: entrar na conta → cadastrar cliente → criar cobrança com descrição, valor e vencimento → consultar situação → registrar recebimento integral manual → consultar histórico.

Recorte inicial de implementação:

- **Cliente:** identificador, conta proprietária e nome de exibição. Dados clínicos, CPF e contatos não são necessários a essa primeira jornada.
- **Cobrança:** identificador, conta proprietária, cliente da mesma conta, descrição, valor em BRL e vencimento como data de calendário. Valores usam `BigDecimal`, são positivos e têm no máximo duas casas decimais significativas; não há arredondamento silencioso. Isso é um contrato novo e não altera a precisão das transações legadas.
- **Recebimento manual:** integral e único por cobrança, com data do recebimento informada pelo usuário, autor e instante do registro. O sistema distingue a data informada do instante de auditoria. A indicação de paga significa recebimento registrado pelo usuário, sem confirmação bancária.
- **Situação:** `ABERTA` enquanto não há recebimento; `PAGA` após o registro. Na consulta, uma cobrança aberta com vencimento anterior à data atual aparece como `VENCIDA`; no próprio vencimento permanece aberta no prazo. A data atual usa relógio controlável e zona `America/Sao_Paulo`. O filtro de abertas inclui as vencidas; o filtro de vencidas seleciona somente esse subconjunto. Não persistir uma mudança diária de estado apenas para apresentar atraso.
- **Autorização:** clientes, cobranças e recebimentos pertencem à conta autenticada. Outra conta não pode consultar ou alterar os dados; o proprietário não é escolhido pelo corpo da requisição.
- **Repetição segura:** reenviar a criação da cobrança com a mesma chave e pedido preserva a cobrança original; payload diferente gera conflito. Repetir o mesmo registro de recebimento não duplica o registro; tentativa divergente não sobrescreve o anterior.

Exemplo de aceite com dados fictícios e relógio fixo em 26/11/2026: uma conta cadastra Cliente Exemplo e cria uma cobrança de R$ 250,00, descrição “Serviço de acompanhamento”, com vencimento em 25/11/2026. A consulta mostra vencida. Após registrar o recebimento integral com data de 26/11/2026, a consulta mostra paga e o histórico conserva vencimento, data informada, autor e instante do registro. A conta de outro usuário não acessa essa cobrança. O exemplo descreve o comportamento a implementar, não uma execução realizada.

Este recorte começa com recebimento integral único. Parcelamento, juros, descontos, recebimentos parciais, cancelamento e estorno precisam de refinamento próprio antes de entrar no produto. Correção de registro manual incorreto precisa de regra e testes antes de um piloto com dados reais. Não há prontuário, prescrição ou gestão clínica nesse MVP.

### Transição da base existente

- Preservar os contratos `/transacoes`, eventos v1, dados e cenários de recuperação existentes durante a evolução. Não converter transações históricas em cobranças.
- `APROVADA` continua sendo decisão do simulador por limite de valor; nunca equivale a `PAGA`. Novas cobranças não serão aprovadas pelo processador fictício.
- Começar clientes e cobranças no `transacoes-service`, com tabelas e contratos próprios. Reaproveitar autenticação e autorização; refinar as novas rotas antes do TDD HTTP. Não criar um terceiro serviço nem compartilhar dados entre os bancos por antecipação.
- Adicionar telas Angular conforme cada jornada existir na API. Não renomear os serviços ou reescrever o fluxo legado para aparentar uma entrega concluída.
- Provedor de pagamentos entra depois, começando por um único ambiente de testes e contrato próprio. Escolha do provedor, conta e credenciais não foram definidas. Dinheiro real, despesas, serviços externos, publicação e uso de dados reais continuam sujeitos a autorização específica.
- As pendências de banco, segurança, publicação e aceite pessoal da v1 continuam registradas. A nova direção não promove imagens, libera implantação ou declara concluído o candidato anterior.

### Critério de saída do MVP de cobranças

Uma conta percorre a jornada acima pela interface com API e persistência reais em ambiente de teste, com isolamento entre contas, criação idempotente, recebimento único, histórico e classificação de vencimento testados. Reinício preserva os registros. Evidências usam dados fictícios. A hipótese de utilidade será validada separadamente com uma pessoa do público; não inferir uso real de testes automatizados.

### Login OAuth2/OpenID Connect solicitado em 26/11

João pediu avaliar e implementar OAuth2/OIDC ao retomar a execução. O próximo refinamento de autenticação (C07) será após fechar a frente C01, sem trocar o login existente de forma parcial. OAuth2 define autorização delegada; OpenID Connect acrescenta autenticação. Proposta: login OIDC no Spring Security, com Authorization Code e PKCE, mantendo a sessão no backend e as permissões por conta no CredPay. Tokens não serão guardados no armazenamento do Angular.

João escolheu **Entrar com Google**, com configuração da conta e credenciais pelo próprio João. Registrar a baseline necessária antes de adicionar dependências. O vínculo entre a identidade externa (`issuer`, `subject`) e a conta local deve preservar a propriedade dos dados; não unir contas automaticamente por e-mail. Os testes deverão provar callback válido, rejeição de emissor/assinatura/audiência/nonce/estado inválidos, expiração e isolamento dos clientes. A definição não implementa OAuth2/OIDC nem autoriza criar conta externa, adicionar credencial real, contratar serviço ou publicar o sistema.

Na retomada de27/11, João definiu que o primeiro login Google válido deve criar uma conta individual vazia. Criar conta e vínculo atomicamente, sem senha local fictícia ou associação por e-mail, e serializar logins simultâneos da mesma identidade. João pediu publicação, preferiu Compose e depois retirou k3s da fila em27/11, e informou que hospedagem/projeto Google ainda não existem. Cloudflare Free e VM gratuita são o caminho em preparação; capacidade, conta, região, configuração, TLS e operação precisam ser comprovados antes do deploy, mantendo teto zero e dados de demonstração. Comparação de infraestrutura em docs/PUBLIC_DEMO_PLAN.md.

### Critérios de portfólio preservados

Para a primeira publicação de portfólio, João reafirmou em27/11 que o RH deve acessar com login obrigatório pelo Google, com entrada simples e primeiro acesso criando conta vazia. A proposta de consulta anônima com dados prontos não foi escolhida. O público do produto continua geral; essa decisão define a apresentação atual, sem piloto ou uso real comprovado. Sem domínio próprio, manter custo zero.

O projeto estará pronto para portfólio quando João conseguir:

- explicar o fluxo ponta a ponta e os trade-offs sem depender da IA;
- demonstrar testes unitários, de integração e de falhas;
- provocar indisponibilidade/reentrega e observar recuperação, logs e métricas;
- demonstrar execução reproduzível com Docker Compose; Kubernetes existente fica como evidência histórica e k3s está fora da fila atual por decisão de João em27/11;
- mostrar um pipeline reproduzível e um histórico de decisões e aprendizados.

### Fora do escopo original da v1 backend — histórico preservado

- implementação de frontend, autenticação de usuários, PIX real, cartão real, antifraude real e dinheiro real;
- servidores de coleta Prometheus e painel Grafana, adiados por João em16/10/2026; preservar métricas/diagnósticos existentes e o experimento para etapa posterior;
- transação distribuída/2PC, multi-região e alta disponibilidade de produção;
- padrões ou ferramentas adicionados apenas para aumentar a lista do portfólio.
- sandbox do agente e remediação do core diagnóstico, separados da v1 do backend por decisão explícita de João em18/10/2026; pesquisa preservada e incompleta, sem aceite da baseline ou liberação de uso pelo agente.

### Briefing de frontend para etapa posterior — 2026-10-15

João considerou uma interface Angular com design explorado no Google Stitch e depois pediu priorizar o backlog, preservando somente o briefing. `docs/FRONTEND_BRIEF.md` guarda o recorte futuro: criar transação, acompanhar estado e consultar por ID usando contratos existentes. Frontend não é critério para encerrar esta v1; a preparação inicial não criou dependências, tela externa ou aplicação. João retomou explicitamente a implementação em22/10, após a primeira demo Compose local: frontend/ inicia a etapa Angular em paralelo ao acompanhamento dos aceites pessoais restantes, com uma única frente de implementação. Isso não torna frontend requisito retroativo nem declara encerrada a v1 backend.

## 1.1 Proposta de fechamento para recrutadores — 03/12/2026

**Estado: M0 aprovado por João em04/12/2026** ("Aprovar recorte"): perfil público somente de cobranças em Cloudflare Workers + Render Free + Neon Free, legado preservado no repositório/CI. Contas, segredos e aceite do destino continuam com João; guia em docs/DEPLOY.md. Texto original da proposta abaixo.

**Proposta original (03/12):** João pediu interromper a sequência de fechamento técnico e elaborar um plano detalhado para entregar o MVP completo aos recrutadores. A execução da restauração PR247 fica pausada, com seu teste local preservado. A PR256 foi integrada em main c27d9e3 após11checks verdes no head f335851.

### Resultado e escopo fechado

Entregar URL HTTPS em que um visitante cria sua própria conta vazia, cadastra cliente, cria cobrança, consulta abertas/vencidas/pagas, registra recebimento integral manual e consulta histórico. Desktop/celular, isolamento, persistência, repetição segura, mensagens claras e apresentação profissional fazem parte da entrega. Google permanece principal e e-mail/senha continua alternativa. A indicação Paga é manual, sem confirmação bancária. Usar dados de negócio fictícios.

O código de C01–C04/C07–C09 já foi integrado. Falta comprovar a versão atual no ambiente pessoal e no destino público, concluir controles operacionais desse destino e preparar a apresentação. CI não substitui esses aceites. Confirmação de e-mail/recuperação própria não existem; comunicar o limite e manter uso real fora deste recorte.

### Decisão de publicação recomendada

Propor um perfil público somente de cobranças: Angular/Worker, um aplicativo Spring Boot e PostgreSQL gerenciado. Manter simulador, RabbitMQ, segundo serviço, Compose completo, contratos e testes existentes no repositório. Cobranças não chama RabbitMQ; isso permite testar uma implantação com menos componentes. A escolha anterior de publicar toda a pilha Compose permanece vigente até João aprovar este recorte.

Render Free + Neon Free é o primeiro candidato a uma prova delimitada, com Cloudflare já preparado para frontend/proxy. Condições oficiais reconferidas em03/12: [Render](https://render.com/docs/free) documenta suspensão após15min sem tráfego, retomada aproximada1min, armazenamento efêmero e suspensão de serviços/builds sem forma de pagamento ao exceder determinadas franquias; [Neon](https://neon.com/pricing) informa Free sem cartão e sem prazo de expiração. Isso não comprova elegibilidade da conta, compatibilidade, capacidade ou custo operacional da aplicação. Se pedir cartão/plano pago, interromper esse destino. Não criar tráfego artificial para evitar suspensão.

Banco público começa vazio, com migrations reais. Não transportar dados pessoais/volumes locais para a nuvem. Assim, restauração Bookworm→Alpine e promoção da candidata local podem continuar separadamente da URL gerenciada; backup/restauração do banco efetivamente publicado continuam obrigatórios. Não alegar auditoria do sistema operacional do serviço gerenciado ou aceitar seus riscos automaticamente.

### Entregas e critérios de saída

| Ordem | Entrega / atividades | Critério de saída | Responsável / dependência |
| --- | --- | --- | --- |
| M0 | Aprovar recorte público e congelar escopo; classificar pendências como bloqueio do produto, da publicação ou evolução | Uma arquitetura de publicação escolhida e uma lista fechada de aceites; nenhuma contratação/deploy presumidos | João decide; engenharia registra |
| M1 | Atualizar aplicativo/frontend do checkout integrado conforme COBRANCAS_DEMO.md; percorrer jornada desktop/celular com dados fictícios, duas identidades e reinício; registrar bugs observados | João completa cliente→cobrança vencida→recebimento→histórico; dados permanecem após reentrada/reinício e outra conta não acessa; problemas de jornada corrigidos com TDD | Operações Docker por João; investigação/correção pela engenharia |
| M2 | Provar perfil público sem legado ativo e viabilidade do candidato de hospedagem | Inicialização e jornada reais sem broker; /transacoes recusada no backend e proxy; sem outbox/polling/consumidores do legado; health exige banco; memória, JDBC/TLS, migrações, cold start e cotas medidos | Engenharia após M0; contas/termos por João; qualquer recurso ou deploy de ensaio exige configuração revisável e autorização específica |
| M3 | Fechar autenticação/operação do destino: Google, cookie Secure, CSRF, identidade de origem, IP confiável e limites, retenção, erros/cold start, backup e restauração | Configuração Google pronta para público externo e contrato testado com emissor de teste; HTTPS e fronteira do proxy testados contra spoofing; dados isolados; quotas/expurgo demonstrados; backup de dados fictícios do produto restaurado em banco novo | Engenharia; configuração Google/segredos por João, fora do chat |
| M4 | Montar configuração de publicação/rollback revisável, conferir inventário dos componentes publicados e gates finais; publicar após autorização específica | URL HTTPS externa; conta Google fora da lista prévia de usuários de teste OAuth consegue entrar; SHA identificável e rollback ensaiado; nenhuma falha de gate, vulnerabilidade bloqueante ou revisão pendente contornada | Engenharia prepara; João autoriza destino/deploy |
| M5 | Fazer aceite externo e concluir apresentação: README, link da demo, imagens fictícias, fluxo e arquitetura atual/legado explicados; roteiro curto de demonstração | Pessoa externa consegue entrar e percorrer a jornada; João reproduz e explica o fluxo; README permite entender produto e abrir demo rapidamente | Engenharia e João; feedback real registrado quando disponível |

**M2 é uma prova com decisão de continuar/parar.** Primeiro provar startup, conexão, migração, sessão e um cadastro no candidato. Se memória, TLS, conta sem cartão ou cota inviabilizarem o caminho, registrar evidência e levar uma alternativa concreta a João. Não passar outra sequência de incrementos procurando fornecedores ou adaptando toda a aplicação sem essa prova.

### Detalhamento dos aceites de operação

- Perfil público: bloquear rotas legadas também no servidor; esconder navegação não basta. Preservar regressão do Compose completo em seu perfil atual. Não remover código/eventos/tabelas históricos nem criar outro serviço.
- TLS: conferir navegador→frontend/proxy→origem e acesso ao banco. O contrato atual exige TLS direto na aplicação; terminação da plataforma precisa de contrato de confiança explícito e testes negativos antes de qualquer adaptação. Não simplesmente desligar TLS, CSRF ou validação de certificados para conseguir publicar.
- Cold start: preparar leitura inicial segura e estado de espera compreensível; propor limite de espera de120s para a primeira abertura e medir após inatividade. Não repetir POST de cobrança/recebimento automaticamente. Se o destino não cumprir a experiência acordada, retornar à decisão de hospedagem.
- Capacidade: medir memória/processo, tamanho do pool, conexões, tempo de início e consumo em repouso. Usar uma instância inicialmente; limites em memória não são orçamento distribuído. Não ativar polling do simulador apenas para manter processo/banco acordados.
- Dados: definir e informar prazo de retenção da demonstração, quotas e expurgo antes de abrir cadastro público. Proposta inicial para refinamento: até10clientes/30cobranças por conta e expiração após7dias de inatividade. Exigir mensagens úteis quando atingir limite e comprovar remoção física com relógio controlado; não prometer expurgo ainda inexistente.
- Recuperação: popular somente dados fictícios dos esquemas reais, gerar backup, restaurar em banco separado e validar contas/vínculos, clientes, cobranças, recebimentos, valores, histórico e migrations. O teste de tabela sintética da PR247 não prova sozinho essa recuperação.
- Segurança: revisar runtime/banco/componentes realmente implantados, acesso entre contas, sessão, registro/login, abuso, corpo/precisão monetária e segredos. Seis riscos históricos Sonar conservam sua pendência; gate novo ou audit0 não os encerra por contagem. Remediação do broker continua obrigatória antes de uma implantação que o inclua.
- Experiência: entrada direta na área útil, conta vazia, nomes de negócio, estados vazios instrutivos, carregamento/erro visível, teclado, celular e temas. Não ampliar para um redesign ou dashboard novo sem uma falha observada que o justifique.

### Execução e limite de escopo

Uma frente de implementação e uma PR por entrega coerente, com análise/revisão em paralelo. TDD focado red→green para cada comportamento; suíte afetada e CI final antes de integrar. Consolidar alterações revisadas antes de disparar gates completos; repetir por mudança, falha ou dúvida concreta. Registrar evidência uma vez na spec e manter task curta. Incidente externo não justifica tentativas cegas, dispensa de teste ou alegação de horas trabalhadas.

Na retomada, cada entrega deve ter tarefas que caibam em um incremento e terminar com algo observável. Após M2, estimar o restante usando o resultado real da hospedagem; antes disso, não prometer data de URL. Nenhuma fase pode terminar apenas com documentação ou aumento de contagem de testes quando seu aceite exige jornada operando.

Ficam fora deste fechamento: provedor/PIX/cartão reais, parcelamento/juros/recebimento parcial/estorno, piloto com dados reais, novos dashboards/relatórios/exportações, MongoDB, k3s, Grafana/Prometheus e Jenkins, pesquisa de sandbox e publicação do simulador. Confirmação de e-mail/recuperação própria são evolução anterior ao uso real, mantendo seus limites explícitos na demo. O feedback de público mede utilidade e será registrado separadamente; não inventar adoção para concluir o portfólio.

**Atualização de 10/12/2026:** João aprovou o épico G (gateway de pagamento fictício com estorno total), registrado em [docs/BACKLOG.md](docs/BACKLOG.md) e detalhado na [proposta](docs/PROPOSTA_GATEWAY_PAGAMENTO.md). Estorno total fictício deixa de estar fora do escopo; provedor/PIX/cartão reais, estorno parcial e dados reais continuam fora. A URL pública não muda.

### Definição final de pronto

- URL pública HTTPS abre fora do computador de João, inclusive após inatividade; limitações do gratuito são visíveis.
- Google e e-mail/senha permitem acesso; primeira conta vazia e sem associação automática por e-mail.
- Cliente→cobrança→situação→recebimento integral manual→histórico funciona em desktop/celular.
- Duas contas isoladas; reentrada/reinício preservam dados; replay não duplica recebimento/cobrança.
- Expurgo/quotas, backup/restauração e rollback do destino comprovados, com dados fictícios.
- CI/gates/revisão e inventário do SHA final aprovados, com achados históricos e limites preservados.
- README/link/imagens e explicação pessoal de João concluídos; nenhum uso real ou pagamento alegado.

## 2. Fluxo de negócio v1 — simulador existente

```text
POST /transacoes
  → transacoes-service valida e persiste PENDENTE
  → publica TransacaoCriada no RabbitMQ de forma confiável
  → processamento-service consome e decide APROVADA ou REJEITADA
  → publica TransacaoProcessada
  → transacoes-service atualiza o estado consultável
  → métricas, logs e traces permitem acompanhar o fluxo
```

Cada serviço é dono de seus dados. A consistência é eventual e a entrega da mensageria é tratada como **pelo menos uma vez**; portanto, consumidores precisam ser idempotentes.

### Regras iniciais

1. Uma transação nasce `PENDENTE`.
2. O valor monetário usa `BigDecimal`, deve ser maior que zero e ter moeda explícita.
3. O limite por transação é configurável; valor acima do limite resulta em `REJEITADA`.
4. Estados finais são `APROVADA`, `REJEITADA` e `FALHOU`; não retornam a `PENDENTE`.
5. A criação aceita uma chave de idempotência; a mesma chave e o mesmo pedido retornam o resultado anterior, enquanto payload diferente gera conflito.
6. Mudanças de estado guardam instante, estado anterior, novo estado e origem.

Detalhes e casos de borda só entram no `spec.md` quando tratados por uma história e seus testes.

## 3. Arquitetura e riscos que guiam o aprendizado

**Base existente:** monorepo com dois aplicativos Spring Boot independentes e bancos/schemas isolados. A transição de produto está em §1; o desenho abaixo descreve o fluxo legado.

```text
credpay/
├── transacoes-service/
├── processamento-service/
├── infra/
│   ├── agent-sandbox/
│   ├── compose/
│   ├── k8s/
│   └── observability/
├── skills/
├── AGENTS.md
├── CREDPAY_PLAN.md
├── spec.md
└── task.md
```

O monorepo reduz manutenção para uma pessoa e facilita avaliação, sem eliminar fronteiras: cada serviço terá build, imagem, configuração, dados e responsabilidade próprios.

| Risco | Como será aprendido e demonstrado |
|---|---|
| Persistir e falhar antes de publicar | Testar e implementar Transactional Outbox quando o primeiro fluxo exigir confiabilidade |
| Mensagem entregue mais de uma vez | Consumidor idempotente e teste de reentrega |
| Processamento indisponível | Mensagem durável, retry limitado, DLQ e teste de recuperação |
| Estado divergente | Correlação, reconciliação observável e consistência eventual explícita |
| Falha silenciosa | Logs estruturados, métricas, alertas locais e correlation ID |
| Escopo crescente | recorte do MVP de cobranças em §1; frontend original retomado em etapa própria, sem alterar retroativamente os aceites da v1 backend |

> Resilience4j só será aplicado a chamadas síncronas que realmente existirem. Retry de consumo/publicação será configurado na camada adequada; não se adiciona circuit breaker apenas como palavra-chave.

## 4. Stack-alvo

| Área | Escolha | Intenção |
|---|---|---|
| Aplicação | Java 21, Spring Boot, Maven | Consolidar stack de vagas Java; migração Boot4 autorizada em15/10 para correções públicas de segurança, baseline em spec§9.94 |
| Dados | PostgreSQL, Spring Data JPA, Flyway | Persistência real e migrations reproduzíveis |
| Mensageria | RabbitMQ, Spring AMQP | Entrega assíncrona, retry e DLQ |
| Testes | JUnit Jupiter, AssertJ, Mockito, Testcontainers | Pirâmide de testes com infraestrutura real nas bordas; versões alinhadas à plataforma em spec§9.94 |
| Contrato | Bean Validation, OpenAPI | API pequena e demonstrável |
| Observabilidade | Actuator, Micrometer e logs; Prometheus/Grafana adiados | Diagnóstico por evidência, sem painel obrigatório na v1 |
| Plataforma | Docker Compose, Kubernetes local | Aprender deploy, configuração, probes e recursos |
| Entrega | GitHub Actions, Checkstyle e análise de dependências/imagem | Build e qualidade reproduzíveis |

Versões exatas são registradas no `spec.md` somente quando fixadas no build. Ferramentas opcionais não são compromisso antecipado.

## 5. Método de trabalho

Para cada incremento vertical pequeno:

1. O P.O. refina a próxima história dentro da v1 aceita por João, com critérios verificáveis.
2. O dev sênior explica o desenho mínimo e riscos; o Scrum Master coordena a execução e a revisão, conforme autonomia de `AGENTS.md`.
3. Escreve-se um teste pequeno e confirma-se a falha pelo motivo esperado (**red**).
4. Implementa-se o mínimo para passar (**green**).
5. Refatora-se com a suíte verde.
6. Atualizam-se `spec.md` e `task.md` apenas com evidências reais.

O Navigator mantém a direção e aprova expansão de escopo e decisões irreversíveis. Dentro do plano, o ciclo pode seguir entre incrementos sem nova pergunta a cada tarefa. Uma entrega só termina com evidências e revisão; o backlog em `docs/BACKLOG.md` não substitui o próximo passo único de `task.md`. Não há promessa de agentes permanentes ou execução fora da sessão ativa.

## 6. Plano por fases da base original — histórico

As durações são estimativas, não prazos. Cada sessão deve produzir uma evidência pequena e verificável. A sequência de evolução do produto aprovada em 26/11 está no backlog de cobranças; as fases abaixo preservam o plano original e seus aceites.

### Fase 1 — Governança e sandbox do agente

**Recorte revisado por João em18/10/2026:** governança e restrições de trabalho permanecem aplicáveis. A implementação/remediação da sandbox passa a pesquisa posterior, fora do aceite de fechamento da v1 do backend. Os itens e a saída abaixo descrevem essa pesquisa ainda incompleta, não uma entrega concluída. Evidências, CI, fontes e findings ficam preservados; nenhuma candidata foi aceita ou liberada para uso pelo agente. Esta decisão não dispensa segurança, testes e inventários dos aplicativos nem altera as restrições de AGENTS.md.

- importar e revisar os documentos-base no repositório;
- definir o modelo de ameaça e o que “isolado” significa;
- criar imagem/container não-root com apenas o workspace montado;
- restringir credenciais, capacidades, mounts e egress por mecanismo verificável;
- executar testes negativos e registrar limitações (Docker Desktop/host continuam parte da confiança).

**Saída:** regras aplicáveis, sandbox reproduzível e evidências de bloqueio — sem alegar isolamento que não foi testado.

### Fase 2 — Fundação reproduzível

- criar os dois módulos Spring Boot e a infraestrutura local;
- fixar versões e migrations iniciais;
- expor health checks sem regra de negócio;
- estabelecer CI mínimo para executar build e testes automaticamente em cada mudança relevante;
- documentar comandos mínimos.

**Saída:** build local e CI reproduzíveis, além de ambiente local documentado.

### Fase 3 — Primeiro incremento TDD

- escolher a menor regra (valor positivo/estado inicial);
- percorrer red → green → refactor;
- criar o primeiro teste de integração PostgreSQL com Testcontainers.

**Saída:** primeiro slice testado, não uma grande suíte vermelha antecipada.

### Fase 4 — Fluxo assíncrono confiável

- criar transação e consultar estado;
- publicar/consumir eventos com contrato versionado;
- testar idempotência, outbox, reentrega, retry e DLQ conforme entrarem no fluxo.

**Saída:** fluxo ponta a ponta e cenários de falha automatizados.

### Fase 5 — Qualidade e resiliência baseada em falhas reais

- refatorar sob testes;
- medir e corrigir gargalos relevantes;
- executar experimentos de queda, atraso e duplicação;
- usar Resilience4j somente onde houver chamada síncrona justificável.

**Saída:** relatório curto de experimentos e comportamento de recuperação.

### Fase 6 — Kubernetes e observabilidade

- aprender e aplicar Deployment, Service, ConfigMap/Secret, probes e recursos;
- subir o sistema em cluster local;
- usar os contadores existentes por HTTP para observar publicação e diagnosticar retorno sem rota/recuperação; não ampliar catálogo de métricas sem necessidade;
- demonstrar diagnóstico de uma falha usando sinais observáveis.

**Saída da v1 revisada em16/10/2026:** demonstração do fluxo e de uma falha com sinais HTTP e limites explícitos. João adiou os servidores Prometheus/Grafana; painel não é critério de fechamento desta v1. O experimento permanece na branch `feat/observability-dashboard`, head38101da42ce56795664cee5645c227d542157d91/PR154: prova funcional no CI, imagens reprovadas e nenhuma incorporação à main. Retomar somente com baseline/triagem/testes revisados; adiamento não declara os achados corrigidos nem aceita risco. Execução local/Kubernetes e ensaio por João conservam seus limites e pendências próprios.

### Fase 7 — Entrega, CD e portfólio

- evoluir o CI com verificações de qualidade e imagens;
- implementar CD somente quando houver artefato e destino de implantação definidos;
- README com arquitetura, quickstart, decisões, limitações e roteiro de demo;
- preparar uma explicação de 3 minutos e perguntas de entrevista baseadas no projeto.

**Saída:** repositório avaliável por recrutador e tecnicamente defensável.

## 7. Controle de escopo

Ao final de cada sessão: registrar uma evidência produzida, uma dúvida aprendida e o próximo passo único. Se o prazo apertar, reduzir funcionalidades; nunca pular teste, confiabilidade do fluxo principal ou capacidade de explicar o que foi construído.
