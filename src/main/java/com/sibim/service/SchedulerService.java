package com.sibim.service;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Prestamo;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.repository.PrestamoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Singleton scheduler that checks once per hour whether it's time to generate
 * scheduled reports (only at 06:00, only if reportes_habilitado=true, only when
 * online). Generated files are copied to the configured destination folder.
 */
public class SchedulerService {

    private static final Logger log = LoggerFactory.getLogger(SchedulerService.class);
    private static final SchedulerService INSTANCE = new SchedulerService();

    private final ScheduledExecutorService executor =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sibim-scheduler");
            t.setDaemon(true);
            return t;
        });

    private SchedulerService() {}

    public static SchedulerService getInstance() { return INSTANCE; }

    private final java.util.concurrent.atomic.AtomicBoolean iniciado = new java.util.concurrent.atomic.AtomicBoolean();

    /** Once per run of SIBIM: it is called at every sign-in (MainApp.showMain), and each call added
     *  one more hourly tick (15-dic-2026: four accounts in a row at Tesorería's PC, four ticks). */
    public void start() {
        if (!iniciado.compareAndSet(false, true)) return;
        executor.scheduleAtFixedRate(this::tick, 0, 1, TimeUnit.HOURS);
        log.info("SchedulerService iniciado — revisión horaria de reportes programados");
    }


    public void stop() {
        executor.shutdownNow();
        log.info("SchedulerService detenido");
    }

    /** From this hour on (not only at 06:00 sharp: a PC switched on at 08:00 still does it). */
    static final int HORA_INICIO = 6;

    /**
     * Runs on every PC, but each day's work is done once: the first PC to
     * {@link ConfiguracionRepository#reclamar claim} it in the database does
     * it. Only while an administrator is signed in on this PC — the reports
     * and summaries must cover every área, and without a session (login
     * screen) or with an área-scoped one they came out empty or partial.
     */
    private void tick() {
        try {
            if (LocalTime.now().getHour() < HORA_INICIO) return;
            if (DatabaseConfig.isDemoMode() || DatabaseConfig.isOfflineMode()) return;
            if (!com.sibim.session.SessionManager.isAdmin()) return;
            // With the áreas' connection the day can't even be claimed (13-dic-2026: an error an hour
            // in «Errores de equipos»): Patrimonio's own PC does it.
            if (DatabaseConfig.esConexionDeAreas()) return;

            ConfiguracionRepository config = new ConfiguracionRepository();
            LocalDate hoyAvisos = LocalDate.now();
            if (config.reclamar("avisos_ultima_ejecucion", hoyAvisos.toString())) enviarAvisos(hoyAvisos);

            RespaldoAutomatico.ejecutarSiToca(hoyAvisos);

            // The fichas the QR labels download, in this version's design: once, by one PC.
            if (com.sibim.util.SupabaseStorage.isAvailable()
                    && config.reclamar("fichas_publicas_formato", FichaPublica.FORMATO))
                log.info("Fichas de los QR al formato {}: {} bienes en fila", FichaPublica.FORMATO, FichaPublica.renovarTodas());

            if (!"true".equals(config.get("reportes_habilitado", "false"))) return;

            String frecuencia = config.get("reportes_frecuencia", "MENSUAL");
            String carpeta    = config.get("reportes_carpeta",    "");
            String tipos      = config.get("reportes_tipos",      "INVENTARIO");
            String ultimaKey  = "reportes_ultima_ejecucion";
            String ultimaStr  = config.get(ultimaKey, "");

            LocalDate hoy      = LocalDate.now();
            LocalDate ultimaEj = parseDate(ultimaStr);

            if (!esTiempoDeEjecutar(frecuencia, hoy, ultimaEj)) return;
            if (!config.reclamar(ultimaKey, hoy.toString())) return;   // another PC is doing it

            log.info("Generando reportes programados (frecuencia={}, tipos={})", frecuencia, tipos);
            Generados g = generar(tipos, carpeta, frecuencia, hoy);
            log.info("Reportes programados completados para {}: {} en {}", hoy, g.archivos().size(), g.carpeta());
            TrayService.notify("Reportes generados",
                g.archivos().size() + " reportes del " + hoy.format(FECHA) + " en " + g.carpeta());
        } catch (Exception e) {
            // 11-dic-2026: the tick runs every hour, and the next one does it; the internet
            // dropping (8-dic, 29-oct) is not an error of the PC to report to Patrimonio.
            if (DatabaseConfig.esFallaDeRed(e))
                log.warn("Tarea programada: la base no contestó, se intenta en la próxima hora ({})", e.getMessage());
            else
                log.error("Error en SchedulerService.tick()", e);
        }
    }

    /** Daily reminders (préstamos) and the Monday summary — independent of the
     *  report frequency, which used to gate them (a "daily" reminder went out
     *  only when the monthly reports ran). */
    private void enviarAvisos(LocalDate hoy) {
        try {
            // Garantías por vencer — daily, here and only here (Alertas sent one each time it was opened).
            try {
                java.util.List<com.sibim.model.Producto> garantias =
                    new com.sibim.repository.ProductoRepository().findVencidosProximos(30);
                if (!garantias.isEmpty()) new EmailService().enviarAlertas(garantias);
            } catch (Exception e) {
                log.error("Error al revisar garantías para email", e);
            }

            // Préstamos vencidos/próximos — daily email reminder
            try {
                PrestamoRepository prestamoRepo = new PrestamoRepository();
                java.util.List<Prestamo> vencidos = prestamoRepo.findVencidos();
                java.util.List<Prestamo> proximos = prestamoRepo.findProximosAVencer(3);
                if (!vencidos.isEmpty() || !proximos.isEmpty())
                    new EmailService().enviarAvisoPrestamos(vencidos, proximos);
            } catch (Exception e) {
                log.error("Error al revisar préstamos para email", e);
            }

            // Resumen semanal — every Monday
            if (hoy.getDayOfWeek() == java.time.DayOfWeek.MONDAY) {
                try {
                    com.sibim.repository.ProductoRepository prodRepo = new com.sibim.repository.ProductoRepository();
                    com.sibim.repository.ResguardoRepository rsgRepo  = new com.sibim.repository.ResguardoRepository();
                    com.sibim.repository.MovimientoRepository movRepo  = new com.sibim.repository.MovimientoRepository();
                    PrestamoRepository prestamoRepo2 = new PrestamoRepository();

                    // The «Próxima revisión» of the bienes and the tasks of their fichas.
                    java.util.Map<String, com.sibim.model.Producto> porId = new java.util.HashMap<>();
                    for (com.sibim.model.Producto p : prodRepo.findAll(false)) porId.put(p.getId(), p);
                    java.util.List<com.sibim.model.Producto> proximasRev = MantenimientoService.juntas(
                        prodRepo.findProximasRevisiones(30), new MantenimientoService().comoRevisiones(30, porId));
                    java.util.List<Prestamo> prestVencidos               = prestamoRepo2.findVencidos();
                    java.util.List<Prestamo> prestActivos                = prestamoRepo2.findActivos();
                    java.util.List<com.sibim.model.Resguardo> rsgActivos = rsgRepo.findAll().stream()
                        .filter(r -> com.sibim.model.Resguardo.ESTADO_ACTIVO.equals(r.getEstado())).toList();
                    int movSemana = movRepo.findByDateRange(hoy.minusDays(7), hoy).size();

                    new EmailService().enviarResumenSemanal(proximasRev, prestVencidos, prestActivos, rsgActivos, movSemana);
                } catch (Exception e) {
                    log.error("Error al enviar resumen semanal", e);
                }
            }

        } catch (Exception e) {
            log.error("Error al enviar los avisos programados", e);
        }
    }

    public static final java.time.format.DateTimeFormatter FECHA = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Where the scheduled reports went, and which. */
    public record Generados(File carpeta, java.util.List<File> archivos) {}

    /** Where they go when the folder is empty or doesn't exist on this PC: the folder is kept in the
     *  database, the same for every PC, and a PC without it (another drive, another user) made the
     *  reports and kept them nowhere, marking the day as done (3-dic-2026). */
    public static File carpetaPorOmision() {
        return new File(new File(System.getProperty("user.home"), "Documents"), "SIBIM" + File.separator + "Reportes programados");
    }

    static File carpetaDestino(String carpeta) {
        File elegida = carpeta == null || carpeta.isBlank() ? null : new File(carpeta.strip());
        if (elegida != null && elegida.isDirectory()) return elegida;
        File r = carpetaPorOmision();
        r.mkdirs();
        return r;
    }

    /** The period of the Movimientos report: the one since the last report. */
    static LocalDate desdeMovimientos(String frecuencia, LocalDate hoy) {
        return switch (frecuencia == null ? "" : frecuencia.toUpperCase()) {
            case "DIARIO"  -> hoy.minusDays(1);
            case "SEMANAL" -> hoy.minusWeeks(1);
            default        -> hoy.minusMonths(1);
        };
    }

    /** Makes the reports of {@code tipos} («INVENTARIO,MOVIMIENTOS,ALERTAS») into the folder; also
     *  from «Generar ahora» in Configuración. One that fails doesn't stop the others. */
    public static Generados generar(String tipos, String carpeta, String frecuencia, LocalDate hoy) {
        File destDir = carpetaDestino(carpeta);
        ReporteService reporteService = new ReporteService();
        java.util.List<File> hechos = new java.util.ArrayList<>();
        for (String tipo : (tipos == null || tipos.isBlank() ? "INVENTARIO" : tipos).split(",")) {
            tipo = tipo.trim().toUpperCase();
            try {
                File pdf = switch (tipo) {
                    case "INVENTARIO"  -> reporteService.exportInventarioPdf(null, null);
                    case "MOVIMIENTOS" -> reporteService.exportMovimientosPdf(desdeMovimientos(frecuencia, hoy), hoy);
                    case "ALERTAS"     -> reporteService.exportAlertasPdf();
                    default            -> null;
                };
                if (pdf == null) continue;
                File destino = new File(destDir, tipo.toLowerCase() + "_" + hoy + ".pdf");
                Files.copy(pdf.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
                hechos.add(destino);
                log.info("Reporte {} copiado a {}", destino.getName(), destDir);
            } catch (Exception e) {
                log.error("Error generando reporte programado de tipo {}", tipo, e);
            }
        }
        return new Generados(destDir, hechos);
    }

    static boolean esTiempoDeEjecutar(String frecuencia, LocalDate hoy, LocalDate ultima) {
        if (ultima == null) return true;
        return switch (frecuencia.toUpperCase()) {
            case "DIARIO"   -> hoy.isAfter(ultima);
            case "SEMANAL"  -> hoy.isAfter(ultima.plusWeeks(1).minusDays(1));
            case "MENSUAL"  -> hoy.isAfter(ultima.plusMonths(1).minusDays(1));
            default         -> false;
        };
    }

    /** The date of the last reports, as saved (ISO), or null. */
    public static LocalDate parseFecha(String s) { return parseDate(s); }

    static LocalDate parseDate(String s) {
        try { return s != null && !s.isBlank() ? LocalDate.parse(s) : null; }
        catch (Exception e) { return null; }
    }
}
