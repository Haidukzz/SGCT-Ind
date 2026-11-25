package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * EDD (Earliest Due Date): pinta primeiro a OP com a data de entrega
 * d<sub>j</sub> MAIS PRÓXIMA.
 *
 * <p>Propriedade clássica: em uma máquina, o EDD minimiza o atraso máximo
 * (L<sub>max</sub>). Foca na pontualidade, mas ignora a duração e o setup:
 * pode trocar de cor a toda hora se os prazos estiverem intercalados.
 */
public class RegraEdd implements RegraDespacho {

    @Override
    public double base(Tarefa tarefa, long agora, double urgenciaGlobal) {
        return tarefa.entrega();
    }

    @Override
    public double pesoSetup(double urgenciaGlobal) {
        return 0;
    }

    @Override
    public String nome() {
        return "EDD";
    }
}
