package br.sgct.core.otimizacao;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.Tarefa;

import java.util.List;

/**
 * Função objetivo oficial do problema (docs/FORMALIZACAO.md, seção 4), para UMA cabine:
 *
 * <pre>
 *   Z = Σ w_j · max(0, C_j − d_j)  +  λ · Σ setup
 *   w_j = 1 + dias de atraso da operação no instante inicial t0
 * </pre>
 *
 * Os pesos são fixados em t0 para que todas as sequências sejam comparadas pela mesma régua.
 */
public final class FuncaoObjetivo {

    private final MatrizSetup matriz;
    private final double lambda;

    public FuncaoObjetivo(MatrizSetup matriz, double lambda) {
        this.matriz = matriz;
        this.lambda = lambda;
    }

    public double peso(Tarefa t, long t0) {
        return 1.0 + Math.max(0.0, t.diasAtraso(t0));
    }

    /** Custo de executar a sequência a partir de t0, com a cabine na configuração (tinta, camada). */
    public double avaliar(List<Tarefa> sequencia, String tinta, Camada camada, long t0) {
        double z = 0;
        long relogio = t0;
        for (Tarefa t : sequencia) {
            long s = matriz.setup(tinta, camada, t);
            relogio = Math.max(relogio, t.liberacao()) + s + t.tempoPadrao();
            z += peso(t, t0) * Math.max(0, relogio - t.entrega()) + lambda * s;
            tinta = t.tinta();
            camada = t.camada();
        }
        return z;
    }

    public MatrizSetup matriz() { return matriz; }
    public double lambda() { return lambda; }
}
