package br.sgct.gateway.servico;

import br.sgct.common.OrdemPinturaMsg;

/**
 * Resposta da bipagem para a tela do operador.
 *
 * @param op        OP lida no QR code (já normalizada)
 * @param situacao  ENVIADO = já está na fila da pintura; PENDENTE_ERP = ERP fora do ar, guardado para reenvio
 * @param ordem     dados do motor (só quando ENVIADO)
 */
public record ResultadoBipagem(String op, Situacao situacao, OrdemPinturaMsg ordem) {

    public enum Situacao { ENVIADO, PENDENTE_ERP }

    static ResultadoBipagem enviado(OrdemPinturaMsg ordem) {
        return new ResultadoBipagem(ordem.op(), Situacao.ENVIADO, ordem);
    }

    static ResultadoBipagem pendente(String op) {
        return new ResultadoBipagem(op, Situacao.PENDENTE_ERP, null);
    }
}
