package br.sgct.core.modelo;

/**
 * Camadas de pintura de um motor, na ordem em que são aplicadas.
 * Cada motor tem um roteiro com um subconjunto delas, sempre nesta ordem:
 * só ACABAMENTO; INTERMEDIARIO + ACABAMENTO; ou ZINCO + INTERMEDIARIO + ACABAMENTO.
 */
public enum Camada {
    ZINCO("Zinco"),
    INTERMEDIARIO("Intermediário"),
    ACABAMENTO("Acabamento");

    private final String descricao;

    Camada(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }

    /** Camadas "de fundo" (mais simples), feitas pelas cabines dos operadores mais novos. */
    public boolean fundo() {
        return this != ACABAMENTO;
    }
}
