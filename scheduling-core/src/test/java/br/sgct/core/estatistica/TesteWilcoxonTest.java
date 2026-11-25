package br.sgct.core.estatistica;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Valores de referência conferidos com scipy.stats.wilcoxon(..., correction=True, method="approx"). */
class TesteWilcoxonTest {

    @Test
    void conferidoComScipy() {
        double[] a = {12, 15, 11, 18, 14, 16, 13, 17, 12, 15, 14, 19};
        double[] b = {14, 18, 11, 21, 15, 20, 15, 18, 15, 17, 13, 23};
        TesteWilcoxon.Resultado r = TesteWilcoxon.pareado(a, b);
        assertEquals(11, r.n());                 // um par com diferença zero é descartado
        assertEquals(64.0, r.wMais(), 1e-9);
        assertEquals(0.00635, r.p(), 0.0003);
        assertTrue(r.z() > 0);
    }

    @Test
    void semDiferencaNaoEhSignificativo() {
        double[] a = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        double[] b = {2, 1, 4, 3, 6, 5, 8, 7, 10, 9};
        assertTrue(TesteWilcoxon.pareado(a, b).p() > 0.5);
    }

    @Test
    void normalAcumulada() {
        assertEquals(0.975, TesteWilcoxon.normalAcumulada(1.959964), 1e-6);
        assertEquals(0.5, TesteWilcoxon.normalAcumulada(0), 1e-7);
    }
}
