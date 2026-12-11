package com.mikedev.mutxamelcf.mvc.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mikedev.mutxamelcf.service.UsuarioAppService;

class UltimoAccesoRegistradorTest {

    /** Reloj que se mueve a mano. */
    private static final class RelojManual extends Clock {
        private Instant ahora = Instant.parse("2026-12-11T10:00:00Z");

        void avanzar(Duration d) {
            ahora = ahora.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    private UsuarioAppService usuarios;
    private RelojManual reloj;
    private UltimoAccesoRegistrador registrador;

    @BeforeEach
    void setUp() {
        usuarios = mock(UsuarioAppService.class);
        reloj = new RelojManual();
        Executor mismoHilo = Runnable::run;
        registrador = new UltimoAccesoRegistrador(usuarios, Duration.ofMinutes(10), reloj, mismoHilo);
    }

    @Test
    void laPrimeraPeticionEscribe() {
        registrador.registrarUso(7);

        verify(usuarios).actualizarUltimoAcceso(7);
    }

    @Test
    void otraDentroDeLosDiezMinutosNoEscribe() {
        registrador.registrarUso(7);
        reloj.avanzar(Duration.ofMinutes(9));
        registrador.registrarUso(7);

        verify(usuarios, times(1)).actualizarUltimoAcceso(7);
    }

    @Test
    void pasadosLosDiezMinutosVuelveAEscribir() {
        registrador.registrarUso(7);
        reloj.avanzar(Duration.ofMinutes(10));
        registrador.registrarUso(7);

        verify(usuarios, times(2)).actualizarUltimoAcceso(7);
    }

    @Test
    void cadaUsuarioTieneSuPropioIntervalo() {
        registrador.registrarUso(7);
        registrador.registrarUso(8);

        verify(usuarios).actualizarUltimoAcceso(7);
        verify(usuarios).actualizarUltimoAcceso(8);
    }

    @Test
    void siElDaoFallaNoPropagaYSeReintentaEnLaSiguientePeticion() {
        doThrow(new RuntimeException("bd caida")).when(usuarios).actualizarUltimoAcceso(anyInt());

        assertThatCode(() -> registrador.registrarUso(7)).doesNotThrowAnyException();

        registrador.registrarUso(7);
        verify(usuarios, times(2)).actualizarUltimoAcceso(7);
    }

    @Test
    void elMapaPurgaLasEntradasDeMasDeUnDia() {
        registrador.registrarUso(1);
        registrador.registrarUso(2);
        assertThat(registrador.entradasEnMemoria()).isEqualTo(2);

        reloj.avanzar(Duration.ofHours(25));
        registrador.registrarUso(3);

        assertThat(registrador.entradasEnMemoria()).isEqualTo(1);
    }

    @Test
    void sinEscrituraSiNoSeLlama() {
        verifyNoInteractions(usuarios);
        verify(usuarios, never()).actualizarUltimoAcceso(anyInt());
    }
}
