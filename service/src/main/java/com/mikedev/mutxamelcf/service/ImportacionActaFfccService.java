package com.mikedev.mutxamelcf.service;

import com.mikedev.mutxamelcf.model.ActaFfcv;
import com.mikedev.mutxamelcf.model.ConfirmarActaRequest;
import com.mikedev.mutxamelcf.model.PrevisualizacionActa;
import com.mikedev.mutxamelcf.model.ResultadoImportacionActa;

/**
 * Importación del acta oficial de la FFCV de un partido del Primer Equipo (página "Ficha de partido" de ffcv.es guardada
 * desde el navegador). El servidor nunca descarga nada de la FFCV: solo procesa el archivo que sube una persona.
 * Los errores de datos son {@link IllegalArgumentException} con un mensaje para quien importa.
 */
public interface ImportacionActaFfccService {

    /** Lee el archivo y lo prepara para revisar: no guarda nada y el archivo no se conserva. */
    PrevisualizacionActa previsualizar(byte[] archivo);

    /** La misma vista previa para un acta ya leída, con el partido elegido por quien importa (o null para buscarlo). */
    PrevisualizacionActa previsualizar(ActaFfcv acta, Long partidoId);

    /** Deja el partido con los datos del acta, en una sola transacción y sin avisos ni notificaciones. */
    ResultadoImportacionActa confirmar(String usuario, ConfirmarActaRequest request);
}
