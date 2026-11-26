package br.sgct.common.seguranca;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Filtro da chave de API. Sem servidor e sem Mockito: requisição e resposta são "dublês" feitos com
 * {@link Proxy}, que respondem só aos métodos que o filtro usa.
 */
class FiltroChaveApiTest {

    private static final String PAINEL = "http://localhost:8084";

    private final FiltroChaveApi filtro = new FiltroChaveApi(
            new RegrasAcesso().exigir("/api/", "chave-gestor"), List.of(PAINEL));

    /** O que o filtro escreveu na resposta. */
    private static final class Resposta {
        final Map<String, String> cabecalhos = new HashMap<>();
        int status = 200;
        final StringWriter corpo = new StringWriter();

        HttpServletResponse dubla() {
            return (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{HttpServletResponse.class}, (p, m, a) -> switch (m.getName()) {
                        case "setHeader", "addHeader" -> { cabecalhos.put((String) a[0], (String) a[1]); yield null; }
                        case "setStatus" -> { status = (int) a[0]; yield null; }
                        case "getWriter" -> new PrintWriter(corpo, true);
                        default -> null;
                    });
        }
    }

    private static HttpServletRequest requisicao(String metodo, String caminho, String chave, String origem) {
        return (HttpServletRequest) Proxy.newProxyInstance(FiltroChaveApiTest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (p, m, a) -> switch (m.getName()) {
                    case "getMethod" -> metodo;
                    case "getRequestURI" -> caminho;
                    case "getHeader" -> RegrasAcesso.CABECALHO.equals(a[0]) ? chave : "Origin".equals(a[0]) ? origem : null;
                    default -> null;
                });
    }

    @Test
    void comAChaveCertaARequisicaoSegue() throws Exception {
        Resposta r = new Resposta();
        boolean[] seguiu = {false};
        filtro.doFilter(requisicao("POST", "/api/regra/ATCS", "chave-gestor", PAINEL), r.dubla(), (req, resp) -> seguiu[0] = true);
        assertTrue(seguiu[0]);
        assertEquals(200, r.status);
    }

    @Test
    void semChaveDa401EOPainelConsegueLerOErro() throws Exception {
        Resposta r = new Resposta();
        boolean[] seguiu = {false};
        filtro.doFilter(requisicao("POST", "/api/regra/ATCS", null, PAINEL), r.dubla(), (req, resp) -> seguiu[0] = true);
        assertFalse(seguiu[0]);
        assertEquals(401, r.status);
        assertEquals(PAINEL, r.cabecalhos.get("Access-Control-Allow-Origin"), "devolve a origem do painel, não \"*\"");
        assertTrue(r.corpo.toString().contains("401"));
    }

    @Test
    void outroSiteNaoRecebeOCabecalhoDeCors() throws Exception {
        Resposta r = new Resposta();
        filtro.doFilter(requisicao("POST", "/api/regra/ATCS", null, "http://site-qualquer.example"), r.dubla(), (req, resp) -> { });
        assertEquals(401, r.status);
        assertNull(r.cabecalhos.get("Access-Control-Allow-Origin"));
    }
}
