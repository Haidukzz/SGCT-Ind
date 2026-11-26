package br.sgct.engine.config;

import br.sgct.common.EstadoFabricaMsg;
import br.sgct.engine.servico.MotorSequenciamento;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.stereotype.Component;

import java.util.function.ToDoubleFunction;

/**
 * Métricas do processo de pintura, expostas em {@code /actuator/prometheus} para o Prometheus
 * e o painel do Grafana (pasta {@code observabilidade/}).
 *
 * <p>São "gauges": a cada coleta (15 s), o Prometheus lê o valor atual direto do estado do Engine.
 * Assim o monitoramento mostra a fábrica (pulmão, atrasados, trocas de tinta), não só a JVM.
 *
 * <p>É um {@link MeterBinder}: o Spring Boot chama {@link #bindTo} quando o módulo de métricas
 * está ativo. Em testes sem métricas (ex.: {@code @WebMvcTest}) nada é registrado.
 */
@Component
public class MetricasFabrica implements MeterBinder {

    private final MotorSequenciamento motor;

    public MetricasFabrica(MotorSequenciamento motor) {
        this.motor = motor;
    }

    @Override
    public void bindTo(MeterRegistry registro) {
        registrar(registro, motor, "sgct.pulmao.ocupacao", "Motores no setor (esperando, pintando ou em cura)",
                e -> e.indicadores().wip());
        registrar(registro, motor, "sgct.pulmao.capacidade", "Capacidade do pulmão",
                EstadoFabricaMsg::capacidadePulmao);
        registrar(registro, motor, "sgct.motores.atrasados", "Motores atrasados no setor agora",
                e -> e.indicadores().atrasadosAgora());
        registrar(registro, motor, "sgct.motores.em.cura", "Motores esperando a cura entre camadas",
                e -> e.indicadores().emCura());
        registrar(registro, motor, "sgct.motores.concluidos.hoje", "Motores concluídos hoje",
                e -> e.indicadores().concluidosHoje());
        registrar(registro, motor, "sgct.entregas.no.prazo", "Fração de motores concluídos no prazo (0 a 1)",
                e -> e.indicadores().otd());
        registrar(registro, motor, "sgct.trocas.tinta", "Trocas de tinta desde que o Engine subiu",
                e -> e.indicadores().setups());
        registrar(registro, motor, "sgct.trocas.minutos", "Minutos de cabine gastos em trocas",
                e -> e.indicadores().minutosSetup());
        registrar(registro, motor, "sgct.transbordos", "Motores movidos entre cabines irmãs",
                e -> e.indicadores().transbordos());
        registrar(registro, motor, "sgct.ajudas", "Camadas pintadas por uma cabine da outra dupla",
                e -> e.indicadores().ajudas());
    }

    private static void registrar(MeterRegistry registro, MotorSequenciamento motor, String nome, String descricao,
                                  ToDoubleFunction<EstadoFabricaMsg> valor) {
        Gauge.builder(nome, motor, m -> valor.applyAsDouble(m.estadoAtual()))
                .description(descricao)
                .register(registro);
    }
}
