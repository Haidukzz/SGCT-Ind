package br.sgct.engine.kafka;

import br.sgct.common.Topicos;
import br.sgct.common.TransbordoMsg;
import br.sgct.engine.servico.MotorSequenciamento;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consome os comandos de transbordo decididos pelo Dynamic Load Balancer Worker. */
@Component
public class TransbordosListener {

    private static final Logger log = LoggerFactory.getLogger(TransbordosListener.class);

    private final MotorSequenciamento motor;
    private final ObjectMapper json;

    public TransbordosListener(MotorSequenciamento motor, ObjectMapper json) {
        this.motor = motor;
        this.json = json;
    }

    @KafkaListener(topics = Topicos.TRANSBORDOS, groupId = "core-scheduling-engine")
    public void aoReceber(String mensagem) {
        try {
            motor.aplicarTransbordo(json.readValue(mensagem, TransbordoMsg.class));
        } catch (Exception e) {
            log.error("Comando de transbordo inválido descartado: {}", mensagem, e);
        }
    }
}
