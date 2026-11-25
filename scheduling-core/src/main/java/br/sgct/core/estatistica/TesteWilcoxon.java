package br.sgct.core.estatistica;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Teste de postos com sinal de Wilcoxon para amostras PAREADAS (não paramétrico).
 *
 * <p>Por que este teste: cada replicação roda o Manual e o SGCT-Ind com os MESMOS motores,
 * então as medidas vêm em pares. Não supomos que as diferenças sigam uma distribuição normal
 * (com 30 replicações isso não é garantido), por isso usamos postos em vez de médias.
 *
 * <p>Procedimento: d_i = b_i − a_i; descarta d_i = 0; ordena |d_i| e atribui postos (empates
 * recebem o posto médio); W+ = soma dos postos das diferenças positivas. Para n ≥ 10 usa-se a
 * aproximação normal com correção de empates e de continuidade:
 * <pre>
 *   z = (W+ − n(n+1)/4 ∓ 0,5) / sqrt( n(n+1)(2n+1)/24 − Σ(t³ − t)/48 )
 * </pre>
 * Tamanho de efeito: r = |z| / sqrt(n)  (0,1 pequeno · 0,3 médio · 0,5 grande).
 */
public final class TesteWilcoxon {

    /**
     * @param n        pares usados (diferença ≠ 0)
     * @param wMais    soma dos postos positivos
     * @param z        estatística padronizada
     * @param p        valor-p bilateral
     * @param efeitoR  tamanho de efeito r
     */
    public record Resultado(int n, double wMais, double z, double p, double efeitoR) {
        public boolean significativo(double alfa) {
            return p < alfa;
        }
    }

    private TesteWilcoxon() {
    }

    /** Compara b com a (pareados): z &gt; 0 quando b tende a ser maior que a. */
    public static Resultado pareado(double[] a, double[] b) {
        if (a.length != b.length) throw new IllegalArgumentException("amostras de tamanhos diferentes");
        List<double[]> difs = new ArrayList<>();          // {|d|, sinal}
        for (int i = 0; i < a.length; i++) {
            double d = b[i] - a[i];
            if (Math.abs(d) > 1e-12) difs.add(new double[]{Math.abs(d), Math.signum(d)});
        }
        int n = difs.size();
        if (n == 0) return new Resultado(0, 0, 0, 1.0, 0);
        difs.sort(Comparator.comparingDouble(x -> x[0]));

        double wMais = 0;
        double correcaoEmpates = 0;
        int i = 0;
        while (i < n) {
            int j = i;
            while (j + 1 < n && Math.abs(difs.get(j + 1)[0] - difs.get(i)[0]) < 1e-12) j++;
            double postoMedio = (i + 1 + j + 1) / 2.0;     // postos começam em 1
            int t = j - i + 1;
            correcaoEmpates += (double) t * t * t - t;
            for (int k = i; k <= j; k++) if (difs.get(k)[1] > 0) wMais += postoMedio;
            i = j + 1;
        }
        double media = n * (n + 1) / 4.0;
        double variancia = n * (n + 1) * (2.0 * n + 1) / 24.0 - correcaoEmpates / 48.0;
        double desvio = Math.sqrt(variancia);
        double numerador = wMais - media;
        if (numerador > 0) numerador -= 0.5; else if (numerador < 0) numerador += 0.5;   // continuidade
        double z = desvio > 0 ? numerador / desvio : 0;
        double p = Math.min(1.0, 2 * (1 - normalAcumulada(Math.abs(z))));
        return new Resultado(n, wMais, z, p, Math.abs(z) / Math.sqrt(n));
    }

    /** Φ(x) pela aproximação de Abramowitz e Stegun 7.1.26 (erro &lt; 1,5·10⁻⁷). */
    static double normalAcumulada(double x) {
        double t = 1.0 / (1.0 + 0.3275911 * Math.abs(x) / Math.sqrt(2));
        double erf = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t
                + 0.254829592) * t * Math.exp(-x * x / 2);
        return x >= 0 ? 0.5 * (1 + erf) : 0.5 * (1 - erf);
    }
}
