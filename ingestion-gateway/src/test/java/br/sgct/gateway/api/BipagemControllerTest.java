package br.sgct.gateway.api;

import br.sgct.common.OrdemPinturaMsg;
import br.sgct.gateway.servico.MotorInvalidoException;
import br.sgct.gateway.servico.MotorJaBipadoException;
import br.sgct.gateway.servico.MotorNaoEncontradoException;
import br.sgct.gateway.servico.ResultadoBipagem;
import br.sgct.gateway.servico.ServicoBipagem;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Camada HTTP da bipagem: cada erro do negócio precisa virar o código HTTP certo para a tela do operador. */
@WebMvcTest(BipagemController.class)
class BipagemControllerTest {

    @Autowired MockMvc mvc;
    @MockBean ServicoBipagem servico;

    private org.springframework.test.web.servlet.ResultActions bipar(String codigo) throws Exception {
        return mvc.perform(post("/api/bipagem").contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"" + codigo + "\"}"));
    }

    @Test
    void bipagemAceitaDevolve202ComOMotor() throws Exception {
        OrdemPinturaMsg msg = new OrdemPinturaMsg("OP-1", "MOT-1",
                List.of(new OrdemPinturaMsg.Etapa("ACABAMENTO", "5001", 50)), Instant.now(), Instant.now(), "BIPAGEM");
        when(servico.bipar(eq("OP-1"), any(Instant.class)))
                .thenReturn(new ResultadoBipagem("OP-1", ResultadoBipagem.Situacao.ENVIADO, msg));
        bipar("OP-1").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.situacao").value("ENVIADO"))
                .andExpect(jsonPath("$.ordem.roteiro[0].tinta").value("5001"));
    }

    @Test
    void erpForaDoArTambemDa202MasComoPendente() throws Exception {
        when(servico.bipar(eq("OP-2"), any(Instant.class)))
                .thenReturn(new ResultadoBipagem("OP-2", ResultadoBipagem.Situacao.PENDENTE_ERP, null));
        bipar("OP-2").andExpect(status().isAccepted()).andExpect(jsonPath("$.situacao").value("PENDENTE_ERP"));
    }

    @Test
    void motorQueNaoExisteNoErpDa404() throws Exception {
        when(servico.bipar(eq("OP-X"), any(Instant.class))).thenThrow(new MotorNaoEncontradoException("OP-X"));
        bipar("OP-X").andExpect(status().isNotFound());
    }

    @Test
    void bipagemRepetidaDa409() throws Exception {
        when(servico.bipar(eq("OP-1"), any(Instant.class))).thenThrow(new MotorJaBipadoException("OP-1"));
        bipar("OP-1").andExpect(status().isConflict());
    }

    @Test
    void dadoInvalidoDa400() throws Exception {
        when(servico.bipar(eq("???"), any(Instant.class))).thenThrow(new MotorInvalidoException("código ilegível"));
        bipar("???").andExpect(status().isBadRequest());
    }
}
