package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * Comportamento MANUAL de referência (linha de base da validação): o supervisor
 * segue a ordem de chegada, mas, como qualquer pintor experiente, aproveita a
 * cor que já está na cabine.
 *
 * <pre>
 *   prioridade = r_j + 1 × setup
 * </pre>
 * Uma OP da mesma cor que chegou até "um setup" depois passa na frente.
 * Representa o agrupamento intuitivo, sem olhar prazos nem a carga das outras cabines.
 */
public class RegraManualAgrupada implements RegraDespacho {

    @Override
    public double base(Tarefa tarefa, long agora, double urgenciaGlobal) {
        return tarefa.liberacao();
    }

    @Override
    public double pesoSetup(double urgenciaGlobal) {
        return 1.0;
    }

    @Override
    public String nome() {
        return "MANUAL";
    }
}
