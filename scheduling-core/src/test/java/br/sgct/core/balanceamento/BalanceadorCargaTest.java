package br.sgct.core.balanceamento;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BalanceadorCargaTest {

    private final BalanceadorCarga balanceador = new BalanceadorCarga(new ParametrosBalanceamento(1.0, 30, 20, 150));

    private static PostoTrabalho posto(String id, long... tempos) {
        PostoTrabalho p = new PostoTrabalho(id, "PINTURA");
        int n = 0;
        for (long t : tempos) {
            p.adicionar(Tarefa.simples(id + "-OP" + (++n), "PINTURA", Camada.ACABAMENTO, "5001", t, 0, 10_000));
        }
        return p;
    }

    @Test
    void estatisticaCalculaMediaEDesvio() {
        assertEquals(200.0, Estatistica.media(List.of(100L, 200L, 300L)), 1e-9);
        assertEquals(Math.sqrt(20000.0 / 3), Estatistica.desvioPadrao(List.of(100L, 200L, 300L)), 1e-9);
    }

    @Test
    void gatilhoDisparaQuandoCargaPassaDeMediaMaisKSigma() {
        PostoTrabalho a = posto("A", 100, 100, 100, 100, 100, 100); // 600
        PostoTrabalho b = posto("B", 100, 100);                     // 200
        PostoTrabalho c = posto("C", 100, 150);                     // 250
        List<DiagnosticoPosto> d = balanceador.diagnosticar(List.of(a, b, c), 0);

        // Irmãos de A: 200 e 250 → μ = 225, σ = 25 → L_crit = 250
        assertEquals(225.0, d.get(0).mediaIrmaos(), 1e-9);
        assertEquals(250.0, d.get(0).limiteCritico(), 1e-9);
        assertTrue(d.get(0).sobrecarregado());
        assertFalse(d.get(1).sobrecarregado());
    }

    @Test
    void transbordoMoveOpsAteEquilibrar() {
        PostoTrabalho a = posto("A", 100, 100, 100, 100, 100, 100);
        PostoTrabalho b = posto("B", 100, 100);
        PostoTrabalho c = posto("C", 100, 150);

        List<Transbordo> movimentos = balanceador.balancearGrupo(List.of(a, b, c), 0);

        assertFalse(movimentos.isEmpty());
        assertTrue(movimentos.stream().allMatch(m -> m.postoOrigem().equals("A")));
        // Soma total se conserva (nenhuma OP some ou duplica)
        assertEquals(1050, a.carga(0) + b.carga(0) + c.carga(0));
        // Como as OPs são "blocos" de 100 min, o melhor possível é diferença ≤ 1 OP entre o
        // posto mais e o menos carregado (antes era 600 − 200 = 400).
        long max = Math.max(a.carga(0), Math.max(b.carga(0), c.carga(0)));
        long min = Math.min(a.carga(0), Math.min(b.carga(0), c.carga(0)));
        assertTrue(max - min <= 100, "diferença final: " + (max - min));
    }

    @Test
    void naoMoveQuandoACargaJaEstaEquilibrada() {
        PostoTrabalho a = posto("A", 100, 100);
        PostoTrabalho b = posto("B", 120, 90);
        PostoTrabalho c = posto("C", 200);
        assertTrue(balanceador.balancearGrupo(List.of(a, b, c), 0).isEmpty());
    }

    @Test
    void postoParadoCedeAsProximasOpsENaoRecebeNada() {
        PostoTrabalho a = posto("A", 100, 100, 100);   // 300 + penalidade 150 = 450
        PostoTrabalho b = posto("B", 100);
        PostoTrabalho c = posto("C", 100);
        a.setParado(true);

        List<Transbordo> movimentos = balanceador.balancearGrupo(List.of(a, b, c), 0);

        assertFalse(movimentos.isEmpty());
        assertEquals("A-OP1", movimentos.get(0).tarefaId()); // a próxima da fila sai primeiro
        assertEquals(BalanceadorCarga.MOTIVO_POSTO_PARADO, movimentos.get(0).motivo());
        assertTrue(movimentos.stream().noneMatch(m -> m.postoDestino().equals("A")));
    }

    @Test
    void postoQueVoltaVazioPuxaTrabalho() {
        // Caso em que μ + kσ não dispara (σ grande), mas o posto vazio está abaixo de μ − kσ.
        PostoTrabalho a = posto("A", 500, 500, 500, 500, 500, 500);
        PostoTrabalho b = posto("B", 500, 500, 500, 500, 500, 500);
        PostoTrabalho c = posto("C", 500, 500, 500, 500, 500, 500);
        PostoTrabalho d = posto("D");

        List<Transbordo> movimentos = balanceador.balancearGrupo(List.of(a, b, c, d), 0);

        assertTrue(movimentos.stream().anyMatch(m -> m.postoDestino().equals("D")));
        assertTrue(d.carga(0) >= 1500);
    }

    @Test
    void transbordoNaoMandaParaCabineQueNaoFazACamada() {
        MatrizSetup sem = MatrizSetup.SEM_SETUP;
        Set<Camada> todas = EnumSet.allOf(Camada.class);
        PostoTrabalho a = new PostoTrabalho("A", "G", sem, todas, Set.of());
        PostoTrabalho b = new PostoTrabalho("B", "G", sem, EnumSet.of(Camada.ACABAMENTO), Set.of()); // não faz zinco
        PostoTrabalho c = new PostoTrabalho("C", "G", sem, todas, Set.of());
        for (int i = 1; i <= 6; i++) a.adicionar(Tarefa.simples("ZN" + i, "G", Camada.ZINCO, "ZN-01", 100, 0, 10_000));

        List<Transbordo> movimentos = balanceador.balancearGrupo(List.of(a, b, c), 0);

        assertFalse(movimentos.isEmpty());
        assertTrue(movimentos.stream().noneMatch(m -> m.postoDestino().equals("B")));
        assertTrue(b.fila().isEmpty());
    }

    @Test
    void opEmExecucaoNaoEhMovida() {
        PostoTrabalho a = posto("A", 900);
        a.iniciar(a.fila().get(0), 0);                // única OP já está rodando
        PostoTrabalho b = posto("B");
        PostoTrabalho c = posto("C");
        assertTrue(balanceador.balancearGrupo(List.of(a, b, c), 0).isEmpty());
        assertEquals("A-OP1", a.emExecucao().id());
    }
}
