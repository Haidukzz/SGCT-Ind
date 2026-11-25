package br.sgct.core.simulacao;

import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.modelo.Camada;
import br.sgct.core.simulacao.GeradorDadosSinteticos.MotorSintetico;
import br.sgct.core.simulacao.GeradorDadosSinteticos.Parada;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimuladorFabricaTest {

    private final ConfiguracaoFabrica config = ConfiguracaoFabrica.demonstracao();

    @Test
    void geradorEhReprodutivelEOsRoteirosTerminamNoAcabamento() {
        List<MotorSintetico> a = new GeradorDadosSinteticos(7).gerarMotores(80, config, 50, 0);
        List<MotorSintetico> b = new GeradorDadosSinteticos(7).gerarMotores(80, config, 50, 0);
        assertEquals(a, b);
        for (MotorSintetico m : a) {
            List<?> r = m.ordem().roteiro();
            assertEquals(Camada.ACABAMENTO, m.ordem().roteiro().get(r.size() - 1).camada());
        }
    }

    @Test
    void motoresChegamSoNoTurnoEOPrazoEhOFimDoUltimoTurnoDoDia() {
        for (MotorSintetico m : new GeradorDadosSinteticos(3).gerarMotores(500, config, 50, 0)) {
            long horaChegada = Math.floorMod(m.ordem().chegada(), 1440);
            assertTrue(horaChegada >= config.inicioTurno() && horaChegada <= config.fimTurno(), "chegada fora do turno");
            assertEquals(config.fimTurno(), Math.floorMod(m.ordem().entrega(), 1440), "prazo = fim da ordem (fim do dia)");
        }
    }

    @Test
    void comPulmaoCheioOMotorEsperaForaMasNenhumSePerde() {
        // demanda bem acima da capacidade do Manual: o pulmão de 40 lota
        GeradorDadosSinteticos g = new GeradorDadosSinteticos(5);
        List<MotorSintetico> motores = g.gerarMotores(600, config, 110, 0);
        List<Parada> paradas = GeradorDadosSinteticos.paradasDoCalendario(config.foraDoTurno(),
                config.criarPostos().stream().map(br.sgct.core.modelo.PostoTrabalho::id).toList(), 0, 30 * 1440);
        ResultadoSimulacao r = new SimuladorFabrica(config, ParametrosBalanceamento.padrao())
                .executar(Cenario.MANUAL, motores, paradas);
        assertEquals(600, r.motores());
        assertTrue(r.bloqueadosPulmao() > 0, "deveria haver motores esperando fora");
        assertTrue(r.wipMedio() <= config.capacidadePulmao(), "o pulmão nunca passa de 40");
    }

    @Test
    void todosOsMotoresSaoConcluidosEmTodosOsCenarios() {
        GeradorDadosSinteticos g = new GeradorDadosSinteticos(1);
        List<MotorSintetico> motores = g.gerarMotores(300, config, 50, 0);
        List<Parada> paradas = g.gerarParadas(config.criarPostos(), 0,
                motores.get(motores.size() - 1).ordem().chegada(), 2400);
        SimuladorFabrica sim = new SimuladorFabrica(config, ParametrosBalanceamento.padrao());

        for (Cenario c : Cenario.padrao()) {
            ResultadoSimulacao r = sim.executar(c, motores, paradas);
            assertEquals(300, r.motores(), c.nome());
            assertTrue(r.otd() >= 0 && r.otd() <= 1, c.nome());
        }
    }

    @Test
    void sgctIndMelhoraEmRelacaoAoManual() {
        ValidacaoComparativa.Parametros p = ValidacaoComparativa.Parametros.padrao().com(600, 42, 5);
        List<Cenario> cenarios = List.of(Cenario.MANUAL, Cenario.SGCT_IND);
        ValidacaoComparativa.Relatorio rel = new ValidacaoComparativa(config, ParametrosBalanceamento.padrao())
                .executar(p, cenarios);
        ValidacaoComparativa.ResumoCenario sgct = rel.cenarios().get(1);
        assertTrue(sgct.ganhoOtdPontos() > 0, "OTD deveria subir");
        assertTrue(sgct.reducaoCustoPct() > 0, "custo evitável deveria cair");
        assertTrue(sgct.reducaoLeadPct() > 0, "atrasados deveriam sair mais rápido");
        assertTrue(sgct.trocasVantajosas() > 0, "a análise de troca deveria agir");
    }
}
