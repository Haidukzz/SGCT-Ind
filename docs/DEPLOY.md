# Instruções de deploy

## Visão geral

| Ambiente | Como sobe | Uso |
|---|---|---|
| **Desenvolvimento** | Infra no Docker (`postgres`, `kafka`) + serviços pela IDE | Depurar |
| **Demonstração / produção local** | `docker compose up --build` | Sistema completo com monitoramento |
| **Produção (AWS)** | EC2 + Docker Compose, atualizada pelo pipeline de CD | Sistema público para avaliação |
| **Kubernetes** | Manifestos em `k8s/` | Mostrar réplicas, sondas de saúde e autoescala |

A cada push, a CI (GitHub Actions) compila, roda os testes, mede a cobertura e envia a análise ao SonarCloud.
Se a CI passar na `main`, a CD publica as imagens e atualiza a produção na AWS (seção 7). Não há deploy por SSH
ou FTP.

## 1. Pré-requisitos

- Docker Desktop (Windows/Mac) ou Docker Engine + Compose (Linux).
- Para compilar fora do Docker: JDK 21 e Maven 3.9+.

## 2. Configuração

```bash
cp .env.example .env      # PowerShell: Copy-Item .env.example .env
```

Edite o `.env` (ele não vai para o Git):

| Variável | Padrão | Para quê |
|---|---|---|
| `SGCT_CHAVE_GESTOR` | `demo-gestor` | Chave dos comandos do gestor |
| `SGCT_CHAVE_OPERADOR` | `demo-operador` | Chave da bipagem |
| `SGCT_CORS_ORIGENS` | `http://localhost:8084,http://127.0.0.1:8084` | Endereços do painel que podem chamar as APIs; inclua o IP da TV se abrir o painel por ele |
| `SGCT_RELOGIO` | `REAL` | `REAL` (horário de Brasília) ou `ACELERADO` (demonstração) |
| `GRAFANA_SENHA` | `sgct-demo` | Senha do administrador do Grafana |

## 3. Subir

```bash
docker compose down -v          # só na primeira vez ou se o esquema do banco mudou
docker compose up --build
```

Demonstração com relógio acelerado (cada 2 s = 5 min de fábrica):

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build
```

| Endereço | O que é |
|---|---|
| http://localhost:8084 | TV do setor |
| http://localhost:8084/bipagem.html | Tela do sequenciador |
| http://localhost:8084/etiquetas.html | Etiquetas da prensagem (simulação dos motores que chegam) |
| http://localhost:3000 | Grafana |
| http://localhost:9090 | Prometheus |

## 4. Conferir

```bash
docker compose ps                                  # todos "running" / "healthy"
curl http://localhost:8082/actuator/health          # {"status":"UP"...}
```

## 5. Kubernetes (opcional)

```bash
docker compose build
kind load docker-image sgct-ind/ingestion-gateway:1.0.0 sgct-ind/core-scheduling-engine:1.0.0 \
  sgct-ind/load-balancer-worker:1.0.0 sgct-ind/telemetry-dashboard:1.0.0
kubectl apply -f k8s/
```

## 6. Voltar a uma versão anterior

```bash
git checkout <commit-ou-tag>
docker compose up --build -d
```

O banco é preservado entre versões desde que nenhuma migração tenha sido removida; migrações novas são aplicadas
automaticamente pelo Flyway na subida do Engine.

## 7. Produção na AWS

```
push na main → CI (testes, Sonar) → CD: 4 imagens no GHCR → AWS Systems Manager → EC2 roda scripts/deploy.sh
```

| Peça | Onde | Para quê |
|---|---|---|
| Instância EC2 (Amazon Linux 2023, `m7i-flex.large`, 8 GB) | região `us-east-2` (Ohio) | Roda os 8 contêineres com Docker Compose |
| `infra/aws/user-data.sh` | primeiro boot da instância | Instala Docker, cria swap, clona o repositório e gera o `.env` com segredos aleatórios |
| `docker-compose.prod.yml` | sobreposto ao `docker-compose.yml` | Imagens do GHCR, limites de memória, segredos do `.env`, portas internas fechadas |
| `.github/workflows/cd.yml` | GitHub Actions | Constrói e publica as imagens; manda a instância atualizar |
| `scripts/deploy.sh` | na instância | `git pull`, `docker compose pull` e `up -d`, espera o Engine responder `UP` |
| Usuário IAM `sgct-github-deploy` (política `infra/aws/politica-deploy-github.json`) | AWS IAM | O GitHub só consegue mandar o comando de deploy para esta instância. OIDC seria preferível, mas a conta não permite criar o provedor |
| Papel da instância `AmazonSSMManagedInstanceCore` | AWS IAM | Permite o comando remoto e o terminal pelo navegador (Session Manager) |

**Segurança.** O grupo de segurança abre só as portas 8081 a 8084 (aplicação) e 3000 (Grafana); a porta 22 fica
fechada. Postgres, Kafka e Prometheus não publicam portas em produção. As chaves de acesso e as senhas são geradas
na própria instância e lidas pelo Session Manager (`sudo cat /opt/sgct-ind/.env`).

**Voltar a uma versão anterior.** Cada imagem também recebe a tag do commit. Em *Actions → CD → Run workflow* não
há escolha de versão; para voltar, reverta o commit na `main` (`git revert`) e a CD publica de novo. Na instância,
`bash /opt/sgct-ind/scripts/deploy.sh <sha-do-commit>` sobe uma versão específica.

**Limitações conhecidas.** Acesso por HTTP e pelo IP público (sem domínio nem HTTPS) e uma única instância, sem
alta disponibilidade. Os próximos passos seriam um domínio com certificado (proxy reverso) e Terraform para
recriar a infraestrutura.

O sistema real continua interno à empresa parceira: esta produção usa só dados sintéticos e o ERP simulado.
