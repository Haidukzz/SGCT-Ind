package br.sgct.gateway.servico;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.common.Topicos;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publica os motores bipados no Kafka. A chave é a OP: todas as mensagens do mesmo motor
 * caem na mesma partição (ordem garantida).
 */
@Component
public class PublicadorOrdens {

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;

    public PublicadorOrdens(KafkaTemplate<String, String> kafka, ObjectMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    public void publicar(OrdemPinturaMsg ordem) {
        try {
            kafka.send(Topicos.OPS_RECEBIDAS, ordem.op(), json.writeValueAsString(ordem));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar OP " + ordem.op(), e);
        }
    }
}
