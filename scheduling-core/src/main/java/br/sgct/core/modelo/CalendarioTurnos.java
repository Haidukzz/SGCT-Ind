package br.sgct.core.modelo;

import java.util.ArrayList;
import java.util.List;

/**
 * Pausas fixas do dia (café, almoço, troca de turno). Durante uma pausa nenhuma cabine
 * COMEÇA uma camada nova; a que já está pintando termina normalmente.
 *
 * <p>Formato de configuração: {@code "09:00-09:15,12:00-13:00,15:00-15:15"}.
 * Os minutos contam a partir da meia-noite (mesmo "minuto zero" do resto do sistema),
 * e as pausas se repetem todos os dias.
 */
public final class CalendarioTurnos {

    /** Uma pausa: [inicio, fim) em minutos do dia (0 a 1440). */
    public record Pausa(int inicio, int fim) {
        public Pausa {
            if (inicio < 0 || fim > Tarefa.MINUTOS_DIA || inicio >= fim) {
                throw new IllegalArgumentException("Pausa inválida: " + inicio + "–" + fim);
            }
        }

        boolean contem(int minutoDoDia) {
            return minutoDoDia >= inicio && minutoDoDia < fim;
        }
    }

    private static final CalendarioTurnos SEM_PAUSAS = new CalendarioTurnos(List.of());

    private final List<Pausa> pausas;

    public CalendarioTurnos(List<Pausa> pausas) {
        this.pausas = List.copyOf(pausas);
    }

    public static CalendarioTurnos semPausas() {
        return SEM_PAUSAS;
    }

    /** Lê "HH:mm-HH:mm,HH:mm-HH:mm". Texto vazio ou nulo = sem pausas. */
    public static CalendarioTurnos de(String texto) {
        if (texto == null || texto.isBlank()) return SEM_PAUSAS;
        List<Pausa> lista = new ArrayList<>();
        for (String trecho : texto.split(",")) {
            String[] partes = trecho.trim().split("-");
            if (partes.length != 2) throw new IllegalArgumentException("Pausa mal escrita: '" + trecho + "'");
            lista.add(new Pausa(minutos(partes[0]), minutos(partes[1])));
        }
        return new CalendarioTurnos(lista);
    }

    private static int minutos(String hhmm) {
        String[] p = hhmm.trim().split(":");
        return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    /** O minuto (contado desde o minuto zero) cai dentro de uma pausa? */
    public boolean emPausa(long minuto) {
        return pausaEm(minuto) != null;
    }

    /** Minuto em que a pausa atual termina, ou o próprio minuto se não houver pausa. */
    public long fimDaPausa(long minuto) {
        Pausa p = pausaEm(minuto);
        if (p == null) return minuto;
        long inicioDoDia = minuto - Math.floorMod(minuto, Tarefa.MINUTOS_DIA);
        return inicioDoDia + p.fim();
    }

    private Pausa pausaEm(long minuto) {
        int doDia = (int) Math.floorMod(minuto, Tarefa.MINUTOS_DIA);
        for (Pausa p : pausas) if (p.contem(doDia)) return p;
        return null;
    }

    public List<Pausa> pausas() {
        return pausas;
    }

    public String descrever() {
        if (pausas.isEmpty()) return "sem pausas";
        StringBuilder sb = new StringBuilder();
        for (Pausa p : pausas) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(String.format("%02d:%02d–%02d:%02d", p.inicio() / 60, p.inicio() % 60, p.fim() / 60, p.fim() % 60));
        }
        return sb.toString();
    }
}
