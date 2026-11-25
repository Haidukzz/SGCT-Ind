package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.regras.TipoRegra;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** O gestor manda "furar a fila": o motor marcado passa na frente de qualquer regra. */
class UrgenciaGestorTest {

    private PostoTrabalho cabine() {
        PostoTrabalho c = new PostoTrabalho("CABINE-01", "ACABAMENTO", new MatrizSetup(20, 45),
                Set.of(Camada.ACABAMENTO), Set.of());
        c.definirConfiguracao("5001", Camada.ACABAMENTO);
        return c;
    }

    // 3 dias de atraso, mesma tinta da cabine: em qualquer regra seria o primeiro
    private final Tarefa atrasada = Tarefa.simples("OP-ATRASADA", "ACABAMENTO", Camada.ACABAMENTO, "5001", 40, 0, -3 * 1440);
    // folgada e com troca de tinta: em qualquer regra seria o último
    private final Tarefa pedidoDoGestor = Tarefa.simples("OP-GESTOR", "ACABAMENTO", Camada.ACABAMENTO, "7003", 40, 0, 5000);

    @Test
    void urgentePassaNaFrenteEmTodasAsRegras() {
        for (TipoRegra tipo : TipoRegra.values()) {
            PostoTrabalho c = cabine();
            c.adicionar(atrasada);
            c.adicionar(pedidoDoGestor.comUrgencia(true));
            DecisaoDespacho d = new Sequenciador(tipo.criar(), new AnaliseTroca()).decidirProxima(c, 0, 0.5);
            assertEquals("OP-GESTOR", d.escolhida().op(), tipo.name());
        }
    }

    @Test
    void semMarcaAOrdemNormalVolta() {
        PostoTrabalho c = cabine();
        c.adicionar(atrasada);
        c.adicionar(pedidoDoGestor);
        DecisaoDespacho d = new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca()).decidirProxima(c, 0, 0.5);
        assertEquals("OP-ATRASADA", d.escolhida().op());
    }

    @Test
    void analiseDeTrocaNaoAdiantaOutroNaFrenteDoUrgente() {
        PostoTrabalho c = cabine();
        c.adicionar(pedidoDoGestor.comUrgencia(true));                         // precisa trocar para 7003
        c.adicionar(Tarefa.simples("OP-DO-DIA", "ACABAMENTO", Camada.ACABAMENTO, "5001", 10, 0, 600)); // mesma tinta, rápido
        DecisaoDespacho d = new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca()).decidirProxima(c, 0, 0.5);
        assertEquals("OP-GESTOR", d.escolhida().op());
        assertFalse(d.trocaVantajosa());
    }
}
