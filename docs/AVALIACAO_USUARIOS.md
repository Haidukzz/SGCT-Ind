# Avaliação com usuários e coleta de dados (protocolos)

A validação analítica (docs/RESULTADOS_VALIDACAO.md) mostra que a **lógica** funciona em dados
sintéticos. Este documento descreve os três instrumentos que faltam para fechar o ciclo com pessoas
e dados reais. Nenhum deles exige que dados da empresa entrem no repositório.

| Instrumento | Pergunta que responde | Quem | Tempo |
|---|---|---|---|
| A. Teste de 5 segundos do painel | "O gestor entende o painel de passagem?" | 5 a 8 pessoas do setor | 2 min por pessoa |
| B. Questionário SUS | "O sistema é fácil de usar?" | operadores e gestor, após usar a demo | 3 min |
| C. Avaliação cega de 10 decisões | "O sistema decide como um especialista decidiria?" | gestor / líder da pintura | 20 min |
| D. Coleta anonimizada | "Os parâmetros sintéticos se parecem com a fábrica?" | PCP / líder, 2 a 4 semanas | — |

---

## A. Teste de 5 segundos do painel

Requisito testado: *"o gestor com pressa passa e já precisa ver a informação"*.

1. Abra o painel (ou a reprodução gravada) num momento com pelo menos uma cabine parada e motores atrasados.
2. Mostre a tela por **5 segundos** e esconda.
3. Pergunte, sem dar dicas:
   - Alguma cabine está parada? Qual?
   - Quantos motores estão atrasados no setor?
   - Qual tinta a cabine 1 está usando?
4. Anote acertos (0 a 3) e o que a pessoa disse ter olhado primeiro.

**Meta:** 80% de acerto nas duas primeiras perguntas. Se uma pergunta falhar com várias pessoas,
o elemento correspondente do painel precisa de mais destaque.

---

## B. Questionário SUS (System Usability Scale)

Escala de Brooke (1996), padrão em avaliação de usabilidade. Cada item vai de
1 (discordo totalmente) a 5 (concordo totalmente).

| # | Afirmação |
|---|---|
| 1 | Eu usaria este sistema com frequência. |
| 2 | Achei o sistema mais complicado do que precisava ser. |
| 3 | Achei o sistema fácil de usar. |
| 4 | Eu precisaria da ajuda de alguém técnico para usar o sistema. |
| 5 | As funções do sistema estão bem integradas entre si. |
| 6 | Achei que o sistema tem coisas inconsistentes demais. |
| 7 | Imagino que a maioria das pessoas aprenderia a usar o sistema rapidamente. |
| 8 | Achei o sistema trabalhoso de usar. |
| 9 | Eu me senti seguro(a) usando o sistema. |
| 10 | Precisei aprender muita coisa antes de conseguir usar o sistema. |

**Cálculo (por pessoa):**
- itens ímpares: nota − 1;
- itens pares: 5 − nota;
- soma × 2,5 = pontuação de 0 a 100.

**Leitura:** a média de referência da literatura é **68**. Acima de 80 é considerado muito bom.
Com poucas pessoas, apresente a média **e** a menor nota, e não tire conclusão estatística.

**Aplicação:** separe operadores (tela de bipagem) e gestor (painel e comandos). Aplique logo depois
de a pessoa usar a demo por 5 a 10 minutos.

---

## C. Avaliação cega de 10 decisões do sistema

Objetivo: comparar a decisão do sistema com a de quem conhece a pintura, **sem dizer qual é a do sistema**.

### Montagem
1. Rode a demo (ou a simulação) e colete 10 situações em que o sistema tomou uma decisão
   que não é óbvia. O painel registra todas em **Decisões do sistema**. Inclua:
   - 4 decisões de análise de troca ("aproveitou a tinta" e "manteve o atrasado");
   - 3 transbordos entre cabines;
   - 3 escolhas comuns de fila, com motores de atraso parecido e tintas diferentes.
2. Para cada situação, monte um cartão com:
   - a tinta atual da cabine;
   - os 3 primeiros motores da fila (tinta, tempo, dias de atraso);
   - **duas opções (A e B)**: a do sistema e a alternativa. Sorteie qual fica em A.

### Pergunta por cartão
- Qual você faria primeiro? ☐ A ☐ B ☐ tanto faz
- Quão seguro você está? 1 2 3 4 5
- Por quê? (uma linha)

### Análise
- **Concordância** = cartões em que o especialista escolheu a mesma opção que o sistema ÷ 10.
- Cada discordância é **material valioso**. Registre o motivo e transforme-o num caso de teste ou
  num parâmetro (ex.: "a 7003 demora mais para limpar" → matriz de setup por par de tintas).
- Meta indicativa: concordância de 7 em 10 ou mais. Abaixo disso, discuta os motivos antes de
  culpar a regra: a métrica ou a restrição pode estar faltando no modelo.

---

## D. Coleta anonimizada de dados (para calibrar o modelo)

Objetivo: substituir as distribuições **sintéticas** do gerador por distribuições **medidas**, sem
que nenhum dado identificável saia da empresa.

### O que coletar (planilha, 2 a 4 semanas)

| Campo | Como anonimizar | Para que serve |
|---|---|---|
| OP | trocar por um número sequencial (1, 2, 3…); a tabela de conversão fica com você, fora do repositório | ligar as linhas do mesmo motor |
| Data de entrega | guardar só a **diferença em horas** para a chegada na pintura | taxa de motores já atrasados e folga |
| Hora de chegada na pintura | guardar só **dia da semana e hora** | ritmo de chegada |
| Roteiro (camadas) | como está (zinco / intermediário / acabamento) | proporção dos roteiros |
| Tinta | trocar o código por T1, T2, …; a conversão fica com você | frequência de cada tinta |
| Início e fim de cada camada, cabine | como está | tempo real de pintura por camada |
| Trocas de tinta (de → para, minutos) | com os códigos T1, T2… | matriz de setup real |
| Paradas de cabine (início, fim, motivo genérico) | motivo em categorias (manutenção, falta de pessoa…) | MTBF e duração das paradas |

### Onde guardar
- Na pasta `dados-reais/` (já está no `.gitignore`), ou fora do projeto.
- Nunca em commits, issues, prints de tela ou slides.

### Como usar
1. Calcule, da planilha:
   - média e faixa do tempo de cada camada;
   - matriz de setup;
   - taxa de chegada por hora;
   - fração de motores já atrasados;
   - intervalo médio entre paradas.
2. Coloque os valores num arquivo `application-real.yml` (também no `.gitignore`) ou numa
   `ConfiguracaoFabrica` privada.
3. Rode a validação de novo. Se os ganhos mudarem muito, a seção 5 de docs/RESULTADOS_VALIDACAO.md
   (sensibilidade) ajuda a explicar o motivo.

### Linha de base real (o "Manual" medido)
Na mesma planilha, a ordem em que os motores **foram** pintados é a decisão manual de hoje.
Com ela dá para medir o OTD e as trocas reais do período e comparar com o que o simulador prevê para a
regra "Manual". Se os números baterem, a linha de base está validada. Se não baterem, a regra "Manual"
precisa ser ajustada antes de comparar. Um passo seguinte (trabalho futuro) é uma regra que siga
exatamente a ordem histórica, para reproduzir o período no simulador.
