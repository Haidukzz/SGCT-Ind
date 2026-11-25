package br.sgct.core.modelo;

import java.util.Objects;

/**
 * Uma operação de pintura: UMA camada de UM motor. É o que entra na fila de uma cabine.
 *
 * <p>Todos os tempos são em <b>minutos</b> contados a partir do "minuto zero"
 * (meia-noite do primeiro dia). Trabalhar com números inteiros deixa as fórmulas
 * simples e fáceis de testar.
 *
 * @param id           "OP/CAMADA" (ex.: "OP-1234/ACABAMENTO")
 * @param op           OP do motor
 * @param produto      código do motor
 * @param grupo        grupo de cabines que faz esta camada (FUNDO ou ACABAMENTO)
 * @param camada       camada a aplicar
 * @param tinta        código da tinta (ex.: "5001")
 * @param tempoPadrao  p<sub>j</sub>: tempo padrão de pintura (min, sem setup)
 * @param liberacao    r<sub>j</sub>: minuto em que a camada pode começar (chegada ou fim da cura anterior)
 * @param entrega      d<sub>j</sub>: prazo DESTA etapa (prazo do motor menos as etapas seguintes)
 * @param entregaOp    prazo final do motor (data de entrega do pedido)
 * @param indiceEtapa  posição da etapa no roteiro (0 = primeira)
 * @param urgente      o gestor mandou "furar a fila" (passa na frente de qualquer regra)
 */
public record Tarefa(String id, String op, String produto, String grupo, Camada camada, String tinta,
                     long tempoPadrao, long liberacao, long entrega, long entregaOp, int indiceEtapa,
                     boolean urgente) {

    public static final long MINUTOS_DIA = 1440;

    public Tarefa {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(grupo, "grupo");
        Objects.requireNonNull(camada, "camada");
        Objects.requireNonNull(tinta, "tinta");
        if (tempoPadrao <= 0) {
            throw new IllegalArgumentException("tempoPadrao deve ser positivo: " + id);
        }
    }

    /** Operação normal (sem urgência do gestor). */
    public Tarefa(String id, String op, String produto, String grupo, Camada camada, String tinta,
                  long tempoPadrao, long liberacao, long entrega, long entregaOp, int indiceEtapa) {
        this(id, op, produto, grupo, camada, tinta, tempoPadrao, liberacao, entrega, entregaOp, indiceEtapa, false);
    }

    /** Cópia com a marca de urgência ligada ou desligada (records são imutáveis). */
    public Tarefa comUrgencia(boolean marcada) {
        return marcada == urgente ? this : new Tarefa(id, op, produto, grupo, camada, tinta, tempoPadrao,
                liberacao, entrega, entregaOp, indiceEtapa, marcada);
    }

    /** Atalho para testes: operação de uma camada só, prazo da etapa = prazo do motor. */
    public static Tarefa simples(String id, String grupo, Camada camada, String tinta,
                                 long tempoPadrao, long liberacao, long entrega) {
        return new Tarefa(id, id, "MOT", grupo, camada, tinta, tempoPadrao, liberacao, entrega, entrega, 0);
    }

    /** Folga no instante {@code agora}: quanto tempo "sobra" se ela começar agora. */
    public long folga(long agora) {
        return entrega - agora - tempoPadrao;
    }

    /** Mesmo começando agora, a etapa terminaria depois do prazo? */
    public boolean emRisco(long agora) {
        return folga(agora) < 0;
    }

    /**
     * Dias de atraso da ETAPA em relação ao seu prazo (positivo = atrasada; negativo = dias de folga).
     * É o "nível de atraso" que manda na prioridade.
     */
    public double diasAtraso(long agora) {
        return (double) (agora - entrega) / MINUTOS_DIA;
    }

    /** Dias de atraso do MOTOR em relação à data de entrega do pedido (o que o gestor enxerga). */
    public double diasAtrasoMotor(long agora) {
        return (double) (agora - entregaOp) / MINUTOS_DIA;
    }
}
