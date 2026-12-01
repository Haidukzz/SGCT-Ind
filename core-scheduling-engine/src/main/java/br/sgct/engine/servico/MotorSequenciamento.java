package br.sgct.engine.servico;

import br.sgct.common.EstadoFabricaMsg;
import br.sgct.common.OrdemPinturaMsg;
import br.sgct.common.Topicos;
import br.sgct.common.TransbordoMsg;
import br.sgct.core.modelo.CalendarioTurnos;
import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.Etapa;
import br.sgct.core.modelo.OrdemPintura;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import br.sgct.core.regras.TipoRegra;
import br.sgct.core.sequenciamento.AnaliseTroca;
import br.sgct.core.sequenciamento.Alocacao;
import br.sgct.core.sequenciamento.DecisaoDespacho;
import br.sgct.core.sequenciamento.Sequenciador;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.engine.dominio.MotorPintura;
import br.sgct.engine.dominio.MotorPinturaRepository;
import br.sgct.engine.dominio.RegistroEtapa;
import br.sgct.engine.dominio.RegistroEtapaRepository;
import br.sgct.engine.dominio.RegistroTransbordo;
import br.sgct.engine.dominio.RegistroTransbordoRepository;
import br.sgct.engine.dominio.StatusMotor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Coração do Core Scheduling Engine para o setor de pintura.
 *
 * <p>Mantém em memória as 4 cabines e suas filas (objetos do scheduling-core) e, a cada ciclo:
 * <ol>
 *   <li>avança o relógio da fábrica;</li>
 *   <li>libera os motores cuja cura terminou, mandando a próxima camada para a fila certa;</li>
 *   <li>conclui as pinturas cujo tempo (setup + pintura) acabou;</li>
 *   <li>escolhe a próxima operação de cada cabine livre: regra de prioridade (dias de atraso)
 *       + análise de troca ("compensa trocar a tinta agora?");</li>
 *   <li>cabine ociosa ajuda a outra dupla (1 e 2 no fundo; 3 e 4 no acabamento);</li>
 *   <li>publica a fotografia (matriz de alocação + indicadores).</li>
 * </ol>
 *
 * <p><b>Concorrência:</b> listeners Kafka, REST e agendador usam o mesmo estado em threads
 * diferentes (virtuais). Todo acesso passa por um {@link ReentrantLock} (e não
 * {@code synchronized}, que no Java 21 "prende" a virtual thread à thread do sistema).
 */
@Service
public class MotorSequenciamento {

    private static final Logger log = LoggerFactory.getLogger(MotorSequenciamento.class);

    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, PostoTrabalho> postos = new LinkedHashMap<>();
    private final Map<String, OrdemPintura> motores = new HashMap<>();       // motores no setor
    private final List<Tarefa> emCura = new ArrayList<>();                    // próxima camada esperando cura
    private final Set<String> urgentes = new HashSet<>();                      // OPs que o gestor mandou furar a fila

    private final ConfiguracaoFabrica configuracao;
    private final Sequenciador sequenciador;
    private final RelogioFabrica relogio;
    private final PublicadorKafka publicador;
    private final MotorPinturaRepository repositorio;
    private final RegistroEtapaRepository historicoEtapas;
    private final RegistroTransbordoRepository historicoTransbordos;
    private final long minutosPorTick;
    private final boolean relogioReal;
    private final CalendarioTurnos calendario;

    // Indicadores acumulados
    private long recebidos, concluidos, noPrazo, transbordos, setups, minutosSetup, ajudas, trocas;
    private final Map<Long, Long> concluidosPorDia = new HashMap<>();

    public MotorSequenciamento(ConfiguracaoFabrica configuracao, Sequenciador sequenciador,
                               RelogioFabrica relogio, PublicadorKafka publicador,
                               MotorPinturaRepository repositorio, RegistroEtapaRepository historicoEtapas,
                               RegistroTransbordoRepository historicoTransbordos,
                               br.sgct.engine.config.EngineProperties props, CalendarioTurnos calendario) {
        this.configuracao = configuracao;
        this.sequenciador = sequenciador;
        this.relogio = relogio;
        this.publicador = publicador;
        this.repositorio = repositorio;
        this.historicoEtapas = historicoEtapas;
        this.historicoTransbordos = historicoTransbordos;
        this.minutosPorTick = props.minutosPorTick();
        this.relogioReal = props.modoRelogio() != br.sgct.engine.config.ModoRelogio.ACELERADO;
        this.calendario = calendario;
        for (PostoTrabalho p : configuracao.criarPostos()) {
            postos.put(p.id(), p);
        }
    }

    // =====================================================================
    // Recuperação após reinício
    // =====================================================================

    /** Ao subir, recoloca nas filas os motores que ainda não terminaram. */
    @EventListener(ApplicationReadyEvent.class)
    public void recuperarEstado() {
        lock.lock();
        try {
            long agora = relogio.minutoAtual();
            List<MotorPintura> abertos = repositorio.findByStatusIn(
                    List.of(StatusMotor.NA_FILA, StatusMotor.PINTANDO, StatusMotor.EM_CURA));
            for (MotorPintura m : abertos) {
                if (motores.containsKey(m.getOp())) continue;          // já chegou pelo Kafka
                OrdemPintura ordem = paraOrdem(m);
                motores.put(m.getOp(), ordem);
                // simplificação: a camada interrompida recomeça; cura interrompida é liberada já
                if (m.isUrgente()) urgentes.add(m.getOp());
                alocar(tarefa(ordem, m.getEtapaAtual(), agora), agora);
            }
            recebidos = repositorio.count();
            concluidos = repositorio.countByStatus(StatusMotor.CONCLUIDO);
            noPrazo = repositorio.countByStatusAndNoPrazoTrue(StatusMotor.CONCLUIDO);
            transbordos = historicoTransbordos.count();
            log.info("Estado recuperado: {} motores no setor, {} concluídos", abertos.size(), concluidos);
        } finally {
            lock.unlock();
        }
    }

    // =====================================================================
    // Motor bipado (listener Kafka)
    // =====================================================================

    public void receberMotor(OrdemPinturaMsg msg) {
        lock.lock();
        try {
            if (motores.containsKey(msg.op()) || repositorio.existsById(msg.op())) {
                log.debug("Motor {} já recebido, ignorando (idempotência)", msg.op());
                return;
            }
            long agora = relogio.minutoAtual();
            MotorPintura registro = MotorPintura.bipado(msg);
            OrdemPintura ordem = paraOrdem(registro);
            motores.put(ordem.op(), ordem);
            repositorio.save(registro);
            recebidos++;
            Tarefa primeira = tarefa(ordem, 0, agora);
            PostoTrabalho cabine = alocar(primeira, agora);
            if (motores.size() > configuracao.capacidadePulmao()) {
                publicador.evento("PULMAO_CHEIO", null, ordem.op(), "Pulmão acima da capacidade: "
                        + motores.size() + " de " + configuracao.capacidadePulmao() + " motores", relogio.agora());
            }
            publicador.evento("MOTOR_BIPADO", cabine == null ? null : cabine.id(), ordem.op(),
                    ordem.descricaoRoteiro() + " · " + descreverPrazo(primeira, agora), relogio.agora());
        } finally {
            lock.unlock();
        }
    }

    // =====================================================================
    // Ciclo (agendador)
    // =====================================================================

    public void executarCiclo() {
        EstadoFabricaMsg estado;
        lock.lock();
        try {
            long agora = relogioReal ? relogio.sincronizar() : relogio.avancar(minutosPorTick);
            passo(agora);
            estado = montarEstado(agora);
        } finally {
            lock.unlock();
        }
        publicador.publicar(Topicos.ESTADO_FABRICA, "fabrica", estado);
    }

    /** Maior salto aceito pelo botão da demonstração: um turno (8 h). */
    public static final long MAX_AVANCO_MIN = 480;

    /**
     * Demonstração: adianta o relógio da fábrica e simula o que as cabines fariam nesse tempo.
     * Anda de minuto em minuto, para cada cabine poder terminar várias operações no mesmo salto.
     * Depois o relógio continua a partir daí (no modo real ele nunca volta para trás).
     *
     * @return minuto da fábrica depois do avanço
     */
    public long avancarTempo(long minutos) {
        if (minutos < 1 || minutos > MAX_AVANCO_MIN) {
            throw new IllegalArgumentException("Avance entre 1 e " + MAX_AVANCO_MIN + " minutos");
        }
        EstadoFabricaMsg estado;
        long agora;
        lock.lock();
        try {
            agora = relogio.minutoAtual();
            for (long i = 0; i < minutos; i++) {
                agora = relogio.avancar(1);
                passo(agora);
            }
            estado = montarEstado(agora);
        } finally {
            lock.unlock();
        }
        publicador.publicar(Topicos.ESTADO_FABRICA, "fabrica", estado);
        return agora;
    }

    /** Um passo do ciclo: libera curas, encerra o que terminou e começa a próxima operação. */
    private void passo(long agora) {
        liberarCuras(agora);
        Map<String, Long> terminouEm = new HashMap<>();
        for (PostoTrabalho cabine : postos.values()) {
            long fim = concluirSeTerminou(cabine, agora);
            if (fim >= 0) terminouEm.put(cabine.id(), fim);
        }
        for (PostoTrabalho cabine : postos.values()) {
            // começa a próxima no instante exato em que a anterior terminou (não perde tempo de cabine)
            despachar(cabine, terminouEm.getOrDefault(cabine.id(), agora));
        }
    }

    /** Motores cuja cura terminou: a próxima camada entra na fila do grupo certo. */
    private void liberarCuras(long agora) {
        List<Tarefa> prontas = emCura.stream().filter(t -> t.liberacao() <= agora).toList();
        emCura.removeAll(prontas);
        for (Tarefa t : prontas) alocar(t, agora);
    }

    /** @return minuto em que a operação terminou, ou -1 se a cabine continua ocupada/livre */
    private long concluirSeTerminou(PostoTrabalho cabine, long agora) {
        if (cabine.livre() || cabine.fimExecucao() > agora) return -1;
        long fim = cabine.fimExecucao();
        long inicio = cabine.inicioExecucao();
        long setup = cabine.setupExecucao();
        Tarefa t = cabine.finalizar();
        boolean ajuda = !cabine.aceita(t);
        historicoEtapas.save(new RegistroEtapa(t.op(), t.camada().name(), t.tinta(), cabine.id(),
                relogio.instante(inicio), relogio.instante(fim), setup, ajuda));

        OrdemPintura ordem = motores.get(t.op());
        int proxima = t.indiceEtapa() + 1;
        if (ordem != null && proxima < ordem.roteiro().size()) {
            long liberacao = fim + configuracao.curaMin();
            emCura.add(tarefa(ordem, proxima, liberacao));
            atualizar(t.op(), m -> m.emCura(proxima));
            publicador.evento("ETAPA_CONCLUIDA", cabine.id(), t.op(),
                    t.camada().descricao() + " " + t.tinta() + " pronta; cura até "
                            + relogio.instante(liberacao), relogio.instante(fim));
        } else {
            motores.remove(t.op());
            urgentes.remove(t.op());
            concluidos++;
            concluidosPorDia.merge(relogio.dia(fim), 1L, Long::sum);
            boolean prazo = fim <= t.entregaOp();
            if (prazo) noPrazo++;
            atualizar(t.op(), m -> m.concluir(relogio.instante(fim)));
            publicador.evento("MOTOR_CONCLUIDO", cabine.id(), t.op(),
                    prazo ? "Pintura concluída no prazo" : "Pintura concluída · " + descreverPrazo(t, fim),
                    relogio.instante(fim));
        }
        return fim;
    }

    /** Escolhe e inicia a próxima operação da cabine (ou ajuda a outra dupla, se ociosa). */
    private void despachar(PostoTrabalho cabine, long agora) {
        if (!cabine.livre() || cabine.parado()) return;
        if (calendario.emPausa(agora)) return;                // pausa do turno: ninguém começa camada nova
        double urgencia = urgenciaGlobal(agora);
        Tarefa proxima;
        boolean ajuda = false;
        if (!cabine.fila().isEmpty()) {
            DecisaoDespacho d = sequenciador.decidirProxima(cabine, agora, urgencia);
            proxima = d.escolhida();
            if (d.houveComparacao()) {
                if (d.trocaVantajosa()) trocas++;
                publicador.evento(d.trocaVantajosa() ? "TROCA_VANTAJOSA" : "TROCA_ANALISADA",
                        cabine.id(), proxima.op(), d.explicacao(), relogio.instante(agora));
            }
        } else if (!cabine.camadasAjuda().isEmpty()) {
            proxima = tarefaParaAjudar(cabine, agora, urgencia);
            if (proxima == null || calendario.emPausa(Math.max(agora, proxima.liberacao()))) return;
            for (PostoTrabalho outra : postos.values()) outra.remover(proxima.id());
            ajuda = true;
            ajudas++;
        } else {
            return;
        }
        long inicio = Math.max(agora, proxima.liberacao());   // nunca antes de a camada ser liberada
        if (calendario.emPausa(inicio)) return;               // a liberação cai dentro de uma pausa
        long setup = cabine.iniciar(proxima, inicio);
        if (setup > 0) {
            setups++;
            minutosSetup += setup;
        }
        atualizar(proxima.op(), m -> m.pintando(cabine.id()));
        publicador.evento(ajuda ? "AJUDA" : "ETAPA_INICIADA", cabine.id(), proxima.op(),
                (ajuda ? "Cabine ociosa ajudando: " : "Início: ")
                        + proxima.camada().descricao() + " " + proxima.tinta()
                        + (setup > 0 ? " (troca " + setup + " min)" : ""),
                relogio.instante(inicio));
    }

    /** Cabine ociosa ajuda a outra dupla, se compensar (ver {@link Sequenciador#escolherAjuda}). */
    private Tarefa tarefaParaAjudar(PostoTrabalho ociosa, long agora, double urgencia) {
        return sequenciador.escolherAjuda(ociosa, postos.values(), agora, urgencia);
    }

    // =====================================================================
    // Transbordo (comando do Load Balancer Worker)
    // =====================================================================

    public boolean aplicarTransbordo(TransbordoMsg cmd) {
        lock.lock();
        try {
            PostoTrabalho origem = postos.get(cmd.postoOrigem());
            PostoTrabalho destino = postos.get(cmd.postoDestino());
            Tarefa tarefa = origem == null ? null : origem.fila().stream()
                    .filter(t -> t.id().equals(cmd.opId())).findFirst().orElse(null);
            // O estado pode ter mudado desde que o Worker decidiu: valida tudo de novo.
            if (tarefa == null || destino == null || destino.parado()
                    || !origem.grupo().equals(destino.grupo()) || !destino.aceita(tarefa)) {
                log.debug("Transbordo de {} ignorado (estado mudou)", cmd.opId());
                return false;
            }
            origem.remover(tarefa.id());
            destino.adicionar(tarefa);
            transbordos++;
            atualizar(tarefa.op(), m -> m.naFila(destino.id()));
            historicoTransbordos.save(new RegistroTransbordo(tarefa.op(), origem.id(), destino.id(),
                    cmd.motivo(), cmd.cargaOrigem(), cmd.limiteCritico(), relogio.agora()));
            publicador.evento("TRANSBORDO_APLICADO", origem.id(), tarefa.op(),
                    String.format("%s → %s (%s)", origem.id(), destino.id(), cmd.motivo()), relogio.agora());
            return true;
        } finally {
            lock.unlock();
        }
    }

    // =====================================================================
    // Comandos do painel
    // =====================================================================

    public boolean definirParada(String cabineId, boolean parada) {
        lock.lock();
        try {
            PostoTrabalho cabine = postos.get(cabineId);
            if (cabine == null) return false;
            cabine.setParado(parada);
            publicador.evento(parada ? "POSTO_PARADO" : "POSTO_LIBERADO", cabineId, null,
                    parada ? "Cabine parada" : "Cabine liberada", relogio.agora());
            return true;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Gestor manda o motor "furar a fila" (ou desfaz). Vale para a camada que está na fila ou em cura
     * e para todas as camadas seguintes do mesmo motor.
     *
     * @return false se o motor não está no setor
     */
    public boolean definirUrgente(String op, boolean urgente) {
        lock.lock();
        try {
            if (!motores.containsKey(op)) return false;
            if (urgente) urgentes.add(op); else urgentes.remove(op);
            for (PostoTrabalho cabine : postos.values()) {
                cabine.filaMutavel().replaceAll(t -> t.op().equals(op) ? t.comUrgencia(urgente) : t);
            }
            emCura.replaceAll(t -> t.op().equals(op) ? t.comUrgencia(urgente) : t);
            atualizar(op, m -> m.setUrgente(urgente));
            publicador.evento("URGENTE", null, op,
                    urgente ? "Gestor mandou furar a fila" : "Urgência retirada pelo gestor", relogio.agora());
            return true;
        } finally {
            lock.unlock();
        }
    }

    public void trocarRegra(TipoRegra tipo) {
        lock.lock();
        try {
            sequenciador.trocarRegra(tipo.criar());
            publicador.evento("REGRA_ALTERADA", null, null, "Regra de prioridade: " + tipo, relogio.agora());
        } finally {
            lock.unlock();
        }
    }

    public void definirAnaliseTroca(boolean ligada) {
        lock.lock();
        try {
            sequenciador.definirAnaliseTroca(ligada ? new AnaliseTroca() : null);
            publicador.evento("REGRA_ALTERADA", null, null,
                    "Análise de troca " + (ligada ? "ligada" : "desligada"), relogio.agora());
        } finally {
            lock.unlock();
        }
    }

    public EstadoFabricaMsg estadoAtual() {
        lock.lock();
        try {
            return montarEstado(relogio.minutoAtual());
        } finally {
            lock.unlock();
        }
    }

    // =====================================================================
    // Fotografia (matriz de alocação + indicadores)
    // =====================================================================

    private EstadoFabricaMsg montarEstado(long agora) {
        double urgencia = urgenciaGlobal(agora);
        List<EstadoFabricaMsg.Posto> lista = new ArrayList<>();
        List<EstadoFabricaMsg.MotorAtrasado> atrasados = new ArrayList<>();
        int wip = motores.size();
        for (PostoTrabalho cabine : postos.values()) {
            sequenciador.ordenar(cabine, agora, urgencia);
            List<EstadoFabricaMsg.Item> fila = new ArrayList<>();
            for (Alocacao a : sequenciador.planejar(cabine, agora, urgencia)) {
                fila.add(item(a.tarefa(), a.setup(), a.posicao(), a.inicioPrevisto(), a.fimPrevisto(),
                        a.prioridade(), agora, false));
                registrarAtraso(atrasados, a.tarefa(), agora, "fila " + cabine.id());
            }
            EstadoFabricaMsg.Item emExecucao = null;
            if (!cabine.livre()) {
                Tarefa t = cabine.emExecucao();
                emExecucao = item(t, cabine.setupExecucao(), 0, cabine.inicioExecucao(), cabine.fimExecucao(),
                        0, agora, !cabine.aceita(t));
                registrarAtraso(atrasados, t, agora, "pintando na " + cabine.id());
            }
            lista.add(new EstadoFabricaMsg.Posto(cabine.id(), cabine.grupo(), cabine.parado(), cabine.emSetup(agora),
                    cabine.carga(agora), cabine.tintaAtual(),
                    cabine.camadaAtual() == null ? null : cabine.camadaAtual().name(),
                    nomes(cabine.camadasPrincipais()), nomes(cabine.camadasAjuda()),
                    emExecucao, cabine.restanteEmExecucao(agora), cabine.setupPrevistoNaFila(), fila));
        }
        List<EstadoFabricaMsg.Cura> curas = new ArrayList<>();
        for (Tarefa t : emCura) {
            curas.add(new EstadoFabricaMsg.Cura(t.op(), t.camada().name(), t.tinta(), t.liberacao(),
                    t.diasAtrasoMotor(agora)));
            registrarAtraso(atrasados, t, agora, "em cura");
        }
        atrasados.sort(Comparator.comparingDouble(EstadoFabricaMsg.MotorAtrasado::diasAtraso).reversed());
        List<EstadoFabricaMsg.MotorPulmao> pulmao = montarPulmao(lista, agora);

        double otd = concluidos == 0 ? 0 : (double) noPrazo / concluidos;
        return new EstadoFabricaMsg(relogio.instante(agora), agora, sequenciador.regra().nome(),
                sequenciador.analiseTroca() != null, urgencia,
                configuracao.setup().setupTinta(), configuracao.setup().setupCamada(), configuracao.curaMin(),
                descreverPausa(agora), configuracao.capacidadePulmao(), lista, curas, atrasados.size() > 12 ? atrasados.subList(0, 12) : atrasados,
                pulmao,
                new EstadoFabricaMsg.Indicadores(recebidos, concluidos,
                        concluidosPorDia.getOrDefault(relogio.dia(agora), 0L), noPrazo, otd, wip,
                        atrasados.size(), curas.size(), transbordos, setups, minutosSetup, ajudas, trocas));
    }

    /**
     * Quais motores estão no pulmão e onde está cada um: na fila de uma cabine, pintando ou em cura.
     * A fonte é o mapa {@code motores} (bipados e não concluídos), em ordem de entrada.
     */
    private List<EstadoFabricaMsg.MotorPulmao> montarPulmao(List<EstadoFabricaMsg.Posto> postosMsg, long agora) {
        Map<String, Tarefa> tarefaPorOp = new HashMap<>();
        Map<String, String> cabinePorOp = new HashMap<>();
        Map<String, Integer> posicaoPorOp = new HashMap<>();
        Map<String, String> situacaoPorOp = new HashMap<>();
        for (PostoTrabalho cabine : postos.values()) {
            if (!cabine.livre()) {
                Tarefa t = cabine.emExecucao();
                tarefaPorOp.put(t.op(), t);
                cabinePorOp.put(t.op(), cabine.id());
                posicaoPorOp.put(t.op(), 0);
                situacaoPorOp.put(t.op(), "PINTANDO");
            }
        }
        for (EstadoFabricaMsg.Posto p : postosMsg) {
            for (EstadoFabricaMsg.Item i : p.fila()) {
                if (situacaoPorOp.containsKey(i.op())) continue;
                cabinePorOp.put(i.op(), p.id());
                posicaoPorOp.put(i.op(), i.posicao());
                situacaoPorOp.put(i.op(), "NA_FILA");
            }
        }
        for (PostoTrabalho cabine : postos.values()) {
            for (Tarefa t : cabine.fila()) tarefaPorOp.putIfAbsent(t.op(), t);
        }
        for (Tarefa t : emCura) {
            if (situacaoPorOp.containsKey(t.op())) continue;
            tarefaPorOp.put(t.op(), t);
            situacaoPorOp.put(t.op(), "EM_CURA");
            posicaoPorOp.put(t.op(), 0);
        }
        List<EstadoFabricaMsg.MotorPulmao> lista = new ArrayList<>();
        for (OrdemPintura ordem : motores.values()) {
            Tarefa t = tarefaPorOp.get(ordem.op());
            String situacao = situacaoPorOp.getOrDefault(ordem.op(), "AGUARDANDO_CABINE");
            lista.add(new EstadoFabricaMsg.MotorPulmao(ordem.op(), ordem.produto(),
                    relogio.instante(ordem.chegada()), ordem.chegada(), situacao,
                    cabinePorOp.get(ordem.op()), posicaoPorOp.getOrDefault(ordem.op(), 0),
                    t == null ? null : t.camada().name(), t == null ? null : t.tinta(),
                    t == null ? 0 : t.indiceEtapa(), ordem.roteiro().size(),
                    "EM_CURA".equals(situacao) ? t.liberacao() : 0,
                    t == null ? 0 : t.diasAtrasoMotor(agora), t != null && t.urgente()));
        }
        lista.sort(Comparator.comparingLong(EstadoFabricaMsg.MotorPulmao::entradaMin)
                .thenComparing(EstadoFabricaMsg.MotorPulmao::op));
        return lista;
    }

    private static void registrarAtraso(List<EstadoFabricaMsg.MotorAtrasado> lista, Tarefa t, long agora, String local) {
        double dias = t.diasAtrasoMotor(agora);
        if (dias > 0) {
            lista.add(new EstadoFabricaMsg.MotorAtrasado(t.op(), t.produto(), dias, t.camada().name(), local));
        }
    }

    private static EstadoFabricaMsg.Item item(Tarefa t, long setup, int posicao, long inicio, long fim,
                                              double prioridade, long agora, boolean ajuda) {
        return new EstadoFabricaMsg.Item(t.id(), t.op(), t.produto(), t.camada().name(), t.tinta(), t.tempoPadrao(),
                setup, posicao, inicio, fim, t.entrega(), t.entregaOp(), t.diasAtrasoMotor(agora), prioridade,
                fim > t.entregaOp(), ajuda, t.urgente());
    }

    private String descreverPausa(long agora) {
        if (!calendario.emPausa(agora)) return null;
        long fim = calendario.fimDaPausa(agora);
        long doDia = Math.floorMod(fim, Tarefa.MINUTOS_DIA);
        return String.format(Locale.ROOT, "Pausa até %02d:%02d", doDia / 60, doDia % 60);
    }

    // =====================================================================
    // Auxiliares
    // =====================================================================

    /** Coloca a operação na cabine (que faz a camada) com menor carga + setup; paradas só se não houver outra. */
    private PostoTrabalho alocar(Tarefa t, long agora) {
        PostoTrabalho cabine = postos.values().stream()
                .filter(p -> p.aceita(t))
                .min(Comparator.comparing(PostoTrabalho::parado)
                        .thenComparingLong(p -> p.carga(agora) + p.custoInsercaoNoFim(t))
                        .thenComparing(PostoTrabalho::id))
                .orElse(null);
        if (cabine == null) {
            log.warn("Nenhuma cabine faz a camada {} ({})", t.camada(), t.op());
            return null;
        }
        cabine.adicionar(t);
        atualizar(t.op(), m -> m.naFila(cabine.id()));
        return cabine;
    }

    /** U: fração das operações na fila (toda a pintura) que já estão em risco de atraso. */
    private double urgenciaGlobal(long agora) {
        List<Tarefa> pendentes = new ArrayList<>();
        for (PostoTrabalho p : postos.values()) pendentes.addAll(p.fila());
        return Sequenciador.urgenciaGlobal(pendentes, agora);
    }

    /** Cria a operação da etapa, já com a marca de urgência se o gestor pediu. */
    private Tarefa tarefa(OrdemPintura ordem, int etapa, long liberacao) {
        return ordem.tarefa(etapa, grupoDa(ordem, etapa), liberacao, configuracao.curaMin())
                .comUrgencia(urgentes.contains(ordem.op()));
    }

    private String grupoDa(OrdemPintura ordem, int etapa) {
        return configuracao.grupoDa(ordem.roteiro().get(etapa).camada());
    }

    private OrdemPintura paraOrdem(MotorPintura m) {
        List<Etapa> roteiro = new ArrayList<>();
        for (OrdemPinturaMsg.Etapa e : m.roteiroEtapas()) {
            roteiro.add(new Etapa(Camada.valueOf(e.camada()), e.tinta(), e.tempoPadraoMin()));
        }
        return new OrdemPintura(m.getOp(), m.getProduto(), relogio.paraMinuto(m.getBipadoEm()),
                relogio.paraMinuto(m.getDataEntrega()), roteiro);
    }

    private static List<String> nomes(java.util.Set<Camada> camadas) {
        return camadas.stream().sorted().map(Camada::name).toList();
    }

    private static String descreverPrazo(Tarefa t, long agora) {
        double dias = t.diasAtrasoMotor(agora);
        return dias > 0 ? String.format(Locale.ROOT, "%.1f d de atraso", dias)
                : String.format(Locale.ROOT, "vence em %.1f d", -dias);
    }

    private void atualizar(String op, java.util.function.Consumer<MotorPintura> alteracao) {
        repositorio.findById(op).ifPresent(m -> {
            alteracao.accept(m);
            repositorio.save(m);
        });
    }
}
