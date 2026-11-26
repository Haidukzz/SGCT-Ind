# Instruções de deploy

## Visão geral

| Ambiente | Como sobe | Uso |
|---|---|---|
| **Desenvolvimento** | Infra no Docker (`postgres`, `kafka`) + serviços pela IDE | Depurar |
| **Demonstração / produção local** | `docker compose up --build` | Sistema completo com monitoramento |
| **Kubernetes** | Manifestos em `k8s/` | Mostrar réplicas, sondas de saúde e autoescala |

A cada push, a CI (GitHub Actions) compila, roda os testes, mede a cobertura, envia a análise ao SonarCloud e
constrói as imagens Docker. Não há deploy por SSH ou FTP.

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

## 7. Sobre a nuvem

O sistema real roda internamente na empresa parceira e não pode ser exposto. Este repositório usa apenas dados
sintéticos e um ERP simulado, então a versão de demonstração poderia ser publicada sem expor a empresa; a forma de
entrega (nuvem ou execução local) está sendo definida com o orientador.
