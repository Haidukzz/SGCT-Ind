package br.sgct.balancer.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Libera o painel (servido em outra porta) para ler e ajustar os parâmetros do balanceamento.
 *
 * <p>Só as origens de {@code sgct.seguranca.origens} (variável {@code SGCT_CORS_ORIGENS}) são aceitas.
 * Liberar {@code *} deixaria qualquer site aberto no navegador da fábrica chamar a API.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] origens;

    public CorsConfig(@Value("${sgct.seguranca.origens:http://localhost:8084,http://127.0.0.1:8084}") String[] origens) {
        this.origens = origens;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins(origens).allowedMethods("GET", "PUT");
    }
}
