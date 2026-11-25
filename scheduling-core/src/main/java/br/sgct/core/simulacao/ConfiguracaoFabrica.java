package br.sgct.core.simulacao;

import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.MatrizSetup;
import br.sgct.core.modelo.PostoTrabalho;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Layout FICTÍCIO do setor de pintura (demonstração e simulação).
 *
 * <p>Regras de operação que o layout representa:
 * <ul>
 *   <li>4 cabines. Cabines 1 e 2 (operadores experientes): ACABAMENTO.
 *       Cabines 3 e 4 (operadores mais novos): camadas de fundo, ZINCO e INTERMEDIARIO;</li>
 *   <li>a ajuda vale nos dois sentidos, SÓ quando a cabine está ociosa: cabines 1 e 2 podem fazer fundo,
 *       e cabines 3 e 4 podem fazer acabamento (a preferência delas continua sendo o fundo);</li>
 *   <li>entre uma camada e a próxima do mesmo motor há um tempo de cura;</li>
 *   <li>os motores esperam num PULMÃO com capacidade limitada (fila física na entrada da pintura).</li>
 * </ul>
 * Tempos de pintura (zinco 7, intermediário 7, acabamento 10 min), troca (20 min), cura (2 h) e
 * capacidade do pulmão (40 motores) são valores APROXIMADOS do processo, liberados para o protótipo.
 * Catálogo de tintas, proporção de roteiros, prazos e chegadas são FICTÍCIOS.
 *
 * @param cabines   cabines e o que cada uma faz
 * @param setup     tempos de troca de tinta e de camada
 * @param curaMin   cura entre camadas do mesmo motor (min)
 * @param camadas   tempo de pintura e catálogo de tintas (com peso de ocorrência) por camada
 * @param roteiros  tipos de roteiro e o peso de ocorrência de cada um
 * @param capacidadePulmao motores que cabem no setor (esperando, pintando ou em cura)
 * @param inicioTurno      minuto do dia em que o 1º turno começa (06:00 = 360)
 * @param fimTurno         minuto do dia em que o último turno termina (22:00 = 1320); fora disso
 *                         ninguém pinta, mas a cura continua correndo
 */
public record ConfiguracaoFabrica(List<Cabine> cabines, MatrizSetup setup, long curaMin,
                                  Map<Camada, CatalogoCamada> camadas, List<TipoRoteiro> roteiros,
                                  int capacidadePulmao, int inicioTurno, int fimTurno) {

    public record Cabine(String id, String grupo, Set<Camada> principais, Set<Camada> ajuda) {
    }

    public record CatalogoCamada(int tempoMinimo, int tempoMaximo, Map<String, Integer> tintas) {
        public double tempoMedio() {
            return (tempoMinimo + tempoMaximo) / 2.0;
        }
    }

    public record TipoRoteiro(List<Camada> camadas, int peso) {
    }

    public static final String GRUPO_ACABAMENTO = "ACABAMENTO";
    public static final String GRUPO_FUNDO = "FUNDO";

    public static ConfiguracaoFabrica demonstracao() {
        Set<Camada> fundo = EnumSet.of(Camada.ZINCO, Camada.INTERMEDIARIO);
        Set<Camada> acabamento = EnumSet.of(Camada.ACABAMENTO);
        return new ConfiguracaoFabrica(
                List.of(new Cabine("CABINE-01", GRUPO_ACABAMENTO, acabamento, fundo),
                        new Cabine("CABINE-02", GRUPO_ACABAMENTO, acabamento, fundo),
                        // 3 e 4: preferência pelo fundo; acabamento só como ajuda, quando livres
                        new Cabine("CABINE-03", GRUPO_FUNDO, fundo, acabamento),
                        new Cabine("CABINE-04", GRUPO_FUNDO, fundo, acabamento)),
                new MatrizSetup(20, 20),                 // troca de tinta 20 min; troca de camada 20 min
                120,                                     // cura de 2 h entre camadas
                Map.of(Camada.ZINCO, new CatalogoCamada(7, 7, Map.of("ZN-01", 1)),
                        Camada.INTERMEDIARIO, new CatalogoCamada(7, 7, Map.of("INT-CINZA", 3, "INT-BEGE", 1)),
                        Camada.ACABAMENTO, new CatalogoCamada(10, 10, Map.of(
                                "5001", 20, "5009", 15, "7003", 15, "7032", 15, "7035", 15, "6011", 10, "9005", 10))),
                List.of(new TipoRoteiro(List.of(Camada.ACABAMENTO), 40),
                        new TipoRoteiro(List.of(Camada.INTERMEDIARIO, Camada.ACABAMENTO), 30),
                        new TipoRoteiro(List.of(Camada.ZINCO, Camada.ACABAMENTO), 10),
                        new TipoRoteiro(List.of(Camada.ZINCO, Camada.INTERMEDIARIO, Camada.ACABAMENTO), 20)),
                40,                                      // pulmão: cabem uns 40 motores
                6 * 60, 22 * 60);                        // 2 turnos: 06:00 às 22:00 (horário fictício)
    }

    /** Cópia com outra matriz de setup (análise de sensibilidade). */
    /** Minutos de trabalho por dia (2 turnos ≈ 16 h). */
    public int minutosTrabalhoPorDia() {
        return fimTurno - inicioTurno;
    }

    /** Horário sem trabalho (noite) como pausas de calendário: ninguém COMEÇA camada nova. */
    public br.sgct.core.modelo.CalendarioTurnos foraDoTurno() {
        java.util.List<br.sgct.core.modelo.CalendarioTurnos.Pausa> pausas = new java.util.ArrayList<>();
        if (fimTurno < 1440) pausas.add(new br.sgct.core.modelo.CalendarioTurnos.Pausa(fimTurno, 1440));
        if (inicioTurno > 0) pausas.add(new br.sgct.core.modelo.CalendarioTurnos.Pausa(0, inicioTurno));
        return new br.sgct.core.modelo.CalendarioTurnos(pausas);
    }

    /** Prazo de um dia de calendário: o fim do último turno daquele dia ("fim da ordem"). */
    public long prazoDoDia(long dia) {
        return dia * 1440 + fimTurno;
    }

    public ConfiguracaoFabrica comSetup(MatrizSetup novo) {
        return new ConfiguracaoFabrica(cabines, novo, curaMin, camadas, roteiros, capacidadePulmao, inicioTurno, fimTurno);
    }

    /** Cria os objetos de cabine com setup e camadas. */
    public List<PostoTrabalho> criarPostos() {
        List<PostoTrabalho> postos = new ArrayList<>();
        for (Cabine c : cabines) {
            postos.add(new PostoTrabalho(c.id(), c.grupo(), setup, c.principais(), c.ajuda()));
        }
        return postos;
    }

    /** Grupo de cabines que faz a camada como trabalho principal. */
    public String grupoDa(Camada camada) {
        return cabines.stream().filter(c -> c.principais().contains(camada)).map(Cabine::grupo)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Nenhuma cabine faz " + camada));
    }

    public Set<String> grupos() {
        Set<String> g = new LinkedHashSet<>();
        cabines.forEach(c -> g.add(c.grupo()));
        return g;
    }

    public long cabinesDoGrupo(String grupo) {
        return cabines.stream().filter(c -> c.grupo().equals(grupo)).count();
    }

    /** A tinta existe no catálogo daquela camada? */
    public boolean tintaValida(Camada camada, String tinta) {
        CatalogoCamada c = camadas.get(camada);
        return c != null && c.tintas().containsKey(tinta);
    }
}
