package br.sgct.engine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * (b) Core Scheduling Engine.
 *
 * <p>Responsabilidades:
 * <ol>
 *   <li>consumir os motores bipados do tópico {@code sgct.ops-recebidas};</li>
 *   <li>manter EM MEMÓRIA as filas das 4 cabines e sequenciá-las (dias de atraso + análise de troca);</li>
 *   <li>encaminhar cada motor pelas camadas do roteiro (com cura entre elas) e persistir o status;</li>
 *   <li>publicar a matriz de alocação no tópico {@code sgct.estado-fabrica};</li>
 *   <li>aplicar os comandos de transbordo vindos do Load Balancer Worker.</li>
 * </ol>
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class CoreSchedulingEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreSchedulingEngineApplication.class, args);
    }
}
