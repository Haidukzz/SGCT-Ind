package br.sgct.core.regras;

import br.sgct.core.modelo.Tarefa;

/**
 * Índice de prioridade P<sub>j</sub> do SGCT-Ind (seção 4.2 do relatório),
 * estendido para cabines de pintura com setup.
 *
 * <p>A principal prioridade é o ATRASO: o termo α·(d<sub>j</sub> − t) é negativo para etapas
 * atrasadas e fica mais negativo a cada dia de atraso (com α ≥ 0,5, cada dia de atraso vale
 * pelo menos 720 pontos), então quanto mais atrasado o motor, mais à frente ele vai.
 *
 * <pre>
 *   P_j = α · (d_j − t) + (1 − α) · p_j  +  γ · s_j
 *
 *   α   = α_min + (α_max − α_min) · U
 * </pre>
 *
 * onde:
 * <ul>
 *   <li>d<sub>j</sub> − t : urgência temporal = minutos até o prazo da etapa (negativo = atrasada);</li>
 *   <li>p<sub>j</sub>     : tempo padrão de pintura;</li>
 *   <li>s<sub>j</sub>     : setup se a operação entrar agora na cabine (0 se for a mesma camada e tinta);</li>
 *   <li>U ∈ [0,1]         : urgência global = fração das OPs pendentes que já estão em risco de atraso;</li>
 *   <li>α                 : coeficiente dinâmico. Fábrica "tranquila" (U ≈ 0) → mais peso em p<sub>j</sub>
 *                           (tendência SPT, reduz WIP). Fábrica "apertada" (U → 1) → mais peso no prazo
 *                           (tendência EDD, protege a pontualidade);</li>
 *   <li>γ                 : peso do setup. Com γ = 6, cada minuto de setup evitado "vale" 6 minutos de
 *                           urgência: entre motores com prazos parecidos, a mesma tinta passa na frente.
 *                           Entre um atrasado e um do dia, quem decide é a {@code AnaliseTroca}.</li>
 * </ul>
 *
 * <p>Todos os termos estão em minutos. Menor P<sub>j</sub> = OP mais prioritária.
 */
public class IndicePrioridadePj implements RegraDespacho {

    public static final double ALFA_MIN_PADRAO = 0.5;
    public static final double ALFA_MAX_PADRAO = 0.9;
    public static final double GAMA_PADRAO = 6.0;   // escolhido na calibração (docs/RESULTADOS_VALIDACAO.md)

    private final double alfaMin;
    private final double alfaMax;
    private final double gama;

    public IndicePrioridadePj() {
        this(ALFA_MIN_PADRAO, ALFA_MAX_PADRAO, GAMA_PADRAO);
    }

    public IndicePrioridadePj(double alfaMin, double alfaMax, double gama) {
        if (alfaMin < 0 || alfaMax > 1 || alfaMin > alfaMax) {
            throw new IllegalArgumentException("Exige 0 <= alfaMin <= alfaMax <= 1");
        }
        if (gama < 0) {
            throw new IllegalArgumentException("gama deve ser >= 0");
        }
        this.alfaMin = alfaMin;
        this.alfaMax = alfaMax;
        this.gama = gama;
    }

    /** Coeficiente dinâmico α em função da urgência global U. */
    public double alfa(double urgenciaGlobal) {
        double u = Math.max(0.0, Math.min(1.0, urgenciaGlobal));
        return alfaMin + (alfaMax - alfaMin) * u;
    }

    @Override
    public double base(Tarefa tarefa, long agora, double urgenciaGlobal) {
        double a = alfa(urgenciaGlobal);
        double urgenciaTemporal = tarefa.entrega() - agora;   // d_j − t
        double processamento = tarefa.tempoPadrao();          // p_j
        return a * urgenciaTemporal + (1.0 - a) * processamento;
    }

    @Override
    public double pesoSetup(double urgenciaGlobal) {
        return gama;
    }

    @Override
    public String nome() {
        return "PJ";
    }
}
