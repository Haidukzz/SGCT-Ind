package br.sgct.core.otimizacao;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.Tarefa;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Confere o branch and bound contra a força bruta (todas as permutações) em instâncias pequenas.
 * Se a poda estivesse errada, em algum sorteio o B&B devolveria um custo maior que o da força bruta.
 */
class OtimoExatoTest {

    private static final String[] TINTAS = {"5001", "7003", "9005"};
    private final FuncaoObjetivo objetivo = new FuncaoObjetivo(new MatrizSetup(20, 45), 2.0);

    @Test
    void branchAndBoundIgualAForcaBruta() {
        Random rnd = new Random(7);
        for (int instancia = 0; instancia < 50; instancia++) {
            List<Tarefa> ops = new ArrayList<>();
            int n = 4 + rnd.nextInt(3);                                   // 4 a 6 operações
            for (int i = 0; i < n; i++) {
                long p = 30 + rnd.nextInt(50);
                long r = rnd.nextInt(60);
                long d = r + p + rnd.nextInt(300) - 100;                 // algumas já nascem atrasadas
                ops.add(Tarefa.simples("OP-" + i, "G", Camada.ACABAMENTO, TINTAS[rnd.nextInt(3)], p, r, d));
            }
            double forcaBruta = melhorPorForcaBruta(ops, new ArrayList<>(), new boolean[n]);
            OtimoExato.Solucao bb = new OtimoExato(objetivo).resolver(ops, "5001", Camada.ACABAMENTO, 0, List.of());

            assertEquals(forcaBruta, bb.custo(), 1e-9, "instância " + instancia);
            assertEquals(forcaBruta, objetivo.avaliar(bb.sequencia(), "5001", Camada.ACABAMENTO, 0), 1e-9);
        }
    }

    @Test
    void podaVisitaMenosNosQueAArvoreCompleta() {
        List<Tarefa> ops = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            ops.add(Tarefa.simples("OP-" + i, "G", Camada.ACABAMENTO, TINTAS[i % 3], 40 + 5 * i, 0, 200 + 40 * i));
        }
        long arvoreCompleta = 13_700;                                     // Σ 7!/k! para k = 0..7 ≈ 13 700 nós
        OtimoExato.Solucao s = new OtimoExato(objetivo).resolver(ops, "5001", Camada.ACABAMENTO, 0, List.of());
        assertTrue(s.nos() < arvoreCompleta, "nós visitados: " + s.nos());
    }

    private double melhorPorForcaBruta(List<Tarefa> ops, List<Tarefa> parcial, boolean[] usada) {
        if (parcial.size() == ops.size()) return objetivo.avaliar(parcial, "5001", Camada.ACABAMENTO, 0);
        double melhor = Double.POSITIVE_INFINITY;
        for (int i = 0; i < ops.size(); i++) {
            if (usada[i]) continue;
            usada[i] = true;
            parcial.add(ops.get(i));
            melhor = Math.min(melhor, melhorPorForcaBruta(ops, parcial, usada));
            parcial.remove(parcial.size() - 1);
            usada[i] = false;
        }
        return melhor;
    }
}
