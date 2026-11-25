package br.sgct.core.balanceamento;

/**
 * Parâmetros do gatilho de transbordo.
 *
 * @param k               múltiplo do desvio padrão na fórmula L_crit = μ + k·σ
 * @param margemMinima    folga mínima (min) acima da média dos irmãos para considerar sobrecarga;
 *                        evita mover OPs por diferenças pequenas (efeito "pingue-pongue")
 * @param maxMovimentos   limite de transbordos por avaliação (segurança contra laços)
 * @param penalidadeParada duração esperada (min) de uma parada; é somada à carga de um
 *                        posto parado para decidir quantas OPs ele deve ceder
 */
public record ParametrosBalanceamento(double k, long margemMinima, int maxMovimentos,
                                      long penalidadeParada) {

    public static ParametrosBalanceamento padrao() {
        return new ParametrosBalanceamento(1.0, 30, 20, 150);
    }

    public ParametrosBalanceamento {
        if (k < 0) throw new IllegalArgumentException("k deve ser >= 0");
        if (margemMinima < 0) throw new IllegalArgumentException("margemMinima deve ser >= 0");
        if (maxMovimentos < 1) throw new IllegalArgumentException("maxMovimentos deve ser >= 1");
        if (penalidadeParada < 0) throw new IllegalArgumentException("penalidadeParada deve ser >= 0");
    }
}
