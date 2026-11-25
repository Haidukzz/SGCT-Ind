package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * SPT (Shortest Processing Time): pinta primeiro a OP que ocupa MENOS tempo
 * de cabine, isto é, setup + p<sub>j</sub>. Ao incluir o setup, o SPT tende a
 * continuar na mesma cor sempre que possível.
 *
 * <p>Propriedade clássica (Pinedo, 2016; Baker e Trietsch, 2009): em uma
 * máquina, o SPT minimiza o tempo médio de fluxo e, por consequência, o
 * número médio de OPs no sistema (WIP). Desvantagem: ignora o prazo; OPs
 * longas ou de cor "rara" podem esperar muito e atrasar.
 */
public class RegraSpt implements RegraDespacho {

    @Override
    public double base(Tarefa tarefa, long agora, double urgenciaGlobal) {
        return tarefa.tempoPadrao();
    }

    @Override
    public double pesoSetup(double urgenciaGlobal) {
        return 1.0;
    }

    @Override
    public String nome() {
        return "SPT";
    }
}
