package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Tarefa;

/**
 * Resultado da escolha da próxima operação de uma cabine.
 *
 * @param escolhida          operação que vai entrar na cabine
 * @param primeiraDaFila     a que a regra de prioridade colocou em primeiro
 * @param alternativa        a operação sem setup que foi comparada (null se não houve comparação)
 * @param trocaVantajosa     true se o sistema passou a alternativa na frente
 * @param custoPrioridade    custo do cenário "seguir a prioridade"
 * @param custoAlternativa   custo do cenário "aproveitar a tinta da cabine"
 * @param explicacao         frase para o painel e para o log
 */
public record DecisaoDespacho(Tarefa escolhida, Tarefa primeiraDaFila, Tarefa alternativa,
                              boolean trocaVantajosa, double custoPrioridade, double custoAlternativa,
                              String explicacao) {

    public static DecisaoDespacho direta(Tarefa t) {
        return new DecisaoDespacho(t, t, null, false, 0, 0, null);
    }

    public boolean houveComparacao() {
        return alternativa != null;
    }
}
