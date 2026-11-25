package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Tarefa;

/**
 * Uma linha da "matriz de alocação de tempo": em qual cabine a OP vai rodar,
 * em que posição da fila, quanto de setup ela exige e quando deve começar/terminar.
 */
public record Alocacao(Tarefa tarefa, String postoId, int posicao, long setup,
                       long inicioPrevisto, long fimPrevisto, double prioridade) {

    /** Previsão de atraso: termina depois da data de entrega? */
    public boolean atrasoPrevisto() {
        return fimPrevisto > tarefa.entrega();
    }
}
