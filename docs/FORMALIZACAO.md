# Formalização do problema

Este documento descreve o problema de sequenciamento da pintura em linguagem matemática,
classifica-o na literatura de *scheduling*, explica por que uma heurística é necessária e
mostra onde cada elemento está no código.

## 1. Conjuntos e parâmetros

| Símbolo | Significado | No código |
|---|---|---|
| $J$ | motores (OPs) que chegam ao setor | `OrdemPintura` |
| $O_j = (o_{j1}, \dots, o_{jk_j})$ | operações (camadas) do motor $j$, em ordem; $k_j \in \{1,2,3\}$ | `roteiro`, `Etapa` |
| $M = \{1,2,3,4\}$ | cabines | `PostoTrabalho` |
| $M_o \subseteq M$ | cabines que fazem a operação $o$ como trabalho normal (elegibilidade) | `camadasPrincipais` |
| $M^{aj}_o \subseteq M$ | cabines que podem fazer $o$ só quando ociosas (ajuda) | `camadasAjuda` |
| $p_o$ | tempo padrão de pintura da operação $o$ | `tempoPadrao` |
| $\tau_o, \ell_o$ | tinta e camada da operação $o$ | `tinta`, `camada` |
| $s_{o o'}$ | setup se $o'$ vem logo depois de $o$ na mesma cabine | `MatrizSetup` |
| $c$ | tempo de cura entre camadas consecutivas do mesmo motor | `curaMin` |
| $r_j$ | instante da bipagem (liberação da 1ª camada) | `chegada` |
| $d_j$ | prazo do motor = fim da ordem no ERP (fim do último turno daquele dia) | `entrega` |
| $B$ | capacidade do pulmão (motores no setor ao mesmo tempo) | `capacidadePulmao` |
| $\mathcal{T}$ | janelas de trabalho (turnos); fora delas nenhuma operação começa | `CalendarioTurnos` |

Setup dependente da sequência:

$$
s_{oo'} = \begin{cases}
0 & \text{se } \ell_o = \ell_{o'} \text{ e } \tau_o = \tau_{o'} \\
s^{T} & \text{se } \ell_o = \ell_{o'} \text{ e } \tau_o \neq \tau_{o'} \quad \text{(troca de tinta)} \\
s^{L} & \text{se } \ell_o \neq \ell_{o'} \quad \text{(troca de camada)}
\end{cases}
$$

No layout do protótipo: $M_o = \{3,4\}$ e $M^{aj}_o = \{1,2\}$ para zinco e intermediário;
$M_o = \{1,2\}$ e $M^{aj}_o = \{3,4\}$ para acabamento; $p = 7$ (zinco, intermediário) e $10$ min (acabamento);
$s^T = s^L = 20$ min; $c = 120$ min; $B = 40$; 2 turnos (valores aproximados do processo).
Note que $s^T > p$: **uma troca custa mais que uma pintura**, o que torna o agrupamento por tinta
a decisão dominante.

## 2. Variáveis de decisão

- $x_{om} \in \{0,1\}$: a operação $o$ é feita na cabine $m$.
- $y_{oo'm} \in \{0,1\}$: na cabine $m$, $o'$ vem imediatamente depois de $o$.
- $S_o$, $C_o$: início e fim da operação $o$.

## 3. Restrições

1. **Atribuição com elegibilidade:** $\sum_{m \in M_o \cup M^{aj}_o} x_{om} = 1$ para toda operação $o$.
2. **Duração com setup:** $C_{o'} = S_{o'} + s_{oo'} + p_{o'}$ quando $y_{oo'm} = 1$.
3. **Sequência na cabine (disjuntiva):** se $y_{oo'm} = 1$ então $S_{o'} \ge C_o$.
4. **Liberação:** $S_{o_{j1}} \ge A_j \ge r_j$ (entrada no pulmão, ver 8).
5. **Precedência com cura:** $S_{o_{j,i+1}} \ge C_{o_{ji}} + c$.
6. **Sem preempção:** uma pintura iniciada vai até o fim.
7. **Turnos:** $S_o \in \mathcal{T}$ (a operação só começa dentro de um turno; a cura corre a qualquer hora).
8. **Pulmão:** em todo instante $t$, $\big|\{\,j : A_j \le t < C_{o_{jk_j}}\}\big| \le B$, em que $A_j \ge r_j$ é
   a entrada do motor no setor. Com o pulmão cheio, o motor espera fora ($A_j > r_j$), e essa espera
   conta no atraso.
9. **Ajuda (restrição de política, dinâmica):** uma cabine $m \in M^{aj}_o$ só inicia $o$ se,
   naquele instante, ela não tem operação em execução nem operação própria ($o''$ com
   $m \in M_{o''}$) esperando na fila. Por depender do estado no tempo, essa regra não tem
   uma forma linear simples; ela é imposta pelo despachante (`despachar`/`escolherAjuda`).
   No SGCT-Ind a ajuda é, além disso, **opcional**: só acontece se reduzir $Z$, isto é, se o atraso
   ponderado evitado superar $\lambda\,(s_{ida} + s_{volta})$, as duas trocas que a ajuda custa.

Prazo de cada operação, derivado do prazo do motor (usado nas regras e no custo):

$$
d_{ji} = d_j - \sum_{q = i+1}^{k_j} (c + p_{o_{jq}})
$$

## 4. Função objetivo

$$
\min \; Z = \sum_{j \in J} w_j \, T_j \; + \; \lambda \sum_{m} \sum_{o,o'} s_{oo'}\, y_{oo'm}
\qquad T_j = \max(0,\; C_{o_{jk_j}} - d_j)
$$

- $T_j$: atraso do motor ao final do acabamento.
- $w_j = 1 + \max(0, (t - d_j)/1440)$: o peso cresce com os **dias de atraso** já acumulados
  (requisito do negócio: "a principal prioridade é o nível de atraso").
- $\lambda$: custo de um minuto de troca de tinta (capacidade de cabine perdida); padrão $\lambda = 2$.

## 5. Classificação e complexidade

Na notação de Graham et al. (1979), o problema é um **flow shop híbrido de dois estágios**
(fundo → acabamento, com estágios "pulados" conforme o roteiro), máquinas paralelas idênticas
com elegibilidade, setups dependentes da sequência, datas de liberação, tempos de espera
mínimos (cura) e atraso ponderado:

$$
HF2\,(P2, P2) \;\big|\; r_j,\; s_{ij},\; M_j,\; \text{cura} \;\big|\; \textstyle\sum w_j T_j + \lambda \sum s_{ij}
$$

Mesmo o caso mais simples contido nele, uma única máquina sem setup ($1\,||\,\sum w_j T_j$),
já é **fortemente NP-difícil** (Lenstra, Rinnooy Kan e Brucker, 1977). Além disso, o problema
é **dinâmico (online)**: motores chegam por bipagem a qualquer momento e cabines param sem
aviso. Por isso a literatura usa **regras de despacho com re-sequenciamento periódico**
(Pinedo, 2016; Ruiz e Vázquez-Rodríguez, 2010) em vez de resolver o modelo exato a cada
evento, e é essa a abordagem do SGCT-Ind.

## 6. Heurística proposta

A cada evento (bipagem, fim de pintura, fim de cura, parada), o Engine executa:

| Etapa | Decisão | Classe | Custo computacional |
|---|---|---|---|
| Alocação | cabine elegível com menor $L_m + s + p_o$ | `MotorSequenciamento.alocar` | $O(\lvert M \rvert \cdot n)$ |
| Ordenação | fila gulosa pelo índice $P_j$ | `Sequenciador.ordenar` | $O(n \log n + n \cdot K)$, $K$ = classes tinta+camada |
| Análise de troca | compara "seguir a prioridade" × "aproveitar a tinta" nas próximas $H$ pinturas | `AnaliseTroca` | $O(H)$ |
| Ajuda | cabine ociosa pega a operação de fundo de maior prioridade | `tarefaParaAjudar` | $O(n)$ |
| Balanceamento | transbordo se $L_i > \mu + k\sigma$ ou $L_i < \mu - k\sigma$ | `BalanceadorCarga` | $O(\lvert M \rvert^2 \cdot n)$ por movimento |

Índice de prioridade (separável em uma parte da operação e uma parte do setup):

$$
P_o(t) = \alpha(U)\,(d_o - t) + (1 - \alpha(U))\,p_o + \gamma\, s_{\text{atual},o}
\qquad \alpha(U) = \alpha_{\min} + (\alpha_{\max} - \alpha_{\min})\, U
$$

com $U$ = fração das operações em fila que já estão em risco ($t + p_o > d_o$).
Valores padrão: $\alpha_{\min} = 0{,}5$, $\alpha_{\max} = 0{,}9$, $\gamma = 3$.

Análise de troca: sendo $A$ a sequência da fila e $B$ a mesma sequência com a primeira
operação sem setup antecipada,

$$
\text{escolhe } B \iff Z_H(B) < Z_H(A), \qquad
Z_H(\cdot) = \sum_{i=1}^{H} w_i\,\max(0, C_i - d_i) + \lambda \sum_{i=1}^{H} s_i
$$

## 7. Referência de comparação: ATCS

A regra clássica para atraso ponderado com setups dependentes da sequência é o **ATCS**
(*Apparent Tardiness Cost with Setups*, Lee, Bhaskaran e Pinedo, 1997). Escolhe a operação
de **maior** índice:

$$
I_o(t, l) = \frac{w_o}{p_o}\,
\exp\!\left(-\frac{\max(d_o - p_o - t,\, 0)}{k_1\, \bar p}\right)
\exp\!\left(-\frac{s_{lo}}{k_2\, \bar s}\right)
$$

O SGCT-Ind implementa o ATCS (`RegraAtcs`) como concorrente e o compara com o Pj na
validação e contra o **ótimo exato** em instâncias pequenas (`OtimoExato`, enumeração com poda).

## 8. Referências

- GRAHAM, R. L. et al. Optimization and approximation in deterministic sequencing and scheduling: a survey. *Annals of Discrete Mathematics*, v. 5, p. 287–326, 1979.
- LENSTRA, J. K.; RINNOOY KAN, A. H. G.; BRUCKER, P. Complexity of machine scheduling problems. *Annals of Discrete Mathematics*, v. 1, p. 343–362, 1977.
- LEE, Y. H.; BHASKARAN, K.; PINEDO, M. A heuristic to minimize the total weighted tardiness with sequence-dependent setups. *IIE Transactions*, v. 29, n. 1, p. 45–52, 1997.
- PINEDO, M. L. *Scheduling: theory, algorithms, and systems*. 5. ed. Springer, 2016.
- RUIZ, R.; VÁZQUEZ-RODRÍGUEZ, J. A. The hybrid flow shop scheduling problem. *European Journal of Operational Research*, v. 205, n. 1, p. 1–18, 2010.
- ALLAHVERDI, A. The third comprehensive survey on scheduling problems with setup times/costs. *European Journal of Operational Research*, v. 246, n. 2, p. 345–378, 2015.
