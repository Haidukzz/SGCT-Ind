package br.sgct.core.modelo;

import br.sgct.core.simulacao.GeradorDadosSinteticos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalendarioTurnosTest {

    private final CalendarioTurnos cal = CalendarioTurnos.de("09:00-09:15, 12:00-13:00");

    @Test
    void reconhecePausasEmQualquerDia() {
        assertTrue(cal.emPausa(9 * 60));                       // 09:00 do dia 0
        assertFalse(cal.emPausa(9 * 60 + 15));                 // 09:15: a pausa já acabou (intervalo aberto no fim)
        assertTrue(cal.emPausa(1440 + 12 * 60 + 30));          // 12:30 do dia 1
        assertFalse(cal.emPausa(1440 + 8 * 60));
    }

    @Test
    void fimDaPausaNoMesmoDia() {
        assertEquals(1440 + 13 * 60, cal.fimDaPausa(1440 + 12 * 60 + 10));
        assertEquals(500, cal.fimDaPausa(500));                // fora de pausa: devolve o próprio minuto
    }

    @Test
    void textoVazioSignificaSemPausas() {
        assertFalse(CalendarioTurnos.de("").emPausa(12 * 60));
        assertEquals("sem pausas", CalendarioTurnos.de(null).descrever());
        assertEquals("09:00–09:15, 12:00–13:00", cal.descrever());
    }

    @Test
    void viraParadasDeTodasAsCabinesNaSimulacao() {
        var paradas = GeradorDadosSinteticos.paradasDoCalendario(cal, List.of("C1", "C2"), 0, 2 * 1440);
        assertEquals(2 * 2 * 2, paradas.size());               // 2 dias × 2 pausas × 2 cabines
        assertEquals(12 * 60, paradas.get(2).inicio());
        assertEquals(60, paradas.get(2).duracao());
    }
}
