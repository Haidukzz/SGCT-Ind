package br.sgct.core.regras;

/**
 * Regras de despacho disponíveis (configuráveis em tempo de execução pelo painel).
 * Funciona como uma pequena <b>Factory</b>: a partir do nome, cria a regra.
 */
public enum TipoRegra {
    FIFO, MANUAL, SPT, EDD, PJ, ATCS;

    public RegraDespacho criar() {
        return switch (this) {
            case FIFO -> new RegraFifo();
            case MANUAL -> new RegraManualAgrupada();
            case SPT -> new RegraSpt();
            case EDD -> new RegraEdd();
            case PJ -> new IndicePrioridadePj();
            case ATCS -> new RegraAtcs();
        };
    }
}
