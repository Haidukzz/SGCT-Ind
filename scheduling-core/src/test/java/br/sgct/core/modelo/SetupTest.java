package br.sgct.core.modelo;

import br.sgct.core.regras.TipoRegra;
import br.sgct.core.sequenciamento.Sequenciador;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetupTest {

    private final MatrizSetup matriz = new MatrizSetup(20, 45);

    private static Tarefa acab(String id, String tinta, long p, long entrega) {
        return Tarefa.simples(id, "ACABAMENTO", Camada.ACABAMENTO, tinta, p, 0, entrega);
    }

    private PostoTrabalho cabineAcabamento() {
        return new PostoTrabalho("CABINE-01", "ACABAMENTO", matriz, EnumSet.of(Camada.ACABAMENTO),
                EnumSet.of(Camada.ZINCO, Camada.INTERMEDIARIO));
    }

    @Test
    void matrizDeSetup() {
        Tarefa t5001 = acab("A", "5001", 30, 1000);
        assertEquals(0, matriz.setup(null, null, t5001));                         // cabine limpa
        assertEquals(0, matriz.setup("5001", Camada.ACABAMENTO, t5001));           // mesma tinta
        assertEquals(20, matriz.setup("7003", Camada.ACABAMENTO, t5001));          // troca de tinta
        assertEquals(45, matriz.setup("INT-CINZA", Camada.INTERMEDIARIO, t5001));  // troca de camada
    }

    @Test
    void cargaSomaOsSetupsNaOrdemDaFila() {
        PostoTrabalho cabine = cabineAcabamento();
        cabine.definirConfiguracao("5001", Camada.ACABAMENTO);
        cabine.adicionar(acab("1", "5001", 30, 1000));   // 0 + 30
        cabine.adicionar(acab("2", "7003", 30, 1000));   // 20 + 30
        cabine.adicionar(acab("3", "7003", 30, 1000));   // 0 + 30
        assertEquals(110, cabine.carga(0));
        assertEquals(20, cabine.setupPrevistoNaFila());
    }

    @Test
    void execucaoIncluiSetupETrocaAConfiguracao() {
        PostoTrabalho cabine = cabineAcabamento();
        cabine.definirConfiguracao("5001", Camada.ACABAMENTO);
        Tarefa t = acab("1", "7003", 40, 1000);
        cabine.adicionar(t);
        assertEquals(20, cabine.iniciar(t, 100));
        assertEquals(160, cabine.fimExecucao());              // 100 + 20 + 40
        assertEquals("7003", cabine.tintaAtual());
        assertTrue(cabine.emSetup(110));
        assertFalse(cabine.emSetup(125));
    }

    @Test
    void pjAgrupaAMesmaTintaQuandoOsPrazosSaoParecidos() {
        PostoTrabalho cabine = cabineAcabamento();
        cabine.definirConfiguracao("5001", Camada.ACABAMENTO);
        cabine.adicionar(acab("C1", "7003", 30, 500));
        cabine.adicionar(acab("A1", "5001", 30, 520));
        cabine.adicionar(acab("C2", "7003", 30, 510));
        cabine.adicionar(acab("A2", "5001", 30, 530));
        new Sequenciador(TipoRegra.PJ.criar()).ordenar(cabine, 0, 0);
        assertEquals(List.of("A1", "A2", "C1", "C2"), cabine.fila().stream().map(Tarefa::op).toList());
        assertEquals(20, cabine.setupPrevistoNaFila());
    }

    @Test
    void cabineDeAcabamentoSoAjudaNoFundo() {
        PostoTrabalho cabine = cabineAcabamento();
        Tarefa zinco = Tarefa.simples("Z", "FUNDO", Camada.ZINCO, "ZN-01", 30, 0, 100);
        assertFalse(cabine.aceita(zinco));
        assertTrue(cabine.podeAjudar(zinco));
        assertTrue(cabine.ociosa());
    }

    @Test
    void prazoDaEtapaDescontaAsCamadasSeguintes() {
        OrdemPintura motor = new OrdemPintura("OP-9", "MOT", 0, 1000, List.of(
                new Etapa(Camada.ZINCO, "ZN-01", 40),
                new Etapa(Camada.INTERMEDIARIO, "INT-CINZA", 50),
                new Etapa(Camada.ACABAMENTO, "5001", 60)));
        // cura 30: acabamento → 1000; intermediário → 1000 − (30 + 60); zinco → 910 − (30 + 50)
        assertEquals(1000, motor.prazoEtapa(2, 30));
        assertEquals(910, motor.prazoEtapa(1, 30));
        assertEquals(830, motor.prazoEtapa(0, 30));
        assertEquals("OP-9/ZINCO", motor.tarefa(0, "FUNDO", 0, 30).id());
    }

    @Test
    void roteiroPrecisaEstarNaOrdemDasCamadas() {
        assertThrows(IllegalArgumentException.class, () -> new OrdemPintura("X", "M", 0, 100, List.of(
                new Etapa(Camada.ACABAMENTO, "5001", 30), new Etapa(Camada.ZINCO, "ZN-01", 30))));
        Set<Camada> s = EnumSet.of(Camada.ACABAMENTO);
        assertTrue(s.contains(Camada.ACABAMENTO));
    }
}
