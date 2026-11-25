package br.sgct.gateway.servico;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.core.modelo.Camada;
import br.sgct.core.simulacao.ConfiguracaoFabrica;
import br.sgct.gateway.erp.DadosMotorErp;

import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Normaliza o código lido no QR e valida os dados do motor vindos do ERP.
 *
 * <p>Classe Java pura (sem Spring) para ser testada facilmente.
 */
public class ValidadorMotor {

    private final ConfiguracaoFabrica configuracao;

    public ValidadorMotor(ConfiguracaoFabrica configuracao) {
        this.configuracao = configuracao;
    }

    /**
     * O leitor de QR funciona como teclado: "digita" o conteúdo e um Enter. O conteúdo pode
     * vir só com a OP ("op-123") ou como endereço ("https://.../motor/OP-123"); aqui sobra só
     * a OP, sem espaços e em maiúsculas.
     */
    public static String normalizarCodigo(String lido) {
        if (lido == null) return "";
        String s = Normalizer.normalize(lido, Normalizer.Form.NFD).replaceAll("\\p{M}", "").trim();
        int barra = s.lastIndexOf('/');
        if (barra >= 0) s = s.substring(barra + 1);
        int igual = s.lastIndexOf('=');
        if (igual >= 0) s = s.substring(igual + 1);
        return s.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /** Valida o que veio do ERP e monta a mensagem para o Kafka. */
    public OrdemPinturaMsg validar(DadosMotorErp dados, Instant bipadoEm, String origem) {
        if (dados.roteiro() == null || dados.roteiro().isEmpty()) {
            throw new MotorInvalidoException("Motor " + dados.op() + " sem roteiro de pintura no ERP");
        }
        if (dados.dataEntrega() == null) {
            throw new MotorInvalidoException("Motor " + dados.op() + " sem data de entrega no ERP");
        }
        List<OrdemPinturaMsg.Etapa> etapas = new ArrayList<>();
        Camada anterior = null;
        for (DadosMotorErp.Camada c : dados.roteiro()) {
            Camada camada;
            try {
                camada = Camada.valueOf(normalizarCodigo(c.camada()));
            } catch (IllegalArgumentException e) {
                throw new MotorInvalidoException("Camada desconhecida: " + c.camada());
            }
            if (anterior != null && camada.ordinal() <= anterior.ordinal()) {
                throw new MotorInvalidoException("Roteiro fora de ordem em " + dados.op());
            }
            String tinta = normalizarCodigo(c.tinta());
            if (!configuracao.tintaValida(camada, tinta)) {
                throw new MotorInvalidoException("Tinta " + tinta + " não cadastrada para " + camada.descricao());
            }
            if (c.tempoPadraoMin() <= 0) {
                throw new MotorInvalidoException("Tempo padrão inválido em " + dados.op());
            }
            etapas.add(new OrdemPinturaMsg.Etapa(camada.name(), tinta, c.tempoPadraoMin()));
            anterior = camada;
        }
        return new OrdemPinturaMsg(normalizarCodigo(dados.op()), normalizarCodigo(dados.produto()), etapas,
                dados.dataEntrega(), bipadoEm, origem);
    }
}
