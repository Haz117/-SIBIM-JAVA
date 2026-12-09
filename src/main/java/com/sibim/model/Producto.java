package com.sibim.model;

import com.sibim.model.enums.EstadoProducto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.util.ProductoUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

public class Producto implements Cloneable {
    private String id;
    private String nombre;
    private String codigo;
    private String descripcion;
    private String categoriaId;
    private String categoriaNombre;
    private String categoriaColor;
    private BigDecimal precioCompra;
    private BigDecimal precioVenta;
    private int stockActual;
    private int stockMinimo;
    private int stockMaximo;
    private UnidadMedida unidad;
    private String proveedor;
    private LocalDate fechaVencimiento;
    private String fotoUrl;
    private String facturaUrl;
    private String numeroSerie;
    private String marca;
    private String modelo;
    private String ubicacion;
    private String area;
    private String resguardante;
    private LocalDateTime creadoEn;
    private LocalDateTime actualizadoEn;
    private LocalDate fechaBaja;
    private String motivoBaja;
    private LocalDate fechaAdquisicion;
    private Integer vidaUtilAnios;      // nullable — not all assets need depreciation
    private BigDecimal valorResidual;   // defaults to ZERO
    private boolean etiquetado;
    private List<String> fotosUrls = new java.util.ArrayList<>();

    /** An independent copy, the way every SQL read hands out a fresh object.
     *  The demo and offline stores keep their bienes in memory and return
     *  copies, so a form that edits the object (and is then cancelled) or a
     *  save that compares "before" with "after" never touches the store's own
     *  instance. Every field is immutable except the photo list. */
    public Producto copia() {
        try {
            Producto c = (Producto) super.clone();
            c.fotosUrls = new java.util.ArrayList<>(fotosUrls);
            return c;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }

    public Producto() {}

    /** A bien is "dado de baja" (formally decommissioned) once it has a
     *  baja date — this is a soft-delete: the record and its full movement
     *  history stay in the database for audits, it's just excluded from the
     *  active inventory by default (see ProductoRepository#findAll). */
    public boolean isDadoDeBaja() { return fechaBaja != null; }

    // --- Computed field: estado (not stored in DB) ---
    public EstadoProducto getEstado() {
        return ProductoUtils.computeEstado(stockActual, stockMinimo, fechaVencimiento);
    }

    // --- Computed field: valor total ---
    /** Valor patrimonial: costo de adquisición × cantidad. A municipal bien
     *  has no sale price; this used to multiply precio_venta, so a bien
     *  captured with only its purchase price counted as $0 in the dashboard,
     *  the organigrama, reports and the acta de entrega-recepción. */
    public BigDecimal getValorTotal() {
        return getValorUnitario().multiply(BigDecimal.valueOf(stockActual));
    }

    /** Costo de adquisición por unidad (precio de compra). */
    public BigDecimal getValorUnitario() {
        return precioCompra != null ? precioCompra : BigDecimal.ZERO;
    }

    /**
     * Straight-line depreciation (línea recta, SAT Mexico standard).
     * Returns null if precioCompra, fechaAdquisicion, or vidaUtilAnios are null/zero.
     * Returns zero if fully depreciated or not yet started.
     */
    public BigDecimal getValorDepreciado() {
        return getValorDepreciadoEn(LocalDate.now());
    }

    /** Same straight-line calculation as {@link #getValorDepreciado()} but evaluated
     *  at an arbitrary reference date — lets callers project future/past book value
     *  (e.g. a depreciation trend chart) without duplicating the formula. */
    public BigDecimal getValorDepreciadoEn(LocalDate fecha) {
        if (precioCompra == null || precioCompra.compareTo(BigDecimal.ZERO) <= 0
                || fechaAdquisicion == null || vidaUtilAnios == null || vidaUtilAnios <= 0)
            return null;
        BigDecimal residual = valorResidual != null ? valorResidual : BigDecimal.ZERO;
        BigDecimal depreciable = precioCompra.subtract(residual);
        if (depreciable.compareTo(BigDecimal.ZERO) <= 0) return residual;
        long diasTranscurridos = ChronoUnit.DAYS.between(fechaAdquisicion, fecha);
        if (diasTranscurridos <= 0) return precioCompra;
        BigDecimal depAnual = depreciable.divide(BigDecimal.valueOf(vidaUtilAnios), 10, RoundingMode.HALF_UP);
        BigDecimal depAcumulada = depAnual.multiply(BigDecimal.valueOf(diasTranscurridos)).divide(BigDecimal.valueOf(365), 10, RoundingMode.HALF_UP);
        if (depAcumulada.compareTo(depreciable) >= 0) return residual;
        return precioCompra.subtract(depAcumulada).setScale(2, RoundingMode.HALF_UP);
    }

    /** Valor en libros de todo el renglón: {@link #getValorDepreciado()} (one
     *  piece) × cantidad, the same way {@link #getValorTotal()} values it. A lot
     *  of 140 chairs at $517.86 is worth $72,500, not $517.86, in the acta de
     *  entrega-recepción and every total. Null when the piece's is. */
    public BigDecimal getValorDepreciadoTotal() {
        return porCantidad(getValorDepreciado());
    }

    /** {@link #getValorDepreciadoEn} for the whole renglón (× cantidad). */
    public BigDecimal getValorDepreciadoTotalEn(LocalDate fecha) {
        return porCantidad(getValorDepreciadoEn(fecha));
    }

    private BigDecimal porCantidad(BigDecimal porPieza) {
        return porPieza == null ? null : porPieza.multiply(BigDecimal.valueOf(stockActual));
    }

    /** 0-100 percentage already depreciated. Returns null if data incomplete. */
    public Integer getPorcentajeDepreciado() {
        BigDecimal valorDep = getValorDepreciado();
        if (valorDep == null || precioCompra == null || precioCompra.compareTo(BigDecimal.ZERO) <= 0) return null;
        BigDecimal perdida = precioCompra.subtract(valorDep);
        return perdida.multiply(BigDecimal.valueOf(100))
            .divide(precioCompra, 0, RoundingMode.HALF_UP).intValue();
    }

    // Getters and setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public String getCategoriaId() { return categoriaId; }
    public void setCategoriaId(String categoriaId) { this.categoriaId = categoriaId; }

    public String getCategoriaNombre() { return categoriaNombre; }
    public void setCategoriaNombre(String categoriaNombre) { this.categoriaNombre = categoriaNombre; }

    public String getCategoriaColor() { return categoriaColor; }
    public void setCategoriaColor(String categoriaColor) { this.categoriaColor = categoriaColor; }

    public BigDecimal getPrecioCompra() { return precioCompra; }
    public void setPrecioCompra(BigDecimal precioCompra) { this.precioCompra = precioCompra; }

    public BigDecimal getPrecioVenta() { return precioVenta; }
    public void setPrecioVenta(BigDecimal precioVenta) { this.precioVenta = precioVenta; }

    public int getStockActual() { return stockActual; }
    public void setStockActual(int stockActual) { this.stockActual = stockActual; }

    public int getStockMinimo() { return stockMinimo; }
    public void setStockMinimo(int stockMinimo) { this.stockMinimo = stockMinimo; }

    public int getStockMaximo() { return stockMaximo; }
    public void setStockMaximo(int stockMaximo) { this.stockMaximo = stockMaximo; }

    public UnidadMedida getUnidad() { return unidad; }
    public void setUnidad(UnidadMedida unidad) { this.unidad = unidad; }

    public String getProveedor() { return proveedor; }
    public void setProveedor(String proveedor) { this.proveedor = proveedor; }

    public LocalDate getFechaVencimiento() { return fechaVencimiento; }
    public void setFechaVencimiento(LocalDate fechaVencimiento) { this.fechaVencimiento = fechaVencimiento; }

    public String getFotoUrl() { return fotoUrl; }
    public void setFotoUrl(String fotoUrl) { this.fotoUrl = fotoUrl; }

    public String getFacturaUrl() { return facturaUrl; }
    public void setFacturaUrl(String facturaUrl) { this.facturaUrl = facturaUrl; }

    public String getNumeroSerie() { return numeroSerie; }
    public void setNumeroSerie(String numeroSerie) { this.numeroSerie = numeroSerie; }
    public String getMarca() { return marca; }
    public void setMarca(String marca) { this.marca = marca; }
    public String getModelo() { return modelo; }
    public void setModelo(String modelo) { this.modelo = modelo; }

    public String getUbicacion() { return ubicacion; }
    public void setUbicacion(String ubicacion) { this.ubicacion = ubicacion; }

    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }

    public String getResguardante() { return resguardante; }
    public void setResguardante(String resguardante) { this.resguardante = resguardante; }

    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }

    public LocalDateTime getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(LocalDateTime actualizadoEn) { this.actualizadoEn = actualizadoEn; }

    public LocalDate getFechaBaja() { return fechaBaja; }
    public void setFechaBaja(LocalDate fechaBaja) { this.fechaBaja = fechaBaja; }

    public String getMotivoBaja() { return motivoBaja; }
    public void setMotivoBaja(String motivoBaja) { this.motivoBaja = motivoBaja; }

    public LocalDate getFechaAdquisicion() { return fechaAdquisicion; }
    public void setFechaAdquisicion(LocalDate fechaAdquisicion) { this.fechaAdquisicion = fechaAdquisicion; }

    public Integer getVidaUtilAnios() { return vidaUtilAnios; }
    public void setVidaUtilAnios(Integer vidaUtilAnios) { this.vidaUtilAnios = vidaUtilAnios; }

    public BigDecimal getValorResidual() { return valorResidual; }
    public void setValorResidual(BigDecimal valorResidual) { this.valorResidual = valorResidual; }

    public boolean isEtiquetado() { return etiquetado; }
    public void setEtiquetado(boolean etiquetado) { this.etiquetado = etiquetado; }

    public List<String> getFotosUrls() { return fotosUrls; }
    public void setFotosUrls(List<String> fotosUrls) { this.fotosUrls = fotosUrls != null ? fotosUrls : new java.util.ArrayList<>(); }

    // ── Comité de Bajas con Dictamen ──────────────────────────────────
    private String    tipoDestinoBaja;
    private String    dictamenBaja;
    private String    numeroActaBaja;
    private LocalDate fechaDictamen;

    public String    getTipoDestinoBaja()   { return tipoDestinoBaja; }
    public void      setTipoDestinoBaja(String tipoDestinoBaja)   { this.tipoDestinoBaja = tipoDestinoBaja; }

    public String    getDictamenBaja()      { return dictamenBaja; }
    public void      setDictamenBaja(String dictamenBaja)         { this.dictamenBaja = dictamenBaja; }

    public String    getNumeroActaBaja()    { return numeroActaBaja; }
    public void      setNumeroActaBaja(String numeroActaBaja)     { this.numeroActaBaja = numeroActaBaja; }

    public LocalDate getFechaDictamen()     { return fechaDictamen; }
    public void      setFechaDictamen(LocalDate fechaDictamen)    { this.fechaDictamen = fechaDictamen; }

    // ── Baja definitiva (V34) ─────────────────────────────────────────
    /** When the destino final of a bien de baja was carried out and with what
     *  document (acta de destrucción, contrato de donación, acuerdo de cabildo…). */
    private LocalDate bajaDefinitivaFecha;
    private String    bajaDefinitivaDocumento;

    public LocalDate getBajaDefinitivaFecha() { return bajaDefinitivaFecha; }
    public void setBajaDefinitivaFecha(LocalDate f) { this.bajaDefinitivaFecha = f; }
    public String getBajaDefinitivaDocumento() { return bajaDefinitivaDocumento; }
    public void setBajaDefinitivaDocumento(String d) { this.bajaDefinitivaDocumento = d; }

    /** Dado de baja and its destino final carried out: it can't come back. */
    public boolean isBajaDefinitiva() { return fechaBaja != null && bajaDefinitivaFecha != null; }

    // ── Revisión del área (V34) ───────────────────────────────────────
    /** The área said the bien is theirs (nota empty) or that it isn't / they
     *  can't find it (nota says why). Cleared when the bien changes área. */
    private LocalDateTime revisadoAreaEn;
    private String revisadoAreaPor;
    private String revisionAreaNota;

    public LocalDateTime getRevisadoAreaEn() { return revisadoAreaEn; }
    public void setRevisadoAreaEn(LocalDateTime t) { this.revisadoAreaEn = t; }
    public String getRevisadoAreaPor() { return revisadoAreaPor; }
    public void setRevisadoAreaPor(String s) { this.revisadoAreaPor = s; }
    public String getRevisionAreaNota() { return revisionAreaNota; }
    public void setRevisionAreaNota(String s) { this.revisionAreaNota = s; }

    /** The área already looked at it, either answer. */
    public boolean isRevisadoPorArea() { return revisadoAreaEn != null; }
    /** The área said it isn't theirs or they don't have it: Patrimonio has to look. */
    public boolean isObservadoPorArea() { return revisadoAreaEn != null && revisionAreaNota != null && !revisionAreaNota.isBlank(); }
    /** What Patrimonio told the área when it sent the bien back to «Por revisar»
     *  (9-nov-2026: "it is yours, it's in the bodega"), so the área doesn't answer
     *  "no es" again without knowing why. The same column as the área's note,
     *  while the bien waits for the área's answer; null when there is none. */
    public String getMensajePatrimonio() {
        return revisadoAreaEn == null && revisionAreaNota != null && !revisionAreaNota.isBlank() ? revisionAreaNota : null;
    }

    // ── Inventario físico MLA ─────────────────────────────────────────
    private String estadoFisico;   // BUENO / REGULAR / MALO / DEFICIENTE
    private String numeroFactura;  // número del documento de compra (no la URL)
    private String folioFiscal;    // UUID del CFDI de esa factura (V33)

    public String getEstadoFisico() { return estadoFisico; }
    public void setEstadoFisico(String estadoFisico) { this.estadoFisico = estadoFisico; }

    public String getNumeroFactura() { return numeroFactura; }
    public void setNumeroFactura(String numeroFactura) { this.numeroFactura = numeroFactura; }

    public String getFolioFiscal() { return folioFiscal; }
    public void setFolioFiscal(String folioFiscal) { this.folioFiscal = folioFiscal; }

    /** The invoice as the formats print it: its número and, below, the folio
     *  fiscal; either alone when the other is missing. Null when there is neither. */
    public String getFacturaParaFormato() {
        boolean n = numeroFactura != null && !numeroFactura.isBlank();
        boolean f = folioFiscal != null && !folioFiscal.isBlank()
            && !(n && folioFiscal.trim().equalsIgnoreCase(numeroFactura.trim()));   // the same UUID twice
        if (n && f) return numeroFactura.trim() + "\n" + folioFiscal.trim();
        return n ? numeroFactura.trim() : f ? folioFiscal.trim() : null;
    }

    /** "A1B2C3D4-0000-4000-8000-000000000001", or the same 32 hex digits without the
     *  dashes: a CFDI's folio fiscal, which is what got typed as número de factura. */
    public static boolean pareceFolioFiscal(String s) {
        if (s == null) return false;
        String t = s.trim();
        return t.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
            || t.matches("(?i)[0-9a-f]{32}");
    }

    // ── Mantenimiento ─────────────────────────────────────────────────
    private LocalDate proximaRevision;
    private String notasMantenimiento;

    public LocalDate getProximaRevision() { return proximaRevision; }
    public void setProximaRevision(LocalDate proximaRevision) { this.proximaRevision = proximaRevision; }

    public String getNotasMantenimiento() { return notasMantenimiento; }
    public void setNotasMantenimiento(String notasMantenimiento) { this.notasMantenimiento = notasMantenimiento; }

    // ── Campos patrimoniales de formatos oficiales ────────────────────────
    private String claveArmonizada;  // clave CONAC, la de su categoría: ej. "1.2.4.1.1.511"
    private String color;            // color/material del bien (columna COLOR en resguardo)
    private String noMotor;          // número de motor (vehículos)
    private String tipoBien;         // tipo de bien / tipo de vehículo (3/2 ton, etc.)
    private String noTarjetaCirculacion;
    private String noPolizaSeguro;

    public String getClaveArmonizada() { return claveArmonizada; }
    public void setClaveArmonizada(String claveArmonizada) { this.claveArmonizada = claveArmonizada; }
    /** Its number in SIACOR, the accounting system: «5110010049I» (V40, 9-dic-2026). */
    private String claveSiacor;
    public String getClaveSiacor() { return claveSiacor; }
    public void setClaveSiacor(String claveSiacor) { this.claveSiacor = claveSiacor; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    /** «4 CIL.», «2.5 L», «1600 CC» (V37, 2-dic-2026). */
    private String cilindraje;
    public String getCilindraje() { return cilindraje; }
    public void setCilindraje(String cilindraje) { this.cilindraje = cilindraje; }
    public String getNoMotor() { return noMotor; }
    public void setNoMotor(String noMotor) { this.noMotor = noMotor; }
    public String getTipoBien() { return tipoBien; }
    public void setTipoBien(String tipoBien) { this.tipoBien = tipoBien; }
    public String getNoTarjetaCirculacion() { return noTarjetaCirculacion; }
    public void setNoTarjetaCirculacion(String v) { this.noTarjetaCirculacion = v; }
    public String getNoPolizaSeguro() { return noPolizaSeguro; }
    public void setNoPolizaSeguro(String v) { this.noPolizaSeguro = v; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Producto p)) return false;
        return Objects.equals(id, p.id);
    }

    @Override
    public int hashCode() { return Objects.hashCode(id); }

    @Override
    public String toString() { return nombre + " (" + codigo + ")"; }
}
