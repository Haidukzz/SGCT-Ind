package br.sgct.core.otimizacao;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.Tarefa;

import java.util.ArrayList;
import java.util.List;

/**
 * Solução ÓTIMA para uma cabine, por enumeração com poda (branch and bound).
 *
 * <p>Testa as ordens possíveis das operações, mas abandona um ramo assim que o custo parcial
 * já é maior ou igual ao da melhor sequência encontrada (o custo só cresce ao acrescentar
 * operações, então a poda é segura). Serve para medir a distância ("gap") das heurísticas
 * até o ótimo em instâncias pequenas; não é usada na fábrica, porque o tempo cresce como n!.
 */
public final class OtimoExato {

    public static final int MAXIMO_OPERACOES = 10;

    /** Resultado: melhor sequência, seu custo e quantos nós da árvore foram visitados. */
    public record Solucao(List<Tarefa> sequencia, double custo, long nos) {
    }

    private final FuncaoObjetivo objetivo;

    public OtimoExato(FuncaoObjetivo objetivo) {
        this.objetivo = objetivo;
    }

    /**
     * @param inicial sequência heurística usada como limite inicial (acelera a poda); pode ser vazia
     */
    public Solucao resolver(List<Tarefa> operacoes, String tinta, Camada camada, long t0, List<Tarefa> inicial) {
        if (operacoes.size() > MAXIMO_OPERACOES) {
            throw new IllegalArgumentException("Enumeração exata só até " + MAXIMO_OPERACOES + " operações");
        }
        Busca b = new Busca(operacoes, t0);
        if (inicial != null && inicial.size() == operacoes.size()) {
            b.melhorCusto = objetivo.avaliar(inicial, tinta, camada, t0);
            b.melhor = new ArrayList<>(inicial);
        }
        b.explorar(new ArrayList<>(), new boolean[operacoes.size()], tinta, camada, t0, 0.0);
        return new Solucao(b.melhor, b.melhorCusto, b.nos);
    }

    private final class Busca {
        final List<Tarefa> ops;
        final long t0;
        double melhorCusto = Double.POSITIVE_INFINITY;
        List<Tarefa> melhor = List.of();
        long nos;

        Busca(List<Tarefa> ops, long t0) {
            this.ops = ops;
            this.t0 = t0;
        }

        void explorar(List<Tarefa> parcial, boolean[] usada, String tinta, Camada camada, long relogio, double custo) {
            nos++;
            if (custo >= melhorCusto) return;                       // poda
            if (parcial.size() == ops.size()) {
                melhorCusto = custo;
                melhor = new ArrayList<>(parcial);
                return;
            }
            for (int i = 0; i < ops.size(); i++) {
                if (usada[i]) continue;
                Tarefa t = ops.get(i);
                long s = objetivo.matriz().setup(tinta, camada, t);
                long fim = Math.max(relogio, t.liberacao()) + s + t.tempoPadrao();
                double c = custo + objetivo.peso(t, t0) * Math.max(0, fim - t.entrega()) + objetivo.lambda() * s;
                usada[i] = true;
                parcial.add(t);
                explorar(parcial, usada, t.tinta(), t.camada(), fim, c);
                parcial.remove(parcial.size() - 1);
                usada[i] = false;
            }
        }
    }
}
