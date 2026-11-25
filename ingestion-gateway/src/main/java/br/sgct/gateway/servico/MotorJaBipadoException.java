package br.sgct.gateway.servico;

/** O mesmo motor foi bipado de novo (leitura duplicada). */
public class MotorJaBipadoException extends RuntimeException {
    public MotorJaBipadoException(String op) {
        super("Motor " + op + " já foi bipado");
    }
}
