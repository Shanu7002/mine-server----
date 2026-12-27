#!/usr/bin/env bash
# Confere o GitHub e, se tem commit novo na main, atualiza o servidor sozinho. O instalar.sh agenda no cron, de 5 em 5 minutos.
# So reinicia o jogo se a mudanca precisa. Com gente jogando, avisa no chat 1 minuto antes.
# Se a versao nova nao ligar, volta para a anterior e nao tenta de novo o mesmo commit. O resultado vai para o Discord.
# Para desligar, ponha ATUALIZACAO_AUTOMATICA=nao no .env. Para conferir na hora: bash atualizacao-automatica.sh agora
set -uo pipefail
export PATH="$PATH:/usr/local/bin:/usr/bin:/bin:/snap/bin"

# Tudo dentro de uma funcao: este arquivo pode mudar no meio da atualizacao, e o bash ja leu ate o fim.
main() {
  . "$(dirname "$0")/scripts/comum.sh" || exit 1
  [ "${ATUALIZACAO_AUTOMATICA:-sim}" != nao ] || [ "${1:-}" = agora ] || exit 0
  mkdir -p dados-painel
  exec 7>dados-painel/atualizacao.lock; flock -n 7 || exit 0
  # Das 4h as 6h e a vez do backup. Se tem um rodando fora de hora, espera a proxima.
  case "$(TZ='<-03>3' date +%H)" in 04|05) [ "${1:-}" = agora ] || exit 0;; esac
  exec 8>dados-painel/automatico.lock 9>dados-painel/backup.lock
  { flock -n 8 && flock -n 9; } || exit 0

  timeout 120 git fetch -q origin main 2>/dev/null || exit 0      # sem internet: tenta na proxima
  antes="$(git rev-parse HEAD)"; novo="$(git rev-parse FETCH_HEAD)"
  [ "$antes" != "$novo" ] || { [ "${1:-}" != agora ] || echo "Ja esta na versao mais nova."; exit 0; }
  [ "$(cat dados-painel/atualizacao-recusada 2>/dev/null)" != "$novo" ] || [ "${1:-}" = agora ] || exit 0
  [ "${1:-}" = agora ] || exec >dados-painel/atualizacao-automatica.log 2>&1
  titulo="$(git log -1 --format=%s "$novo" | tr -d '"\\' | cut -c1-150)"
  diz "Versao nova: $titulo"
  mudou="$(git diff --name-only "$antes" "$novo")"

  # O Windows usa outra quebra de linha, e o git as vezes acha que estes arquivos foram mexidos aqui.
  git ls-files -z -m -- '../*.ps1' | xargs -0r rm -f --
  if ! git merge -q --ff-only "$novo"; then
    git checkout -q -- ../usuarios
    recusar "Um arquivo foi mexido no notebook, e o git nao quis passar por cima. Nada mudou."
  fi
  git checkout -q -- ../usuarios

  if ! grep -qE '^servidor/(mods\.txt|docker-compose\.yml|instalar\.sh|scripts/|skins/)' <<<"$mudou"; then
    if grep -qE '^(telemetria/painel|discord)/' <<<"$mudou"; then docker compose restart painel; fi
    contar true "$titulo (sem reiniciar o jogo)"; exit 0
  fi

  # Baixa antes de avisar e de desligar. Se falhar, o jogo nem fica sabendo.
  if ! bash scripts/baixar-mods.sh 7>&- 8>&- 9>&-; then
    git reset -q --keep "$antes"
    [ "$(tentativas)" -ge 3 ] || { diz "Nao baixou os mods. Tenta de novo daqui a pouco."; exit 1; }
    recusar "Os mods nao baixaram em 3 tentativas. O servidor segue na versao anterior."
  fi
  if [[ "$(jogo list)" =~ There\ are\ [1-9] ]]; then
    avisa atualizacao.1 "Server update in 1 minute. It will restart and come back on its own. Get somewhere safe."
    sleep "${ESPERA_AVISO:-60}"
  fi
  if instalar; then contar true "$titulo"; exit 0; fi

  diz "A versao nova nao ligou. Voltando para a anterior."
  if git reset -q --keep "$antes" && instalar; then recusar "A versao nova nao ligou, entao voltei para a anterior. O servidor esta no ar."; fi
  recusar "A versao nova nao ligou, e a anterior tambem nao. Alguem precisa olhar o notebook."
}

instalar() { bash instalar.sh </dev/null 7>&- 8>&- 9>&- && ligou; }
# Com tantos mods, o jogo leva alguns minutos para responder.
ligou() { for _ in $(seq "${TENTATIVAS_LIGAR:-60}"); do jogo list >/dev/null && return 0; sleep "${PAUSA_LIGAR:-10}"; done; return 1; }

tentativas() {
  local n=0 qual="" arq=dados-painel/atualizacao-tentativas
  read -r qual n 2>/dev/null <"$arq" || true
  [ "$qual" = "$novo" ] || n=0
  echo "$novo $((n + 1))" >"$arq"; echo $((n + 1))
}
# O painel le este arquivo e avisa no Discord.
contar() { diz "$2"; echo "{\"t\": $(date +%s), \"ok\": $1, \"texto\": \"$2\"}" >dados-painel/atualizacao.json; }
recusar() { echo "$novo" >dados-painel/atualizacao-recusada; contar false "$1"; exit 1; }

main "$@"; exit
