package br.sgct.core.regras;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.sequenciamento.Sequenciador;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegrasDespachoTest {

    // id, grupo, camada, tinta, p_j, r_j, d_j
    private final Tarefa longaUrgente = Tarefa.simples("OP-1", "G", Camada.ACABAMENTO, "5001", 300, 0, 350);
    private final Tarefa curtaFolgada = Tarefa.simples("OP-2", "G", Camada.ACABAMENTO, "5001", 30, 10, 2000);
    private final Tarefa media = Tarefa.simples("OP-3", "G", Camada.ACABAMENTO, "5001", 120, 20, 900);

    private List<String> ordem(TipoRegra tipo, double urgencia) {
        PostoTrabalho posto = new PostoTrabalho("G-01", "G");
        posto.adicionar(media);
        posto.adicionar(curtaFolgada);
        posto.adicionar(longaUrgente);
        new Sequenciador(tipo.criar()).ordenar(posto, 0, urgencia);
        return posto.fila().stream().map(Tarefa::op).toList();
    }

    @Test
    void fifoRespeitaOrdemDeChegada() {
        assertEquals(List.of("OP-1", "OP-2", "OP-3"), ordem(TipoRegra.FIFO, 0));
    }

    @Test
    void sptColocaAMaisCurtaPrimeiro() {
        assertEquals(List.of("OP-2", "OP-3", "OP-1"), ordem(TipoRegra.SPT, 0));
    }

    @Test
    void eddColocaOPrazoMaisProximoPrimeiro() {
        assertEquals(List.of("OP-1", "OP-3", "OP-2"), ordem(TipoRegra.EDD, 0));
    }

    @Test
    void pjCalculaAFormulaDoRelatorio() {
        IndicePrioridadePj pj = new IndicePrioridadePj(0.5, 0.9, 3.0);
        // U = 0 → α = 0,5 → P = 0,5·(350 − 0) + 0,5·300 + 3·0 = 325
        assertEquals(325.0, pj.prioridade(longaUrgente, 0, 0.0, 0), 1e-9);
        // U = 1 → α = 0,9 → P = 0,9·350 + 0,1·300 = 345
        assertEquals(345.0, pj.prioridade(longaUrgente, 0, 1.0, 0), 1e-9);
        // com 20 min de setup: + 3·20 = 60
        assertEquals(385.0, pj.prioridade(longaUrgente, 0, 0.0, 20), 1e-9);
        assertEquals(0.7, pj.alfa(0.5), 1e-9);
    }

    @Test
    void pjPoeOMaisAtrasadoNaFrente() {
        Tarefa umDia = Tarefa.simples("ATR-1D", "G", Camada.ACABAMENTO, "5001", 40, 0, -1440);
        Tarefa tresDias = Tarefa.simples("ATR-3D", "G", Camada.ACABAMENTO, "5001", 40, 0, -3 * 1440);
        Tarefa doDia = Tarefa.simples("HOJE", "G", Camada.ACABAMENTO, "5001", 10, 0, 300);
        PostoTrabalho posto = new PostoTrabalho("G-01", "G");
        posto.adicionar(doDia);
        posto.adicionar(umDia);
        posto.adicionar(tresDias);
        new Sequenciador(TipoRegra.PJ.criar()).ordenar(posto, 0, 0);
        assertEquals(List.of("ATR-3D", "ATR-1D", "HOJE"), posto.fila().stream().map(Tarefa::op).toList());
        assertEquals(3.0, tresDias.diasAtraso(0), 1e-9);
    }

    @Test
    void urgenciaGlobalEhAFracaoDeOperacoesEmRisco() {
        // No minuto 100: OP-1 termina em 400 > 350 (em risco). As outras não.
        double u = Sequenciador.urgenciaGlobal(List.of(longaUrgente, curtaFolgada, media), 100);
        assertEquals(1.0 / 3.0, u, 1e-9);
        assertTrue(longaUrgente.emRisco(100));
    }
}
