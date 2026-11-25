package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.regras.TipoRegra;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Cabines 3 e 4 preferem o fundo; acabamento só como ajuda. Ajudar custa duas trocas (ida e volta),
 * então o SGCT-Ind só ajuda quando o atraso evitado vale mais que elas. O Manual ajuda sempre.
 */
class AjudaCompensaTest {

    private final MatrizSetup setup = new MatrizSetup(20, 20);

    private PostoTrabalho cabine1() {
        PostoTrabalho c = new PostoTrabalho("CABINE-01", "ACABAMENTO", setup, Set.of(Camada.ACABAMENTO),
                Set.of(Camada.ZINCO, Camada.INTERMEDIARIO));
        c.definirConfiguracao("5001", Camada.ACABAMENTO);
        return c;
    }

    private PostoTrabalho cabine3Livre() {
        PostoTrabalho c = new PostoTrabalho("CABINE-03", "FUNDO", setup, Set.of(Camada.ZINCO, Camada.INTERMEDIARIO),
                Set.of(Camada.ACABAMENTO));
        c.definirConfiguracao("ZN-01", Camada.ZINCO);
        return c;
    }

    private static Tarefa acabamento(String op, String tinta, long entrega) {
        return Tarefa.simples(op, "ACABAMENTO", Camada.ACABAMENTO, tinta, 10, 0, entrega);
    }

    @Test
    void naoAjudaQuandoOMotorNaoVaiAtrasar() {
        PostoTrabalho c1 = cabine1(), c3 = cabine3Livre();
        c1.adicionar(acabamento("OP-1", "5001", 2 * 1440));       // vence em 2 dias, fila curta
        Tarefa t = new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca()).escolherAjuda(c3, List.of(c1, c3), 0, 0.5);
        assertNull(t, "não vale duas trocas para adiantar um motor que já está no prazo");
    }

    @Test
    void ajudaQuandoAFilaDoAcabamentoAtrasaMotoresAtrasados() {
        PostoTrabalho c1 = cabine1(), c3 = cabine3Livre();
        for (int i = 0; i < 8; i++) c1.adicionar(acabamento("OP-" + i, i % 2 == 0 ? "7003" : "9005", -1440));  // atrasados
        Tarefa t = new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca()).escolherAjuda(c3, List.of(c1, c3), 0, 0.5);
        assertEquals("ACABAMENTO", t.camada().name(), "com a fila cheia de atrasados, ajudar compensa");
    }

    @Test
    void manualAjudaSempreQueEstaLivre() {
        PostoTrabalho c1 = cabine1(), c3 = cabine3Livre();
        c1.adicionar(acabamento("OP-1", "5001", 2 * 1440));
        Tarefa t = new Sequenciador(TipoRegra.MANUAL.criar()).escolherAjuda(c3, List.of(c1, c3), 0, 0.5);
        assertEquals("OP-1", t.op());
    }

    @Test
    void pedidoUrgenteDoGestorSempreRecebeAjuda() {
        PostoTrabalho c1 = cabine1(), c3 = cabine3Livre();
        c1.adicionar(acabamento("OP-1", "5001", 2 * 1440).comUrgencia(true));
        Tarefa t = new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca()).escolherAjuda(c3, List.of(c1, c3), 0, 0.5);
        assertEquals("OP-1", t.op());
    }
}
