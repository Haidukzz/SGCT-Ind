package br.sgct.gateway.erp;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.Etapa;
import br.sgct.core.modelo.OrdemPintura;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.core.simulacao.GeradorDadosSinteticos;
import br.sgct.gateway.servico.InterpretadorOrdem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ERP SIMULADO (mock): guarda motores fictícios que "estão chegando" na pintura.
 *
 * <p>Na fábrica, cada motor já chega com uma etiqueta de papel com QR code (número da OP), impressa
 * depois da prensagem por outro sistema. Aqui não há etiqueta: a demonstração "simula a leitura".
 *
 * <p>As ordens têm o MESMO formato da tela do ERP (lista de operações + características do material),
 * mas tudo é fictício: números de ordem, textos das outras operações, datas e cores. Roteiro, tintas e
 * prazos vêm do {@link GeradorDadosSinteticos}.
 */
@Component
public class ErpSimulado implements ConsultaErp {

    /**
     * Motor do catálogo simulado.
     *
     * @param ordem  a ordem como o ERP mostra (operações + características)
     * @param dados  o que o SGCT-Ind entende dela (camadas que faltam, tintas, prazo)
     */
    public record MotorCatalogo(OrdemErp ordem, DadosMotorErp dados, Instant criadoEm, boolean bipado) {
    }

    /** Outras operações da ordem (fictícias): aparecem na ordem, mas a pintura as ignora. */
    private static final List<String> ANTES = List.of("USINAGEM", "MONTAGEM", "JATEAMENTO");
    private static final List<String> DEPOIS = List.of("INSPECAO FINAL", "EMBALAGEM");
    private static final DateTimeFormatter LOTE = DateTimeFormatter.ofPattern("ddHHmm").withZone(ZoneOffset.UTC);

    private final ConfiguracaoFabrica configuracao;
    private final InterpretadorOrdem interpretador;
    private final ZoneId fuso;
    private final Map<String, MotorCatalogo> catalogo = new ConcurrentHashMap<>();
    private final AtomicInteger sequencia = new AtomicInteger();
    private final Random random = new Random();

    /** Liga/desliga uma "queda" do ERP, para demonstrar a contingência da bipagem. */
    private volatile boolean foraDoAr;

    /** Construtor usado pelo Spring (há dois construtores, então ele precisa ser indicado). */
    @Autowired
    public ErpSimulado(ConfiguracaoFabrica configuracao, InterpretadorOrdem interpretador) {
        this(configuracao, interpretador, ZoneId.of("America/Sao_Paulo"));
    }

    public ErpSimulado(ConfiguracaoFabrica configuracao, InterpretadorOrdem interpretador, ZoneId fuso) {
        this.configuracao = configuracao;
        this.interpretador = interpretador;
        this.fuso = fuso;
    }

    @Override
    public Optional<OrdemErp> buscarPorOp(String op) {
        if (foraDoAr) throw new ErpIndisponivelException("ERP simulado fora do ar");
        return Optional.ofNullable(catalogo.get(op)).map(MotorCatalogo::ordem);
    }

    public void simularQueda(boolean fora) {
        this.foraDoAr = fora;
    }

    public boolean foraDoAr() {
        return foraDoAr;
    }

    /**
     * Cria {@code quantidade} motores fictícios chegando na pintura.
     *
     * @param referencia "agora" do relógio da fábrica (o painel envia, pois a demo é acelerada)
     */
    public List<DadosMotorErp> gerar(int quantidade, Instant referencia) {
        GeradorDadosSinteticos gerador = new GeradorDadosSinteticos(random.nextLong());
        String lote = LOTE.format(Instant.now());
        LocalDate hoje = referencia.atZone(fuso).toLocalDate();
        List<DadosMotorErp> criados = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            String op = String.format("OP-%s-%03d", lote, sequencia.incrementAndGet() % 1000);
            OrdemPintura o = gerador.gerarMotor(op, 0, configuracao).ordem();   // chega no dia 0
            LocalDate fim = hoje.plusDays(Math.floorDiv(o.entrega(), 1440));
            criados.add(guardar(montarOrdem(op, descricao(), o.roteiro(), fim)));
        }
        return criados;
    }

    /**
     * Cadastra um motor com dados escolhidos à mão (para montar um exemplo específico na
     * demonstração, como "um atrasado em 7003 e um do dia em 5001"). O tempo informado é ignorado:
     * vale o tempo padrão da cabine.
     */
    public DadosMotorErp cadastrar(DadosMotorErp dados) {
        List<Etapa> roteiro = new ArrayList<>();
        for (DadosMotorErp.Camada c : dados.roteiro()) {
            roteiro.add(new Etapa(Camada.valueOf(c.camada().trim().toUpperCase()), c.tinta(), Math.max(1, c.tempoPadraoMin())));
        }
        return guardar(montarOrdem(dados.op(), dados.produto(), roteiro, dados.dataEntrega().atZone(fuso).toLocalDate()));
    }

    /** Monta a ordem no formato do ERP: operações antes, operações de pintura (não confirmadas), operações depois. */
    private OrdemErp montarOrdem(String op, String material, List<Etapa> roteiro, LocalDate fim) {
        List<OrdemErp.Operacao> ops = new ArrayList<>();
        int numero = 100;
        for (String texto : ANTES) {
            ops.add(new OrdemErp.Operacao(String.format("%04d", numero), texto, fim.minusDays(2), true));
            numero += 100;
        }
        Map<String, String> caracteristicas = new java.util.TreeMap<>();
        var regras = interpretador.regrasPorCamada();
        numero = 500;
        for (Etapa e : roteiro) {
            InterpretadorOrdem.RegraOperacao r = regras.get(e.camada());
            ops.add(new OrdemErp.Operacao(String.format("%04d", numero), r.texto(), fim.minusDays(1), false));
            caracteristicas.put(r.caracteristicaTinta(), e.tinta());
            numero += 10;
        }
        numero = 800;
        for (String texto : DEPOIS) {
            ops.add(new OrdemErp.Operacao(String.format("%04d", numero), texto, fim, false));
            numero += 10;
        }
        return new OrdemErp(op, material, ops, caracteristicas);
    }

    private DadosMotorErp guardar(OrdemErp ordem) {
        DadosMotorErp dados = interpretador.interpretar(ordem);
        catalogo.put(ordem.ordem(), new MotorCatalogo(ordem, dados, Instant.now(), false));
        return dados;
    }

    private String descricao() {
        int[] potencias = {15, 20, 30, 40, 50, 75, 100};
        return String.format("MOTOR %dCV %dP", potencias[random.nextInt(potencias.length)], 2 + 2 * random.nextInt(3));
    }

    /** Motores que ainda não foram bipados (aguardando na entrada da pintura). */
    public List<MotorCatalogo> aguardandoBipagem() {
        return catalogo.values().stream().filter(m -> !m.bipado())
                .sorted(Comparator.comparing(MotorCatalogo::criadoEm).thenComparing(m -> m.dados().op()))
                .toList();
    }

    public void marcarBipado(String op) {
        catalogo.computeIfPresent(op, (k, m) -> new MotorCatalogo(m.ordem(), m.dados(), m.criadoEm(), true));
    }
}
