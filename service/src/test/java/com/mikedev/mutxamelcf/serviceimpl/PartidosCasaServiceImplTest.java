package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mikedev.mutxamelcf.dao.CoordinacionDao;
import com.mikedev.mutxamelcf.model.PartidoCasaFila;
import com.mikedev.mutxamelcf.model.PartidoCoordinacion;
import com.mikedev.mutxamelcf.model.PartidosCasaResponse;

class PartidosCasaServiceImplTest {

    private static final LocalDate VIERNES = LocalDate.of(2026, 12, 18);
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 21);
    private static final String ELS_OMS = "Polideportivo Mutxamel \"Els Oms\" Fútbol";

    private final CoordinacionDao dao = mock(CoordinacionDao.class);
    // Jueves 17/12/2026: el fin de semana de referencia es el que empieza el viernes 18
    private final Clock reloj = Clock.fixed(Instant.parse("2026-12-17T10:00:00Z"), ZoneId.of("UTC"));
    private final PartidosCasaServiceImpl servicio = new PartidosCasaServiceImpl(dao, reloj);

    private static PartidoCoordinacion partido(long id, String equipo, String rival, LocalDate dia, String hora,
            boolean local, boolean cancelado, String campo, String modalidad, String origen) {
        return new PartidoCoordinacion(id, 10L + id, equipo, rival, dia, hora, local, cancelado, null, null, id == 1,
                campo, "Alevín", modalidad, "3", 7L, 2L, origen, 12, "Alevín Primera");
    }

    private PartidosCasaResponse consultar(PartidoCoordinacion... partidos) {
        when(dao.partidosEntre(VIERNES, LUNES)).thenReturn(List.of(partidos));
        return servicio.partidosEnCasa(null);
    }

    @Test
    void elFinDeSemanaPorDefectoEsElDeFinDeSemanaViernes() {
        PartidosCasaResponse r = consultar();

        verify(dao).partidosEntre(VIERNES, LUNES);
        assertThat(r.viernes()).isEqualTo("2026-12-18");
        assertThat(r.sabado()).isEqualTo("2026-12-19");
        assertThat(r.domingo()).isEqualTo("2026-12-20");
        assertThat(r.lunes()).isEqualTo("2026-12-21");
    }

    @Test
    void unaFechaDelFinDeSemanaElegidoDaSuViernesYSoloSePideEsaConsulta() {
        when(dao.partidosEntre(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 28))).thenReturn(List.of());

        assertThat(servicio.partidosEnCasa(LocalDate.of(2026, 12, 26)).viernes()).isEqualTo("2026-12-25");
    }

    @Test
    void losPartidosFueraCanceladosYConRivalRetiradoNoSalen() {
        PartidosCasaResponse r = consultar(
                partido(1, "Alevín A", "C.D. Uno", LocalDate.of(2026, 12, 19), "10:00", true, false, ELS_OMS, "F8", "FFCV"),
                partido(2, "Alevín B", "Dos", LocalDate.of(2026, 12, 19), "10:00", false, false, "Otro", "F8", "FFCV"),
                partido(3, "Alevín C", "Tres", LocalDate.of(2026, 12, 19), "10:00", true, true, ELS_OMS, "F8", "FFCV"),
                partido(4, "Alevín D", "Cuatro (Retirado)", LocalDate.of(2026, 12, 19), "10:00", true, false, ELS_OMS, "F8",
                        "FFCV"));

        assertThat(r.partidos()).extracting(PartidoCasaFila::id).containsExactly(1L);
    }

    @Test
    void clasificaCadaPartidoYCompletaLaFicha() {
        PartidosCasaResponse r = consultar(
                partido(1, "Juvenil A", "C.D. Uno", LocalDate.of(2026, 12, 20), "09:30:00", true, false, ELS_OMS, "F11", "FFCV"),
                partido(2, "Alevín A", "Dos", LocalDate.of(2026, 12, 19), null, true, false, "Hogar Provincial", "F8", "MANUAL"));

        // Por día y hora: el del sábado sin hora va después de los que tienen hora ese día, pero antes que el domingo
        assertThat(r.partidos()).extracting(PartidoCasaFila::id).containsExactly(2L, 1L);

        PartidoCasaFila sinHora = r.partidos().get(0);
        assertThat(sinHora.columna()).isEqualTo("HOGAR");
        assertThat(sinHora.hora()).isNull();
        assertThat(sinHora.oficial()).isFalse();
        assertThat(sinHora.competicion()).isNull();

        PartidoCasaFila oficial = r.partidos().get(1);
        assertThat(oficial.columna()).isEqualTo("F11");
        assertThat(oficial.hora()).isEqualTo("09:30");
        assertThat(oficial.rival()).isEqualTo("Uno");
        assertThat(oficial.dia()).isEqualTo("2026-12-20");
        assertThat(oficial.diaSemana()).isEqualTo(7);
        assertThat(oficial.oficial()).isTrue();
        assertThat(oficial.competicion()).isEqualTo("Alevín Primera");
        assertThat(oficial.jornada()).isEqualTo(12);
        assertThat(oficial.escudoUrl()).isEqualTo("/api/public/escudos-rivales/7?v=2");
        assertThat(oficial.convocatoria()).isTrue();
        assertThat(oficial.categoria()).isEqualTo("Alevín");
        assertThat(oficial.ordenEquipo()).isEqualTo(3);
    }

    @Test
    void laHoraSeNormalizaAHoraYMinutos() {
        assertThat(PartidosCasaServiceImpl.hora("9:30")).isEqualTo("09:30");
        assertThat(PartidosCasaServiceImpl.hora("17:00:00")).isEqualTo("17:00");
        assertThat(PartidosCasaServiceImpl.hora(" ")).isNull();
        assertThat(PartidosCasaServiceImpl.hora(null)).isNull();
        assertThat(PartidosCasaServiceImpl.hora("por confirmar")).isNull();
    }
}
