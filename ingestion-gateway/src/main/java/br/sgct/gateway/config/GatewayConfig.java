package br.sgct.gateway.config;

import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.servico.InterpretadorOrdem;
import br.sgct.gateway.servico.ValidadorMotor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class GatewayConfig implements WebMvcConfigurer {

    /** Layout FICTÍCIO do setor de pintura (catálogo de tintas usado na validação). */
    @Bean
    ConfiguracaoFabrica configuracaoFabrica() {
        return ConfiguracaoFabrica.demonstracao();
    }

    /** Quais operações do ERP são camadas de pintura e de qual característica sai a tinta (application.yml). */
    @Bean
    InterpretadorOrdem interpretadorOrdem(ConfiguracaoFabrica configuracao, ErpProperties props) {
        return new InterpretadorOrdem(configuracao, props.regras(), java.time.ZoneId.of(props.fuso()));
    }

    @Bean
    ValidadorMotor validadorMotor(ConfiguracaoFabrica configuracao) {
        return new ValidadorMotor(configuracao);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**").allowedOrigins("*").allowedMethods("GET", "POST");
    }
}
