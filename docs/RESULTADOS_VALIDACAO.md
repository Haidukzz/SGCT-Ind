# Resultados da validação analítica — setor de pintura

> Os **parâmetros do processo** (tempos de pintura, troca, cura, pulmão, demanda e turnos) são valores
> aproximados informados para o protótipo. **Motores, prazos, cores e chegadas são sintéticos**, gerados
> pelo próprio sistema (`GeradorDadosSinteticos`). Os números validam a **lógica**. A validação com o
> histórico real é trabalho futuro (seção 8).

## Como reproduzir

```bash
# tudo de uma vez (≈ 25 s)
mvn -q -pl scheduling-core compile exec:java -Dexec.args="tudo"

# ou por partes
mvn -q -pl scheduling-core compile exec:java -Dexec.args="calibracao 600 10"
mvn -q -pl scheduling-core compile exec:java -Dexec.args="comparacao 1200 42 30"
mvn -q -pl scheduling-core compile exec:java -Dexec.args="pares 1200 42 30"
mvn -q -pl scheduling-core compile exec:java -Dexec.args="sensibilidade 1200 10"
mvn -q -pl scheduling-core compile exec:java -Dexec.args="capacidade 1200 5"
mvn -q -pl scheduling-core compile exec:java -Dexec.args="otimalidade 200"
```

Os resultados são determinísticos: mesma semente, mesmos números.

---

## 1. Desenho do experimento

| Item | Valor |
|---|---|
| Cabines | 1 e 2: acabamento; 3 e 4: zinco e intermediário (preferência). A ajuda vale nos dois sentidos, **só quando a cabine está ociosa**: 1 e 2 fazem fundo, 3 e 4 fazem acabamento |
| Tempo padrão | zinco 7 min · intermediário 7 min · acabamento 10 min |
| Troca | de tinta 20 min · de camada 20 min |
| Cura entre camadas | 2 h (continua correndo à noite) |
| Pulmão | 40 motores (esperando, pintando ou em cura); cheio → o motor espera fora |
| Demanda | 50 motores/dia, 2 turnos (06:00 às 22:00 na simulação) |
| Roteiros (fictícios) | 40% só acabamento · 30% intermediário + acabamento · 10% zinco + acabamento · 20% zinco + intermediário + acabamento |
| Prazo | "fim da ordem": um dia, valendo até o fim do 2º turno. 20% dos motores chegam já atrasados (1 a 3 dias) |
| Perturbações | paradas aleatórias de cabine (a cada ~2 400 min de trabalho, 1 a 4 h); tempo real = padrão × N(1; 0,15) |

**Comparação pareada:** em cada replicação, todos os cenários recebem **os mesmos motores e as mesmas
paradas**. A diferença entre os cenários vem só da lógica de decisão.

**Linha de base "Manual":** ordem de chegada, aproveitando a tinta que já está na cabine. O motor vai para
a cabine com menos motores na fila. Quando uma cabine para, nada é redistribuído.

### 1.1 Métrica principal: custo evitável

```
Z = Σ w_j · atraso_j + λ · Σ minutos de troca,     w_j = 1 + dias de atraso na chegada,   λ = 2
```

Um motor que já chega 3 dias atrasado termina atrasado **com qualquer regra**. A métrica principal é o
**custo evitável** (`Z evit.`): Z menos o atraso que o motor teria se fosse pintado na hora, sem fila e
sem troca (`SimuladorFabrica.atrasoInevitavel`).

### 1.2 Métricas secundárias
- **OTD\***: entrega no prazo entre os motores que chegaram no prazo.
- **Lead atrasados**: minutos no setor dos motores que chegaram atrasados.
- **WIP**: motores no pulmão, em média.
- **Trocas**: quantidade de setups.
- **Pulmão cheio**: % do tempo com os 40 lugares ocupados.

### 1.3 Estatística
- **Wilcoxon pareado bilateral** (`TesteWilcoxon`, conferido contra o SciPy).
- **Tamanho de efeito** r = |z| / √n (0,1 pequeno · 0,3 médio · 0,5 grande).
- **IC 95%** da média das diferenças.
- **Sementes separadas:** os parâmetros foram escolhidos nas sementes de **calibração** (1000–1009), e os
  resultados das seções 3 a 6 usam as sementes de **teste** (42 em diante).

---

## 2. Calibração (sementes 1000–1009, 600 motores × 10 replicações × 3 níveis de demanda)

A calibração usa três níveis de demanda (50, 65 e 80 motores/dia). A nota de cada configuração é a média,
nos três níveis, do custo evitável **relativo ao Manual** daquele nível. Com uma demanda só, as configurações
empatam e a escolha seria feita por ruído.

| # | Configuração | Z / Z manual | OTD\* | Trocas |
|---:|---|---:|---:|---:|
| 1 | ATCS k1=32 k2=0,50 + análise de troca λ=2 | 68,0% | 97,1% | 598 |
| 7 | Pj γ=1 + análise de troca λ=1 | 68,1% | 97,1% | 616 |
| **13** | **Pj γ=6 + análise de troca λ=2** (adotada) | **68,3%** | 97,1% | 601 |
| 18 | Pj γ=6 + análise de troca λ=4 | 69,1% | 97,1% | 584 |
| 22 | melhor sem análise de troca: Pj γ=6 | 85,0% | 97,0% | 855 |
| 34 | pior: Pj γ=0 sem análise de troca | 86,9% | 97,0% | 871 |

**Leitura:**
1. **A análise de troca é o que separa os grupos:** com ela, o custo fica em 68% a 69% do Manual;
   sem ela, em 85% a 87%. Ela decide duas coisas: se compensa aproveitar a tinta da cabine e se
   compensa uma cabine livre ajudar a outra dupla (seção 3.1).
2. Dentro de cada grupo, os parâmetros quase não importam: as 21 configurações com análise de troca
   ficam entre 68,0% e 69,4%.
3. **Configuração adotada:** Pj γ = 6 + análise de troca λ = 2 + transbordo (`Cenario.SGCT_IND`).
   Ela fica a 0,3 p.p. da 1ª colocada, diferença menor que a variação entre replicações. Foi mantida
   por ser explicável para o chão de fábrica ("dias de atraso + tempo + troca").

---

## 3. Teste (sementes 42–71, 1 200 motores × 30 replicações, 50 motores/dia)

| Cenário | Z evit. | OTD\* | WIP | Trocas | Ajudas | Lead atras. (min) | Δ custo vs Manual (IC 95%) | p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Manual (chegada + tinta) | 122 | 97,0% | 7,2 | 1 851 | 944 | 203 | — | — |
| EDD + transbordo | 117 | 97,0% | 7,1 | 1 809 | 914 | 197 | 4,0% ± 0,6 | < 0,001 |
| Pj + transbordo | 117 | 97,0% | 7,1 | 1 798 | 917 | 196 | 4,7% ± 0,6 | < 0,001 |
| ATCS + transbordo | 116 | 97,0% | 7,1 | 1 798 | 916 | 197 | 4,8% ± 0,6 | < 0,001 |
| ATCS + troca + transbordo | **92** | 97,1% | 7,1 | **1 232** | 39 | 187 | **24,5% ± 0,9** | < 0,001 |
| **SGCT-Ind (Pj + troca + transb.)** | **93** | 97,1% | 7,1 | **1 232** | 39 | 188 | **24,4% ± 0,9** | < 0,001 |

Com 50 motores/dia, contra o Manual, o SGCT-Ind teve:
- custo evitável **−24%**;
- **−33% de trocas de tinta** (619 a menos em 1 200 motores, ≈ 206 h de cabine);
- motores já atrasados saindo **8% mais rápido**.

O OTD\* fica igual (97,0% → 97,1%). Com quatro cabines podendo pintar acabamento, há folga, e o
prazo já é cumprido no Manual. O ganho está nas trocas.

### 3.1 Por que a ajuda pesa tanto

As cabines 3 e 4 preferem o fundo, mas podem pintar acabamento quando estão livres. As cabines 1 e 2
podem fazer fundo da mesma forma. Com 50 motores/dia, as cabines do fundo ficam livres boa parte do tempo.

- **Manual e regras sem análise:** a cabine livre ajuda **sempre** (≈ 915 ajudas em 1 200 motores).
  Cada ajuda custa **duas trocas**: ir para a camada da ajuda e depois voltar para a camada dela.
- **SGCT-Ind:** a cabine livre só ajuda quando **compensa** (`AnaliseTroca.ganhoDaAjuda`):
  ```
  ganho = custo da fila do dono COM a operação − custo SEM ela − custo da operação feita pela ajudante
  ajuda se ganho > λ × (troca de ida + troca de volta)        (pedido urgente: ajuda sempre)
  ```
  Resultado: 39 ajudas, só quando havia atraso real a evitar. A cabine "prefere" a camada dela,
  como no processo.

---

## 4. Comparação par a par — SGCT-Ind contra cada alternativa (30 replicações)

| Alternativa | Δ Z evit. | p | efeito r | Δ OTD\* (p.p.) | p | Δ trocas | p |
|---|---:|---:|---:|---:|---:|---:|---:|
| Manual | +24,3% | < 0,001 | 0,87 | +0,1 | 0,036 | +33,4% | < 0,001 |
| EDD + transbordo | +21,1% | < 0,001 | 0,87 | +0,1 | 0,288 | +31,9% | < 0,001 |
| Pj + transbordo | +20,5% | < 0,001 | 0,87 | +0,1 | 0,501 | +31,5% | < 0,001 |
| ATCS + transbordo | +20,5% | < 0,001 | 0,87 | +0,1 | 0,527 | +31,5% | < 0,001 |
| ATCS + troca + transbordo | −0,1% | 0,475 | 0,13 | 0,0 | 0,584 | 0,0% | 0,664 |

Δ positivo = SGCT-Ind melhor.

**Discussão honesta:**
1. **Quase todo o ganho vem da análise de troca,** que decide a tinta e a ajuda. Só trocar a regra de
   prioridade (EDD, Pj, ATCS sem análise) melhora 4% a 5%.
2. **Pj e ATCS se equivalem** quando os dois usam a análise de troca (p = 0,475). O Pj foi mantido por ser explicável.
3. Com 5 comparações, o critério de Bonferroni exige p < 0,01. As diferenças de custo e de trocas
   contra as quatro primeiras alternativas passam com folga. A diferença de OTD\* não é significativa:
   não se deve afirmar ganho de prazo com 50 motores/dia.
4. **O ganho cresce quando a fábrica aperta** (seções 5 e 6).

---

## 5. Sensibilidade (sementes de teste, 1 200 motores × 10 replicações)

SGCT-Ind × Manual, variando um fator de cada vez. Valores de referência: troca de 20 min, 50 motores/dia
e 20% já atrasados.

| Fator | Nível | Δ custo | Δ OTD\* (p.p.) | Δ lead atras. | Δ trocas | Pulmão cheio (Manual → SGCT) |
|---|---|---:|---:|---:|---:|---|
| Troca de tinta | 10 min | 17,0% | 0,1 | 2,2% | 33,6% | 0% → 0% |
| | **20 min** | 24,5% | 0,2 | 7,8% | 33,7% | 0% → 0% |
| | 40 min | **42,3%** | **1,6** | 36,2% | 30,0% | 0% → 0% |
| Demanda | 35/dia | 23,9% | 0,2 | 6,1% | 34,7% | 0% → 0% |
| | **50/dia** | 24,5% | 0,2 | 7,8% | 33,7% | 0% → 0% |
| | 65/dia | 29,7% | 0,3 | 15,3% | 31,9% | 0% → 0% |
| | 80/dia | **43,8%** | **1,0** | 32,1% | 30,5% | 1% → 0% |
| Motores já atrasados | 10% | 28,3% | 0,1 | 9,0% | 35,6% | 0% → 0% |
| | **20%** | 24,5% | 0,2 | 7,8% | 33,7% | 0% → 0% |
| | 40% | 21,1% | 0,2 | 7,0% | 31,3% | 0% → 0% |

O custo é menor em todas as replicações de todos os níveis (p = 0,006, o menor p possível com n = 10).
A redução de trocas fica entre 30% e 36% em todos os cenários.

**Leitura:** quanto mais cara a troca e mais carregada a fábrica, maior o ganho em custo e em tempo
dos atrasados. Mesmo com pouca demanda, o SGCT-Ind economiza cerca de um terço das trocas.

---

## 6. Capacidade — até quantos motores por dia o pulmão aguenta

| Demanda | Manual: pulmão cheio · OTD\* | SGCT-Ind: pulmão cheio · OTD\* |
|---|---|---|
| 50/dia | 0% · 96,9% | 0% · 97,2% |
| 70/dia | 0% · 96,8% | 0% · 97,3% |
| 80/dia | 1% · 95,8% | 0% · 96,6% |
| 90/dia | **36%** · 91,9% | 2% · 96,3% |
| 100/dia | 81% · 73,8% | **26%** · 96,4% |
| 110/dia | 87% · 55,5% | 73% · 92,9% |

**Capacidade** (pulmão lotado menos de 10% do tempo): **Manual ≈ 80 motores/dia · SGCT-Ind ≈ 90 motores/dia (+13%)**.

Hoje, com 50 motores/dia, há folga. A diferença aparece num pico de demanda ou numa semana com cabine
parada. Com 100 motores/dia, o Manual fica com o pulmão lotado 81% do tempo e o OTD\* cai para 74%. O SGCT-Ind
lota 26% do tempo e mantém 96%. O motivo é físico: cada troca evitada libera o tempo de duas pinturas.

---

## 7. Distância ao ótimo (1 cabine de acabamento, 10 min por motor, 200 instâncias por tamanho)

Em instâncias pequenas, o ótimo exato é calculado por **branch and bound** (`OtimoExato`, conferido contra
força bruta em `OtimoExatoTest`).

```
gap = (Z_heurística − Z*) / (Z* − LB),    LB = custo que existiria mesmo na melhor ordem possível
```

| Heurística | gap n=6 | gap n=8 | gap n=9 | % no ótimo (n=9) | tempo (n=9) |
|---|---:|---:|---:|---:|---:|
| Manual | 30,5% | 39,6% | 44,3% | 0,0% | 33 µs |
| EDD | 41,9% | 51,9% | 56,5% | 1,5% | 18 µs |
| ATCS | 14,4% | 18,6% | 17,3% | 9,5% | 12 µs |
| Pj | 13,4% | 15,6% | 22,5% | 21,0% | 16 µs |
| **Pj + análise de troca** (SGCT-Ind) | **2,7%** | **5,1%** | 7,0% | **38,5%** | 25 µs |
| ATCS + análise de troca | 3,1% | 5,6% | **6,1%** | 31,5% | 18 µs |
| Ótimo exato | 0% | 0% | 0% | 100% | **9,7 ms** |

**Leitura:**
- A heurística adotada fica **a 3% a 7% do ótimo** e decide em microssegundos.
- **A análise de troca reduz o gap do Pj a menos de um terço** (22,5% → 7,0% com n = 9). Quando a troca
  custa o dobro da pintura, olhar algumas operações à frente faz diferença.
- O EDD fica pior que o Manual: ordenar só por prazo ignora a tinta e multiplica as trocas.
- O ótimo exato cresce como n!: 0,1 ms (n=6), 1,3 ms (n=8), 9,7 ms (n=9). Com 15 a 20 motores na fila
  ele levaria horas. Isso justifica o uso de heurística (problema NP-difícil, ver docs/FORMALIZACAO.md).

---

## 8. Limitações e ameaças à validade

| Ameaça | Como foi tratada | O que fica em aberto |
|---|---|---|
| Motores, cores e prazos sintéticos | Parâmetros do processo informados; sensibilidade em troca, demanda e atrasados | Calibrar mix de cores e prazos com histórico real anonimizado (docs/AVALIACAO_USUARIOS.md) |
| Parâmetros "ajustados à prova" | Calibração e teste em sementes diferentes; calibração em 3 níveis de demanda | — |
| Muitas comparações | Bonferroni discutido na seção 4 | — |
| Uma cabine pinta um motor por vez | Hipótese do modelo | Confirmar se há pintura em lote |
| Troca fixa de 20 min para qualquer par de tintas | Matriz simplificada (tinta / camada) | Matriz cor a cor (claro → escuro costuma ser mais rápido) |
| Horário dos turnos (06:00–22:00) | Valor fictício com 16 h | Horário real e pausas |
| Linha de base "Manual" é uma aproximação | Regra descrita e reproduzível | Validar com o gestor como a fila é montada hoje |
| No Manual, a cabine livre ajuda **sempre** a outra dupla | Hipótese conservadora do que "pode ajudar" significa hoje | Confirmar com o gestor com que frequência as cabines 3 e 4 pegam acabamento; se raramente, o Manual troca menos e perde capacidade |
| Aceitação pelos operadores | Painel de leitura rápida; regra explicável | Questionário SUS e avaliação cega de decisões |
