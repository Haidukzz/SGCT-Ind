package br.sgct.balancer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * (c) Dynamic Load Balancer Worker.
 *
 * <p>Escuta a "fotografia" do chão de fábrica publicada pelo Engine, aplica o
 * gatilho de transbordo (L_i > μ + kσ) e publica comandos de transbordo.
 * Não altera o estado diretamente: quem aplica é o Engine (único dono das filas).
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class LoadBalancerWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoadBalancerWorkerApplication.class, args);
    }
}
