# Contrato — cobranças e recebimentos

Contrato C02–C04 dentro do recorte aprovado em CREDPAY_PLAN.md. C02 integrado na PR252/main45abfb5, C03 na PR253/main39f2916 e C04 na PR254/main155ae3f. Estado comprovado em DELIVERY_STATUS.md; este contrato não comprova publicação.

## Criação C02

`POST /cobrancas`, sessão autenticada, CSRF e `Idempotency-Key` UUID obrigatório. `X-CredPay-Conta` opcional confirma a conta esperada, como nas APIs existentes; o proprietário vem da sessão.

Corpo contém somente `clienteId` (UUID), `descricao` (1–240 caracteres após remoção de espaços nas extremidades, sem controles), `valor` (decimal JSON exato positivo), `moeda` (`BRL`) e `vencimento` (data ISO sem horário, anos0001–9999). Valor admite no máximo duas casas significativas, sem arredondamento, e até17 dígitos inteiros. Persistir como `numeric` sem coerção de escala, com CHECKs de faixa e casas significativas: `numeric(19,2)` arredondaria antes da constraint. `10.000` equivale a `10.00`; `10.001` é inválido. A precisão das transações legadas permanece própria. O instante de criação é normalizado a microssegundos antes da escrita, preservando equivalência no replay.

Retorno201 com Location relativo `/cobrancas/{id}`, sem cache, identificador, cliente, descrição, valor/moeda, vencimento e instante de criação UTC. Sem aprovação pelo processador fictício ou publicação de evento legado. Repetição da mesma chave e pedido normalizado na mesma conta devolve o registro original; payload diferente retorna409. Outra conta pode usar a mesma chave sem compartilhar registro.

Cliente ausente ou de outra conta retorna404. Corpo/parâmetros/chave inválidos retornam400; valor/descrição fora das regras retornam422. Não aceitar proprietário, situação ou campos extras pelo corpo. Não revelar a existência de cliente de outra conta.

Persistência exige criação atômica e unicidade `(conta_id,chave)`, além de FK composta `(conta_id,cliente_id)` para clientes. O instante usa Clock. Concorrência da mesma chave deve produzir um registro, sem contas/clientes criados implicitamente. Teste real deve comprovar replay, conflito, isolamento, rollback e commit/reinício antes da tela.

A criação compartilha a cota existente de12 operações por conta/minuto e120 globais/minuto por instância com clientes/transações, depois da autorização. Excesso429 inclui Retry-After. Corpo JSON limitado a8192 bytes, inclusive sem Content-Length. A tela guarda pedido e recibo em sessionStorage por conta; falta de armazenamento impede envio. Reenvio/reload usam a chave e o pedido originais; preparar outra cobrança exige confirmação anterior. Isso não deduplica pedidos com chaves diferentes.

## Consulta C03

`GET /cobrancas/{id}` e lista paginada `GET /cobrancas`, somente da conta autenticada; UUID desconhecido/de outra conta retorna404. Filtros previstos: `situacao=ABERTA|VENCIDA|PAGA`, `limite`1–20, `apos` UUID, sem parâmetros extras/repetidos. Ordenar pela urgência: vencimento crescente e UUID como desempate (17/12/2026; antes, só UUID). O cursor `apos` continua sendo o UUID do último item, e o banco busca o vencimento dele, sem mudar o contrato. `ABERTA` inclui vencidas. A data atual usa Clock e `America/Sao_Paulo`: antes de hoje sem recebimento é vencida; no dia do vencimento está aberta. Recebida é paga independentemente do vencimento. Não atualizar diariamente uma coluna para representar atraso.

Padrões: situacao=ABERTA e limite20. A lista retorna itens/proximo; cada item e a consulta individual acrescentam clienteNome/situacao e recebimento nulo ou com data/instante/origemMANUAL, sem proprietário/autor técnico exposto. Nome e recebimento vêm de join restrito à conta, sem uma consulta por item. PAGA depende de registro integral próprio em recebimentos; C03 prepara o lado de leitura/constraints e C04 adiciona a escrita autenticada. Não popular dados nem inventar quitação para habilitar o filtro.

Consultas compartilham a cota de45 leituras/conta/minuto e300 globais/minuto por instância. A tela usa `/financeiro/cobrancas` e `/financeiro/cobrancas/{id}`, com nomes de clientes e valores decimais exatos; UUIDs ficam nos contratos/endereço. O Worker permite os GETs e os shells específicos, com filtros estritos sem repetição. Somente a resposta da lista GET admite64KiB para até20 registros com texto Unicode; detalhe e outras respostas mantêm32KiB e entrada8KiB. POST/cobrancas continua recusando qualquer query.

## Recebimento C04

`POST /cobrancas/{id}/recebimento`, sessão/CSRF, somente `dataRecebimento` (data ISO). Registro integral único: valor vem da cobrança, autor da sessão, instante de registro do Clock. Não aceitar valor parcial, autor escolhido ou alteração do histórico por replay. Mesmo pedido devolve registro original; data divergente retorna409. Conta alheia não lê nem registra. Constraint única por cobrança e testes concorrentes comprovam ausência de duplicação.

Data de recebimento futura é recusada; retroativa é permitida como declaração do usuário. A apresentação deve dizer que o recebimento foi informado manualmente, sem confirmação bancária. Correção, estorno, juros e parcelamento exigem regra própria antes de piloto real. O histórico distingue vencimento, data informada e instante do registro.

Resposta200/no-store contém a mesma representação da consulta da cobrança, agora PAGA/com recebimento. O instante é normalizado a microssegundos; mesmo pedido recupera data/instante originais. Se já existe recebimento, comparar a data antes da validação de futuro para que um relógio retrocedido não invalide replay; data diferente continua409. Pedido malformado/UUID/data lexical/campos extras/query retorna400, regra de data futura422, ausente/alheia404 uniforme. Não criar rota GET de recebimento separada nem chave de idempotência adicional: a própria cobrança identifica o registro único.

A escrita usa Read Committed e `INSERT ... ON CONFLICT (cobranca_id) DO NOTHING`, seguido de outro SELECT restrito ao dono para devolver/comparar o registro persistido. Não sobrescrever com UPDATE ou deduzir a ausência do recebimento de uma leitura antiga. A escolha deriva das garantias documentadas de [snapshot por comando e conflitos concorrentes](https://www.postgresql.org/docs/17/transaction-iso.html#XACT-READ-COMMITTED) e [INSERT/ON CONFLICT](https://www.postgresql.org/docs/17/sql-insert.html); teste SQL real precisa provar espera/commit e rollback, além da memória. V17 já contém unicidade/FK/constraints; nenhuma migration adicional é presumida.

POST exige CSRF e compartilha12 escritas/conta/min e120 globais/min por instância. Corpo limitado a8KiB; Worker admite somente o POST específico, sem query, resposta32KiB. No detalhe, data explícita e confirmação do valor integral. Durante tentativa pendente, reenvio mantém a data selecionada; reload faz consulta, sem POST automático. A unicidade no banco impede duplicação mesmo se a aba for perdida; não prometer preservar formulário após fechar/recarregar. Erro definitivo de validação permite corrigir a data; conflito exige conferir o registro existente, sem sobrescrever histórico.

## Ordem de prova

Domínio red/green → aplicação/idempotência red/green → SQL/constraints/concorrência reais no CI → contrato HTTP/segurança → Angular e Worker → jornada de duas contas com reinício. C03 integrado na PR253/main39f2916 e C04 na PR254/main155ae3f. A etapa seguinte é o ensaio pessoal e a preparação da publicação.
