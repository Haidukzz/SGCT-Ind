package br.sgct.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * (a) Ingestion Gateway.
 *
 * <p>Porta de entrada dos motores na pintura: o operador bipa o QR code (que traz só a OP),
 * o Gateway consulta o ERP (aqui, o ERP SIMULADO), valida o roteiro de camadas e publica
 * no tópico {@code sgct.ops-recebidas}.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class IngestionGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(IngestionGatewayApplication.class, args);
    }
}
