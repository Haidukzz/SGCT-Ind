package br.sgct.telemetria.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Informa ao painel (JavaScript) os endereços das APIs dos outros serviços. */
@RestController
public class ConfigController {

    @Value("${sgct.urls.gateway}")
    private String gateway;

    @Value("${sgct.urls.engine}")
    private String engine;

    @Value("${sgct.urls.balancer}")
    private String balancer;

    @GetMapping("/api/config")
    public Map<String, String> config() {
        return Map.of("gateway", gateway, "engine", engine, "balancer", balancer);
    }
}
