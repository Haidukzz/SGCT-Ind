package br.sgct.core.simulacao;

import br.sgct.core.balanceamento.ParametrosBalanceamento;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.otimizacao.ExperimentoOtimalidade;

/**
 * Experimentos pela linha de comando.
 *
 * <pre>
 *   mvn -q -pl scheduling-core compile exec:java                                        comparação (1200 motores, 30 replicações)
 *   mvn -q -pl scheduling-core compile exec:java -Dexec.args="comparacao 1200 42 30"
 *   mvn -q -pl scheduling-core compile exec:java -Dexec.args="calibracao 600 10"
 *   mvn -q -pl scheduling-core compile exec:java -Dexec.args="sensibilidade 1200 10"
 *   mvn -q -pl scheduling-core compile exec:java -Dexec.args="otimalidade 200"
 *   mvn -q -pl scheduling-core compile exec:java -Dexec.args="tudo"
 * </pre>
 * Também aceita só números ("600 42 5"), que significam comparação.
 */
public final class ValidacaoCli {

    private ValidacaoCli() {
    }

    public static void main(String[] args) {
        String modo = args.length > 0 && !Character.isDigit(args[0].charAt(0)) ? args[0] : "comparacao";
        int d = modo.equals("comparacao") && args.length > 0 && Character.isDigit(args[0].charAt(0)) ? 0 : 1;
        ConfiguracaoFabrica config = ConfiguracaoFabrica.demonstracao();
        long inicio = System.currentTimeMillis();
        switch (modo) {
            case "comparacao" -> comparacao(config, arg(args, d, 1200), arg(args, d + 1, 42), arg(args, d + 2, 30));
            case "calibracao" -> System.out.print(EstudoParametros.calibrar(config, arg(args, 1, 600), arg(args, 2, 10)));
            case "sensibilidade" -> System.out.print(EstudoParametros.sensibilidade(config, arg(args, 1, 1200), arg(args, 2, 10)));
            case "otimalidade" -> otimalidade(config, arg(args, 1, 200));
            case "capacidade" -> System.out.print(EstudoParametros.capacidade(config, arg(args, 1, 1200), arg(args, 2, 5)));
            case "pares" -> pares(config, arg(args, 1, 1200), arg(args, 2, 42), arg(args, 3, 30));
            case "tudo" -> {
                System.out.println(EstudoParametros.calibrar(config, 600, 10));
                comparacao(config, 1200, 42, 30);
                System.out.println();
                pares(config, 1200, 42, 30);
                System.out.println();
                System.out.println(EstudoParametros.sensibilidade(config, 1200, 10));
                System.out.println(EstudoParametros.capacidade(config, 1200, 5));
                otimalidade(config, 200);
            }
            default -> System.out.println("Modo desconhecido: " + modo);
        }
        System.out.printf("Tempo de execução: %d ms%n", System.currentTimeMillis() - inicio);
    }

    private static void comparacao(ConfiguracaoFabrica config, int motores, long semente, int replicacoes) {
        ValidacaoComparativa.Parametros p = ValidacaoComparativa.Parametros.padrao().com(motores, semente, replicacoes);
        System.out.print(new ValidacaoComparativa(config, ParametrosBalanceamento.padrao())
                .executar(p, Cenario.padrao()).comoTabela());
    }

    private static void pares(ConfiguracaoFabrica config, int motores, long semente, int replicacoes) {
        ValidacaoComparativa.Parametros p = ValidacaoComparativa.Parametros.padrao().com(motores, semente, replicacoes);
        var bruto = new ValidacaoComparativa(config, ParametrosBalanceamento.padrao()).executarBruto(p, Cenario.padrao());
        System.out.print(ValidacaoComparativa.compararContra(bruto, Cenario.SGCT_IND.nome()));
    }

    private static void otimalidade(ConfiguracaoFabrica config, int instancias) {
        MatrizSetup m = config.setup();
        System.out.print(ExperimentoOtimalidade.comoTabela(
                new ExperimentoOtimalidade(m, SimuladorFabrica.LAMBDA_CUSTO).executar(new int[]{6, 8, 9}, instancias, 7),
                instancias));
    }

    private static int arg(String[] a, int i, int padrao) {
        return a.length > i ? Integer.parseInt(a[i]) : padrao;
    }
}
