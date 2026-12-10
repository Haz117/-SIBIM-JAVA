package com.sibim.model;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A PDF with fields to fill (an AcroForm, like the forms of a trámite) that Patrimonio uploaded
 * once, and what SIBIM puts in each field (10-dic-2026). {@link #getCampos()} maps the full name
 * of a field of the PDF to its regla: the key of a dato («codigo», «numero_serie»…), a fixed text
 * written after «=» («=MUNICIPIO DE IXMIQUILPAN»), or nothing to leave it empty.
 */
public class FormularioPdf {

    /** A regla that writes {@code texto} as it is. */
    public static final String TEXTO_FIJO = "=";

    private String id;
    private String nombre;
    private String archivoNombre;
    /** The PDF as uploaded; null when listed without it. */
    private byte[] archivo;
    private Map<String, String> campos = new LinkedHashMap<>();
    private String creadoPor;
    private LocalDateTime actualizado;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getArchivoNombre() { return archivoNombre; }
    public void setArchivoNombre(String archivoNombre) { this.archivoNombre = archivoNombre; }

    public byte[] getArchivo() { return archivo; }
    public void setArchivo(byte[] archivo) { this.archivo = archivo; }

    public Map<String, String> getCampos() { return campos; }
    public void setCampos(Map<String, String> campos) {
        this.campos = campos != null ? new LinkedHashMap<>(campos) : new LinkedHashMap<>();
    }

    public String getCreadoPor() { return creadoPor; }
    public void setCreadoPor(String creadoPor) { this.creadoPor = creadoPor; }

    public LocalDateTime getActualizado() { return actualizado; }
    public void setActualizado(LocalDateTime actualizado) { this.actualizado = actualizado; }

    /** How many of its fields SIBIM fills. */
    public long camposQueLlena() {
        return campos.values().stream().filter(r -> r != null && !r.isBlank() && !TEXTO_FIJO.equals(r)).count();
    }

    @Override public String toString() { return nombre; }
}
