package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.regras.TipoRegra;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * O exemplo do chão de fábrica: a cabine 1 está no acabamento 5001; chegam juntos um motor
 * ATRASADO em 7003 e um motor DO DIA em 5001. O que compensa pintar primeiro?
 */
class AnaliseTrocaTest {

    private final Sequenciador sequenciador = new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca());

    private PostoTrabalho cabine1Em5001() {
        PostoTrabalho c = new PostoTrabalho("CABINE-01", "ACABAMENTO", new MatrizSetup(20, 45),
                EnumSet.of(Camada.ACABAMENTO), Set.of());
        c.definirConfiguracao("5001", Camada.ACABAMENTO);
        return c;
    }

    private static Tarefa acab(String id, String tinta, long p, long entrega) {
        return Tarefa.simples(id, "ACABAMENTO", Camada.ACABAMENTO, tinta, p, 0, entrega);
    }

    @Test
    void motorDoDiaRapidoNaMesmaTintaPassaNaFrente() {
        PostoTrabalho cabine = cabine1Em5001();
        cabine.adicionar(acab("ATRASADO", "7003", 40, -1440));   // 1 dia atrasado
        cabine.adicionar(acab("DO-DIA", "5001", 10, 600));       // vence daqui a 10 h, rápido

        DecisaoDespacho d = sequenciador.decidirProxima(cabine, 0, 0);

        assertEquals("ATRASADO", d.primeiraDaFila().op());      // a prioridade dizia: o atrasado
        assertTrue(d.trocaVantajosa());                         // mas compensa aproveitar o 5001
        assertEquals("DO-DIA", d.escolhida().op());
        assertTrue(d.custoAlternativa() < d.custoPrioridade());
    }

    @Test
    void motorDoDiaDemoradoNaoCompensa() {
        PostoTrabalho cabine = cabine1Em5001();
        cabine.adicionar(acab("ATRASADO", "7003", 40, -1440));
        cabine.adicionar(acab("DO-DIA", "5001", 60, 600));       // 60 min: o atrasado esperaria demais

        DecisaoDespacho d = sequenciador.decidirProxima(cabine, 0, 0);

        assertTrue(d.houveComparacao());
        assertFalse(d.trocaVantajosa());
        assertEquals("ATRASADO", d.escolhida().op());
    }

    @Test
    void quantoMaisAtrasadoMaisPesa() {
        // Mesmo motor do dia rápido (10 min), mas o outro está 5 dias atrasado: peso 6×.
        PostoTrabalho cabine = cabine1Em5001();
        cabine.adicionar(acab("MUITO-ATRASADO", "7003", 40, -5 * 1440));
        cabine.adicionar(acab("DO-DIA", "5001", 10, 600));

        DecisaoDespacho d = sequenciador.decidirProxima(cabine, 0, 0);

        assertEquals("MUITO-ATRASADO", d.escolhida().op());
    }

    @Test
    void semTrocaNaFrenteNaoHaComparacao() {
        PostoTrabalho cabine = cabine1Em5001();
        cabine.adicionar(acab("ATRASADO-5001", "5001", 40, -1440));
        cabine.adicionar(acab("OUTRO", "7003", 10, 600));
        DecisaoDespacho d = sequenciador.decidirProxima(cabine, 0, 0);
        assertFalse(d.houveComparacao());
        assertEquals("ATRASADO-5001", d.escolhida().op());
    }
}
