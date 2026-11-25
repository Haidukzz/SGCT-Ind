package br.sgct.core.regras;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.Tarefa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Propriedades do índice ATCS (Lee, Bhaskaran e Pinedo, 1997). */
class RegraAtcsTest {

    private final RegraAtcs atcs = new RegraAtcs();

    @Test
    void semFolgaESemTrocaOIndiceEhPesoSobreTempo() {
        // folga = d − p − t = 0 e setup = 0  →  as duas exponenciais valem 1
        Tarefa t = Tarefa.simples("OP-1", "G", Camada.ACABAMENTO, "5001", 50, 0, 50);
        assertEquals(1.0 / 50.0, atcs.indice(t, 0, 0), 1e-9);     // peso 1: ainda não está atrasada
    }

    @Test
    void menosFolgaGanhaPrioridade() {
        Tarefa apertada = Tarefa.simples("OP-1", "G", Camada.ACABAMENTO, "5001", 50, 0, 100);
        Tarefa folgada = Tarefa.simples("OP-2", "G", Camada.ACABAMENTO, "5001", 50, 0, 600);
        assertTrue(atcs.indice(apertada, 0, 0) > atcs.indice(folgada, 0, 0));
    }

    @Test
    void trocaDeTintaReduzOIndice() {
        Tarefa t = Tarefa.simples("OP-1", "G", Camada.ACABAMENTO, "7003", 50, 0, 300);
        assertTrue(atcs.indice(t, 0, 20) < atcs.indice(t, 0, 0));
    }

    @Test
    void prioridadeMenorSignificaPrimeiroENaoEhSeparavel() {
        Tarefa apertada = Tarefa.simples("OP-1", "G", Camada.ACABAMENTO, "5001", 50, 0, 100);
        Tarefa folgada = Tarefa.simples("OP-2", "G", Camada.ACABAMENTO, "5001", 50, 0, 600);
        assertTrue(atcs.prioridade(apertada, 0, 0.5, 0) < atcs.prioridade(folgada, 0, 0.5, 0));
        assertFalse(atcs.separavel(), "o efeito da troca no ATCS é multiplicativo, não aditivo");
    }
}
