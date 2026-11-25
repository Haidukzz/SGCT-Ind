package br.sgct.core.simulacao;

import br.sgct.core.modelo.CalendarioTurnos;
import br.sgct.core.modelo.Camada;
import br.sgct.core.modelo.Etapa;
import br.sgct.core.modelo.OrdemPintura;
import br.sgct.core.modelo.PostoTrabalho;
import br.sgct.core.modelo.Tarefa;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Gera motores e paradas de cabine FICTÍCIOS, de forma reprodutível (semente fixa).
 *
 * <p>Modelo estatístico:
 * <ul>
 *   <li>roteiro sorteado pelos pesos da configuração (só acabamento / intermediário + acabamento /
 *       zinco + intermediário + acabamento);</li>
 *   <li>tinta de cada camada sorteada pelo catálogo; tempo padrão ~ Uniforme[mín, máx] da camada;</li>
 *   <li>tempo REAL = tempo padrão × fator, fator ~ Normal(1; 0,15) limitado a [0,6; 1,8];</li>
 *   <li>chegadas: processo de Poisson com {@code motoresPorDia} motores por dia, só durante os turnos
 *       (os motores vêm da prensagem, que também para à noite);</li>
 *   <li>prazo = "fim da ordem": um DIA de calendário, valendo até o fim do último turno daquele dia.
 *       Por padrão 20% dos motores já chegam atrasados (fim da ordem 1 a 3 dias antes do dia da chegada);
 *       os demais têm fim da ordem no dia da chegada (20%), no dia seguinte (45%) ou dois dias depois (35%);</li>
 *   <li>paradas: cada cabine para em média a cada {@code mtbf} min, por Uniforme[60; 240] min.</li>
 * </ul>
 */
public class GeradorDadosSinteticos {

    /** Um motor sintético + os fatores de tempo real de cada etapa. */
    public record MotorSintetico(OrdemPintura ordem, List<Double> fatores) {
        public long tempoReal(int etapa) {
            return Math.max(1, Math.round(ordem.roteiro().get(etapa).tempoPadrao() * fatores.get(etapa)));
        }
    }

    public record Parada(String postoId, long inicio, long duracao) {
    }

    public static final double FRACAO_JA_ATRASADOS = 0.20;

    private final Random random;
    private final double fracaoJaAtrasados;

    public GeradorDadosSinteticos(long semente) {
        this(semente, FRACAO_JA_ATRASADOS);
    }

    /** @param fracaoJaAtrasados fração dos motores que já chegam atrasados à pintura */
    public GeradorDadosSinteticos(long semente, double fracaoJaAtrasados) {
        this.random = new Random(semente);
        this.fracaoJaAtrasados = fracaoJaAtrasados;
    }

    /**
     * @param motoresPorDia demanda média (ex.: 50 motores por dia)
     * @param inicioDia     dia (0, 1, 2...) em que começam as chegadas
     */
    public List<MotorSintetico> gerarMotores(int quantidade, ConfiguracaoFabrica config,
                                             double motoresPorDia, long inicioDia) {
        int porDia = config.minutosTrabalhoPorDia();
        double lambda = motoresPorDia / porDia;                     // motores por minuto de TURNO
        List<MotorSintetico> motores = new ArrayList<>(quantidade);
        double minutoDeTrabalho = 0;
        for (int n = 1; n <= quantidade; n++) {
            minutoDeTrabalho += -Math.log(1 - random.nextDouble()) / lambda;
            long w = Math.round(minutoDeTrabalho);
            long chegada = (inicioDia + w / porDia) * 1440 + config.inicioTurno() + w % porDia;
            motores.add(gerarMotor(String.format("OP-%06d", n), chegada, config));
        }
        return motores;
    }

    /** Um motor que chega no minuto {@code chegada}. */
    public MotorSintetico gerarMotor(String op, long chegada, ConfiguracaoFabrica config) {
        List<Camada> camadas = sortearRoteiro(config);
        List<Etapa> roteiro = new ArrayList<>();
        List<Double> fatores = new ArrayList<>();
        for (Camada c : camadas) {
            ConfiguracaoFabrica.CatalogoCamada cat = config.camadas().get(c);
            long p = cat.tempoMinimo() + random.nextInt(cat.tempoMaximo() - cat.tempoMinimo() + 1);
            roteiro.add(new Etapa(c, sortear(cat.tintas()), p));
            fatores.add(Math.max(0.6, Math.min(1.8, 1.0 + 0.15 * random.nextGaussian())));
        }
        long diaChegada = Math.floorDiv(chegada, 1440);
        long entrega;
        if (random.nextDouble() < fracaoJaAtrasados) {
            entrega = config.prazoDoDia(diaChegada - 1 - random.nextInt(3));          // 1 a 3 dias atrasado
        } else {
            double u = random.nextDouble();
            entrega = config.prazoDoDia(diaChegada + (u < 0.20 ? 0 : u < 0.65 ? 1 : 2));
        }
        String produto = String.format("MOT-%c%02d", (char) ('A' + random.nextInt(8)), random.nextInt(40));
        return new MotorSintetico(new OrdemPintura(op, produto, chegada, entrega, roteiro), fatores);
    }

    /** Paradas aleatórias para cada cabine entre {@code inicio} e {@code fim}. */
    public List<Parada> gerarParadas(List<PostoTrabalho> postos, long inicio, long fim, double mtbf) {
        List<Parada> paradas = new ArrayList<>();
        for (PostoTrabalho posto : postos) {
            double t = inicio;
            while (true) {
                t += -Math.log(1 - random.nextDouble()) * mtbf;
                if (t >= fim) break;
                long duracao = 60 + random.nextInt(181);
                paradas.add(new Parada(posto.id(), Math.round(t), duracao));
                t += duracao;
            }
        }
        return paradas;
    }

    private List<Camada> sortearRoteiro(ConfiguracaoFabrica config) {
        int total = config.roteiros().stream().mapToInt(ConfiguracaoFabrica.TipoRoteiro::peso).sum();
        int s = random.nextInt(total);
        for (ConfiguracaoFabrica.TipoRoteiro r : config.roteiros()) {
            s -= r.peso();
            if (s < 0) return r.camadas();
        }
        return config.roteiros().get(config.roteiros().size() - 1).camadas();
    }

    /** Sorteia uma chave pelo peso. TreeMap: ordem fixa → resultado reprodutível com a mesma semente. */
    private String sortear(Map<String, Integer> pesos) {
        TreeMap<String, Integer> ordenado = new TreeMap<>(pesos);
        int total = ordenado.values().stream().mapToInt(Integer::intValue).sum();
        int sorteio = random.nextInt(total);
        for (Map.Entry<String, Integer> e : ordenado.entrySet()) {
            sorteio -= e.getValue();
            if (sorteio < 0) return e.getKey();
        }
        return ordenado.lastKey();
    }

    /** Converte as pausas do calendário em "paradas" de todas as cabines, para simular os turnos. */
    public static List<Parada> paradasDoCalendario(CalendarioTurnos calendario, java.util.Collection<String> cabines,
                                                   long inicio, long fim) {
        List<Parada> paradas = new ArrayList<>();
        for (long dia = Math.floorDiv(inicio, Tarefa.MINUTOS_DIA); dia * Tarefa.MINUTOS_DIA < fim; dia++) {
            for (CalendarioTurnos.Pausa p : calendario.pausas()) {
                long ini = dia * Tarefa.MINUTOS_DIA + p.inicio();
                if (ini + (p.fim() - p.inicio()) <= inicio || ini >= fim) continue;
                for (String c : cabines) paradas.add(new Parada(c, ini, p.fim() - p.inicio()));
            }
        }
        return paradas;
    }

}
