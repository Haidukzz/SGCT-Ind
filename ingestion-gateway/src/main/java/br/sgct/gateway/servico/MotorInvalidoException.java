package br.sgct.gateway.servico;

/** Dados do motor rejeitados (roteiro, tinta ou prazo inválidos). */
public class MotorInvalidoException extends RuntimeException {
    public MotorInvalidoException(String mensagem) {
        super(mensagem);
    }
}
