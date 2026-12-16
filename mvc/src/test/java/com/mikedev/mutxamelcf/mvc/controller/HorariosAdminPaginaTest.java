package com.mikedev.mutxamelcf.mvc.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.CuadranteClubResponse;
import com.mikedev.mutxamelcf.model.EquipoSinHorarioResponse;
import com.mikedev.mutxamelcf.model.HorarioClubResponse;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoActualizarRequest;
import com.mikedev.mutxamelcf.model.HorarioEntrenamientoCrearRequest;
import com.mikedev.mutxamelcf.model.HorarioOperacionResponse;
import com.mikedev.mutxamelcf.model.ResumenHorario;
import com.mikedev.mutxamelcf.model.TemporadaDTO;
import com.mikedev.mutxamelcf.service.HorarioEntrenamientoService;
import com.mikedev.mutxamelcf.service.TemporadaService;

/** La pantalla /admin/horarios del panel con la plantilla y la seguridad reales. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HorariosAdminPaginaTest {

    @MockBean
    private FirebaseApp firebaseApp;
    @MockBean
    private HorarioEntrenamientoService horarioService;
    @MockBean
    private TemporadaService temporadaService;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void datos() {
        reset(horarioService, temporadaService);

        TemporadaDTO actual = new TemporadaDTO();
        actual.setId(5L);
        actual.setNombre("2026/2027");
        actual.setFechaInicio(Date.valueOf("2026-08-01"));
        actual.setFechaFin(Date.valueOf("2027-06-30"));

        when(temporadaService.obtenerTodos()).thenReturn(List.of(actual));
        when(temporadaService.obtenerTemporadaActiva()).thenReturn(actual);
        when(temporadaService.obtenerPorId(5L)).thenReturn(actual);
        when(horarioService.cuadranteClub(5L)).thenReturn(new CuadranteClubResponse(5L,
                List.of(new HorarioClubResponse(20L, 10L, "Alevín A", "Alevín", 1, 2, "18:00", "19:30", "Els Oms", true)),
                List.of(new EquipoSinHorarioResponse(11L, "Alevín B", "Alevín")), List.of("Els Oms")));
    }

    @Test
    void superYAdminVenElCuadranteConSusDatosYElMenuTraeLaEntrada() throws Exception {
        for (String rol : List.of("SUPER", "ADMIN")) {
            mockMvc.perform(get("/admin/horarios").with(user("u").roles(rol)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Horarios de entrenamiento")))
                    .andExpect(content().string(containsString("Alev\\u00EDn A")))
                    .andExpect(content().string(containsString("Alev\\u00EDn B")))
                    .andExpect(content().string(containsString("Nuevo horario")))
                    .andExpect(content().string(containsString("href=\"/admin/horarios\"")));
        }
    }

    @Test
    void laOficinaYElResto_NoEntran() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("o").roles("OFICINA"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/horarios").with(user("e").roles("ENTRENADOR"))).andExpect(status().isForbidden());
    }

    @Test
    void crearLlamaAlServicioConElUsuarioDelPanelYMuestraElResumen() throws Exception {
        when(horarioService.crear(eq(null), eq("coordi"), any()))
                .thenReturn(new HorarioOperacionResponse(null, ResumenHorario.NINGUNO));

        mockMvc.perform(post("/admin/horarios/guardar").with(user("coordi").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("equipoId", "10").param("diaSemana", "2").param("hora", "18:00")
                .param("horaFin", "19:30").param("lugar", "Els Oms").param("activo", "on"))
                .andExpect(redirectedUrl("/admin/horarios?temporadaId=5"))
                .andExpect(flash().attribute("mensaje", containsString("Horario guardado. Sesiones actualizadas: 0, "
                        + "borradas: 0, canceladas: 0. El equipo recibirá el aviso en unos minutos.")));

        ArgumentCaptor<HorarioEntrenamientoCrearRequest> captor = ArgumentCaptor
                .forClass(HorarioEntrenamientoCrearRequest.class);
        verify(horarioService).crear(eq(null), eq("coordi"), captor.capture());
        assertThat(captor.getValue().getEquipoId()).isEqualTo(10L);
        assertThat(captor.getValue().getHoraFin()).isEqualTo("19:30");
        assertThat(captor.getValue().getLugar()).isEqualTo("Els Oms");
    }

    @Test
    void editarEnviaLaHoraFinVaciaComoBorradoYLaCasillaActivo() throws Exception {
        when(horarioService.actualizar(eq(null), eq("admin"), eq(20L), any()))
                .thenReturn(new HorarioOperacionResponse(null, new ResumenHorario(3, 0, 0)));

        mockMvc.perform(post("/admin/horarios/guardar").with(user("admin").roles("SUPER")).with(csrf())
                .param("id", "20").param("temporadaId", "5").param("diaSemana", "2").param("hora", "19:00")
                .param("horaFin", "").param("lugar", ""))
                .andExpect(flash().attribute("mensaje", containsString("Sesiones actualizadas: 3")));

        ArgumentCaptor<HorarioEntrenamientoActualizarRequest> captor = ArgumentCaptor
                .forClass(HorarioEntrenamientoActualizarRequest.class);
        verify(horarioService).actualizar(eq(null), eq("admin"), eq(20L), captor.capture());
        assertThat(captor.getValue().isHoraFinIndicada()).isTrue();
        assertThat(captor.getValue().getHoraFin()).isNull();
        assertThat(captor.getValue().getActivo()).isFalse();
    }

    @Test
    void unErrorDeValidacionSeMuestra() throws Exception {
        when(horarioService.crear(eq(null), eq("admin"), any()))
                .thenThrow(new IllegalArgumentException("El entrenamiento no puede durar más de 3 horas"));

        mockMvc.perform(post("/admin/horarios/guardar").with(user("admin").roles("ADMIN")).with(csrf())
                .param("temporadaId", "5").param("equipoId", "10").param("diaSemana", "2").param("hora", "18:00")
                .param("horaFin", "22:00"))
                .andExpect(flash().attribute("error", "El entrenamiento no puede durar más de 3 horas"));
    }

    @Test
    void unaTemporadaQueNoEsLaActivaEsDeSoloLectura() throws Exception {
        TemporadaDTO pasada = new TemporadaDTO();
        pasada.setId(4L);
        pasada.setNombre("2025/2026");
        when(temporadaService.obtenerPorId(4L)).thenReturn(pasada);
        when(horarioService.cuadranteClub(4L)).thenReturn(new CuadranteClubResponse(4L, List.of(), List.of(), List.of()));

        mockMvc.perform(get("/admin/horarios?temporadaId=4").with(user("u").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"btnNuevo\""))))
                .andExpect(content().string(containsString("Estás viendo la temporada 2025/2026: solo lectura. "
                        + "Los horarios se cambian en la temporada activa.")));
    }

    @Test
    void laTemporadaActivaSiTieneElBotonNuevoYNoElAvisoDeSoloLectura() throws Exception {
        mockMvc.perform(get("/admin/horarios").with(user("u").roles("ADMIN")))
                .andExpect(content().string(containsString("id=\"btnNuevo\"")))
                .andExpect(content().string(not(containsString("solo lectura. Los horarios"))));
    }
}
