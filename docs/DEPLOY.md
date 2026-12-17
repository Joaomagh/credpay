# Publicação gratuita do CredPay — guia passo a passo

Recorte aprovado por João em 04/12/2026 (M0 de CREDPAY_PLAN§1.1): publicar somente o produto de cobranças, sem cartão e sem domínio próprio.

```text
Navegador ──HTTPS──▶ Cloudflare Worker (Angular + proxy)          credpay.<seu-subdominio>.workers.dev
                         │  token secreto X-CredPay-Origin
                         ▼
                     Render Free (API Spring Boot, perfil public-platform)   credpay-api.onrender.com
                         │  TLS com validação de certificado
                         ▼
                     Neon Free (PostgreSQL 17, migrations Flyway)
```

O simulador assíncrono, o RabbitMQ e o segundo serviço continuam no repositório, no Compose e no CI. Na URL pública eles ficam desligados no servidor (`/transacoes` recusada) e no proxy (`PUBLIC_PROFILE=billing`).

**Limites do plano gratuito:** o Render dorme após 15 min sem acesso, e o início com 0,1 CPU levou 77,6 s no CI antes da otimização CDS. Por decisão de João (04/12), o workflow `keep-api-awake.yml` faz uma leitura sem banco a cada ~10 min para o primeiro visitante não esperar. O agendamento do GitHub pode atrasar e é pausado após 60 dias sem atividade no repositório; se a API dormir mesmo assim, a interface mostra "Iniciando o servidor de demonstração" e só repete leituras. Sessões ficam em memória: um reinício da plataforma pede novo login, mas os dados continuam no Neon.

**API na Oracle desde 16/12:** a API roda na VM Oracle de João ([infra/oracle](../infra/oracle/README.md)), atrás do Caddy compartilhado, e não dorme. A URL pública não mudou: só `CREDPAY_API_ORIGIN` passou a apontar para a Oracle. O Render continua no ar como reserva; voltar é recolocar `https://credpay-api.onrender.com` na variável e rodar o Deploy Worker. Atualizações da API na Oracle: `infra/oracle/atualizar.sh`, à mão ou pelo workflow *Deploy API (Oracle)* depois do Render Image CI verde, quando João ligar `DEPLOY_ENABLED` (guia na seção 6 do [README da Oracle](../infra/oracle/README.md#6-atualizar-depois)). O texto abaixo sobre o Render vale para essa reserva.

**Risco aceito:** a [documentação do Render Free](https://render.com/docs/free) não proíbe esse acesso; ela prevê suspensão por volume incomum de tráfego **iniciado pelo serviço** e por exceder 750 h/mês (uma instância cabe). Há relatos não confirmados de funcionários do Render desaprovando pings de manutenção. Se o Render avisar ou suspender, apague a variável `CREDPAY_PUBLIC_URL` e a demo volta ao comportamento com espera.

## Quem faz o quê

| Etapa | Quem | Observação |
| --- | --- | --- |
| Código, testes, CI e workflows | Engenharia (PR) | Perfil `public-platform`, `render.yaml`, `wrangler.jsonc`, tela de espera |
| Contas Neon, Render e Cloudflare | João | Login com GitHub serve; nenhuma pede cartão nesse plano |
| Segredos nos painéis e no GitHub | João | Nunca no chat, no Git ou em issue |
| Google em produção | João | Opcional; e-mail/senha funciona sem ele |

## 1. Gerar o token de origem (uma vez)

No PowerShell (Windows PowerShell 5.1 ou PowerShell 7), gere 64 caracteres aleatórios e copie para a área de transferência, sem exibir:

```powershell
$b=New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b).Replace('+','-').Replace('/','_').TrimEnd('=') | Set-Clipboard
```

Guarde em um gerenciador de senhas. O mesmo valor vai para o Render (`CREDPAY_ORIGIN_TOKEN`) e para o GitHub (`CREDPAY_ORIGIN_TOKEN`).

## 2. Neon — banco

1. Em [neon.com](https://neon.com), crie o projeto `credpay` com PostgreSQL 17 na região **AWS US East 1 (N. Virginia)**, perto do Render.
2. Em **Connect**, desligue **Connection pooling** e use a conexão **direta**: o Flyway usa locks de sessão que o pooler em modo transação não preserva.
3. Monte a URL JDBC com o host e o banco exibidos:

```text
jdbc:postgresql://<host-direto>/<banco>?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
```

`verify-full` valida o certificado e o nome do host usando o truststore da JRE. Não troque por `sslmode=require` ou `disable`.

## 3. Render — API

1. Em [render.com](https://render.com), escolha **New → Blueprint** e conecte o repositório `credpay`. O Render lê o `render.yaml`.
2. Preencha somente estes valores secretos:
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`: os dados do Neon;
   - `CREDPAY_ORIGIN_TOKEN`: o token do passo 1.
   Deixe `CREDPAY_GOOGLE_*` vazios por enquanto.
3. Aguarde o primeiro deploy. Nos logs devem aparecer as migrations aplicadas e `Started TransacoesServiceApplication`. Anote a URL, por exemplo `https://credpay-api.onrender.com`.
4. Conferência: abrir `https://<sua-api>.onrender.com/auth/csrf` no navegador deve responder **403**. Sem o token do proxy, a API recusa o acesso direto.

Se o Render pedir cartão ou plano pago, pare e avise: o teto de custo é zero.

## 4. Cloudflare — interface e proxy

1. Em [dash.cloudflare.com](https://dash.cloudflare.com), crie a conta e, em **Workers & Pages**, escolha o subdomínio `workers.dev` (ex.: `joaomagh`).
2. Em **My Profile → API Tokens → Create Token**, use o modelo **Edit Cloudflare Workers**. Copie o token e também o **Account ID** (página inicial de Workers).

## 5. GitHub — publicação automática

Em **Settings → Secrets and variables → Actions** do repositório:

| Tipo | Nome | Valor |
| --- | --- | --- |
| Secret | `CLOUDFLARE_API_TOKEN` | token do passo 4 |
| Secret | `CLOUDFLARE_ACCOUNT_ID` | Account ID |
| Secret | `CREDPAY_ORIGIN_TOKEN` | token do passo 1 |
| Variable | `CREDPAY_API_ORIGIN` | URL do Render, sem barra final |

Depois, em **Actions → Deploy Worker → Run workflow**. Com a URL publicada, crie também a variável `CREDPAY_PUBLIC_URL` (ex.: `https://credpay.joaomagh.workers.dev`) para ativar o `keep-api-awake.yml`. Pushes futuros na `main` que mudem o frontend publicam sozinhos. A URL final fica `https://credpay.<seu-subdominio>.workers.dev`.

## 6. Google (item de pronto da demo)

1. No cliente OAuth do Google Cloud ([GOOGLE_SETUP.md](GOOGLE_SETUP.md)), acrescente o URI de redirecionamento `https://credpay.<seu-subdominio>.workers.dev/auth/retorno/google`.
2. Em **Google Auth Platform → Branding**, preencha nome do app, e-mail de suporte, página inicial `https://credpay.<seu-subdominio>.workers.dev` e política de privacidade `https://credpay.<seu-subdominio>.workers.dev/privacidade`; salve. Depois, em **Público-alvo**, clique em **Publicar app** (sem o branding completo o botão fica desabilitado). Enquanto estiver em *Testando*, só os e-mails da lista de testadores entram. Com o escopo `openid` não há revisão demorada; a tela "app não verificado" pode aparecer e é contornada em **Avançado**.
3. No Render (credpay-api → Environment), preencha `CREDPAY_GOOGLE_CLIENT_ID`, `CREDPAY_GOOGLE_CLIENT_SECRET` e `CREDPAY_GOOGLE_REDIRECT_URI` (o mesmo URI acima). Não altere `SPRING_PROFILES_ACTIVE` no painel: o `render.yaml` já define `public-platform,google-login` e sobrescreve o painel. Sem as três variáveis a API não inicia ("Configuração Google inválida").
4. Confira: `https://credpay.<seu-subdominio>.workers.dev/auth/metodos` deve mostrar `"google":true`, e o botão **Continuar com Google** aparece na entrada. Entre com uma conta Google que não esteja na lista de testadores.

## 7. Aceite da URL

- Abrir a URL em aba anônima e no celular, depois de 20 min sem uso: a entrada abre direto, porque o Cron Trigger do Worker acorda a API a cada 5 min. A tela de espera só aparece se o cron falhar ou durante um deploy.
- Criar conta com e-mail/senha → cadastrar cliente → criar cobrança vencida → registrar recebimento → conferir em Pagas.
- Abrir outra conta em outro navegador e confirmar que não vê os dados da primeira.
- `/nova` e `/consultar` respondem 404 na URL pública.

## Rollback

- **Worker:** em Workers → credpay → Deployments, use **Rollback** para a versão anterior, ou rode o workflow em um commit anterior.
- **API:** no Render, em **Events**, use **Rollback** para o deploy anterior. Migrations Flyway só avançam; rollback de código não desfaz schema. Por isso migrations novas precisam ser compatíveis com a versão anterior.

### Ensaio de rollback (fazer uma vez e registrar)

1. Anote o commit no ar: Render → credpay-api → **Events** (último deploy) e Cloudflare → Workers → credpay → **Deployments**.
2. Render: em **Events**, clique em **Rollback** no deploy anterior. Espere ficar **Live**.
   O rollback **desliga o Auto-Deploy**: religue depois em Settings → Auto-Deploy → *After CI Checks Pass*.
3. Cloudflare: em **Deployments**, cada publicação aparece em par (versão do commit + "Manually deployed" com o token). Escolha a **"Manually deployed"** anterior → **⋯ → Rollback**; a do commit ficaria sem token.
4. Confira na URL pública: `/auth/metodos` responde, a entrada abre e uma conta de teste consegue entrar.
5. Volte para a versão atual: no Render, **Manual Deploy → Deploy latest commit**; no Cloudflare, **Rollback** para a versão mais nova (ou rode o workflow *Deploy Worker*).
6. Confira de novo o passo 4 e avise o horário de cada etapa para registro.

Limite: rollback de código não desfaz migrations. Uma versão anterior só funciona se o schema novo for compatível com ela. Até V18 é, porque as colunas novas têm default. A V19 só cria a tabela `cancelamentos`: a API anterior funciona, mas mostra as cobranças canceladas como abertas. A V20 só acrescenta a coluna opcional `alterada_em`, que a API anterior ignora.

## 8. Backup e restauração do banco

O workflow *Demo database backup and restore* copia o banco do Neon, restaura em um PostgreSQL novo dentro do CI e compara contagens, soma dos valores e versão do schema. O arquivo do backup é apagado no fim e nunca vira artefato. Ele roda toda segunda e pode ser disparado em Actions → **Run workflow**.

Configuração única (fora do chat):

1. Neon → **SQL Editor** (banco `credpay`). Crie o papel **por SQL**: pela tela **Add role** ele entra em `neon_superuser`, que pode escrever, e isso não pode ser revogado.
   `CREATE ROLE credpay_backup WITH LOGIN; GRANT pg_read_all_data TO credpay_backup;`
2. Ainda no SQL Editor, dê uma senha provisória que ninguém vê. Sem senha, a tela não deixa usar Reset password.
   `DO $$ BEGIN EXECUTE format('ALTER ROLE credpay_backup WITH PASSWORD %L', replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '')); END $$;`
3. Neon → **Roles** → ⋮ de `credpay_backup` → **Reset password**. Depois, **Connect** com o papel `credpay_backup` e a conexão **direta** (desligue *Connection pooling*). Copie o endereço completo `postgresql://…`, com a senha. Só a senha não serve.
4. GitHub → Settings → Secrets and variables → Actions → **New repository secret**: nome `CREDPAY_BACKUP_DATABASE_URL`, valor o endereço do passo 3. O workflow aceita o endereço dentro de `psql '…'`, mas recusa valor sem `postgresql://` ou com `-pooler`.
5. Actions → *Demo database backup and restore* → **Run workflow**. Verde significa backup restaurado com os mesmos números.

Retenção: o Neon Free também permite restaurar o banco para um instante recente (Restore/branch). O workflow prova que dá para copiar e restaurar; ele não guarda cópias.
