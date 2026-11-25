package br.sgct.gateway.erp;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Ordem de produção como o ERP a mostra: a lista de OPERAÇÕES da ordem (lavar, usinar, montar,
 * pintar, embalar...) e as CARACTERÍSTICAS do material (entre elas, a cor).
 *
 * <p>O SGCT-Ind não recebe o "roteiro de pintura" pronto: ele o deduz das operações
 * ({@link br.sgct.gateway.servico.InterpretadorOrdem}).
 *
 * @param ordem           número da ordem (o que vem na etiqueta)
 * @param material        descrição do material (ex.: "MOTOR 30CV 4P")
 * @param operacoes       operações da ordem, na ordem do roteiro de fabricação
 * @param caracteristicas características do material (ex.: COR_ACABAMENTO = 5001)
 */
public record OrdemErp(String ordem, String material, List<Operacao> operacoes, Map<String, String> caracteristicas) {

    /**
     * @param numero     número da operação no roteiro (ex.: "0660")
     * @param texto      texto breve (ex.: "PINTAR ACABAMENTO")
     * @param fim        data de fim planejada
     * @param confirmada já apontada como feita no ERP
     */
    public record Operacao(String numero, String texto, LocalDate fim, boolean confirmada) {
    }

    /** "Fim da ordem" = maior data de fim entre as operações. É a data que define o atraso do motor. */
    public LocalDate fimDaOrdem() {
        return operacoes.stream().map(Operacao::fim).max(Comparator.naturalOrder()).orElse(null);
    }
}
