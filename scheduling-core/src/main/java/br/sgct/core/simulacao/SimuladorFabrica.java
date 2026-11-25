package br.sgct.core.simulacao;

import br.sgct.core.balanceamento.BalanceadorCarga;
import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.modelo.OrdemPintura;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.sequenciamento.DecisaoDespacho;
import br.sgct.core.sequenciamento.Sequenciador;
import br.sgct.core.simulacao.GeradorDadosSinteticos.MotorSintetico;
import br.sgct.core.simulacao.GeradorDadosSinteticos.Parada;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Simulação de eventos discretos do setor de pintura.
 *
 * <p>Em vez de avançar minuto a minuto, pula direto para o próximo evento (chegada de uma
 * etapa, fim de pintura, início/fim de parada) e, a cada evento, usa as MESMAS classes do
 * sistema real: {@link Sequenciador}, {@link AnaliseTroca} e {@link BalanceadorCarga}.
 *
 * <p>Fluxo de um motor: chega → (espera fora, se o pulmão estiver cheio) → etapa 1 entra na fila
 * do grupo da camada → pinta → cura → etapa 2 entra na fila → ... → acabamento → concluído.
 *
 * <p>Pulmão: cabem {@code capacidadePulmao} motores no setor (esperando, pintando ou em cura). Com o
 * pulmão cheio, o motor que chega espera fora, em ordem de chegada, até um motor sair. O tempo de
 * espera fora conta no lead time e no atraso.
 *
 * <p>Simplificações (para explicar na banca): sem preempção; uma parada impede o início de
 * NOVAS operações na cabine (a atual termina); o setup é determinístico; o sequenciador vê
 * o tempo padrão e a duração real tem ruído.
 */
public class SimuladorFabrica {

    private enum TipoEvento { FIM_PARADA, FIM_TAREFA, INICIO_PARADA, CHEGADA }

    private record Evento(long tempo, TipoEvento tipo, long sequencia, String postoId, Tarefa tarefa) {
    }

    /** λ da função objetivo (docs/FORMALIZACAO.md): custo de um minuto de troca. */
    public static final double LAMBDA_CUSTO = 2.0;

    private final ConfiguracaoFabrica config;
    private final ParametrosBalanceamento parametros;

    public SimuladorFabrica(ConfiguracaoFabrica config, ParametrosBalanceamento parametros) {
        this.config = config;
        this.parametros = parametros;
    }

    public ResultadoSimulacao executar(Cenario cenario, List<MotorSintetico> motores, List<Parada> paradas) {
        // ---------------------------------------------------------- estado
        List<PostoTrabalho> postos = config.criarPostos();
        Map<String, PostoTrabalho> postoPorId = new HashMap<>();
        Map<String, List<PostoTrabalho>> postosPorGrupo = new LinkedHashMap<>();
        for (PostoTrabalho p : postos) {
            postoPorId.put(p.id(), p);
            postosPorGrupo.computeIfAbsent(p.grupo(), g -> new ArrayList<>()).add(p);
        }
        Map<String, MotorSintetico> motorPorOp = new HashMap<>();
        Map<String, Long> fimParada = new HashMap<>();
        Map<String, Integer> paradasAtivas = new HashMap<>();     // paradas sobrepostas (ex.: quebra + noite)
        Map<String, Tarefa> pendentes = new LinkedHashMap<>();   // na fila, ainda não iniciadas

        Sequenciador sequenciador = new Sequenciador(cenario.criarRegra(), cenario.criarAnalise());
        BalanceadorCarga balanceador = new BalanceadorCarga(parametros);

        PriorityQueue<Evento> eventos = new PriorityQueue<>(
                Comparator.comparingLong(Evento::tempo)
                        .thenComparing(Evento::tipo)
                        .thenComparingLong(Evento::sequencia));
        long[] seq = {0};
        for (MotorSintetico m : motores) {
            motorPorOp.put(m.ordem().op(), m);
            OrdemPintura o = m.ordem();
            Tarefa primeira = o.tarefa(0, config.grupoDa(o.roteiro().get(0).camada()), o.chegada(), config.curaMin());
            eventos.add(new Evento(o.chegada(), TipoEvento.CHEGADA, seq[0]++, null, primeira));
        }
        for (Parada p : paradas) {
            eventos.add(new Evento(p.inicio(), TipoEvento.INICIO_PARADA, seq[0]++, p.postoId(), null));
            fimParada.merge(p.postoId() + "@" + p.inicio(), p.inicio() + p.duracao(), Math::max);
        }

        // ---------------------------------------------------------- indicadores
        long primeiraChegada = motores.stream().mapToLong(m -> m.ordem().chegada()).min().orElse(0);
        long ultimoFim = primeiraChegada;
        long ultimoInstante = primeiraChegada;
        double areaWip = 0;
        int wip = 0, concluidos = 0, noPrazo = 0, setups = 0, transbordos = 0, ajudas = 0, trocas = 0;
        long minutosSetup = 0, atrasoMaximo = 0;
        double somaAtrasos = 0;
        double somaAtrasoPonderado = 0;
        double somaInevitavel = 0;
        int chegaramNoPrazo = 0, noPrazoEntreEles = 0, chegaramAtrasados = 0;
        double somaLeadAtrasados = 0;
        int[] rodizio = {0};
        java.util.ArrayDeque<Tarefa> esperaFora = new java.util.ArrayDeque<>();
        int bloqueados = 0;
        double minutosCheio = 0, somaEsperaFora = 0;
        int capacidade = config.capacidadePulmao();

        // ---------------------------------------------------------- laço de eventos
        java.util.Set<String> gruposAfetados = new java.util.LinkedHashSet<>();
        while (!eventos.isEmpty()) {
            Evento e = eventos.poll();
            long agora = e.tempo();
            areaWip += wip * (double) (agora - ultimoInstante);
            if (wip >= capacidade) minutosCheio += agora - ultimoInstante;
            ultimoInstante = agora;

            switch (e.tipo()) {
                case CHEGADA -> {
                    Tarefa t = e.tarefa();
                    if (t.indiceEtapa() == 0) {
                        if (wip >= capacidade) {                  // pulmão cheio: espera fora
                            esperaFora.add(t);
                            bloqueados++;
                            break;
                        }
                        wip++;
                    }
                    enfileirar(t, agora, cenario, postosPorGrupo, pendentes, rodizio);
                    gruposAfetados.add(t.grupo());
                }
                case FIM_TAREFA -> {
                    PostoTrabalho posto = postoPorId.get(e.postoId());
                    Tarefa t = posto.finalizar();
                    MotorSintetico m = motorPorOp.get(t.op());
                    int proxima = t.indiceEtapa() + 1;
                    if (proxima < m.ordem().roteiro().size()) {
                        long liberacao = agora + config.curaMin();          // cura antes da próxima camada
                        String grupo = config.grupoDa(m.ordem().roteiro().get(proxima).camada());
                        Tarefa seguinte = m.ordem().tarefa(proxima, grupo, liberacao, config.curaMin());
                        eventos.add(new Evento(liberacao, TipoEvento.CHEGADA, seq[0]++, null, seguinte));
                    } else {
                        wip--;
                        if (!esperaFora.isEmpty()) {              // abriu vaga no pulmão
                            Tarefa entra = esperaFora.poll();
                            somaEsperaFora += agora - entra.liberacao();
                            wip++;
                            enfileirar(entra, agora, cenario, postosPorGrupo, pendentes, rodizio);
                            gruposAfetados.add(entra.grupo());
                        }
                        concluidos++;
                        ultimoFim = Math.max(ultimoFim, agora);
                        long atraso = agora - m.ordem().entrega();
                        if (atraso <= 0) noPrazo++;
                        if (m.ordem().entrega() >= m.ordem().chegada()) {
                            chegaramNoPrazo++;
                            if (atraso <= 0) noPrazoEntreEles++;
                        } else {
                            chegaramAtrasados++;
                            somaLeadAtrasados += agora - m.ordem().chegada();
                        }
                        somaAtrasos += Math.max(0, atraso);
                        double peso = 1.0 + Math.max(0.0, (m.ordem().chegada() - m.ordem().entrega()) / 1440.0);
                        somaAtrasoPonderado += peso * Math.max(0, atraso);
                        somaInevitavel += peso * atrasoInevitavel(m.ordem(), config.curaMin());
                        atrasoMaximo = Math.max(atrasoMaximo, atraso);
                    }
                    gruposAfetados.add(posto.grupo());
                }
                case INICIO_PARADA -> {
                    PostoTrabalho posto = postoPorId.get(e.postoId());
                    paradasAtivas.merge(posto.id(), 1, Integer::sum);
                    posto.setParado(true);
                    long fim = fimParada.get(e.postoId() + "@" + agora);
                    eventos.add(new Evento(fim, TipoEvento.FIM_PARADA, seq[0]++, posto.id(), null));
                    gruposAfetados.add(posto.grupo());
                }
                case FIM_PARADA -> {
                    PostoTrabalho posto = postoPorId.get(e.postoId());
                    int ativas = paradasAtivas.merge(posto.id(), -1, Integer::sum);
                    posto.setParado(ativas > 0);
                    gruposAfetados.add(posto.grupo());
                }
                default -> throw new IllegalStateException();
            }

            // Eventos no MESMO instante são tratados juntos; decide depois do último.
            if (!eventos.isEmpty() && eventos.peek().tempo() == agora) continue;

            double urgencia = Sequenciador.urgenciaGlobal(pendentes.values(), agora);
            for (String nomeGrupo : gruposAfetados) {
                List<PostoTrabalho> grupo = postosPorGrupo.get(nomeGrupo);
                if (cenario.balanceamento()) {
                    for (PostoTrabalho p : grupo) sequenciador.ordenar(p, agora, urgencia);
                    transbordos += balanceador.balancearGrupo(grupo, agora).size();
                }
            }
            gruposAfetados.clear();

            // Cabines livres iniciam a próxima operação; cabines ociosas ajudam o outro grupo.
            for (PostoTrabalho p : postos) {
                if (!p.livre() || p.parado()) continue;
                Tarefa proxima = null;
                if (!p.fila().isEmpty()) {
                    DecisaoDespacho d = sequenciador.decidirProxima(p, agora, urgencia);
                    proxima = d.escolhida();
                    if (d.trocaVantajosa()) trocas++;
                } else if (!p.camadasAjuda().isEmpty()) {
                    proxima = tarefaParaAjudar(p, postos, sequenciador, agora, urgencia);
                    if (proxima != null) {
                        for (PostoTrabalho origem : postos) origem.remover(proxima.id());
                        ajudas++;
                    }
                }
                if (proxima == null) continue;
                long setup = p.iniciar(proxima, agora);
                if (setup > 0) { setups++; minutosSetup += setup; }
                pendentes.remove(proxima.id());
                long fim = agora + setup + motorPorOp.get(proxima.op()).tempoReal(proxima.indiceEtapa());
                eventos.add(new Evento(fim, TipoEvento.FIM_TAREFA, seq[0]++, p.id(), null));
            }
        }

        long makespan = ultimoFim - primeiraChegada;
        double wipMedio = makespan > 0 ? areaWip / makespan : 0;
        double otd = concluidos > 0 ? (double) noPrazo / concluidos : 0;
        double atrasoMedio = concluidos > 0 ? somaAtrasos / concluidos : 0;
        double otdPossivel = chegaramNoPrazo > 0 ? (double) noPrazoEntreEles / chegaramNoPrazo : 0;
        double leadAtrasados = chegaramAtrasados > 0 ? somaLeadAtrasados / chegaramAtrasados : 0;
        double custo = concluidos > 0 ? (somaAtrasoPonderado + LAMBDA_CUSTO * minutosSetup) / concluidos : 0;
        double evitavel = concluidos > 0 ? custo - somaInevitavel / concluidos : 0;
        return new ResultadoSimulacao(cenario.nome(), concluidos, makespan, wipMedio, otd, otdPossivel, leadAtrasados,
                custo, evitavel,
                atrasoMedio, atrasoMaximo, setups, minutosSetup, transbordos, ajudas, trocas,
                bloqueados, makespan > 0 ? minutosCheio / makespan : 0,
                bloqueados > 0 ? somaEsperaFora / bloqueados : 0);
    }

    /** Coloca a operação na fila de uma cabine do grupo (por carga ou, no Manual, pela menor fila). */
    private static void enfileirar(Tarefa t, long agora, Cenario cenario, Map<String, List<PostoTrabalho>> postosPorGrupo,
                                   Map<String, Tarefa> pendentes, int[] rodizio) {
        List<PostoTrabalho> grupo = postosPorGrupo.get(t.grupo());
        PostoTrabalho destino = cenario.alocacaoPorCarga()
                ? menorCarga(grupo, t, agora)
                : menorFila(grupo, t, rodizio[0]++);
        destino.adicionar(t);
        pendentes.put(t.id(), t);
    }

    /**
     * Atraso que o motor teria MESMO que fosse pintado na hora, sem fila e sem troca:
     * chegada + soma das camadas + curas − entrega. Nenhuma regra de sequenciamento evita essa parte.
     */
    static long atrasoInevitavel(OrdemPintura o, long cura) {
        long fimMaisCedo = o.chegada() + (o.roteiro().size() - 1) * cura;
        for (var e : o.roteiro()) fimMaisCedo += e.tempoPadrao();
        return Math.max(0, fimMaisCedo - o.entrega());
    }

    /**
     * Cabine ociosa (sem nada na fila) procura, nas filas das OUTRAS cabines, uma operação que
     * ela pode fazer como ajuda (ex.: cabine 1 pega um intermediário da fila da cabine 3).
     */
    static Tarefa tarefaParaAjudar(PostoTrabalho ociosa, List<PostoTrabalho> postos,
                                   Sequenciador sequenciador, long agora, double urgencia) {
        return sequenciador.escolherAjuda(ociosa, postos, agora, urgencia);
    }

    /** SGCT-Ind: cabine ativa que faz a camada, com menor (carga + setup + tempo). */
    private static PostoTrabalho menorCarga(List<PostoTrabalho> grupo, Tarefa t, long agora) {
        return grupo.stream()
                .filter(p -> !p.parado() && p.aceita(t))
                .min(Comparator.comparingLong((PostoTrabalho p) -> p.carga(agora) + p.custoInsercaoNoFim(t))
                        .thenComparing(PostoTrabalho::id))
                .orElseGet(() -> grupo.stream().filter(p -> p.aceita(t)).findFirst().orElse(grupo.get(0)));
    }

    /**
     * Manual: o supervisor põe a operação nova na cabine ativa (que faz a camada) com menos
     * motores na fila, em rodízio nos empates. Não considera tamanho, tinta nem prazos, e não
     * redistribui as filas quando uma cabine para.
     */
    private static PostoTrabalho menorFila(List<PostoTrabalho> grupo, Tarefa t, int rodizio) {
        List<PostoTrabalho> aptos = grupo.stream().filter(p -> p.aceita(t)).toList();
        List<PostoTrabalho> ativos = aptos.stream().filter(p -> !p.parado()).toList();
        if (ativos.isEmpty()) ativos = aptos;
        int menor = Integer.MAX_VALUE;
        for (PostoTrabalho p : ativos) menor = Math.min(menor, tamanhoFila(p));
        List<PostoTrabalho> candidatos = new ArrayList<>();
        for (PostoTrabalho p : ativos) if (tamanhoFila(p) == menor) candidatos.add(p);
        return candidatos.get(rodizio % candidatos.size());
    }

    private static int tamanhoFila(PostoTrabalho p) {
        return p.fila().size() + (p.livre() ? 0 : 1);
    }
}
