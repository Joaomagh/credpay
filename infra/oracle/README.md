# API do CredPay na VM Oracle

Tira a API do Render Free, que dorme após 15 minutos sem acesso, e a coloca na VM Oracle que já hospeda outros projetos atrás de um Caddy compartilhado (`/opt/borda`). A URL pública **não muda**: o Worker em `credpay.joaomagdev.workers.dev` continua na frente e só passa a encaminhar para o endereço novo. O banco continua no Neon.

```
Navegador → Worker (Cloudflare) → Caddy /opt/borda (HTTPS) → credpay-api:8080 (rede borda) → Neon
```

| Arquivo | Para quê |
|---|---|
| `compose.yml` | Constrói a mesma imagem do Render (`infra/render/transacoes.Dockerfile`) e a liga à rede `borda`, sem publicar portas, com limite de 768 MB, sistema de arquivos só leitura e sem privilégios extras |
| `.env.example` | Variáveis que a API precisa. O `.env` de verdade fica só no servidor |
| `Caddyfile.credpay` | Bloco para o `/opt/borda/Caddyfile` |
| `atualizar.sh` | Traz a `main`, reconstrói a imagem e confere a saúde; volta para a imagem anterior se falhar. Usado à mão e pelo deploy automático |

Comandos no servidor e segredos são de João. O IP da VM não vai para o Git; nos exemplos abaixo, `<IP-COM-HIFENS>` é o IP com hifens no lugar dos pontos.

## 1. Subir a API

```bash
sudo mkdir -p /opt/credpay && sudo chown "$USER" /opt/credpay
git clone https://github.com/Joaomagh/credpay.git /opt/credpay
cd /opt/credpay/infra/oracle
cp .env.example .env && chmod 600 .env
nano .env    # mesmos valores do painel do Render
docker compose config -q    # confere o compose e o .env antes de subir
docker compose up -d --build
docker compose logs -f credpay-api    # esperar "Started", sem erros de banco ou do Google
```

O build compila a API com Maven dentro do Docker, então leva alguns minutos na primeira vez.

## 2. Ligar o Caddy

Acrescente ao fim do `/opt/borda/Caddyfile` o bloco de `Caddyfile.credpay`, trocando `<IP-COM-HIFENS>` no comando abaixo antes de colar, e confira que ele foi gravado antes de recarregar:

```bash
cd /opt/borda && cp Caddyfile Caddyfile.bak
sudo tee -a Caddyfile > /dev/null <<'EOF'

credpay-api.<IP-COM-HIFENS>.sslip.io {
    import seguranca
    reverse_proxy credpay-api:8080
}
EOF
grep -n -A3 credpay-api Caddyfile
docker compose up -d --force-recreate
```

Na migração de 16/12 a edição pelo `nano` não foi gravada e o Caddy subiu sem o site novo; o `grep` evita repetir isso. `import seguranca` usa o trecho que já existe no Caddyfile do servidor e acrescenta HSTS. Se outro site parar de abrir, `cp Caddyfile.bak Caddyfile` e recrie de novo.

## 3. Testar antes de trocar o Worker

```bash
curl -s -o /dev/null -w '%{http_code}\n' https://credpay-api.<IP-COM-HIFENS>.sslip.io/auth/metodos   # 403
```

- `403` prova HTTPS, Caddy, rede e API: só a API responde assim, recusando quem não tem o token do Worker. Não é preciso usar o token no terminal.
- `/actuator/health` dá `404` por fora: no perfil `public-platform` a saúde fica em `127.0.0.1:9000`, dentro do container. Para a saúde, use o log (`Started ... in N seconds`).
- Erro de TLS (`handshake failed`, código `000`) quase sempre é o bloco ausente no Caddyfile; confira com `grep` e os logs do Caddy (`enabling automatic TLS certificate management` lista os domínios).

## 4. Trocar o Worker

No GitHub do repositório: Settings → Secrets and variables → Actions → Variables. Mude `CREDPAY_API_ORIGIN` de `https://credpay-api.onrender.com` para `https://credpay-api.<IP-COM-HIFENS>.sslip.io` (sem barra no fim). Depois rode de novo o workflow **Deploy Worker** em `main`.

Confira na URL pública:

- a tela de entrada carrega sem "Iniciando o servidor";
- o login com Google e o com e-mail funcionam;
- clientes e cobranças aparecem como antes.

**Para voltar:** recoloque o valor antigo em `CREDPAY_API_ORIGIN` e rode o Deploy Worker de novo. O Render continua no ar até o passo 5, então a volta é imediata.

## 5. Desligar o Render

Só depois de alguns dias sem problemas: suspenda o serviço `credpay-api` no painel do Render. O `render.yaml` e a imagem continuam no repositório como alternativa.

## 6. Atualizar depois

À mão, no servidor:

```bash
bash /opt/credpay/infra/oracle/atualizar.sh
```

O script avança o código para a `main`, reconstrói a imagem (a versão atual segue no ar durante o build), troca o container e espera a saúde interna, que inclui o banco, por até 3 minutos. Se a versão nova não ficar saudável, ele mostra os logs, volta para a imagem anterior e termina com erro. Sessões ficam em memória: cada reinício da API pede novo login, mas os dados continuam no Neon.

### Deploy automático

O workflow **Deploy API (Oracle)** roda o mesmo script por SSH depois que o **Render Image CI** (que constrói e testa esta imagem) passa num push na `main`, e confere a URL pública no fim. Ele fica desligado até os passos abaixo. A chave criada aqui só consegue rodar o `atualizar.sh`: o `command=` do `authorized_keys` ignora qualquer outro comando, e `restrict` tira terminal e túneis.

0. **No servidor**, traga o código uma vez à mão, para o `atualizar.sh` existir na VM; daí em diante ele mesmo atualiza o clone:

   ```bash
   cd /opt/credpay && git pull --ff-only && bash infra/oracle/atualizar.sh
   ```

   Em 17/12 este passo faltou: o primeiro deploy automático conectou por SSH, mas a VM respondeu `atualizar.sh: No such file or directory`.

1. **No servidor**, crie a chave de deploy e libere-a só para o script:

   ```bash
   ssh-keygen -t ed25519 -N "" -C credpay-deploy -f ~/credpay-deploy
   printf 'restrict,command="bash /opt/credpay/infra/oracle/atualizar.sh" %s\n' "$(cat ~/credpay-deploy.pub)" >> ~/.ssh/authorized_keys
   tail -1 ~/.ssh/authorized_keys | cut -c1-80    # deve começar com restrict,command=
   ```

2. **No GitHub** (Settings → Secrets and variables → Actions → New repository secret), crie quatro segredos. Os valores vêm do servidor; copie-os pelo terminal e não os cole no chat:
   - `OCI_SSH_KEY`: todo o conteúdo de `cat ~/credpay-deploy`, da linha `-----BEGIN` até a `-----END`;
   - `OCI_HOST_KEY`: `cut -d' ' -f1,2 /etc/ssh/ssh_host_ed25519_key.pub` (a chave pública do servidor; com ela o GitHub recusa conectar em outra máquina);
   - `OCI_HOST`: o IP da VM;
   - `OCI_USER`: `ubuntu`.

3. **No servidor**, apague a chave privada, que agora existe só no GitHub: `rm ~/credpay-deploy ~/credpay-deploy.pub`.

4. **No GitHub**, aba Variables: crie `DEPLOY_ENABLED` com `true`. Depois, em Actions → Deploy API (Oracle) → Run workflow na `main`, e confira que os dois passos ficam verdes.

**Para desligar:** apague `DEPLOY_ENABLED` (ou mude para `false`). **Para revogar a chave:** apague a linha `credpay-deploy` do `~/.ssh/authorized_keys` e o segredo `OCI_SSH_KEY`.

A saída do workflow é pública. Por isso o script não manda os logs da API para lá: quando a saúde falha, ele indica o comando para ler os logs no servidor.

## Cuidados

- **Dinheiro fictício:** a API `/v1` do CredPay é um gateway **simulado**: aprova ou recusa por uma regra fixa e não move dinheiro. Outro projeto, como o de ingressos, pode usá-la para demonstrar a integração, mas não para cobrar de verdade.
- **Segredos:** o `.env` fica só no servidor, com `chmod 600`. Nunca no Git nem no chat.
- **Memória:** o limite de 768 MB deixa cerca de 460 MB de heap (`MaxRAMPercentage=60` no Dockerfile).
