package br.sgct.engine.config;

import br.sgct.common.Topicos;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Cria os tópicos no Kafka ao subir (o KafkaAdmin do Spring faz isso a partir destes beans).
 *
 * <p>Estado e transbordos usam 1 partição para preservar a ORDEM das mensagens
 * (o Kafka só garante ordem dentro de uma partição).
 */
@Configuration
public class KafkaTopicosConfig {

    @Bean
    NewTopic opsRecebidas() {
        return TopicBuilder.name(Topicos.OPS_RECEBIDAS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic estadoFabrica() {
        return TopicBuilder.name(Topicos.ESTADO_FABRICA).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic transbordos() {
        return TopicBuilder.name(Topicos.TRANSBORDOS).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic diagnosticoCarga() {
        return TopicBuilder.name(Topicos.DIAGNOSTICO_CARGA).partitions(1).replicas(1).build();
    }

    @Bean
    NewTopic eventos() {
        return TopicBuilder.name(Topicos.EVENTOS).partitions(1).replicas(1).build();
    }
}
