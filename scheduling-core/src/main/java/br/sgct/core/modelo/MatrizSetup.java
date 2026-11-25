package br.sgct.core.modelo;

/**
 * Tempo de preparação (setup) de uma cabine ao trocar de operação.
 *
 * <pre>
 *   mesma camada e mesma tinta   → 0
 *   mesma camada, outra tinta    → setupTinta   (ex.: acabamento 5001 → acabamento 7003: limpeza de pistola)
 *   outra camada                 → setupCamada  (ex.: acabamento → zinco: limpeza completa, outro sistema de tinta)
 *   cabine ainda sem configuração → 0
 * </pre>
 *
 * <p>Como o setup depende da operação ANTERIOR, a ordem da fila muda o tempo total.
 *
 * @param setupTinta  minutos para trocar de tinta na mesma camada
 * @param setupCamada minutos para trocar de camada
 */
public record MatrizSetup(long setupTinta, long setupCamada) {

    public static final MatrizSetup SEM_SETUP = new MatrizSetup(0, 0);

    public MatrizSetup {
        if (setupTinta < 0 || setupCamada < 0) {
            throw new IllegalArgumentException("setup não pode ser negativo");
        }
    }

    public long setup(String tintaAnterior, Camada camadaAnterior, Tarefa proxima) {
        if (tintaAnterior == null || camadaAnterior == null) return 0;
        if (camadaAnterior != proxima.camada()) return setupCamada;
        if (!tintaAnterior.equals(proxima.tinta())) return setupTinta;
        return 0;
    }

    public long setup(Tarefa anterior, Tarefa proxima) {
        return anterior == null ? 0 : setup(anterior.tinta(), anterior.camada(), proxima);
    }
}
