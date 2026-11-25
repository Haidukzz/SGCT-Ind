package br.sgct.gateway.servico;

import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.erp.DadosMotorErp;
import br.sgct.gateway.erp.OrdemErp;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Ordem do ERP (fictícia) → camadas de pintura que faltam, tinta e prazo. */
class InterpretadorOrdemTest {

    private static final LocalDate DIA_15 = LocalDate.of(2026, 11, 15);
    private static final LocalDate DIA_16 = LocalDate.of(2026, 11, 16);
    private static final LocalDate DIA_17 = LocalDate.of(2026, 11, 17);

    private final InterpretadorOrdem interpretador = new InterpretadorOrdem(ConfiguracaoFabrica.demonstracao(),
            InterpretadorOrdem.regrasPadrao(), ZoneId.of("America/Sao_Paulo"));

    private static OrdemErp.Operacao op(String numero, String texto, LocalDate fim, boolean confirmada) {
        return new OrdemErp.Operacao(numero, texto, fim, confirmada);
    }

    private static OrdemErp ordem(List<OrdemErp.Operacao> ops) {
        return new OrdemErp("OP-1", "MOTOR 30CV 4P", ops,
                Map.of("COR_FUNDO", "ZN-01", "COR_INTERMEDIARIO", "INT-CINZA", "COR_ACABAMENTO", "5001"));
    }

    @Test
    void soAcabamentoQuandoAOrdemSoTemPintarAcabamento() {
        DadosMotorErp d = interpretador.interpretar(ordem(List.of(
                op("0100", "USINAGEM", DIA_15, true),
                op("0200", "PINTAR INTERNO COMPONENTES", DIA_15, true),     // parecido, mas NÃO é camada do motor
                op("0500", "PINTAR ACABAMENTO", DIA_16, false),
                op("0800", "EMBALAGEM", DIA_17, false))));
        assertEquals(1, d.roteiro().size());
        assertEquals("ACABAMENTO", d.roteiro().get(0).camada());
        assertEquals("5001", d.roteiro().get(0).tinta());
        assertEquals(10, d.roteiro().get(0).tempoPadraoMin());              // tempo padrão da cabine
    }

    @Test
    void fundoEhZincoEAsOutrasOperacoesSaoIgnoradas() {
        DadosMotorErp d = interpretador.interpretar(ordem(List.of(
                op("0300", "JATEAMENTO", DIA_15, true),
                op("0500", "Pintar  Fundo", DIA_16, false),                  // maiúsculas e espaços não importam
                op("0505", "EMASSAR MOTOR", DIA_16, false),
                op("0520", "PINTAR ACABAMENTO", DIA_16, false))));
        assertEquals(List.of("ZINCO", "ACABAMENTO"), d.roteiro().stream().map(DadosMotorErp.Camada::camada).toList());
        assertEquals("ZN-01", d.roteiro().get(0).tinta());
        assertEquals(7, d.roteiro().get(0).tempoPadraoMin());
    }

    @Test
    void camadaJaConfirmadaNaoEntraDeNovo() {
        DadosMotorErp d = interpretador.interpretar(ordem(List.of(
                op("0500", "PINTAR FUNDO", DIA_16, true),                     // zinco já pintado
                op("0510", "PINTAR INTERMEDIARIO", DIA_16, false),
                op("0520", "PINTAR ACABAMENTO", DIA_16, false))));
        assertEquals(List.of("INTERMEDIARIO", "ACABAMENTO"),
                d.roteiro().stream().map(DadosMotorErp.Camada::camada).toList());
    }

    @Test
    void prazoEhOFimDaOrdemNoFimDoUltimoTurno() {
        DadosMotorErp d = interpretador.interpretar(ordem(List.of(
                op("0520", "PINTAR ACABAMENTO", DIA_16, false),
                op("0800", "EMBALAGEM", DIA_17, false))));                    // a maior data manda
        // 17/11 às 22:00 em São Paulo (UTC−3) = 18/11 01:00 UTC
        assertEquals(Instant.parse("2026-11-18T01:00:00Z"), d.dataEntrega());
    }

    @Test
    void erroClaroQuandoFaltaACor() {
        OrdemErp semCor = new OrdemErp("OP-2", "MOTOR", List.of(op("0520", "PINTAR ACABAMENTO", DIA_16, false)), Map.of());
        assertThrows(MotorInvalidoException.class, () -> interpretador.interpretar(semCor));
    }

    @Test
    void ordemSemPinturaOuComPinturaTodaConfirmadaEhRecusada() {
        assertThrows(MotorInvalidoException.class, () -> interpretador.interpretar(ordem(List.of(
                op("0100", "USINAGEM", DIA_15, true)))));
        assertThrows(MotorInvalidoException.class, () -> interpretador.interpretar(ordem(List.of(
                op("0520", "PINTAR ACABAMENTO", DIA_16, true)))));
    }
}
