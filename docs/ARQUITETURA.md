# Arquitetura do SGCT-Ind (setor de pintura)

## 1. Visão geral

```mermaid
flowchart LR
    ETQ[Etiqueta de papel com QR<br/>impressa após a prensagem<br/>por outro sistema] -. acompanha o motor .-> QR
    QR[Leitor de QR code] -- bipagem --> GW[a. Ingestion Gateway]
    GW -- consulta OP --> ERP[(ERP<br/>mock: ErpSimulado)]
    GW -- sgct.ops-recebidas --> ENG[b. Core Scheduling Engine]
    ENG <--> DB[(PostgreSQL 16)]
    ENG -- sgct.estado-fabrica --> LB[c. Load Balancer Worker]
    LB -- sgct.transbordos --> ENG
    ENG -- estado-fabrica / eventos --> TD[d. Telemetry Dashboard]
    LB -- diagnostico-carga --> TD
    TD -- WebSocket --> TV[Painel de TV do gestor]
    TD -- página --> OP[Tela de bipagem do operador]
```

Comunicação **assíncrona** por eventos (Kafka) entre os serviços; REST só na borda
(bipagem, consulta ao ERP, comandos do painel).

## 2. Responsabilidades

| Serviço | Faz | Não faz |
|---|---|---|
| Ingestion Gateway | Normaliza o código lido no QR, consulta o ERP pela porta `ConsultaErp`, valida roteiro/tintas, publica | Não decide cabine |
| Core Scheduling Engine | **Único dono das filas.** Aloca camadas, decide a ordem (dias de atraso + análise de troca), controla cura, ajuda das cabines ociosas, persiste | Não decide transbordos |
| Load Balancer Worker | Lê a fotografia, calcula μ, σ, L<sub>crit</sub> por grupo, decide transbordos | Não altera filas |
| Telemetry Dashboard | Repassa mensagens via WebSocket; serve o painel e a tela de bipagem | Sem regra de negócio |

## 3. Modelo do setor de pintura (módulo `scheduling-core`)

### 3.1 Motor, roteiro e camadas
- `OrdemPintura` = um motor (OP) com o **roteiro**: lista ordenada de `Etapa(camada, tinta, tempo)`.
  Roteiros possíveis: só ACABAMENTO; INTERMEDIARIO → ACABAMENTO; ZINCO → ACABAMENTO;
  ZINCO → INTERMEDIARIO → ACABAMENTO.
- **De onde vem o roteiro:** o ERP não entrega o roteiro de pintura pronto. O Gateway lê as
  **operações da ordem** e fica só com as de pintura ("PINTAR FUNDO" = zinco, "PINTAR INTERMEDIARIO",
  "PINTAR ACABAMENTO"), descartando as já **confirmadas**. As outras operações (lavar, jatear, emassar,
  montar, embalar) são ignoradas. A tinta vem de uma **característica do material** (`InterpretadorOrdem`).
  Textos e nomes de característica ficam no `application.yml` (`sgct.erp.pintura`).
- **Tempos padrão:** zinco 7 min, intermediário 7 min, acabamento 10 min.
- `Tarefa` = uma camada de um motor (o que entra na fila de uma cabine).
- **Cura:** quando uma camada termina, a próxima só é liberada depois de `curaMin` (**2 h**). A cura
  continua correndo à noite, quando ninguém pinta.
- **Prazo do motor = fim da ordem** (maior data de fim das operações no ERP), valendo até o fim do
  último turno daquele dia. **Prazo da etapa:** `prazo do motor − Σ (cura + tempo) das camadas seguintes`.
- **Pulmão:** cabem cerca de **40 motores** no setor (esperando, pintando ou em cura). O painel mostra a
  ocupação; na simulação, com o pulmão cheio, o motor que chega espera fora até abrir vaga.
- **Turnos:** 2 turnos (~16 h). Na simulação, 06:00 às 22:00 (horário fictício); os motores só chegam
  durante os turnos.

### 3.2 Cabines

| Cabine | Grupo | Faz normalmente | Faz como ajuda (só ociosa) |
|---|---|---|---|
| 1, 2 | ACABAMENTO | Acabamento | Zinco, Intermediário |
| 3, 4 | FUNDO | Zinco, Intermediário (preferência) | Acabamento |

**Ociosa** = ativa, sem operação em execução e com a fila vazia. Nesse caso ela procura, nas
filas das outras cabines uma operação que ela pode fazer como ajuda (fundo, para as cabines 1 e 2;
acabamento, para as cabines 3 e 4). Ajudar custa **duas trocas** (ida e volta), então, com a análise de
troca ligada, ela só ajuda se o atraso evitado valer mais que essas trocas
(`Sequenciador.escolherAjuda` → `AnaliseTroca.ganhoDaAjuda`). Pedido urgente do gestor recebe ajuda sempre.

### 3.3 Setup (`MatrizSetup`)
mesma camada e tinta → 0 · outra tinta → 20 min · outra camada → 20 min.
Com pintura de 7 a 10 min, **uma troca custa o dobro de uma pintura**: agrupar por tinta é o que mais pesa.
A carga L<sub>i</sub> de cada cabine soma os setups previstos na ordem da fila.

### 3.4 Prioridade da fila (padrão Strategy)
`prioridade = base(operação) + pesoSetup × setup` — menor valor pinta antes.

| Regra | base | pesoSetup |
|---|---|---|
| **PJ** (padrão) | α·(d<sub>j</sub> − t) + (1 − α)·p<sub>j</sub> | γ = 6 |
| EDD | d<sub>j</sub> | 0 |
| MANUAL (linha de base) | r<sub>j</sub> (chegada) | 1 |
| FIFO | r<sub>j</sub> | 0 |
| SPT | p<sub>j</sub> | 1 |

α = 0,5 + 0,4·U (U = fração das operações em risco). Como α ≥ 0,5, **cada dia de atraso vale
pelo menos 720 pontos**: o mais atrasado vai na frente. O termo γ·setup agrupa a mesma tinta
entre motores de prazo parecido. A fila é montada de forma gulosa (a melhor depois da tinta
atual, depois a melhor depois dela...), separando por classe tinta + camada.

### 3.5 Análise de troca (`AnaliseTroca`) — "o que compensa mais?"
Quando a primeira da fila exige troca e existe uma operação que dispensa a troca:

```
Cenário A: seguir a prioridade      (ex.: 7003 atrasado → 5001 do dia → ...)
Cenário B: aproveitar a tinta atual (ex.: 5001 do dia → 7003 atrasado → ...)

custo = Σ peso_j × atraso_j + λ × Σ setup        (próximas 4 pinturas)
peso_j = 1 + dias de atraso que a etapa já tem   λ = 2
```

Escolhe o menor custo e publica a decisão com a explicação (painel → "Decisões do sistema").
Regra prática que sai da conta: compensa pintar primeiro o da mesma tinta quando ele leva
menos que `λ × setup ÷ peso do atrasado`. Com troca de 20 min e acabamento de 10 min, compensa enquanto
o atrasado tem menos de 3 dias de atraso (peso < 4): 10 min de espera × peso < 2 × 20 min.

### 3.6 Gatilho de transbordo (`BalanceadorCarga`)
Dentro de cada grupo (FUNDO, ACABAMENTO):

```
μ, σ = média e desvio das cargas das cabines irmãs ativas      L_crit = μ + k·σ   (k = 1)
L_i > L_crit (e > μ + 30 min) → SOBRECARGA: cede a operação do fim da fila
L_i < μ − k·σ                 → SUBCARGA: puxa do fim da fila da irmã mais carregada
cabine parada → carga + 150 min (duração esperada da parada); cede as próximas da fila
só move se L_destino + setup + p_j < L_origem e se o destino faz a camada
```

### 3.7 Pedido urgente do gestor e pausas do turno
- **Furar a fila** (`PUT /api/motores/{op}/urgente/true`): a operação recebe a marca `urgente` e o
  `Sequenciador` subtrai uma constante muito grande (M = 10⁹) da prioridade. É o método do "M grande":
  o urgente vai para a frente em **qualquer regra**, e entre dois urgentes a regra continua decidindo.
  A `AnaliseTroca` não tenta passar outro motor na frente de um urgente. A marca vale para as camadas
  seguintes do mesmo motor e é gravada no banco (`motor_pintura.urgente`), então sobrevive a um reinício.
- **Pausas** (`SGCT_PAUSAS`, ex.: `09:00-09:15,12:00-13:00,15:00-15:15`): `CalendarioTurnos` diz se um
  minuto cai numa pausa. Durante a pausa nenhuma cabine **começa** camada nova; a que está pintando
  termina. O painel mostra uma faixa âmbar e as cabines livres como **PAUSA**. Na simulação, as pausas
  viram paradas programadas de todas as cabines (`GeradorDadosSinteticos.paradasDoCalendario`).

### 3.8 Simulação de eventos discretos
`SimuladorFabrica` usa as mesmas classes do sistema real. Eventos: chegada de etapa, fim de
pintura, início/fim de parada. Simplificações: sem preempção; parada bloqueia só novos
inícios; setup determinístico; duração real com ruído N(1; 0,15).

## 4. Fluxo da bipagem
1. Operador bipa → `POST /api/bipagem {"codigo": "..."}` (o leitor USB funciona como teclado).
2. `ValidadorMotor.normalizarCodigo` limpa o texto (aceita "of-123", URL ".../OP-123").
3. `ConsultaErp.buscarPorOp` (implementação `ErpSimulado`; a real ficaria fora do repositório).
4. Valida camadas em ordem, tinta do catálogo da camada, tempo > 0, data de entrega.
5. Rejeita leitura duplicada (409), OP inexistente (404), dados inválidos (400).
6. Publica `OrdemPinturaMsg`; a tela consulta o Engine e mostra "levar para a CABINE-0x, posição n".

## 5. Padrões de projeto

| Padrão | Onde |
|---|---|
| Strategy | `RegraDespacho` + `TipoRegra` |
| Factory (simples) | `TipoRegra.criar()` |
| Port / Adapter | `ConsultaErp` (ERP simulado × ERP real) |
| Event-Driven / Pub-Sub | tópicos Kafka |
| Command | `TransbordoMsg` (Worker decide, Engine executa) |
| Repository | Spring Data JPA |
| Snapshot | `EstadoFabricaMsg` a cada ciclo |
| Idempotent Consumer | Engine ignora motor já recebido; Gateway rejeita bipagem duplicada |
| Value Object | `MatrizSetup`, `Etapa` |

## 6. Modelo de dados (PostgreSQL)

```mermaid
erDiagram
    MOTOR_PINTURA {
        varchar op_id PK
        varchar produto
        varchar roteiro "ZINCO:ZN-01:45;INTERMEDIARIO:INT-CINZA:60;ACABAMENTO:5001:50"
        int etapa_atual
        timestamp data_entrega
        varchar status "NA_FILA | PINTANDO | EM_CURA | CONCLUIDO"
        varchar cabine_atual
        timestamp bipado_em
        timestamp concluido_em
        boolean no_prazo
        boolean urgente "gestor mandou furar a fila"
    }
    HISTORICO_ETAPA {
        bigint id PK
        varchar op_id
        varchar camada
        varchar tinta
        varchar cabine
        timestamp inicio
        timestamp fim
        bigint setup_min
        boolean ajuda
    }
    HISTORICO_TRANSBORDO {
        bigint id PK
        varchar op_id
        varchar posto_origem
        varchar posto_destino
        varchar motivo
    }
    MOTOR_PINTURA ||--o{ HISTORICO_ETAPA : "op_id"
    MOTOR_PINTURA ||--o{ HISTORICO_TRANSBORDO : "op_id"
```

## 7. Painel do gestor (requisito: "entender de passagem")
- Fundo escuro, números grandes, **uma cor = um significado**: verde pintando · âmbar troca de
  tinta / vence hoje · vermelho atrasado / parada · azul ajudando a outra dupla · cinza ociosa.
- Por cabine: estado, tinta em uso (quadrado com a cor e o código), motor atual com selo de
  atraso (+1,2 d / HOJE / em 2 d), progresso, próximos 4 com ⟲ onde haverá troca.
- Topo: motores atrasados no setor, pintados hoje, % no prazo, no setor, em cura, trocas.
- Lateral: ranking dos mais atrasados e motores em cura.
- Rodapé: decisões do sistema em linguagem simples.
- Controles da demonstração escondidos (⚙ ou tecla C), para a TV ficar limpa.

## 8. Concorrência, escalabilidade e alta disponibilidade
- Virtual Threads (`spring.threads.virtual.enabled=true`); estado do Engine protegido por
  `ReentrantLock` (evita *pinning* do `synchronized` no Java 21).
- Kubernetes: Gateway e Dashboard com HPA; Balancer com 2 réplicas (hot standby pelo consumer
  group); **Engine com 1 réplica** (`Recreate`), estado recuperado do PostgreSQL.

## 9. Limitações conhecidas
1. Engine não escala horizontalmente (evolução: particionar por grupo de cabines).
2. Camada interrompida por reinício recomeça; cura interrompida é liberada na hora.
3. Bipagem duplicada é controlada em memória no Gateway (com várias réplicas, só o Engine garante).
4. Setup e cura fixos (evolução: medir no histórico e calibrar por tinta/cabine).
5. Tempo padrão ≠ tempo real (ponto frágil do relatório) — calibrar com `historico_etapa`.
6. APIs sem autenticação no protótipo.
7. Integração com o ERP real substituída pelo `ErpSimulado`.
