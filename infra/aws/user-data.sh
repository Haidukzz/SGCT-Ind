#!/bin/bash
# Preparação da instância EC2 (Amazon Linux 2023). Cole este arquivo em
# "Advanced details > User data" ao criar a instância. Roda uma única vez, no primeiro boot.
# Não sobe o sistema: quem faz isso é o pipeline de CD (scripts/deploy.sh).
set -euxo pipefail

# Docker + plugin do Compose (versão fixa, com suporte a "!reset")
dnf install -y docker git
systemctl enable --now docker
mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL https://github.com/docker/compose/releases/download/v2.29.7/docker-compose-linux-x86_64 \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose

# 2 GB de swap: folga para picos de memória das JVMs
fallocate -l 2G /swapfile
chmod 600 /swapfile
mkswap /swapfile
swapon /swapfile
echo '/swapfile swap swap defaults 0 0' >> /etc/fstab

# Código (só os arquivos de configuração são usados; as imagens vêm do registro)
git clone https://github.com/Haidukzz/SGCT-Ind.git /opt/sgct-ind

# Segredos gerados aqui, aleatórios, e que nunca passam pelo Git nem pelo GitHub Actions.
# Para ler as chaves: Session Manager > sudo cat /opt/sgct-ind/.env
umask 077
cat > /opt/sgct-ind/.env <<SEGREDOS
SGCT_CHAVE_GESTOR=$(openssl rand -hex 12)
SGCT_CHAVE_OPERADOR=$(openssl rand -hex 12)
DB_SENHA=$(openssl rand -hex 16)
GRAFANA_SENHA=$(openssl rand -hex 12)
SGCT_RELOGIO=REAL
SEGREDOS
