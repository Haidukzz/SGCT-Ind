package br.sgct.core.balanceamento;

/**
 * Decisão de transbordo: mover uma OP ainda não iniciada de um posto
 * sobrecarregado (origem) para um posto irmão com menor ocupação (destino).
 */
public record Transbordo(String tarefaId, String postoOrigem, String postoDestino,
                         long cargaOrigemAntes, long cargaDestinoAntes,
                         double limiteCritico, String motivo) {
}
