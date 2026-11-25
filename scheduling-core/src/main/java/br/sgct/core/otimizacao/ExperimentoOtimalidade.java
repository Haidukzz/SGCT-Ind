package br.sgct.core.otimizacao;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.regras.TipoRegra;
import br.sgct.core.sequenciamento.AnaliseTroca;
import br.sgct.core.sequenciamento.Sequenciador;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * "Quão longe do ótimo estão as heurísticas?"
 *
 * <p>Gera instâncias pequenas de UMA cabine de acabamento (n operações já na fila, cabine com
 * uma tinta), executa cada heurística como ela rodaria na fábrica (decide, pinta, decide de
 * novo...) e compara o custo com o ótimo exato ({@link OtimoExato}).
 *
 * <p>Gap = (Z<sub>heurística</sub> − Z*) / (Z* − LB), em %, onde LB é a parte do custo que
 * NENHUMA sequência evita (atraso que cada operação teria mesmo começando agora, sem setup).
 * Assim o gap mede só a parte que depende da decisão de sequenciamento.
 */
public final class ExperimentoOtimalidade {

    public record Heuristica(String nome, TipoRegra regra, boolean analiseTroca) {
    }

    public record Linha(String heuristica, int n, double gapMedio, double gapP90, double percentualOtimo,
                        double microssegundos) {
    }

    public static final List<Heuristica> HEURISTICAS = List.of(
            new Heuristica("Manual (chegada + tinta)", TipoRegra.MANUAL, false),
            new Heuristica("EDD", TipoRegra.EDD, false),
            new Heuristica("ATCS (Lee et al., 1997)", TipoRegra.ATCS, false),
            new Heuristica("Pj", TipoRegra.PJ, false),
            new Heuristica("Pj + análise de troca", TipoRegra.PJ, true),
            new Heuristica("ATCS + análise de troca", TipoRegra.ATCS, true));

    private static final String[] TINTAS = {"5001", "5009", "7003", "7032", "7035", "6011", "9005"};

    private final MatrizSetup matriz;
    private final FuncaoObjetivo objetivo;

    public ExperimentoOtimalidade(MatrizSetup matriz, double lambda) {
        this.matriz = matriz;
        this.objetivo = new FuncaoObjetivo(matriz, lambda);
    }

    public List<Linha> executar(int[] tamanhos, int instancias, long semente) {
        List<Linha> linhas = new ArrayList<>();
        for (int n : tamanhos) {
            Random random = new Random(semente + n);
            Map<String, List<Double>> gaps = new LinkedHashMap<>();
            Map<String, Integer> otimos = new LinkedHashMap<>();
            Map<String, Long> tempo = new LinkedHashMap<>();
            for (Heuristica h : HEURISTICAS) {
                gaps.put(h.nome(), new ArrayList<>());
                otimos.put(h.nome(), 0);
                tempo.put(h.nome(), 0L);
            }
            long tempoExato = 0;
            for (int i = 0; i < instancias; i++) {
                List<Tarefa> ops = gerarInstancia(n, random);
                String tinta = TINTAS[random.nextInt(TINTAS.length)];
                long t0 = 0;

                Map<String, List<Tarefa>> sequencias = new LinkedHashMap<>();
                List<Tarefa> melhorHeuristica = null;
                double melhorCusto = Double.POSITIVE_INFINITY;
                for (Heuristica h : HEURISTICAS) {
                    long ini = System.nanoTime();
                    List<Tarefa> seq = executarPolitica(h, ops, tinta, t0);
                    tempo.merge(h.nome(), System.nanoTime() - ini, Long::sum);
                    sequencias.put(h.nome(), seq);
                    double c = objetivo.avaliar(seq, tinta, Camada.ACABAMENTO, t0);
                    if (c < melhorCusto) { melhorCusto = c; melhorHeuristica = seq; }
                }

                long ini = System.nanoTime();
                OtimoExato.Solucao otimo = new OtimoExato(objetivo).resolver(ops, tinta, Camada.ACABAMENTO, t0, melhorHeuristica);
                tempoExato += System.nanoTime() - ini;

                double lb = limiteInferior(ops, t0);
                double evitavel = Math.max(1.0, otimo.custo() - lb);
                for (Heuristica h : HEURISTICAS) {
                    double c = objetivo.avaliar(sequencias.get(h.nome()), tinta, Camada.ACABAMENTO, t0);
                    double gap = 100.0 * (c - otimo.custo()) / evitavel;
                    gaps.get(h.nome()).add(gap);
                    if (c - otimo.custo() < 1e-6) otimos.merge(h.nome(), 1, Integer::sum);
                }
            }
            for (Heuristica h : HEURISTICAS) {
                List<Double> g = gaps.get(h.nome());
                linhas.add(new Linha(h.nome(), n, media(g), percentil(g, 0.9),
                        100.0 * otimos.get(h.nome()) / instancias, tempo.get(h.nome()) / 1000.0 / instancias));
            }
            linhas.add(new Linha("Ótimo exato (branch and bound)", n, 0, 0, 100, tempoExato / 1000.0 / instancias));
        }
        return linhas;
    }

    /** Executa a heurística como na fábrica: decide a próxima, "pinta", avança o relógio, decide de novo. */
    List<Tarefa> executarPolitica(Heuristica h, List<Tarefa> ops, String tinta, long t0) {
        PostoTrabalho cabine = new PostoTrabalho("CAB", "ACABAMENTO", matriz, EnumSet.of(Camada.ACABAMENTO), Set.of());
        cabine.definirConfiguracao(tinta, Camada.ACABAMENTO);
        ops.forEach(cabine::adicionar);
        Sequenciador seq = new Sequenciador(h.regra().criar(), h.analiseTroca() ? new AnaliseTroca() : null);
        List<Tarefa> resultado = new ArrayList<>();
        long relogio = t0;
        while (!cabine.fila().isEmpty()) {
            double u = Sequenciador.urgenciaGlobal(cabine.fila(), relogio);
            Tarefa t = seq.decidirProxima(cabine, relogio, u).escolhida();
            long setup = cabine.iniciar(t, relogio);
            relogio += setup + t.tempoPadrao();
            cabine.finalizar();
            resultado.add(t);
        }
        return resultado;
    }

    /** Parte do custo que nenhuma sequência evita: atraso de cada operação começando já, sem setup. */
    private double limiteInferior(List<Tarefa> ops, long t0) {
        double lb = 0;
        for (Tarefa t : ops) lb += objetivo.peso(t, t0) * Math.max(0, t0 + t.tempoPadrao() - t.entrega());
        return lb;
    }

    /**
     * n operações de acabamento (10 min cada, como na cabine): 25% já atrasadas (0,2 a 2 dias); o resto
     * vence ao longo do tempo que a fila leva para andar (≈ 30 min por operação, contando trocas).
     */
    private static List<Tarefa> gerarInstancia(int n, Random r) {
        List<Tarefa> ops = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            long p = 10;
            long entrega = r.nextDouble() < 0.25
                    ? -Math.round((0.2 + 1.8 * r.nextDouble()) * 1440)
                    : Math.round(r.nextDouble() * n * 30);
            String tinta = TINTAS[r.nextInt(3) == 0 ? r.nextInt(TINTAS.length) : r.nextInt(3)]; // algumas tintas repetem mais
            ops.add(Tarefa.simples(String.format("OP-%02d", i), "ACABAMENTO", Camada.ACABAMENTO, tinta, p, 0, entrega));
        }
        return ops;
    }

    public static String comoTabela(List<Linha> linhas, int instancias) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "Distância ao ótimo — 1 cabine de acabamento, %d instâncias sintéticas por tamanho%n", instancias));
        sb.append(String.format(Locale.ROOT, "%-32s %3s %10s %10s %9s %14s%n",
                "Heurística", "n", "Gap médio", "Gap p90", "% ótimo", "Tempo (µs)"));
        for (Linha l : linhas) {
            sb.append(String.format(Locale.ROOT, "%-32s %3d %9.1f%% %9.1f%% %8.1f%% %14.0f%n",
                    l.heuristica(), l.n(), l.gapMedio(), l.gapP90(), l.percentualOtimo(), l.microssegundos()));
        }
        sb.append("Gap = (Z_heurística − Z*) / (Z* − LB): distância ao ótimo na parte do custo que depende da sequência.\n");
        sb.append("Custo Z = Σ (1 + dias de atraso)·atraso + 2·minutos de troca.\n");
        return sb.toString();
    }

    private static double media(List<Double> v) {
        return v.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    private static double percentil(List<Double> v, double q) {
        List<Double> ord = new ArrayList<>(v);
        ord.sort(Double::compare);
        if (ord.isEmpty()) return 0;
        return ord.get(Math.min(ord.size() - 1, (int) Math.ceil(q * ord.size()) - 1));
    }
}
