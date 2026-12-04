package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.repository.MovimientoRepository;
import com.sibim.repository.ProductoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Tests for DashboardService#calcularResumenEjecutivo — the panel ejecutivo
 *  (tesorería/presidencia) that shows % de depreciación acumulada del
 *  patrimonio, qué bienes ya cumplieron su vida útil y cuáles la cumplen
 *  en los próximos 12 meses. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardServiceEjecutivoTest {

    @Mock ProductoRepository   mockProductoRepo;
    @Mock MovimientoRepository mockMovimientoRepo;

    private DashboardService service;

    @BeforeEach
    void setUp() {
        service = new DashboardService(mockProductoRepo, mockMovimientoRepo);
    }

    @Test
    void sinBienes_retornaCeros() throws Exception {
        when(mockProductoRepo.findAll(false)).thenReturn(List.of());

        var r = service.calcularResumenEjecutivo();

        assertEquals(0, r.totalBienes());
        assertEquals(0, r.bienesConDatosDepreciacion());
        assertEquals(0.0, r.porcentajeDepreciado());
        assertTrue(r.yaCumplieronVidaUtil().isEmpty());
        assertTrue(r.cumplenEn12Meses().isEmpty());
    }

    @Test
    void bienSinDatosDeDepreciacion_seExcluyeDelCalculo() throws Exception {
        Producto sinDatos = new Producto();
        sinDatos.setStockActual(1);
        sinDatos.setPrecioCompra(BigDecimal.valueOf(1000)); // sin fechaAdquisicion/vidaUtilAnios
        when(mockProductoRepo.findAll(false)).thenReturn(List.of(sinDatos));

        var r = service.calcularResumenEjecutivo();

        assertEquals(1, r.totalBienes());
        assertEquals(0, r.bienesConDatosDepreciacion());
        assertEquals(BigDecimal.ZERO, r.valorCompraTotal());
    }

    @Test
    void bienTotalmenteDepreciado_suma100PorCiento() throws Exception {
        Producto p = new Producto();
        p.setStockActual(1);
        p.setPrecioCompra(BigDecimal.valueOf(10000));
        p.setValorResidual(BigDecimal.ZERO);
        p.setFechaAdquisicion(LocalDate.now().minusYears(10));
        p.setVidaUtilAnios(2); // vida útil vencida hace años -> valorDepreciado = residual = 0
        when(mockProductoRepo.findAll(false)).thenReturn(List.of(p));

        var r = service.calcularResumenEjecutivo();

        assertEquals(1, r.bienesConDatosDepreciacion());
        assertEquals(100.0, r.porcentajeDepreciado(), 0.01);
    }

    @Test
    void bienReciente_depreciacionCercanaACero() throws Exception {
        Producto p = new Producto();
        p.setStockActual(1);
        p.setPrecioCompra(BigDecimal.valueOf(10000));
        p.setValorResidual(BigDecimal.ZERO);
        p.setFechaAdquisicion(LocalDate.now()); // recién adquirido
        p.setVidaUtilAnios(10);
        when(mockProductoRepo.findAll(false)).thenReturn(List.of(p));

        var r = service.calcularResumenEjecutivo();

        assertEquals(0.0, r.porcentajeDepreciado(), 0.5);
    }

    /** 3-dic-2026: in December «este año» was almost all past, and the ones of other years never came out. */
    @Test
    void yaCumplieron_yLosDeLosProximos12Meses_cadaUnoEnSuLista() throws Exception {
        LocalDate hoy = LocalDate.of(2026, 12, 3);
        Producto vieja = bien("Laptop vieja", LocalDate.of(2019, 5, 1), 3);      // terminó en 2022
        Producto ayer = bien("Impresora", LocalDate.of(2023, 12, 2), 3);         // terminó ayer
        Producto hoyMismo = bien("Escáner", LocalDate.of(2023, 12, 3), 3);       // termina hoy
        Producto enMarzo = bien("Silla", LocalDate.of(2017, 3, 1), 10);          // 2027-03-01
        Producto enUnAnio = bien("Mesa", LocalDate.of(2017, 12, 3), 10);         // 2027-12-03: justo 12 meses
        Producto despues = bien("Archivero", LocalDate.of(2017, 12, 4), 10);     // 2027-12-04: ya no
        when(mockProductoRepo.findAll(false)).thenReturn(List.of(enMarzo, despues, ayer, vieja, enUnAnio, hoyMismo));

        var r = service.calcularResumenEjecutivo(hoy);

        assertEquals(List.of("Laptop vieja", "Impresora", "Escáner"),
            r.yaCumplieronVidaUtil().stream().map(Producto::getNombre).toList(), "los más viejos primero");
        assertEquals(List.of("Silla", "Mesa"),
            r.cumplenEn12Meses().stream().map(Producto::getNombre).toList(), "los más próximos primero");
    }

    @Test
    void bienQueCumpleVidaUtilEnMuchosAnios_noSeLista() throws Exception {
        when(mockProductoRepo.findAll(false)).thenReturn(List.of(bien("Nuevo", LocalDate.now(), 15)));

        var r = service.calcularResumenEjecutivo();

        assertTrue(r.yaCumplieronVidaUtil().isEmpty());
        assertTrue(r.cumplenEn12Meses().isEmpty());
    }

    private static Producto bien(String nombre, LocalDate adquirido, int vidaUtil) {
        Producto p = new Producto();
        p.setStockActual(1);
        p.setNombre(nombre);
        p.setPrecioCompra(BigDecimal.valueOf(10000));
        p.setFechaAdquisicion(adquirido);
        p.setVidaUtilAnios(vidaUtil);
        return p;
    }

    @Test
    void valorCompraYDepreciadoTotal_sumanSoloBienesConDatos() throws Exception {
        Producto conDatos = new Producto();
        conDatos.setStockActual(1);
        conDatos.setPrecioCompra(BigDecimal.valueOf(5000));
        conDatos.setValorResidual(BigDecimal.ZERO);
        conDatos.setFechaAdquisicion(LocalDate.now().minusYears(1));
        conDatos.setVidaUtilAnios(5);

        Producto sinDatos = new Producto();
        sinDatos.setStockActual(1);
        sinDatos.setPrecioCompra(BigDecimal.valueOf(99999)); // no debe sumar: falta vidaUtilAnios

        when(mockProductoRepo.findAll(false)).thenReturn(List.of(conDatos, sinDatos));

        var r = service.calcularResumenEjecutivo();

        assertEquals(0, BigDecimal.valueOf(5000).compareTo(r.valorCompraTotal()));
    }
}
