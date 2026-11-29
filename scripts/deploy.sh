#!/usr/bin/env bash
# Atualiza o SGCT-Ind na instância EC2. Chamado pelo pipeline de CD via AWS Systems Manager
# (comando remoto sem SSH). Uso: deploy.sh [versão]   (versão = tag da imagem; padrão: latest)
set -euo pipefail

# Tudo dentro de main: o git reset abaixo pode trocar este arquivo enquanto ele roda, e o bash
# lê scripts aos poucos. Com a função, o script inteiro já foi lido antes da troca.
main() {
DIR=/opt/sgct-ind
VERSAO="${1:-latest}"
COMPOSE=(docker compose -f docker-compose.yml -f docker-compose.prod.yml)
cd "$DIR"

echo "==> Atualizando os arquivos de configuração (git)"
git fetch --quiet origin main
git reset --hard --quiet origin/main      # o .env não é versionado, então é preservado

[ -f .env ] || { echo "ERRO: $DIR/.env não existe (veja infra/aws/user-data.sh)"; exit 1; }

# Endereço público: SGCT_HOST do .env (um domínio, por exemplo) ou o IP público da instância.
if ! grep -q '^SGCT_HOST=' .env; then
  TOKEN=$(curl -s -X PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60")
  SGCT_HOST=$(curl -s -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/public-ipv4)
  export SGCT_HOST
fi
export SGCT_VERSAO="$VERSAO"

echo "==> Baixando as imagens (versão $VERSAO)"
"${COMPOSE[@]}" pull --quiet

echo "==> Subindo os contêineres"
"${COMPOSE[@]}" up -d --no-build --remove-orphans
docker image prune -f > /dev/null

echo "==> Esperando o Engine ficar saudável"
for i in $(seq 1 36); do
  if curl -fs http://localhost:8082/actuator/health 2>/dev/null | grep -q '"status":"UP"'; then
    echo "OK: SGCT-Ind $VERSAO no ar"
    "${COMPOSE[@]}" ps --format 'table {{.Service}}\t{{.Status}}'
    exit 0
  fi
  sleep 5
done
echo "ERRO: o Engine não ficou saudável em 3 minutos"
"${COMPOSE[@]}" ps
"${COMPOSE[@]}" logs --tail 60 core-scheduling-engine
exit 1
}

main "$@"
exit
