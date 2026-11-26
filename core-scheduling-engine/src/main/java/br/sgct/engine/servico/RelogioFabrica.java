package br.sgct.engine.servico;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Relógio da fábrica, sempre no horário de Brasília (America/Sao_Paulo), qualquer que seja
 * o fuso do servidor.
 *
 * <p>Os algoritmos trabalham em "minutos desde o minuto zero". Este relógio faz a conversão
 * entre esses minutos e datas reais ({@link Instant}). O minuto zero é a MEIA-NOITE de
 * Brasília do dia em que o serviço subiu, assim "dia" = minuto / 1440, as pausas do turno
 * (HH:mm) caem no horário local e dá para contar "pintados hoje".
 *
 * <p>Dois jeitos de andar (ver {@code ModoRelogio}):
 * <ul>
 *   <li>{@link #sincronizar()}: modo REAL, acompanha o relógio do sistema minuto a minuto;</li>
 *   <li>{@link #avancar(long)}: modo ACELERADO da demonstração.</li>
 * </ul>
 */
@Component
public class RelogioFabrica {

    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final Clock clock;
    private final Instant minutoZero;
    private final AtomicLong minutoAtual;

    /** Construtor usado pelo Spring: relógio do sistema no fuso de Brasília. */
    @Autowired
    public RelogioFabrica() {
        this(Clock.system(FUSO));
    }

    /** Para testes: um relógio fixo ou controlado. */
    public RelogioFabrica(Clock clock) {
        this.clock = clock;
        // a data vem do instante convertido para Brasília, nunca do fuso do relógio/servidor
        this.minutoZero = LocalDate.ofInstant(clock.instant(), FUSO).atStartOfDay(FUSO).toInstant();
        this.minutoAtual = new AtomicLong(minutosReais());
    }

    private long minutosReais() {
        return Duration.between(minutoZero, clock.instant()).toMinutes();
    }

    public long minutoAtual() {
        return minutoAtual.get();
    }

    /** Modo REAL: alinha o relógio da fábrica com o horário de Brasília. Nunca volta para trás. */
    public long sincronizar() {
        return minutoAtual.accumulateAndGet(minutosReais(), Math::max);
    }

    /** Modo ACELERADO (demonstração): avança alguns minutos por ciclo. */
    public long avancar(long minutos) {
        return minutoAtual.addAndGet(minutos);
    }

    /** Minuto da fábrica → data. */
    public Instant instante(long minuto) {
        return minutoZero.plus(Duration.ofMinutes(minuto));
    }

    public Instant agora() {
        return instante(minutoAtual());
    }

    /** Dia da fábrica (0 = o dia em que o serviço subiu). */
    public long dia(long minuto) {
        return Math.floorDiv(minuto, 1440);
    }

    /** Data → minuto da fábrica (pode ser negativo, se for antes do minuto zero). */
    public long paraMinuto(Instant instante) {
        return Duration.between(minutoZero, instante).toMinutes();
    }
}
