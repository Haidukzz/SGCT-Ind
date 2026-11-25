package br.sgct.gateway.servico;

/** OP lida no QR não existe no ERP. */
public class MotorNaoEncontradoException extends RuntimeException {
    public MotorNaoEncontradoException(String op) {
        super("OP " + op + " não encontrada no ERP");
    }
}
