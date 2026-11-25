package br.sgct.engine.config;

import br.sgct.core.regras.TipoRegra;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configurações do Engine (application.yml, prefixo {@code sgct.engine}).
 *
 * @param minutosPorTick   minutos de fábrica por ciclo (só no modo ACELERADO)
 * @param intervaloTickMs  intervalo real entre ciclos, em milissegundos
 * @param regraInicial     regra de prioridade ao iniciar (FIFO, MANUAL, SPT, EDD, PJ ou ATCS)
 * @param analiseTroca     liga a análise "compensa trocar a tinta agora?"
 * @param pausas           pausas fixas do dia, "HH:mm-HH:mm,..." (vazio = sem pausas)
 * @param modoRelogio      REAL (horário de Brasília, padrão) ou ACELERADO (demonstração)
 */
@ConfigurationProperties(prefix = "sgct.engine")
public record EngineProperties(@DefaultValue("5") long minutosPorTick,
                               @DefaultValue("5000") long intervaloTickMs,
                               @DefaultValue("PJ") TipoRegra regraInicial,
                               @DefaultValue("true") boolean analiseTroca,
                               @DefaultValue("") String pausas,
                               @DefaultValue("REAL") ModoRelogio modoRelogio) {
}
