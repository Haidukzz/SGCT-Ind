package br.sgct.engine.servico;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.common.Topicos;
import br.sgct.core.modelo.CalendarioTurnos;
import br.sgct.core.regras.TipoRegra;
import br.sgct.core.sequenciamento.AnaliseTroca;
import br.sgct.core.sequenciamento.Sequenciador;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.engine.config.EngineProperties;
import br.sgct.engine.config.ModoRelogio;
import br.sgct.engine.dominio.MotorPinturaRepository;
import br.sgct.engine.dominio.RegistroEtapaRepository;
import br.sgct.engine.dominio.RegistroTransbordoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Botão "Avançar tempo" da demonstração, testado sem Spring, banco nem Kafka:
 * o núcleo é real e só a infraestrutura (repositórios e Kafka) é substituída por mocks.
 */
class AvancoTempoTest {

    private RelogioFabrica relogio;
    private PublicadorKafka publicador;
    private RegistroEtapaRepository etapas;
    private MotorSequenciamento motor;

    @BeforeEach
    void preparar() {
        relogio = new RelogioFabrica(Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC));
        publicador = mock(PublicadorKafka.class);
        etapas = mock(RegistroEtapaRepository.class);
        EngineProperties props = new EngineProperties(5, 5000, TipoRegra.PJ, true, "", ModoRelogio.REAL);
        motor = new MotorSequenciamento(ConfiguracaoFabrica.demonstracao(),
                new Sequenciador(TipoRegra.PJ.criar(), new AnaliseTroca()), relogio, publicador,
                mock(MotorPinturaRepository.class), etapas, mock(RegistroTransbordoRepository.class),
                props, CalendarioTurnos.de(""));
    }

    @Test
    void avancarAdiantaORelogioEAsCabinesTerminamAsCamadas() {
        motor.receberMotor(new OrdemPinturaMsg("OP-AVANCO-1", "MOT-1",
                List.of(new OrdemPinturaMsg.Etapa("INTERMEDIARIO", "INT-CINZA", 60),
                        new OrdemPinturaMsg.Etapa("ACABAMENTO", "5001", 50)),
                relogio.agora().plus(Duration.ofHours(8)), relogio.agora(), "TESTE"));
        long antes = relogio.minutoAtual();

        long depois = motor.avancarTempo(240);

        assertEquals(antes + 240, depois);
        assertEquals(depois, relogio.minutoAtual());
        verify(etapas, atLeastOnce()).save(any());                       // alguma camada foi concluída
        verify(publicador, atLeastOnce()).publicar(eq(Topicos.ESTADO_FABRICA), eq("fabrica"), any());
    }

    @Test
    void avancoForaDoLimiteERecusado() {
        assertThrows(IllegalArgumentException.class, () -> motor.avancarTempo(0));
        assertThrows(IllegalArgumentException.class, () -> motor.avancarTempo(MotorSequenciamento.MAX_AVANCO_MIN + 1));
    }

    @Test
    void cicloNormalNoModoRealNaoVoltaORelogio() {
        motor.avancarTempo(30);
        long adiantado = relogio.minutoAtual();
        motor.executarCiclo();
        assertEquals(adiantado, relogio.minutoAtual(), "depois do avanço o relógio segue dali, sem voltar");
    }
}
