package br.sgct.core.simulacao;

/**
 * Indicadores (KPIs) de uma execução da simulação. Tempos em minutos.
 *
 * @param motores           motores concluídos (todas as camadas)
 * @param makespan          fim do último motor − chegada do primeiro
 * @param wipMedio          motores no setor (chegaram e não terminaram), média no tempo
 * @param otd               fração de motores concluídos até a data de entrega
 * @param otdPossivel       OTD só entre os motores que chegaram à pintura AINDA no prazo
 * @param leadTimeAtrasados tempo médio no setor (chegada → fim) dos motores que já chegaram atrasados
 * @param custoObjetivo     função objetivo por motor: [Σ (1 + dias de atraso na chegada)·atraso + 2·min de troca] / n
 * @param custoEvitavel     custoObjetivo menos a parte inevitável (atraso que haveria mesmo pintando na hora)
 * @param atrasoMedio       atraso médio por motor (0 para os no prazo)
 * @param atrasoMaximo      maior atraso
 * @param setups            trocas de tinta/camada
 * @param minutosSetup      tempo de cabine gasto em setup
 * @param transbordos       transbordos executados
 * @param ajudas            operações de fundo feitas pelas cabines de acabamento ociosas
 * @param trocasVantajosas  vezes em que a análise de troca passou a mesma tinta na frente
 * @param bloqueadosPulmao  motores que chegaram com o pulmão cheio e esperaram fora
 * @param fracaoPulmaoCheio fração do tempo com o pulmão lotado
 * @param esperaForaMedia   espera média fora do pulmão (min), entre os que esperaram
 */
public record ResultadoSimulacao(String cenario, int motores, long makespan, double wipMedio, double otd,
                                 double otdPossivel, double leadTimeAtrasados, double custoObjetivo,
                                 double custoEvitavel,
                                 double atrasoMedio, long atrasoMaximo, int setups, long minutosSetup,
                                 int transbordos, int ajudas, int trocasVantajosas,
                                 int bloqueadosPulmao, double fracaoPulmaoCheio, double esperaForaMedia) {
}
