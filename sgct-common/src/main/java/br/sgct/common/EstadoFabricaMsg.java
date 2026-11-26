package br.sgct.common;

import java.time.Instant;
import java.util.List;

/**
 * "Fotografia" do setor de pintura publicada pelo Core Scheduling Engine a cada ciclo:
 * filas sequenciadas das cabines (matriz de alocação), motores em cura, atrasados e indicadores.
 *
 * @param pausa            texto da pausa em andamento (ex.: "Almoço até 13:00"), ou {@code null} fora de pausa
 * @param capacidadePulmao quantos motores cabem no pulmão da pintura (a ocupação é {@code indicadores.wip})
 */
public record EstadoFabricaMsg(Instant instanteFabrica, long minutoFabrica, String regra, boolean analiseTroca,
                               double urgenciaGlobal, long setupTintaMin, long setupCamadaMin, long curaMin,
                               String pausa, int capacidadePulmao,
                               List<Posto> postos, List<Cura> emCura, List<MotorAtrasado> atrasados,
                               List<MotorPulmao> pulmao, Indicadores indicadores) {

    /**
     * @param emSetup           a cabine está fazendo troca/limpeza neste momento
     * @param carga             L_i em minutos (fila com setups + restante da operação atual)
     * @param camadasPrincipais camadas que a cabine faz normalmente
     * @param camadasAjuda      camadas que ela faz só quando ociosa
     */
    public record Posto(String id, String grupo, boolean parado, boolean emSetup, long carga,
                        String tintaAtual, String camadaAtual,
                        List<String> camadasPrincipais, List<String> camadasAjuda,
                        Item emExecucao, long restanteExecucaoMin, long setupPrevistoMin, List<Item> fila) {
    }

    /**
     * Uma operação (camada de um motor) na fila de uma cabine.
     *
     * @param urgente o gestor mandou "furar a fila"
     */
    public record Item(String tarefaId, String op, String produto, String camada, String tinta,
                       long tempoPadraoMin, long setupMin, int posicao, long inicioPrevistoMin, long fimPrevistoMin,
                       long prazoEtapaMin, long entregaMotorMin, double diasAtrasoMotor,
                       double prioridade, boolean atrasoPrevisto, boolean ajuda, boolean urgente) {
    }

    /** Motor esperando a cura para ir para a próxima camada. */
    public record Cura(String op, String proximaCamada, String tinta, long liberaNoMinuto, double diasAtrasoMotor) {
    }

    /**
     * Motor que está no pulmão (bipado e ainda não concluído), em ordem de entrada.
     *
     * @param entrada        hora em que foi bipado na entrada da pintura
     * @param situacao       NA_FILA, PINTANDO, EM_CURA ou AGUARDANDO_CABINE
     * @param cabine         cabine onde está ou para onde vai (null em cura)
     * @param posicao        posição na fila da cabine (0 quando pintando ou em cura)
     * @param camada         camada atual ou a próxima, depois da cura
     * @param camadasFeitas  camadas já pintadas
     * @param camadasTotal   camadas do roteiro
     * @param liberaNoMinuto fim da cura (só em EM_CURA)
     */
    public record MotorPulmao(String op, String produto, Instant entrada, long entradaMin, String situacao,
                              String cabine, int posicao, String camada, String tinta,
                              int camadasFeitas, int camadasTotal, long liberaNoMinuto,
                              double diasAtraso, boolean urgente) {
    }

    /** Motor atrasado (ranking para o gestor). */
    public record MotorAtrasado(String op, String produto, double diasAtraso, String camada, String local) {
    }

    public record Indicadores(long recebidos, long concluidos, long concluidosHoje, long noPrazo, double otd,
                              int wip, int atrasadosAgora, int emCura, long transbordos, long setups,
                              long minutosSetup, long ajudas, long trocasVantajosas) {
    }
}
