package br.sgct.engine.integracao;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.common.Topicos;
import br.sgct.engine.dominio.MotorPinturaRepository;
import br.sgct.engine.servico.RelogioFabrica;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Teste de integração de verdade: sobe PostgreSQL e Kafka em contêineres descartáveis
 * (Testcontainers), aplica as migrações do Flyway e sobe o Engine inteiro.
 *
 * <p>Precisa de Docker. Sem Docker (ex.: notebook sem Docker Desktop) o teste é PULADO,
 * não falha. No GitHub Actions o Docker existe, então ele roda a cada push.
 *
 * <p>O relógio da fábrica é deixado quase parado (um ciclo por minuto real) para que o motor
 * de teste continue no setor enquanto o teste o consulta.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"sgct.engine.intervalo-tick-ms=60000", "sgct.engine.pausas="})
@Testcontainers(disabledWithoutDocker = true)
class EngineIntegracaoTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1")).withKraft();

    @DynamicPropertySource
    static void conexoes(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired ObjectMapper json;
    @Autowired MotorPinturaRepository motores;
    @Autowired RelogioFabrica relogio;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestRestTemplate rest;

    @Test
    void flywayCriouOEsquemaEOHibernateValidou() {
        // se o esquema do Flyway não batesse com as entidades, o contexto nem subiria (ddl-auto: validate)
        Integer migracoes = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success", Integer.class);
        assertTrue(migracoes != null && migracoes >= 1);
        Integer tabelas = jdbc.queryForObject("""
                select count(*) from information_schema.tables
                where table_name in ('motor_pintura', 'historico_etapa', 'historico_transbordo')""", Integer.class);
        assertEquals(3, tabelas);
    }

    @Test
    void motorPublicadoNoKafkaEntraNoSetorEOGestorPodeMarcarUrgente() throws Exception {
        String op = "OP-TESTE-0001";
        OrdemPinturaMsg msg = new OrdemPinturaMsg(op, "MOT-TESTE",
                List.of(new OrdemPinturaMsg.Etapa("INTERMEDIARIO", "INT-CINZA", 60),
                        new OrdemPinturaMsg.Etapa("ACABAMENTO", "5001", 50)),
                relogio.agora().plus(Duration.ofHours(8)), relogio.agora(), "TESTE");

        kafka.send(Topicos.OPS_RECEBIDAS, op, json.writeValueAsString(msg));

        // Kafka → MotoresListener → MotorSequenciamento → PostgreSQL
        await().atMost(Duration.ofSeconds(60)).until(() -> motores.existsById(op));

        var resposta = rest.exchange("/api/motores/" + op + "/urgente/true", HttpMethod.PUT, null, String.class);
        assertEquals(HttpStatus.OK, resposta.getStatusCode());
        assertTrue(motores.findById(op).orElseThrow().isUrgente(), "a marca precisa ir para o banco");

        var estado = rest.getForObject("/api/estado", String.class);
        assertTrue(estado.contains(op) && estado.contains("\"urgente\":true"), estado);

        var inexistente = rest.exchange("/api/motores/OP-NAO-EXISTE/urgente/true", HttpMethod.PUT, null, String.class);
        assertEquals(HttpStatus.NOT_FOUND, inexistente.getStatusCode());
    }

    @Test
    void gestorAdiantaORelogioDaDemonstracao() {
        long antes = relogio.minutoAtual();
        var resposta = rest.postForEntity("/api/tempo/avancar?minutos=10", null, String.class);
        assertEquals(HttpStatus.OK, resposta.getStatusCode());
        assertTrue(relogio.minutoAtual() >= antes + 10, "o relógio da fábrica precisa andar 10 minutos");

        var foraDoLimite = rest.postForEntity("/api/tempo/avancar?minutos=0", null, String.class);
        assertEquals(HttpStatus.BAD_REQUEST, foraDoLimite.getStatusCode());
    }
}
