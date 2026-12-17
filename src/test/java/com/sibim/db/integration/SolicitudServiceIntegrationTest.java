package com.sibim.db.integration;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Solicitud;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.service.SolicitudService;
import com.sibim.session.SessionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** The áreas no longer send requests through SIBIM. Patrimonio can still answer
 *  the ones that were waiting from before: approve (the document is created) or
 *  reject with a reason. */
@org.junit.jupiter.api.TestInstance(org.junit.jupiter.api.TestInstance.Lifecycle.PER_CLASS)
class SolicitudServiceIntegrationTest extends IntegrationTestBase {

    private static final String AREA  = "Dirección de Catastro";
    private static final String OTRA  = "Dirección de Ecología";
    private final SolicitudService servicio = new SolicitudService();

    @BeforeEach
    void bienes() throws SQLException {
        try (Connection c = DatabaseConfig.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO categories (id, nombre, color) VALUES ('cat-s', 'Solicitudes', '#22C55E')")) {
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO products (id, nombre, codigo, categoria_id, area, stock_actual) VALUES (?,?,?,?,?,1)")) {
                for (String[] b : new String[][]{{"b-1", "Laptop", "CAT/01", AREA}, {"b-2", "Proyector", "ECO/01", OTRA}}) {
                    ps.setString(1, b[0]); ps.setString(2, b[1]); ps.setString(3, b[2]);
                    ps.setString(4, "cat-s"); ps.setString(5, b[3]);
                    ps.executeUpdate();
                }
            }
        }
    }

    @AfterEach
    void salir() { SessionManager.logout(); }

    @Test
    void lasAreasYaNoEnvianSolicitudes() throws Exception {
        LocalDate devolucion = LocalDate.now().plusDays(10);
        for (Rol rol : new Rol[]{ Rol.DIRECCION, Rol.SECRETARIO, Rol.ADMIN }) {
            entrarComo(rol, rol == Rol.ADMIN ? null : AREA);
            assertThrows(SecurityException.class,
                () -> servicio.solicitarPrestamo("b-1", OTRA, "Ana Ruiz", "Analista", "Evento", devolucion), rol.name());
            assertThrows(SecurityException.class,
                () -> servicio.solicitarResguardo("b-1", "Luis Mora", "Jefe", null), rol.name());
        }
        assertEquals(0, contar("SELECT COUNT(*) FROM solicitudes"));
    }

    @Test
    void patrimonioApruebaElPrestamoQueQuedoPendiente() throws Exception {
        Solicitud s = pendiente(Solicitud.TIPO_PRESTAMO, "b-1", "Laptop", "CAT/01", AREA, OTRA, "Ana Ruiz");

        entrarComo(Rol.DIRECCION, AREA);
        assertEquals(1, servicio.deMisAreas().size());
        assertTrue(servicio.pendientes().isEmpty(), "la bandeja es solo del administrador");
        assertThrows(SecurityException.class, () -> servicio.aprobar(s.id()));

        entrarComo(Rol.ADMIN, null);
        assertEquals(1, servicio.countPendientes());
        String folio = servicio.aprobar(s.id());
        assertEquals(1, contar("SELECT COUNT(*) FROM prestamos WHERE numero = '" + folio + "' AND producto_id = 'b-1'"));
        assertEquals(0, servicio.countPendientes());
        assertThrows(IllegalStateException.class, () -> servicio.aprobar(s.id()), "ya atendida");

        entrarComo(Rol.DIRECCION, AREA);
        Solicitud vista = servicio.deMisAreas().get(0);
        assertEquals(Solicitud.ESTADO_APROBADA, vista.estado());
        assertEquals(folio, vista.documento());
    }

    @Test
    void resguardoAprobadoYRechazoConMotivo() throws Exception {
        Solicitud resguardo = pendiente(Solicitud.TIPO_RESGUARDO, "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora");
        Solicitud otra = pendiente(Solicitud.TIPO_RESGUARDO, "b-2", "Proyector", "ECO/01", OTRA, null, "Eva Sol");

        entrarComo(Rol.ADMIN, null);
        String folio = servicio.aprobar(resguardo.id());
        assertEquals(1, contar("SELECT COUNT(*) FROM resguardos WHERE numero = '" + folio + "'"));
        assertThrows(IllegalArgumentException.class, () -> servicio.rechazar(otra.id(), " "));
        servicio.rechazar(otra.id(), "Falta el oficio");

        entrarComo(Rol.DIRECCION, OTRA);
        Solicitud vista = servicio.deMisAreas().get(0);
        assertEquals(Solicitud.ESTADO_RECHAZADA, vista.estado());
        assertEquals("Falta el oficio", vista.respuesta());
        assertEquals(1, servicio.deMisAreas().size(), "cada área ve solo lo suyo");
    }

    // ── Solicitudes de baja (5-nov-2026) ─────────────────────────────────────

    @Test
    void bajaPedidaPorElArea_llegaAPatrimonio_yAlDarDeBajaSeCierra() throws Exception {
        entrarComo(Rol.DIRECCION, AREA);
        var bien = new com.sibim.service.ProductoService().findById("b-1").orElseThrow();
        var envio = servicio.solicitarBaja(java.util.List.of(bien), "Obsoleto", "  Ya no enciende ");
        assertEquals(1, envio.enviadas().size());
        Solicitud s = envio.enviadas().get(0);
        assertEquals(Solicitud.TIPO_BAJA, s.tipo());
        assertEquals("Obsoleto: Ya no enciende", s.motivo());
        assertEquals("Prueba " + Rol.DIRECCION, s.solicitante());
        var otraVez = servicio.solicitarBaja(java.util.List.of(bien), "Obsoleto", null);
        assertTrue(otraVez.enviadas().isEmpty(), "no se manda dos veces");
        assertEquals(1, otraVez.yaEnEspera().size());

        entrarComo(Rol.ADMIN, null);
        assertEquals(1, servicio.countPendientes(Solicitud.TIPO_BAJA), "a Patrimonio le llega el aviso");
        assertEquals(0, servicio.countPendientes(Solicitud.TIPO_PRESTAMO));
        assertEquals(1, servicio.pendientes().size());
        assertThrows(IllegalStateException.class, () -> servicio.aprobar(s.id()), "una baja se da con «Dar de baja»");
        new com.sibim.service.ProductoService().darDeBaja("b-1", "Obsoleto: Ya no enciende · Solicitud de baja: OF-12",
            null, null, "AB-3", null);
        assertEquals(0, servicio.countPendientes(Solicitud.TIPO_BAJA), "dar de baja cierra la solicitud");

        entrarComo(Rol.DIRECCION, AREA);
        Solicitud vista = servicio.deMisAreas().get(0);
        assertEquals(Solicitud.ESTADO_APROBADA, vista.estado());
        assertEquals("Acta de baja AB-3", vista.documento());
        assertEquals("OF-12", vista.formatoFolio(), "la baja pide el folio del formato: queda como recibido");
        assertNotNull(vista.formatoRecibidoEn());
        assertThrows(IllegalArgumentException.class,
            () -> servicio.solicitarBaja(java.util.List.of(bien), "Obsoleto", null), "ya está dado de baja");
    }

    /** The área hands in the signed formato at Recursos Materiales y Patrimonio; Patrimonio notes its folio. */
    @Test
    void elFormatoFirmado_seRecibeConSuFolio_ySoloPatrimonio() throws Exception {
        entrarComo(Rol.DIRECCION, AREA);
        var bien = new com.sibim.service.ProductoService().findById("b-1").orElseThrow();
        Solicitud s = servicio.solicitarBaja(java.util.List.of(bien), "Obsoleto", null).enviadas().get(0);
        assertTrue(s.faltaFormato(), "recién enviada, falta el formato");
        assertThrows(SecurityException.class, () -> servicio.recibirFormato(s.id(), "SB-1"), "el área no lo marca");

        entrarComo(Rol.ADMIN, null);
        assertThrows(IllegalArgumentException.class, () -> servicio.recibirFormato(s.id(), "  "));
        servicio.recibirFormato(s.id(), " SB-021/2026 ");
        Solicitud recibida = servicio.pendientes().get(0);
        assertFalse(recibida.faltaFormato());
        assertEquals("SB-021/2026", recibida.formatoFolio());
        assertEquals("Prueba " + Rol.ADMIN, recibida.formatoRecibidoPor());

        Solicitud prestamo = pendiente(Solicitud.TIPO_PRESTAMO, "b-2", "Proyector", "ECO/01", OTRA, AREA, "Eva Sol");
        entrarComo(Rol.ADMIN, null);
        assertThrows(IllegalArgumentException.class, () -> servicio.recibirFormato(prestamo.id(), "X-1"));
        servicio.rechazar(s.id(), "Se puede reparar");
        assertThrows(IllegalStateException.class, () -> servicio.recibirFormato(s.id(), "SB-2"), "ya atendida");
    }

    @Test
    void bajaQueNoProcede_elAreaVeElMotivo() throws Exception {
        entrarComo(Rol.SECRETARIO, AREA);
        var bien = new com.sibim.service.ProductoService().findById("b-1").orElseThrow();
        Solicitud s = servicio.solicitarBaja(java.util.List.of(bien), "Otro", "Lo mordió el perro").enviadas().get(0);
        assertEquals("Lo mordió el perro", s.motivo(), "con «Otro» el motivo es lo que escribieron");

        entrarComo(Rol.ADMIN, null);
        servicio.rechazar(s.id(), "Se puede reparar en Taller Municipal");
        assertEquals(0, servicio.countPendientes(Solicitud.TIPO_BAJA));

        entrarComo(Rol.SECRETARIO, AREA);
        Solicitud vista = servicio.deMisAreas().get(0);
        assertEquals(Solicitud.ESTADO_RECHAZADA, vista.estado());
        assertEquals("Se puede reparar en Taller Municipal", vista.respuesta());
        assertEquals(1, servicio.solicitarBaja(java.util.List.of(bien), "Obsoleto", null).enviadas().size(),
            "después de un «No procede» se puede volver a pedir");
    }

    @Test
    void bajaSoloDeSusBienes_conMotivo_yNoPatrimonio() throws Exception {
        entrarComo(Rol.ADMIN, null);
        var productos = new com.sibim.service.ProductoService();
        var suyo = productos.findById("b-1").orElseThrow();
        var ajeno = productos.findById("b-2").orElseThrow();
        assertThrows(IllegalStateException.class,
            () -> servicio.solicitarBaja(java.util.List.of(suyo), "Obsoleto", null), "Patrimonio da de baja directo");

        entrarComo(Rol.DIRECCION, AREA);
        assertThrows(SecurityException.class,
            () -> servicio.solicitarBaja(java.util.List.of(suyo, ajeno), "Obsoleto", null));
        assertThrows(IllegalArgumentException.class, () -> servicio.solicitarBaja(java.util.List.of(suyo), " ", null));
        assertThrows(IllegalArgumentException.class, () -> servicio.solicitarBaja(java.util.List.of(suyo), "Otro", " "));
        assertEquals(0, contar("SELECT COUNT(*) FROM solicitudes"), "si uno no se puede, no se manda ninguno");
    }

    @Test
    void unaSolaBajaEnEsperaPorBien_aunqueLleguenJuntas() throws Exception {
        pendiente(Solicitud.TIPO_BAJA, "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora");
        SQLException e = assertThrows(SQLException.class,
            () -> pendiente(Solicitud.TIPO_BAJA, "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora"));
        assertEquals("23505", e.getSQLState());
        pendiente(Solicitud.TIPO_RESGUARDO, "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora");
    }

    // ── Altas de las secretarías (8-dic-2026) ────────────────────────────────

    private static com.sibim.model.Producto nuevo(String area) {
        var p = new com.sibim.model.Producto();
        p.setNombre("Silla secretarial");
        p.setCategoriaId("cat-s");
        p.setArea(area);
        p.setUnidad(com.sibim.model.enums.UnidadMedida.PIEZA);
        p.setStockActual(1);
        p.setStockMaximo(1);
        p.setPrecioCompra(new java.math.BigDecimal("2320.00"));
        p.setNumeroFactura("A 667");
        p.setEtiquetado(true);
        return p;
    }

    /** «Que los secretarios puedan subir bienes, los directores no»: the bien goes in with its
     *  número, in the secretaría's áreas only, and Patrimonio gets the notice to look it over. */
    @Test
    void unaSecretariaDaDeAlta_enSusAreas_yPatrimonioLoRevisa() throws Exception {
        var productos = new com.sibim.service.ProductoService();
        entrarComo(Rol.SECRETARIO, "Tesorería Municipal");
        var silla = productos.save(nuevo(AREA));
        assertTrue(silla.getCodigo().startsWith("DCAT/"), silla.getCodigo());
        assertFalse(productos.findById(silla.getId()).orElseThrow().isEtiquetado(), "la etiqueta la marca Patrimonio");
        assertThrows(com.sibim.service.ProductoService.ValidationException.class,
            () -> productos.save(nuevo("Dirección de Desarrollo Urbano")), "solo en su secretaría y sus direcciones");
        Solicitud aviso = servicio.deMisAreas().stream().filter(Solicitud::esAlta).findFirst().orElseThrow();
        assertEquals(silla.getId(), aviso.productoId());
        assertEquals(silla.getCodigo(), aviso.productoCodigo());
        assertTrue(aviso.motivo().startsWith("Costo $") && aviso.motivo().endsWith(" · Factura A 667"), aviso.motivo());
        assertEquals("Prueba " + Rol.SECRETARIO, aviso.solicitante());
        assertThrows(SecurityException.class, () -> servicio.revisarAlta(aviso.id()), "lo revisa Patrimonio");

        DatabaseConfig.setOfflineMode(true);
        try {
            var e = assertThrows(com.sibim.service.ProductoService.ValidationException.class, () -> productos.save(nuevo(AREA)));
            assertTrue(e.getMessage().contains("pide conexión"), e.getMessage());
        } finally {
            DatabaseConfig.setOfflineMode(false);
        }

        entrarComo(Rol.DIRECCION, AREA);
        assertThrows(com.sibim.service.ProductoService.ValidationException.class, () -> productos.save(nuevo(AREA)),
            "una dirección no da de alta");

        entrarComo(Rol.ADMIN, null);
        assertEquals(1, servicio.countPendientes(Solicitud.TIPO_ALTA));
        assertEquals(0, servicio.countPendientes(), "no es un préstamo ni un resguardo");
        assertThrows(IllegalStateException.class, () -> servicio.aprobar(aviso.id()), "ya está dado de alta");
        servicio.revisarAlta(aviso.id());
        assertEquals(0, servicio.countPendientes(Solicitud.TIPO_ALTA));
        assertThrows(IllegalStateException.class, () -> servicio.revisarAlta(aviso.id()), "ya revisado");
        productos.save(nuevo(AREA));
        assertEquals(0, servicio.countPendientes(Solicitud.TIPO_ALTA), "lo que da de alta Patrimonio no se avisa");
        assertEquals(4, contar("SELECT COUNT(*) FROM products"), "los 2 de antes, el de la secretaría y el de Patrimonio");
    }

    @Test
    void todosRevisados_deUnaVez() throws Exception {
        var productos = new com.sibim.service.ProductoService();
        entrarComo(Rol.SECRETARIO, "Tesorería Municipal");
        for (int i = 0; i < 3; i++) productos.save(nuevo(i == 0 ? "Tesorería Municipal" : AREA));
        entrarComo(Rol.ADMIN, null);
        var avisos = servicio.pendientes().stream().filter(Solicitud::esAlta).toList();
        assertEquals(3, avisos.size());
        servicio.revisarAlta(avisos.get(0).id());
        assertEquals(2, servicio.revisarAltas(avisos), "el que ya estaba revisado no cuenta");
        assertEquals(0, servicio.countPendientes(Solicitud.TIPO_ALTA));
    }

    // ── Marca, modelo, serie y color que escriben las áreas (V46, 17-dic-2026) ──────

    /** 1,595 bienes without serie on 17-dic-2026, and the áreas have them in front of them: the área
     *  writes it, the bien doesn't change until Patrimonio puts it, with one click. */
    @Test
    void elAreaEscribeLaSerie_yPatrimonioLaPoneDeUnClic() throws Exception {
        var productos = new com.sibim.repository.ProductoRepository();
        entrarComo(Rol.DIRECCION, AREA);
        var bien = productos.findById("b-1").orElseThrow();
        var enviados = servicio.proponerDatos(bien, java.util.Map.of(
            com.sibim.service.PropuestaDatos.Campo.SERIE, " 8cc  1234 ",
            com.sibim.service.PropuestaDatos.Campo.MARCA, "SIN MARCA"));
        assertEquals(java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.SERIE, "8CC 1234"), enviados,
            "en mayúsculas, un espacio, y «SIN MARCA» no es un dato");
        assertNull(productos.findById("b-1").orElseThrow().getNumeroSerie(), "el bien no cambia todavía");
        servicio.proponerDatos(bien, java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.MARCA, "hp",
            com.sibim.service.PropuestaDatos.Campo.SERIE, "8CC1235"));
        assertEquals(java.util.Map.of(), servicio.proponerDatos(bien, java.util.Map.of()), "nada escrito, nada enviado");
        assertEquals(2, servicio.datosDelBien("b-1").size());

        entrarComo(Rol.DIRECCION, OTRA);
        assertThrows(SecurityException.class, () -> servicio.proponerDatos(bien,
            java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.COLOR, "NEGRO")), "solo de los bienes de su área");
        assertEquals(0, servicio.bienesConDatosPorPoner(), "un área no ve el número de Patrimonio");

        entrarComo(Rol.ADMIN, null);
        assertThrows(IllegalStateException.class, () -> servicio.proponerDatos(bien,
            java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.COLOR, "NEGRO")), "Patrimonio los cambia en el formulario");
        assertEquals(1, servicio.bienesConDatosPorPoner(), "un bien, aunque lo enviaron dos veces");
        var lista = servicio.datosPorPoner();
        assertEquals(1, lista.size());
        assertEquals(java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.MARCA, "HP",
            com.sibim.service.PropuestaDatos.Campo.SERIE, "8CC1235"), lista.get(0).datos(), "lo último de cada dato");
        var puesto = servicio.ponerDatos(lista.get(0).propuestas());
        assertEquals("8CC1235", puesto.getNumeroSerie());
        assertEquals("HP", puesto.getMarca());
        assertEquals("8CC1235", productos.findById("b-1").orElseThrow().getNumeroSerie());
        assertEquals(0, servicio.bienesConDatosPorPoner());
        assertThrows(IllegalStateException.class, () -> servicio.ponerDatos(lista.get(0).propuestas()), "ya atendida");
        assertEquals(2, contar("SELECT COUNT(*) FROM solicitudes WHERE tipo = 'datos' AND estado = 'APROBADA' "
            + "AND documento = '" + SolicitudService.DATOS_PUESTOS + "'"));
        assertEquals(1, contar("SELECT COUNT(*) FROM audit_log WHERE detalle LIKE 'Datos de " + AREA + " puestos%8CC1235%'"));
    }

    @Test
    void patrimonioNoLosPone_yElAreaLeePorQue() throws Exception {
        var productos = new com.sibim.repository.ProductoRepository();
        entrarComo(Rol.SECRETARIO, AREA);
        servicio.proponerDatos(productos.findById("b-1").orElseThrow(),
            java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.COLOR, "Negro"));
        entrarComo(Rol.ADMIN, null);
        var d = servicio.datosPorPoner().get(0);
        assertThrows(IllegalArgumentException.class, () -> servicio.rechazarDatos(d.propuestas(), " "), "con su motivo");
        servicio.rechazarDatos(d.propuestas(), "Es gris: lo vimos en la visita");
        assertEquals(0, servicio.bienesConDatosPorPoner());
        entrarComo(Rol.SECRETARIO, AREA);
        var ultima = servicio.datosDelBien("b-1").get(0);
        assertEquals(Solicitud.ESTADO_RECHAZADA, ultima.estado());
        assertEquals("Es gris: lo vimos en la visita", ultima.respuesta());
        assertNull(productos.findById("b-1").orElseThrow().getColor());
        assertEquals(1, servicio.datosNoPuestos(7), "su campana se lo dice");
        entrarComo(Rol.SECRETARIO, OTRA);
        assertEquals(0, servicio.datosNoPuestos(7), "a otra área no");
        entrarComo(Rol.ADMIN, null);
        assertEquals(0, servicio.datosNoPuestos(7), "a Patrimonio no");
    }

    /** V46 lets in 'datos' and nothing else new. */
    @Test
    void elTipoDatosEntra_yUnoInventadoNo() throws Exception {
        pendiente(Solicitud.TIPO_DATOS, "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora");
        pendiente(Solicitud.TIPO_DATOS, "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora");
        SQLException e = assertThrows(SQLException.class, () -> pendiente("inventado", "b-1", "Laptop", "CAT/01", AREA, null, "Luis Mora"));
        assertEquals("23514", e.getSQLState());
    }

    /** A request as the áreas used to leave it, written straight to the table. */
    private Solicitud pendiente(String tipo, String productoId, String nombre, String codigo, String area,
                                String areaDestino, String responsable) throws SQLException {
        entrarComo(Rol.DIRECCION, area);
        return new com.sibim.repository.SolicitudRepository().save(new Solicitud(null, tipo, productoId, nombre, codigo,
            area, "Prueba " + Rol.DIRECCION, areaDestino, responsable, null, "Evento",
            Solicitud.TIPO_PRESTAMO.equals(tipo) ? LocalDate.now().plusDays(10) : null,
            Solicitud.ESTADO_PENDIENTE, null, null, null, null, null));
    }

    private int contar(String sql) throws SQLException {
        try (Connection c = DatabaseConfig.getConnection();
             ResultSet rs = c.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void entrarComo(Rol rol, String area) {
        Usuario u = new Usuario();
        u.setId("test-admin");
        u.setNombre("Prueba " + rol);
        u.setRol(rol);
        u.setArea(area);
        SessionManager.setCurrentUser(u);
    }
}
