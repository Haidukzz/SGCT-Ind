package br.sgct.core.simulacao;

import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.estatistica.TesteWilcoxon;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.regras.IndicePrioridadePj;
import br.sgct.core.regras.RegraAtcs;
import br.sgct.core.sequenciamento.AnaliseTroca;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Calibração e análise de sensibilidade (docs/RESULTADOS_VALIDACAO.md).
 *
 * <ul>
 *   <li><b>Calibração</b>: testa combinações de parâmetros em sementes SEPARADAS (1000, 1001, ...)
 *       e escolhe a de menor custo. As sementes de teste (42, 43, ...) não são olhadas aqui,
 *       para não "ajustar e avaliar" com os mesmos dados.</li>
 *   <li><b>Sensibilidade</b>: muda uma condição de cada vez (tempo de troca, ocupação, fração de
 *       motores já atrasados) e verifica se o ganho sobre o manual se mantém.</li>
 * </ul>
 */
public final class EstudoParametros {

    public static final long SEMENTE_CALIBRACAO = 1000;
    /** Níveis de demanda (motores/dia) usados na calibração: a escolha precisa valer com folga e com aperto. */
    public static final double[] DEMANDAS_CALIBRACAO = {50, 65, 80};

    private EstudoParametros() {
    }

    // =====================================================================
    // Calibração
    // =====================================================================

    public static String calibrar(ConfiguracaoFabrica config, int motores, int replicacoes) {
        List<Cenario> grade = new ArrayList<>();
        for (double gama : new double[]{0, 1, 3, 6}) {
            grade.add(new Cenario(String.format(Locale.ROOT, "Pj γ=%.0f, sem troca", gama),
                    () -> new IndicePrioridadePj(0.5, 0.9, gama), true, true, null));
            for (double lambda : new double[]{1, 2, 4}) {
                grade.add(new Cenario(String.format(Locale.ROOT, "Pj γ=%.0f, troca λ=%.0f", gama, lambda),
                        () -> new IndicePrioridadePj(0.5, 0.9, gama), true, true,
                        () -> new AnaliseTroca(AnaliseTroca.HORIZONTE_PADRAO, lambda)));
            }
        }
        for (double k1 : new double[]{2, 8, 32}) {
            for (double k2 : new double[]{0.25, 0.5, 1}) {
                grade.add(new Cenario(String.format(Locale.ROOT, "ATCS k1=%.0f k2=%.2f, sem troca", k1, k2),
                        () -> new RegraAtcs(k1, k2, RegraAtcs.TEMPO_MEDIO, RegraAtcs.SETUP_MEDIO), true, true, null));
                grade.add(new Cenario(String.format(Locale.ROOT, "ATCS k1=%.0f k2=%.2f, troca λ=2", k1, k2),
                        () -> new RegraAtcs(k1, k2, RegraAtcs.TEMPO_MEDIO, RegraAtcs.SETUP_MEDIO), true, true, AnaliseTroca::new));
            }
        }
        List<Cenario> comBase = new ArrayList<>();
        comBase.add(Cenario.MANUAL);
        comBase.addAll(grade);

        // Para cada nível de demanda, o custo de cada configuração é medido RELATIVO ao Manual daquele nível
        // (Z_config / Z_manual). A nota final é a média dos três níveis: assim o nível mais carregado,
        // em que os custos são maiores, não decide sozinho.
        Map<String, double[]> soma = new java.util.LinkedHashMap<>();   // relativo, OTD*, trocas, Z(50)
        StringBuilder manual = new StringBuilder();
        for (double demanda : DEMANDAS_CALIBRACAO) {
            ValidacaoComparativa.Parametros p = ValidacaoComparativa.Parametros.padrao()
                    .com(motores, SEMENTE_CALIBRACAO, replicacoes).comDemanda(demanda);
            Map<String, List<ResultadoSimulacao>> bruto = new ValidacaoComparativa(config, ParametrosBalanceamento.padrao())
                    .executarBruto(p, comBase);
            double custoManual = ValidacaoComparativa.media(bruto.get(Cenario.MANUAL.nome()), ResultadoSimulacao::custoEvitavel);
            manual.append(String.format(Locale.ROOT, "%s%.0f/dia: %.0f", manual.isEmpty() ? "" : " · ", demanda, custoManual));
            for (Cenario c : grade) {
                List<ResultadoSimulacao> rs = bruto.get(c.nome());
                double[] acc = soma.computeIfAbsent(c.nome(), k -> new double[4]);
                acc[0] += ValidacaoComparativa.media(rs, ResultadoSimulacao::custoEvitavel) / custoManual / DEMANDAS_CALIBRACAO.length;
                acc[1] += ValidacaoComparativa.media(rs, ResultadoSimulacao::otdPossivel) / DEMANDAS_CALIBRACAO.length;
                acc[2] += ValidacaoComparativa.media(rs, ResultadoSimulacao::setups) / DEMANDAS_CALIBRACAO.length;
            }
        }
        List<Map.Entry<String, double[]>> linhas = new ArrayList<>(soma.entrySet());
        linhas.sort(Comparator.comparingDouble(e -> e.getValue()[0]));

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "Calibração — %d motores × %d replicações × 3 demandas, sementes de CALIBRAÇÃO (%d…%d)%n",
                motores, replicacoes, SEMENTE_CALIBRACAO, SEMENTE_CALIBRACAO + replicacoes - 1));
        sb.append("Custo evitável do Manual — ").append(manual).append('\n');
        sb.append(String.format(Locale.ROOT, "%4s %-34s %14s %8s %8s%n", "#", "Configuração", "Z / Z manual", "OTD*", "Trocas"));
        int pos = 1;
        for (var l : linhas) {
            double[] v = l.getValue();
            sb.append(String.format(Locale.ROOT, "%4d %-34s %13.1f%% %7.1f%% %8.0f%n", pos++, l.getKey(),
                    100 * v[0], 100 * v[1], v[2]));
        }
        sb.append("Z / Z manual = média, nas 3 demandas, do custo evitável relativo ao Manual (menor = melhor).\n");
        return sb.toString();
    }

    // =====================================================================
    // Sensibilidade
    // =====================================================================

    public static String sensibilidade(ConfiguracaoFabrica base, int motores, int replicacoes) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "Sensibilidade — %s × Manual, %d motores × %d replicações (sementes de teste)%n",
                Cenario.SGCT_IND.nome(), motores, replicacoes));
        sb.append(String.format(Locale.ROOT, "%-26s %-10s %14s %9s %15s %9s %14s %12s %18s%n",
                "Fator", "Nível", "Δ custo", "p", "Δ OTD* (p.p.)", "p", "Δ lead atras.", "Δ trocas", "Pulmão cheio M→S"));
        ValidacaoComparativa.Parametros p0 = ValidacaoComparativa.Parametros.padrao().com(motores, 42, replicacoes);

        for (long setup : new long[]{10, 20, 40}) {
            ConfiguracaoFabrica c = base.comSetup(new MatrizSetup(setup, setup));
            linha(sb, "Troca de tinta (min)", String.valueOf(setup), c, p0);
        }
        for (double d : new double[]{35, 50, 65, 80}) {
            linha(sb, "Demanda (motores/dia)", String.format(Locale.ROOT, "%.0f", d), base, p0.comDemanda(d));
        }
        for (double f : new double[]{0.10, 0.20, 0.40}) {
            linha(sb, "Motores já atrasados", String.format(Locale.ROOT, "%.0f%%", f * 100), base, p0.comFracaoAtrasados(f));
        }
        sb.append("Δ positivo = SGCT-Ind melhor que o Manual. p = Wilcoxon pareado bilateral.\n");
        sb.append("Pulmão cheio M→S = % do tempo com o pulmão de 40 lotado, no Manual → no SGCT-Ind.\n");
        return sb.toString();
    }

    private static void linha(StringBuilder sb, String fator, String nivel, ConfiguracaoFabrica config,
                              ValidacaoComparativa.Parametros p) {
        Map<String, List<ResultadoSimulacao>> bruto = new ValidacaoComparativa(config, ParametrosBalanceamento.padrao())
                .executarBruto(p, List.of(Cenario.MANUAL, Cenario.SGCT_IND));
        List<ResultadoSimulacao> base = bruto.get(Cenario.MANUAL.nome());
        List<ResultadoSimulacao> sgct = bruto.get(Cenario.SGCT_IND.nome());
        ValidacaoComparativa.ResumoCenario r = ValidacaoComparativa.resumir("x", base, sgct);
        double trocasBase = ValidacaoComparativa.media(base, ResultadoSimulacao::setups);
        double trocasSgct = ValidacaoComparativa.media(sgct, ResultadoSimulacao::setups);
        double cheioBase = 100 * ValidacaoComparativa.media(base, ResultadoSimulacao::fracaoPulmaoCheio);
        double cheioSgct = 100 * ValidacaoComparativa.media(sgct, ResultadoSimulacao::fracaoPulmaoCheio);
        sb.append(String.format(Locale.ROOT, "%-26s %-10s %13.1f%% %9s %15.1f %9s %13.1f%% %11.1f%% %8.0f%% → %3.0f%%%n",
                fator, nivel, r.reducaoCustoPct(), ValidacaoComparativa.formatarP(r.pCusto()),
                r.ganhoOtdPontos(), ValidacaoComparativa.formatarP(r.pOtd()), r.reducaoLeadPct(),
                100.0 * (trocasBase - trocasSgct) / trocasBase, cheioBase, cheioSgct));
    }

    /** Usado só para documentar que o teste estatístico existe para comparar dois cenários quaisquer. */
    public static TesteWilcoxon.Resultado comparar(List<ResultadoSimulacao> a, List<ResultadoSimulacao> b) {
        return TesteWilcoxon.pareado(ValidacaoComparativa.valores(a, ResultadoSimulacao::custoEvitavel),
                ValidacaoComparativa.valores(b, ResultadoSimulacao::custoEvitavel));
    }

    // =====================================================================
    // Capacidade: até quantos motores por dia o pulmão aguenta sem lotar
    // =====================================================================

    /**
     * Aumenta a demanda e mede, para o Manual e para o SGCT-Ind, quanto tempo o pulmão fica lotado.
     * "Capacidade" = maior demanda com o pulmão lotado menos de 10% do tempo.
     */
    public static String capacidade(ConfiguracaoFabrica config, int motores, int replicacoes) {
        double[] demandas = {50, 60, 70, 75, 80, 90, 100, 110};
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT,
                "Capacidade — pulmão de %d motores, %d motores × %d replicações por nível (sementes de teste)%n",
                config.capacidadePulmao(), motores, replicacoes));
        sb.append(String.format(Locale.ROOT, "%-12s %22s %22s%n", "Demanda", "Manual: cheio · OTD*", "SGCT-Ind: cheio · OTD*"));
        double capManual = 0, capSgct = 0;
        for (double d : demandas) {
            ValidacaoComparativa.Parametros p = ValidacaoComparativa.Parametros.padrao().com(motores, 42, replicacoes).comDemanda(d);
            Map<String, List<ResultadoSimulacao>> b = new ValidacaoComparativa(config, ParametrosBalanceamento.padrao())
                    .executarBruto(p, List.of(Cenario.MANUAL, Cenario.SGCT_IND));
            double cm = ValidacaoComparativa.media(b.get(Cenario.MANUAL.nome()), ResultadoSimulacao::fracaoPulmaoCheio);
            double cs = ValidacaoComparativa.media(b.get(Cenario.SGCT_IND.nome()), ResultadoSimulacao::fracaoPulmaoCheio);
            double om = ValidacaoComparativa.media(b.get(Cenario.MANUAL.nome()), ResultadoSimulacao::otdPossivel);
            double os = ValidacaoComparativa.media(b.get(Cenario.SGCT_IND.nome()), ResultadoSimulacao::otdPossivel);
            if (cm < 0.10) capManual = d;
            if (cs < 0.10) capSgct = d;
            sb.append(String.format(Locale.ROOT, "%-12s %12.0f%% · %5.1f%% %12.0f%% · %5.1f%%%n",
                    String.format(Locale.ROOT, "%.0f/dia", d), 100 * cm, 100 * om, 100 * cs, 100 * os));
        }
        sb.append(String.format(Locale.ROOT,
                "Capacidade (pulmão lotado < 10%% do tempo): Manual ≈ %.0f/dia · SGCT-Ind ≈ %.0f/dia (%+.0f%%)%n",
                capManual, capSgct, 100 * (capSgct - capManual) / capManual));
        return sb.toString();
    }
}
