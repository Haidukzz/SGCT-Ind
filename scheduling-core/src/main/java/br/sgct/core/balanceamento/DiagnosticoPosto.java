package br.sgct.core.balanceamento;

/**
 * Resultado da avaliação de um posto pelo gatilho de transbordo.
 *
 * @param postoId          posto avaliado
 * @param carga            L_i (minutos de trabalho pendente)
 * @param mediaIrmaos      μ: carga média dos postos irmãos (mesmo grupo, ativos, excluindo o próprio)
 * @param desvioIrmaos     σ: desvio padrão da carga dos irmãos
 * @param limiteCritico    L_crit = μ + k·σ (acima disso: sobrecarga → transbordo)
 * @param limiteInferior   μ − k·σ (abaixo disso: subcarga → o posto puxa trabalho)
 * @param sobrecarregado   true se o gatilho de transbordo disparou para este posto
 * @param subcarregado     true se o posto está ocioso demais em relação aos irmãos
 */
public record DiagnosticoPosto(String postoId, long carga, double mediaIrmaos,
                               double desvioIrmaos, double limiteCritico, double limiteInferior,
                               boolean sobrecarregado, boolean subcarregado) {
}
