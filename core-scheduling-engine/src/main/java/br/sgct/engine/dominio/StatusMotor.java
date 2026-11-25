package br.sgct.engine.dominio;

/** Onde o motor está dentro do setor de pintura. */
public enum StatusMotor {
    /** Na fila de uma cabine. */
    NA_FILA,
    /** Sendo pintado. */
    PINTANDO,
    /** Esperando a cura para ir para a próxima camada. */
    EM_CURA,
    /** Todas as camadas concluídas. */
    CONCLUIDO
}
