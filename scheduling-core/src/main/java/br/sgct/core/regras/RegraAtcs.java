package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * ATCS — Apparent Tardiness Cost with Setups (Lee, Bhaskaran e Pinedo, 1997).
 *
 * <p>É a regra de despacho clássica da literatura para minimizar atraso ponderado com setups
 * dependentes da sequência. Usada no SGCT-Ind como CONCORRENTE de referência do índice Pj.
 *
 * <pre>
 *   I_j = (w_j / p_j) · exp( −max(d_j − p_j − t, 0) / (k1 · p̄) ) · exp( −s_j / (k2 · s̄) )
 * </pre>
 * Maior I_j = mais prioritária. Como no projeto "menor = antes", devolvemos −I_j.
 * O peso w_j é o mesmo do SGCT-Ind: 1 + dias de atraso da etapa.
 *
 * @see <a href="https://doi.org/10.1080/07408179708966311">IIE Transactions 29(1), 1997</a>
 */
public class RegraAtcs implements RegraDespacho {

    /** k1 = 2 e k2 = 0,5 são valores usuais na literatura para cenários com prazos apertados. */
    public static final double K1_PADRAO = 2.0;
    public static final double K2_PADRAO = 0.5;
    /** p̄ e s̄ do setor: camadas de 7 a 10 min (média ≈ 9) e troca de 20 min. */
    public static final double TEMPO_MEDIO = 9;
    public static final double SETUP_MEDIO = 20;

    private final double k1;
    private final double k2;
    private final double tempoMedio;   // p̄
    private final double setupMedio;   // s̄

    public RegraAtcs() {
        this(K1_PADRAO, K2_PADRAO, TEMPO_MEDIO, SETUP_MEDIO);
    }

    public RegraAtcs(double k1, double k2, double tempoMedio, double setupMedio) {
        if (k1 <= 0 || k2 <= 0 || tempoMedio <= 0 || setupMedio <= 0) {
            throw new IllegalArgumentException("parâmetros do ATCS devem ser positivos");
        }
        this.k1 = k1;
        this.k2 = k2;
        this.tempoMedio = tempoMedio;
        this.setupMedio = setupMedio;
    }

    /** Índice I_j do ATCS (maior = mais prioritária). */
    public double indice(Tarefa t, long agora, long setup) {
        double peso = 1.0 + Math.max(0.0, t.diasAtraso(agora));
        double folga = Math.max(t.entrega() - t.tempoPadrao() - agora, 0);
        return (peso / t.tempoPadrao())
                * Math.exp(-folga / (k1 * tempoMedio))
                * Math.exp(-setup / (k2 * setupMedio));
    }

    @Override
    public double prioridade(Tarefa tarefa, long agora, double urgenciaGlobal, long setup) {
        return -indice(tarefa, agora, setup);
    }

    @Override
    public double base(Tarefa tarefa, long agora, double urgenciaGlobal) {
        return -indice(tarefa, agora, 0);
    }

    @Override
    public double pesoSetup(double urgenciaGlobal) {
        return 0;   // não usado: o setup entra multiplicando (ver separavel)
    }

    @Override
    public boolean separavel() {
        return false;
    }

    @Override
    public String nome() {
        return "ATCS";
    }
}
