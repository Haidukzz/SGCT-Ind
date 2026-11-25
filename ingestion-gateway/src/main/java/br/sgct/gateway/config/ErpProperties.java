package br.sgct.gateway.config;

import br.sgct.gateway.servico.InterpretadorOrdem;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Como ler a ordem do ERP (prefixo {@code sgct.erp}).
 *
 * <p>Os textos das operações e os nomes das características ficam aqui, e não no código, para que a
 * mesma versão funcione com os nomes reais da fábrica: basta um application-real.yml (fora do Git).
 *
 * @param pintura  operação de pintura → camada → característica com a tinta
 * @param fuso     fuso da fábrica (o "fim da ordem" é uma data local)
 */
@ConfigurationProperties(prefix = "sgct.erp")
public record ErpProperties(List<InterpretadorOrdem.RegraOperacao> pintura, String fuso) {

    public List<InterpretadorOrdem.RegraOperacao> regras() {
        return pintura == null || pintura.isEmpty() ? InterpretadorOrdem.regrasPadrao() : pintura;
    }

    @Override
    public String fuso() {
        return fuso == null || fuso.isBlank() ? "America/Sao_Paulo" : fuso;
    }
}
