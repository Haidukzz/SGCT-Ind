package br.sgct.balancer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Parâmetros do gatilho de transbordo (prefixo {@code sgct.balanceamento}).
 *
 * @param k                 múltiplo do desvio padrão (L_crit = μ + k·σ)
 * @param margemMinima      diferença mínima (min) em relação à média para agir
 * @param maxMovimentos     máximo de transbordos por avaliação
 * @param penalidadeParada  duração esperada de uma parada (min), somada à carga de posto parado
 * @param cooldownSegundos  tempo mínimo antes de mover a mesma OP de novo (evita "pingue-pongue")
 */
@ConfigurationProperties(prefix = "sgct.balanceamento")
public record BalanceadorProperties(@DefaultValue("1.0") double k,
                                    @DefaultValue("30") long margemMinima,
                                    @DefaultValue("20") int maxMovimentos,
                                    @DefaultValue("150") long penalidadeParada,
                                    @DefaultValue("20") long cooldownSegundos) {
}
