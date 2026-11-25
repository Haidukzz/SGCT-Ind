package br.sgct.telemetria;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * (d) Telemetry Dashboard Service.
 *
 * <p>Consome os tópicos de estado, diagnóstico, transbordos e eventos e repassa
 * cada mensagem, com baixa latência, aos navegadores conectados via WebSocket.
 * Também serve o painel web (arquivos em resources/static).
 */
@SpringBootApplication
public class TelemetryDashboardApplication {

    public static void main(String[] args) {
        SpringApplication.run(TelemetryDashboardApplication.class, args);
    }
}
