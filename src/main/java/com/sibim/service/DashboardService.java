package com.sibim.service;

import com.sibim.model.Movimiento;
import com.sibim.model.Producto;
import com.sibim.repository.MovimientoRepository;
import com.sibim.repository.ProductoRepository;
import com.sibim.util.AppExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;

/**
 * Aggregates all data needed by the dashboard in a single service call.
 * The repository queries run in parallel so the total load time equals the
 * slowest query, not the sum of them all.
 */
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);

    private final ProductoRepository   productoRepo;
    private final MovimientoRepository movimientoRepo;

    public DashboardService() { this(new ProductoRepository(), new MovimientoRepository()); }
    DashboardService(ProductoRepository productoRepo, MovimientoRepository movimientoRepo) {
        this.productoRepo   = productoRepo;
        this.movimientoRepo = movimientoRepo;
    }

    public Resumen cargarResumen() throws SQLException {
        int anioActual   = LocalDate.now().getYear();
        int anioAnterior = anioActual - 1;
        ExecutorService exec = AppExecutor.pool();
        var fStats        = async(() -> productoRepo.getStats(),                  exec);
        var fCatValores   = async(() -> productoRepo.getValorPorCategoria(),      exec);
        var fGarantias    = async(() -> productoRepo.findVencidosProximos(30),    exec);
        var fProximasRev  = async(() -> productoRepo.findProximasRevisiones(30),  exec);
        var fMovHoy       = async(() -> movimientoRepo.findToday(),               exec);
        var fMovSemana    = async(() -> movimientoRepo.findLastNDays(7),          exec);
        var fByArea          = async(() -> productoRepo.countByArea(5),              exec);
        var fMovsActual      = async(() -> movimientoRepo.countByAnio(anioActual),   exec);
        var fMovsAnterior    = async(() -> movimientoRepo.countByAnio(anioAnterior), exec);

        try {
            CompletableFuture.allOf(
                fStats, fCatValores, fGarantias, fProximasRev,
                fMovHoy, fMovSemana, fByArea,
                fMovsActual, fMovsAnterior).join();
        } catch (CompletionException ce) {
            Throwable cause = ce.getCause();
            if (cause instanceof SQLException sql) throw sql;
            throw new RuntimeException(cause);
        }

        var stats  = fStats.join();
        var movHoy = fMovHoy.join();
        log.debug("Dashboard (paralelo): {} bienes, {} categorías, {} movs hoy",
            stats.total(), stats.categorias(), movHoy.size());
        return new Resumen(stats, fCatValores.join(),
                           fGarantias.join(), fProximasRev.join(), movHoy, fMovSemana.join(),
                           fByArea.join(), fMovsActual.join(), fMovsAnterior.join());
    }

    // Wraps a checked-exception supplier into a CompletableFuture.
    private static <T> CompletableFuture<T> async(SqlSupplier<T> s, ExecutorService exec) {
        return CompletableFuture.supplyAsync(() -> {
            try { return s.get(); }
            catch (SQLException e) { throw new CompletionException(e); }
        }, exec);
    }

    @FunctionalInterface
    private interface SqlSupplier<T> { T get() throws SQLException; }

    // ── Cache ────────────────────────────────────────────────────────────────

    private static final long CACHE_TTL_MS = 30_000;

    /** The summary depends on who is signed in (área scope) and on the mode,
     *  so it is kept with its owner: Patrimonio's must never be handed to the
     *  área account that signs in on the same PC a few seconds later. */
    private record EnCache(Resumen resumen, Object dueno, long cargadoEn) {}
    private static volatile EnCache enCache;

    /** Returns cached data if fresh and of the same session, otherwise fetches and caches. */
    public Resumen getCachedOrFetch() throws SQLException {
        Object quien = claveSesion();
        EnCache c = enCache;
        if (c != null && java.util.Objects.equals(c.dueno(), quien)
                && System.currentTimeMillis() - c.cargadoEn() < CACHE_TTL_MS)
            return c.resumen();
        Resumen r = cargarResumen();
        enCache = new EnCache(r, quien, System.currentTimeMillis());
        return r;
    }

    public void invalidateCache() { enCache = null; }

    private static Object claveSesion() {
        var u = com.sibim.session.SessionManager.getCurrentUser();
        return (u == null ? "-" : u.getId() + "|" + u.getRol() + "|" + u.getArea())
            + "|" + com.sibim.db.DatabaseConfig.isOfflineMode();
    }

    /** Panel ejecutivo (tesorería/presidencia): % del patrimonio ya
     *  depreciado y qué bienes ya cumplieron su vida útil o la cumplen en los
     *  próximos 12 meses — a diferencia de {@link #cargarResumen}, esto recorre
     *  el inventario completo (la depreciación se calcula en Java por bien, no
     *  hay agregado en SQL), así que se calcula bajo demanda en vez de cada 30 s.
     *  3-dic-2026: antes listaba solo los que terminaban «este año» (en diciembre
     *  ya casi todos habían pasado, y los de años anteriores no salían nunca). */
    public ResumenEjecutivo calcularResumenEjecutivo() throws SQLException {
        return calcularResumenEjecutivo(LocalDate.now());
    }

    ResumenEjecutivo calcularResumenEjecutivo(LocalDate hoy) throws SQLException {
        List<Producto> activos = productoRepo.findAll(false);
        BigDecimal valorCompraTotal = BigDecimal.ZERO;
        BigDecimal valorDepreciadoTotal = BigDecimal.ZERO;
        int conDatosDepreciacion = 0;
        List<Producto> yaCumplieron = new ArrayList<>();
        List<Producto> proximos = new ArrayList<>();
        LocalDate enUnAnio = hoy.plusMonths(12);

        for (Producto p : activos) {
            BigDecimal valorDep = p.getValorDepreciadoTotal();
            if (valorDep == null) continue;
            conDatosDepreciacion++;
            valorCompraTotal = valorCompraTotal.add(p.getValorTotal());
            valorDepreciadoTotal = valorDepreciadoTotal.add(valorDep);

            LocalDate fin = finVidaUtil(p);
            if (!fin.isAfter(hoy)) yaCumplieron.add(p);
            else if (!fin.isAfter(enUnAnio)) proximos.add(p);
        }
        java.util.Comparator<Producto> porFin = java.util.Comparator.comparing(DashboardService::finVidaUtil);
        yaCumplieron.sort(porFin);
        proximos.sort(porFin);

        double porcentajeDepreciado = valorCompraTotal.signum() > 0
            ? valorCompraTotal.subtract(valorDepreciadoTotal)
                .divide(valorCompraTotal, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).doubleValue()
            : 0.0;

        return new ResumenEjecutivo(activos.size(), conDatosDepreciacion, valorCompraTotal,
            valorDepreciadoTotal, porcentajeDepreciado, List.copyOf(yaCumplieron), List.copyOf(proximos));
    }

    /** The day a bien's vida útil ends; only for bienes with depreciation data. */
    public static LocalDate finVidaUtil(Producto p) {
        return p.getFechaAdquisicion().plusYears(p.getVidaUtilAnios());
    }

    public record ResumenEjecutivo(
            int totalBienes,
            int bienesConDatosDepreciacion,
            BigDecimal valorCompraTotal,
            BigDecimal valorDepreciadoTotal,
            double porcentajeDepreciado,
            /** Their vida útil already ended (oldest first): candidates for baja. */
            List<Producto> yaCumplieronVidaUtil,
            /** It ends within the next 12 months (soonest first). */
            List<Producto> cumplenEn12Meses) {}

    public record Resumen(
            ProductoRepository.ProductoStats stats,
            List<ProductoRepository.CategoriaValor> catValores,
            /** Garantías vencidas o por vencer en 30 días — same list as the Alertas screen. */
            List<Producto> garantias,
            List<Producto> proximasRevisiones,
            List<Movimiento> movHoy,
            List<Movimiento> movSemana,
            LinkedHashMap<String, Long> byArea,
            long movsAnioActual,
            long movsAnioAnterior) {}
}
