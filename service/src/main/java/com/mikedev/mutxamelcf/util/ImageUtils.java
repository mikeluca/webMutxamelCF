package com.mikedev.mutxamelcf.util;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

public class ImageUtils {

    /** Lado mayor, en píxeles, de las imágenes de una comunicación una vez procesadas. */
    public static final int LADO_MAXIMO_COMUNICACION = 1600;

    /** Calidad del JPEG de las imágenes de una comunicación. */
    public static final float CALIDAD_COMUNICACION = 0.85f;

    /** Por encima de esto (unos 40 megapíxeles) no se decodifica: una imagen pequeña en bytes podría ocupar GB en memoria. */
    private static final long MAXIMO_PIXELES = 40_000_000L;

    /** Formatos que ImageIO tiene que reconocer por su contenido para aceptar la imagen de una comunicación. */
    private static final Set<String> FORMATOS_ADMITIDOS = Set.of("jpeg", "png", "webp", "heic", "heif");

    private ImageUtils() {
    }

    /**
     * Una imagen ya procesada: JPEG sin metadatos y su tamaño en píxeles.
     */
    public record ImagenProcesada(byte[] jpeg, int ancho, int alto) {
    }

    /**
     * Convierte una imagen original en una miniatura JPEG
     * y la devuelve en Base64.
     *
     * Tamaño máximo: 300x300 px.
     * Mantiene la proporción original.
     */
    public static String convertirAMiniaturaBase64(byte[] imagen) {

        if (imagen == null || imagen.length == 0) {
            return null;
        }

        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(imagen));

            if (original == null) {
                return null;
            }

            // No ampliamos imágenes que ya sean pequeñas.
            BufferedImage miniatura = reducir(aRgb(original), 300);

            return Base64.getEncoder()
                    .encodeToString(escribirJpeg(miniatura, 0.75f));

        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Procesa la imagen que sube un usuario para una comunicación: comprueba que es de verdad una imagen
     * (por su contenido, no por el nombre ni el Content-Type), la gira según la orientación EXIF, reduce su lado
     * mayor a {@value #LADO_MAXIMO_COMUNICACION} px como mucho y la guarda como JPEG de calidad
     * {@value #CALIDAD_COMUNICACION}. Al volver a codificarla se pierden todos los metadatos (EXIF, ubicación GPS...).
     *
     * <p>
     * Se leen las que ImageIO del servidor reconoce: JPEG y PNG de serie (WebP o HEIC solo si hubiera un plugin
     * instalado, que no es el caso: la app las convierte a JPEG antes de enviarlas).
     *
     * @throws IllegalArgumentException con un mensaje apto para el usuario si no es una imagen admitida
     */
    public static ImagenProcesada procesarImagenDeComunicacion(byte[] original) {

        if (original == null || original.length == 0) {
            throw new IllegalArgumentException("La imagen está vacía");
        }

        BufferedImage imagen = leer(original);

        int orientacion = esJpeg(original) ? orientacionExif(original) : 1;

        BufferedImage reducida = reducir(aRgb(girar(imagen, orientacion)), LADO_MAXIMO_COMUNICACION);

        byte[] jpeg = escribirJpeg(reducida, CALIDAD_COMUNICACION);

        return new ImagenProcesada(jpeg, reducida.getWidth(), reducida.getHeight());
    }

    /**
     * Una miniatura de un JPEG ya guardado: lo reduce a {@code ancho} píxeles de ancho (sin ampliarlo nunca). Si ya
     * es igual o más estrecho, devuelve la imagen tal cual.
     */
    public static ImagenProcesada reducirAAncho(byte[] jpeg, int ancho) {

        BufferedImage imagen;

        try {
            imagen = ImageIO.read(new ByteArrayInputStream(jpeg));
        } catch (IOException e) {
            throw new IllegalArgumentException("La imagen no se puede leer", e);
        }

        if (imagen == null) {
            throw new IllegalArgumentException("La imagen no se puede leer");
        }

        if (ancho < 1 || imagen.getWidth() <= ancho) {
            return new ImagenProcesada(jpeg, imagen.getWidth(), imagen.getHeight());
        }

        double escala = (double) ancho / imagen.getWidth();
        int alto = Math.max(1, (int) Math.round(imagen.getHeight() * escala));

        BufferedImage reducida = escalar(aRgb(imagen), ancho, alto);

        return new ImagenProcesada(escribirJpeg(reducida, CALIDAD_COMUNICACION), ancho, alto);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Lectura y validación

    private static BufferedImage leer(byte[] bytes) {

        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {

            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);

            if (!lectores.hasNext()) {
                throw new IllegalArgumentException(esWebpOHeic(bytes)
                        ? "Este formato de imagen (WebP o HEIC) no se puede procesar: envíala como JPEG o PNG"
                        : "El archivo no es una imagen válida (se admiten JPEG y PNG)");
            }

            ImageReader lector = lectores.next();

            try {
                String formato = lector.getFormatName() == null ? "" : lector.getFormatName().toLowerCase(Locale.ROOT);

                if (!FORMATOS_ADMITIDOS.contains(formato)) {
                    throw new IllegalArgumentException(
                            "Formato de imagen no admitido (se admiten JPEG y PNG)");
                }

                lector.setInput(entrada, true, true);

                long pixeles = (long) lector.getWidth(0) * lector.getHeight(0);

                if (pixeles <= 0 || pixeles > MAXIMO_PIXELES) {
                    throw new IllegalArgumentException("La imagen es demasiado grande en píxeles");
                }

                BufferedImage imagen = lector.read(0);

                if (imagen == null) {
                    throw new IllegalArgumentException("El archivo no es una imagen válida");
                }

                return imagen;

            } finally {
                lector.dispose();
            }

        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception | OutOfMemoryError e) {
            throw new IllegalArgumentException("El archivo no es una imagen válida", e);
        }
    }

    private static boolean esJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    /** WebP ("RIFF....WEBP") o HEIC/HEIF (caja "ftyp" con una marca heic, heix, mif1...): solo para dar un mensaje claro. */
    private static boolean esWebpOHeic(byte[] b) {

        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E'
                && b[10] == 'B' && b[11] == 'P') {
            return true;
        }

        if (b.length >= 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {

            String marca = new String(b, 8, 4, java.nio.charset.StandardCharsets.ISO_8859_1);

            return Set.of("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1").contains(marca);
        }

        return false;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Orientación EXIF

    /**
     * La orientación EXIF (1 a 8) de un JPEG; 1 (sin girar) si no la trae o el EXIF está mal formado. Se lee a mano:
     * ImageIO no la aplica al decodificar.
     */
    static int orientacionExif(byte[] jpeg) {

        int pos = 2;

        while (pos + 4 <= jpeg.length) {

            if ((jpeg[pos] & 0xFF) != 0xFF) {
                return 1;
            }

            int marcador = jpeg[pos + 1] & 0xFF;

            if (marcador == 0xFF) {
                pos++;
                continue;
            }

            // Marcadores sin longitud: SOI, RSTn y TEM
            if (marcador == 0xD8 || marcador == 0x01 || (marcador >= 0xD0 && marcador <= 0xD7)) {
                pos += 2;
                continue;
            }

            // Comienzo de los datos de la imagen o fin: ya no hay más cabeceras
            if (marcador == 0xDA || marcador == 0xD9) {
                return 1;
            }

            int longitud = ((jpeg[pos + 2] & 0xFF) << 8) | (jpeg[pos + 3] & 0xFF);

            if (longitud < 2) {
                return 1;
            }

            int finSegmento = Math.min(jpeg.length, pos + 2 + longitud);

            // APP1 con "Exif\0\0"
            if (marcador == 0xE1 && finSegmento - (pos + 4) >= 6 && jpeg[pos + 4] == 'E' && jpeg[pos + 5] == 'x'
                    && jpeg[pos + 6] == 'i' && jpeg[pos + 7] == 'f' && jpeg[pos + 8] == 0 && jpeg[pos + 9] == 0) {
                return orientacionTiff(jpeg, pos + 10, finSegmento);
            }

            pos += 2 + longitud;
        }

        return 1;
    }

    private static int orientacionTiff(byte[] b, int base, int fin) {

        if (fin - base < 8) {
            return 1;
        }

        boolean little;

        if (b[base] == 'I' && b[base + 1] == 'I') {
            little = true;
        } else if (b[base] == 'M' && b[base + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }

        if (entero(b, base + 2, 2, little) != 0x2A) {
            return 1;
        }

        long ifd = entero(b, base + 4, 4, little);

        if (ifd < 8 || base + ifd + 2 > fin) {
            return 1;
        }

        int entradas = (int) entero(b, base + (int) ifd, 2, little);

        for (int i = 0; i < entradas; i++) {

            int entrada = base + (int) ifd + 2 + i * 12;

            if (entrada + 12 > fin) {
                return 1;
            }

            if (entero(b, entrada, 2, little) == 0x0112) {

                int valor = (int) entero(b, entrada + 8, 2, little);

                return valor >= 1 && valor <= 8 ? valor : 1;
            }
        }

        return 1;
    }

    private static long entero(byte[] b, int desde, int bytes, boolean little) {

        long valor = 0;

        for (int i = 0; i < bytes; i++) {

            int octeto = b[little ? desde + bytes - 1 - i : desde + i] & 0xFF;

            valor = (valor << 8) | octeto;
        }

        return valor;
    }

    /** Aplica la orientación EXIF para que la imagen quede derecha. */
    private static BufferedImage girar(BufferedImage origen, int orientacion) {

        if (orientacion <= 1 || orientacion > 8) {
            return origen;
        }

        int w = origen.getWidth();
        int h = origen.getHeight();

        AffineTransform t = switch (orientacion) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            default -> new AffineTransform(0, -1, 1, 0, 0, w);
        };

        boolean intercambia = orientacion >= 5;

        BufferedImage destino = new BufferedImage(intercambia ? h : w, intercambia ? w : h, BufferedImage.TYPE_INT_ARGB);

        Graphics2D g = destino.createGraphics();

        g.drawImage(origen, t, null);
        g.dispose();

        return destino;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Escalado y escritura

    /** La imagen sobre fondo blanco y sin transparencia: JPEG no la admite. */
    private static BufferedImage aRgb(BufferedImage origen) {

        if (origen.getType() == BufferedImage.TYPE_INT_RGB) {
            return origen;
        }

        BufferedImage rgb = new BufferedImage(origen.getWidth(), origen.getHeight(), BufferedImage.TYPE_INT_RGB);

        Graphics2D g = rgb.createGraphics();

        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        g.drawImage(origen, 0, 0, null);
        g.dispose();

        return rgb;
    }

    /** Reduce la imagen para que su lado mayor no pase de {@code ladoMaximo}; nunca la amplía. */
    private static BufferedImage reducir(BufferedImage origen, int ladoMaximo) {

        int ancho = origen.getWidth();
        int alto = origen.getHeight();

        double escala = Math.min(1.0, (double) ladoMaximo / Math.max(ancho, alto));

        if (escala >= 1.0) {
            return origen;
        }

        return escalar(origen, Math.max(1, (int) Math.round(ancho * escala)),
                Math.max(1, (int) Math.round(alto * escala)));
    }

    /** Escala por mitades mientras falte más del doble y al final al tamaño exacto: mejor calidad que de un salto. */
    private static BufferedImage escalar(BufferedImage origen, int ancho, int alto) {

        BufferedImage actual = origen;

        while (actual.getWidth() / 2 >= ancho && actual.getHeight() / 2 >= alto) {
            actual = dibujar(actual, actual.getWidth() / 2, actual.getHeight() / 2);
        }

        return actual.getWidth() == ancho && actual.getHeight() == alto ? actual : dibujar(actual, ancho, alto);
    }

    private static BufferedImage dibujar(BufferedImage origen, int ancho, int alto) {

        BufferedImage destino = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);

        Graphics2D g = destino.createGraphics();

        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(origen, 0, 0, ancho, alto, null);
        g.dispose();

        return destino;
    }

    /** Un JPEG sin metadatos (no se pasa ningún IIOMetadata: no lleva EXIF, GPS ni miniaturas). */
    private static byte[] escribirJpeg(BufferedImage imagen, float calidad) {

        ByteArrayOutputStream salida = new ByteArrayOutputStream();

        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();

        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(salida)) {

            ImageWriteParam params = writer.getDefaultWriteParam();

            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(calidad);

            writer.setOutput(imageOutput);
            writer.write(null, new IIOImage(imagen, null, null), params);

        } catch (IOException e) {
            throw new IllegalStateException("No se pudo codificar la imagen", e);
        } finally {
            writer.dispose();
        }

        return salida.toByteArray();
    }
}
