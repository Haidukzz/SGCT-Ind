package br.sgct.gateway.servico;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.erp.DadosMotorErp;
import br.sgct.gateway.erp.ErpSimulado;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bipagem com o ERP simulado de verdade; só o envio ao Kafka é trocado por uma lista. */
class ServicoBipagemTest {

    private static final Instant BIPADO_EM = Instant.parse("2026-11-30T10:00:00Z");

    private final ConfiguracaoFabrica config = ConfiguracaoFabrica.demonstracao();
    private final InterpretadorOrdem interpretador = new InterpretadorOrdem(config, InterpretadorOrdem.regrasPadrao(),
            java.time.ZoneId.of("America/Sao_Paulo"));
    private final ErpSimulado erp = new ErpSimulado(config, interpretador);
    private final List<OrdemPinturaMsg> enviados = new ArrayList<>();
    private final ServicoBipagem servico = new ServicoBipagem(erp, interpretador, new ValidadorMotor(config),
            new PublicadorOrdens(null, null) {
                @Override
                public void publicar(OrdemPinturaMsg ordem) {
                    enviados.add(ordem);
                }
            });

    private void cadastrar(String op) {
        erp.cadastrar(new DadosMotorErp(op, "MOT-A", BIPADO_EM.plusSeconds(8 * 3600),
                List.of(new DadosMotorErp.Camada("ACABAMENTO", "5001", 50))));
    }

    @Test
    void bipagemNormalVaiDiretoParaAFila() {
        cadastrar("OP-1");
        ResultadoBipagem r = servico.bipar(" op-1 ", BIPADO_EM);
        assertEquals(ResultadoBipagem.Situacao.ENVIADO, r.situacao());
        assertEquals(1, enviados.size());
        assertThrows(MotorJaBipadoException.class, () -> servico.bipar("OP-1", BIPADO_EM));
    }

    @Test
    void comErpForaDoArABipagemFicaGuardadaENaoSePerde() {
        cadastrar("OP-1");
        cadastrar("OP-2");
        erp.simularQueda(true);

        assertEquals(ResultadoBipagem.Situacao.PENDENTE_ERP, servico.bipar("OP-1", BIPADO_EM).situacao());
        assertEquals(ResultadoBipagem.Situacao.PENDENTE_ERP, servico.bipar("OP-2", BIPADO_EM).situacao());
        servico.bipar("OP-1", BIPADO_EM.plusSeconds(60));            // operador bipou de novo: não duplica
        assertEquals(List.of("OP-1", "OP-2"), servico.pendentes());
        assertEquals(0, servico.reprocessarPendentes(), "ERP ainda fora do ar");
        assertTrue(enviados.isEmpty());

        erp.simularQueda(false);
        assertEquals(2, servico.reprocessarPendentes());
        assertTrue(servico.pendentes().isEmpty());
        assertEquals(BIPADO_EM, enviados.get(0).bipadoEm(), "vale o horário da PRIMEIRA bipagem, não o do reenvio");
    }

    @Test
    void pendenteQueNaoExisteNoErpEhDescartado() {
        erp.simularQueda(true);
        servico.bipar("OP-FANTASMA", BIPADO_EM);
        erp.simularQueda(false);
        assertEquals(0, servico.reprocessarPendentes());
        assertTrue(servico.pendentes().isEmpty());
    }

    @Test
    void motorInexistenteComErpNoArDa404() {
        assertThrows(MotorNaoEncontradoException.class, () -> servico.bipar("OP-XYZ", BIPADO_EM));
    }
}
