#!/usr/bin/env bash
# Bloqueia o commit se algum arquivo preparado contiver um termo proibido.
# Os termos ficam em ".termos-proibidos" (um por linha), arquivo que NÃO vai para o Git:
# nome da empresa, prefixos reais de OP, códigos de material, centros de trabalho etc.
set -euo pipefail
raiz="$(git rev-parse --show-toplevel)"
lista="$raiz/.termos-proibidos"
[ -f "$lista" ] || { echo "Aviso: $lista não existe; verificação de dados sensíveis pulada."; exit 0; }

arquivos=$(git diff --cached --name-only --diff-filter=ACM)
[ -z "$arquivos" ] && exit 0

achou=0
while IFS= read -r termo; do
  termo="${termo%%#*}"; termo="$(echo "$termo" | xargs)"
  [ -z "$termo" ] && continue
  if echo "$arquivos" | xargs git grep --cached -n -i -I -F -e "$termo" -- 2>/dev/null; then
    achou=1
  fi
done < "$lista"

if [ "$achou" -eq 1 ]; then
  echo
  echo "COMMIT BLOQUEADO: há termos de .termos-proibidos nos arquivos acima."
  echo "Troque por dados fictícios e tente de novo."
  exit 1
fi
