#!/usr/bin/env bash
# Atualiza a API do CredPay na VM Oracle: traz o commit pedido da main, reconstrói a imagem na própria VM e só
# dá a atualização por concluída quando a saúde interna (que inclui o banco) responder. Se a versão nova não
# ficar saudável, volta para a imagem anterior e sai com erro.
#
# Uso: bash /opt/credpay/infra/oracle/atualizar.sh [SHA-da-main]   (sem SHA: a main mais recente)
# O workflow "Deploy API (Oracle)" chama este script por SSH com uma chave que só pode rodá-lo
# (command= no authorized_keys); nesse caso o SHA chega em SSH_ORIGINAL_COMMAND. Guia: infra/oracle/README.md.
set -euo pipefail

readonly REPO=/opt/credpay
readonly SERVICO=credpay-api
readonly IMAGEM=credpay-api:oracle
readonly ANTERIOR=credpay-api:anterior
readonly SAUDE=http://127.0.0.1:9000/actuator/health

# Tudo dentro de funções chamadas na última linha: o bash lê cada função inteira antes de executar, então o
# git trocar este arquivo no meio da atualização não muda o que está rodando.
main() {
  local alvo="${1:-}" ultimo
  if [ -z "$alvo" ] && [ -n "${SSH_ORIGINAL_COMMAND:-}" ]; then
    ultimo="${SSH_ORIGINAL_COMMAND##* }"
    if [[ "$ultimo" =~ ^[0-9a-f]{40}$ ]]; then alvo="$ultimo"; fi
  fi
  if [ -n "$alvo" ] && ! [[ "$alvo" =~ ^[0-9a-f]{40}$ ]]; then
    echo "SHA inválido: use os 40 caracteres do commit." >&2
    exit 2
  fi

  cd "$REPO"
  git fetch --quiet origin main
  if [ -z "$alvo" ]; then
    alvo=$(git rev-parse origin/main)
  elif ! git merge-base --is-ancestor "$alvo" origin/main; then
    echo "O commit $alvo não está na main." >&2
    exit 1
  fi
  # Só avança: se outra atualização já trouxe um commit mais novo, este pedido não volta atrás.
  git merge --ff-only --quiet "$alvo"
  echo "Código em $(git rev-parse --short HEAD)."

  cd infra/oracle
  if docker image inspect "$IMAGEM" >/dev/null 2>&1; then
    docker tag "$IMAGEM" "$ANTERIOR"
  fi
  # A versão atual continua no ar durante o build; a troca do container leva só o início da API (~15 s).
  docker compose build --quiet "$SERVICO"
  docker compose up -d "$SERVICO"

  if esperar_saude; then
    docker image prune -f >/dev/null
    echo "API saudável."
    return 0
  fi

  echo "A API não ficou saudável em 3 minutos." >&2
  # Logs ficam no servidor: a saída do workflow é pública e eles podem ter dados de contas.
  if [ -t 1 ]; then docker compose logs --tail 80 "$SERVICO"; else
    echo "Veja no servidor: cd $REPO/infra/oracle && docker compose logs --tail 80 $SERVICO" >&2
  fi
  if docker image inspect "$ANTERIOR" >/dev/null 2>&1; then
    docker tag "$ANTERIOR" "$IMAGEM"
    docker compose up -d --no-build "$SERVICO"
    if esperar_saude; then
      echo "Voltou para a imagem anterior; o código em $REPO ficou à frente dela até a próxima atualização." >&2
    else
      echo "A imagem anterior também não ficou saudável." >&2
    fi
  fi
  exit 1
}

# Consulta a saúde por dentro do container (a porta de gerenciamento só escuta no loopback dele), a cada 3 s.
# Roda só durante a atualização: um healthcheck contínuo no banco impediria o Neon de suspender.
esperar_saude() {
  local tentativa
  for tentativa in $(seq 1 60); do
    if docker compose exec -T "$SERVICO" curl -fsS -o /dev/null -m 10 "$SAUDE" 2>/dev/null; then
      return 0
    fi
    sleep 3
  done
  return 1
}

# Na mesma linha: o bash lê a linha inteira antes de executar e sai sem ler mais nada do arquivo.
main "$@"; exit $?
