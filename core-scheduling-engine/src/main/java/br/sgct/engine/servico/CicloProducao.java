package br.sgct.engine.servico;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Dispara o ciclo do motor periodicamente (padrão: a cada 5 segundos). No modo REAL o ciclo só
 * alinha o relógio com o horário de Brasília, então a TV vira o minuto com no máximo 5 s de atraso.
 */
@Component
public class CicloProducao {

    private final MotorSequenciamento motor;

    public CicloProducao(MotorSequenciamento motor) {
        this.motor = motor;
    }

    @Scheduled(fixedRateString = "${sgct.engine.intervalo-tick-ms:5000}", initialDelay = 5000)
    public void executar() {
        motor.executarCiclo();
    }
}
