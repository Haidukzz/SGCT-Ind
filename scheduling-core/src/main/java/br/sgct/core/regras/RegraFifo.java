package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * FIFO (First In, First Out): a OP que chegou primeiro é pintada primeiro,
 * sem olhar a cor.
 */
public class RegraFifo implements RegraDespacho {

    @Override
    public double base(Tarefa tarefa, long agora, double urgenciaGlobal) {
        return tarefa.liberacao();
    }

    @Override
    public double pesoSetup(double urgenciaGlobal) {
        return 0;
    }

    @Override
    public String nome() {
        return "FIFO";
    }
}
