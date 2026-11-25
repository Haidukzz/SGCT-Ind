package br.sgct.balancer.servico;

import br.sgct.balancer.config.BalanceadorProperties;
import br.sgct.common.DiagnosticoCargaMsg;
import br.sgct.common.EstadoFabricaMsg;
import br.sgct.common.Topicos;
import br.sgct.common.TransbordoMsg;
import br.sgct.core.balanceamento.BalanceadorCarga;
import br.sgct.core.balanceamento.DiagnosticoPosto;
import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.balanceamento.Transbordo;
import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lógica do Worker: reconstrói as cabines a partir da fotografia, roda o
 * {@link BalanceadorCarga} (scheduling-core) sobre essa CÓPIA e publica:
 * <ul>
 *   <li>o diagnóstico (μ, σ, L_crit de cada posto) → painel;</li>
 *   <li>os transbordos decididos → Engine, que valida e aplica.</li>
 * </ul>
 */
@Service
public class ServicoBalanceamento {

    private static final Logger log = LoggerFactory.getLogger(ServicoBalanceamento.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final Duration cooldown;
    private final Map<String, Instant> ultimoMovimento = new ConcurrentHashMap<>();

    private volatile ParametrosBalanceamento parametros;
    private volatile DiagnosticoCargaMsg ultimoDiagnostico;

    public ServicoBalanceamento(KafkaTemplate<String, String> kafka, ObjectMapper json, BalanceadorProperties props) {
        this.kafka = kafka;
        this.json = json;
        this.cooldown = Duration.ofSeconds(props.cooldownSegundos());
        this.parametros = new ParametrosBalanceamento(props.k(), props.margemMinima(),
                props.maxMovimentos(), props.penalidadeParada());
    }

    public void avaliar(EstadoFabricaMsg estado) {
        long agora = estado.minutoFabrica();
        BalanceadorCarga balanceador = new BalanceadorCarga(parametros);

        // 1) Reconstrói as cabines (cópia) agrupadas por grupo
        MatrizSetup matriz = new MatrizSetup(estado.setupTintaMin(), estado.setupCamadaMin());
        Map<String, List<PostoTrabalho>> porGrupo = new LinkedHashMap<>();
        for (EstadoFabricaMsg.Posto p : estado.postos()) {
            porGrupo.computeIfAbsent(p.grupo(), g -> new ArrayList<>()).add(reconstruir(p, matriz, agora));
        }

        // 2) Diagnóstico ANTES de mover (é o que o painel mostra)
        List<DiagnosticoCargaMsg.Posto> diagnosticos = new ArrayList<>();
        for (Map.Entry<String, List<PostoTrabalho>> g : porGrupo.entrySet()) {
            for (DiagnosticoPosto d : balanceador.diagnosticar(g.getValue(), agora)) {
                diagnosticos.add(new DiagnosticoCargaMsg.Posto(d.postoId(), g.getKey(), d.carga(),
                        d.mediaIrmaos(), d.desvioIrmaos(), d.limiteCritico(), d.limiteInferior(),
                        d.sobrecarregado(), d.subcarregado()));
            }
        }
        ultimoDiagnostico = new DiagnosticoCargaMsg(Instant.now(), parametros.k(), diagnosticos);
        enviar(Topicos.DIAGNOSTICO_CARGA, "fabrica", ultimoDiagnostico);

        // 3) Decide os transbordos e envia como comandos
        Instant agoraReal = Instant.now();
        for (Map.Entry<String, List<PostoTrabalho>> g : porGrupo.entrySet()) {
            for (Transbordo t : balanceador.balancearGrupo(g.getValue(), agora)) {
                Instant anterior = ultimoMovimento.get(t.tarefaId());
                if (anterior != null && anterior.plus(cooldown).isAfter(agoraReal)) {
                    continue;   // essa OP acabou de ser movida; espera o cooldown
                }
                ultimoMovimento.put(t.tarefaId(), agoraReal);
                enviar(Topicos.TRANSBORDOS, t.tarefaId(), new TransbordoMsg(t.tarefaId(), g.getKey(),
                        t.postoOrigem(), t.postoDestino(), t.cargaOrigemAntes(), t.cargaDestinoAntes(),
                        t.limiteCritico(), t.motivo(), agoraReal));
                log.info("Transbordo {}: {} → {} ({})", t.tarefaId(), t.postoOrigem(), t.postoDestino(), t.motivo());
            }
        }
        ultimoMovimento.values().removeIf(i -> i.plus(cooldown).isBefore(agoraReal));
    }

    /**
     * Converte a cabine da mensagem em um objeto do scheduling-core, preservando a ordem
     * da fila, a tinta/camada atual (para calcular setups) e as camadas que ela faz.
     */
    private static PostoTrabalho reconstruir(EstadoFabricaMsg.Posto msg, MatrizSetup matriz, long agora) {
        PostoTrabalho posto = new PostoTrabalho(msg.id(), msg.grupo(), matriz,
                camadas(msg.camadasPrincipais()), camadas(msg.camadasAjuda()));
        posto.setParado(msg.parado());
        posto.definirConfiguracao(msg.tintaAtual(), msg.camadaAtual() == null ? null : Camada.valueOf(msg.camadaAtual()));
        if (msg.emExecucao() != null) {
            EstadoFabricaMsg.Item e = msg.emExecucao();
            posto.restaurarExecucao(tarefa(e, msg.grupo(), e.inicioPrevistoMin()),
                    e.inicioPrevistoMin(), e.fimPrevistoMin() - e.inicioPrevistoMin());
        }
        for (EstadoFabricaMsg.Item i : msg.fila()) {
            posto.adicionar(tarefa(i, msg.grupo(), agora));
        }
        return posto;
    }

    private static Tarefa tarefa(EstadoFabricaMsg.Item i, String grupo, long liberacao) {
        return new Tarefa(i.tarefaId(), i.op(), i.produto(), grupo, Camada.valueOf(i.camada()), i.tinta(),
                i.tempoPadraoMin(), liberacao, i.prazoEtapaMin(), i.entregaMotorMin(), 0, i.urgente());
    }

    private static Set<Camada> camadas(List<String> nomes) {
        Set<Camada> s = java.util.EnumSet.noneOf(Camada.class);
        for (String n : nomes) s.add(Camada.valueOf(n));
        return s;
    }

    private void enviar(String topico, String chave, Object mensagem) {
        try {
            kafka.send(topico, chave, json.writeValueAsString(mensagem));
        } catch (JsonProcessingException e) {
            log.error("Falha ao serializar mensagem para {}", topico, e);
        }
    }

    public ParametrosBalanceamento parametros() {
        return parametros;
    }

    /** Permite ajustar k e os demais parâmetros em tempo de execução (pelo painel). */
    public void atualizarParametros(ParametrosBalanceamento novos) {
        this.parametros = novos;
        log.info("Parâmetros de balanceamento atualizados: {}", novos);
    }

    public DiagnosticoCargaMsg ultimoDiagnostico() {
        return ultimoDiagnostico;
    }
}
