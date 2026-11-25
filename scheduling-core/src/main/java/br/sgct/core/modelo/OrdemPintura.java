package br.sgct.core.modelo;

import java.util.List;
import java.util.Objects;

/**
 * Um motor (OP) que chegou ao setor de pintura, com o seu roteiro de camadas.
 *
 * @param op       número da OP / série (o que vem no QR code)
 * @param produto  código do motor
 * @param chegada  minuto em que o motor foi bipado na entrada da pintura
 * @param entrega  minuto da data de entrega do pedido
 * @param roteiro  camadas a aplicar, em ordem
 */
public record OrdemPintura(String op, String produto, long chegada, long entrega, List<Etapa> roteiro) {

    public OrdemPintura {
        Objects.requireNonNull(op, "op");
        roteiro = List.copyOf(roteiro);
        if (roteiro.isEmpty()) throw new IllegalArgumentException("roteiro vazio: " + op);
        for (int i = 1; i < roteiro.size(); i++) {
            if (roteiro.get(i).camada().ordinal() <= roteiro.get(i - 1).camada().ordinal()) {
                throw new IllegalArgumentException("camadas fora de ordem no roteiro de " + op);
            }
        }
    }

    /**
     * Prazo de uma etapa: o prazo do motor menos o tempo das etapas que ainda faltam depois dela
     * (pintura + cura de cada uma). Ex.: se o acabamento leva 50 min e a cura 30 min, o
     * intermediário precisa terminar 80 min antes da entrega.
     */
    public long prazoEtapa(int indice, long curaMin) {
        long depois = 0;
        for (int k = indice + 1; k < roteiro.size(); k++) {
            depois += curaMin + roteiro.get(k).tempoPadrao();
        }
        return entrega - depois;
    }

    /** Cria a tarefa (operação de pintura) da etapa {@code indice}. */
    public Tarefa tarefa(int indice, String grupo, long liberacao, long curaMin) {
        Etapa e = roteiro.get(indice);
        return new Tarefa(op + "/" + e.camada().name(), op, produto, grupo, e.camada(), e.tinta(),
                e.tempoPadrao(), liberacao, prazoEtapa(indice, curaMin), entrega, indice);
    }

    public String descricaoRoteiro() {
        StringBuilder sb = new StringBuilder();
        for (Etapa e : roteiro) {
            if (sb.length() > 0) sb.append(" → ");
            sb.append(e.camada().descricao()).append(' ').append(e.tinta());
        }
        return sb.toString();
    }
}
