#!/bin/sh
# Regenera app.css quando um template ou o CSS de entrada muda (inclusive quando é removido).
# Usado pelo serviço css do compose.yaml.
#
# Por que polling e não o --watch do Tailwind: o bind mount do Windows não repassa eventos de
# arquivo para o contêiner, e o watcher do CLI não reagiu a nenhuma mudança nos testes.
set -u

chmod +x gradlew
./gradlew baixarTailwind --no-daemon --project-cache-dir /gradle-cache/project-css -q

BIN=$(ls tools/tailwindcss-* | head -n 1)
ENTRADA=src/main/tailwind/app.css
SAIDA=build/generated/tailwind/static/css/app.css

# Assinatura: nomes, datas e tamanhos de todos os arquivos observados.
assinatura() {
  find src/main/resources/templates src/main/tailwind -type f -printf '%p %T@ %s\n' 2>/dev/null | md5sum
}

gerar() {
  "$BIN" -i "$ENTRADA" -o "$SAIDA" && echo "app.css gerado em $(date +%H:%M:%S)"
}

ULTIMA=$(assinatura)
gerar
while true; do
  sleep 1
  ATUAL=$(assinatura)
  if [ "$ATUAL" != "$ULTIMA" ]; then
    ULTIMA=$ATUAL
    gerar
  fi
done
