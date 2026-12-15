package com.mikedev.mutxamelcf.service;

import java.util.List;

import com.mikedev.mutxamelcf.model.Comunicacion;
import com.mikedev.mutxamelcf.model.ComunicacionImagen;
import com.mikedev.mutxamelcf.model.ComunicacionResponse;
import com.mikedev.mutxamelcf.model.DestinatarioComunicacionResponse;
import com.mikedev.mutxamelcf.model.MensajeConversacionResponse;
import com.mikedev.mutxamelcf.model.OpcionesPushComunicacion;

public interface ComunicacionService {

        Comunicacion crear(
                        Comunicacion comunicacion,
                        List<Long> equipoIds,
                        List<String> categorias,
                        List<Long> destinatariosIds,
                        Long usuarioId);

        /** Máximo de imágenes de una comunicación. */
        int MAX_IMAGENES = 3;

        /** Tamaño máximo de cada imagen subida, antes de procesarla. */
        int MAX_BYTES_IMAGEN = 8 * 1024 * 1024;

        /**
         * Igual que {@link #crear(Comunicacion, List, List, List, Long)} con imágenes (JPEG, PNG... tal como las sube
         * el usuario), solo en comunicaciones a equipos o a categorías. Las imágenes se validan, se procesan (sin
         * metadatos, orientación EXIF aplicada, 1600 px de lado mayor, JPEG) y se guardan en la misma transacción que
         * la comunicación; si falla cualquiera, no se guarda nada ni se envía ningún push. Con imágenes el texto puede
         * ir vacío.
         *
         * @throws IllegalArgumentException si hay más de {@value #MAX_IMAGENES}, alguna pesa más de 8 MB o no es una
         *                                  imagen, o la comunicación es privada
         */
        Comunicacion crear(
                        Comunicacion comunicacion,
                        List<Long> equipoIds,
                        List<String> categorias,
                        List<Long> destinatariosIds,
                        Long usuarioId,
                        List<byte[]> imagenes);

        /**
         * La imagen de una comunicación, con sus bytes, si {@code usuarioId} puede ver la comunicación (la misma regla
         * que {@link #obtenerPorId}); {@code null} si no existe o no puede verla (para no revelar que existe).
         */
        ComunicacionImagen obtenerImagen(
                        Long comunicacionId,
                        Long imagenId,
                        Long usuarioId);

        Comunicacion obtenerPorId(
                        Long id,
                        Long usuarioId);

        List<Comunicacion> obtenerTodas();

        void eliminar(
                        Long id,
                        Long usuarioId);

        List<Comunicacion> obtenerParaUsuario(
                        Long usuarioId);

        boolean puedeVer(
                        Long comunicacionId,
                        Long usuarioId);

        Comunicacion crearPrivada(
                        Comunicacion comunicacion,
                        List<Long> usuariosDestino,
                        Long usuarioId);

        /**
         * Igual que {@link #crearPrivada(Comunicacion, List, Long)}, con
         * ajustes del push (texto distinto del de la comunicación y datos
         * extra del payload).
         */
        Comunicacion crearPrivada(
                        Comunicacion comunicacion,
                        List<Long> usuariosDestino,
                        Long usuarioId,
                        OpcionesPushComunicacion opcionesPush);

        /**
         * Un aviso privado firmado por el club: sin autor (USUARIO_AUTOR_ID NULL). La app lo muestra como "Mutxamel CF" y
         * no se puede reportar ni responder. Es la única forma de crear una comunicación sin autor.
         */
        Comunicacion crearPrivadaDelClub(
                        Comunicacion comunicacion,
                        List<Long> usuariosDestino,
                        OpcionesPushComunicacion opcionesPush);

        List<Comunicacion> obtenerEnviadasPorUsuario(
                        Long usuarioId);

        List<DestinatarioComunicacionResponse> obtenerDestinatariosDirectos(
                        Long usuarioId);

        /**
         * Avisos de equipo/categoría recibidos por el usuario
         * (pestaña "Recibidas"). No incluye conversaciones privadas.
         */
        List<ComunicacionResponse> listarParaUsuario(
                        Long usuarioId);

        /**
         * Una entrada por cada conversación privada activa del
         * usuario, con el último mensaje y el número de no leídos
         * (pestaña "Conversaciones"), ordenado por fecha descendente.
         */
        List<ComunicacionResponse> listarConversacionesParaUsuario(
                        Long usuarioId);

        /**
         * Avisos de equipo/categoría creados por el usuario (pestaña
         * "Enviadas"). Las conversaciones privadas no se duplican
         * aquí: solo viven en {@link #listarParaUsuario(Long)}.
         */
        List<ComunicacionResponse> listarEnviadasParaUsuario(
                        Long usuarioId);

        /**
         * Una página (ascendente: más antiguo primero) del hilo de la
         * conversación privada entre usuarioId y otroUsuarioId. Valida
         * que otroUsuarioId sea un destinatario permitido para
         * usuarioId, igual que al crear un mensaje nuevo.
         *
         * Sin antesDeId, devuelve los últimos "limite" mensajes (los
         * más recientes). Con antesDeId, devuelve los "limite"
         * mensajes inmediatamente anteriores a ese mensaje (para
         * cargar historial anterior). limite es opcional: si viene
         * null se usa 20; en cualquier caso se acota entre 1 y 50.
         */
        List<MensajeConversacionResponse> obtenerConversacionPagina(
                        Long usuarioId,
                        Long otroUsuarioId,
                        Long antesDeId,
                        Integer limite);

        /**
         * Marca como leídos, de golpe, todos los mensajes de la
         * conversación privada con otroUsuarioId dirigidos a
         * usuarioId.
         */
        void marcarConversacionLeida(
                        Long usuarioId,
                        Long otroUsuarioId);
}