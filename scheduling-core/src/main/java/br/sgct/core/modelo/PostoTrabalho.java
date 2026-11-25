package br.sgct.core.modelo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Uma CABINE DE PINTURA.
 *
 * <p>Cada cabine pertence a um <b>grupo</b> (FUNDO ou ACABAMENTO). Cabines do mesmo grupo são
 * "irmãs": intercambiáveis entre si. É entre irmãs que o balanceador faz o transbordo.
 *
 * <p>Camadas que a cabine faz:
 * <ul>
 *   <li><b>principais</b>: o trabalho normal dela (ex.: cabines 1 e 2 → ACABAMENTO);</li>
 *   <li><b>de ajuda</b>: só quando a cabine está ociosa, sem nada na fila
 *       (ex.: cabines 1 e 2 podem fazer ZINCO/INTERMEDIARIO para ajudar as cabines 3 e 4).</li>
 * </ul>
 *
 * <p>A cabine guarda a fila (na ordem planejada), a operação em execução e a configuração
 * atual (camada e tinta que estão nela), usada para calcular o setup da próxima.
 */
public class PostoTrabalho {

    private final String id;
    private final String grupo;
    private final MatrizSetup matrizSetup;
    private final Set<Camada> camadasPrincipais;
    private final Set<Camada> camadasAjuda;
    private final List<Tarefa> fila = new ArrayList<>();

    private Tarefa emExecucao;
    private long inicioExecucao;
    private long duracaoExecucao;               // setup + pintura
    private long setupExecucao;
    private String tintaAtual;                  // null = cabine ainda sem configuração
    private Camada camadaAtual;
    private boolean parado;

    /** Cabine simples (testes): aceita qualquer camada, sem setup. */
    public PostoTrabalho(String id, String grupo) {
        this(id, grupo, MatrizSetup.SEM_SETUP, EnumSet.allOf(Camada.class), Set.of());
    }

    public PostoTrabalho(String id, String grupo, MatrizSetup matrizSetup,
                         Set<Camada> camadasPrincipais, Set<Camada> camadasAjuda) {
        this.id = Objects.requireNonNull(id);
        this.grupo = Objects.requireNonNull(grupo);
        this.matrizSetup = Objects.requireNonNull(matrizSetup);
        this.camadasPrincipais = Set.copyOf(camadasPrincipais);
        this.camadasAjuda = Set.copyOf(camadasAjuda);
    }

    // ------------------------------------------------------------------ restrições

    /** A cabine faz esta camada como trabalho normal? */
    public boolean aceita(Tarefa tarefa) {
        return camadasPrincipais.contains(tarefa.camada());
    }

    /** A cabine pode fazer esta camada para AJUDAR outro grupo (só quando ociosa)? */
    public boolean podeAjudar(Tarefa tarefa) {
        return camadasAjuda.contains(tarefa.camada());
    }

    /** Ociosa = ativa, sem operação em execução e sem nada na fila. */
    public boolean ociosa() {
        return !parado && emExecucao == null && fila.isEmpty();
    }

    // ------------------------------------------------------------------ setup

    /** Setup se a operação {@code tarefa} for a próxima a entrar na cabine. */
    public long setupPara(Tarefa tarefa) {
        return matrizSetup.setup(tintaAtual, camadaAtual, tarefa);
    }

    /** Custo (setup + pintura) de colocar a operação no FIM da fila atual. */
    public long custoInsercaoNoFim(Tarefa tarefa) {
        long setup = fila.isEmpty()
                ? setupPara(tarefa)
                : matrizSetup.setup(fila.get(fila.size() - 1), tarefa);
        return setup + tarefa.tempoPadrao();
    }

    // ------------------------------------------------------------------ carga

    /**
     * Carga da cabine (L<sub>i</sub>): minutos que ainda faltam = restante da operação em
     * execução + (setup + pintura) de cada operação da fila, na ordem em que a fila está.
     */
    public long carga(long agora) {
        long soma = restanteEmExecucao(agora);
        String tinta = tintaAtual;
        Camada camada = camadaAtual;
        for (Tarefa t : fila) {
            soma += matrizSetup.setup(tinta, camada, t) + t.tempoPadrao();
            tinta = t.tinta();
            camada = t.camada();
        }
        return soma;
    }

    public long restanteEmExecucao(long agora) {
        if (emExecucao == null) return 0;
        return Math.max(0, duracaoExecucao - (agora - inicioExecucao));
    }

    /** Soma dos setups previstos na fila, na ordem atual. */
    public long setupPrevistoNaFila() {
        long soma = 0;
        String tinta = tintaAtual;
        Camada camada = camadaAtual;
        for (Tarefa t : fila) {
            soma += matrizSetup.setup(tinta, camada, t);
            tinta = t.tinta();
            camada = t.camada();
        }
        return soma;
    }

    /** A cabine está, neste instante, fazendo o setup (limpeza/troca) da operação atual? */
    public boolean emSetup(long agora) {
        return emExecucao != null && setupExecucao > 0 && agora < inicioExecucao + setupExecucao;
    }

    // ------------------------------------------------------------------ fila

    public void adicionar(Tarefa tarefa) {
        fila.add(tarefa);
    }

    public boolean remover(String tarefaId) {
        return fila.removeIf(t -> t.id().equals(tarefaId));
    }

    public boolean contem(String tarefaId) {
        return fila.stream().anyMatch(t -> t.id().equals(tarefaId));
    }

    public List<Tarefa> filaMutavel() {
        return fila;
    }

    public List<Tarefa> fila() {
        return Collections.unmodifiableList(fila);
    }

    // ------------------------------------------------------------------ execução

    public boolean livre() {
        return emExecucao == null;
    }

    /**
     * Inicia a operação: calcula o setup em relação à configuração atual, troca a
     * configuração da cabine e tira a operação da fila (se estiver nela).
     *
     * @return o setup aplicado (minutos)
     */
    public long iniciar(Tarefa tarefa, long agora) {
        long setup = setupPara(tarefa);
        restaurarExecucao(tarefa, agora, setup + tarefa.tempoPadrao());
        return setup;
    }

    /** Recoloca uma operação em execução com duração conhecida (usado ao reconstruir o estado). */
    public void restaurarExecucao(Tarefa tarefa, long inicio, long duracao) {
        if (emExecucao != null) {
            throw new IllegalStateException("Cabine " + id + " já está ocupada");
        }
        fila.remove(tarefa);
        this.emExecucao = tarefa;
        this.inicioExecucao = inicio;
        this.duracaoExecucao = duracao;
        this.setupExecucao = Math.max(0, duracao - tarefa.tempoPadrao());
        this.tintaAtual = tarefa.tinta();
        this.camadaAtual = tarefa.camada();
    }

    /** Finaliza a operação em execução e devolve-a. A cabine continua com a tinta dela. */
    public Tarefa finalizar() {
        Tarefa t = emExecucao;
        emExecucao = null;
        return t;
    }

    public void definirConfiguracao(String tinta, Camada camada) {
        this.tintaAtual = tinta;
        this.camadaAtual = camada;
    }

    // ------------------------------------------------------------------ getters

    public String id() { return id; }
    public String grupo() { return grupo; }
    public MatrizSetup matrizSetup() { return matrizSetup; }
    public Set<Camada> camadasPrincipais() { return camadasPrincipais; }
    public Set<Camada> camadasAjuda() { return camadasAjuda; }
    public Tarefa emExecucao() { return emExecucao; }
    public long inicioExecucao() { return inicioExecucao; }
    public long duracaoExecucao() { return duracaoExecucao; }
    public long setupExecucao() { return setupExecucao; }
    public long fimExecucao() { return inicioExecucao + duracaoExecucao; }
    public String tintaAtual() { return tintaAtual; }
    public Camada camadaAtual() { return camadaAtual; }
    public boolean parado() { return parado; }
    public void setParado(boolean parado) { this.parado = parado; }

    @Override
    public String toString() {
        return id + "[" + grupo + ", fila=" + fila.size() + (parado ? ", PARADA" : "") + "]";
    }
}
