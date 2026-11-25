package br.sgct.engine.config;

/**
 * Como o relógio da fábrica anda.
 *
 * <ul>
 *   <li>{@link #REAL}: segue o horário de Brasília (America/Sao_Paulo) minuto a minuto. É o modo de uso no chão de fábrica.</li>
 *   <li>{@link #ACELERADO}: cada ciclo avança {@code minutos-por-tick} minutos. Só para demonstração,
 *       para ver motores começando e terminando em poucos minutos.</li>
 * </ul>
 */
public enum ModoRelogio {
    REAL,
    ACELERADO
}
