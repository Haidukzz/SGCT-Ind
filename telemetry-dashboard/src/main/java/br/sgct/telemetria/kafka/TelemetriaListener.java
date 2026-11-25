package br.sgct.telemetria.kafka;

import br.sgct.common.Topicos;
import br.sgct.telemetria.websocket.TelemetriaWebSocketHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Faz a ponte Kafka → WebSocket. As mensagens não são desserializadas aqui:
 * o JSON é repassado como veio (menos processamento = menor latência).
 *
 * <p>Cada réplica deste serviço usa um consumer group PRÓPRIO (id aleatório), para
 * que TODAS as réplicas recebam TODAS as mensagens (broadcast). Se usassem o mesmo
 * grupo, o Kafka dividiria as mensagens entre elas e cada painel veria só uma parte.
 */
@Component
public class TelemetriaListener {

    private final TelemetriaWebSocketHandler websocket;

    public TelemetriaListener(TelemetriaWebSocketHandler websocket) {
        this.websocket = websocket;
    }

    @KafkaListener(topics = Topicos.ESTADO_FABRICA, groupId = "${sgct.telemetria.consumer-group}")
    public void estado(String json) {
        websocket.transmitir("ESTADO", json, true);
    }

    @KafkaListener(topics = Topicos.DIAGNOSTICO_CARGA, groupId = "${sgct.telemetria.consumer-group}")
    public void diagnostico(String json) {
        websocket.transmitir("DIAGNOSTICO", json, true);
    }

    @KafkaListener(topics = Topicos.TRANSBORDOS, groupId = "${sgct.telemetria.consumer-group}")
    public void transbordo(String json) {
        websocket.transmitir("TRANSBORDO", json, false);
    }

    @KafkaListener(topics = Topicos.EVENTOS, groupId = "${sgct.telemetria.consumer-group}")
    public void evento(String json) {
        websocket.transmitir("EVENTO", json, false);
    }
}
