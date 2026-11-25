package br.sgct.engine.servico;

import br.sgct.common.EventoFabricaMsg;
import br.sgct.common.Topicos;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Publica mensagens nos tópicos Kafka.
 *
 * <p>As mensagens são enviadas como texto JSON (String). Assim qualquer serviço
 * (ou ferramenta como o kafka-console-consumer) consegue lê-las, e não é preciso
 * configurar serializadores especiais.
 */
@Component
public class PublicadorKafka {

    private static final Logger log = LoggerFactory.getLogger(PublicadorKafka.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;

    public PublicadorKafka(KafkaTemplate<String, String> kafka, ObjectMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    public void publicar(String topico, String chave, Object mensagem) {
        try {
            kafka.send(topico, chave, json.writeValueAsString(mensagem));
        } catch (JsonProcessingException e) {
            log.error("Falha ao serializar mensagem para {}", topico, e);
        }
    }

    public void evento(String tipo, String postoId, String op, String descricao, Instant instanteFabrica) {
        publicar(Topicos.EVENTOS, postoId,
                new EventoFabricaMsg(tipo, postoId, op, descricao, instanteFabrica));
    }
}
