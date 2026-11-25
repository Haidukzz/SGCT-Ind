package br.sgct.engine.config;

import br.sgct.core.modelo.CalendarioTurnos;
import br.sgct.core.sequenciamento.AnaliseTroca;
import br.sgct.core.sequenciamento.Sequenciador;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Expõe as classes do núcleo (Java puro) como beans do Spring. */
@Configuration
public class NucleoConfig {

    /** Layout FICTÍCIO do setor de pintura (o mesmo usado pelo Gateway). */
    @Bean
    ConfiguracaoFabrica configuracaoFabrica() {
        return ConfiguracaoFabrica.demonstracao();
    }

    /** Pausas fixas do dia (café, almoço, troca de turno): nenhuma cabine começa camada nova. */
    @Bean
    CalendarioTurnos calendarioTurnos(EngineProperties props) {
        return CalendarioTurnos.de(props.pausas());
    }

    @Bean
    Sequenciador sequenciador(EngineProperties props) {
        return new Sequenciador(props.regraInicial().criar(), props.analiseTroca() ? new AnaliseTroca() : null);
    }
}
