package br.sgct.core.simulacao;

import br.sgct.core.regras.RegraDespacho;
import br.sgct.core.regras.TipoRegra;
import br.sgct.core.sequenciamento.AnaliseTroca;

import java.util.List;
import java.util.function.Supplier;

/**
 * Um cenário da validação comparativa.
 *
 * @param nome              nome exibido no relatório
 * @param regra             cria a regra de prioridade da fila (uma instância nova por simulação)
 * @param alocacaoPorCarga  true: a operação nova vai para a cabine com menor (carga + setup);
 *                          false: vai para a cabine com menos motores na fila (o que o supervisor vê)
 * @param balanceamento     true: liga o gatilho de transbordo μ + kσ
 * @param analiseTroca      cria a análise "trocar de tinta agora ou aproveitar a atual?" (null = desligada)
 */
public record Cenario(String nome, Supplier<RegraDespacho> regra, boolean alocacaoPorCarga,
                      boolean balanceamento, Supplier<AnaliseTroca> analiseTroca) {

    public Cenario(String nome, TipoRegra tipo, boolean alocacaoPorCarga, boolean balanceamento, boolean analise) {
        this(nome, tipo::criar, alocacaoPorCarga, balanceamento, analise ? AnaliseTroca::new : null);
    }

    public RegraDespacho criarRegra() {
        return regra.get();
    }

    public AnaliseTroca criarAnalise() {
        return analiseTroca == null ? null : analiseTroca.get();
    }

    /** Linha de base: ordem de chegada aproveitando a tinta da cabine; sem transbordo. */
    public static final Cenario MANUAL = new Cenario("Manual (chegada + tinta)", TipoRegra.MANUAL, false, false, false);

    /**
     * Configuração adotada pelo SGCT-Ind: Pj γ = 6 + análise de troca λ = 2 + transbordo. Empatou em 1º lugar
     * na calibração (com o ATCS k1 = 32, k2 = 0,25); o Pj foi mantido por ser explicável no chão de fábrica.
     */
    public static final Cenario SGCT_IND = new Cenario("SGCT-Ind (Pj + troca + transb.)", TipoRegra.PJ, true, true, true);

    public static List<Cenario> padrao() {
        return List.of(
                MANUAL,
                new Cenario("EDD + transbordo", TipoRegra.EDD, true, true, false),
                new Cenario("Pj + transbordo", TipoRegra.PJ, true, true, false),
                new Cenario("ATCS + transbordo", TipoRegra.ATCS, true, true, false),
                new Cenario("ATCS + troca + transbordo", TipoRegra.ATCS, true, true, true),
                SGCT_IND
        );
    }
}
