package br.sgct.gateway.config;

import br.sgct.common.seguranca.FiltroChaveApi;
import br.sgct.common.seguranca.RegrasAcesso;
import jakarta.servlet.Filter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bipagem aceita a chave do OPERADOR (ou do gestor); o ERP simulado (demo) só a do GESTOR.
 *
 * <p>As chaves vêm de variáveis de ambiente ({@code SGCT_CHAVE_GESTOR}, {@code SGCT_CHAVE_OPERADOR}),
 * nunca do código. No Kubernetes elas ficam num Secret.
 */
@Configuration
public class SegurancaConfig {

    private static final Logger log = LoggerFactory.getLogger(SegurancaConfig.class);

    @Bean
    Filter filtroChaveApi(@Value("${sgct.seguranca.chave-gestor:}") String gestor,
                          @Value("${sgct.seguranca.chave-operador:}") String operador,
                          @Value("${sgct.seguranca.origens:http://localhost:8084,http://127.0.0.1:8084}") String[] origens) {
        RegrasAcesso regras = new RegrasAcesso()
                .exigir("/api/bipagem", operador, gestor)
                .exigir("/api/", gestor);
        if (regras.algumaDesligada()) {
            log.warn("Chave de API não configurada: comandos SEM proteção (use só em desenvolvimento)");
        }
        return new FiltroChaveApi(regras, java.util.List.of(origens));
    }
}
