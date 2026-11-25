package br.sgct.gateway.erp;

/**
 * O ERP não respondeu (fora do ar, rede caiu, tempo esgotado). Diferente de "motor não encontrado":
 * aqui não sabemos se o motor existe, então a bipagem fica guardada para tentar de novo.
 */
public class ErpIndisponivelException extends RuntimeException {
    public ErpIndisponivelException(String mensagem) {
        super(mensagem);
    }
}
