package com.sibim.model;

import java.math.BigDecimal;

/** One bien of an acta de entrega-recepción, as it was the day it was handed over (V38). */
public class ActaItem {
    private String id;
    private String actaId;
    private String productoId;
    private int orden;
    private String codigo;
    private String nombre;
    private String numeroSerie;
    private String area;
    private String resguardante;
    /** The folio of the resguardo it was in, or null. */
    private String resguardo;
    private BigDecimal valor;

    /** A bien as it is now. */
    public static ActaItem de(Producto p, String resguardo) {
        ActaItem it = new ActaItem();
        it.productoId = p.getId();
        it.codigo = p.getCodigo();
        it.nombre = p.getNombre();
        it.numeroSerie = p.getNumeroSerie();
        it.area = p.getArea();
        it.resguardante = p.getResguardante();
        it.resguardo = resguardo;
        it.valor = p.getValorTotal();
        return it;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getActaId() { return actaId; }
    public void setActaId(String actaId) { this.actaId = actaId; }
    public String getProductoId() { return productoId; }
    public void setProductoId(String productoId) { this.productoId = productoId; }
    public int getOrden() { return orden; }
    public void setOrden(int orden) { this.orden = orden; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getNumeroSerie() { return numeroSerie; }
    public void setNumeroSerie(String numeroSerie) { this.numeroSerie = numeroSerie; }
    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }
    public String getResguardante() { return resguardante; }
    public void setResguardante(String resguardante) { this.resguardante = resguardante; }
    public String getResguardo() { return resguardo; }
    public void setResguardo(String resguardo) { this.resguardo = resguardo; }
    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }
}
