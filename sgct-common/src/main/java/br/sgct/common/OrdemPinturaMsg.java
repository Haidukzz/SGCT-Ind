package br.sgct.common;

import java.time.Instant;
import java.util.List;

/**
 * Motor bipado na entrada da pintura, já com os dados consultados no ERP.
 *
 * @param op           número da OP / série (conteúdo do QR code)
 * @param produto      código do motor
 * @param roteiro      camadas a aplicar, em ordem
 * @param dataEntrega  data de entrega do pedido
 * @param bipadoEm     momento da bipagem
 * @param origem       "ERP" ou "ERP-SIMULADO"
 */
public record OrdemPinturaMsg(String op, String produto, List<Etapa> roteiro, Instant dataEntrega,
                              Instant bipadoEm, String origem) {

    /** @param camada ZINCO, INTERMEDIARIO ou ACABAMENTO */
    public record Etapa(String camada, String tinta, long tempoPadraoMin) {
    }
}
