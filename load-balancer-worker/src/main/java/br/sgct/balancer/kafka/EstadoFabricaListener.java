package br.sgct.balancer.kafka;

import br.sgct.balancer.servico.ServicoBalanceamento;
import br.sgct.common.EstadoFabricaMsg;
import br.sgct.common.Topicos;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Recebe a fotografia do chão de fábrica a cada ciclo do Engine. */
@Component
public class EstadoFabricaListener {

    private static final Logger log = LoggerFactory.getLogger(EstadoFabricaListener.class);

    private final ServicoBalanceamento servico;
    private final ObjectMapper json;

    public EstadoFabricaListener(ServicoBalanceamento servico, ObjectMapper json) {
        this.servico = servico;
        this.json = json;
    }

    // auto.offset.reset=latest: fotografias antigas não interessam, só a mais recente.
    @KafkaListener(topics = Topicos.ESTADO_FABRICA, groupId = "load-balancer-worker",
            properties = "auto.offset.reset=latest")
    public void aoReceber(String mensagem) {
        try {
            servico.avaliar(json.readValue(mensagem, EstadoFabricaMsg.class));
        } catch (Exception e) {
            log.error("Falha ao avaliar estado da fábrica", e);
        }
    }
}
