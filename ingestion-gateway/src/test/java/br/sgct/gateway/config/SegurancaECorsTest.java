package br.sgct.gateway.config;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Chave de API e CORS deste serviço: só o painel (origem da lista) pode chamar a API pelo navegador. */
class SegurancaECorsTest {

    private static final String PAINEL = "http://localhost:8084";

    private final Filter filtro = new SegurancaConfig().filtroChaveApi("chave-gestor", "chave-operador", new String[]{PAINEL});

    private MockHttpServletResponse chamar(String chave, String origem) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/erp-simulado/motores");
        if (chave != null) req.addHeader("X-API-Key", chave);
        if (origem != null) req.addHeader("Origin", origem);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filtro.doFilter(req, resp, new MockFilterChain());
        return resp;
    }

    @Test
    void comChaveDoGestorPassa() throws Exception {
        assertEquals(200, chamar("chave-gestor", PAINEL).getStatus());
    }

    @Test
    void semChaveDa401ESoOPainelLeOErro() throws Exception {
        MockHttpServletResponse doPainel = chamar(null, PAINEL);
        assertEquals(401, doPainel.getStatus());
        assertEquals(PAINEL, doPainel.getHeader("Access-Control-Allow-Origin"));

        MockHttpServletResponse deOutroSite = chamar(null, "http://site-qualquer.example");
        assertEquals(401, deOutroSite.getStatus());
        assertNull(deOutroSite.getHeader("Access-Control-Allow-Origin"));
    }

    /** Expõe as regras registradas (o método é protegido no Spring). */
    private static final class Registro extends CorsRegistry {
        Map<String, CorsConfiguration> regras() {
            return getCorsConfigurations();
        }
    }

    @Test
    void corsLiberaSoAsOrigensConfiguradas() {
        Registro registro = new Registro();
        new CorsConfig(new String[]{PAINEL}).addCorsMappings(registro);
        assertEquals(List.of(PAINEL), registro.regras().get("/api/**").getAllowedOrigins());
    }
}
