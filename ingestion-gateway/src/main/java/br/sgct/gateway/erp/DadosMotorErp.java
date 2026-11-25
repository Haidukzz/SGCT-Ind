package br.sgct.gateway.erp;

import java.time.Instant;
import java.util.List;

/**
 * O motor já "traduzido" para a pintura (resultado do {@link br.sgct.gateway.servico.InterpretadorOrdem}):
 * só as camadas que faltam pintar, com tinta e tempo padrão, e o prazo.
 *
 * @param op           número da ordem (lido na etiqueta)
 * @param produto      descrição do motor
 * @param dataEntrega  prazo: fim da ordem (fim do último turno do dia)
 * @param roteiro      camadas de pintura que faltam, em ordem (ex.: INTERMEDIARIO → ACABAMENTO)
 */
public record DadosMotorErp(String op, String produto, Instant dataEntrega, List<Camada> roteiro) {

    /** @param camada ZINCO, INTERMEDIARIO ou ACABAMENTO */
    public record Camada(String camada, String tinta, long tempoPadraoMin) {
    }
}
