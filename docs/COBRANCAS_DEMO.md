# Demonstrar a jornada de cobranças

Roteiro C05 para o recorte aprovado: entrar → cadastrar cliente → criar cobrança → acompanhar situação → informar recebimento integral → consultar histórico. Use somente dados fictícios. Este documento prepara o ensaio; não comprova execução pessoal, feedback de público ou publicação. Consulte o [estado da entrega](DELIVERY_STATUS.md) antes de escolher o SHA.

## Atualizar o ambiente local existente

Etapas executadas por João, no PowerShell7, depois de todos os gates e da integração do candidato. O agente não acessa o Docker local. Preserve o projeto `credpay-demo`, o arquivo privado `infra/compose/.env` e os volumes existentes. Não reutilize a variável `$googleCompose` do snapshot Google antigo: ela pode apontar para outra revisão. O roteiro abaixo usa os arquivos do checkout atual e recria somente Transações.

1. Confira checkout limpo e SHA integrado/revisado. Alterações locais precisam ser preservadas antes de sincronizar a branch; não usar reset para resolver isso.
2. Confirme Docker Desktop Linux ativo e a infraestrutura desse projeto já saudável. Não troque senhas/identidades do banco ou recrie volumes para fazer um upgrade funcionar.
3. Carregue ID e segredo Google no ambiente privado do mesmo terminal conforme [GOOGLE_SETUP.md](GOOGLE_SETUP.md). Nunca cole os valores no chat ou na documentação.

```powershell
git status --short
git rev-parse HEAD
$billingChanges = @(git status --porcelain)
if ($LASTEXITCODE -ne 0 -or $billingChanges.Count -ne 0) { throw 'Preservar e revisar as alterações locais antes de construir uma imagem identificada pelo SHA' }
$billingDockerOs = docker version --format '{{.Server.Os}}'
if ($LASTEXITCODE -ne 0) { throw 'Docker indisponível; iniciar o Docker Desktop antes de continuar' }
if ($billingDockerOs -ne 'linux') { throw 'O roteiro exige o engine Linux já configurado pelo operador' }
if (-not (Test-Path -LiteralPath infra/compose/.env)) { throw 'Configuração privada do projeto não encontrada; preservar a configuração original' }
if ([string]::IsNullOrWhiteSpace($env:CREDPAY_GOOGLE_CLIENT_ID) -or
    [string]::IsNullOrWhiteSpace($env:CREDPAY_GOOGLE_CLIENT_SECRET)) {
    throw 'Carregar as credenciais Google no terminal sem exibir seus valores'
}
$env:CREDPAY_IMAGE_TAG = (git rev-parse HEAD).Trim()
if ($LASTEXITCODE -ne 0 -or $env:CREDPAY_IMAGE_TAG -notmatch '^[0-9a-f]{40}$') { throw 'SHA inválido' }
$billingCompose = @('--project-name','credpay-demo','--env-file','infra/compose/.env',
    '-f','infra/compose/compose.yaml','-f','infra/compose/compose.google-local.yaml')
docker compose @billingCompose config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Configuração inválida; não imprimir a configuração resolvida' }
$billingRunning = @(docker compose @billingCompose ps --status running --services)
if ($LASTEXITCODE -ne 0) { throw 'Falha ao consultar o projeto existente' }
foreach ($service in @('db-transacoes','rabbit')) {
    if ($service -notin $billingRunning) { throw 'Infraestrutura do projeto precisa estar disponível antes de atualizar o aplicativo' }
}
Push-Location transacoes-service
try {
    ./mvnw.cmd --batch-mode --no-transfer-progress -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'Package de Transações falhou' }
} finally { Pop-Location }
docker compose @billingCompose build transacoes
if ($LASTEXITCODE -ne 0) { throw 'Build da imagem falhou' }
docker compose @billingCompose up --detach --no-deps --no-build --wait --wait-timeout 180 transacoes
if ($LASTEXITCODE -ne 0) { throw 'Aplicativo não ficou saudável; interromper e diagnosticar sem apagar volumes' }
(Invoke-RestMethod http://127.0.0.1:8080/auth/metodos).google
```

Esperado: engine `linux`, build concluído, Transações saudável e Google `True`. `package -DskipTests` prepara o JAR; não é prova de suíte local. O novo aplicativo aplica suas migrations; não mudar a imagem do banco neste roteiro. Health não substitui o percurso funcional. Se o ambiente existente divergir desse projeto/configuração, revisar a diferença antes de executar comandos de atualização.

No terminal próprio do frontend, encerrar somente o dev server iniciado por você se precisar reiniciar. Dentro de `frontend`, executar `npm.cmd start -- --configuration contas` e abrir `http://127.0.0.1:4200/entrar`. Não iniciar outro servidor na mesma porta. O retorno Google local deve continuar exatamente `http://127.0.0.1:4200/auth/retorno/google`.

## Percurso de produto

| Ação | Resultado esperado |
| --- | --- |
| Continuar com Google | Entrar diretamente em Clientes. Primeiro acesso cria conta vazia; mesma identidade recupera os cadastros anteriores |
| Alternativa: criar conta com e-mail | E-mail, senha de8–128 caracteres e confirmação; após orientação202, entrar com essa conta. Não há confirmação de posse do e-mail ou recuperação de senha nesta versão |
| Cadastrar `Ateliê Horizonte` | Nome aparece na lista da própria conta; cadastro continua após reload |
| Cobranças → Nova cobrança | Selecionar o cliente pelo nome, descrição `Serviço de acompanhamento`, valor `250,10` e vencimento de ontem |
| Criar e abrir o detalhe | Valor `R$ 250,10`, cliente e descrição corretos; situação Vencida. Em aberto também inclui esse item |
| Informar recebimento | Escolher uma data real do ensaio, de hoje ou anterior, e confirmar explicitamente o valor integral |
| Registrar recebimento | Situação Paga e histórico com data informada e instante do registro separados. A tela identifica origem manual |
| Recarregar o detalhe | Mesmo histórico, sem novo formulário ou gravação automática |
| Consultar filtros | Item aparece em Pagas e sai de Em aberto/Vencidas |
| Sair e entrar novamente | A cobrança e o histórico continuam na mesma conta |
| Entrar com outra identidade em sessão separada | Conta vazia no primeiro acesso e recusa404 ao tentar consultar o detalhe alheio; nenhum conteúdo da primeira conta |
| Alternar claro/escuro e usar celular | Controle só com ícones acessíveis, escolha preservada e ações utilizáveis sem rolagem horizontal |

O vencimento é uma data de calendário; atraso usa São Paulo. A data de recebimento não pode ser futura. Registrar significa que o usuário informou ter recebido o valor integral: não há débito, Pix, confirmação bancária, envio ao cliente ou reconciliação com provedor. Correção, estorno e recebimento parcial ainda exigem regras próprias antes de uso real.

Resposta perdida depois de uma gravação é coberta pela jornada automatizada: retry explícito mantém a mesma data/instante e o banco conserva um registro por cobrança. Isso não promete guardar o formulário pendente depois de fechar a aba. Se houver dúvida na tela, **Conferir cobrança** lê o estado persistido; data divergente409 não sobrescreve histórico.429 orienta aguardar, sem retries automáticos.

## Evidência e feedback

Registrar data, SHA completo, ambiente, ações concluídas, resultado esperado/observado e dúvidas. Não compartilhar segredo Google, senha, cookie, código OAuth, URL de retorno com parâmetros, `.env` ou logs integrais. Screenshots para apresentação devem usar somente dados fictícios e não incluir a barra de endereço durante autenticação.

| Aceite | Estado a registrar |
| --- | --- |
| Jornada técnica Angular/API/PostgreSQL e isolamento | C04 integrado na PR254/main155ae3f; head revisado ec0a334 passou os gates e duas execuções Compose independentes:46677807878/46678125124,8 jornadas de contas+6 legadas cada |
| Reinício da aplicação preserva recebimento | Link do teste real, separado do reload do navegador |
| Ensaio pessoal no novo container | Pendente até João atualizar e percorrer esta revisão |
| Segunda identidade Google real | Pendente; emissor de teste e conta local não substituem esse aceite |
| Feedback de alguém do público | Pendente; não há entrevista ou piloto comprovados |
| Publicação | Pendente; não existe URL pública comprovada |

Para uma apresentação curta: mostre um cliente, uma cobrança vencida e o recebimento registrado. Explique por que a situação mudou e como o sistema evita duplicação se uma resposta se perder. Para obter feedback, pergunte qual tarefa a pessoa consegue concluir sozinha, onde ficou em dúvida e qual informação faltou para acompanhar o recebimento. Registre respostas reais sem transformar um roteiro preparado em validação de utilidade.
