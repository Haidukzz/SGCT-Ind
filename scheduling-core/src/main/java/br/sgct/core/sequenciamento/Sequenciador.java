package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.regras.RegraDespacho;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Sequenciador: aplica uma {@link RegraDespacho} para ordenar as filas das
 * cabines, decide a próxima operação (com a {@link AnaliseTroca}) e gera a
 * matriz de alocação (setup, início e fim previstos).
 *
 * <p>Como o setup depende da operação anterior, a fila é montada de forma
 * <b>gulosa</b> (greedy): escolhe a melhor para entrar depois da configuração
 * atual da cabine, depois a melhor para entrar depois dela, e assim por diante.
 * É assim que operações da mesma tinta acabam agrupadas.
 */
public class Sequenciador {

    private volatile RegraDespacho regra;
    private volatile AnaliseTroca analiseTroca;   // null = desligada

    public Sequenciador(RegraDespacho regra) {
        this(regra, null);
    }

    public Sequenciador(RegraDespacho regra, AnaliseTroca analiseTroca) {
        this.regra = regra;
        this.analiseTroca = analiseTroca;
    }

    public AnaliseTroca analiseTroca() {
        return analiseTroca;
    }

    public void definirAnaliseTroca(AnaliseTroca analise) {
        this.analiseTroca = analise;
    }

    public RegraDespacho regra() {
        return regra;
    }

    /** Troca a regra em tempo de execução (Strategy). */
    public void trocarRegra(RegraDespacho novaRegra) {
        this.regra = novaRegra;
    }

    /**
     * Urgência global U: fração das OPs pendentes que já estão em risco de
     * atraso (mesmo começando agora, terminariam depois do prazo).
     */
    public static double urgenciaGlobal(Collection<Tarefa> pendentes, long agora) {
        if (pendentes.isEmpty()) {
            return 0.0;
        }
        long emRisco = pendentes.stream().filter(t -> t.emRisco(agora)).count();
        return (double) emRisco / pendentes.size();
    }

    /**
     * Escolhe, entre os candidatos, a melhor operação para entrar depois da
     * configuração (tinta, camada). Empate: ordem de chegada (liberação, depois id).
     */
    private Tarefa melhor(List<Tarefa> candidatos, String tinta, Camada camada, MatrizSetup matriz,
                          long agora, double urgencia) {
        RegraDespacho r = this.regra;
        Tarefa escolhida = null;
        double melhorValor = 0;
        for (Tarefa t : candidatos) {
            double v = r.prioridade(t, agora, urgencia, matriz.setup(tinta, camada, t)) - bonusUrgencia(t);
            if (escolhida == null || v < melhorValor
                    || (v == melhorValor && desempata(t, escolhida) < 0)) {
                escolhida = t;
                melhorValor = v;
            }
        }
        return escolhida;
    }

    /**
     * "Furar a fila": o gestor marca o motor como urgente e ele passa na frente de QUALQUER regra.
     * É o método do "M grande": subtrai um número muito maior que qualquer prioridade possível.
     * Entre dois urgentes, quem decide continua sendo a regra (a mesma constante é subtraída dos dois).
     */
    static final double BONUS_URGENTE = 1e9;

    static double bonusUrgencia(Tarefa t) {
        return t.urgente() ? BONUS_URGENTE : 0.0;
    }

    private static int desempata(Tarefa a, Tarefa b) {
        int c = Long.compare(a.liberacao(), b.liberacao());
        return c != 0 ? c : a.id().compareTo(b.id());
    }

    /**
     * Ordena a fila da cabine no lugar (posição 0 = próxima a executar), de forma gulosa.
     *
     * <p>Otimização: como prioridade = base + pesoSetup × setup, e o setup só depende
     * da "classe" (tinta + camada) da operação, separamos a fila por classe, cada uma ordenada
     * pela base. A cada passo basta comparar o primeiro de cada classe
     * (poucas classes) em vez de toda a fila.
     */
    public void ordenar(PostoTrabalho posto, long agora, double urgenciaGlobal) {
        RegraDespacho r = this.regra;
        if (!r.separavel()) {
            ordenarGenerico(posto, agora, urgenciaGlobal);
            return;
        }
        double peso = r.pesoSetup(urgenciaGlobal);
        Map<Tarefa, Double> base = new HashMap<>();
        for (Tarefa t : posto.fila()) base.put(t, r.base(t, agora, urgenciaGlobal) - bonusUrgencia(t));
        Comparator<Tarefa> porBase = Comparator.<Tarefa>comparingDouble(base::get)
                .thenComparingLong(Tarefa::liberacao).thenComparing(Tarefa::id);

        Map<String, PriorityQueue<Tarefa>> porClasse = new HashMap<>();
        for (Tarefa t : posto.fila()) {
            porClasse.computeIfAbsent(t.tinta() + "|" + t.camada(), k -> new PriorityQueue<>(porBase)).add(t);
        }

        List<Tarefa> ordenada = new ArrayList<>(posto.fila().size());
        String tinta = posto.tintaAtual();
        Camada camada = posto.camadaAtual();
        MatrizSetup matriz = posto.matrizSetup();
        while (ordenada.size() < posto.fila().size()) {
            Tarefa escolhida = null;
            double melhorValor = 0;
            for (PriorityQueue<Tarefa> classe : porClasse.values()) {
                Tarefa t = classe.peek();
                if (t == null) continue;
                double v = base.get(t) + peso * matriz.setup(tinta, camada, t);
                if (escolhida == null || v < melhorValor || (v == melhorValor && desempata(t, escolhida) < 0)) {
                    escolhida = t;
                    melhorValor = v;
                }
            }
            porClasse.get(escolhida.tinta() + "|" + escolhida.camada()).poll();
            ordenada.add(escolhida);
            tinta = escolhida.tinta();
            camada = escolhida.camada();
        }
        posto.filaMutavel().clear();
        posto.filaMutavel().addAll(ordenada);
    }

    /** Versão gulosa simples, O(n²): serve para qualquer regra (ex.: ATCS). */
    private void ordenarGenerico(PostoTrabalho posto, long agora, double urgenciaGlobal) {
        List<Tarefa> restantes = new ArrayList<>(posto.fila());
        List<Tarefa> ordenada = new ArrayList<>(restantes.size());
        String tinta = posto.tintaAtual();
        Camada camada = posto.camadaAtual();
        while (!restantes.isEmpty()) {
            Tarefa t = melhor(restantes, tinta, camada, posto.matrizSetup(), agora, urgenciaGlobal);
            restantes.remove(t);
            ordenada.add(t);
            tinta = t.tinta();
            camada = t.camada();
        }
        posto.filaMutavel().clear();
        posto.filaMutavel().addAll(ordenada);
    }

    /** Escolhe a próxima operação da cabine (a regra + a análise de troca, se ligada). */
    public Tarefa escolherProxima(PostoTrabalho posto, long agora, double urgenciaGlobal) {
        DecisaoDespacho d = decidirProxima(posto, agora, urgenciaGlobal);
        return d == null ? null : d.escolhida();
    }

    /**
     * Decide a próxima operação da cabine:
     * <ol>
     *   <li>ordena a fila pela regra de prioridade;</li>
     *   <li>se a análise de troca estiver ligada e a primeira exigir setup, compara com a
     *       melhor operação que dispensa setup ({@link AnaliseTroca}).</li>
     * </ol>
     */
    public DecisaoDespacho decidirProxima(PostoTrabalho posto, long agora, double urgenciaGlobal) {
        if (posto.fila().isEmpty()) return null;
        ordenar(posto, agora, urgenciaGlobal);
        AnaliseTroca analise = this.analiseTroca;
        if (analise == null) {
            return DecisaoDespacho.direta(posto.fila().get(0));
        }
        return analise.decidir(posto, new ArrayList<>(posto.fila()), agora);
    }

    /** Melhor operação entre candidatos de OUTRAS filas (usado quando uma cabine ociosa ajuda). */
    /**
     * Cabine ociosa procura, nas filas das OUTRAS cabines, uma camada que ela pode fazer como ajuda.
     *
     * <ul>
     *   <li>Sem análise de troca (regra Manual, EDD...): ajuda sempre que está livre, com a melhor candidata.</li>
     *   <li>Com análise de troca (SGCT-Ind): só ajuda se compensar as duas trocas (ida e volta),
     *       escolhendo a candidata de maior ganho ({@link AnaliseTroca#ganhoDaAjuda}). Assim a cabine
     *       continua preferindo a camada dela.</li>
     * </ul>
     *
     * @return a operação para ajudar, ou {@code null} se não há (ou não compensa)
     */
    public Tarefa escolherAjuda(PostoTrabalho ociosa, Collection<PostoTrabalho> postos, long agora, double urgenciaGlobal) {
        AnaliseTroca analise = this.analiseTroca;
        List<Tarefa> candidatas = new ArrayList<>();
        Map<Tarefa, PostoTrabalho> donos = new HashMap<>();
        for (PostoTrabalho outra : postos) {
            if (outra == ociosa) continue;
            for (Tarefa t : outra.fila()) {
                if (ociosa.podeAjudar(t)) { candidatas.add(t); donos.put(t, outra); }
            }
        }
        if (candidatas.isEmpty()) return null;
        if (analise == null) return melhorPara(ociosa, candidatas, agora, urgenciaGlobal);

        Map<PostoTrabalho, List<Tarefa>> planos = new HashMap<>();
        Tarefa escolhida = null;
        double melhorGanho = 0;
        for (Tarefa t : candidatas) {
            PostoTrabalho dono = donos.get(t);
            List<Tarefa> plano = planos.computeIfAbsent(dono, d -> {
                ordenar(d, agora, urgenciaGlobal);
                return new ArrayList<>(d.fila());
            });
            double ganho = analise.ganhoDaAjuda(ociosa, t, dono, plano, agora);
            if (ganho > melhorGanho) { melhorGanho = ganho; escolhida = t; }
        }
        return escolhida;
    }

    public Tarefa melhorPara(PostoTrabalho posto, List<Tarefa> candidatos, long agora, double urgenciaGlobal) {
        if (candidatos.isEmpty()) return null;
        return melhor(candidatos, posto.tintaAtual(), posto.camadaAtual(), posto.matrizSetup(), agora, urgenciaGlobal);
    }

    /**
     * Gera a matriz de alocação da cabine: supõe que a fila (já ordenada) será
     * executada em sequência, logo após o término da OP em execução, somando o
     * setup de cada troca de cor/tinta.
     */
    public List<Alocacao> planejar(PostoTrabalho posto, long agora, double urgenciaGlobal) {
        List<Alocacao> plano = new ArrayList<>();
        long cursor = agora + posto.restanteEmExecucao(agora);
        String tinta = posto.tintaAtual();
        Camada camada = posto.camadaAtual();
        int posicao = 1;
        for (Tarefa t : posto.fila()) {
            long setup = posto.matrizSetup().setup(tinta, camada, t);
            long inicio = Math.max(cursor, t.liberacao());
            long fim = inicio + setup + t.tempoPadrao();
            plano.add(new Alocacao(t, posto.id(), posicao++, setup, inicio, fim,
                    regra.prioridade(t, agora, urgenciaGlobal, setup) - bonusUrgencia(t)));
            cursor = fim;
            tinta = t.tinta();
            camada = t.camada();
        }
        return plano;
    }
}
