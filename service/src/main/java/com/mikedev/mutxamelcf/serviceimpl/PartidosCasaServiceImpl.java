package com.mikedev.mutxamelcf.serviceimpl;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mikedev.mutxamelcf.dao.CoordinacionDao;
import com.mikedev.mutxamelcf.model.Partido;
import com.mikedev.mutxamelcf.model.PartidoCasaFila;
import com.mikedev.mutxamelcf.model.PartidoCoordinacion;
import com.mikedev.mutxamelcf.model.PartidosCasaResponse;
import com.mikedev.mutxamelcf.service.PartidosCasaService;

@Service
public class PartidosCasaServiceImpl implements PartidosCasaService {

    private static final Pattern HORA = Pattern.compile("^\\s*(\\d{1,2}):(\\d{2})");
    private static final int ORDEN_SIN_DATO = 9999;

    private final CoordinacionDao coordinacionDao;
    private final Clock clock;

    public PartidosCasaServiceImpl(CoordinacionDao coordinacionDao, Clock clock) {
        this.coordinacionDao = coordinacionDao;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PartidosCasaResponse partidosEnCasa(LocalDate fecha) {

        LocalDate viernes = FinDeSemana.viernes(fecha != null ? fecha : LocalDate.now(clock));
        LocalDate lunes = FinDeSemana.lunes(viernes);

        // Una sola consulta para todo el fin de semana; los de fuera, cancelados y con rival retirado no salen nunca
        List<PartidoCasaFila> partidos = coordinacionDao.partidosEntre(viernes, lunes).stream()
                .filter(p -> p.local() && !p.cancelado() && !p.rivalRetirado())
                .map(PartidosCasaServiceImpl::aFila)
                .sorted(Comparator.comparing(PartidoCasaFila::dia)
                        .thenComparing(p -> p.hora() == null ? "99:99" : p.hora())
                        .thenComparingInt(PartidoCasaFila::ordenEquipo)
                        .thenComparing(PartidoCasaFila::id))
                .toList();

        return new PartidosCasaResponse(viernes.toString(), viernes.plusDays(1).toString(), viernes.plusDays(2).toString(),
                lunes.toString(), partidos);
    }

    private static PartidoCasaFila aFila(PartidoCoordinacion p) {

        boolean oficial = Partido.ORIGEN_FFCV.equals(p.origen());
        String escudo = p.clubRivalId() != null && p.escudoVersion() != null
                ? "/api/public/escudos-rivales/" + p.clubRivalId() + "?v=" + p.escudoVersion()
                : null;

        return new PartidoCasaFila(p.partidoId(), p.equipoId(), p.equipo(), p.categoria(), orden(p.ordenEquipo()),
                p.dia().toString(), p.dia().getDayOfWeek().getValue(), hora(p.hora()), NombreRival.corto(p.rival()),
                p.campo(), ColumnaPartidoCasa.de(p.campo(), p.modalidad()).name(), p.modalidad(), oficial,
                oficial ? p.competicion() : null, p.jornada(), escudo, p.conConvocatoria());
    }

    /** "9:30", "09:30" o "09:30:00" → "09:30"; null si no hay hora o no se entiende. */
    static String hora(String texto) {

        if (texto == null) {
            return null;
        }

        Matcher m = HORA.matcher(texto);

        return m.find() ? String.format("%02d:%s", Integer.parseInt(m.group(1)), m.group(2)) : null;
    }

    private static int orden(String texto) {

        try {
            return texto == null ? ORDEN_SIN_DATO : Integer.parseInt(texto.trim());
        } catch (NumberFormatException e) {
            return ORDEN_SIN_DATO;
        }
    }
}
