package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * Regra de despacho (dispatching rule): define a ordem em que as OPs de uma
 * fila serão executadas.
 *
 * <p>Convenção usada em todo o projeto: <b>quanto MENOR o valor, MAIS
 * prioritária é a OP</b> (ela vai para a frente da fila).
 *
 * <p>Toda regra tem duas partes:
 * <pre>
 *   prioridade = base(OP)  +  pesoSetup × setup
 * </pre>
 * A {@code base} depende só da OP (chegada, prazo, duração...). O segundo termo
 * depende da cor/tinta que está na cabine: com {@code pesoSetup > 0}, a regra
 * prefere continuar na mesma cor. Separar as duas partes permite ao
 * sequenciador agrupar as OPs por cor de forma eficiente.
 *
 * <p>Padrão de projeto <b>Strategy</b>: cada regra é uma implementação
 * diferente da mesma interface e pode ser trocada em tempo de execução.
 */
public interface RegraDespacho {

    /**
     * Parte da prioridade que depende só da OP.
     *
     * @param agora           instante atual (minutos)
     * @param urgenciaGlobal  U ∈ [0,1]: fração das OPs pendentes que já estão em risco de atraso
     */
    double base(Tarefa tarefa, long agora, double urgenciaGlobal);

    /** Quantos "pontos de prioridade" custa cada minuto de setup (0 = a regra ignora o setup). */
    double pesoSetup(double urgenciaGlobal);

    /**
     * Prioridade completa.
     *
     * @param setup minutos de setup se esta OP for a próxima na cabine
     * @return valor de prioridade (menor = executa antes)
     */
    default double prioridade(Tarefa tarefa, long agora, double urgenciaGlobal, long setup) {
        return base(tarefa, agora, urgenciaGlobal) + pesoSetup(urgenciaGlobal) * setup;
    }

    /**
     * true se a prioridade é de fato "base + pesoSetup × setup" (permite ao sequenciador
     * agrupar por classe de tinta, que é mais rápido). Regras como o ATCS, em que o setup
     * entra de forma multiplicativa, devolvem false.
     */
    default boolean separavel() {
        return true;
    }

    /** Nome curto exibido no painel e nos relatórios. */
    String nome();
}
