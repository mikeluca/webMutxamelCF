package com.mikedev.mutxamelcf.serviceimpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mikedev.mutxamelcf.dao.EquipoGestionDao;
import com.mikedev.mutxamelcf.dao.TemaAppDao;
import com.mikedev.mutxamelcf.model.TemaApp;
import com.mikedev.mutxamelcf.model.TemaAppRequest;
import com.mikedev.mutxamelcf.model.TemaAppResponse;
import com.mikedev.mutxamelcf.model.TemaArranque;
import com.mikedev.mutxamelcf.model.TemaArranqueActivo;

/** Temas de la app: reglas de solapes, caché, validación y permisos. */
class TemaAppServiceImplTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 25);
    private static final Long ADMIN = 1L;
    private static final Long COORDINADOR = 2L;

    private TemaAppDao dao;
    private EquipoGestionDao gestion;
    private TemaAppServiceImpl service;
    private final List<TemaApp> temas = new ArrayList<>();
    private final AtomicReference<Instant> ahora = new AtomicReference<>();

    private final Clock reloj = new Clock() {
        @Override
        public ZoneId getZone() {
            return MADRID;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(ahora.get(), zone);
        }

        @Override
        public Instant instant() {
            return ahora.get();
        }
    };

    @BeforeEach
    void setUp() {
        ahora.set(HOY.atTime(12, 0).atZone(MADRID).toInstant());

        dao = mock(TemaAppDao.class);
        gestion = mock(EquipoGestionDao.class);
        when(gestion.esAdminApp(ADMIN)).thenReturn(true);

        // Como el DAO real: ordenados por inicio desc e ID desc los activos
        when(dao.obtenerActivos(any())).thenAnswer(i -> {
            LocalDate dia = i.getArgument(0);
            return temas.stream().filter(t -> t.contiene(dia))
                    .sorted(Comparator.comparing(TemaApp::getFechaInicio).reversed()
                            .thenComparing(Comparator.comparing(TemaApp::getId).reversed()))
                    .toList();
        });
        when(dao.obtenerTodos()).thenAnswer(i -> temas.stream()
                .sorted(Comparator.comparing(TemaApp::getFechaInicio).thenComparing(TemaApp::getId)).toList());
        when(dao.obtenerPorId(any())).thenAnswer(i -> temas.stream().filter(t -> t.getId().equals(i.getArgument(0)))
                .findFirst().orElse(null));
        when(dao.crear(any())).thenAnswer(i -> {
            TemaApp t = i.getArgument(0);
            t.setId(100L + temas.size());
            temas.add(t);
            return t;
        });

        service = new TemaAppServiceImpl(dao, gestion, reloj);
    }

    private TemaApp tema(long id, TemaArranque tema, String inicio, String fin) {
        TemaApp t = new TemaApp();
        t.setId(id);
        t.setNombre("Tema " + id);
        t.setTema(tema);
        t.setFechaInicio(LocalDate.parse(inicio));
        t.setFechaFin(LocalDate.parse(fin));
        temas.add(t);
        return t;
    }

    private static TemaAppRequest request(String nombre, String tema, String inicio, String fin) {
        TemaAppRequest r = new TemaAppRequest();
        r.setNombre(nombre);
        r.setTema(tema);
        r.setFechaInicio(inicio == null ? null : LocalDate.parse(inicio));
        r.setFechaFin(fin == null ? null : LocalDate.parse(fin));
        return r;
    }

    // ---- Solapes y bordes ------------------------------------------------------------------------------------------

    @Test
    void sinTemasNoHayTemaActivo() {
        assertThat(service.temaActivoHoy()).isNull();
        assertThat(service.listar().activoHoy()).isNull();
    }

    @Test
    void losExtremosEstanIncluidos() {
        tema(1, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        assertThat(service.temaActivo(LocalDate.of(2026, 12, 21))).isNull();
        assertThat(service.temaActivo(LocalDate.of(2026, 12, 22)).tema()).isEqualTo(TemaArranque.NAVIDAD);
        assertThat(service.temaActivo(LocalDate.of(2027, 1, 6)).tema()).isEqualTo(TemaArranque.NAVIDAD);
        assertThat(service.temaActivo(LocalDate.of(2027, 1, 7))).isNull();
        assertThat(service.temaActivo(null)).isNull();
    }

    @Test
    void conSolapeGanaElQueEmpiezaMasTarde() {
        tema(1, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");
        tema(2, TemaArranque.ANO_NUEVO, "2026-12-30", "2027-01-02");

        TemaArranqueActivo activo = service.temaActivo(LocalDate.of(2026, 12, 31));

        assertThat(activo.tema()).isEqualTo(TemaArranque.ANO_NUEVO);
        assertThat(activo.id()).isEqualTo(2L);
        assertThat(service.temaActivo(LocalDate.of(2026, 12, 25)).tema()).isEqualTo(TemaArranque.NAVIDAD);
    }

    @Test
    void conMismoInicioGanaElDeMayorId() {
        tema(1, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");
        tema(7, TemaArranque.REYES, "2026-12-22", "2026-12-28");

        assertThat(service.temaActivo(LocalDate.of(2026, 12, 25)).id()).isEqualTo(7L);
    }

    @Test
    void unTemaRetiradoSeSaltaYManda_elSiguiente() {
        tema(1, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");
        tema(2, null, "2026-12-24", "2026-12-26");

        assertThat(service.temaActivo(HOY).id()).isEqualTo(1L);
        assertThat(service.listar().temas()).extracting(TemaAppResponse::id).containsExactly(1L);
    }

    @Test
    void laListaMarcaEstadoOcultoYElGanadorDeHoy() {
        tema(1, TemaArranque.VERANO, "2026-06-01", "2026-09-01");
        tema(2, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");
        tema(3, TemaArranque.REYES, "2026-12-23", "2027-01-07");
        tema(4, TemaArranque.CANCER_MAMA, "2027-10-19", "2027-10-19");

        var lista = service.listar();

        assertThat(lista.activoHoy().id()).isEqualTo(3L);
        assertThat(lista.temas()).extracting(TemaAppResponse::estado)
                .containsExactly("PASADO", "ACTIVO", "ACTIVO", "PROXIMO");
        // El 2 conserva el 22/12, el único dia que no cubre el 3: no esta oculto
        assertThat(lista.temas()).extracting(TemaAppResponse::oculto).containsExactly(false, false, false, false);
        assertThat(lista.temas()).extracting(TemaAppResponse::ganaHoy).containsExactly(false, false, true, false);
    }

    @Test
    void unTemaTapadoTodosSusDiasSeMarcaOculto() {
        tema(2, TemaArranque.REYES, "2026-12-22", "2027-01-06");
        // Mismo dia y mismo inicio: gana el de mayor ID, y el 4 queda tapado todos sus dias
        tema(4, TemaArranque.VERANO, "2026-12-25", "2026-12-25");
        tema(5, TemaArranque.CANCER_MAMA, "2026-12-25", "2026-12-25");

        var lista = service.listar().temas();

        assertThat(lista.stream().filter(t -> t.id() == 4L).findFirst().get().oculto()).isTrue();
        assertThat(lista.stream().filter(t -> t.id() == 5L).findFirst().get().oculto()).isFalse();
    }

    // ---- Caché -----------------------------------------------------------------------------------------------------

    @Test
    void elTemaDeHoyUsaLaFechaDeMadridYSeCacheaUnosMinutos() {
        tema(1, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        service.temaActivoHoy();
        service.temaActivoHoy();

        verify(dao, times(1)).obtenerActivos(HOY);

        ahora.set(ahora.get().plusSeconds(TemaAppServiceImpl.CACHE_TEMA_MINUTOS * 60L + 1));
        service.temaActivoHoy();

        verify(dao, times(2)).obtenerActivos(HOY);
    }

    @Test
    void laCacheNoPasaDeMedianoche() {
        tema(1, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        ahora.set(HOY.atTime(23, 59).atZone(MADRID).toInstant());
        service.temaActivoHoy();
        ahora.set(HOY.plusDays(1).atTime(0, 1).atZone(MADRID).toInstant());
        service.temaActivoHoy();

        verify(dao).obtenerActivos(HOY);
        verify(dao).obtenerActivos(HOY.plusDays(1));
    }

    @Test
    void crearEditarYBorrarUnTemaVaciaLaCache() {
        tema(9, TemaArranque.NAVIDAD, "2026-12-22", "2027-01-06");

        service.temaActivoHoy();
        service.crear(ADMIN, null, request("Reyes", "REYES", "2027-01-05", "2027-01-06"));
        service.temaActivoHoy();
        service.actualizar(ADMIN, null, 9L, request("Navidad", "NAVIDAD", "2026-12-22", "2027-01-04"));
        service.temaActivoHoy();
        service.eliminar(ADMIN, null, 9L);
        service.temaActivoHoy();

        // 1 inicial + 1 tras cada una de las tres operaciones (cada una llama tambien a listar/obtener, que no usan la cache)
        verify(dao, times(4)).obtenerActivos(HOY);
    }

    // ---- Validacion ------------------------------------------------------------------------------------------------

    @Test
    void creaConLosDatosLimpios() {
        TemaAppResponse r = service.crear(ADMIN, null, request("  Navidad  ", "NAVIDAD", "2026-12-22", "2027-01-06"));

        assertThat(r.nombre()).isEqualTo("Navidad");
        assertThat(r.tema()).isEqualTo("NAVIDAD");
        assertThat(r.dias()).isEqualTo(16);
        assertThat(temas.get(0).getCreadoPorUsuarioAppId()).isEqualTo(ADMIN);
    }

    @Test
    void desdeElPanelSeGuardaElUsuarioDelPanel() {
        service.crear(null, "marie", request("Navidad", "NAVIDAD", "2026-12-22", "2027-01-06"));

        assertThat(temas.get(0).getCreadoPorPanel()).isEqualTo("marie");
        assertThat(temas.get(0).getCreadoPorUsuarioAppId()).isNull();
    }

    @Test
    void validaNombreTemaFechasYDuracion() {
        assertThatThrownBy(() -> service.crear(ADMIN, null, request(" ", "NAVIDAD", "2026-12-22", "2026-12-23")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.crear(ADMIN, null, request("x".repeat(101), "NAVIDAD", "2026-12-22", "2026-12-23")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.crear(ADMIN, null, request("a", null, "2026-12-22", "2026-12-23")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.crear(ADMIN, null, request("a", "PASCUA", "2026-12-22", "2026-12-23")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.crear(ADMIN, null, request("a", "NAVIDAD", null, "2026-12-23")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.crear(ADMIN, null, request("a", "NAVIDAD", "2026-12-23", "2026-12-22")))
                .isInstanceOf(IllegalArgumentException.class);

        // 120 dias si, 121 no
        service.crear(ADMIN, null, request("a", "VERANO", "2026-06-01", "2026-09-28"));
        assertThatThrownBy(() -> service.crear(ADMIN, null, request("a", "VERANO", "2026-06-01", "2026-09-29")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("120");
    }

    @Test
    void sinSerAdminAppNoSePuedeGestionar() {
        assertThat(service.puedeGestionar(ADMIN)).isTrue();
        assertThat(service.puedeGestionar(COORDINADOR)).isFalse();
        assertThat(service.puedeGestionar(null)).isFalse();

        assertThatThrownBy(() -> service.crear(COORDINADOR, null, request("a", "NAVIDAD", "2026-12-22", "2026-12-23")))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.eliminar(COORDINADOR, null, 1L)).isInstanceOf(SecurityException.class);
        verify(dao, never()).crear(any());
        verify(dao, never()).eliminar(any());
    }

    @Test
    void editarOBorrarUnoQueNoExisteDa400() {
        assertThatThrownBy(() -> service.actualizar(ADMIN, null, 999L, request("a", "NAVIDAD", "2026-12-22", "2026-12-23")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.eliminar(ADMIN, null, 999L)).isInstanceOf(IllegalArgumentException.class);
    }
}
