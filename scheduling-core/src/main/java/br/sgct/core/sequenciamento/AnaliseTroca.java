package br.sgct.core.sequenciamento;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Vale a pena trocar a tinta agora?" — o balanço entre atraso e setup.
 *
 * <p>Exemplo do chão de fábrica: a cabine 1 está no acabamento 5001. Na fila há um motor
 * ATRASADO em 7003 (exige troca de tinta) e um motor do dia em 5001 (sem troca).
 * A regra de prioridade coloca o atrasado na frente. Antes de executar, o sistema
 * monta os dois cenários e calcula o custo das próximas {@code horizonte} pinturas:
 *
 * <pre>
 *   Cenário A (prioridade): 7003 atrasado → 5001 do dia → ...
 *   Cenário B (aproveitar): 5001 do dia   → 7003 atrasado → ...
 *
 *   custo = Σ peso_j × atraso_j  +  λ × Σ setup
 *   peso_j = 1 + dias de atraso que a etapa JÁ tem agora   (um motor 2 dias atrasado pesa 3×)
 *   atraso_j = minutos que a etapa vai terminar depois do prazo, nesse cenário
 *   λ = 2: cada minuto de troca é capacidade de cabine perdida para TODOS, vale o dobro
 * </pre>
 *
 * Fica com o cenário de menor custo. Regra prática que sai da conta (2 motores):
 * compensa pintar primeiro o da mesma tinta quando ele leva menos que
 * (λ × setup economizado ÷ peso do atrasado). Ex.: troca de 20 min, atrasado há 1 dia
 * (peso 2) → compensa se o motor do dia levar menos de 20 min. Se o atrasado estiver
 * 5 dias atrasado (peso 6), só compensa abaixo de ~7 min.
 */
public class AnaliseTroca {

    public static final int HORIZONTE_PADRAO = 4;
    public static final double LAMBDA_PADRAO = 2.0;

    private final int horizonte;
    private final double lambdaSetup;

    public AnaliseTroca() {
        this(HORIZONTE_PADRAO, LAMBDA_PADRAO);
    }

    /**
     * @param horizonte   quantas pinturas à frente entram na conta
     * @param lambdaSetup quanto custa cada minuto de setup (2 = o dobro de um minuto de atraso)
     */
    public AnaliseTroca(int horizonte, double lambdaSetup) {
        if (horizonte < 2) throw new IllegalArgumentException("horizonte deve ser >= 2");
        if (lambdaSetup < 0) throw new IllegalArgumentException("lambda deve ser >= 0");
        this.horizonte = horizonte;
        this.lambdaSetup = lambdaSetup;
    }

    /**
     * @param plano fila da cabine já ordenada pela regra de prioridade (posição 0 = a primeira)
     */
    public DecisaoDespacho decidir(PostoTrabalho cabine, List<Tarefa> plano, long agora) {
        Tarefa primeira = plano.get(0);
        if (primeira.urgente()) {
            return DecisaoDespacho.direta(primeira);         // pedido do gestor: não se discute
        }
        if (cabine.setupPara(primeira) == 0) {
            return DecisaoDespacho.direta(primeira);         // não há troca a evitar
        }
        Tarefa semTroca = null;
        for (Tarefa t : plano) {
            if (cabine.setupPara(t) == 0) {                  // primeira (por prioridade) que dispensa setup
                semTroca = t;
                break;
            }
        }
        if (semTroca == null) {
            return DecisaoDespacho.direta(primeira);
        }

        List<Tarefa> cenarioB = new ArrayList<>(plano.size());
        cenarioB.add(semTroca);
        for (Tarefa t : plano) if (t != semTroca) cenarioB.add(t);

        double custoA = custo(cabine, plano, agora);
        double custoB = custo(cabine, cenarioB, agora);
        long setupEvitado = cabine.setupPara(primeira);

        if (custoB < custoA) {
            String texto = String.format(Locale.ROOT,
                    "%s: pintar %s (%s, sem troca) antes de %s (%s, %s): evita %d min de troca; custo %.0f contra %.0f",
                    cabine.id(), semTroca.op(), semTroca.tinta(), primeira.op(), primeira.tinta(),
                    descreverAtraso(primeira, agora), setupEvitado, custoB, custoA);
            return new DecisaoDespacho(semTroca, primeira, semTroca, true, custoA, custoB, texto);
        }
        String texto = String.format(Locale.ROOT,
                "%s: mantém %s (%s, %s) na frente; aproveitar %s em %s custaria %.0f contra %.0f",
                cabine.id(), primeira.op(), primeira.tinta(), descreverAtraso(primeira, agora),
                semTroca.op(), semTroca.tinta(), custoB, custoA);
        return new DecisaoDespacho(primeira, primeira, semTroca, false, custoA, custoB, texto);
    }

    /**
     * "Ajuda compensa?" — uma cabine livre da outra dupla (ex.: cabine 3, do fundo) pode pegar uma
     * camada da fila de outra cabine (ex.: um acabamento da cabine 1). Mas ajudar custa DUAS trocas:
     * ir para a camada da ajuda e, depois, voltar para a camada dela. A ajuda só vale se o atraso
     * evitado for maior que essas trocas:
     *
     * <pre>
     *   ganho  = custo da fila do dono COM a operação − custo da fila do dono SEM ela
     *            − custo da operação feita agora pela cabine que ajuda
     *   preço  = λ × (troca de ida + troca de volta)
     *   ajuda se ganho > preço   (operação urgente: ajuda sempre)
     * </pre>
     *
     * @param dono  cabine em cuja fila a operação está, já na ordem planejada
     * @return o ganho líquido (positivo = compensa ajudar)
     */
    public double ganhoDaAjuda(PostoTrabalho ajudante, Tarefa t, PostoTrabalho dono, List<Tarefa> planoDono, long agora) {
        if (t.urgente()) return Double.MAX_VALUE;
        List<Tarefa> sem = new ArrayList<>(planoDono);
        sem.removeIf(x -> x.id().equals(t.id()));
        int h = Math.max(planoDono.size(), 1);
        double custoCom = custo(dono, planoDono, agora, h);
        double custoSem = custo(dono, sem, agora, h);
        long ida = ajudante.setupPara(t);
        long fimAjuda = Math.max(agora, t.liberacao()) + ida + t.tempoPadrao();
        double peso = 1.0 + Math.max(0.0, t.diasAtraso(agora));
        double custoNaAjuda = peso * Math.max(0, fimAjuda - t.entrega());
        long volta = ajudante.matrizSetup().setupCamada();
        return (custoCom - custoSem) - custoNaAjuda - lambdaSetup * (ida + volta);
    }

    /** Custo de executar a sequência a partir de agora (só as primeiras {@code horizonte}). */
    public double custo(PostoTrabalho cabine, List<Tarefa> sequencia, long agora) {
        return custo(cabine, sequencia, agora, horizonte);
    }

    /** Custo das primeiras {@code limite} operações da sequência. */
    public double custo(PostoTrabalho cabine, List<Tarefa> sequencia, long agora, int limite) {
        int horizonte = limite;
        long relogio = agora + cabine.restanteEmExecucao(agora);
        String tinta = cabine.tintaAtual();
        Camada camada = cabine.camadaAtual();
        double total = 0;
        int n = Math.min(horizonte, sequencia.size());
        for (int i = 0; i < n; i++) {
            Tarefa t = sequencia.get(i);
            long setup = cabine.matrizSetup().setup(tinta, camada, t);
            long fim = Math.max(relogio, t.liberacao()) + setup + t.tempoPadrao();
            double peso = 1.0 + Math.max(0.0, t.diasAtraso(agora));
            total += peso * Math.max(0, fim - t.entrega()) + lambdaSetup * setup;
            relogio = fim;
            tinta = t.tinta();
            camada = t.camada();
        }
        return total;
    }

    static String descreverAtraso(Tarefa t, long agora) {
        double dias = t.diasAtrasoMotor(agora);
        if (dias > 0) return String.format(Locale.ROOT, "%.1f d de atraso", dias);
        return String.format(Locale.ROOT, "vence em %.1f d", -dias);
    }

    public int horizonte() { return horizonte; }
    public double lambdaSetup() { return lambdaSetup; }
}
