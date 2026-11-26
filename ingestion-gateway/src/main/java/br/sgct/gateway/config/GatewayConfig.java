package br.sgct.gateway.config;

import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.servico.InterpretadorOrdem;
import br.sgct.gateway.servico.ValidadorMotor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Beans de negócio do Gateway. O CORS fica em {@link CorsConfig}: assim os testes da camada web
 * ({@code @WebMvcTest}), que carregam só a parte web, não precisam destes beans.
 */
@Configuration
public class GatewayConfig {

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
}
