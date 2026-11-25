package br.sgct.core.simulacao;

import br.sgct.core.modelo.PostoTrabalho;

import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.estatistica.TesteWilcoxon;
import br.sgct.core.simulacao.GeradorDadosSinteticos.MotorSintetico;
import br.sgct.core.simulacao.GeradorDadosSinteticos.Parada;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Modelo de validação analítica.
 *
 * <p>Roda os MESMOS motores e paradas em todos os cenários (comparação PAREADA), repete com
 * várias sementes e compara cada cenário com a linha de base manual usando o teste de
 * Wilcoxon pareado (valor-p e tamanho de efeito) e o IC 95% da diferença média.
 *
 * <p>Separação de dados: as sementes de TESTE (padrão 42, 43, ...) não são usadas na
 * calibração dos parâmetros, que usa sementes a partir de 1000 ({@link EstudoParametros}).
 */
public class ValidacaoComparativa {

    /** Parâmetros do experimento. */
    public record Parametros(int motores, long semente, int replicacoes,
                             double motoresPorDia, double mtbfMinutos, double fracaoAtrasados) {
        /** 50 motores por dia em 2 turnos (valor informado do processo). */
        public static Parametros padrao() {
            return new Parametros(1200, 42, 30, 50, 2400, GeradorDadosSinteticos.FRACAO_JA_ATRASADOS);
        }

        public Parametros com(int motores, long semente, int replicacoes) {
            return new Parametros(motores, semente, replicacoes, motoresPorDia, mtbfMinutos, fracaoAtrasados);
        }

        public Parametros comDemanda(double porDia) {
            return new Parametros(motores, semente, replicacoes, porDia, mtbfMinutos, fracaoAtrasados);
        }

        public Parametros comFracaoAtrasados(double f) {
            return new Parametros(motores, semente, replicacoes, motoresPorDia, mtbfMinutos, f);
        }
    }

    /** Resumo de um cenário. Δ positivo = melhor que o manual. p = Wilcoxon pareado contra o manual. */
    public record ResumoCenario(String cenario,
                                double otdPossivel, double leadAtrasados, double wip, double setups,
                                double minutosSetup, double custo, double transbordos, double ajudas,
                                double trocasVantajosas,
                                double reducaoCustoPct, double icCustoPct, double pCusto, double efeitoCusto,
                                double ganhoOtdPontos, double pOtd,
                                double reducaoLeadPct, double pLead) {
    }

    public record Relatorio(Parametros parametros, List<ResumoCenario> cenarios) {

        public String comoTabela() {
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.ROOT,
                    "Validação comparativa — %d motores SINTÉTICOS × %d replicações (sementes de teste %d…%d, %.0f motores/dia em 2 turnos, %.0f%% já atrasados)%n",
                    parametros.motores(), parametros.replicacoes(), parametros.semente(),
                    parametros.semente() + parametros.replicacoes() - 1,
                    parametros.motoresPorDia(), parametros.fracaoAtrasados() * 100));
            sb.append(String.format(Locale.ROOT, "%-34s %7s %7s %5s %6s %7s %6s %6s %18s %9s %15s %9s %14s %9s%n",
                    "Cenário", "Z evit.", "OTD*", "WIP", "Trocas", "Lead at", "Ajudas", "Decis.",
                    "Δ custo (IC95%)", "p", "Δ OTD* (p.p.)", "p", "Δ lead atras.", "p"));
            for (ResumoCenario c : cenarios) {
                sb.append(String.format(Locale.ROOT,
                        "%-34s %7.0f %6.1f%% %5.1f %6.0f %7.0f %6.0f %6.0f %8.1f%% ±%5.1f %9s %15.1f %9s %13.1f%% %9s%n",
                        c.cenario(), c.custo(), c.otdPossivel() * 100, c.wip(), c.setups(), c.leadAtrasados(),
                        c.ajudas(), c.trocasVantajosas(),
                        c.reducaoCustoPct(), c.icCustoPct(), formatarP(c.pCusto()),
                        c.ganhoOtdPontos(), formatarP(c.pOtd()), c.reducaoLeadPct(), formatarP(c.pLead())));
            }
            sb.append("Z evit. = custo evitável por motor: [Σ (1 + dias de atraso na chegada)·atraso + 2·min de troca] / n,\n");
            sb.append("          descontado o atraso que haveria mesmo pintando o motor na hora (nenhuma regra evita essa parte).\n");
            sb.append("OTD* = no prazo entre os que chegaram no prazo. Lead at = min no setor dos que já chegaram atrasados.\n");
            sb.append("Decis. = vezes em que a análise de troca aproveitou a tinta. p = Wilcoxon pareado bilateral vs Manual.\n");
            return sb.toString();
        }
    }

    static String formatarP(double p) {
        if (Double.isNaN(p)) return "—";
        return p < 0.001 ? "<0,001" : String.format(Locale.ROOT, "%.3f", p).replace('.', ',');
    }

    private final ConfiguracaoFabrica config;
    private final ParametrosBalanceamento parametrosBalanceamento;

    public ValidacaoComparativa(ConfiguracaoFabrica config, ParametrosBalanceamento parametrosBalanceamento) {
        this.config = config;
        this.parametrosBalanceamento = parametrosBalanceamento;
    }

    /** Resultados brutos: cenário → um resultado por replicação (mesma ordem de sementes). */
    public Map<String, List<ResultadoSimulacao>> executarBruto(Parametros p, List<Cenario> cenarios) {
        SimuladorFabrica simulador = new SimuladorFabrica(config, parametrosBalanceamento);
        Map<String, List<ResultadoSimulacao>> porCenario = new LinkedHashMap<>();
        for (Cenario c : cenarios) porCenario.put(c.nome(), new ArrayList<>());
        for (int r = 0; r < p.replicacoes(); r++) {
            GeradorDadosSinteticos gerador = new GeradorDadosSinteticos(p.semente() + r, p.fracaoAtrasados());
            List<MotorSintetico> motores = gerador.gerarMotores(p.motores(), config, p.motoresPorDia(), 0);
            long ultimaChegada = motores.get(motores.size() - 1).ordem().chegada();
            List<Parada> paradas = new ArrayList<>(
                    gerador.gerarParadas(config.criarPostos(), 0, ultimaChegada, p.mtbfMinutos()));
            List<String> cabines = config.criarPostos().stream().map(PostoTrabalho::id).toList();
            paradas.addAll(GeradorDadosSinteticos.paradasDoCalendario(config.foraDoTurno(), cabines, 0,
                    ultimaChegada + 10 * 1440));                     // noites (a cura continua correndo)
            for (Cenario c : cenarios) {
                porCenario.get(c.nome()).add(simulador.executar(c, motores, paradas));
            }
        }
        return porCenario;
    }

    public Relatorio executar(Parametros p, List<Cenario> cenarios) {
        Map<String, List<ResultadoSimulacao>> porCenario = executarBruto(p, cenarios);
        List<ResultadoSimulacao> base = porCenario.get(cenarios.get(0).nome());
        List<ResumoCenario> resumos = new ArrayList<>();
        for (Cenario c : cenarios) {
            resumos.add(resumir(c.nome(), base, porCenario.get(c.nome())));
        }
        return new Relatorio(p, resumos);
    }

    /**
     * Compara o cenário {@code alvo} com cada um dos outros, par a par (mesmas sementes).
     * Responde à pergunta da banca: "a sua configuração é melhor que a ALTERNATIVA MAIS FORTE, ou só melhor que o Manual?"
     */
    public static String compararContra(Map<String, List<ResultadoSimulacao>> bruto, String alvo) {
        List<ResultadoSimulacao> a = bruto.get(alvo);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Comparação par a par — %s contra cada alternativa (%d replicações)%n", alvo, a.size()));
        sb.append(String.format("%-32s %12s %9s %10s %12s %9s %11s %9s%n",
                "Alternativa", "Δ Z evit.", "p", "efeito r", "Δ OTD* (p.p.)", "p", "Δ trocas", "p"));
        for (var e : bruto.entrySet()) {
            if (e.getKey().equals(alvo)) continue;
            List<ResultadoSimulacao> b = e.getValue();
            double[] za = valores(a, ResultadoSimulacao::custoEvitavel), zb = valores(b, ResultadoSimulacao::custoEvitavel);
            double[] oa = valores(a, ResultadoSimulacao::otdPossivel), ob = valores(b, ResultadoSimulacao::otdPossivel);
            double[] sa = valores(a, ResultadoSimulacao::setups), sb2 = valores(b, ResultadoSimulacao::setups);
            TesteWilcoxon.Resultado wz = TesteWilcoxon.pareado(zb, za);
            TesteWilcoxon.Resultado wo = TesteWilcoxon.pareado(ob, oa);
            TesteWilcoxon.Resultado ws = TesteWilcoxon.pareado(sb2, sa);
            sb.append(String.format("%-32s %11.1f%% %9s %10.2f %12.1f %9s %10.1f%% %9s%n", e.getKey(),
                    100 * (media(zb) - media(za)) / media(zb), formatarP(wz.p()), Math.abs(wz.efeitoR()),
                    100 * (media(oa) - media(ob)), formatarP(wo.p()),
                    100 * (media(sb2) - media(sa)) / media(sb2), formatarP(ws.p())));
        }
        sb.append("Δ positivo = ").append(alvo).append(" melhor que a alternativa. p = Wilcoxon pareado bilateral.\n");
        return sb.toString();
    }

    /** Resume um cenário comparando-o, par a par, com a linha de base. */
    static ResumoCenario resumir(String nome, List<ResultadoSimulacao> base, List<ResultadoSimulacao> rs) {
        int n = rs.size();
        double[] dCusto = new double[n];
        double[] dLead = new double[n];
        double[] dOtd = new double[n];
        for (int i = 0; i < n; i++) {
            dCusto[i] = 100.0 * (base.get(i).custoEvitavel() - rs.get(i).custoEvitavel()) / base.get(i).custoEvitavel();
            dLead[i] = 100.0 * (base.get(i).leadTimeAtrasados() - rs.get(i).leadTimeAtrasados())
                    / base.get(i).leadTimeAtrasados();
            dOtd[i] = 100.0 * (rs.get(i).otdPossivel() - base.get(i).otdPossivel());
        }
        boolean mesmo = base == rs;
        TesteWilcoxon.Resultado wCusto = TesteWilcoxon.pareado(valores(base, ResultadoSimulacao::custoEvitavel),
                valores(rs, ResultadoSimulacao::custoEvitavel));
        TesteWilcoxon.Resultado wOtd = TesteWilcoxon.pareado(valores(base, ResultadoSimulacao::otdPossivel),
                valores(rs, ResultadoSimulacao::otdPossivel));
        TesteWilcoxon.Resultado wLead = TesteWilcoxon.pareado(valores(base, ResultadoSimulacao::leadTimeAtrasados),
                valores(rs, ResultadoSimulacao::leadTimeAtrasados));
        return new ResumoCenario(nome,
                media(rs, ResultadoSimulacao::otdPossivel), media(rs, ResultadoSimulacao::leadTimeAtrasados),
                media(rs, ResultadoSimulacao::wipMedio), media(rs, ResultadoSimulacao::setups),
                media(rs, ResultadoSimulacao::minutosSetup), media(rs, ResultadoSimulacao::custoEvitavel),
                media(rs, ResultadoSimulacao::transbordos), media(rs, ResultadoSimulacao::ajudas),
                media(rs, ResultadoSimulacao::trocasVantajosas),
                media(dCusto), ic95(dCusto), mesmo ? Double.NaN : wCusto.p(), wCusto.efeitoR(),
                media(dOtd), mesmo ? Double.NaN : wOtd.p(),
                media(dLead), mesmo ? Double.NaN : wLead.p());
    }

    static double[] valores(List<ResultadoSimulacao> rs, ToDoubleFunction<ResultadoSimulacao> f) {
        return rs.stream().mapToDouble(f).toArray();
    }

    static double media(List<ResultadoSimulacao> rs, ToDoubleFunction<ResultadoSimulacao> f) {
        return rs.stream().mapToDouble(f).average().orElse(0);
    }

    static double media(double[] v) {
        double s = 0;
        for (double x : v) s += x;
        return v.length == 0 ? 0 : s / v.length;
    }

    /** Meia-largura do IC 95% da média (t de Student aproximado por 2,045 para n = 30; 1,96 para n grande). */
    static double ic95(double[] v) {
        if (v.length < 2) return 0;
        double m = media(v);
        double s2 = 0;
        for (double x : v) s2 += (x - m) * (x - m);
        double t = v.length >= 60 ? 1.96 : v.length >= 30 ? 2.045 : v.length >= 10 ? 2.262 : 2.776;
        return t * Math.sqrt(s2 / (v.length - 1)) / Math.sqrt(v.length);
    }

    public ConfiguracaoFabrica config() {
        return config;
    }
}
