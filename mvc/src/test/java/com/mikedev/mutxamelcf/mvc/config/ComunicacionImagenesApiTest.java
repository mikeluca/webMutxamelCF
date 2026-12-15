package com.mikedev.mutxamelcf.mvc.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.google.firebase.FirebaseApp;
import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.ComunicacionImagen;
import com.mikedev.mutxamelcf.model.ComunicacionImagenInfo;
import com.mikedev.mutxamelcf.model.ComunicacionResponse;
import com.mikedev.mutxamelcf.service.ComunicacionService;

/**
 * POST multipart y GET de la imagen de /api/app/comunicaciones con la configuración real de seguridad (la sesión, el
 * filtro de cuentas sin roles) y el servicio simulado: lo que se prueba es la ruta, el multipart, los códigos de estado
 * y las cabeceras de caché.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ComunicacionImagenesApiTest {

    private static final String DATOS = """
            {"titulo": "Entreno", "contenido": "", "equipoIds": [5]}""";

    @MockBean
    private FirebaseApp firebaseApp;

    @MockBean
    private ComunicacionService comunicacionService;

    @Autowired
    private MockMvc mockMvc;

    private byte[] jpeg800x400;

    @BeforeEach
    void setUp() throws Exception {
        BufferedImage imagen = new BufferedImage(800, 400, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "jpg", salida);
        jpeg800x400 = salida.toByteArray();
    }

    private MockMultipartHttpServletRequestBuilder peticionMultipart(int imagenes) {
        MockMultipartHttpServletRequestBuilder b = multipart("/api/app/comunicaciones")
                .file(new MockMultipartFile("datos", "", "application/json", DATOS.getBytes()));

        for (int i = 0; i < imagenes; i++) {
            b.file(new MockMultipartFile("imagenes", "foto" + i + ".jpg", "image/jpeg", jpeg800x400));
        }

        return b;
    }

    // --- Crear ---------------------------------------------------------------------------------------------

    @Test
    void elMultipartCreaLaComunicacionConSusImagenes() throws Exception {
        Comunicacion creada = new Comunicacion();
        creada.setId(7L);
        creada.setImagenes(List.of(new ComunicacionImagenInfo(70L, 1, 800, 400),
                new ComunicacionImagenInfo(71L, 2, 800, 400)));

        when(comunicacionService.crear(any(), any(), any(), any(), eq(5L), anyList())).thenReturn(creada);

        mockMvc.perform(peticionMultipart(2).with(user("5").roles("ENTRENADOR"))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7)).andExpect(jsonPath("$.imagenes.length()").value(2))
                .andExpect(jsonPath("$.imagenes[0].id").value(70)).andExpect(jsonPath("$.imagenes[0].orden").value(1))
                .andExpect(jsonPath("$.imagenes[0].ancho").value(800)).andExpect(jsonPath("$.imagenes[1].alto").value(400));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<byte[]>> bytes = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Comunicacion> comunicacion = ArgumentCaptor.forClass(Comunicacion.class);

        verify(comunicacionService).crear(comunicacion.capture(), eq(List.of(5L)), any(), any(), eq(5L), bytes.capture());

        assertThat(bytes.getValue()).hasSize(2);
        assertThat(bytes.getValue().get(0)).isEqualTo(jpeg800x400);
        assertThat(comunicacion.getValue().getTitulo()).isEqualTo("Entreno");
    }

    @Test
    void elMultipartSinImagenesTambienVale() throws Exception {
        when(comunicacionService.crear(any(), any(), any(), any(), eq(5L), anyList())).thenReturn(new Comunicacion());

        mockMvc.perform(peticionMultipart(0).with(user("5").roles("ENTRENADOR"))).andExpect(status().isCreated());
    }

    @Test
    void conCuatroImagenesDa400ConUnMensajeClaroYNoLlegaAlServicio() throws Exception {
        MvcResult resultado = mockMvc.perform(peticionMultipart(4).with(user("5").roles("ENTRENADOR")))
                .andExpect(status().isBadRequest()).andReturn();

        assertThat(resultado.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .contains("3 imágenes");
        verify(comunicacionService, never()).crear(any(), any(), any(), any(), anyLong(), anyList());
    }

    @Test
    void unArchivoQueNoEsUnaImagenDa400() throws Exception {
        when(comunicacionService.crear(any(), any(), any(), any(), eq(5L), anyList()))
                .thenThrow(new IllegalArgumentException("El archivo no es una imagen válida"));

        mockMvc.perform(peticionMultipart(1).with(user("5").roles("ENTRENADOR"))).andExpect(status().isBadRequest());
    }

    @Test
    void sinPermisoDa403() throws Exception {
        when(comunicacionService.crear(any(), any(), any(), any(), eq(5L), anyList()))
                .thenThrow(new SecurityException("sin permiso"));

        mockMvc.perform(peticionMultipart(1).with(user("5").roles("FAMILIAR"))).andExpect(status().isForbidden());
    }

    @Test
    void unaImagenDeMasDe8MbDa400DesdeElControlador() throws Exception {
        // Más de 8 MB en una parte (en un servidor real lo corta antes el límite de multipart: 413)
        MockMultipartHttpServletRequestBuilder b = multipart("/api/app/comunicaciones")
                .file(new MockMultipartFile("datos", "", "application/json", DATOS.getBytes()))
                .file(new MockMultipartFile("imagenes", "grande.jpg", "image/jpeg", new byte[8 * 1024 * 1024 + 1]));

        // MockMvc no aplica los límites de multipart del servlet: lo comprueba el controlador con el mismo 8 MB
        mockMvc.perform(b.with(user("5").roles("ENTRENADOR"))).andExpect(status().isBadRequest());
        verify(comunicacionService, never()).crear(any(), any(), any(), any(), anyLong(), anyList());
    }

    @Test
    void sinSesionElMultipartDa401() throws Exception {
        mockMvc.perform(peticionMultipart(1)).andExpect(status().isUnauthorized());
    }

    @Test
    void unDatosQueNoEsJsonDa400() throws Exception {
        mockMvc.perform(multipart("/api/app/comunicaciones")
                .file(new MockMultipartFile("datos", "", "application/json", "esto no es json".getBytes()))
                .with(user("5").roles("ENTRENADOR"))).andExpect(status().isBadRequest());
    }

    @Test
    void elJsonDeSiempreSigueFuncionandoSinTocarElServicioDeImagenes() throws Exception {
        when(comunicacionService.crear(any(), any(), any(), any(), eq(5L))).thenReturn(new Comunicacion());

        mockMvc.perform(post("/api/app/comunicaciones").contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\": \"Entreno\", \"contenido\": \"Hola\", \"equipoIds\": [5]}")
                .with(user("5").roles("ENTRENADOR"))).andExpect(status().isCreated());

        verify(comunicacionService).crear(any(), eq(List.of(5L)), any(), any(), eq(5L));
        verify(comunicacionService, never()).crear(any(), any(), any(), any(), anyLong(), anyList());
    }

    @Test
    void elJsonSinContenidoSigueDando400() throws Exception {
        mockMvc.perform(post("/api/app/comunicaciones").contentType(MediaType.APPLICATION_JSON)
                .content("{\"titulo\": \"Entreno\", \"contenido\": \"\", \"equipoIds\": [5]}")
                .with(user("5").roles("ENTRENADOR"))).andExpect(status().isBadRequest());
    }

    // --- Leer ----------------------------------------------------------------------------------------------

    private ComunicacionImagen imagenGuardada() {
        return new ComunicacionImagen(70L, 7L, 1, jpeg800x400, "image/jpeg", 800, 400, jpeg800x400.length);
    }

    @Test
    void elDestinatarioRecibeElJpegConCachePrivadaYEtag() throws Exception {
        when(comunicacionService.obtenerImagen(7L, 70L, 5L)).thenReturn(imagenGuardada());

        MvcResult resultado = mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70").with(user("5").roles("JUGADOR")))
                .andExpect(status().isOk()).andReturn();

        assertThat(resultado.getResponse().getContentType()).isEqualTo("image/jpeg");
        assertThat(resultado.getResponse().getContentAsByteArray()).isEqualTo(jpeg800x400);
        assertThat(resultado.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("private")
                .contains("max-age=86400").doesNotContain("no-store").doesNotContain("public");
        assertThat(resultado.getResponse().getHeader(HttpHeaders.ETAG)).isNotBlank();
    }

    @Test
    void conElMismoEtagResponde304() throws Exception {
        when(comunicacionService.obtenerImagen(7L, 70L, 5L)).thenReturn(imagenGuardada());

        String etag = mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70").with(user("5").roles("JUGADOR")))
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);

        MvcResult resultado = mockMvc
                .perform(get("/api/app/comunicaciones/7/imagenes/70").header(HttpHeaders.IF_NONE_MATCH, etag)
                        .with(user("5").roles("JUGADOR")))
                .andExpect(status().isNotModified()).andReturn();

        assertThat(resultado.getResponse().getContentAsByteArray()).isEmpty();
        assertThat(resultado.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("private");
    }

    @Test
    void conAnchoDevuelveUnaMiniaturaMasLigeraConOtroEtag() throws Exception {
        when(comunicacionService.obtenerImagen(7L, 70L, 5L)).thenReturn(imagenGuardada());

        MvcResult completa = mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70").with(user("5").roles("JUGADOR")))
                .andReturn();
        MvcResult miniatura = mockMvc
                .perform(get("/api/app/comunicaciones/7/imagenes/70?ancho=400").with(user("5").roles("JUGADOR")))
                .andExpect(status().isOk()).andReturn();

        BufferedImage leida = ImageIO.read(new ByteArrayInputStream(miniatura.getResponse().getContentAsByteArray()));

        assertThat(leida.getWidth()).isEqualTo(400);
        assertThat(leida.getHeight()).isEqualTo(200);
        assertThat(miniatura.getResponse().getContentAsByteArray().length)
                .isLessThan(completa.getResponse().getContentAsByteArray().length);
        assertThat(miniatura.getResponse().getHeader(HttpHeaders.ETAG))
                .isNotEqualTo(completa.getResponse().getHeader(HttpHeaders.ETAG));
        assertThat(miniatura.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("private");
    }

    @Test
    void unAnchoNoValidoDa400() throws Exception {
        mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70?ancho=0").with(user("5").roles("JUGADOR")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void otroUsuarioRecibe404() throws Exception {
        when(comunicacionService.obtenerImagen(7L, 70L, 6L)).thenReturn(null);

        mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70").with(user("6").roles("JUGADOR")))
                .andExpect(status().isNotFound());
    }

    @Test
    void sinSesionRecibe401() throws Exception {
        mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70")).andExpect(status().isUnauthorized());

        verify(comunicacionService, never()).obtenerImagen(anyLong(), anyLong(), anyLong());
    }

    @Test
    void unaCuentaSinRolesRecibe403() throws Exception {
        mockMvc.perform(get("/api/app/comunicaciones/7/imagenes/70").with(user("100").roles()))
                .andExpect(status().isForbidden());
    }

    // --- El detalle y la lista llevan las imágenes -------------------------------------------------------------

    @Test
    void elDetalleDeUnAvisoLlevaSusImagenes() throws Exception {
        Comunicacion c = new Comunicacion();
        c.setId(7L);
        c.setUsuarioAutorId(3L);
        c.setTitulo("Entreno");
        c.setContenido("Hola");
        c.setImagenes(List.of(new ComunicacionImagenInfo(70L, 1, 800, 400)));

        when(comunicacionService.obtenerPorId(7L, 5L)).thenReturn(c);

        mockMvc.perform(get("/api/app/comunicaciones/7").with(user("5").roles("JUGADOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.imagenes.length()").value(1)).andExpect(jsonPath("$.imagenes[0].id").value(70))
                .andExpect(jsonPath("$.imagenes[0].orden").value(1)).andExpect(jsonPath("$.imagenes[0].ancho").value(800))
                .andExpect(jsonPath("$.imagenes[0].alto").value(400));
    }

    @Test
    void elDetalleSinImagenesLlevaLaListaVacia() throws Exception {
        Comunicacion c = new Comunicacion();
        c.setId(8L);
        c.setUsuarioAutorId(3L);

        when(comunicacionService.obtenerPorId(8L, 5L)).thenReturn(c);

        mockMvc.perform(get("/api/app/comunicaciones/8").with(user("5").roles("JUGADOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.imagenes.length()").value(0));
    }

    @Test
    void elDetalleDeUnAvisoDelClubTambienLlevaLaListaVacia() throws Exception {
        Comunicacion c = new Comunicacion();
        c.setId(9L);

        when(comunicacionService.obtenerPorId(9L, 5L)).thenReturn(c);

        mockMvc.perform(get("/api/app/comunicaciones/9").with(user("5").roles("JUGADOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.delClub").value(true)).andExpect(jsonPath("$.imagenes.length()").value(0));
    }

    @Test
    void laListaLlevaLasImagenesDeCadaAviso() throws Exception {
        ComunicacionResponse con = new ComunicacionResponse();
        con.setId(7L);
        con.setImagenes(List.of(new ComunicacionImagenInfo(70L, 1, 800, 400)));
        ComunicacionResponse sin = new ComunicacionResponse();
        sin.setId(8L);

        when(comunicacionService.listarParaUsuario(5L)).thenReturn(List.of(con, sin));

        mockMvc.perform(get("/api/app/comunicaciones").with(user("5").roles("JUGADOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].imagenes[0].id").value(70)).andExpect(jsonPath("$[1].imagenes.length()").value(0));
    }
}
