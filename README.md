# SGCT-Ind

**Sistema de Sequenciamento e Gerenciamento de Carga de Trabalho Industrial — setor de pintura**

Protótipo funcional do projeto descrito no Relatório Final do PAC Extensionista
(Engenharia de Software — Católica SC). Organiza a pintura de motores:

1. o operador **bipa o QR code** da etiqueta de papel que acompanha o motor desde a prensagem (o QR traz só a OP; a etiqueta é impressa por outro sistema, o SGCT-Ind só a lê);
2. o sistema **consulta o ERP** e obtém o roteiro de camadas (só acabamento; intermediário +
   acabamento; ou zinco + intermediário + acabamento), as tintas e a data de entrega;
3. cada camada vai para a fila da cabine certa: **cabines 3 e 4 → zinco e intermediário**
   (operadores mais novos); **cabines 1 e 2 → acabamento**. A ajuda vale nos dois sentidos, só
   quando a cabine está ociosa: 1 e 2 fazem fundo, 3 e 4 fazem acabamento;
4. a ordem da fila é decidida pelos **dias de atraso**; quando o primeiro da fila exige troca
   de tinta e existe um motor com a tinta que já está na cabine, o sistema **calcula o que
   compensa mais** (ex.: cabine no 5001, chegam um atrasado em 7003 e um do dia em 5001);
5. o balanceador redistribui as filas entre cabines irmãs quando uma fica sobrecarregada ou para;
6. um **painel de TV** mostra tudo em tempo real, legível de longe: o que cada cabine pinta agora e a seguir,
   o pulmão, os atrasados e as **próximas trocas de tinta**, para o preparador deixar a tinta pronta antes.

> **Os dados deste repositório são sintéticos** (motores, OPs — ordens de produção —, ordens do ERP, cores, prazos e roteiros).
> Só os parâmetros gerais do processo (tempos das camadas, troca, cura, pulmão, demanda e turnos) são valores
> aproximados, liberados para o protótipo. Veja [docs/SEGURANCA_DADOS.md](docs/SEGURANCA_DADOS.md).

---

## Arquitetura

```
 QR code ──► (a) Ingestion Gateway ──consulta──► ERP (mock: ErpSimulado)
  (bipagem)        :8081
                     │ [sgct.ops-recebidas]
                     ▼
            (b) Core Scheduling Engine :8082 ◄──[transbordos]── (c) Load Balancer Worker :8083
               filas das 4 cabines em memória        │                     ▲
               PostgreSQL (histórico)                └──[estado-fabrica]───┘
                     │ [estado-fabrica] [eventos]
                     ▼
            (d) Telemetry Dashboard :8084 ──WebSocket──► painel de TV / tela de bipagem
```

| Microsserviço | Papel | Porta |
|---|---|---|
| `ingestion-gateway` | Recebe a bipagem, consulta o ERP (mock), valida o roteiro, publica no Kafka | 8081 |
| `core-scheduling-engine` | Filas das cabines em memória, prioridade por dias de atraso, análise de troca, cura entre camadas, ajuda das cabines ociosas, PostgreSQL | 8082 |
| `load-balancer-worker` | Gatilho de transbordo L<sub>i</sub> > μ + kσ entre cabines irmãs | 8083 |
| `telemetry-dashboard` | WebSocket + painel de TV (`/`) + tela de bipagem (`/bipagem.html`) | 8084 |
| `scheduling-core` | **Java puro**: camadas, setup, regras, análise de troca, balanceador, simulação | — |
| `sgct-common` | Contratos (records) das mensagens Kafka | — |

**Stack:** Java 21 (Virtual Threads), Spring Boot 3.3, Apache Kafka 3.8 (KRaft),
PostgreSQL 16, WebSocket, Docker, Kubernetes. Detalhes em [docs/ARQUITETURA.md](docs/ARQUITETURA.md).

![Painel do gestor (ilustração com dados fictícios)](docs/painel-exemplo.png)

### Documentação
| Documento | Conteúdo |
|---|---|
| [docs/FORMALIZACAO.md](docs/FORMALIZACAO.md) | Modelo matemático, classificação do problema (NP-difícil), regras Pj e ATCS |
| [docs/RESULTADOS_VALIDACAO.md](docs/RESULTADOS_VALIDACAO.md) | Calibração, teste estatístico, comparação par a par, sensibilidade, distância ao ótimo |
| [docs/ARQUITETURA.md](docs/ARQUITETURA.md) | Microsserviços, modelo de dados, padrões, concorrência |
| [docs/AVALIACAO_USUARIOS.md](docs/AVALIACAO_USUARIOS.md) | Protocolos: teste de 5 s do painel, SUS, avaliação cega de decisões, coleta anonimizada |
| [docs/SEGURANCA_DADOS.md](docs/SEGURANCA_DADOS.md) | O que é sintético, controle de acesso, contingência |

---

## Como rodar

**Pré-requisitos:** Docker Desktop; para compilar fora do Docker, JDK 21 e Maven 3.9+ (o IntelliJ já traz o Maven).

```bash
docker compose up --build
```

- **Painel do gestor (TV):** http://localhost:8084
- **Tela de bipagem (operador):** http://localhost:8084/bipagem.html

### Roteiro rápido
1. Na tela de bipagem, clique **Chegar 5 motores**: aparecem motores fictícios no ERP simulado.
   Bipe com um leitor USB (ele "digita" a OP + Enter), use a câmera do celular/tablet
   (Chrome) ou clique **Simular leitura**. Para testar com leitor de verdade, imprima uma etiqueta de teste com a OP fictícia em qualquer gerador de QR. A tela mostra para qual cabine levar o motor.
2. Na TV, abra **Comandos** (canto inferior direito, ou tecla **C**) para: trazer motores de uma vez,
   parar/liberar cabines, trocar a regra (Pj, ATCS, EDD, Manual...), ligar/desligar a análise de troca, marcar um motor como urgente
   (basta o número curto que aparece na TV, ex.: `051`),
   mudar o k do balanceador e rodar a validação comparativa.
3. **Relógio:** o sistema segue o **horário de Brasília em tempo real** (America/Sao_Paulo), mesmo que o servidor
   ou o navegador estejam em outro fuso. A TV vira o minuto sozinha e mostra "· Brasília" embaixo da hora.
   Para a apresentação, dá para acelerar (cada 2 s = 5 min de fábrica) e ver motores terminando em poucos minutos:
   `docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build`.
   A TV avisa "relógio acelerado (demonstração)" nesse modo.
4. **Contingência:** em **Comandos**, clique **Simular ERP fora do ar** e bipe um motor: a tela do operador avisa que ele
   ficou guardado. Clique **Religar o ERP** e o motor entra na fila sozinho, com o horário da bipagem original.
5. **Pausas:** as pausas fictícias do turno (09:00, 12:00–13:00, 15:00) aparecem como faixa âmbar no painel.
   Para mudar: variável `SGCT_PAUSAS` (ex.: `10:00-10:15,12:30-13:30`).

### Montar o exemplo "atrasado 7003 × do dia 5001" ao vivo
Cadastre os dois motores no ERP simulado e bipe os dois (troque as datas pela data do painel). O ERP simulado
monta a ordem com as operações de pintura e a cor como característica do material; o tempo informado é
ignorado (vale o tempo padrão da cabine, 10 min no acabamento):

```bash
curl -X POST -H "X-API-Key: demo-gestor" localhost:8081/api/erp-simulado/motores/manual -H "Content-Type: application/json" \
  -d '{"op":"OP-ATRASADO","produto":"MOT-X","dataEntrega":"2026-11-29T08:00:00Z","roteiro":[{"camada":"ACABAMENTO","tinta":"7003","tempoPadraoMin":10}]}'
curl -X POST -H "X-API-Key: demo-gestor" localhost:8081/api/erp-simulado/motores/manual -H "Content-Type: application/json" \
  -d '{"op":"OP-DO-DIA","produto":"MOT-Y","dataEntrega":"2026-11-30T18:00:00Z","roteiro":[{"camada":"ACABAMENTO","tinta":"5001","tempoPadraoMin":10}]}'
```

Bipe `OP-ATRASADO` e `OP-DO-DIA` na tela do sequenciador. Para que os dois caiam na mesma cabine,
pare antes a outra cabine de acabamento. A decisão aparece em **Decisões do sistema**.

### Só os algoritmos (sem Docker)
```bash
mvn -pl scheduling-core test                          # testes unitários (inclui o exemplo 5001 × 7003)
mvn -q -pl scheduling-core compile exec:java          # validação comparativa no terminal
```
> No Windows, se os acentos saírem errados no terminal, rode antes `chcp 65001`.

### Pela IDE (para depurar)
```bash
docker compose up -d postgres kafka
```
Depois rode as classes `*Application` de cada módulo (Engine, Gateway, Balancer, Dashboard).

### Testes
```bash
mvn verify        # tudo: unitários + controladores + integração
```
- **Unitários** (`scheduling-core`): regras, análise de troca, balanceador, ótimo exato × força bruta, Wilcoxon.
- **Controladores** (`@WebMvcTest`): códigos HTTP da bipagem (202/400/404/409) e dos comandos do gestor.
- **Integração** (`EngineIntegracaoTest`, Testcontainers): sobe PostgreSQL e Kafka em contêineres,
  aplica as migrações do Flyway, publica um motor no Kafka e confere que ele chega ao banco e ao estado.
  Precisa de Docker; sem Docker o teste é **pulado** (não falha). No GitHub Actions ele roda a cada push.

### Chave de acesso
Ler o painel é livre. Comandos pedem o cabeçalho `X-API-Key`. No Docker Compose as chaves de
demonstração são `demo-gestor` e `demo-operador` (o painel pede a chave na primeira vez). Para trocar,
crie um arquivo `.env` (já ignorado pelo Git) com `SGCT_CHAVE_GESTOR=...` e `SGCT_CHAVE_OPERADOR=...`.
Rodando pela IDE sem essas variáveis, a proteção fica desligada (aparece um aviso no log).

```bash
curl -X PUT -H "X-API-Key: demo-gestor" localhost:8082/api/regra/ATCS
```

### Banco de dados (Flyway)
As tabelas são criadas pelas migrações em `core-scheduling-engine/src/main/resources/db/migration`
(`V1__esquema_inicial.sql`, ...). O Hibernate só **valida** (`ddl-auto: validate`).
Para mudar uma tabela, crie um arquivo novo (`V2__...sql`); nunca altere um que já rodou.
> Se você já tinha rodado uma versão antiga (tabelas criadas pelo Hibernate), apague o volume uma vez:
> `docker compose down -v`.

---

## API

| Método | URL | O que faz |
|---|---|---|
| POST | `:8081/api/bipagem` `{"codigo":"OP-..."}` | Bipagem do QR: consulta ERP, valida, publica |
| POST | `:8081/api/erp-simulado/motores?quantidade=5` | Cria motores fictícios na entrada |
| GET  | `:8081/api/erp-simulado/motores` | Motores aguardando bipagem |
| POST | `:8081/api/erp-simulado/motores/manual` | Cadastra um motor específico (exemplos) |
| POST | `:8081/api/erp-simulado/chegada?quantidade=5` | Cria e já bipa (atalho da demo) |
| GET  | `:8082/api/estado` | Filas, cura, atrasados e indicadores |
| POST | `:8082/api/postos/{CABINE-0x}/parar` · `/liberar` | Parada de cabine |
| PUT  | `:8082/api/regra/{PJ\|ATCS\|EDD\|MANUAL\|FIFO\|SPT}` | Regra de prioridade |
| PUT  | `:8082/api/analise-troca/{true\|false}` | Liga/desliga a análise de troca |
| PUT  | `:8082/api/motores/{op}/urgente/{true\|false}` | Gestor manda o motor "furar a fila" (ou desfaz) |
| GET  | `:8081/api/bipagem/pendentes` | Bipagens feitas com o ERP fora do ar, esperando reenvio |
| POST | `:8081/api/erp-simulado/queda/{true\|false}` | Demo: derruba/religa o ERP simulado |
| GET  | `:8082/api/motores?status=EM_CURA` | Motores por status |
| GET  | `:8082/api/validacao/tabela` | Validação comparativa (texto) |
| GET/PUT | `:8083/api/parametros` | Parâmetros do transbordo (k, margem...) |

---

## Kubernetes

Manifests em [`k8s/`](k8s/) (namespace, PostgreSQL, Kafka, 4 serviços, HPA):

```bash
docker compose build
kind load docker-image sgct-ind/ingestion-gateway:1.0.0 sgct-ind/core-scheduling-engine:1.0.0 \
  sgct-ind/load-balancer-worker:1.0.0 sgct-ind/telemetry-dashboard:1.0.0
kubectl apply -f k8s/
```

---

## Estrutura

```
sgct-ind/
├── scheduling-core/        camadas, setup, regras, análise de troca, balanceador, simulação (Java puro)
├── sgct-common/            mensagens Kafka (records)
├── ingestion-gateway/      (a) bipagem + ERP simulado
├── core-scheduling-engine/ (b) filas, cura, ajuda, persistência
├── load-balancer-worker/   (c) transbordo μ + kσ
├── telemetry-dashboard/    (d) WebSocket + painel de TV + tela de bipagem
├── k8s/                    manifests Kubernetes
├── docs/                   formalização, arquitetura, resultados, avaliação com usuários, segurança
├── Dockerfile              build multi-stage único (ARG MODULE)
└── docker-compose.yml
```
