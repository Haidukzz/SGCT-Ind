package br.sgct.gateway.erp;

import java.util.Optional;

/**
 * Porta de acesso ao ERP corporativo (padrão Adapter / Port).
 *
 * <p>Na demonstração a implementação é o {@link ErpSimulado}, com dados SINTÉTICOS.
 * Na fábrica, bastaria criar outra implementação (ex.: {@code ErpCorporativoClient}, que
 * chama o serviço do ERP por REST/SOAP) e ativá-la por perfil Spring, sem mexer em nada
 * do resto do sistema. Essa implementação fica fora do repositório público.
 */
public interface ConsultaErp {

    /**
     * Busca a ordem de produção (operações + características do material) pelo número lido na etiqueta.
     *
     * @return vazio se a ordem não existe no ERP
     * @throws ErpIndisponivelException se o ERP não respondeu (a bipagem fica guardada para reenvio)
     */
    Optional<OrdemErp> buscarPorOp(String op);
}
