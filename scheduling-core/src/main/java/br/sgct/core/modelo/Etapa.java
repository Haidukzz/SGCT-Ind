package br.sgct.core.modelo;

import java.util.Objects;

/**
 * Uma etapa do roteiro de pintura de um motor.
 *
 * @param camada      ZINCO, INTERMEDIARIO ou ACABAMENTO
 * @param tinta       código da tinta (ex.: "5001", "ZN-01")
 * @param tempoPadrao tempo padrão de pintura da camada (min, sem setup)
 */
public record Etapa(Camada camada, String tinta, long tempoPadrao) {
    public Etapa {
        Objects.requireNonNull(camada, "camada");
        Objects.requireNonNull(tinta, "tinta");
        if (tempoPadrao <= 0) throw new IllegalArgumentException("tempoPadrao deve ser positivo");
    }
}
