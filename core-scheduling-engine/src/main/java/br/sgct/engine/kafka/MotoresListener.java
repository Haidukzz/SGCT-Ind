package br.sgct.engine.kafka;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.common.Topicos;
import br.sgct.engine.servico.MotorSequenciamento;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consome os motores bipados publicados pelo Ingestion Gateway. */
@Component
public class MotoresListener {

    private static final Logger log = LoggerFactory.getLogger(MotoresListener.class);

    private final MotorSequenciamento motor;
    private final ObjectMapper json;

    public MotoresListener(MotorSequenciamento motor, ObjectMapper json) {
        this.motor = motor;
        this.json = json;
    }

    @KafkaListener(topics = Topicos.OPS_RECEBIDAS, groupId = "core-scheduling-engine")
    public void aoReceber(String mensagem) {
        try {
            motor.receberMotor(json.readValue(mensagem, OrdemPinturaMsg.class));
        } catch (Exception e) {
            // Mensagem inválida não deve travar o consumo do tópico.
            log.error("Mensagem de motor inválida descartada: {}", mensagem, e);
        }
    }
}
