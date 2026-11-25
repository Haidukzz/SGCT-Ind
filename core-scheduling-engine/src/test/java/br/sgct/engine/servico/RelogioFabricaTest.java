package br.sgct.engine.servico;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** O relógio da fábrica segue o horário de Brasília, qualquer que seja o fuso do servidor. */
class RelogioFabricaTest {

    /** Relógio que dá para adiantar no teste. */
    static final class RelogioControlado extends Clock {
        Instant agora;
        RelogioControlado(Instant agora) { this.agora = agora; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }

    @Test
    void minutoZeroEhAMeiaNoiteDeBrasiliaMesmoComServidorEmUtc() {
        // 21/11/2026 02:30 UTC = 20/11/2026 23:30 em Brasília (UTC-3)
        var relogio = new RelogioFabrica(new RelogioControlado(Instant.parse("2026-11-21T02:30:00Z")));
        assertEquals(23L * 60 + 30, relogio.minutoAtual(), "deveria estar às 23:30 do dia 0");
        assertEquals(Instant.parse("2026-11-20T03:00:00Z"), relogio.instante(0), "minuto zero = 00:00 de Brasília");
    }

    @Test
    void modoRealAcompanhaOHorarioEViraODia() {
        var clock = new RelogioControlado(Instant.parse("2026-11-21T02:30:00Z"));
        var relogio = new RelogioFabrica(clock);
        clock.agora = clock.agora.plus(Duration.ofMinutes(45));      // 00:15 do dia seguinte em Brasília
        long agora = relogio.sincronizar();
        assertEquals(1440L + 15, agora);
        assertEquals(1L, relogio.dia(agora), "passou da meia-noite de Brasília: dia 1");
        assertEquals(Instant.parse("2026-11-21T03:15:00Z"), relogio.agora());
    }

    @Test
    void modoRealNuncaVoltaParaTras() {
        var clock = new RelogioControlado(Instant.parse("2026-11-21T15:00:00Z"));
        var relogio = new RelogioFabrica(clock);
        long antes = relogio.sincronizar();
        clock.agora = clock.agora.minus(Duration.ofMinutes(5));      // ajuste de NTP para trás
        assertEquals(antes, relogio.sincronizar());
    }

    @Test
    void modoAceleradoAvancaPorCiclo() {
        var relogio = new RelogioFabrica(new RelogioControlado(Instant.parse("2026-11-21T15:00:00Z")));
        long antes = relogio.minutoAtual();
        assertEquals(antes + 5, relogio.avancar(5));
    }
}
