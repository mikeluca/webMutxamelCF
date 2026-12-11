package com.mikedev.mutxamelcf.mvc.config;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.context.SecurityContextHolder;

import com.mikedev.mutxamelcf.model.RolApp;
import com.mikedev.mutxamelcf.model.UsuarioApp;
import com.mikedev.mutxamelcf.service.JwtService;
import com.mikedev.mutxamelcf.service.UsuarioAppService;

/** La última vez en la app se anota desde el filtro JWT: solo con token válido y solo en /api/app/**. */
class JwtAuthenticationFilterUltimoAccesoTest {

    @RestController
    static class Controlador {
        @GetMapping({ "/api/app/inicio", "/api/public/algo" })
        String ok() {
            return "ok";
        }

        @PostMapping("/api/app/dispositivos")
        String dispositivos() {
            return "ok";
        }
    }

    private JwtService jwtService;
    private UsuarioAppService usuarioAppService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        usuarioAppService = mock(UsuarioAppService.class);

        Executor mismoHilo = Runnable::run;
        UltimoAccesoRegistrador registrador = new UltimoAccesoRegistrador(usuarioAppService, Duration.ofMinutes(10),
                Clock.systemUTC(), mismoHilo);

        when(jwtService.esValido("bueno")).thenReturn(true);
        when(jwtService.extraerUsuarioId("bueno")).thenReturn(5);
        UsuarioApp usuario = new UsuarioApp();
        usuario.setActivo(true);
        when(usuarioAppService.obtenerPorId(5)).thenReturn(usuario);
        RolApp rol = new RolApp();
        rol.setCodigo("JUGADOR");
        when(usuarioAppService.obtenerRoles(5)).thenReturn(List.of(rol));

        mvc = MockMvcBuilders.standaloneSetup(new Controlador())
                .addFilters(new JwtAuthenticationFilter(jwtService, usuarioAppService, registrador)).build();
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unaPeticionAutenticadaActualizaLaFecha() throws Exception {
        mvc.perform(get("/api/app/inicio").header("Authorization", "Bearer bueno")).andExpect(status().isOk());

        verify(usuarioAppService).actualizarUltimoAcceso(5);
    }

    @Test
    void laSegundaDentroDelIntervaloNoEscribe() throws Exception {
        mvc.perform(get("/api/app/inicio").header("Authorization", "Bearer bueno")).andExpect(status().isOk());
        SecurityContextHolder.clearContext();
        mvc.perform(get("/api/app/inicio").header("Authorization", "Bearer bueno")).andExpect(status().isOk());

        verify(usuarioAppService, times(1)).actualizarUltimoAcceso(5);
    }

    @Test
    void unaRutaPublicaNoEscribe() throws Exception {
        mvc.perform(get("/api/public/algo").header("Authorization", "Bearer bueno")).andExpect(status().isOk());

        verify(usuarioAppService, never()).actualizarUltimoAcceso(anyInt());
    }

    @Test
    void sinTokenOConTokenInvalidoNoEscribe() throws Exception {
        mvc.perform(get("/api/app/inicio")).andExpect(status().isOk());
        when(jwtService.esValido("malo")).thenReturn(false);
        mvc.perform(get("/api/app/inicio").header("Authorization", "Bearer malo")).andExpect(status().isOk());

        verify(usuarioAppService, never()).actualizarUltimoAcceso(anyInt());
    }

    @Test
    void elRegistroDelTokenDeNotificacionesQueHaceLaAppSolaNoCuenta() throws Exception {
        mvc.perform(post("/api/app/dispositivos").header("Authorization", "Bearer bueno")).andExpect(status().isOk());

        verify(usuarioAppService, never()).actualizarUltimoAcceso(anyInt());
    }

    @Test
    void siElDaoLanzaUnaExcepcionLaPeticionRespondeIgual() throws Exception {
        doThrow(new RuntimeException("bd caida")).when(usuarioAppService).actualizarUltimoAcceso(anyInt());

        mvc.perform(get("/api/app/inicio").header("Authorization", "Bearer bueno")).andExpect(status().isOk());

        verify(usuarioAppService).actualizarUltimoAcceso(5);
    }
}
