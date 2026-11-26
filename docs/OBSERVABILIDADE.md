# Monitoramento e observabilidade

O SGCT-Ind é monitorado em três camadas: **métricas** (Prometheus + Grafana), **saúde** (Actuator) e **logs**.

## Como abrir

Com o sistema no ar (`docker compose up --build`):

| Ferramenta | Endereço | Para quê |
|---|---|---|
| Grafana | http://localhost:3000 | Painel "SGCT-Ind — Pintura" (abre sem login; para editar: usuário `admin`, senha em `GRAFANA_SENHA`, padrão `sgct-demo`) |
| Prometheus | http://localhost:9090 | Consultas e a aba **Alerts** |
| Métricas brutas | http://localhost:8082/actuator/prometheus | O que o Engine expõe (vale para 8081, 8083 e 8084) |
| Saúde | http://localhost:8082/actuator/health | `UP` ou `DOWN`, com banco e Kafka |

## O que é medido

**Processo de pintura** (registradas em `MetricasFabrica`, no Engine):

| Métrica | Significado |
|---|---|
| `sgct_pulmao_ocupacao` / `sgct_pulmao_capacidade` | Motores no setor e capacidade do pulmão |
| `sgct_motores_atrasados` | Atrasados no setor agora |
| `sgct_motores_em_cura` | Esperando a cura entre camadas |
| `sgct_motores_concluidos_hoje` | Concluídos no dia |
| `sgct_entregas_no_prazo` | Fração concluída no prazo |
| `sgct_trocas_tinta`, `sgct_trocas_minutos` | Trocas de tinta e minutos de cabine gastos nelas |
| `sgct_transbordos`, `sgct_ajudas` | Motores movidos entre cabines irmãs e ajudas entre duplas |

**Serviços** (automáticas do Spring Boot / Micrometer): requisições e tempo de resposta HTTP, memória e threads da JVM,
atraso de consumo no Kafka e `up` (serviço respondendo).

## Alertas

Definidos em [`observabilidade/alertas.yml`](../observabilidade/alertas.yml) e avaliados pelo Prometheus:

| Alerta | Condição |
|---|---|
| ServicoFora | Um serviço não responde há 1 min |
| PulmaoQuaseCheio | Pulmão ≥ 90% por 5 min |
| MuitosAtrasados | 5 ou mais atrasados por 10 min |
| ErrosHttp | Respostas 5xx por 5 min |

Em produção, o Alertmanager enviaria esses alertas por e-mail ou Teams; no protótipo eles aparecem na aba **Alerts**.

## Logs

Cada serviço escreve no console (visível com `docker compose logs -f core-scheduling-engine`). Toda decisão do sistema
(troca, transbordo, urgente) também vira um evento no tópico `sgct.eventos` e no rodapé da TV, e os transbordos ficam
gravados na tabela `historico_transbordo`.

## Arquivos

```
observabilidade/
├── prometheus.yml                      coleta /actuator/prometheus dos 4 serviços a cada 15 s
├── alertas.yml                         regras de alerta
└── grafana/
    ├── provisioning/                   fonte de dados e painel carregados ao subir
    └── dashboards/sgct-ind.json        painel "SGCT-Ind — Pintura"
```
