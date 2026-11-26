package br.sgct.gateway.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Libera o painel e a tela de bipagem (servidos em outra porta) para chamar a API do Gateway.
 *
 * <p>Fica separado do {@link GatewayConfig} de propósito: o {@code @WebMvcTest} carrega toda classe
 * que implementa {@code WebMvcConfigurer}; se ela também criasse os beans de negócio, o teste da
 * camada web precisaria do {@code ErpProperties}, que não é carregado nesse tipo de teste.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins("*").allowedMethods("GET", "POST");
    }
}
