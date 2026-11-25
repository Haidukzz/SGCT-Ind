package br.sgct.common;

import java.time.Instant;

/**
 * Acontecimento do setor de pintura, exibido no painel.
 *
 * @param tipo  MOTOR_BIPADO, ETAPA_INICIADA, ETAPA_CONCLUIDA, MOTOR_CONCLUIDO, POSTO_PARADO,
 *              POSTO_LIBERADO, TRANSBORDO_APLICADO, TROCA_VANTAJOSA, TROCA_ANALISADA, AJUDA,
 *              REGRA_ALTERADA
 */
public record EventoFabricaMsg(String tipo, String postoId, String op, String descricao,
                               Instant instanteFabrica) {
}
