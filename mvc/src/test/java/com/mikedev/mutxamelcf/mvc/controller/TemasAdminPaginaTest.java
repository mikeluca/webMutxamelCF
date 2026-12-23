package com.mikedev.mutxamelcf.mvc.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.TemaAppResponse;
import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;
import com.mikedev.mutxamelcf.model.TemasAppResponse;
import com.mikedev.mutxamelcf.service.TemaAppService;

/** Administración General → Temas con la plantilla y la seguridad reales: solo SUPER. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TemasAdminPaginaTest {

    @MockBean
    private FirebaseApp firebaseApp;
    @MockBean
    private TemaAppService temaAppService;

    @Autowired
    private MockMvc mockMvc;

    private static TemaAppResponse tema(long id, String nombre, String estado, boolean oculto, boolean gana) {
        return new TemaAppResponse(id, nombre, "NAVIDAD", "Navidad", LocalDate.of(2026, 12, 22),
                LocalDate.of(2027, 1, 6), 16, estado, oculto, gana);
    }

    @Test
    void superVeLaListaConEstadosElTemaDeHoyYLaAdvertenciaDelTapado() throws Exception {
        when(temaAppService.listar()).thenReturn(new TemasAppResponse(
                List.of(tema(1, "Verano pasado", "PASADO", false, false), tema(2, "Navidad", "ACTIVO", false, true),
                        tema(3, "Tapado", "PROXIMO", true, false)),
                new TemaArranqueActivo(2L, TemaArranque.NAVIDAD, "Navidad", LocalDate.of(2026, 12, 22),
                        LocalDate.of(2027, 1, 6))));

        mockMvc.perform(get("/admin/temas").with(user("super").roles("SUPER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tema de la app hoy: Navidad (&quot;Navidad&quot;, 22/12")))
                .andExpect(content().string(containsString("estado-activo")))
                .andExpect(content().string(containsString("estado-proximo")))
                .andExpect(content().string(containsString("estado-pasado")))
                .andExpect(content().string(containsString("etiqueta-oculto")))
                .andExpect(content().string(containsString("return confirm(")))
                .andExpect(content().string(containsString(">Día de Reyes</option>")))
                .andExpect(content().string(containsString("no son festivos")));
    }

    @Test
    void sinTemasDiceNinguno() throws Exception {
        when(temaAppService.listar()).thenReturn(new TemasAppResponse(List.of(), null));

        mockMvc.perform(get("/admin/temas").with(user("super").roles("SUPER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tema de la app hoy: ninguno")))
                .andExpect(content().string(containsString("No hay ningún tema")));
    }

    @Test
    void adminYOficinaRecibenForbiddenEnTodo() throws Exception {
        for (String rol : new String[] { "ADMIN", "OFICINA", "ENTRENADOR" }) {
            mockMvc.perform(get("/admin/temas").with(user("u").roles(rol))).andExpect(status().isForbidden());
            mockMvc.perform(post("/admin/temas/guardar").with(user("u").roles(rol)).with(csrf())
                    .param("nombre", "x")).andExpect(status().isForbidden());
            mockMvc.perform(post("/admin/temas/borrar").with(user("u").roles(rol)).with(csrf())
                    .param("id", "1")).andExpect(status().isForbidden());
        }

        verify(temaAppService, never()).crear(any(), any(), any());
        verify(temaAppService, never()).eliminar(any(), any(), any());
    }

    @Test
    void superGuardaYBorraConSuUsuarioDelPanel() throws Exception {
        when(temaAppService.crear(any(), any(), any())).thenReturn(tema(5, "Reyes", "PROXIMO", false, false));

        mockMvc.perform(post("/admin/temas/guardar").with(user("marie").roles("SUPER")).with(csrf())
                .param("nombre", "Reyes").param("tema", "REYES").param("fechaInicio", "2027-01-05")
                .param("fechaFin", "2027-01-06")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/temas"));

        verify(temaAppService).crear(eq(null), eq("marie"), any());

        mockMvc.perform(post("/admin/temas/borrar").with(user("marie").roles("SUPER")).with(csrf()).param("id", "5"))
                .andExpect(redirectedUrl("/admin/temas"));

        verify(temaAppService).eliminar(null, "marie", 5L);
    }
}
