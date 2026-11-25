package br.sgct.gateway.servico;

import br.sgct.core.modelo.Camada;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.erp.DadosMotorErp;
import br.sgct.gateway.erp.OrdemErp;

import java.text.Normalizer;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Transforma a ordem do ERP no roteiro de pintura do motor.
 *
 * <ol>
 *   <li>Das operações da ordem, pega só as de PINTURA (pelo texto: "PINTAR FUNDO" = zinco,
 *       "PINTAR INTERMEDIARIO", "PINTAR ACABAMENTO"). As outras (lavar, jatear, emassar, montar,
 *       embalar...) são ignoradas.</li>
 *   <li>Descarta as operações de pintura já CONFIRMADAS: se o motor volta à pintura depois do zinco,
 *       sobra só o que falta.</li>
 *   <li>A tinta de cada camada vem de uma CARACTERÍSTICA do material (ex.: COR_ACABAMENTO).</li>
 *   <li>O tempo de cada camada é o tempo padrão da cabine (zinco 7, intermediário 7, acabamento 10 min).</li>
 *   <li>O prazo é o FIM DA ORDEM: a maior data de fim das operações, valendo até o fim do último turno
 *       daquele dia.</li>
 * </ol>
 *
 * A comparação de textos ignora maiúsculas, acentos e espaços repetidos, mas é EXATA:
 * "PINTAR INTERNO COMPONENTES" não é confundido com uma camada de pintura do motor.
 */
public class InterpretadorOrdem {

    /** Operação do ERP que corresponde a uma camada, e a característica que guarda a tinta dela. */
    public record RegraOperacao(String texto, Camada camada, String caracteristicaTinta) {
    }

    private final ConfiguracaoFabrica configuracao;
    private final List<RegraOperacao> regras;
    private final ZoneId fuso;

    public InterpretadorOrdem(ConfiguracaoFabrica configuracao, List<RegraOperacao> regras, ZoneId fuso) {
        this.configuracao = configuracao;
        this.regras = List.copyOf(regras);
        this.fuso = fuso;
    }

    /** Regras de demonstração (os textos e nomes de característica ficam configuráveis no application.yml). */
    public static List<RegraOperacao> regrasPadrao() {
        return List.of(new RegraOperacao("PINTAR FUNDO", Camada.ZINCO, "COR_FUNDO"),
                new RegraOperacao("PINTAR INTERMEDIARIO", Camada.INTERMEDIARIO, "COR_INTERMEDIARIO"),
                new RegraOperacao("PINTAR ACABAMENTO", Camada.ACABAMENTO, "COR_ACABAMENTO"));
    }

    public DadosMotorErp interpretar(OrdemErp ordem) {
        List<OrdemErp.Operacao> pintura = new ArrayList<>();
        for (OrdemErp.Operacao op : ordem.operacoes()) {
            if (regraDe(op.texto()) != null) pintura.add(op);
        }
        if (pintura.isEmpty()) {
            throw new MotorInvalidoException("A ordem " + ordem.ordem() + " não tem operação de pintura");
        }
        List<DadosMotorErp.Camada> roteiro = new ArrayList<>();
        pintura.sort(Comparator.comparing(OrdemErp.Operacao::numero));
        for (OrdemErp.Operacao op : pintura) {
            if (op.confirmada()) continue;                         // camada já pintada
            RegraOperacao regra = regraDe(op.texto());
            String tinta = ordem.caracteristicas().get(regra.caracteristicaTinta());
            if (tinta == null || tinta.isBlank()) {
                throw new MotorInvalidoException("Material da ordem " + ordem.ordem()
                        + " sem a característica " + regra.caracteristicaTinta() + " (tinta do " + regra.camada().descricao() + ")");
            }
            long tempo = Math.round(configuracao.camadas().get(regra.camada()).tempoMedio());
            roteiro.add(new DadosMotorErp.Camada(regra.camada().name(), tinta.trim(), tempo));
        }
        if (roteiro.isEmpty()) {
            throw new MotorInvalidoException("A ordem " + ordem.ordem() + " já tem toda a pintura confirmada");
        }
        if (ordem.fimDaOrdem() == null) {
            throw new MotorInvalidoException("A ordem " + ordem.ordem() + " não tem data de fim");
        }
        var prazo = ordem.fimDaOrdem().atStartOfDay(fuso).plusMinutes(configuracao.fimTurno()).toInstant();
        return new DadosMotorErp(ordem.ordem(), ordem.material(), prazo, roteiro);
    }

    private RegraOperacao regraDe(String texto) {
        String t = normalizar(texto);
        for (RegraOperacao r : regras) if (normalizar(r.texto()).equals(t)) return r;
        return null;
    }

    static String normalizar(String s) {
        if (s == null) return "";
        String semAcento = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    public List<RegraOperacao> regras() {
        return regras;
    }

    /** Usado pelo ERP simulado para montar ordens fictícias no mesmo formato. */
    public Map<Camada, RegraOperacao> regrasPorCamada() {
        Map<Camada, RegraOperacao> m = new java.util.EnumMap<>(Camada.class);
        for (RegraOperacao r : regras) m.putIfAbsent(r.camada(), r);
        return m;
    }
}
