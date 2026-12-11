package com.sibim.service;

import com.sibim.service.ErroresAgrupados.Grupo;
import com.sibim.service.ErroresAgrupados.Nivel;
import com.sibim.service.ErroresAgrupados.Tipo;
import com.sibim.service.ErroresEquipoService.ErrorEquipo;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 11-dic-2026: the 24 reports of the PCs were 6 problems; each said in plain words and how it stands. */
class ErroresAgrupadosTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 11, 12, 0);

    private static ErrorEquipo e(String pc, String v, String origen, String mensaje, String detalle, LocalDateTime cuando) {
        return new ErrorEquipo(pc, "cuenta", v, origen, mensaje, detalle, cuando);
    }

    /** The shapes of the 24 reports in the backup of 11-dic (PCs renamed). */
    private static List<ErrorEquipo> losDe11Dic() {
        List<ErrorEquipo> r = new ArrayList<>();
        String io = "org.postgresql.util.PSQLException: An I/O error occurred while sending to the backend.";
        String pool = "java.sql.SQLTransientConnectionException: HikariPool-1 - Connection is not available, request timed out after 8001ms";
        r.add(e("PC-A", "1.0.47", "com.sibim.controller.ProductosController", "No se pudieron cargar las categorías para el filtro", io, AHORA.minusDays(2)));
        r.add(e("PC-B", "1.0.47", "com.sibim.service.SchedulerService", "Error en SchedulerService.tick()", pool, AHORA.minusDays(3)));
        r.add(e("PC-A", "1.0.39", "com.sibim.controller.ProductosController", "Error al abrir el formulario de bien", pool, AHORA.minusDays(9)));
        r.add(e("PC-C", "1.0.20", "com.sibim.controller.BajasController", "No se pudieron cargar las bajas", pool, AHORA.minusDays(30)));
        r.add(e("PC-D", "1.0.18", "com.sibim.service.SchedulerService", "Error en SchedulerService.tick()", pool, AHORA.minusDays(35)));
        for (int i = 0; i < 2; i++)
            r.add(e("PC-D", "1.0.25", "com.sibim.service.AuthService",
                "No se pudo cachear usuario 'x' para modo offline: No se pudo abrir el almacén offline", null, AHORA.minusDays(32 + i)));
        r.add(e("PC-E", "1.0.0", "com.sibim.service.AuthService",
            "No se pudo cachear usuario 'x' para modo offline: No se pudo abrir el almacén offline", null, AHORA.minusDays(70)));
        String texto = "java.lang.IllegalArgumentException: The start must be <= the end\n   at javafx.scene.control.TextInputControl.getText(TextInputControl.java:496)";
        r.add(e("PC-F", "1.0.18", "com.sibim.Main", "Excepcion no capturada en el hilo 'JavaFX Application Thread'", texto, AHORA.minusDays(40)));
        r.add(e("PC-A", "1.0.14", "com.sibim.Main", "Excepcion no capturada en el hilo 'JavaFX Application Thread'", texto, AHORA.minusDays(50)));
        r.add(e("PC-E", "1.0.0", "com.sibim.Main", "Excepcion no capturada en el hilo 'JavaFX Application Thread'", texto, AHORA.minusDays(70)));
        for (int i = 0; i < 11; i++)
            r.add(e("PC-D", "1.0." + (1 + i), "com.sibim.util.SupabaseStorage",
                "El .env de esta PC contiene SUPABASE_SERVICE_KEY: una clave de servicio de Supabase da control total", null, AHORA.minusDays(45 + i)));
        r.add(e("PC-D", "1.0.1", "com.sibim.controller.ProductosController", "No se pudo procesar imagen del bien 'x': C:\\fotos\\x.jpg",
            "javax.imageio.IIOException: Can't read input file!", AHORA.minusDays(60)));
        r.add(e("PC-E", "1.0.0", "com.sibim.Main", "Excepcion no capturada en el hilo 'JavaFX Application Thread'",
            "java.lang.IndexOutOfBoundsException: [ fromIndex: 0, toIndex: 1, size: 0 ]\n at com.sun.javafx.scene.control.ReadOnlyUnbackedObservableList.subList",
            AHORA.minusDays(70)));
        return r;
    }

    @Test
    void los24ReportesSon6Problemas() {
        List<ErrorEquipo> todos = losDe11Dic();
        assertEquals(24, todos.size());
        List<Grupo> g = ErroresAgrupados.agrupar(todos, AHORA);
        assertEquals(6, g.size(), g.stream().map(Grupo::titulo).toList().toString());
        assertEquals(24, g.stream().mapToInt(x -> x.reportes().size()).sum(), "ninguno se pierde");
    }

    @Test
    void elInternet_arregladoEnLa1054_yDiceDondePaso() {
        Grupo red = ErroresAgrupados.agrupar(losDe11Dic(), AHORA).stream()
            .filter(x -> x.tipo() == Tipo.RED).findFirst().orElseThrow();
        assertEquals(5, red.reportes().size());
        assertEquals(4, red.equipos().size());
        assertEquals(Nivel.ARREGLADO, red.nivel());
        assertTrue(red.estado().startsWith("Arreglado en la 1.0.54"), red.estado());
        assertEquals("SIBIM no pudo hablar con la base al cargar las categorías del filtro, en la revisión automática "
            + "de alertas, al abrir el formulario de un bien y al cargar Bajas.", red.explicacion());
        assertEquals("1.0.47", red.ultimo().version(), "el último va primero");
    }

    @Test
    void unaFallaDeRedConLaVersionQueLaArreglo_yaNoCuentaComoArreglada() {
        List<ErrorEquipo> r = List.of(e("PC-A", "1.0.54", "com.sibim.service.SchedulerService", "Error en SchedulerService.tick()",
            "java.sql.SQLTransientConnectionException: Connection is not available", AHORA.minusDays(1)));
        Grupo g = ErroresAgrupados.agrupar(r, AHORA).get(0);
        assertEquals(Nivel.RECIENTE, g.nivel());
    }

    @Test
    void loQueNoHaVueltoAPasar_diceDesdeCuando_yLoRecienteVaPrimero() {
        List<Grupo> g = ErroresAgrupados.agrupar(losDe11Dic(), AHORA);
        Grupo clave = g.stream().filter(x -> x.tipo() == Tipo.SEGURIDAD).findFirst().orElseThrow();
        assertEquals(11, clave.reportes().size());
        assertEquals(Nivel.SIN_REPETIRSE, clave.nivel());
        assertEquals("No ha vuelto a pasar desde el 27/10/2026", clave.estado());

        List<ErrorEquipo> conUnoReciente = new ArrayList<>(losDe11Dic());
        conUnoReciente.add(e("PC-G", "1.0.56", "com.sibim.Main", "Excepcion no capturada",
            "java.lang.NullPointerException: x\n at com.sibim.Algo", AHORA.minusHours(3)));
        Grupo primero = ErroresAgrupados.agrupar(conUnoReciente, AHORA).get(0);
        assertEquals(Nivel.RECIENTE, primero.nivel());
        assertEquals("Falla del programa (NullPointerException)", primero.titulo());
    }

    @Test
    void lasFallasDelProgramaSeSeparanPorLoQueSeEstabaHaciendo() {
        List<Grupo> g = ErroresAgrupados.agrupar(losDe11Dic(), AHORA);
        Grupo campo = g.stream().filter(x -> x.titulo().equals("Falla del programa al escribir en un campo")).findFirst().orElseThrow();
        assertEquals(3, campo.reportes().size());
        assertTrue(g.stream().anyMatch(x -> x.titulo().equals("Falla del programa al abrir una lista vacía")));
        assertTrue(g.stream().anyMatch(x -> x.tipo() == Tipo.FOTO && x.reportes().size() == 1));
        assertTrue(g.stream().anyMatch(x -> x.tipo() == Tipo.COPIA && x.reportes().size() == 3));
    }

    @Test
    void sinReportes_sinGrupos() {
        assertTrue(ErroresAgrupados.agrupar(List.of(), AHORA).isEmpty());
    }
}
