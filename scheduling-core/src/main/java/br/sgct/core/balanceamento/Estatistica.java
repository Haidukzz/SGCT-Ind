package br.sgct.core.balanceamento;

import java.util.List;

/** Funções estatísticas simples usadas pelo gatilho de transbordo. */
public final class Estatistica {

    private Estatistica() {
    }

    /** Média aritmética μ. Lista vazia → 0. */
    public static double media(List<Long> valores) {
        if (valores.isEmpty()) {
            return 0.0;
        }
        double soma = 0;
        for (long v : valores) {
            soma += v;
        }
        return soma / valores.size();
    }

    /** Desvio padrão populacional σ = sqrt( Σ (x − μ)² / n ). Lista vazia → 0. */
    public static double desvioPadrao(List<Long> valores) {
        if (valores.isEmpty()) {
            return 0.0;
        }
        double mu = media(valores);
        double somaQuadrados = 0;
        for (long v : valores) {
            somaQuadrados += (v - mu) * (v - mu);
        }
        return Math.sqrt(somaQuadrados / valores.size());
    }
}
