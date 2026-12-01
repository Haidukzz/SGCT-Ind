package br.sgct.engine.api;

import br.sgct.core.regras.TipoRegra;
import br.sgct.engine.dominio.MotorPinturaRepository;
import br.sgct.engine.servico.MotorSequenciamento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Testa só a camada HTTP do Engine (sem banco, sem Kafka): o serviço é substituído por um "mock". */
@WebMvcTest(FabricaController.class)
class FabricaControllerTest {

    @Autowired MockMvc mvc;
    @MockBean MotorSequenciamento motor;
    @MockBean MotorPinturaRepository repositorio;

    @Test
    void marcarUrgenteDeMotorNoSetor() throws Exception {
        when(motor.definirUrgente("OP-1", true)).thenReturn(true);
        mvc.perform(put("/api/motores/OP-1/urgente/true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.urgente").value(true));
    }

    @Test
    void motorForaDoSetorDa404() throws Exception {
        when(motor.definirUrgente("OP-X", true)).thenReturn(false);
        mvc.perform(put("/api/motores/OP-X/urgente/true")).andExpect(status().isNotFound());
    }

    @Test
    void trocarRegraParaAtcs() throws Exception {
        mvc.perform(put("/api/regra/ATCS")).andExpect(status().isOk()).andExpect(jsonPath("$.regra").value("ATCS"));
        verify(motor).trocarRegra(TipoRegra.ATCS);
    }

    @Test
    void regraInexistenteDa400() throws Exception {
        mvc.perform(put("/api/regra/QUALQUER")).andExpect(status().isBadRequest());
    }

    @Test
    void avancarTempoChamaOMotor() throws Exception {
        when(motor.avancarTempo(30)).thenReturn(630L);
        mvc.perform(post("/api/tempo/avancar").param("minutos", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minutoFabrica").value(630));
        verify(motor).avancarTempo(30);
    }

    @Test
    void avancarTempoForaDoLimiteDa400() throws Exception {
        mvc.perform(post("/api/tempo/avancar").param("minutos", "0")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/tempo/avancar").param("minutos", "481")).andExpect(status().isBadRequest());
    }

    @Test
    void cabineInexistenteDa404() throws Exception {
        when(motor.definirParada("CABINE-99", true)).thenReturn(false);
        mvc.perform(post("/api/postos/CABINE-99/parar")).andExpect(status().isNotFound());
    }
}
