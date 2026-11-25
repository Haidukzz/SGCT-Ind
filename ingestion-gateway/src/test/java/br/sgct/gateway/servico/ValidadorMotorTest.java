package br.sgct.gateway.servico;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.erp.DadosMotorErp;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidadorMotorTest {

    private static final Instant AGORA = Instant.parse("2026-11-30T10:00:00Z");
    private final ValidadorMotor validador = new ValidadorMotor(ConfiguracaoFabrica.demonstracao());

    private static DadosMotorErp motor(List<DadosMotorErp.Camada> roteiro) {
        return new DadosMotorErp("op-123", "mot-a1", AGORA.plusSeconds(3600 * 8), roteiro);
    }

    @Test
    void normalizaOCodigoLidoNoQr() {
        assertEquals("OP-123", ValidadorMotor.normalizarCodigo(" op-123 \n"));
        assertEquals("OP-123", ValidadorMotor.normalizarCodigo("https://erp.exemplo/motor/OP-123"));
        assertEquals("OP-123", ValidadorMotor.normalizarCodigo("op=op-123"));
    }

    @Test
    void montaAMensagemComORoteiro() {
        OrdemPinturaMsg msg = validador.validar(motor(List.of(
                new DadosMotorErp.Camada("intermediario", "int-cinza", 50),
                new DadosMotorErp.Camada("ACABAMENTO", "5001", 45))), AGORA, "ERP");
        assertEquals("OP-123", msg.op());
        assertEquals(2, msg.roteiro().size());
        assertEquals("INTERMEDIARIO", msg.roteiro().get(0).camada());
        assertEquals("INT-CINZA", msg.roteiro().get(0).tinta());
    }

    @Test
    void rejeitaTintaQueNaoEhDaquelaCamada() {
        assertThrows(MotorInvalidoException.class, () -> validador.validar(motor(List.of(
                new DadosMotorErp.Camada("ACABAMENTO", "ZN-01", 45))), AGORA, "ERP"));
    }

    @Test
    void rejeitaRoteiroForaDeOrdem() {
        assertThrows(MotorInvalidoException.class, () -> validador.validar(motor(List.of(
                new DadosMotorErp.Camada("ACABAMENTO", "5001", 45),
                new DadosMotorErp.Camada("ZINCO", "ZN-01", 40))), AGORA, "ERP"));
    }

    @Test
    void rejeitaMotorSemRoteiro() {
        assertThrows(MotorInvalidoException.class, () -> validador.validar(motor(List.of()), AGORA, "ERP"));
    }
}
