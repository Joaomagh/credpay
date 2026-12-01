# CredPay — Aplicação Angular

A entrada padrão exige sessão e prioriza **Clientes**, com cadastro, lista e consulta da própria conta. **Continuar com Google** cria a conta no primeiro acesso ou recupera a existente e encaminha diretamente à área útil. Cadastro próprio com e-mail/senha também está disponível. Escuro é o tema inicial; o controle do cabeçalho alterna para claro e preserva a escolha no navegador. C02 acrescenta **Nova cobrança**; C03 está integrado e acrescenta acompanhamento financeiro, com evidências em [DELIVERY_STATUS.md](../docs/DELIVERY_STATUS.md). C04 está integrado na PR254/main155ae3f e acrescenta recebimento manual integral; evidências no quadro de entrega. **Nova transação** e **Consultar** continuam como legado, fora da navegação principal autenticada.

## Executar no PowerShell

Na raiz do CredPay, com Node24.22.1 e npm10.9.2 ou superior:

```powershell
Set-Location frontend
npm.cmd ci --ignore-scripts --no-fund
npm.cmd start
```

Abra http://127.0.0.1:4200. Para parar o servidor frontend, use Ctrl+C. Nenhuma CLI global é necessária.

Prepare o backend com sessão e, para Google, siga [GOOGLE_SETUP.md](../docs/GOOGLE_SETUP.md). O proxy de desenvolvimento encaminha `/clientes`, `/cobrancas`, `/transacoes` e `/auth/**` para `http://127.0.0.1:8080`, na mesma origem e em loopback. Se a porta da API foi alterada, ajuste `proxy.conf.json`. Hospedar o bundle exige origem e fallback próprios. Alterações em proxy/configuração/assets podem exigir reiniciar o servidor Angular.

## Entrada no perfil de contas

Com o serviço de transações atualizado no perfil `sessao-demo`, crie uma conta com e-mail/senha pela interface. Para manter Google como principal, use `google-login` e o roteiro de configuração. Inicie o Angular a partir da pasta `frontend`:

```powershell
npm.cmd start -- --configuration contas
```

Abra `/entrar`. Sessão confirmada segue direto para Clientes. `contas` permanece como alias explícito do perfil padrão. O botão Sair encerra a sessão com CSRF; falha de comunicação não confirma saída. Criação e consulta carregam a conta esperada sem apresentar seu identificador na interface. O recibo legado salvo na aba reaparece somente para a mesma conta. A aplicação revalida identidade ao receber foco e reage a login/logout em outras abas quando BroadcastChannel está disponível. O Compose CI prepara duas contas fictícias para a regressão desktop/mobile.

Para executar somente o simulador anterior sem sessão, use `npm.cmd start -- --configuration legado`. O E2E anônimo usa esse perfil explicitamente; o build padrão continua autenticado.

## Nova cobrança

Com backend C02 atualizado e V15 aplicada, `/financeiro/cobrancas/nova` permite selecionar um cliente da própria conta, informar descrição, valor BRL positivo e vencimento. Valores têm até17 dígitos inteiros e duas casas significativas, sem arredondamento. Vencimento aceita datas civis válidas, inclusive anteriores a hoje. O registro organiza um valor a receber; não efetua débito ou envio automático ao cliente.

O pedido é salvo nesta aba antes do POST, com chave idempotente e dados imutáveis para reenvio. Em falha ambígua, tentar confirmar novamente ou recarregar preserva o pedido. Recibo confirmado reaparece sem nova criação; Preparar outra cobrança inicia outro pedido explicitamente. Armazenamento bloqueado ou registro inválido impede envio. Fechar a aba encerra esse armazenamento; não confundir deduplicação da mesma chave com deduplicação de cobranças diferentes. Nunca exibir UUIDs como conteúdo de produto.

## Consulta de cobranças

Com backend C03/V17, o menu **Cobranças** abre `/financeiro/cobrancas`. Filtros Em aberto (inclui vencidas), Vencidas e Pagas consultam somente a conta autenticada, até20 itens por página. Situação é calculada no servidor pelo relógio de São Paulo; a tela não inventa pagamento ou saldo. **Ver cobrança** abre detalhe com nome, descrição, valor exato, vencimento e instante de criação. Recebimento existente exibe data informada e instante do registro separadamente, com origem manual.

Criação confirmada oferece o detalhe sem repetir POST; o pedido original preservado continua sendo o recibo de criação, mesmo quando a consulta mostrar situação posterior. Reload consulta o registro persistido. Troca de filtro limpa a lista anterior e começa pelo primeiro cursor; troca de conta remove o conteúdo e respostas de gerações anteriores são descartadas. Erros e429 permitem nova consulta explícita, sem polling automático.

### Recebimento manual — C04 integrado

No detalhe ainda não pago, informe a data em que recebeu e confirme o valor integral antes de **Registrar recebimento**. A API usa o valor da cobrança e o autor da sessão; a interface não pede valor ou identidade novamente. Registro manual não movimenta dinheiro nem confirma banco. A data não pode ser futura pelo relógio de São Paulo do servidor.

Falha de conexão mantém a data para tentativa explícita idêntica ou **Conferir cobrança**. Mesma cobrança/data retorna o registro original; data divergente409 exige consultar o histórico, sem sobrescrever.400/422 permitem corrigir a data e exigem confirmação novamente;429 orienta aguardar. Não há reenvio automático nem promessa de preservar um formulário não confirmado após fechar/recarregar a página: reload consulta o estado persistido, e a chave natural no banco impede duplicação. Sucesso mostra Paga, data informada e instante registrado; filtros são atualizados em nova consulta. Estado dos gates e integração em DELIVERY_STATUS.md.

## Clientes no perfil de contas

Com V12 aplicada e sessão ativa, Clientes abre em `/cadastros/clientes`, separado da API `/clientes`, inclusive no reload. É possível cadastrar um nome, consultar o cadastro e percorrer a lista de20 clientes por página. Nomes iguais são permitidos; IDs distinguem os registros internamente e não são exibidos como conteúdo de produto.

Em falha de comunicação no cadastro, confira a lista antes de enviar novamente: o cadastro de clientes não tem retry automático nem o contrato idempotente das transações. Troca de conta remove os dados da tela; respostas de uma geração anterior de login não invalidam a sessão nova.

O Worker candidato encaminha as rotas exatas de clientes e paginação validada; serve `/cadastros/clientes` pelo shell. A configuração ainda não foi implantada.

## Google opcional

O backend no perfil `google-login` informa disponibilidade por `GET /auth/metodos`. A tela mostra **Continuar com Google** somente quando recebe confirmação; o navegador segue Authorization Code/PKCE e recebe sessão do backend. O primeiro acesso cadastra conta vazia, sem senha local; a mesma ação também entra em conta existente. A alternativa Criar conta com e-mail abre /criar-conta; contas legadas continuam entrando pelo usuário. Tokens não são guardados pelo Angular. João confirmou login Google real local e cliente preservado após sair/entrar; segunda identidade/reinício/publicação permanecem aceites próprios. O Worker conserva o destino Google e o retorno fixo; Angular encaminha a sessão válida para Clientes.

A imagem local em `public/assets/google-signin.svg` veio do [pacote oficial Google](https://developers.google.com/identity/branding-guidelines), sem SDK/CDN/fontes/dependências novas. Reinicie o dev server após adicionar o mapeamento de assets no angular.json.

## Cadastro com e-mail e senha

A alternativa ao Google recebe e-mail, senha e confirmação. Mínimo8 caracteres, máximo128 pontos de código; senha não é normalizada nem salva no storage. O servidor normaliza o e-mail em minúsculas e impede duplicação/sobrescrita de senha. A resposta202 é genérica; a próxima etapa é entrar. Conta nova começa sem clientes. CSRF e limites5/IP/min e10 globais/min protegem o cadastro por instância. Não há verificação de e-mail ou recuperação de senha; limites e aceites em [EMAIL_REGISTRATION.md](../docs/EMAIL_REGISTRATION.md). O backend precisa conter V16/C09; somente atualizar Angular não habilita a rota no container antigo.

## Teste manual no navegador

Use a skill [credpay-frontend](../plugins/credpay-frontend-qa/skills/credpay-frontend/SKILL.md) para repetir a revisão de criação, consulta, teclado, responsividade e recuperação de intenção. No desktop, o plugin **credpay-frontend-qa** está no [catálogo do projeto](../.agents/plugins/marketplace.json). Reabra o aplicativo para carregar o catálogo CredPay, escolha o plugin no diretório e use a skill em uma nova sessão com o navegador integrado. O pacote fornece o roteiro e usa o controle de navegador disponível na sessão. [Documentação de plugins locais](https://developers.openai.com/plugins/build/plugins#install-a-local-plugin-manually)

## Jornada do simulador legado

1. Em **Nova transação**, informe um valor positivo em BRL, com vírgula ou ponto decimal e sem separador de milhar. Não limitamos a duas casas: a API trabalha com decimal exato.
2. Ao enviar, a intenção captura valor, moeda e uma chave UUID. O formulário trava o valor; cliques repetidos durante o envio não criam novo POST. Em falha/timeout, **Tentar com a mesma intenção** reaproveita chave e payload. HTTP400/422 e conflito409 são explicados separadamente.
3. Ao receber o pedido, copie o ID ou clique **Acompanhar transação**. POST confirma recebimento/PENDENTE inclusive em replay; GET revela o estado atual.
4. A consulta se repete dois segundos depois de cada resposta PENDENTE. Para no estado final, no erro, ao navegar/trocar ID, em30 respostas ou60segundos. Cada chamada tem timeout de8segundos. Limite/erro não transforma PENDENTE em FALHOU.

**Retomar após recarregar:** antes do POST, a intenção é guardada no sessionStorage da origem/aba. Recarregar recupera chave, payload e recibo anterior, se já recebido; não envia pedidos automaticamente. O recibo recuperado confirma somente o POST anterior (PENDENTE); use **Acompanhar transação** para consultar o estado atual. Em falha de comunicação sem recibo, **Tentar com a mesma intenção** mantém chave/payload.

Se o registro estiver inválido ou o armazenamento indisponível/sem espaço, a criação fica bloqueada em vez de enviar com outra chave. Repare a permissão/espaço e recarregue para tentar recuperar o registro existente. Registro ilegível permanece até **Iniciar nova intenção**, ação explícita que remove somente o registro CredPay e pode criar outra transação. Falha ao salvar o recibo mantém o ID confirmado visível; copie-o antes de fechar.

**Limites:** sessionStorage não é backup nem autoridade financeira; pode ser perdido ao fechar/limpar a sessão, muda com a origem (localhost e127.0.0.1 são distintas) e pode ser copiado inicialmente ao duplicar uma aba. Não guardamos credenciais nem usamos localStorage. O registro versionado tem limite de65.536caracteres e dados fictícios. Dados acessíveis ao JavaScript da origem não são armazenamento seguro. **Iniciar nova intenção** não é retry; após resposta ambígua, consulte o pedido anterior quando possível antes de escolher essa ação.


## Verificar

Preparação da origem pública, sem deploy: [contrato do proxy e seus limites](edge/README.md). `npm.cmd run check:edge` e `npm.cmd run test:edge` verificam esse módulo separado, reutilizando TypeScript/Vitest/V8 já fixados; ele não entra no bundle do navegador.

```powershell
npm.cmd run check
npm.cmd test
npm.cmd run build
npm.cmd audit --audit-level=low
```

Testes Angular/Vitest usam a fronteira HTTP controlada, sem RabbitMQ/PostgreSQL e sem substituir o aceite da jornada com backend real. O CI repete instalação pelo lockfile, tipos, comportamento, build e auditoria no Linux. A revisão visual usa navegador desktop/mobile, validação inválida e navegação; sucesso financeiro no navegador com backend é um aceite separado.

`npm test` e `npm run test:coverage` também executam dois controles Node sobre o módulo decimal real. Cada caso usa worker próprio com orçamento amplo de3segundos: formatação de100.000dígitos e comparação repetida de valores com16.384dígitos. O worker pode ser terminado sem travar o runner. O teste confere todos os dígitos e a identidade, sem converter dinheiro para Number; o orçamento detecta regressão grosseira de custo, não é um SLA ou benchmark do navegador. A leitura nativa TypeScript usa Node24 já fixado; o pacote declara seu formato ES module. Não há dependência nova. Os testes Node ficam fora do bundle e classificados como testes no Sonar.

Framework standalone, Router, Forms e HttpClient; estado assíncrono com signals/RxJS. `lossless-json` preserva o token decimal recebido/enviado sem converter dinheiro para `Number`; a formatação só desloca caracteres. CSS e ícones SVG são locais, sem fonte/CDN ou framework visual adicional. Baseline, justificativas e override de segurança do Vite estão em [docs/frontend/BASELINE.md](../docs/frontend/BASELINE.md).

## Jornada automatizada no CI

Compose CI executa seis cenários legados e seis de contas (incluindo cadastro por e-mail), em navegador Chromium (desktop e celular) contra os dois aplicativos reais após Smoke: aprovação com decimal/HTTP201/Location, reload com mesmo recibo e sem outro POST, rejeição e validação/404. Não há mock de API nesses cenários. Banco/broker/apps pertencem somente ao projeto descartável credpay-ci; cleanup always permanece limitado a ele. O teste não controla o Docker do seu computador nem substitui todos os testes Java/concorrência/reentrega.

Verificações estruturais sem abrir navegador:

```powershell
npm.cmd run check:e2e
npm.cmd run e2e:list
```

A execução e2e:ci exige GitHubActions/CI e nome do projeto de teste; esse guard previne acidentes, não é isolamento. O CI baixa somente o Chromium headless compatível para seu temporário, sem instalar navegador global. Sem testes ignorados, sem retry automático e com deadlines; reporte público limita-se a nomes estáticos de cenários/etapas e contagens. Detalhes de erros, corpos, UUIDs, traces, vídeos e screenshots não são publicados por esse reporter. Em falha, identificar cenário/etapa e reproduzir o menor problema; não reduzir testes para passar. Mobile aqui é Chromium responsivo, sem prova de Safari/WebKit.
