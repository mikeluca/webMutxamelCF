package com.mikedev.mutxamelcf.util;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class ImageUtilsTest {

    private static byte[] imagenPng(int ancho, int alto) throws Exception {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);
        return salida.toByteArray();
    }

    @Test
    void devuelveNullSiLaImagenEsNula() {
        assertThat(ImageUtils.convertirAMiniaturaBase64(null)).isNull();
    }

    @Test
    void devuelveNullSiLaImagenEstaVacia() {
        assertThat(ImageUtils.convertirAMiniaturaBase64(new byte[0])).isNull();
    }

    @Test
    void devuelveNullSiLosBytesNoSonUnaImagenValida() {
        assertThat(ImageUtils.convertirAMiniaturaBase64(new byte[] { 1, 2, 3, 4, 5 })).isNull();
    }

    @Test
    void generaUnaMiniaturaValidaParaUnaImagenGrande() throws Exception {
        byte[] original = imagenPng(600, 400);

        String base64 = ImageUtils.convertirAMiniaturaBase64(original);

        assertThat(base64).isNotBlank();

        byte[] miniaturaBytes = Base64.getDecoder().decode(base64);
        BufferedImage miniatura = ImageIO.read(new java.io.ByteArrayInputStream(miniaturaBytes));

        // 600x400 escalado a maximo 300x300 manteniendo proporcion -> 300x200
        assertThat(miniatura.getWidth()).isEqualTo(300);
        assertThat(miniatura.getHeight()).isEqualTo(200);
    }

    @Test
    void noAmpliaImagenesPequenas() throws Exception {
        byte[] original = imagenPng(50, 40);

        String base64 = ImageUtils.convertirAMiniaturaBase64(original);

        byte[] miniaturaBytes = Base64.getDecoder().decode(base64);
        BufferedImage miniatura = ImageIO.read(new java.io.ByteArrayInputStream(miniaturaBytes));

        assertThat(miniatura.getWidth()).isEqualTo(50);
        assertThat(miniatura.getHeight()).isEqualTo(40);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Imágenes de las comunicaciones

    private static BufferedImage leer(byte[] bytes) throws Exception {
        return ImageIO.read(new java.io.ByteArrayInputStream(bytes));
    }

    private static byte[] imagenJpeg(int ancho, int alto) throws Exception {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = imagen.createGraphics();
        g.setColor(java.awt.Color.RED);
        g.fillRect(0, 0, ancho / 2, alto);
        g.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "jpg", salida);
        return salida.toByteArray();
    }

    /** Un JPEG con un segmento APP1 Exif tras el SOI: orientación (big endian) y una "ubicación GPS" reconocible. */
    private static byte[] conExif(byte[] jpeg, int orientacion, boolean littleEndian) throws Exception {
        ByteArrayOutputStream tiff = new ByteArrayOutputStream();
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(8 + 2 + 12 + 4);
        b.order(littleEndian ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
        tiff.write(littleEndian ? new byte[] { 'I', 'I' } : new byte[] { 'M', 'M' });
        b.putShort((short) 0x2A).putInt(8).putShort((short) 1);
        b.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientacion).putShort((short) 0);
        b.putInt(0);
        tiff.write(b.array(), 0, b.position());
        byte[] gps = "GPSLatitude=38.4,GPSLongitude=-0.4".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        ByteArrayOutputStream app1 = new ByteArrayOutputStream();
        app1.write("Exif\0\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        app1.write(tiff.toByteArray());
        app1.write(gps);

        int longitud = app1.size() + 2;
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        salida.write(jpeg, 0, 2);
        salida.write(0xFF);
        salida.write(0xE1);
        salida.write(longitud >> 8);
        salida.write(longitud & 0xFF);
        salida.write(app1.toByteArray());
        salida.write(jpeg, 2, jpeg.length - 2);
        return salida.toByteArray();
    }

    private static boolean contiene(byte[] datos, String texto) {
        return new String(datos, java.nio.charset.StandardCharsets.ISO_8859_1).contains(texto);
    }

    @Test
    void laOrientacionExifSeLeeEnBigYLittleEndian() throws Exception {
        byte[] base = imagenJpeg(40, 20);

        assertThat(ImageUtils.orientacionExif(base)).isEqualTo(1);
        assertThat(ImageUtils.orientacionExif(conExif(base, 6, false))).isEqualTo(6);
        assertThat(ImageUtils.orientacionExif(conExif(base, 8, true))).isEqualTo(8);
        assertThat(ImageUtils.orientacionExif(conExif(base, 9, false))).isEqualTo(1);
    }

    @Test
    void procesarQuitaElExifYLaUbicacionGps() throws Exception {
        byte[] conGps = conExif(imagenJpeg(300, 200), 1, false);

        assertThat(contiene(conGps, "Exif")).isTrue();
        assertThat(contiene(conGps, "GPSLatitude")).isTrue();

        ImageUtils.ImagenProcesada resultado = ImageUtils.procesarImagenDeComunicacion(conGps);

        assertThat(contiene(resultado.jpeg(), "Exif")).isFalse();
        assertThat(contiene(resultado.jpeg(), "GPS")).isFalse();
        assertThat(leer(resultado.jpeg())).isNotNull();
    }

    @Test
    void procesarAplicaLaOrientacionExif() throws Exception {
        // Una foto de 400x200 con orientación 6 (girar 90° a la derecha) queda de 200x400
        ImageUtils.ImagenProcesada resultado = ImageUtils
                .procesarImagenDeComunicacion(conExif(imagenJpeg(400, 200), 6, false));

        assertThat(resultado.ancho()).isEqualTo(200);
        assertThat(resultado.alto()).isEqualTo(400);

        BufferedImage imagen = leer(resultado.jpeg());
        assertThat(imagen.getWidth()).isEqualTo(200);
        assertThat(imagen.getHeight()).isEqualTo(400);

        // La mitad izquierda era roja: con el giro a la derecha pasa a ser la mitad de arriba
        assertThat(new java.awt.Color(imagen.getRGB(100, 50)).getRed()).isGreaterThan(200);
        assertThat(new java.awt.Color(imagen.getRGB(100, 350)).getRed()).isLessThan(60);
    }

    @Test
    void procesarReduceElLadoMayorA1600SinDeformar() throws Exception {
        ImageUtils.ImagenProcesada ancha = ImageUtils.procesarImagenDeComunicacion(imagenPng(3200, 1200));

        assertThat(ancha.ancho()).isEqualTo(1600);
        assertThat(ancha.alto()).isEqualTo(600);

        ImageUtils.ImagenProcesada alta = ImageUtils.procesarImagenDeComunicacion(imagenPng(900, 4000));

        assertThat(alta.alto()).isEqualTo(1600);
        assertThat(alta.ancho()).isEqualTo(360);
        assertThat(leer(alta.jpeg()).getHeight()).isEqualTo(1600);
    }

    @Test
    void procesarNoAmpliaLasImagenesPequenas() throws Exception {
        ImageUtils.ImagenProcesada resultado = ImageUtils.procesarImagenDeComunicacion(imagenPng(320, 240));

        assertThat(resultado.ancho()).isEqualTo(320);
        assertThat(resultado.alto()).isEqualTo(240);
    }

    @Test
    void procesarAdmiteUnPngConTransparenciaYLoDevuelveJpeg() throws Exception {
        BufferedImage conAlfa = new BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(conAlfa, "png", salida);

        ImageUtils.ImagenProcesada resultado = ImageUtils.procesarImagenDeComunicacion(salida.toByteArray());

        // JPEG: empieza por FF D8
        assertThat(resultado.jpeg()[0] & 0xFF).isEqualTo(0xFF);
        assertThat(resultado.jpeg()[1] & 0xFF).isEqualTo(0xD8);
        assertThat(leer(resultado.jpeg())).isNotNull();
    }

    @Test
    void procesarRechazaLoQueNoEsUnaImagenAunqueLleveNombreDeImagen() {
        byte[] texto = "esto no es una imagen, aunque se llame foto.jpg".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(texto))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no es una imagen");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void procesarRechazaUnJpegTruncado() throws Exception {
        byte[] jpeg = imagenJpeg(200, 200);
        byte[] cortado = java.util.Arrays.copyOf(jpeg, 100);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(cortado))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void procesarRechazaWebpYHeicConUnMensajeQueDiceQueLaConviertan() {
        byte[] webp = "RIFF\0\0\0\0WEBPVP8 ".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        byte[] heic = "\0\0\0\u0018ftypheic\0\0\0\0".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(webp))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JPEG");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(heic))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JPEG");
    }

    @Test
    void procesarRechazaOtrosFormatosDeImagenComoGif() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "gif", salida);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ImageUtils.procesarImagenDeComunicacion(salida.toByteArray()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no admitido");
    }

    @Test
    void reducirAAnchoHaceUnaMiniaturaYNoAmplia() throws Exception {
        byte[] jpeg = ImageUtils.procesarImagenDeComunicacion(imagenPng(1200, 600)).jpeg();

        ImageUtils.ImagenProcesada miniatura = ImageUtils.reducirAAncho(jpeg, 400);

        assertThat(miniatura.ancho()).isEqualTo(400);
        assertThat(miniatura.alto()).isEqualTo(200);
        assertThat(leer(miniatura.jpeg()).getWidth()).isEqualTo(400);
        assertThat(miniatura.jpeg().length).isLessThan(jpeg.length);

        ImageUtils.ImagenProcesada igual = ImageUtils.reducirAAncho(jpeg, 5000);

        assertThat(igual.jpeg()).isSameAs(jpeg);
        assertThat(igual.ancho()).isEqualTo(1200);
    }
}
