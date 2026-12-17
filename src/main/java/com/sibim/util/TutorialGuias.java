package com.sibim.util;

import com.sibim.controller.MainController;
import com.sibim.model.Usuario;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;

import java.util.ArrayList;
import java.util.List;

/** What the tutorial teaches, one guide per thing somebody comes to do: it takes them to
 *  the screen, marks the exact button and can open the real window. An área only gets
 *  the guides of what its account can do. Write here what the screens say, word by word:
 *  a guide that names a button that isn't there is worse than no guide. */
final class TutorialGuias {

    private TutorialGuias() {}

    private static final String GUINDA = "#9F2241", GUINDA_D = "#521628",
                                VERDE = "#235B4E", VERDE_D = "#1B4A3F",
                                DORADO = "#9C7A3C", DORADO_D = "#6E5118",
                                GRIS = "#64748B", GRIS_D = "#334155";

    /** A step of a guide.
     *  @param navigateId the screen it takes you to, or null to stay where you are
     *  @param foco       what to mark: a CSS selector on that screen, or "nav:<vista>" for a
     *                    button of the side menu; null marks the screen's own menu button
     *  @param accion     what "Probarlo ahora" does, or null when there is nothing to open
     *  @param grupo      in Novedades, which version it came in ("Nuevo en esta versión"), or null */
    record Paso(String icon, String color, String gradEnd, String title, String shortcut,
                String navigateId, String foco, String accionTexto, Runnable accion, String[] bullets,
                String grupo) {
        Paso(String icon, String color, String gradEnd, String title, String shortcut,
             String navigateId, String foco, String accionTexto, Runnable accion, String[] bullets) {
            this(icon, color, gradEnd, title, shortcut, navigateId, foco, accionTexto, accion, bullets, null);
        }
    }

    /** @param id what remembers that it was seen */
    record Guia(String id, String titulo, String descripcion, String icon, List<Paso> pasos) {}

    private static Paso paso(String icon, String color, String gradEnd, String title, String navigateId, String foco, String... bullets) {
        return new Paso(icon, color, gradEnd, title, null, navigateId, foco, null, null, bullets, null);
    }

    private static Paso probar(Paso p, String texto, Runnable accion) {
        return new Paso(p.icon(), p.color(), p.gradEnd(), p.title(), p.shortcut(), p.navigateId(), p.foco(), texto, accion, p.bullets(), p.grupo());
    }

    /** Steps {@code desde} (inclusive) to {@code hasta} (exclusive) of {@code p}, marked as come in {@code grupo}. */
    private static void enGrupo(List<Paso> p, int desde, int hasta, String grupo) {
        for (int i = desde; i < Math.min(hasta, p.size()); i++) {
            Paso x = p.get(i);
            p.set(i, new Paso(x.icon(), x.color(), x.gradEnd(), x.title(), x.shortcut(), x.navigateId(), x.foco(),
                x.accionTexto(), x.accion(), x.bullets(), grupo));
        }
    }

    static final String NUEVO = "Nuevo en esta versión", ANTERIOR = "De la versión anterior";

    /** The version whose changes {@link #novedades()} tells. Novedades open by
     *  themselves once per user for this version, not for every version: a
     *  version that only fixes things (1.0.23) would open the same steps
     *  again, now labelled as new. Move it when {@link #novedades()} gets new
     *  steps. */
    public static final String VERSION_NOVEDADES = "1.0.70";

    /** Goes to the screen and opens one of its windows (read by its controller on loading). */
    private static Runnable abrir(String vista, String accion) {
        return () -> {
            NavigationContext.setPendingAbrir(accion);
            MainController mc = MainController.getInstance();
            if (mc != null) mc.navigateToView(vista);
        };
    }

    /** Movimientos with «Por recibir» open. */
    private static Runnable porRecibir() {
        return () -> {
            NavigationContext.setPendingAccionMovimientos("por-recibir");
            MainController mc = MainController.getInstance();
            if (mc != null) mc.navigateToView("movimientos");
        };
    }

    private static Runnable ir(String vista) {
        return () -> {
            MainController mc = MainController.getInstance();
            if (mc != null) mc.navigateToView(vista);
        };
    }

    // ── Las guías ─────────────────────────────────────────────────────────────

    /** The guides this account can follow, in the order they are usually needed. */
    static List<Guia> disponibles() {
        List<Guia> g = new ArrayList<>();
        g.add(conoceElSistema());
        if (SessionManager.isAdmin()) {
            g.add(registrarResguardo());
            g.add(resguardoDePersona());
            g.add(conteoFisico());
            g.add(variosSeguidos());
            g.add(facturaEnPdf());
            g.add(formulariosPdf());
            g.add(completarDatos());
            g.add(personasYSeries());
            g.add(etiquetas());
            g.add(resguardosEnLote());
            g.add(cambiarDePersona());
            g.add(transferir());
            g.add(darDeBaja());
            g.add(prepararFormatos());
            g.add(areasYAvance());
            g.add(resguardosAlDia());
            g.add(encontrarYCorregir());
            g.add(formatosYReportes());
            g.add(transferenciasYBajas());
            g.add(masComodo());
            g.add(fotosFacturasYDatos());
            g.add(pantallasMasClaras());
            g.add(prestamosEncargadosYActas());
            g.add(bienesYListasConDibujos());
        } else {
            g.add(misBienes());
            // 8-dic-2026: a secretaría registers its new bienes; a dirección doesn't.
            if (com.sibim.session.Permisos.daDeAltaBienes()) g.add(darDeAltaUnBien());
            g.add(resguardoDePersona());
            // 15-dic-2026: an área prints the labels of its own bienes.
            g.add(etiquetas());
            // 10-dic-2026: an área fills the forms Patrimonio uploaded, with its own bienes.
            g.add(formulariosPdf());
            g.add(pedirBaja());
            g.add(recibirBienes());
            g.add(pantallasDeLasAreas());
        }
        return g;
    }

    /** What changed in this version, for whoever already knew the system. */
    static Guia novedades() {
        List<Paso> p = new ArrayList<>();
        if (SessionManager.isAdmin()) {
            p.add(paso("mdi2s-star-outline", GUINDA, GUINDA_D, "Lo nuevo en esta versión", null, null,
                "Primero lo de esta versión, con su marca; después, lo de la anterior",
                "Cada paso te lleva a la pantalla y marca el botón; con «Probarlo ahora» la abres ya",
                "Cada paso de las guías (F2) trae una animación que lo enseña; el botón de su esquina la pausa o la repite",
                "Nada se guarda hasta que tú lo confirmas dentro de cada ventana",
                "Lo de versiones anteriores está en las guías (F2), por tema"));
            // 17-dic-2026: 1.0.70, the datos the áreas write, the titular who hands over his bienes and who uses
            // the administrator's account.
            p.add(probar(datosDeLasAreas(), "Ver los datos de las áreas", abrir("productos", "datosareas")));
            p.add(probar(titularQueEntrega(), "Abrir «Datos de los formatos»", abrir("configuracion", "titulares")));
            p.add(quienUsaLaCuenta());
            // 16-dic-2026 (tarde): 1.0.69 (never published), the 40 claves of one bien, and the costo corrected for
            // its whole factura.
            p.add(probar(clavesDeVariasPiezas(), "Abrir Bienes", ir("productos")));
            p.add(probar(costoATodaLaFactura(), "Abrir Bienes", ir("productos")));
            int deEstaVersion = p.size();
            // 16-dic-2026 (tarde): 1.0.68, the labels always with their número, modelo and serie.
            p.add(probar(etiquetasSiempreAlDia(true), "Abrir Etiquetas por área", abrir("productos", "etiquetas")));
            // 16-dic-2026 (tarde): 1.0.67, the baja from the área's aviso and the claves still to put, to Excel.
            p.add(probar(avisosConLaBaja(), "Abrir los avisos", abrir("productos", "observados")));
            // 16-dic-2026: 1.0.66, the claves SIACOR from its Excel, and a transfer that fails leaves the bien where it was.
            p.add(probar(clavesDesdeElExcel(), "Abrir «Claves SIACOR desde su Excel»", abrir("productos", "siacorexcel")));
            p.add(siUnaTransferenciaFalla());
            // 15-dic-2026 (tarde): 1.0.64, «se desperdicia mucho espacio» and «que las personas puedan imprimir sus
            // resguardos»; 1.0.65, «las etiquetas a los directores y secretarios». Patrimonio's PCs have 1.0.61: new too.
            p.add(probar(masEtiquetasPorHoja(), "Abrir Etiquetas por área", abrir("productos", "etiquetas")));
            p.add(lasAreasImprimenSuResguardo(true));
            // 15-dic-2026: 1.0.63.
            p.add(versionNuevaALaVista(true));
            p.add(probar(unaClaveUnBien(), "Abrir Bienes", ir("productos")));
            p.add(probar(versionDeCadaArea(), "Abrir el Organigrama", abrir("organigrama", "avance")));
            // 14-dic-2026: 1.0.62.
            p.add(probar(buscarMasFacil(true), "Abrir Bienes", ir("productos")));
            // The rest of 1.0.62 (with or without clave SIACOR, «Avisarles», the facturas of a folder) went to
            // «Pantallas más claras» (F2) with 1.0.70: at most 16 steps.
            // 1.0.60 (the áreas answer when they update a bien; Inicio and Alertas say more) went to «Pantallas
            // más claras» (F2) with 1.0.69: at most 16 steps.
            // 11-dic-2026: 1.0.53 to 1.0.57 (none of them had Novedades of their own). The connection of each PC
            // and «Equipos y errores» went to «Pantallas más claras» (F2) with 1.0.66: at most 16 steps.
            // «Separar un área: sin entrega física» (1.0.56) went to «Pantallas más claras» with 1.0.67, and
            // «La ficha del bien, por secciones» (1.0.55) with 1.0.68: at most 16 steps.
            // 1.0.50 and 1.0.51 (the forms, the factura in PDF, erasing a bien registered by mistake and the
            // clave SIACOR) went to the guides, F2: at most 16 steps.
            // What is new (1.0.70, and 1.0.69 that was never published) and what came from 1.0.62 to 1.0.68; the
            // rest is in the guides (F2).
            enGrupo(p, 1, deEstaVersion, NUEVO);
            enGrupo(p, deEstaVersion, p.size(), ANTERIOR);
        } else {
            p.add(paso("mdi2s-star-outline", GUINDA, GUINDA_D, "Lo nuevo en esta versión", null, null,
                "Primero lo de esta versión, con su marca; después, lo de la anterior",
                "Lo de antes está en las guías (F2): «Las pantallas, más claras» y «Mantener al día los bienes de mi área»",
                "Cada paso de las guías trae una animación que lo enseña; el botón de su esquina la pausa o la repite",
                "Cada paso te lleva a la pantalla y marca dónde está"));
            // 17-dic-2026: 1.0.70, the marca, modelo, serie and color, for Patrimonio to put.
            p.add(probar(escribeLaMarcaYLaSerie(), "Abrir Bienes", ir("productos")));
            int deEstaVersionArea = p.size();
            // 16-dic-2026 (tarde): 1.0.68 and 1.0.67.
            p.add(probar(etiquetasSiempreAlDia(false), "Imprimir etiquetas", abrir("productos", "etiquetas")));
            p.add(probar(noEsDeMiAreaDeUnClic(), "Abrir Bienes", ir("productos")));
            // 15-dic-2026 (tarde): 1.0.64 and 1.0.65 (1.0.64 was never published).
            p.add(probar(lasAreasImprimenSuResguardo(false), "Abrir Inicio", ir("dashboard")));
            p.add(probar(imprimeTusEtiquetas(), "Imprimir etiquetas", abrir("productos", "etiquetas")));
            // 15-dic-2026: 1.0.63.
            p.add(versionNuevaALaVista(false));
            p.add(tuNombreYaEscrito());
            // 14-dic-2026: 1.0.62.
            p.add(probar(buscarMasFacil(false), "Abrir Bienes", ir("productos")));
            // 12-dic-2026: 1.0.60.
            p.add(probar(contestarAlActualizar(false), "Abrir Bienes", ir("productos")));
            p.add(probar(inicioYAlertas(false), "Abrir Alertas", ir("alertas")));
            // 11-dic-2026: 1.0.55 to 1.0.57 (the maintenance of its bienes) went to «Las pantallas, más claras»
            // with 1.0.70: at most 12 steps.
            // «La ficha del bien, por secciones» (1.0.55) went to «Las pantallas, más claras» with 1.0.68.
            // 1.0.50 and 1.0.51 (the forms, the factura in PDF and the clave SIACOR) went to «Las pantallas,
            // más claras», F2: at most 12 steps.
            // 8-dic-2026: 1.0.48, a secretaría registers its new bienes.
            if (com.sibim.session.Permisos.daDeAltaBienes())
                p.add(probar(paso("mdi2p-plus-box-outline", GUINDA, GUINDA_D, "Das de alta los bienes de tu secretaría", "productos", "#btnNuevoBien",
                    "En Bienes, «Nuevo Bien» (Ctrl+N): el bien que llegó, en tu secretaría o en una de sus direcciones",
                    "Escribes lo de su factura; el número lo pone SIBIM y a Patrimonio le llega el aviso para revisarlo",
                    "Los pasos, en la guía «Dar de alta un bien nuevo» (F2)"),
                    "Abrir Bienes", ir("productos")));
            enGrupo(p, 1, deEstaVersionArea, NUEVO);
            enGrupo(p, deEstaVersionArea, p.size(), ANTERIOR);
        }
        return new Guia("novedades", "Novedades de esta versión", "Lo que cambió, con un clic para probar cada cosa", "mdi2s-star-outline", p);
    }

    /** What changed in the áreas' screens from 1.0.41 to 1.0.43; in their Novedades until 1.0.59. With them a
     *  secretaría had 23 steps to go through, two of them of Movimientos and Resguardos, which are
     *  Patrimonio's screens: «Abrir Movimientos» did nothing (12-dic-2026). */
    private static Guia pantallasDeLasAreas() {
        List<Paso> p = new ArrayList<>();
        // In their Novedades until 1.0.69.
        p.add(probar(mantenimientoDeTusBienes(), "Abrir Bienes", ir("productos")));
        // In their Novedades until 1.0.67.
        p.add(probar(fichaPorSecciones(false), "Abrir Bienes", ir("productos")));
        // 9-dic-2026 and 10-dic-2026: 1.0.50 and 1.0.51; in their Novedades until 1.0.63 and 1.0.64.
        p.add(probar(formulariosPdfNuevos(false), "Abrir los formularios", abrir("reportes", "formularios")));
        p.add(probar(facturaEnPdfNueva(false), "Abrir Bienes", ir("productos")));
        p.add(probar(claveSiacor(false), "Abrir Bienes", ir("productos")));
        // In their Novedades until 1.0.61.
        p.add(pdfSinFotos());
        p.add(probar(logoEnLosPdf(false), "Abrir Reportes", ir("reportes")));
        p.add(cuandoVuelveElInternet());
        // 7-dic-2026: 1.0.43.
        p.add(probar(ventanaDelPdf(
            "«Imprimir» abre la ventana de impresión de Windows (impresora, copias, qué hojas) y lo manda directo",
            "«Guardar como…» propone un nombre claro, como «Resguardo 07-12-2026.pdf», y dice ahí mismo dónde quedó"),
            "Abrir Reportes", ir("reportes")));
        p.add(probar(graficasDeUnVistazo(false), "Abrir Reportes", ir("reportes")));
        // 4-dic-2026 (tarde): 1.0.42.
        p.add(paso("mdi2p-palette-outline", GUINDA, GUINDA_D, "Sin rayas de color a los lados", "dashboard", null,
            "Los encabezados, los filtros y las cajas ya no llevan la raya guinda a la izquierda: un borde gris fino alrededor",
            "La fila que eliges en una tabla se marca solo con su fondo rosa, y los avisos que salen solos llevan un borde fino de su color",
            "Solo el menú de la izquierda conserva su raya: marca la pantalla en la que estás"));
        p.add(probar(paso("mdi2b-barcode", GUINDA, GUINDA_D, "La serie en el Inventario por Área", "reportes", null,
            "Reportes › «Inventario por área»: una columna «Serie» después del número de cada bien; «—» cuando no la tiene",
            "Con ella encuentras cada bien al revisarlo, aunque haya varios iguales"),
            "Abrir Reportes", ir("reportes")));
        p.add(paso("mdi2d-download-box-outline", VERDE, VERDE_D, "El instalador, en español", null, null,
            "Cuando tu computadora se actualiza, el instalador dice «Actualizar SIBIM» y que lo capturado no se pierde",
            "Si SIBIM ya está en esa carpeta lo dice como lo normal, con «Siguiente» para seguir",
            "Al terminar dice qué versión quedó y trae marcado «Abrir SIBIM ahora»"));
        p.add(guiaParaImprimir("Imprímela y tenla a la mano junto a la computadora"));
        p.add(probar(paso("mdi2p-package-variant-closed", GUINDA, GUINDA_D, "Bienes, con su foto y lo que le falta", "productos", "#pestanas",
            "Arriba de la tabla, pestañas con su número: Todos, Sin resguardo, Sin foto y En mal estado",
            "Cada renglón trae la foto del bien (un clic la abre en grande), el nombre y abajo su número, marca, modelo y serie",
            "«Quién lo tiene»: sus iniciales, el nombre y abajo su área; en ámbar, «sin resguardo» cuando nadie ha firmado por él",
            "«Estado» dice Bueno, Regular o Malo con su color; las fechas de registro y «Sin etiquetar» van en «Más filtros»"),
            "Abrir Bienes", ir("productos")));
        p.add(paso("mdi2v-view-dashboard-outline", GUINDA, GUINDA_D, "De abrir a trabajar, todo seguido", "dashboard", null,
            "Al abrir, el logo se dibuja y palomea Conexión, Datos y Listo; al entrar te saluda y se vuelve la banda de Inicio",
            "Mientras carga una pantalla sale la forma de lo que viene, en rosa",
            "Bienes empieza por lo último que se tocó y bajo cada nombre dice su marca, modelo y serie"));
        p.add(paso("mdi2c-camera-plus-outline", VERDE, VERDE_D, "La foto nueva, la principal", null, null,
            "Al poner una foto a un bien, la nueva queda primero: es la que se ve en la lista y en su ficha; la que tenía sigue ahí hasta que la quites",
            "La ventana para elegirla abre en la carpeta de la última foto"));
        p.add(paso("mdi2e-eye-outline", GUINDA, GUINDA_D, "Más fácil de leer", "productos", "#table",
            "Las categorías se leen cortas en la tabla de Bienes («Cómputo», «Muebles», «Cámaras»); el nombre completo, al pasar el mouse",
            "Con «Texto: Grande» o «Extra», las columnas de las tablas crecen con la letra: las fechas y las etiquetas ya no se cortan",
            "En «Actualizar datos», un clic en una foto la abre en grande con la serie y el resguardante del bien abajo, para ver que sea la suya",
            "La × para quitar una foto ya se ve; la principal dice «Principal» y las demás traen «Hacer principal»",
            "En «Revisar mis bienes» el nombre de cada bien tiene más espacio para reconocerlo",
            "En «Actualizar datos» de un vehículo, la descripción va sin sus placas ni sus papeles: esos los lleva Patrimonio en su campo",
            "El menú de la izquierda siempre enseña la pantalla en la que estás",
            "Abajo del menú el nombre de la cuenta se lee completo, y con «Texto: Grande» el botón «‹» para plegar el menú ya no queda cortado",
            "El botón «Deshacer» de los avisos ya se ve, las tarjetas de Inicio miden lo mismo y las listas de los filtros dicen completo cada nombre",
            "En Reportes, con Tab llegas a cada área de «Bienes por área» y Enter abre esos bienes"));
        return new Guia("pantallas-area", "Las pantallas, más claras", "Bienes, Reportes, los PDF y el instalador", "mdi2e-eye-check-outline", p);
    }

    // ── 1.0.60 (12-dic-2026) ─────────────────────────────────────────────────

    /** A dirección saved its bienes one by one without changes to say «sí es mío», and it didn't count. */
    private static Paso contestarAlActualizar(boolean patrimonio) {
        return patrimonio
            ? paso("mdi2c-clipboard-check-outline", GUINDA, GUINDA_D, "Las áreas contestan al actualizar un bien", "organigrama", null,
                "En «Actualizar datos», las áreas ven «¿Este bien es de tu área?»: al guardar queda revisado y sube su avance",
                "Si contestan que no, escriben por qué y te llega el aviso a Inicio › «Por hacer», donde lo pasas a otra área o se lo regresas",
                "En sus listas de «Revisar» y «Por recibir» cada bien trae su foto, para reconocerlo",
                "En Inicio, una garantía que venció hace más de 30 días ya no se anuncia; sigue en Alertas")
            : paso("mdi2c-clipboard-check-outline", VERDE, VERDE_D, "Al actualizar un bien, ya queda revisado", "productos", "#pestanas",
                "En «Actualizar datos», arriba: «¿Este bien es de tu área?». Si está bien, solo «Guardar» y cuenta en el avance de tu área",
                "Si no es tuyo o no lo tienes, escoge «No es de mi área» y escribe por qué: Patrimonio recibe el aviso",
                "En Bienes, «Revisar mis bienes» dice cuántos te faltan y los abre en una lista, para contestar varios juntos",
                "Cada bien de esa lista trae su foto; un clic la abre en grande");
    }

    /** An área's Inicio had the movimientos of Patrimonio, all in zero; its Alertas said «Pendientes 0» over 34 bienes. */
    private static Paso inicioYAlertas(boolean patrimonio) {
        return patrimonio
            ? paso("mdi2s-swap-horizontal", GUINDA, GUINDA_D, "Inicio y Alertas dicen más", "dashboard", "#tablaReciente",
                "«Actividad reciente» dice de qué área a cuál se fue el bien, qué número le tocó y si ya lo recibieron",
                "Alertas › Pendientes › «Por bien» empieza por los que no tienen resguardo, con quién los tiene y qué les falta",
                "Las áreas ya no ven movimientos en su Inicio: ven quién tiene sus bienes y cuáles están en mal estado")
            : paso("mdi2a-account-group-outline", GUINDA, GUINDA_D, "Tu Inicio dice quién tiene los bienes", "dashboard", "#statsGrid",
                "Abajo, «Quién tiene los bienes»: cada persona con cuántos tiene; un clic en su nombre abre los suyos",
                "«En mal estado» cuenta los que dicen Malo o Deficiente; un clic te los enseña, para repararlos o pedir su baja",
                "En Alertas, «Pendientes» cuenta las etiquetas que te falta confirmar y «Confirmar etiquetas» te lleva a hacerlo");
    }

    // ── 1.0.63 (15-dic-2026) ─────────────────────────────────────────────────

    /** The áreas' PCs stayed in 1.0.52 after 1.0.61 was published: the offer lasted a few seconds. */
    private static Paso versionNuevaALaVista(boolean patrimonio) {
        List<String> b = new ArrayList<>(List.of(
            "Cuando hay una versión nueva, arriba de todo sale una franja: «Hay una versión nueva de SIBIM»",
            "«Actualizar ahora» la instala en unos minutos; no se pierde nada de lo capturado",
            "La franja se queda hasta que se actualiza. SIBIM vuelve a revisar cada hora, aunque no lo cierres"));
        if (patrimonio) b.add("Si una computadora no logra bajarla, lo ves en Configuración › «Errores de equipos»");
        return paso("mdi2d-download-outline", GUINDA, GUINDA_D, "La versión nueva, a la vista", null, null, b.toArray(new String[0]));
    }

    /** Three claves SIACOR were in two bienes each: one clave is of one bien. */
    private static Paso unaClaveUnBien() {
        return paso("mdi2k-key-chain-variant", GUINDA, GUINDA_D, "Una clave SIACOR, un solo bien", "productos", "#pestanas",
            "Si escribes una clave que ya tiene otro bien, la ventana te enseña los dos, con su serie y su área",
            "«Pasársela a este» se la quita al otro; con «Deshacer» los dos quedan como estaban",
            "En la lista de SIACOR, «Clave SIACOR repetida» junta los que la comparten, uno debajo del otro",
            "Inicio › «Por hacer» te avisa si hay alguna repetida");
    }

    /** Jurídica entered with 1.0.52, which doesn't ask «¿Es de tu área?»: its bienes stayed without revisar. */
    private static Paso versionDeCadaArea() {
        return paso("mdi2u-update", GUINDA, GUINDA_D, "Qué versión tiene cada área", "organigrama", null,
            "Organigrama › Avance: junto al último acceso de cada área, la versión con la que entró",
            "En ámbar, «anterior»: esa computadora aún no se actualiza. Pídeles que den «Actualizar ahora»",
            "Las de antes de la 1.0.60 no preguntan «¿Es de tu área?» al actualizar un bien: por eso no avanzan aunque ya capturen");
    }

    // ── 1.0.66 (16-dic-2026) ─────────────────────────────────────────────────

    /** Patrimonio was finding each bien and typing its clave SIACOR by hand; eight ended up on two bienes. */
    private static Paso clavesDesdeElExcel() {
        return paso("mdi2k-key-chain-variant", GUINDA, GUINDA_D, "Claves SIACOR desde su Excel", "productos", "#btnMasBienes",
            "Bienes › Más › «Claves SIACOR desde su Excel…»: eliges el Excel del inventario que da SIACOR",
            "Junto a cada clave que ningún bien tiene, los bienes sin clave que más se le parecen y por qué: su serie, su número de antes, la persona, el costo, la fecha",
            "Revisa y «Poner»: se guarda en ese bien y ya no se ofrece para otra clave. «Claras» son las de su misma serie o su número de antes, y nada más se le parece tanto",
            "Si su serie es otra, lo dice y nunca sale como clara. Al cerrar, «Deshacer» quita todas las que pusiste",
            "«Sacar a Excel» (1.0.67): las que faltan, con lo que dice SIACOR y el bien que más se parece; las «Sin parecido» son las que hay que ir a buscar");
    }

    // ── 1.0.70 (17-dic-2026) ──────────────────────────────────────────────────

    /** 17-dic-2026: 1,292 bienes without marca and 1,595 without serie, typed by Patrimonio one at a time
     *  (287 colores in December), while the áreas, who have them in front of them, couldn't write them. */
    private static Paso datosDeLasAreas() {
        return paso("mdi2t-tag-text-outline", GUINDA, GUINDA_D, "La marca y la serie que escriben las áreas", "dashboard", null,
            "Las áreas ya escriben la marca, el modelo, la serie y el color de sus bienes en «Actualizar datos»: los tienen enfrente",
            "El bien no cambia hasta que tú decides: te llega en la campana y en Inicio › Por hacer › «Ponerlos»",
            "Ves lo que tiene y lo que escribió el área («Serie: — → 8CC1234»); «Poner los datos» lo guarda y queda en la Auditoría",
            "En «Revisar los bienes de las áreas», «Sin serie» enseña los equipos que no la tienen (los muebles no cuentan)",
            "«No» pide el motivo, y el área lo lee al volver a abrir el bien; «Poner todos», para la lista entera");
    }

    /** Reglamentos kept as titular the one who handed over his bienes on 7-dic-2026: the formats still said him. */
    private static Paso titularQueEntrega() {
        return paso("mdi2a-account-arrow-right-outline", GUINDA, GUINDA_D, "Cuando el titular entrega sus bienes", "configuracion", null,
            "Al pasar todos los bienes del titular de un área a otra persona (Resguardos › «Pasar todo a otra persona»), sale marcada «Desde hoy … es titular de …»",
            "Así los formatos y los resguardos salen con el nombre nuevo; si no es así, quita la casilla",
            "Si un titular ya entregó sus bienes y sigue en los formatos, Inicio › Por hacer › «Cambiar titular» te lo dice",
            "En «Datos de los formatos», junto a su nombre: a quién y cuándo los entregó, y «Poner a …» de un clic");
    }

    /** Patrimonio's PCs entered with one account: the Auditoría said «Administrador del Sistema» for every change. */
    private static Paso quienUsaLaCuenta() {
        return paso("mdi2a-account-edit-outline", GUINDA, GUINDA_D, "Quién usa la cuenta de Patrimonio", "dashboard", null,
            "Si la cuenta de administrador se usó en dos o más computadoras este mes, al entrar pregunta tu nombre, como las cuentas de las áreas",
            "Tu nombre ya sale escrito: solo das «Aceptar»",
            "La Auditoría dice quién hizo cada cambio, no solo «Administrador del Sistema»",
            "Si alguien más se sienta sin cerrar la sesión: menú de tu nombre › «Cambiar quién usa la cuenta…»");
    }

    /** The áreas' side of {@link #datosDeLasAreas}. */
    private static Paso escribeLaMarcaYLaSerie() {
        return paso("mdi2t-tag-text-outline", VERDE, VERDE_D, "Escribe la marca y la serie de tus bienes", "productos", null,
            "En «Actualizar datos» (y en «Completar» de «Revisar mis bienes») ya están la marca, el modelo, la serie y el color",
            "Si falta o está mal, escríbelo como viene en el equipo: le llega a Patrimonio para ponerlo",
            "En «Revisar mis bienes», «Sin serie» enseña tus equipos, vehículos y herramientas que no la tienen (los muebles no cuentan)",
            "Mientras lo revisa, el bien dice lo de antes; si no lo pone, la campana y el bien te dicen por qué");
    }

    // ── 1.0.69 (16-dic-2026, tarde) ───────────────────────────────────────────

    /** RMP/52, 40 sillas plegables: Patrimonio typed its 40 claves three times, and SIBIM read them as one. */
    private static Paso clavesDeVariasPiezas() {
        return paso("mdi2f-format-list-numbered", GUINDA, GUINDA_D, "Varias claves SIACOR en un bien", "productos", "#btnMasBienes",
            "Un bien que son varias piezas (40 sillas de un lote) lleva la clave SIACOR de cada una",
            "En su ficha, «Cambiar» junto a la clave SIACOR: sepáralas con un espacio, o escribe la primera y la última: 5110130109I a 5110130148I",
            "Se ve en un renglón, «5110130109I a 5110130148I (40 claves)», y al pasar el mouse, todas",
            "Cada una cuenta sola: no se puede poner en otro bien, sale en «Clave SIACOR repetida» y «Claves SIACOR desde su Excel» ya no la ofrece");
    }

    /** The six IdeaCentre of factura N00046, from $11,948.10 to $17,142.86: five edits in 36 minutes. */
    private static Paso costoATodaLaFactura() {
        return paso("mdi2r-receipt", GUINDA, GUINDA_D, "El costo corregido, a todos los iguales de su factura", "productos", "#btnMasBienes",
            "Al corregir el costo de un bien, «Lo mismo para la factura» ofrece el costo nuevo a los iguales de su factura que tenían el de antes",
            "Ya cuentan como iguales aunque el nombre esté escrito con otros espacios o signos («AMD A9-94106G» y «AMD A 9-9410 6G»)",
            "Y aunque su costo de antes difiera en centavos ($11,948.09 y $11,948.10)",
            "Revisas, quitas la marca de lo que no quieras pasar y «Pasar»; el valor residual del 15 % sigue al costo");
    }

    // ── 1.0.68 (16-dic-2026, tarde) ───────────────────────────────────────────

    /** A bien with a new número kept «ya tiene su etiqueta»; four real labels lost the row of modelo and
     *  serie, and 106 QR labels the «Escanéalo…» under a name of three lines. */
    private static Paso etiquetasSiempreAlDia(boolean patrimonio) {
        List<String> b = new ArrayList<>(List.of(
            "Si un bien cambia de número (se transfiere a otra área, se separa un área), su etiqueta ya no sirve: vuelve solo a «Sin etiqueta» para imprimir la nueva",
            "En la etiqueta oficial, el modelo y la serie siempre salen: lo que no cabe se acorta con «…» y una descripción muy larga se escribe más chica",
            "En las de solo QR, el nombre va en dos renglones como máximo y «Escanéalo…» siempre se ve"));
        if (patrimonio) b.add("Se revisaron las etiquetas de los 2,982 bienes: ninguna pierde su número, marca, modelo ni serie");
        return paso("mdi2t-tag-text-outline", patrimonio ? GUINDA : VERDE, patrimonio ? GUINDA_D : VERDE_D,
            "Las etiquetas, siempre con su número", "productos", "#btnMasBienes", b.toArray(new String[0]));
    }

    // ── 1.0.67 (16-dic-2026, tarde) ───────────────────────────────────────────

    /** Catastro answered «No está en la oficina, se dio de baja» for three bienes still active in SIBIM. */
    private static Paso avisosConLaBaja() {
        return paso("mdi2d-delete-outline", GUINDA, GUINDA_D, "Darlo de baja desde el aviso del área", "dashboard", null,
            "En los avisos «No es del área» (Inicio › Por hacer › «Revisar avisos»), si el área dice que se dio de baja sale «Darlo de baja»",
            "Abre la baja con lo que escribió el área como motivo; revisas, completas el dictamen si lo tienes y confirmas",
            "El bien sale de los avisos y queda en Bajas; «Deshacer» lo regresa como estaba",
            "Las áreas ya contestan de un clic: «Se dio de baja», «Lo tiene otra área» o «No lo encuentro»",
            "Si el aviso dice qué área lo tiene («Lo tiene otra área: DEPORTES»), «Pasar a otra área» abre Transferir con la Dirección del Deporte ya buscada");
    }

    /** The áreas wrote the same three answers again and again, each one in its own way. */
    private static Paso noEsDeMiAreaDeUnClic() {
        return paso("mdi2c-comment-question-outline", VERDE, VERDE_D, "«No es de mi área», de un clic", "productos", "#pestanas",
            "Al contestar que un bien no es tuyo, arriba de donde escribes salen tres botones: «Se dio de baja», «Lo tiene otra área» y «No lo encuentro»",
            "Un clic escribe la respuesta; puedes agregar el año, a qué área se fue o dónde lo viste",
            "«Lo tiene otra área» abre la lista de las áreas: eliges la que lo tiene y Patrimonio sabe a cuál pasarlo",
            "«Avisar a Patrimonio» le manda el aviso, como siempre");
    }

    /** 15-dic-2026: 128 bienes of Obras Públicas were taken out of their resguardos and never moved. */
    private static Paso siUnaTransferenciaFalla() {
        return paso("mdi2s-shield-check-outline", VERDE, VERDE_D, "Si un bien no se puede transferir, no se pierde", "movimientos", "#btnArrastrar",
            "Al transferir (y al separar un área), si algún bien no se puede pasar, regresa a su resguardo de antes",
            "Sigue en su área, con su número y con quien lo tenía; el aviso dice por qué no pasó y en qué resguardo quedó",
            "Los demás sí se transfieren; ese lo vuelves a pasar cuando se arregle lo que lo detuvo");
    }

    // ── 1.0.64 (15-dic-2026, tarde) ───────────────────────────────────────────

    /** «Se desperdicia mucho espacio»: eight official labels per sheet and a strip left empty. */
    private static Paso masEtiquetasPorHoja() {
        return paso("mdi2t-tag-multiple-outline", GUINDA, GUINDA_D, "Más etiquetas en cada hoja", "productos", "#btnMasBienes",
            "Las etiquetas oficiales salen 12 por hoja carta, en tres columnas (antes 8); las de solo QR, 20 por hoja (antes 12)",
            "Si a la última hoja le sobraron lugares, antes de imprimir te pregunta «¿Dónde empiezo?» con el dibujo de la hoja",
            "Toca el lugar donde va la primera y «Seguir en esa hoja»; o «Hoja nueva». Las que no quepan salen en hojas nuevas",
            "En Bienes, al seleccionar varios, el menú «Etiquetas» ya trae «Imprimir etiquetas oficiales (PDF)»; también en Bienes › Más › «Etiquetas por área»");
    }

    /** «Que las personas puedan imprimir sus resguardos, solo imprimir»; and «las etiquetas a los directores y secretarios». */
    private static Paso lasAreasImprimenSuResguardo(boolean patrimonio) {
        return patrimonio
            ? paso("mdi2p-printer", VERDE, VERDE_D, "Las áreas imprimen sus resguardos y etiquetas", null, null,
                "En el Inicio de cada área, «Quién tiene los bienes» trae el botón «Resguardo» junto a cada persona: sale su PDF con «Imprimir»",
                "Solo imprimen sus resguardos: no los hacen ni los cambian; eso sigue siendo de Patrimonio",
                "Las direcciones y secretarías también imprimen las etiquetas de sus bienes (Bienes › Más › «Imprimir etiquetas», o el paso 3 de su Inicio)",
                "Al pegarlas, las marcan con «Ya están pegadas» y suben en su avance")
            : paso("mdi2p-printer", VERDE, VERDE_D, "Imprime el resguardo de cada persona", "dashboard", "#cardPersonas",
                "En tu Inicio, abajo, «Quién tiene los bienes»: junto a cada persona está el botón «Resguardo»",
                "Un clic y sale el PDF con sus resguardos y los bienes a su nombre que aún no tienen uno",
                "Pulsa «Imprimir», elige la impresora y listo. Solo se imprime: no cambia nada",
                "Si no ves la lista, en la tarjeta «Personas con bienes» pulsa «Ver quiénes»");
    }

    /** «Las etiquetas a los directores y secretarios»: until 1.0.64 only Patrimonio printed the sheet of an área. */
    private static Paso imprimeTusEtiquetas() {
        return paso("mdi2t-tag-multiple-outline", GUINDA, GUINDA_D, "Imprime las etiquetas de tus bienes", "productos", "#btnMasBienes",
            "En Bienes › Más › «Imprimir etiquetas» (o en tu Inicio, paso 3): ves los que aún no tienen etiqueta",
            "Marca los que van en la hoja y «Imprimir etiquetas»: para pegar (12 por hoja carta) o solo el código QR (20 por hoja)",
            "Si a tu última hoja le sobraron lugares, te pregunta dónde empezar, para no tirar media hoja",
            "Cuando ya estén pegadas, «Ya están pegadas»: cuentan en el avance de tu área");
    }

    /** The same person wrote their name with and without its accent in four shared accounts in a row. */
    private static Paso tuNombreYaEscrito() {
        return paso("mdi2a-account-edit-outline", VERDE, VERDE_D, "Tu nombre ya está escrito", null, null,
            "En una cuenta que usan varias personas, SIBIM pregunta quién la está usando",
            "Al cambiar de cuenta en la misma computadora, tu nombre ya sale escrito: solo das «Aceptar»",
            "Al escribir, te sugiere los nombres que ya se usaron ahí; así queda escrito siempre igual");
    }

    // ── 1.0.62 (14-dic-2026) ─────────────────────────────────────────────────

    /** One rule for every search field (util.Busqueda), Ctrl+K with photos, and the números of before 9-dic. */
    private static Paso buscarMasFacil(boolean patrimonio) {
        List<String> b = new ArrayList<>(List.of(
            "Escribe como te acuerdes: sin acentos y en cualquier orden («negra silla»). «sop 5» encuentra el SOP/05",
            "Un vehículo, también por sus placas, completas o una parte",
            "Ctrl+K busca desde cualquier pantalla: cada bien sale con su foto y con el dato por el que lo encontró; un clic lo abre"));
        b.add(patrimonio
            ? "¿Traes un papel de antes del 9 de diciembre? Escribe su número en Bienes: arriba de la lista te dice cuál es ahora. Con el lector, también te avisa"
            : "¿Traes un papel de antes del 9 de diciembre? Escribe su número en Bienes: arriba de la lista te dice cuál es ahora");
        return paso("mdi2m-magnify", GUINDA, GUINDA_D, "Busca como te acuerdes", "productos", "#searchField", b.toArray(new String[0]));
    }

    /** «agrega un filtro para filtrar por los que tienen los de SIACOR». */
    private static Paso conOSinSiacor() {
        return paso("mdi2p-pound", GUINDA, GUINDA_D, "Los bienes con o sin clave SIACOR", "productos", "#pestanas",
            "En Bienes, al final de las pestañas: «SIACOR: todos», «Con clave SIACOR» o «Sin clave SIACOR»",
            "Con clave, cada renglón dice la suya junto a su número; sin clave, ves a cuáles les falta",
            "Se junta con los demás filtros (los de un área sin clave) y con las pestañas",
            "El Excel del inventario trae la clave SIACOR en la última columna");
    }

    /** 52 of the 58 áreas had not signed in yet. */
    private static Paso avisarALasAreas() {
        return paso("mdi2m-message-text-outline", VERDE, VERDE_D, "Avísales a las áreas lo que les toca", "organigrama", null,
            "Organigrama › Avance: «Avisarles» escribe un mensaje para cada área con lo que le falta; «Avisarle», para una sola",
            "Lo corriges si quieres y lo copias para mandarlo por WhatsApp. No lleva contraseñas",
            "Dice también lo que tienen por recibir. La tarea sale en Inicio › «Por hacer»");
    }

    private static Paso facturasConSuPdf() {
        return paso("mdi2f-file-document-multiple-outline", GUINDA, GUINDA_D, "Las facturas de una carpeta, con su PDF", "productos", "#btnMasBienes",
            "Bienes › Más › «Leer las facturas de una carpeta…» ahora también guarda el PDF de cada factura en todos sus bienes",
            "Lee mejor quién vendió y el número de la factura, también en las de los vehículos",
            "En el mismo menú, «Vida útil distinta en bienes iguales»: escoges cuántos años van y quedan parejos",
            "Al transferir, el motivo se pone con un clic y queda escrito siempre igual");
    }

    // ── 1.0.53 a 1.0.57 (11-dic-2026) ────────────────────────────────────────

    /** 1.0.54: the áreas' PCs connect with their own database user; Patrimonio's choose their file once. */
    private static Paso conexionDeLaPc() {
        return paso("mdi2l-lan-connect", GUINDA, GUINDA_D, "La conexión de cada computadora", "configuracion", "#btnConexionEquipo",
            "Las computadoras de las áreas entran con su propia conexión: solo pueden hacer lo que un área hace en SIBIM, aunque alguien abra sus archivos",
            "En una computadora de Patrimonio, al entrar como administrador SIBIM pregunta «¿Esta PC es de Patrimonio?»: elige «Es de Patrimonio» y ya guarda tus cambios. Es una sola vez",
            "Para que lo pregunte, en la computadora de administración se guarda antes la conexión: Configuración › «Conexión de esta PC» › «Guardarla para las demás…»",
            "Si no lo pregunta, ahí mismo está «Elegir el archivo de Patrimonio…», con el archivo en una USB; ese archivo no se comparte ni se deja en la computadora de un área");
    }

    /** 1.0.57: «Equipos por cuenta» with four numbers first, «Errores de equipos» by problem. */
    private static Paso equiposYErrores() {
        return paso("mdi2m-monitor-dashboard", GUINDA, GUINDA_D, "Equipos y errores, más claros", "configuracion", "#btnErroresEquipos",
            "«Equipos por cuenta» abre con cuatro números: cuántas cuentas ya entraron, en cuántas computadoras, cuántas no han entrado y cuántas computadoras aún no dicen su conexión",
            "Después, cada cuenta que ya entró con sus computadoras: su versión (en ámbar si es anterior), su conexión y si pasaron más de 30 días, cuando ya no puede entrar sin internet",
            "Las cuentas que aún no entran van juntas al final, por Secretarías y Direcciones",
            "«Errores de equipos» junta los reportes por problema y lo dice en palabras sencillas: cuántas veces, en cuántas computadoras y si ya se arregló; el detalle técnico, al abrir cada uno");
    }

    /** 1.0.57: the detail of a bien by sections (and 1.0.55 to 1.0.57: no opening it without its photos). */
    private static Paso fichaPorSecciones(boolean patrimonio) {
        List<String> b = new ArrayList<>(List.of(
            "Doble clic en un bien: su detalle va por secciones, cada una con su dibujo: dónde está y quién lo tiene, el bien, la compra, la depreciación, las fotos y el mantenimiento",
            "Arriba, su número y si está activo, con la garantía vencida, dado de baja o sin etiqueta",
            "En un vehículo, sus papeles con ✓ o ✗: placas, tarjeta de circulación, tenencia, seguro y verificación",
            "Si al abrir un bien para cambiarlo la base no contesta, SIBIM lo intenta otra vez y te lo dice, en lugar de abrirlo sin sus fotos"));
        if (patrimonio) b.add("Las áreas ya anotan el mantenimiento de sus bienes en ese detalle; tú lo ves igual");
        else b.add("En «Actualizar datos», al agregar una foto la ventana crece y «Guardar» sigue a la vista");
        return paso("mdi2c-card-account-details-outline", GUINDA, GUINDA_D, "La ficha del bien, por secciones", "productos", "#table", b.toArray(new String[0]));
    }

    /** 1.0.57: the transfers of «Separar área» are closed without an acuse. */
    private static Paso sinEntregaFisica() {
        return paso("mdi2c-call-split", GUINDA, GUINDA_D, "Separar un área: sin entrega física", "movimientos", "#btnPorRecibir",
            "Los bienes que pasan a un área nueva con «Separar área» no cambian de lugar: nadie firma un acuse por ellos",
            "En Movimientos › «Por recibir», esos bienes traen «Sin entrega física»; «Marcar las 40 sin entrega» cierra de una vez todos los de esa área",
            "Así se cierran también las separaciones de noviembre que siguen «Por recibir»",
            "Auditoría guarda quién lo marcó; las separaciones nuevas se marcan solas al hacerlas");
    }

    /** 1.0.55: a PDF that came out without a photo says so. */
    private static Paso pdfSinFotos() {
        return paso("mdi2i-image-broken-variant", GUINDA, GUINDA_D, "Si un PDF sale sin fotos, te lo dice", null, null,
            "Si al hacer un PDF con fotos (el inventario fotográfico, un resguardo con fotografías) falla el internet, SIBIM vuelve a intentar bajar cada foto",
            "Si aun así falta alguna, la ventana del PDF lo dice en rojo y con qué bienes: vuélvelo a generar antes de imprimirlo o guardarlo");
    }

    /** 1.0.55: the áreas keep the maintenance of their bienes. */
    private static Paso mantenimientoDeTusBienes() {
        return paso("mdi2w-wrench-outline", VERDE, VERDE_D, "El mantenimiento de tus bienes", "productos", "#table",
            "Doble clic en un bien › «Agregar mantenimiento»: qué se le hizo o se le hará, cuándo y la próxima revisión",
            "«Completar» cuando quedó hecho; si lo anotaste por error, lo quitas",
            "Patrimonio lo ve igual en el detalle del bien");
    }

    /** 10-dic-2026, 1.0.51: «agrega PDF con campos AcroForms, son como para trámites de visa o formularios; el
     *  objetivo es llenar los PDF desde el sistema». Patrimonio uploads them; every account fills them. */
    private static Paso formulariosPdfNuevos(boolean patrimonio) {
        List<String> b = new ArrayList<>();
        if (patrimonio) {
            b.add("Reportes › Formatos › «Formularios PDF (trámites)»: el PDF de un trámite que trae campos para escribir en el lector de PDF lo subes una sola vez, con «Agregar PDF…»");
            b.add("SIBIM lee sus campos y propone con qué dato se llena cada uno (número, descripción, marca, serie, placas, área, resguardante, factura, fecha…); en «Se llena con» eliges otro, un texto que siempre va o lo dejas en blanco");
            b.add("Se llena con los bienes que elijas: una copia por bien en un PDF (más de 100 copias salen en varios, en la carpeta que elijas), para corregir a mano o fijo para imprimir. En Bienes, clic derecho › «Llenar un formulario PDF…» lo llena con los que marcaste");
            b.add("Las áreas también lo llenan, con sus bienes; subir, cambiar y quitar formularios es tuyo");
        } else {
            b.add("Reportes › Formatos › «Formularios PDF (trámites)»: los PDF de trámites que subió Patrimonio, con campos para llenar");
            b.add("Eliges el formulario y tus bienes: SIBIM escribe en sus campos los datos de cada bien (número, descripción, serie, área, resguardante…), una copia por bien en un PDF");
            b.add("Lo que SIBIM no llena queda en blanco para escribirlo a mano; subir un formulario o cambiar con qué se llena es de Patrimonio");
        }
        b.add("Los pasos, uno por uno, en la guía «Llenar un formulario PDF» (F2)");
        return paso("mdi2f-form-select", GUINDA, GUINDA_D, "Formularios PDF para trámites", "reportes", "#listaFormatos", b.toArray(new String[0]));
    }

    /** 10-dic-2026, 1.0.51: «que se pueda borrar siempre, pero solo Recursos Materiales; los demás no pueden». */
    private static Paso borrarPorError() {
        return paso("mdi2d-delete-outline", GUINDA, GUINDA_D, "Borrar un bien registrado por error", "productos", "#table",
            "En Bienes, clic derecho en el bien › «Borrar (lo registré por error)…»: ya no hay plazo de 30 días, se borra sin importar cuándo se registró",
            "Solo la cuenta de Recursos Materiales y Patrimonio puede hacerlo; las áreas no ven esa opción",
            "Antes de borrarlo te dice cuándo se registró y qué historial se va con él (movimientos, préstamos, comodatos y conteos); si tiene historial, escribes su número para confirmar",
            "Si estaba en un resguardo, sale de él con una nota, en el mismo paso: si se corta el internet, no se queda a medias",
            "Su número queda libre y lo toma el siguiente bien que entre a esa área; los demás conservan el suyo. El de un bien dado de baja no se le da a otro",
            "Auditoría guarda quién lo borró, cuándo se había registrado y cuánto historial se fue con él",
            "Un bien que sí existió y ya no está no se borra: se da de baja, para que quede su registro");
    }

    /** 10-dic-2026, 1.0.51: «los PDF, algunos se pierden: la parte de Ixmiquilpan». */
    private static Paso logoEnLosPdf(boolean patrimonio) {
        List<String> b = new ArrayList<>(List.of(
            "En la Solicitud de baja y el Dictamen técnico de baja, el logo de Ixmiquilpan iba sobre la franja guinda y no se veía: ahora va en un recuadro blanco dentro de la franja",
            "El título de esos dos formatos cabe en un solo renglón, llenos o en blanco"));
        if (patrimonio) b.add("La Auditoría consolidada y el Organigrama en PDF ya traen el logo; antes salían sin él");
        b.add("Los demás formatos ya lo traían y se quedan igual");
        return paso("mdi2b-bank-outline", GUINDA, GUINDA_D, "El logo de Ixmiquilpan en todos los PDF", "reportes", "#listaFormatos", b.toArray(new String[0]));
    }

    /** 10-dic-2026: the forms with fields of a trámite (AcroForm), filled from SIBIM (1.0.51). Patrimonio
     *  uploads them and says what fills each field; every account fills them with its bienes. */
    private static Guia formulariosPdf() {
        boolean patrimonio = SessionManager.isAdmin();
        List<Paso> p = new ArrayList<>();
        p.add(probar(paso("mdi2f-form-select", GUINDA, GUINDA_D, "1. Abre los formularios", "reportes", "#listaFormatos",
            "Reportes › Formatos › «Formularios PDF (trámites)» › «Abrir»"
                + (patrimonio ? "; o en Bienes, marca los bienes y clic derecho › «Llenar un formulario PDF…»" : ""),
            "A la izquierda, los formularios que " + (patrimonio ? "subiste" : "subió Patrimonio") + ": cada uno dice cuántos campos tiene y cuántos llena SIBIM",
            "Elige uno: a la derecha salen sus campos, en el orden de la hoja, y con qué se llena cada uno"),
            "Abrir los formularios", abrir("reportes", "formularios")));
        if (patrimonio) {
            p.add(paso("mdi2f-file-upload-outline", GUINDA, GUINDA_D, "2. Sube el PDF del trámite", "reportes", "#listaFormatos",
                "«Agregar PDF…» y elige el PDF del trámite: el que trae campos para escribir en el lector de PDF (hasta 10 MB)",
                "SIBIM lee sus campos y propone con qué dato se llena cada uno, por el nombre del campo; los que piden datos de una persona (CURP, teléfono, fecha de nacimiento…) los deja en blanco",
                "Si el PDF no tiene campos, tiene contraseña o es de los que solo abre Adobe Reader, SIBIM te dice por qué no se puede",
                "Arriba, a la derecha, le cambias el nombre; «Ver el PDF» abre el original"));
            p.add(paso("mdi2f-format-list-checks", GUINDA, GUINDA_D, "3. Revisa con qué se llena cada campo", "reportes", "#listaFormatos",
                "En cada campo, «Se llena con»: un dato del bien, de dónde está, del vehículo (placas, año, tenencia…) o del municipio (la fecha de hoy, el RFC, quién elabora…)",
                "«Un texto que siempre va…» pone lo mismo en todas las copias; «Lo dejo en blanco», para escribirlo a mano. Una casilla: «Marcada siempre» o «Sin marcar»",
                "«Buscar campo…» encuentra uno por su nombre, y «Solo los que llena SIBIM» enseña solo esos",
                "«Guardar»: así se llena en todas las computadoras; las áreas lo usan, pero no lo cambian"));
        }
        p.add(paso("mdi2f-file-pdf-box", GUINDA, GUINDA_D, (patrimonio ? "4." : "2.") + " Elige los bienes y llénalo", "reportes", "#listaFormatos",
            "«Elegir bienes y llenar…»: marca " + (patrimonio ? "los bienes" : "tus bienes") + " y SIBIM llena una copia del formulario por bien, todas en un PDF; si son más de 100, salen en varios PDF y eliges la carpeta donde guardarlos",
            patrimonio
                ? "Si lo abriste desde Bienes, el botón ya dice «Llenar con los 3»; desde Reportes, «Llenar sin bien» saca una copia solo con los datos del municipio y la fecha"
                : "«Llenar sin bien» saca una copia solo con los datos del municipio y la fecha",
            "Lo que SIBIM no llena queda en blanco, para escribirlo a mano"));
        p.add(paso("mdi2p-printer", VERDE, VERDE_D, (patrimonio ? "5." : "3.") + " Corrígelo a mano o imprímelo", "reportes", "#listaFormatos",
            "Abajo, «Dejar los campos para corregir a mano» viene marcada: el PDF sale con sus campos, y en el lector de PDF se corrige o se completa",
            "Desmárcala y lo escrito queda fijo en la hoja, listo para imprimir; si un campo no se pudo escribir así, SIBIM te dice cuál, para escribirlo a mano",
            "Al terminar sale la ventana del PDF, con su hoja a la vista: «Imprimir», «Guardar como…» o «Abrir»"));
        return new Guia("formularios-pdf", "Llenar un formulario PDF", "Los trámites con campos, llenos con los datos de cada bien", "mdi2f-form-select", p);
    }

    /** 9-dic-2026, 1.0.50: «un apartado para agregar la factura en formato PDF en los bienes». An área
     *  sees it in the detalle; a secretaría also puts it when it registers a bien. */
    private static Paso facturaEnPdfNueva(boolean patrimonio) {
        List<String> b = new ArrayList<>();
        if (patrimonio) {
            b.add("En el formulario del bien, paso «Datos básicos», abajo de «Imagen»: «Factura (PDF)». «Elegir…» pone el PDF de su factura (o una foto, como antes) y se ve su primera hoja en chiquito");
            b.add("Se sube tal cual, sin convertirlo en imagen; al guardar, SIBIM ofrece ponerlo también a los demás bienes de esa compra que no tienen archivo");
            b.add("En el detalle del bien (doble clic), «Ver la factura (PDF)» la abre con el lector de PDF de la computadora");
            b.add("Los pasos, uno por uno, en la guía «Poner la factura en PDF a un bien» (F2)");
        } else {
            b.add("En Bienes, doble clic en un bien: si ya tiene su factura, se ve su hoja; «Ver la factura (PDF)» la abre con el lector de PDF de la computadora");
            if (com.sibim.session.Permisos.daDeAltaBienes())
                b.add("Al dar de alta un bien, en «Factura (PDF)», abajo de «Imagen», «Elegir…» pone el PDF de su factura");
            b.add("Ponerla o cambiarla en los bienes ya registrados es de Patrimonio");
        }
        return paso("mdi2f-file-pdf-box", GUINDA, GUINDA_D, "La factura del bien, en PDF", "productos", patrimonio ? "#btnEditar" : "#table",
            b.toArray(new String[0]));
    }

    /** 9-dic-2026, 1.0.50: «a muchos les sale "No hay conexión" y no deja meter al sistema» and «que cuando
     *  entre sin conexión, cuando vuelva el internet se conecte a la base de datos y se suban los cambios». */
    private static Paso cuandoVuelveElInternet() {
        return paso("mdi2c-cloud-sync", VERDE, VERDE_D, "Cuando vuelve el internet", null, null,
            "Si SIBIM abre sin internet, al iniciar sesión vuelve a intentar conectarse; si no puede, el aviso dice por qué (sin internet, la red lo bloquea, el servidor no respondió…)",
            "Mientras no hay internet, revisa cada 20 segundos si ya volvió: en cuanto vuelve se conecta solo y sube lo que capturaste en esta computadora",
            "Te avisa «Volvió la conexión» y se quita la franja «Sin conexión»; «Sincronizar ahora», en esa franja, lo intenta en ese momento",
            "Si entraste sin internet, al volver la conexión se renueva tu acceso en esta computadora: los 30 días para entrar sin internet empiezan otra vez");
    }

    /** 9-dic-2026, 1.0.50: «mete la clave SIACOR a los bienes y en ficha técnica abajo de la otra clave». */
    private static Paso claveSiacor(boolean patrimonio) {
        List<String> b = new ArrayList<>(List.of(
            "En la ficha técnica del bien (en su detalle, «Imprimir ficha») la clave SIACOR sale abajo de la clave armonizada; «—» si todavía no la tiene",
            "En Bienes, el buscador también encuentra un bien por su clave SIACOR («5110010049I»), y su detalle (doble clic) la dice"));
        if (patrimonio) {
            b.add("Ya la tienen los bienes que se reconocieron sin duda en el reporte de SIACOR, por su serie, su factura o su número anterior; para los demás, Bienes › Más › «Claves SIACOR desde su Excel…» enseña los parecidos a cada clave");
            b.add("Para ponerla o corregirla: clic derecho en el bien › «Cambiar la clave SIACOR…», o «Cambiar» junto a ella en su detalle; si otro bien ya la tiene, te dice cuál. También está en el formulario. Solo Patrimonio la cambia");
            b.add("Para ver solo los que ya la tienen, o los que faltan: en Bienes, la lista «SIACOR: todos» al final de las pestañas; con «Con clave SIACOR» cada renglón dice la suya junto a su número. El Excel de «Exportar» también la lleva");
        } else {
            b.add("La pone Patrimonio");
        }
        return paso("mdi2k-key-outline", GUINDA, GUINDA_D, "La clave SIACOR de cada bien", "productos", "#searchField", b.toArray(new String[0]));
    }

    /** 7-dic-2026: the window after a PDF («haz la A y ponle la hoja del B»), for Patrimonio and the áreas. */
    private static Paso ventanaDelPdf(String... mas) {
        List<String> b = new ArrayList<>(List.of(
            "Al hacer un PDF (un resguardo, un reporte, una ficha) la ventana enseña su primera hoja en chiquito; con ‹ › o Av Pág y Re Pág ves las demás, y un clic la abre en grande",
            "El visor ya no se abre solo encima de SIBIM: «Abrir» lo abre cuando lo quieras"));
        b.addAll(List.of(mas));
        b.add("Con una USB conectada sale «Guardar en la USB»: un clic y queda ahí con su nombre, sin pisar lo que ya tenía");
        b.add("Dice que es una copia de paso: guárdala si la quieres conservar");
        return paso("mdi2f-file-pdf-box", GUINDA, GUINDA_D, "La ventana del PDF, con su hoja", "reportes", null, b.toArray(new String[0]));
    }
    /** 7-dic-2026: Reportes › Gráficas del período, sample C («me gustan la C»). An área sees no amounts. */
    private static Paso graficasDeUnVistazo(boolean conValor) {
        List<String> b = new ArrayList<>(List.of(
            "Reportes › «Gráficas del período»: arriba, en grande, cuántos bienes hay y el área con más" + (conValor ? ", y cuánto valen" : ""),
            "Las áreas van en una lista de más a menos, cada una con su número y una barra; «Ver las N áreas» enseña todas",
            "Un clic o Enter en un área la abre en Bienes"));
        if (conValor) b.add("El valor por categoría va en una dona: al pasar el mouse por una categoría dice cuánto es y qué parte del total; un clic la abre en Bienes");
        b.add("Cambian con el período de arriba: Hoy, Semana, Mes, Año o Todo");
        return paso("mdi2c-chart-donut", GUINDA, GUINDA_D, "Las gráficas de Reportes, de un vistazo", "reportes", null, b.toArray(new String[0]));
    }

    /** 3-dic-2026: «la Guía rápida necesita mejoras, con ejemplos y todo». */
    private static Paso guiaParaImprimir(String ultimo) {
        return paso("mdi2b-book-open-page-variant-outline", GUINDA, GUINDA_D, "La guía para imprimir, con ejemplos", null, null,
            "Menú de tu cuenta › «Guía para imprimir (PDF)»: cada tema con sus pasos numerados, los botones resaltados como se ven en la pantalla y un ejemplo de todos los días",
            "Empieza con lo más importante y el índice; al final, los atajos del teclado y «Si algo no sale»",
            ultimo);
    }

    /** What Novedades told of 1.0.41 (moved here in 1.0.43, 7-dic-2026): Bienes and the lists with
     *  icons and tabs, the Auditoría by day, the printed guide, the screens nobody had used. */
    private static Guia bienesYListasConDibujos() {
        List<Paso> p = new ArrayList<>();
            // 4-dic-2026: the «A» of Bienes she chose, with icons.
            p.add(probar(paso("mdi2p-package-variant-closed", GUINDA, GUINDA_D, "Bienes, con su foto y lo que le falta", "productos", "#pestanas",
                "Arriba de la tabla, pestañas con su número: Todos, Sin resguardo, Sin foto, Sin costo y En mal estado; cuentan lo que ya buscaste o filtraste",
                "Cada renglón trae la foto del bien (un clic la abre en grande) con el color de su categoría en la esquina, el nombre y abajo su número, marca, modelo y serie",
                "«Quién lo tiene»: sus iniciales, el nombre (un clic abre su ficha) y abajo su área; en ámbar, «sin resguardo» cuando nadie ha firmado por él",
                "«Costo» dice «sin costo» si no lo tiene o tiene $1.00, y las piezas de un lote; «Estado» dice Bueno, Regular o Malo con su color",
                "Las fechas de registro, la garantía, «Sin etiquetar» y «Guardar filtro» van en «Más filtros», que dice cuántos usas; «Exportar» subió junto a «Actualizar» y las columnas están en el ⋮ de la tabla"),
                "Abrir Bienes", ir("productos")));
            // 4-dic-2026: the same icons and tabs in the other lists («te dejo el criterio a ti»).
            p.add(probar(paso("mdi2s-shape-outline", GUINDA, GUINDA_D, "Las demás listas, con dibujos y pestañas", "movimientos", "#pestanas",
                "Movimientos, Resguardos, Préstamos, Comodatos, Entrega-recepción y Bajas traen pestañas con su número, como Bienes: «Por recibir», «Con temporales», «Vencidos», «En proceso»… cuentan lo que ya buscaste o filtraste",
                "Cada bien trae el dibujo de su categoría en su color (con el mouse encima dice cuál) y cada persona sus iniciales con su cargo; las áreas llevan un edificio y las fechas un calendario",
                "Cada filtro y cada columna tiene su dibujo; en Movimientos el tipo va con el suyo y el estado también («Por recibir» con un reloj)",
                "En Bajas, cinco columnas: el bien, el motivo con su fecha, si ya tiene solicitud, dictamen y acta (✓ o —), el valor y el estado; en Alertas, «Cuánto falta» en rojo, ámbar o gris",
                "En Depreciación y Auditoría solo cambiaron los dibujos; sus tarjetas, gráficas y etiquetas siguen igual"),
                "Abrir Movimientos", ir("movimientos")));
            p.add(probar(paso("mdi2s-shield-lock-outline", GUINDA, GUINDA_D, "Auditoría, como una historia", "auditoria", "#lista",
                "Cada cosa que pasó es una frase, por día («Hoy», «Ayer», «lunes 30 de noviembre»), con su hora y su ícono: «TES/12 SILLA pasó de ANA a LUIS»",
                "Un cambio de persona, que salía en tres renglones (el bien y sus dos resguardos), sale en uno, con el motivo y de qué resguardo a cuál",
                "Al elegir uno, a la derecha sale qué cambió: lo de antes tachado y lo de ahora en negritas; «Ver todo lo de TES/12» enseña toda su historia",
                "Los filtros van en un renglón, como en Resguardos; las acciones siguen siendo etiquetas con su número y al final «Ver 50 más» trae los anteriores"),
                "Abrir Auditoría", ir("auditoria")));
            p.add(paso("mdi2k-keyboard-outline", VERDE, VERDE_D, "Más fácil con el teclado", "reportes", null,
                "En Reportes, con Tab llegas a cada área de «Bienes por área» y Enter abre esos bienes (antes solo con el mouse)",
                "En Resguardos el estado se lee completo: «Encargado» o «2 temporales» (salía «E...»)",
                "En las fotos de un bien, «Principal» se lee mejor"));
            p.add(guiaParaImprimir(
                "Las áreas reciben solo lo suyo; la tuya trae después los temas de Patrimonio: resguardos, cambiar de persona, temporales, transferir, préstamos, bajas, completar datos, conteo, actas y cuentas"));
            // 3-dic-2026: the screens nobody had used yet (0 records), checked one by one.
            p.add(probar(paso("mdi2w-wrench-outline", VERDE, VERDE_D, "Lo que casi no se usaba, ya funciona", "configuracion", null,
                "Mantenimiento: lo que agregas en la ficha de un bien ya sale en Alertas 30 días antes y en el correo de los lunes; «Hecho» lo quita y la × borra uno agregado por error",
                "Los filtros guardados de Bienes también recuerdan las fechas de registro y «Sin etiquetar»",
                "Configuración › «Avisos por correo»: «Mandar un correo de prueba» usa lo que escribiste, sin guardar antes; el de garantías llega una vez al día (antes, cada vez que alguien abría Alertas)",
                "«Reportes programados»: si la carpeta no existe en esa computadora, van a Documentos › SIBIM › Reportes programados; «Generar ahora» los hace y abre la carpeta",
                "«Restaurar»: primero la contraseña; luego dice de qué fecha es el respaldo y cuántos bienes trae contra los de hoy, y antes de reemplazar guarda una copia de lo de hoy",
                "Panel ejecutivo: los bienes que ya cumplieron su vida útil y los de los próximos 12 meses (antes solo «este año»); un clic abre el bien"),
                "Ir a Configuración", ir("configuracion")));
            // 3-dic-2026: the «A» she chose for Movimientos, and the Tarjetas she chose for the Organigrama.
            p.add(probar(paso("mdi2s-swap-vertical", GUINDA, GUINDA_D, "Movimientos, con todo a la vista", "movimientos", "#table",
                "Los filtros van en un renglón: tipo, área, categoría y periodo (hoy, últimos 7 días, este mes o «Entre fechas…», que abre las dos fechas abajo)",
                "Cada renglón dice el bien en dos líneas, de qué área a cuál («de Tesorería a Dirección de Catastro») y quién lo hizo debajo de la hora: en la laptop caben casi 10 (antes 7)",
                "«Estado» dice la palabra: «Por recibir» hasta que el área lo confirma y luego «Recibido»; con el mouse encima dice quién y cuándo",
                "«Exportar» subió junto a «Actualizar»; «Agregar o quitar piezas» y «Restaurar columnas» están en el ⋮ de la tabla (Ctrl+N sigue igual)"),
                "Abrir Movimientos", ir("movimientos")));
            // 3-dic-2026 (night): the «A» of Categorías she chose, and the one of Resguardos she left to us.
            p.add(probar(paso("mdi2b-badge-account-outline", GUINDA, GUINDA_D, "Resguardos, con todo a la vista", "resguardos", "#table",
                "Los filtros como en Movimientos: buscar, área y periodo («Entre fechas…» abre las dos fechas abajo); arriba de la tabla, las pestañas Vigentes, Con temporales y Cancelados (antes, «Ver cancelados»)",
                "Cada renglón dice la persona con su cargo, cuántos bienes y cuál es el primero («11 bienes · PRES/47 ESCRITORIO… y 10 más»), y el folio con su fecha",
                "«Estado» dice la palabra: Vigente, Cancelado o Encargado; abajo, «320 vigentes · 36 cancelados»",
                "«Exportar» subió junto a «Actualizar»; las columnas y «Restaurar columnas» están en el ⋮ de la tabla"),
                "Abrir Resguardos", ir("resguardos")));
            p.add(probar(paso("mdi2t-tag-outline", GUINDA, GUINDA_D, "Categorías, más juntas", "categorias", "#table",
                "Una columna «Categoría»: su ícono en su color, el nombre y abajo su partida («Partida 511 · 1.2.4.1.1.511»)",
                "«Bienes» con una barra: de un vistazo se ve cuáles pesan; un clic en el número abre esos bienes",
                "La tabla mide lo que sus renglones y el buscador dice «18 categorías · 2,981 bienes»; también busca por partida",
                "«Restaurar columnas» está en el ⋮ de la tabla"),
                "Abrir Categorías", ir("categorias")));
            p.add(probar(paso("mdi2v-view-grid-outline", GUINDA, GUINDA_D, "Las Tarjetas del Organigrama, parejas", "organigrama", null,
                "En «Tarjetas», de tres en tres y todas del mismo alto (con la ventana angosta, de dos o de una)",
                "Cada cifra dice qué es: «bienes» y «valor patrimonial»; los avisos con su palabra («12 sin resguardo», «1 alerta») y un clic abre esos bienes",
                "Abajo, sus áreas con cuántos bienes tiene cada una y «Ver sus bienes ›»; «Solo alertas» también deja solo las tarjetas con alertas",
                "El Árbol y la Tabla siguen igual"),
                "Abrir el Organigrama", ir("organigrama")));
            // 3-dic-2026 (night): the «A» of the three documents and of the table of Depreciación, left to us.
            p.add(probar(paso("mdi2f-file-document-multiple-outline", GUINDA, GUINDA_D, "Préstamos, Comodatos y Entrega-recepción, a la vista", "prestamos", "#table",
                "Los filtros en un renglón, como en Resguardos: buscar, área y periodo («Entre fechas…» abre las dos fechas abajo); el estado, en pestañas arriba de la tabla (Prestados, Vencidos, Devueltos)",
                "Cada préstamo dice el bien con su número y para qué, a qué área va y de cuál sale, la persona con su cargo y cuándo se devuelve: «faltan 12 días» o, en ámbar, «venció ayer»",
                "«Estado» dice Prestado, Vencido o Devuelto; abajo, «5 prestados · 1 vencido · 1 devuelto». En Comodatos, el periodo completo («1 oct 2026 – 28 feb 2027») y la entidad con su contacto",
                "En Entrega-recepción cada acta dice qué se entrega con su dibujo («Los bienes de…», un área o todo el municipio), quién entrega y quién recibe con su cargo, y cuántos bienes con su valor",
                "«Exportar» subió junto a «Actualizar»; las columnas y «Restaurar columnas» están en el ⋮ de la tabla"),
                "Abrir Préstamos", ir("prestamos")));
            p.add(probar(paso("mdi2c-chart-line", GUINDA, GUINDA_D, "La tabla de Depreciación, en dos líneas", "depreciacion", "#table",
                "Las tarjetas y las dos gráficas siguen igual; cambió solo la tabla de abajo",
                "Cinco columnas en lugar de diez: el nombre completo con su categoría y su área abajo, la vida útil con lo que le queda («le queda 1 año» o, en gris, «cumplida en feb 2024») y el costo con el día en que se compró",
                "Los importes van a la derecha, para que los pesos queden uno bajo otro; «Depreciado», con una barra guinda y su porcentaje",
                "La tabla llena la ventana: al bajar con la rueda, primero sube la página y luego corren los renglones. «960 bienes» va junto al buscador y las columnas están en el ⋮"),
                "Abrir Depreciación", ir("depreciacion")));
        return new Guia("listas-dibujos", "Bienes y las listas, con dibujos",
            "La foto de cada bien, pestañas con lo que falta y cada lista más clara", "mdi2s-shape-outline", p);
    }

    /** What Novedades told of 1.0.40 (moved here in 1.0.42, 4-dic-2026: «que el tutorial cubra todo»). */
    private static Guia prestamosEncargadosYActas() {
        List<Paso> p = new ArrayList<>();
            // 2-dic-2026: Préstamos and Comodatos, never used yet (0 of each), checked with the real inventory.
            p.add(probar(paso("mdi2s-swap-horizontal", GUINDA, GUINDA_D, "Prestar varios a la vez", "prestamos", "#btnNuevo",
                "En Bienes selecciona los bienes y clic derecho › «Prestar a otra área…» (o Préstamos › «Nuevo préstamo»): van todos juntos, un folio para cada uno y un solo PDF para firmar",
                "El bien se encuentra por su código, su número anterior («STM-02»), su serie o quien lo tiene; con Enter se marca y sigues con el siguiente",
                "Lo que no se puede (ya prestado, en comodato, o que ya es del área que recibe) lo dice en la lista antes de guardar, sin perder lo escrito; quién lo recibe sale de los nombres que ya conoce SIBIM",
                "Abajo: «Ampliar plazo» (una semana, dos o un mes más) y «Registrar devolución», también de varios a la vez; todo se deshace desde el aviso",
                "Comodatos igual («Dar en comodato…»), con «Concluir», «Ampliar plazo» y «Rescindir» a la vista (antes solo con clic derecho); la entidad que ya tuvo uno trae su contacto",
                "Los buscadores de Préstamos, Comodatos, Bajas y Actas encuentran sin acentos («tesoreria») y por número anterior o serie"),
                "Probarlo ahora", ir("prestamos")));
            // 2-dic-2026: an asesor técnico resigned; two people of his área keep his bienes until somebody arrives.
            p.add(probar(paso("mdi2c-clock-outline", GUINDA, GUINDA_D, "En lo que llega la persona nueva", "resguardos", "#btnMasResguardos",
                "Si alguien se va y otra persona guarda sus bienes mientras llega quien ocupe el puesto, marca «Temporal»: al «Pasar a otra persona» o al «Cambiar de persona» trae la casilla",
                "Van en un resguardo aparte a su nombre como «ENCARGADO (el cargo de quien se fue)»: lo suyo no se junta ni se toca",
                "Si ya se habían juntado: abre el resguardo, selecciona los bienes de quien se fue (Ctrl + clic para varios) y pulsa «Temporal…»; SIBIM propone de quién eran y los separa",
                "En Inicio › Por hacer sale cuántos esperan; cuando llegue la persona nueva: Resguardos › Más › «Bienes temporales…» › «Pasar a quien llegó…», y se deshace desde el aviso"),
                "Ver los temporales", abrir("resguardos", "temporales")));
            // 2-dic-2026: the acta of whoever leaves, after the asesor técnico of Presidencia.
            p.add(probar(paso("mdi2f-file-swap-outline", GUINDA, GUINDA_D, "Acta de entrega de quien se va", "actas", "#btnNueva",
                "Actas › «Nueva acta» › «De una persona»: escribe quién se va y quién recibe; antes de generarla dice cuántos bienes entrega y de qué áreas",
                "Con «Pasar sus resguardos», sus resguardos pasan a quien recibe en el mismo paso; con «Temporal», como ENCARGADO, aparte de lo suyo",
                "El acta guarda los bienes como estaban ese día: si la reimprimes meses después dice lo que se entregó, con el resguardo de cada uno y las firmas",
                "También desde la persona (doble clic en su nombre) › «Acta de entrega»; y «De un área» cuando cambia su titular (lo pone en Configuración)"),
                "Probarlo ahora", ir("actas")));
            // 2-dic-2026 (11:30): asked by Patrimonio.
            p.add(paso("mdi2f-file-image-outline", GUINDA, GUINDA_D, "Resguardo con fotografías, cilindraje y borrar un error", "resguardos", null,
                "Resguardos › abre un resguardo › «PDF» › «Resguardo con fotografías»: el mismo resguardo, con la foto de cada bien y las firmas de quien entrega y quien recibe",
                "Los vehículos tienen «Cilindraje» en su formulario (Vehículos); sale en la hoja de su resguardo, que antes lo dejaba en blanco",
                "Un bien que registraste por error: en Bienes, clic derecho › «Borrar (lo registré por error)…». Solo Recursos Materiales y Patrimonio, y sin importar cuándo se registró; si estaba en un resguardo sale de él con nota y su historial se va con él. Uno que sí existió y ya no está se da de baja",
                "Pasar todo lo de una persona a otra en su área: abre a la persona (doble clic en su nombre) › «Pasar a otra persona», o en Resguardos › Más › «Pasar a otra persona»",
                "El comprobante de préstamo, el comodato, la hoja de cambio de resguardante y el conteo físico tienen la cara del resguardo: logo, folio con su QR, la foto de cada bien y las firmas juntas"));
            // 1-dic-2026 (afternoon and night): the way in, and the screens with what matters.
            p.add(paso("mdi2v-view-dashboard-outline", GUINDA, GUINDA_D, "De abrir a trabajar, todo seguido", "dashboard", null,
                "Al abrir, el logo se dibuja y palomea Conexión, Datos y Listo; el mismo fondo se vuelve el panel para entrar, y al entrar te saluda y se vuelve la banda de Inicio",
                "Inicio dice cómo va el inventario en anillos que se llenan (costo, fecha, vida útil, foto, resguardo y etiqueta): un clic lleva a completar lo que falta",
                "Mientras carga una pantalla sale la forma de lo que viene, en rosa; Bienes empieza por lo último que se tocó y bajo cada nombre dice su marca, modelo y serie",
                "Configuración va por secciones, a la izquierda; las pantallas vacías traen su dibujo y el botón de lo que sigue"));
        return new Guia("prestamos-actas", "Préstamos, encargados y actas",
            "Prestar varios, quién guarda lo de quien se fue y su acta de entrega", "mdi2f-file-swap-outline", p);
    }

    /** What Novedades told of 1.0.38 and 1.0.39 (2-dic-2026: «lo que ya esté viejo, en un tutorial nuevo»). */
    private static Guia fotosFacturasYDatos() {
        List<Paso> p = new ArrayList<>();
            // 1.0.38 went to one PC only (1-dic-2026), and Windows doesn't install the same version again.
            p.add(probar(paso("mdi2c-check-decagram", VERDE, VERDE_D, "Lo seguro, de una vez", "productos", "#btnMasBienes",
                "Inicio › Por hacer › «cambios que SIBIM hace sin dudas» (y Bienes › Más › «Lo seguro, de una vez…»): en una ventana, lo que ya tiene su factura, las facturas escritas igual («CFDI905» queda «CFDI 905»), el folio fiscal a su lugar, MUEBLE a lo que no es vehículo, el 15 % de valor residual y el color que dice su nombre",
                "Cada uno dice a cuántos bienes y trae un ejemplo; «Ver cuáles» enseña la lista. Quita la marca a lo que no quieras y pulsa «Aplicar lo marcado»",
                "Cada arreglo hecho tiene su «Deshacer»; el valor residual solo va a las categorías donde ya se usa el 15 % (las demás, en Bienes › Más › «Valor residual»)",
                "Por eso en Por hacer ya no salen por separado «Copiar datos», «Poner MUEBLE», «Poner el 15 %», «Pasarlo a su lugar» ni «Tomar el color»"),
                "Revisarlos", abrir("productos", "seguro")));
            p.add(probar(paso("mdi2r-receipt", GUINDA, GUINDA_D, "Completar por factura", "productos", "#btnMasBienes",
                "Bienes › Más › «Completar por factura»: cada renglón es una factura con todos sus bienes («Factura 1215 · 54 bienes»)",
                "Escribes el proveedor, la fecha y el folio fiscal una vez y se ponen a los bienes de la factura que no los tienen; Enter guarda y pasa a la siguiente",
                "«Leer su PDF o XML…» los llena desde la factura y dice su total; si el archivo es de otra factura, lo dice y no lo usa",
                "Lo que ya tienen otros bienes de la factura viene escrito; también está en Completar datos («Por factura») y en Inicio › Por hacer. Cada factura se deshace desde su aviso"),
                "Abrir Completar por factura", abrir("productos", "porfactura")));
            p.add(probar(paso("mdi2c-camera-burst", GUINDA, GUINDA_D, "Las fotos de una carpeta", "productos", "#btnMasBienes",
                "Bienes › Más › «Fotos de una carpeta…»: eliges la carpeta donde copiaste las fotos del teléfono (SIBIM la recuerda)",
                "A la izquierda, los bienes del área en el orden de la visita (primero los que no tienen foto); a la derecha, las fotos en el orden en que se tomaron; en medio, la foto grande para leer su etiqueta",
                "Un clic (o Espacio) marca la foto para el bien, o varias, como las de una patrulla. Enter la guarda como su foto principal y pasa al siguiente bien, con la siguiente foto ya marcada",
                "← → cambian de foto y ↑ ↓ de bien; si el bien ya tenía foto, «Quitar las fotos que ya tiene» la reemplaza. Cada bien se deshace desde su aviso"),
                "Abrir Fotos de una carpeta", abrir("productos", "fotoscarpeta")));
            p.add(probar(paso("mdi2b-barcode", GUINDA, GUINDA_D, "La foto, junto a su serie", "productos", "#btnMasBienes",
                "En «Fotos de una carpeta», el buscador también encuentra por la serie que trae la foto (la grabada en unas esposas, la de la etiqueta de un chaleco) y por el nombre escrito en la caja",
                "Cada bien de la lista y la foto grande dicen su serie y su resguardante, para compararlos con lo que se lee en la foto",
                "En el formulario, un clic en una foto la abre en grande con la serie, la marca y el resguardante del bien abajo; un clic en la foto la enseña a su tamaño real, para leer una serie pequeña",
                "Si la foto es de otro bien (la etiqueta de otro chaleco), «No es de este bien: quitarla»; se quita al guardar el bien, y «Cancelar» la deja"),
                "Abrir Fotos de una carpeta", abrir("productos", "fotoscarpeta")));
            p.add(paso("mdi2d-delete-clock-outline", DORADO, DORADO_D, "Candidatos a baja", "reportes", "#listaListados .report-row",
                "Reportes › «Candidatos a baja» (PDF o Excel): los bienes en estado MALO o DEFICIENTE, área por área y los más viejos primero",
                "Cada uno con su número anterior, resguardante, fecha de adquisición, años de uso, costo y valor en libros; arriba, cuántos son y cuánto suman",
                "Sirve para preparar las bajas con cada área; la baja sigue siendo la solicitud y el dictamen, en Bajas"));
            p.add(paso("mdi2c-camera-outline", VERDE, VERDE_D, "La lista para tomar las fotos", "reportes", "#listaListados .report-row",
                "Reportes › «Bienes sin foto, para tomarlas» (también en «Fotos de una carpeta»): una hoja por área, en el orden de su ubicación, con su número anterior —el que trae pegado— y una casilla",
                "Tómalas en ese orden: en «Fotos de una carpeta» los bienes salen igual y cada foto se propone para el que sigue",
                "Inicio › Por hacer › «bienes sin foto» abre «Fotos de una carpeta»"));
            p.add(paso("mdi2c-camera-plus-outline", DORADO, DORADO_D, "La foto nueva, la principal", "productos", "#btnEditar",
                "En el formulario, la foto que agregas queda primero: es la principal, la que sale en la tabla y en los formatos; la que tenía sigue ahí hasta que la quites",
                "La ventana para elegirla abre en la carpeta de la última foto, también en Completar datos › Sin foto",
                "La carpeta de las facturas también se recuerda, aunque cierres SIBIM: «Leer la factura», «Leer las facturas de una carpeta» y «Completar por factura» abren ahí",
                "Los números llevan su coma en todas partes: «1,693 bienes» (antes, en algunos avisos, «1693 bienes»)",
                "Un costo de $1.00 (escrito para no dejarlo vacío) cuenta como «sin precio»: sale en Completar datos › Sin precio, y el formulario pregunta antes de guardar uno así",
                "Al cambiarle el nombre a un bien, si respondes «Solo a …» cuando ofrece el nombre nuevo a los que se llamaban igual, ya no vuelve a preguntar por ese mismo cambio en esta PC (antes salía cada vez, por ejemplo con cada par de esposas)",
                "Inicio ya no se queda quieto unos segundos mientras calcula Por hacer"));
            p.add(probar(paso("mdi2f-format-list-checks", GUINDA, GUINDA_D, "Completar por grupos", "productos", "#btnMasBienes",
                "Bienes › Más › «Completar por grupos (mismo nombre)»: cada renglón es un nombre con todos sus bienes («ESPOSAS SEMIRIGIDAS (MANO) · 71 bienes»)",
                "Escribes la vida útil, el color y el tipo una sola vez y se ponen a los bienes del grupo que no los tienen; Enter guarda y pasa al siguiente grupo",
                "Ya viene escrito lo que SIBIM sabe, y abajo dice de dónde salió: lo que tienen los otros bienes con ese nombre, el color que dice su nombre y MUEBLE por su clave CONAC. La vida útil solo viene escrita si los otros del mismo nombre ya la tienen",
                "Se filtra por área o por lo que les falta; también está en Completar datos («Por grupos») y en Inicio › Por hacer. Cada guardado se deshace desde su aviso"),
                "Abrir Completar por grupos", abrir("productos", "grupos")));
            p.add(probar(paso("mdi2p-palette-outline", VERDE, VERDE_D, "El color que ya dice su nombre", "productos", "#btnMasBienes",
                "Bienes › Más › «Lo seguro, de una vez…» (y en Inicio › Por hacer): los bienes sin color que lo dicen en su nombre o su descripción («SILLA PLEGADIZA DE COLOR VERDE LIMÓN»)",
                "Ves cada bien con su color antes de guardar; quitas o cambias el que no sea, y se deshace desde el aviso",
                "Ahora también lee «COLOR MADERA», «COLOR PERAL» y «COLOR MIEL»"),
                "Revisar los colores", abrir("productos", "colores")));
            // 27 to 29-nov-2026: one póliza on 29 vehicles and the descripción of 39 bienes, one by one.
            p.add(paso("mdi2c-car-info", VERDE, VERDE_D, "Los datos de cada vehículo, en su campo", "productos", "#btnEditar",
                "En el formulario, paso «Patrimonio» › «Vehículos»: placas, estatus, tarjeta de circulación, seguro, tenencia y verificación tienen su campo. Antes iban dentro de la descripción, y se perdían al escribirla otra vez",
                "Reportes › «Situación de los vehículos» los lee de ahí; con el número de la tarjeta o de la póliza ya cuenta como «Sí»",
                "Los formatos (anexo V.4, entrega-recepción y el resguardo del inventario) y la ficha que abre el QR ya no dicen los papeles en la descripción; las placas y el estatus, sí",
                "La ficha que abre el QR tampoco lleva los números de motor, tarjeta y póliza: la puede abrir cualquiera que escanee la etiqueta. La ficha técnica de SIBIM, sí",
                "La misma póliza a varios: selecciona los vehículos en Bienes, «Cambiar datos» y abajo, en «Vehículos», la póliza, el estatus, el seguro, la tenencia y la verificación",
                "En «Cambiar datos» también está «Descripción › Agregar»: el texto va después de lo que ya dice cada bien, sin borrar su número anterior"));
            p.add(paso("mdi2r-receipt", DORADO, DORADO_D, "Las facturas, escritas igual", "productos", "#btnEditar",
                "Al escribir la factura, la serie y el número se separan solos: «A667» queda «A 667», como viene en su XML",
                "Las que ya estaban juntas se arreglan en Bienes › Más › «Lo seguro, de una vez…», con «Ver cuáles» y «Deshacer»",
                "Lo que no lleva ningún número («NO HAY DOCUMENTOS», «DONACION») ya no junta bienes como si fueran una sola compra, aunque esté mal escrito",
                "No se tocan las que son una sola clave («N00099», «F-PRU-000001») ni los folios fiscales; el buscador las encuentra de las dos formas"));
            // 30-nov-2026: 2 of 4 costos without the IVA of their factura; 31 new bienes, none in a resguardo.
            p.add(paso("mdi2c-comment-question-outline", VERDE, VERDE_D, "Pregunta antes de guardar", "productos", "#btnEditar",
                "Si el costo es el de los demás de su factura sin el IVA (o es otro), al guardar te lo dice: pones el de ellos o lo dejas como lo escribiste; el valor residual del 15 % se ajusta solo",
                "«Costos distintos en la misma compra» también encuentra el que no trae el IVA aunque su nombre cambie una palabra",
                "Si quien tiene el bien ya tiene un resguardo en esa área, al guardar te pregunta si lo agregas; se deshace desde el aviso, y luego se imprime otra vez para firma",
                "Resguardos › Más › «Resguardos en lote» › «Con bienes sueltos»: entran al resguardo que su persona ya tiene en esa área, en vez de hacerle otro; si no lo quieres así, quita la casilla. Los vehículos llevan el suyo aparte"));
        // 9-dic-2026: 1.0.50; in Novedades until 1.0.63.
        p.add(probar(claveSiacor(true), "Abrir Bienes", ir("productos")));
        return new Guia("fotos-facturas", "Fotos, facturas y datos de una vez", "Completar muchos bienes sin abrirlos uno por uno", "mdi2c-camera-burst", p);
    }

    private static Guia pantallasMasClaras() {
        List<Paso> p = new ArrayList<>();
            // In the Novedades until 1.0.65.
            p.add(probar(conexionDeLaPc(), "Abrir «Conexión de esta PC»", abrir("configuracion", "conexion")));
            p.add(probar(equiposYErrores(), "Abrir «Equipos por cuenta»", abrir("configuracion", "equipos")));
            // In the Novedades until 1.0.66 and 1.0.67.
            p.add(probar(sinEntregaFisica(), "Abrir «Por recibir»", porRecibir()));
            p.add(probar(fichaPorSecciones(true), "Abrir Bienes", ir("productos")));
            // In the Novedades until 1.0.69.
            p.add(probar(conOSinSiacor(), "Abrir Bienes", ir("productos")));
            p.add(probar(avisarALasAreas(), "Abrir el Organigrama", abrir("organigrama", "avance")));
            p.add(probar(facturasConSuPdf(), "Leer las facturas", abrir("productos", "facturascarpeta")));
            // In the Novedades until 1.0.68.
            p.add(probar(contestarAlActualizar(true), "Abrir el Organigrama", ir("organigrama")));
            p.add(probar(inicioYAlertas(true), "Abrir Alertas", ir("alertas")));
            // In the Novedades until 1.0.61 («los PDF, algunos se pierden: la parte de Ixmiquilpan»).
            p.add(pdfSinFotos());
            p.add(probar(logoEnLosPdf(true), "Abrir Reportes", ir("reportes")));
            p.add(cuandoVuelveElInternet());
            // 1-dic-2026: the windows and the PDF no round had looked at.
            p.add(paso("mdi2e-eye-settings-outline", GUINDA, GUINDA_D, "El detalle, más claro", "depreciacion", "#table",
                "El historial de un bien dice «Actualización», «Cambio de precio» y qué cambió; una transferencia, de qué número a cuál. El detalle de un movimiento es el mismo en Movimientos y en Inicio",
                "Depreciación cabe en una laptop con su valor actual a la vista: la barra lleva su porcentaje, y lo demás está en el menú de columnas (⋮). Inicio dice el valor con sus centavos",
                "«Equipos por cuenta», «Último acceso» y «Errores de los equipos» dicen la hora de aquí (salían con seis horas de más), y en ámbar la computadora con una versión anterior",
                "«Comparar» enseña los textos completos; al editar una categoría sale marcado su color y su ícono se elige solo, por su nombre",
                "El menú de la izquierda siempre enseña la pantalla en la que estás, y el número de «Alertas» va en su renglón. La letra de estas guías ya no sale borrosa y el marco rodea bien cada botón",
                "Los PDF: el de Auditoría con sus palabras y «de X a Y», el del Organigrama en orden y con un tercio menos de hojas, renglones que ya no se cortan entre hojas y el logo más grande"));
            p.add(paso("mdi2v-view-list-outline", VERDE, VERDE_D, "Más ordenado", "productos", "#btnMasBienes",
                "Bienes › Más va por secciones: «Completar y corregir, con la factura», «Lo escrito de varias formas» y «Repetidos»",
                "En Inicio › Por hacer, cada columna enseña sus 4 primeras tareas y «Ver 5 más» las demás; SIBIM recuerda si la dejaste abierta",
                "Las categorías se leen cortas en la tabla de Bienes, en Inicio y en Depreciación («Cómputo», «Defensa», «Cámaras»); el nombre CONAC completo, al pasar el mouse y en los formatos"));
            p.add(paso("mdi2s-swap-vertical", GUINDA, GUINDA_D, "Movimientos y Depreciación, a la vista", "movimientos", "#table",
                "Movimientos: «Cuándo» dice «13 nov 14:40» y se ordena por fecha (como texto, el 31 de octubre quedaba arriba del 13 de noviembre); el motivo va al final con el espacio que sobra, y el estado es su ícono (su palabra al pasar el mouse)",
                "Depreciación: la distribución y la proyección van lado a lado, y la tabla de bienes se ve sin bajar; la gráfica dice «$30 M»",
                "Dice «1 año», «1 mes» y «1 día» (antes «1 años») en Depreciación, la ficha del bien, su PDF y las garantías de Alertas",
                "El buscador de Resguardos dice entero lo que busca: «Persona, folio o código…» (el área está en su filtro)",
                "Con «Texto: Grande» o «Extra», las columnas de las tablas crecen con la letra: las etiquetas («Transferencia») y las fechas ya no se cortan, y si los títulos no caben la tabla se recorre de lado"));
            // 27-nov-2026: «los QR no muestran la información de manera correcta, se ve sin diseño».
            p.add(paso("mdi2q-qrcode-scan", GUINDA, GUINDA_D, "Los QR, hechos para el teléfono", "productos", "#btnEtiqueta",
                "El QR de las etiquetas abre en el teléfono una ficha de su ancho (antes, la hoja tamaño carta que había que agrandar): número, nombre, la foto grande, dónde está y quién lo tiene",
                "Solo salen los datos que el bien tiene, sin «—» por cada uno vacío, y abajo a quién avisar si no está donde dice o está dañado",
                "Las fichas ya publicadas se renuevan solas, una vez, la primera vez que Patrimonio abre esta versión",
                "El QR chico de la etiqueta oficial dice «Resguardante:» y «Adquirido:» completos (antes «Resg:» y «Adq:»)",
                "«Imprimir etiquetas QR (PDF)»: todas del mismo tamaño, veinte por hoja carta con línea punteada para recortar, el número grande en guinda y el QR igual en todas (antes cada una medía lo que su texto pedía)",
                "La ventana del QR (botón «QR» o el QR de la ficha) se ve como la etiqueta: el número grande, el nombre completo y su área"));
            // 27-nov-2026: «mejora en UX, UI y diseño para que se vea mejor».
            p.add(paso("mdi2e-eye-check-outline", GUINDA, GUINDA_D, "Se ve mejor", "productos", "#table",
                "En las fotos del formulario, la × para quitar una ya se ve (era un círculo blanco vacío); la principal dice «Principal» en guinda y las demás traen «Hacer principal»",
                "Las subáreas se distinguen aunque no quepan en la columna: «S. Pública — C-2» y «Armamento» en vez de «Seguridad Pública ...» en todas; el nombre completo, al pasar el mouse",
                "La campana de abajo enseña su número en la esquina, sin taparla",
                "Los números de Inicio, de Completar datos y del pie de las tablas llevan su coma: «2,968 resultados»",
                "La ficha del bien (doble clic en Bienes) ya no corta los textos largos, como la ubicación, y su nombre usa todo el ancho",
                "En «Fotos de una carpeta» el nombre de cada bien se lee entero, bajo su número"));
            p.add(paso("mdi2a-arrow-expand-horizontal", VERDE, VERDE_D, "Más espacio donde hacía falta", "movimientos", "#table",
                "Al transferir, las tarjetas de las áreas van de tres en tres en una laptop (antes de dos, con un tercio vacío): se encuentra el área sin bajar tanto",
                "En Movimientos el bien tiene más espacio y «Quién» menos (su nombre completo, al pasar el mouse); las columnas de esa tabla vuelven a como vienen",
                "En Préstamos y Comodatos, con el resumen abierto en una laptop, la barra de abajo ya no se sale de la pantalla",
                "Abajo del menú tu nombre se lee completo, en dos renglones, y con «Texto: Grande» el botón «‹» para plegar el menú ya no queda cortado",
                "Con «Texto: Extra»: «Entrega-recepción» cabe en el menú, el título de cada pantalla se lee entero (sus botones pasan a solo ícono antes de cortarlo) y en Movimientos se leen los números de cada transferencia",
                "La Auditoría dice «fotos (1 → 2)» cuando se agrega una foto y la principal no cambia (antes: «Se guardó sin cambios»)"));
            p.add(paso("mdi2w-window-restore", GUINDA, GUINDA_D, "Las ventanas, más claras", null, null,
                "Un botón que espera a que elijas algo se lee: es gris con su texto (antes, blanco sobre rosa pálido)",
                "Las casillas marcadas son guinda en todas las ventanas, y los cuadros de texto grandes ya no llevan otro cuadro gris adentro",
                "«Bienes por recibir», las solicitudes y «Errores de los equipos» ya no van pegados a la orilla; préstamos, comodatos y el acta de entrega llevan el mismo encabezado que las demás",
                "«Comparar» dice el número de cada bien (dos iguales se llaman igual), y el Panel ejecutivo lo pone antes del nombre",
                "«Dar de baja» dice de qué bien se trata en un renglón, y sus botones dicen lo que hacen",
                "«Unir lo escrito de dos formas» da el espacio a los nombres, que salían cortados"));
            // 30-nov-2026: the screens at 1366 and 1920, the notices, the menus and the forms.
            p.add(paso("mdi2v-view-dashboard-outline", VERDE, VERDE_D, "Todo más parejo", "categorias", "#table",
                "El botón «Deshacer» de los avisos ya se ve (era blanco sobre verde claro); Ctrl + Z sigue haciendo lo mismo",
                "Las tarjetas de resumen y las acciones rápidas miden lo mismo, con sus cifras a la misma altura, y el título de cada columna empieza donde su columna",
                "En una pantalla grande, el espacio que sobra es para los nombres y las descripciones; antes se repartía igual y salían cortados",
                "Las listas de los filtros dicen completo el nombre del área y de la persona, y las categorías llevan su ícono (antes decían «Truck», «Zap»…)",
                "En los formularios, las listas y las fechas miden lo mismo que los demás campos",
                "Bienes › «Más» cabe entero en una laptop, y los atajos (F1) van en una sola columna"));
            // 4-dic-2026 (tarde): 1.0.42, told in Novedades until 1.0.50.
            // 4-dic-2026 (tarde): 1.0.42.
            p.add(paso("mdi2p-palette-outline", GUINDA, GUINDA_D, "Sin rayas de color a los lados", "dashboard", null,
                "Los encabezados, los filtros y las cajas ya no llevan la raya guinda a la izquierda: un borde gris fino alrededor, igual en todas las pantallas",
                "En Inicio los títulos (Por hacer, Acciones rápidas, Resumen…) van solos y el aviso de arriba lleva un borde fino; en el Organigrama, cada dirección dentro de su secretaría también",
                "La fila que eliges en una tabla se marca solo con su fondo rosa: su foto y su texto ya no se recorren",
                "Los avisos que salen solos (guardado, error…) llevan un borde fino de su color, y las pastillas de advertencia y peligro, solo su color",
                "Solo el menú de la izquierda conserva su raya: marca la pantalla en la que estás"));
            p.add(probar(paso("mdi2v-view-column-outline", GUINDA, GUINDA_D, "El tablero de Préstamos, con sus colores", "prestamos", "#btnKanban",
                "Préstamos › «Vista Kanban»: cada columna trae su ícono en un circulito de su color (Prestados en verde, Vencidos en ámbar y Devueltos en guinda) y su número en una pastilla",
                "Una columna vacía enseña su ícono en el mismo color",
                "«Ver como tabla», para regresar a la lista, ya trae su ícono (salía sin él)"),
                "Abrir Préstamos", ir("prestamos")));
            p.add(probar(paso("mdi2b-barcode", GUINDA, GUINDA_D, "La serie en el Inventario por Área", "reportes", null,
                "Reportes › «Inventario por área»: una columna «Serie» después del número de cada bien; «—» cuando no la tiene",
                "Con ella se encuentra el bien al revisarlo en físico, aunque haya varios iguales",
                "El Inventario General y el General por Área usan la misma hoja: también la llevan"),
                "Abrir Reportes", ir("reportes")));
            p.add(paso("mdi2d-download-box-outline", VERDE, VERDE_D, "El instalador, en español", null, null,
                "Cuando una computadora se actualiza, el instalador dice «Actualizar SIBIM» y que lo capturado no se pierde; antes decía «instalar» y tenía textos en inglés",
                "Si SIBIM ya está en esa carpeta lo dice como lo normal al actualizar, con «Siguiente» para seguir",
                "Al terminar dice qué versión quedó y trae marcado «Abrir SIBIM ahora»",
                "Si se repara o se quita, también lo dice con sus palabras; los colores y el logo son los de SIBIM"));
        return new Guia("pantallas-claras", "Pantallas más claras", "Cómo se ven ahora Bienes, Movimientos, los QR y las ventanas", "mdi2e-eye-check-outline", p);
    }

    private static List<Paso> deVersionesAnterioresPersonas() {
        List<Paso> p = new ArrayList<>();
            // 1-dic-2026: «que se haga el resguardo de una sola cosa, rápido», asked by the people of the áreas.
            p.add(paso("mdi2a-account-switch-outline", GUINDA, GUINDA_D, "Cambiar de persona, una sola cosa", "productos", "#btnCambiarPersona",
                "En Bienes selecciona la silla y pulsa «Persona» (o clic derecho › «Cambiar de persona»): escribe el nombre y Enter. Sale de un resguardo y entra al otro, con su mismo número; si la persona no tiene, se le hace uno. También está en la ficha del bien («Cambiar») y en el detalle de un resguardo",
                "«Intercambiar con otro bien»: si se cambiaron las sillas, escribe el número de la otra y cada una pasa con la otra persona, en un paso",
                "Antes de aceptar dice qué pasa con cada resguardo; después, se deshace desde el aviso. Paso por paso, en la guía «Cambiar un bien de persona» (F2)",
                "Para firma eliges: solo la hoja «Cambio de resguardante» (una por cambio, se anexa a los resguardos), los resguardos completos, las dos o nada por ahora",
                "Se movió toda la oficina: Resguardos › Más › «Reacomodo de un área…». Marcas los bienes, das clic en quien se los queda y guardas todo junto",
                "Con varios seleccionados, «Cambiar de persona» ya funciona aunque estén en un resguardo firmado (antes no dejaba); y en esa barra «Etiquetas» ya se lee"));
            // 30-nov-2026: «Corregir nombre» used to change who holds the bienes joined three people.
            p.add(probar(paso("mdi2a-account-switch-outline", GUINDA, GUINDA_D, "¿La misma persona, u otra?", "reportes", "#listaListados .report-row",
                "«Corregir nombre» es para arreglar cómo está escrito el nombre de una persona. Si el nombre que escribes es de otra que ya está, o no se parece, SIBIM lo pregunta antes: juntar a dos personas revuelve sus bienes",
                "Si los bienes los tiene ahora otra persona, «Pasar a otra persona» (junto a «Corregir nombre» en la ficha de la persona, y en Resguardos › Más): sus resguardos se cancelan como se firmaron y se hace uno nuevo, para firma de quien recibe",
                "Pasa lo que tiene en todas sus áreas, una por una, y al final pregunta por los bienes que tenga sin resguardo",
                "Si de verdad juntas a dos, la Auditoría guarda los números y los folios que eran de cada una"),
                "Abrir el reporte", abrir("reportes", "resguardante")));
        return p;
    }

    /** A guide's own steps and then the ones it took from Novedades. */
    private static List<Paso> mas(List<Paso> propios, List<Paso> deAntes) {
        List<Paso> todos = new ArrayList<>(propios);
        todos.addAll(deAntes);
        return todos;
    }
    /** Steps that were in Novedades (1.0.27 to 1.0.35); in their guide since 1.0.36 (18-nov-2026:
     *  «pon todo en novedades y lo viejo ponlo en modos normales en el tutorial»). */
    private static List<Paso> deVersionesAnterioresVarios() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.37 (in every PC by 24-nov-2026); here since 1.0.38.
            p.add(paso("mdi2c-cursor-default-click-outline", GUINDA, GUINDA_D, "Menos tecleo en el formulario", "productos", "#btnEditar",
                "Al editar un bien, el formulario abre en el paso donde guardaste el anterior (casi siempre «Patrimonio»)",
                "Con el color vacío, si el nombre o la descripción del bien lo dicen, abajo aparece «Su nombre dice: NEGRO»: un clic lo pone",
                "Con la vida útil vacía, abajo dice la que tiene la mayoría de los bienes de su clave CONAC («Como la mayoría de su clave CONAC: 5 años»): un clic la pone",
                "Si «N° Factura» tiene el folio fiscal y «Folio fiscal» está vacío, abajo dice «Es el folio fiscal: pasarlo a «Folio fiscal»»: un clic",
                "Para todos los folios de una vez: Bienes › Más › «Folio fiscal a su lugar»"));
            p.add(paso("mdi2f-file-code-outline", GUINDA, GUINDA_D, "El folio fiscal, sin teclearlo", "productos", "#btnEditar",
                "Bajo el folio fiscal, «Leer la factura (XML o PDF)…»: eliges el XML y se llenan el folio fiscal, el número de factura, la fecha, el proveedor y el costo por pieza con su IVA",
                "Solo llena lo que está vacío (un folio mal escrito sí lo cambia por el del XML) y dice abajo qué puso y qué dejó como estaba",
                "Si la factura trae varios conceptos, toma el que se llama como el bien o te pregunta cuál es",
                "Al escribir el folio a mano, la O se vuelve 0 y la I o la L se vuelven 1, y el aviso dice en qué grupo falta o sobra un carácter",
                "Al guardar un folio mal escrito, pregunta si lo corriges o lo guardas así"));
            p.add(paso("mdi2c-content-copy", VERDE, VERDE_D, "Copiar lo del bien anterior", "productos", "#btnEditar",
                "Al abrir el siguiente bien de una misma factura, junto a «Compra» dice «Copiar de TES/24: factura, folio fiscal, proveedor…»",
                "Un clic (o Ctrl+D) llena esos datos con los del bien que guardaste antes: factura, folio fiscal, proveedor, fecha, color, tipo y vida útil",
                "Solo llena lo que está vacío; lo que ya tiene el bien no se toca",
                "Si no era de la misma compra, «Quitar lo copiado» lo deja como estaba",
                "Va muy bien con Ctrl+Shift+S, que guarda y abre el siguiente"));
            p.add(paso("mdi2f-form-select", GUINDA, GUINDA_D, "El formulario, en el orden de la factura", "productos", "#btnNuevoBien",
                "En «Datos Patrimoniales», arriba va la compra: factura, folio fiscal, proveedor, fecha, costo (con su IVA), vida útil y valor residual",
                "Luego el bien (color, tipo, marca, modelo, serie), dónde está, su mantenimiento y los datos de vehículo",
                "La segunda pestaña se llama «Cantidad y garantía»: el costo ya no está ahí"));
            p.add(paso("mdi2a-alert-outline", DORADO, DORADO_D, "¿Ya está registrado?", "productos", "#btnNuevoBien",
                "Al guardar un bien, SIBIM avisa si su serie ya la tiene otro bien, o si hace un momento se registró uno igual",
                "Tú decides: si es otro, se guarda; si es el mismo, regresas al formulario"));
            p.add(paso("mdi2c-cash-plus", VERDE, VERDE_D, "Menos tecleo", "productos", "#btnEditar",
                "Debajo del costo de un bien, «Sumarle el IVA (16 %)» hace la cuenta y la escribe; se usa una sola vez por costo",
                "Al abrir SIBIM, tu usuario ya está escrito: solo pones la contraseña"));
        return p;
    }

    /** Steps that were in Novedades (1.0.27 to 1.0.35); in their guide since 1.0.36 (18-nov-2026:
     *  «pon todo en novedades y lo viejo ponlo en modos normales en el tutorial»). */
    private static List<Paso> deVersionesAnterioresCompletar() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.37 (in every PC by 24-nov-2026); here since 1.0.38.
            p.add(probar(paso("mdi2c-cash-check", VERDE, VERDE_D, "El valor residual y el costo de su compra", "productos", "#btnMasBienes",
                "Al poner el costo, el valor residual se escribe solo con el 15 % (como 285 de los 295 que ya lo tienen); si es otro, escríbelo encima",
                "Si le sumas el IVA al costo, el valor residual del 15 % se recalcula; uno distinto que escribiste no se toca",
                "Bienes › Más › «Valor residual: el 15 % del costo»: a todos los que tienen costo y el residual en $0, por categoría; antes ves cuánto cambia el valor en libros, y se deshace desde el aviso",
                "Bienes › Más › «Costos distintos en la misma compra»: bienes iguales de una factura con otro costo; donde a unos les falta el IVA ya va marcado, y los demás los revisas con la factura",
                "Bienes › Más › «Vida útil distinta en bienes iguales»: eliges cuántos años deben tener todos los del mismo nombre, o «Están bien así» y no se vuelve a preguntar"),
                "Ver el valor residual", abrir("productos", "residual")));
            p.add(paso("mdi2f-file-document-multiple-outline", GUINDA, GUINDA_D, "Las facturas en PDF", "productos", "#btnMasBienes",
                "En el formulario, bajo el folio fiscal, «Leer la factura (XML o PDF)…» también lee el PDF: pone el folio fiscal, la fecha y el proveedor que falten",
                "Del PDF no se lee el costo de cada pieza: lo escribes tú, y abajo dice el total de la factura para compararlo",
                "Bienes › Más › «Leer las facturas de una carpeta…»: eliges la carpeta con los PDF (o XML) y cada factura se junta con sus bienes por el folio fiscal; un folio que quedó solo con su final («5BA08») se completa",
                "Antes de guardar ves cada factura con lo que llena; si el proveedor no se leyó o salió mal, lo escribes ahí. Solo llena lo vacío y se deshace desde el aviso",
                "También guarda el PDF de cada factura en todos sus bienes, de una sola vez; después se abre desde la ficha del bien",
                "Un PDF escaneado (una foto de la factura) no tiene texto y no se puede leer: la lista lo dice"));
            p.add(probar(paso("mdi2c-calendar-check-outline", DORADO, DORADO_D, "La vida útil, con el criterio del municipio", "productos", "#btnMasBienes",
                "SIBIM propone la vida útil que tiene la mayoría de los bienes de cada clave CONAC: muebles 5 años, cómputo 3, vehículos 5, defensa 10",
                "La tabla CONAC (muebles 10) solo se usa donde no hay una mayoría clara (10 bienes o más, y 7 de cada 10 iguales)",
                "Así se propone al elegir la categoría de un bien nuevo, debajo del campo vacío y en Completar datos › Sin vida útil › «Revisar y aplicar»",
                "Antes de aplicar ves cuántos bienes llevan cuántos años: cambia la depreciación y el valor en libros"),
                "Abrir Completar datos", abrir("productos", "completar:VIDA_UTIL")));
            p.add(paso("mdi2f-format-list-bulleted", VERDE, VERDE_D, "El tipo de bien, de una lista", "productos", "#btnEditar",
                "Junto a «Tipo de bien» hay un botón con la lista de los tipos que ya se usan, cada uno una sola vez (MUEBLE, Camioneta, Motocicleta…); también en «Cambiar datos»",
                "Se puede seguir escribiendo; «mueble» o «camion» quedan como en la lista al salir del campo",
                "Si en el tipo se escribe un color («NEGRO»), lo avisa: el color va en «Color / Material»",
                "«Unir lo escrito de dos formas» pasa los tipos que son un color al tipo de su clave CONAC, cuando el bien ya tiene su color"));
            p.add(probar(paso("mdi2c-content-duplicate", DORADO, DORADO_D, "Tomar de los del mismo nombre", "productos", "#btnMasBienes",
                "En Completar datos, en Sin factura, Sin proveedor, Sin precio, Sin fecha o Sin vida útil, una barra dice cuántos bienes pueden tomar ese dato de los demás bienes con su mismo nombre, cuando todos dicen lo mismo",
                "«Tomar de los del mismo nombre» enseña cada bien, lo que tomaría y de qué bienes sale; quita la marca a los que no sean de la misma compra",
                "Se guarda bien por bien, como en el formulario (con su historial de precios), y se deshace desde el aviso",
                "También sale en Inicio › Por hacer; con la factura puesta, «Copiar datos de la misma factura» llena lo demás de esa compra"),
                "Abrir Completar datos", abrir("productos", "mismonombre")));
            p.add(probar(paso("mdi2p-palette-outline", GUINDA, GUINDA_D, "El tipo y el color que ya se saben", "productos", "#btnMasBienes",
                "Bienes › Más › «Lo seguro, de una vez…»: MUEBLE a todos los que no tienen tipo de bien y, por su clave CONAC, no son vehículo; se deshace aparte",
                "Al abrir un bien sin tipo, ya viene escrito «MUEBLE» con la nota «Propuesto por su clave CONAC»; si es otro, escribe encima",
                "Completar datos › Sin color › «Tomar el color del nombre»: el color que ya dice su nombre o descripción («… COLOR NEGRO»); revisas la lista, quitas o cambias el que no sea, y se deshace desde el aviso",
                "En el formulario, el color y el tipo te sugieren lo ya escrito mientras tecleas, como la marca y el proveedor"),
                "Abrir Completar datos", abrir("productos", "completar:COLOR")));
            p.add(probar(paso("mdi2s-spellcheck", DORADO, DORADO_D, "Lo escrito de dos formas", "productos", "#btnMasBienes",
                "Bienes › Más › «Unir lo escrito de dos formas» (antes «Unir proveedores»): ahora también marcas, colores y tipos",
                "Por ejemplo «SMITH WESSON» y «SMITH & WESSON», «STHIL» y «STIHL», «AMARRILLO», «NEBRO», «MUELE» o «mueble»",
                "Quita la marca a lo que no sea lo mismo (dos marcas que se parecen); todo se deshace desde el aviso",
                "«Poner a todos» de Completar datos también se deshace ahora desde el aviso"),
                "Revisar", abrir("productos", "proveedores")));
            p.add(probar(paso("mdi2c-clipboard-edit-outline", GUINDA, GUINDA_D, "Completar datos, con más datos", "productos", "#btnMasBienes",
                "Además de precio, fecha, vida útil y foto: proveedor, folio fiscal, factura, color y tipo de bien",
                "Se escribe en la lista y Enter pasa al siguiente, sin abrir el formulario de cada bien",
                "«Poner a todos» escribe lo mismo a los bienes de la lista que no lo tienen (busca, por ejemplo, «silla»)",
                "En Tipo de bien, «Revisar y aplicar» pone MUEBLE a todo lo que no es vehículo, según su clave CONAC"),
                "Abrir Completar datos", abrir("productos", "completar:PROVEEDOR")));
            p.add(probar(paso("mdi2r-receipt", GUINDA, GUINDA_D, "Lo mismo para toda la factura", "productos", "#btnMasBienes",
                "Al guardar un bien con su número de factura o su folio fiscal, SIBIM te ofrece ponerles lo que capturaste a los demás bienes de esa factura",
                "Proveedor, folio fiscal y fecha van a toda la factura; costo, vida útil, color, marca y modelo, solo a los del mismo nombre",
                "Solo llena los que no lo tienen o tenían lo mismo; un dato distinto que alguien ya capturó no se toca",
                "Puedes quitar la marca de lo que no quieras pasar, y deshacerlo desde el aviso",
                "Bienes › Más › «Copiar datos de la misma factura» llena de una vez lo que ya tiene un bien y a sus hermanos les falta"),
                "Ver qué se puede copiar", abrir("productos", "factura")));
            p.add(probar(paso("mdi2f-file-swap-outline", DORADO, DORADO_D, "Folios fiscales y proveedores en orden", "productos", "#btnMasBienes",
                "Bienes › Más › «Folio fiscal a su lugar»: el UUID que quedó escrito en «Factura» pasa a «Folio fiscal» (en los formatos se imprime igual)",
                "Completar datos › «Folio fiscal por revisar»: cada folio con una O por un cero o un carácter de menos dice qué tiene mal; lo corriges con la factura a la vista y Enter pasa al siguiente",
                "Si quedó solo el final del folio («1636B») o le sobra o falta un carácter, y otro bien de su compra lo tiene bien escrito, «Corregir con el de su compra» lo corrige; al corregir uno a mano, los que tenían ese mismo folio mal escrito se corrigen con él",
                "En el formulario del bien, un folio fiscal con otra forma se avisa al escribirlo",
                "Bienes › Más › «Unir lo escrito de dos formas»: un mismo proveedor escrito de dos formas (con y sin «SA DE CV») queda escrito de una; todo se deshace desde el aviso"),
                "Revisar los folios", abrir("productos", "completar:FOLIO_REVISAR")));
        return p;
    }

    /** Steps that were in Novedades (1.0.27 to 1.0.35); in their guide since 1.0.36 (18-nov-2026:
     *  «pon todo en novedades y lo viejo ponlo en modos normales en el tutorial»). */
    private static List<Paso> deVersionesAnterioresCorregir() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.36 (published 18-nov-2026); here since 1.0.37.
            p.add(paso("mdi2r-rename-box", GUINDA, GUINDA_D, "El nombre nuevo, a los que se llamaban igual", "productos", "#btnEditar",
                "Al cambiarle el nombre a un bien (por ejemplo, a como dice su factura), si otros bienes siguen con el nombre que tenía, SIBIM te los enseña para ponérselo también",
                "Ves el nombre de antes y el de ahora, y cada bien con su área, su resguardante y su compra",
                "Si el nombre lo tienen bienes de varias compras («IMPRESORA MULTIFUNCIONAL»), solo van marcados los de la misma factura; marca o quita los que quieras",
                "«Solo a este» lo deja como estaba; lo cambiado se deshace desde el aviso"));
            p.add(paso("mdi2p-pencil-box-multiple-outline", GUINDA, GUINDA_D, "Cambiar datos de varios bienes a la vez", "productos", "#table",
                "Marca varios bienes en la tabla (Ctrl o Shift + clic) y en la barra de abajo pulsa «Cambiar datos»",
                "Llena solo lo que cambia: proveedor, factura, folio fiscal, fecha, costo, vida útil, valor residual, color, tipo, marca, modelo o ubicación; lo vacío no se toca",
                "Junto a cada dato ves lo que tienen ahora; «Sumarle el IVA» y «El 15 % del costo» se calculan para cada bien",
                "Si marcaste toda la página (Ctrl+A) y el filtro tiene más, te pregunta si van también los demás; también está en el clic derecho",
                "Antes de guardar ves bien por bien qué cambia, y se deshace desde el aviso"));
            p.add(probar(paso("mdi2c-call-merge", DORADO, DORADO_D, "Son el mismo bien", "productos", "#btnMasBienes",
                "Bienes › Más › «Son el mismo bien»: escribe los dos números (o el de la etiqueta vieja) y marca cuál se queda",
                "El que se queda toma lo que le falta del otro, sus fotos y su historial; si el otro estaba en un resguardo y este no, toma su lugar",
                "El otro se quita; su número queda anotado en la descripción y en Auditoría, y se puede deshacer desde el aviso"),
                "Abrir", abrir("productos", "juntar")));
            p.add(probar(paso("mdi2i-image-multiple-outline", VERDE, VERDE_D, "Fotos repetidas", "productos", "#btnMasBienes",
                "La misma foto en bienes que no son el mismo lote: casi siempre es la foto de otro bien",
                "Desde ahí ves cada bien, le quitas esa foto o juntas los dos registros si son el mismo",
                "En la PC de Patrimonio usa la copia del respaldo y tarda segundos; en otra, la primera vez baja las fotos"),
                "Revisar las fotos", abrir("productos", "fotos")));
        return p;
    }

    /** Steps that were in Novedades (1.0.27 to 1.0.35); in their guide since 1.0.36 (18-nov-2026:
     *  «pon todo en novedades y lo viejo ponlo en modos normales en el tutorial»). */
    private static List<Paso> deVersionesAnterioresComodo() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.37 (in every PC by 24-nov-2026); here since 1.0.38.
            p.add(paso("mdi2b-bell-ring-outline", DORADO, DORADO_D, "Avisos que dicen lo que te toca", "alertas", null,
                "La campana cuenta lo que tú atiendes: los bienes que esperan el acuse de su área se ven en su lista, pero ya no la ponen en «99+»",
                "Alertas › Pendientes cuenta primero los bienes sin resguardo vigente y los sin resguardante; la etiqueta la confirman las áreas",
                "Por área, primero las que tienen más bienes sin resguardo",
                "En Depreciación, junto a «714 bienes con datos» dice cuántos no tienen costo, fecha o vida útil, con «completarlos»"));
            p.add(paso("mdi2e-eye-outline", VERDE, VERDE_D, "Se lee mejor", null, null,
                "Un texto que no cabe y termina en «…» (un nombre largo, un área, un resguardante) se lee completo al pasar el mouse, en todas las pantallas y ventanas",
                "En Bienes, Garantía empieza oculta (casi ningún bien tiene; se vuelve a ver con clic derecho en los títulos) y Cantidad es más angosta: el nombre y la categoría tienen más espacio",
                "La ficha de un bien sin costo capturado dice «Sin capturar» (y «—» en su PDF) en vez de «$0.00»; en el formulario, el Área se lee aunque no se cambie ahí",
                "El «+» de «Nuevo Bien» y los demás botones guinda es blanco, «Guardar cambios» es de un verde que se lee mejor y la campana dice «99+»",
                "En Depreciación, ordenar por porcentaje pone primero los de 100 %; en el Organigrama el resguardante se lee entero; en «Cambiar datos», «Cerrar» va junto a «Revisar los cambios»",
                "Con «Texto: Grande» el formulario ya no sale más angosto y las explicaciones bajo el título pasan a una segunda línea",
                "El ícono de SIBIM es la caja del inicio de sesión en el guinda nuevo, y el título de la ventana dice en qué pantalla estás («Bienes — SIBIM»)"));
            p.add(paso("mdi2k-keyboard-outline", GUINDA, GUINDA_D, "Con el teclado", null, null,
                "Tab ya no se queda en el buscador: las búsquedas recientes se abren con un clic o con ↓, y Tab las cierra",
                "Se ve dónde estás (un aro guinda) en todas partes: botones, paginación, barra lateral, ligas, «Por recibir», periodos de Reportes y el Organigrama",
                "En «Revisar mis bienes», las áreas responden con S «Sí es», N «No es» y E «Ya la tiene»; la lista pasa sola al siguiente",
                "El lector de pantalla dice el nombre de cada botón, también «Mostrar contraseña» al entrar",
                "F1 tiene la lista de atajos, con los nuevos: Ctrl+D (copiar del bien anterior), Alt+↓ (abrir la lista de un campo), ↓ en el buscador y S / N / E"));
            p.add(paso("mdi2v-view-column-outline", VERDE, VERDE_D, "Más espacio, menos bajar", "dashboard", "#porHacerSection",
                "En una pantalla ancha, el formulario del bien pone «Compra» junto a «El bien»: factura, folio, proveedor, costo, color, tipo y marca a la vista sin bajar",
                "Abajo, «Dónde está» junto a «Mantenimiento» y «Vehículos»; Tab sigue el orden de la factura",
                "En Bienes, la columna Nombre es la más ancha: el nombre se lee entero",
                "En Inicio, Por hacer va en tres columnas: lo que se arregla en un momento, lo que se captura y lo que sigue con las áreas",
                "En Resguardos, Bajas y las demás listas, los botones dicen «Exportar» y «Columnas» cuando caben",
                "Las ventanas grandes (Transferir, Completar datos, Cambiar datos, el detalle de un resguardo) se abren a su ancho: antes se cortaban a 600 px",
                "En Resguardos, los cancelados van aparte, en su pestaña «Cancelados», y el folio y el nombre se leen enteros; el detalle de un resguardo enseña más bienes a la vez",
                "En Movimientos, el nombre del bien es la columna más ancha",
                "El guinda es el del logo del Gobierno Municipal; el fondo es un gris cálido y los textos grises se leen mejor",
                "En Bienes, las categorías llevan el texto oscuro y su color en el ícono, y un bien sin precio dice «—» en vez de «$0.00»",
                "El buscador de Bienes también encuentra por número de factura o folio fiscal, con o sin espacios y guiones («A667» encuentra «A 667»)"));
            p.add(paso("mdi2f-format-size", VERDE, VERDE_D, "Menos tecleo y texto más grande", "productos", "#btnEditar",
                "Debajo del valor residual, «Poner el 15 % del costo» hace la cuenta con el costo que escribiste",
                "El tamaño del texto (Normal, Grande, Extra) está también en el menú de tu cuenta, arriba a la izquierda",
                "Ctrl + «+» agranda el texto y Ctrl + «−» lo achica, en cualquier pantalla",
                "En Datos de los formatos › Titulares, «Usar las sugerencias» escribe la primera sugerencia en todas las áreas sin titular: revisas, corriges y guardas",
                "En el formulario de un bien, Ctrl+S guarda y Ctrl+Shift+S guarda y abre el siguiente, sin soltar el teclado"));
            p.add(paso("mdi2c-check-all", GUINDA, GUINDA_D, "Detalles que se arreglaron", null, null,
                "Etiquetas, resguardos y reportes llevan el logo del Gobierno Municipal 2024-2027 aunque no se haya cargado uno en Configuración",
                "Los bienes de cada resguardo salen en orden de número (MM/01, MM/02… MM/10), en el PDF y en la pantalla",
                "En el resguardo, un bien sin precio capturado dice «—» en vez de «$0.00», y el total avisa que hay bienes sin precio",
                "Si la sesión se cierra por inactividad, al volver a entrar regresas a la pantalla donde estabas, con tu búsqueda de Bienes",
                "El aviso de inactividad ya no cierra la sesión dos veces ni te borra lo que empezabas a escribir al entrar",
                "Si la sesión se te cierra muy seguido, el mismo aviso tiene «Dale más tiempo»: te lleva al ajuste en Configuración",
                "Los textos grises y los porcentajes dorados son un poco más oscuros, para que se lean mejor"));
            p.add(paso("mdi2o-order-bool-ascending-variant", GUINDA, GUINDA_D, "«Por hacer», en orden", "dashboard", "#porHacerSection",
                "Las tareas van por tipo: «Se arreglan en un momento» (SIBIM propone y tú confirmas), «Por capturar» (con la factura a la vista) y «Para seguir» (con las áreas)",
                "La primera dice «Empieza aquí»: en ese orden, cada una deja menos trabajo para la siguiente",
                "En «Completar datos» los filtros van en tres renglones (para los totales, de la factura, del bien), sin los que ya están en cero, y lo que hay que hacer va arriba de la lista"));
            p.add(paso("mdi2f-format-list-checks", VERDE, VERDE_D, "Más avisos en «Por hacer»", "dashboard", "#porHacerSection",
                "Si pasan más de 2 días sin respaldo de la base, lo dice primero",
                "Cuántas computadoras abrieron SIBIM con una versión anterior; un clic abre la lista de equipos"));
        return p;
    }

    /** Steps that were in Novedades (1.0.27 to 1.0.35); in their guide since 1.0.36 (18-nov-2026:
     *  «pon todo en novedades y lo viejo ponlo en modos normales en el tutorial»). */
    private static List<Paso> deVersionesAnterioresAreas() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.37 (in every PC by 24-nov-2026); here since 1.0.38.
            p.add(paso("mdi2s-sitemap", GUINDA, GUINDA_D, "El Organigrama dice más", "organigrama", "#btnVistaCards",
                "En Tarjetas, cada secretaría dice qué tanto de sus bienes tiene costo, fecha y vida útil («faltan 118» abre Completar datos con esos), cuántos no tienen resguardo, cómo van sus áreas y sus dependencias con sus bienes",
                "En Tabla, las columnas Datos completos, Sin resguardo y Sus áreas; Préstamos y Comodatos se ocultan mientras no haya ninguno",
                "Con clic derecho en una secretaría de la tabla: «Completar sus datos» y «Ver los que no tienen resguardo»",
                "En Acomodar, el número de bienes de cada dirección ya no se corta"));
            p.add(probar(paso("mdi2c-call-split", DORADO, DORADO_D, "Separar un área en una nueva", "configuracion", null,
                "Configuración › Áreas y prefijos: elige el área y pulsa «Separar en un área nueva…»",
                "Escribe el nombre (el prefijo se sugiere solo) y marca qué bienes pasan; «Marcar los de…» marca todos los de una persona o de una ubicación",
                "Cada quien se lleva sus bienes en un resguardo nuevo con su mismo cargo, y los resguardos que se quedan vacíos se cancelan solos",
                "Al terminar, «Imprimir resguardos» saca los nuevos para firmar"),
                "Ir a Configuración", ir("configuracion")));
        return p;
    }

    /** Steps that were in Novedades (1.0.27 to 1.0.35); in their guide since 1.0.36 (18-nov-2026:
     *  «pon todo en novedades y lo viejo ponlo en modos normales en el tutorial»). */
    private static List<Paso> deVersionesAnterioresReportes() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.37 (in every PC by 24-nov-2026); here since 1.0.38.
            p.add(probar(paso("mdi2c-car-cog", GUINDA, GUINDA_D, "La situación de los vehículos", "reportes", "#listaListados .report-row",
                "Reportes › «Situación de los vehículos» (PDF o Excel): cada vehículo con sus placas, su estatus y si tiene tarjeta de circulación, seguro, tenencia pagada y verificación",
                "Arriba dice cuántos están sin seguro, sin verificación, sin placas, descompuestos o retenidos, y la lista empieza por los que tienen algo pendiente",
                "Sale de lo que la lista de vehículos de octubre dejó en la descripción de cada uno; para ponerlo al día, edita su descripción («Seguro: si.») o captura la póliza o la tarjeta en su formulario",
                "En Inicio › Por hacer › «Para seguir» dice cuántos vehículos tienen algo pendiente"),
                "Generar el reporte", abrir("reportes", "vehiculos")));
            p.add(paso("mdi2c-car-outline", GUINDA, GUINDA_D, "Un solo vehículo o una sola área", "reportes", "#listaFormatos .report-row",
                "Parque Vehicular › Generar: el anexo V.6 o el resguardo de uno o varios vehículos, no solo de todos",
                "Entrega-Recepción (anexo V.4) › Generar: de una o varias áreas, o de todo el inventario; sale un bien por hoja, como el formato oficial",
                "La ficha técnica y las hojas de un vehículo llevan su número de inventario anterior, no el de SIBIM"));
        return p;
    }

    /** Steps that were in an área's Novedades; in their guide since 1.0.36. */
    private static List<Paso> deVersionesAnterioresMisBienes() {
        List<Paso> p = new ArrayList<>();
            // In Novedades of 1.0.37 (in every PC by 24-nov-2026); here since 1.0.38.
            p.add(paso("mdi2k-keyboard-outline", VERDE, VERDE_D, "Revisa tus bienes con el teclado", "dashboard", "#miAreaSection",
                "En «Revisar mis bienes», muévete con ↑↓ y responde: S «Sí es», N «No es» (y escribes por qué), E «Ya la tiene»",
                "La lista pasa sola al siguiente bien; cada respuesta se puede deshacer desde el aviso",
                "Espacio marca el bien para responder varios juntos, y Enter abre «Completar»"));
            p.add(paso("mdi2e-eye-outline", GUINDA, GUINDA_D, "Se lee mejor", null, null,
                "Un texto que no cabe y termina en «…» (un nombre largo, un área, un resguardante) se lee completo al pasar el mouse",
                "Con Tab se ve dónde estás (un aro guinda) y ya no se queda en el buscador: las búsquedas recientes se abren con un clic o con ↓",
                "Con «Texto: Grande» las ventanas ya no salen más angostas, y el título de la ventana dice en qué pantalla estás",
                "El lector de pantalla dice el nombre de cada botón, también «Mostrar contraseña» al entrar"));
            p.add(paso("mdi2a-account-check-outline", GUINDA, GUINDA_D, "Tu usuario ya está escrito", null, null,
                "Al abrir SIBIM en esta computadora, el usuario con el que entraste la última vez ya está escrito: solo pones la contraseña",
                "Si es otra cuenta, escribe encima"));
            p.add(paso("mdi2c-clipboard-check-multiple-outline", VERDE, VERDE_D, "Tu avance, en tres pasos", "dashboard", "#miAreaSection",
                "En tu Inicio ves tus tres pasos: entrar a SIBIM, revisar tus bienes y confirmar sus etiquetas",
                "El paso que toca tiene su botón: «Revisar mis bienes» y después «Confirmar etiquetas»",
                "Al revisar, cada bien tiene sus botones: «Sí es» o «No es» (y escribes por qué); «Ya la tiene» para la etiqueta",
                "Para responder varios a la vez, márcalos con su casilla y usa los botones de abajo; cada respuesta se puede deshacer",
                "Ahí mismo «Completar» les pone foto, ubicación y estado físico; lo que les falta está en una sola tarjeta de tu Inicio",
                "Si Patrimonio te regresa un bien para revisarlo otra vez, junto a él ves su mensaje",
                "Patrimonio ve en el organigrama cómo va tu área"));
            p.add(paso("mdi2m-magnify", VERDE, VERDE_D, "Escribe en los filtros", "productos", "#searchField",
                "En los filtros de área, persona y categoría ya puedes escribir para encontrarla rápido"));
            p.add(paso("mdi2t-tag-text-outline", VERDE, VERDE_D, "Buscar por el número anterior", "productos", "#searchField",
                "En Bienes y con Ctrl+K encuentras un bien por el número que trae pegado, el del inventario anterior"));
        return p;
    }

    /** Steps that were in an área's Novedades; in their guide since 1.0.36. */
    private static List<Paso> deVersionesAnterioresPedirBaja() {
        List<Paso> p = new ArrayList<>();
            p.add(paso("mdi2f-file-remove-outline", GUINDA, GUINDA_D, "Pide una baja", "productos", "#btnEliminar",
                "En Bienes selecciona el bien y pulsa «Solicitar baja»: escoge el motivo y di cómo está",
                "A Patrimonio le llega el aviso y sale el formato: fírmalo y entrégalo en Recursos Materiales y Patrimonio; sin él no se da de baja",
                "La respuesta la ves en tu Inicio, en «Tus solicitudes de baja»"));
            p.add(paso("mdi2f-file-remove-outline", DORADO, DORADO_D, "Pedir una baja es más fácil", "reportes", "#listaFormatos .report-row",
                "En Reportes, Solicitud de Baja ya no pide escribir códigos separados por coma",
                "Búscalo en la lista: escribe el código, Enter lo marca y sigues con el siguiente"));
        return p;
    }

    private static Guia conoceElSistema() {
        Usuario user = SessionManager.getCurrentUser();
        String primerNombre = user != null && user.getNombre() != null && !user.getNombre().isBlank()
            ? user.getNombre().split("\\s+")[0] : null;
        String rol = SessionManager.isAdmin()
            ? "Tienes acceso completo como Administrador: inventario, documentos, usuarios y auditoría"
            : SessionManager.isSecretario()
                ? "Ves los bienes de tu secretaría y sus direcciones, das de alta los que lleguen nuevos y mantienes al día su ubicación, descripción, estado físico y fotos"
                : "Ves los bienes de tu área y mantienes al día su ubicación, descripción, estado físico y fotos";
        List<Paso> p = new ArrayList<>();
        p.add(paso("mdi2b-book-open-outline", GUINDA, GUINDA_D, primerNombre != null ? "¡Hola, " + primerNombre + "!" : "Bienvenido a SIBIM", null, null,
            rol, "Cada paso te lleva a la pantalla que describe, para que la veas mientras lees"));
        if (user != null && com.sibim.service.CuentasAreaService.CARGO_COMPARTIDA.equals(user.getCargo()))
            p.add(paso("mdi2a-account-edit-outline", GUINDA, GUINDA_D, "Cuenta compartida", null, null,
                "Esta cuenta la usa todo el personal de tu área",
                "Al entrar escribe tu nombre, o confirma el que aparece: así tus cambios quedan a tu nombre",
                "Si alguien más se sienta sin cerrar sesión: menú de tu cuenta › «Cambiar quién usa la cuenta»"));
        p.add(new Paso("mdi2v-view-dashboard-outline", GUINDA, GUINDA_D, "Inicio", "Ctrl + 1", "dashboard", null, null, null,
            SessionManager.isAdmin() ? new String[]{
                "«Por hacer» dice lo que le falta al inventario, con su número y en orden: «Empieza aquí» es lo primero, y un clic abre la ventana que lo resuelve",
                "Lo que SIBIM puede arreglar sin dudas está en una sola tarjeta: «Lo seguro, de una vez»",
                "Los recuadros son clicables: llevan directo a lo que cuentan"
            } : new String[]{
                "«Pendientes de tu área»: tus tres pasos, con el botón del que te toca",
                "«Datos por completar» abre «Revisar mis bienes»: cada bien con su botón «Completar»",
                "Si Patrimonio te transfirió bienes, ahí mismo confirmas que los recibiste"
            }));
        List<String> enBienes = new ArrayList<>();
        if (SessionManager.isAdmin()) {
            enBienes.add("Ctrl+N registra un bien nuevo, en el área que tengas filtrada; el número se asigna solo");
            enBienes.add("Doble clic en una fila: foto, código QR e historial; desde ahí mismo, «Editar»");
        } else {
            enBienes.add("Selecciona un bien y «Actualizar datos»: ubicación, estado físico, descripción y fotos");
            // 8-dic-2026: a secretaría registers its new bienes.
            if (com.sibim.session.Permisos.daDeAltaBienes())
                enBienes.add("«Nuevo Bien» (Ctrl+N) da de alta uno que llegó a tu secretaría; el número se asigna solo y a Patrimonio le llega el aviso");
            enBienes.add("Doble clic en una fila: foto, código QR e historial; desde ahí mismo, «Actualizar datos»");
        }
        enBienes.add("Busca mientras escribes, también por el número anterior, la serie o la factura, y combina los filtros de categoría, área y estado");
        p.add(new Paso("mdi2p-package-variant", GUINDA, GUINDA_D, "Bienes", "Ctrl + 3", "productos", null, null, null,
            enBienes.toArray(new String[0])));
        if (SessionManager.isAdmin()) {
            p.add(paso("mdi2d-dots-horizontal-circle-outline", GUINDA, GUINDA_D, "Muchos bienes a la vez", "productos", "#btnMasBienes",
                "Bienes › «Más» junta lo que trabaja con muchos bienes: Completar datos, por factura, por grupos del mismo nombre, Fotos de una carpeta y Lo seguro",
                "Va por secciones: completar y corregir con la factura, lo escrito de varias formas y los repetidos",
                "Todo enseña antes qué va a cambiar, y se deshace desde el aviso"));
            p.add(paso("mdi2a-account-switch-outline", GUINDA, GUINDA_D, "Quién tiene cada cosa", "productos", "#btnCambiarPersona",
                "«Persona» pasa un bien a otra persona de su área, o lo intercambia con el de otra, con su resguardo y la hoja para firmar",
                "«Transferir» lo lleva a otra área, con número nuevo",
                "Si se movió toda una oficina: Resguardos › Más › «Reacomodo de un área…»"));
            p.add(paso("mdi2s-stairs-up", VERDE, VERDE_D, "Organigrama y avance de las áreas", "organigrama", "#btnAvanceAreas",
                "Cada secretaría y dirección con sus bienes, su valor y sus resguardos",
                "«Avance de las áreas» dice cuáles ya entraron con su cuenta, revisaron sus bienes y pegaron sus etiquetas"));
            p.add(new Paso("mdi2s-swap-vertical", VERDE, VERDE_D, "Movimientos", "Ctrl + 5", "movimientos", null, null, null, new String[]{
                "«Transferir bienes» los lleva a otra área, con su número nuevo y su resguardo",
                "«Agregar o quitar piezas» (en el ⋮ de la tabla, o Ctrl+N) suma o resta piezas a un lote",
                "Aquí queda el historial: en una transferencia, el número de antes y el nuevo, y a qué área fue"
            }));
            p.add(paso("mdi2c-clipboard-account-outline", DORADO, DORADO_D, "Documentos", "resguardos", null,
                "Resguardos: quién tiene un bien a su cargo, con PDF para firma; búscalo también por el código del bien",
                "Préstamos, Comodatos y Actas están en el mismo grupo del menú",
                "Bajas: los bienes que salieron del inventario; su historial se conserva"));
        }
        p.add(new Paso("mdi2f-file-chart-outline", VERDE, VERDE_D, "Reportes", "Ctrl + 7", "reportes", null, null, null, new String[]{
            "La primera fila saca los resguardos de una persona",
            "Elige el período arriba: los reportes que muestran las fechas solo incluyen ese período",
            SessionManager.isAdmin() ? "Excel y CSV para trabajar los datos; PDF para entregar" : "Se exportan en PDF, listos para imprimir y firmar"
        }));
        p.add(new Paso("mdi2b-bell-outline", GUINDA, GUINDA_D, "Alertas", "Ctrl + 6", "alertas", null, null, null, new String[]{
            "Se generan solas: garantías por vencer, mantenimientos próximos y comodatos vencidos",
            "El número rojo en el menú dice cuántas hay sin atender"
        }));
        p.add(paso("mdi2w-wifi-off", DORADO, DORADO_D, "Sin internet", null, null,
            "Si se va el internet aparece la franja «Sin conexión» y puedes seguir trabajando",
            "Lo que captures se guarda en esta computadora y se sube solo al volver la conexión",
            "Las correcciones que tocan muchos bienes sí piden conexión: te lo dicen si no la hay"));
        p.add(new Paso("mdi2k-keyboard-outline", GRIS, GRIS_D, "Atajos que ahorran tiempo", "F1", null, null, null, null, new String[]{
            "Ctrl+1 a 9 cambian de pantalla · Ctrl+K busca en todo SIBIM · F5 actualiza",
            "Ctrl+N crea un registro · Ctrl+E edita la fila elegida",
            "F2 abre estas guías en cualquier momento · F1 muestra todos los atajos"
        }));
        return new Guia("general", "Conoce el sistema", "Un recorrido corto por las pantallas principales", "mdi2c-compass-outline", p);
    }

    private static Guia registrarResguardo() {
        return new Guia("registrar-resguardo", "Registrar un resguardo", "Asigna bienes a una persona, con folio y PDF para firmar",
            "mdi2c-clipboard-account-outline", List.of(
            paso("mdi2c-clipboard-account-outline", DORADO, DORADO_D, "1. Abre Nuevo Resguardo", "resguardos", "#btnNuevo",
                "Está arriba a la derecha en Resguardos (Ctrl+N)",
                "Un PDF que dice PENDIENTE no es un resguardo: aquí es donde se registra"),
            paso("mdi2a-account-search-outline", DORADO, DORADO_D, "2. Elige a la persona", "resguardos", "#btnNuevo",
                "Escribe parte del nombre; la primera coincidencia se elige sola",
                "Sus bienes sin resguardo aparecen ya marcados",
                "Si no existe, aparece «Persona nueva» con lo que escribiste"),
            probar(paso("mdi2c-check-circle-outline", DORADO, DORADO_D, "3. Revisa y guarda", "resguardos", "#btnNuevo",
                "Las pestañas A su nombre, De su área y Todos cambian la lista; marca o quita los que quieras",
                "Un bien en otro resguardo vigente dice en cuál y no se puede marcar",
                "«Guardar resguardo» le da folio RSG y queda vigente; después te ofrece abrir el PDF para firmar"),
                "Abrir Nuevo Resguardo", abrir("resguardos", "nuevo"))));
    }

    private static Guia resguardoDePersona() {
        List<Paso> p = new ArrayList<>();
        // 15-dic-2026: an área prints it from its Inicio, without looking for the person.
        if (!SessionManager.isAdmin())
            p.add(probar(paso("mdi2p-printer", VERDE, VERDE_D, "Desde tu Inicio, de un clic", "dashboard", "#cardPersonas",
                "En tu Inicio, «Quién tiene los bienes»: el botón «Resguardo» junto a cada persona",
                "Sale el PDF con sus resguardos y sus bienes sin resguardo; «Imprimir» lo manda a la impresora",
                "Para elegir qué resguardos salen, sigue los pasos de abajo, en Reportes"),
                "Abrir Inicio", ir("dashboard")));
        p.add(probar(paso("mdi2b-badge-account-outline", VERDE, VERDE_D, "Busca a la persona", "reportes", "#listaListados .report-row",
            "Es la primera fila de Reportes: «Resguardos por resguardante», botón PDF",
            "Escribe parte del nombre o del área, sin importar acentos",
            "Las flechas ↑ ↓ cambian de persona; Enter genera el PDF"),
            "Abrir el reporte", abrir("reportes", "resguardante")));
        p.add(paso("mdi2f-file-pdf-box", VERDE, VERDE_D, "Elige qué imprimir", "reportes", "#listaListados .report-row",
            "Cada resguardo es una tarjeta; los vigentes ya vienen marcados",
            "Abajo dice qué saldrá: varios resguardos salen juntos en un solo PDF",
            "«Sin resguardo registrado» son bienes a su nombre: en el PDF salen con folio RSP y dicen PENDIENTE"));
        if (SessionManager.isAdmin())
            p.add(paso("mdi2c-clipboard-account-outline", VERDE, VERDE_D, "De PENDIENTE a vigente", "reportes", "#listaListados .report-row",
                "En la tarjeta «Sin resguardo registrado», pulsa «Registrar como resguardo»",
                "Abre Nuevo Resguardo con la persona y esos bienes ya marcados",
                "Al guardar queda vigente, con folio RSG"));
        return new Guia("resguardo-persona", "Sacar los resguardos de una persona", "El PDF de lo que tiene alguien, sin entrar a Resguardos", "mdi2b-badge-account-outline", p);
    }

    private static Guia conteoFisico() {
        return new Guia("conteo", "Hacer un conteo físico", "Revisa que los bienes estén donde dice el sistema", "mdi2c-clipboard-check-outline", List.of(
            paso("mdi2c-clipboard-check-outline", VERDE, VERDE_D, "1. Elige qué contar", null, "nav:conteo",
                "Ábrelo en el menú, grupo Operación (Ctrl+Alt+C)",
                "A la izquierda elige un área o categoría: un área a la vez es lo más manejable",
                "Junto a cada una ves cuántos llevas"),
            paso("mdi2c-cursor-default-click-outline", VERDE, VERDE_D, "2. Marca lo que tengas enfrente", null, "nav:conteo",
                "Un clic en el bien lo marca como visto; con el teclado, la barra espaciadora marca y pasa al siguiente",
                "Con pistola lectora basta escanear cada etiqueta",
                "La cantidad solo aparece en los lotes"),
            paso("mdi2a-alert-circle-outline", VERDE, VERDE_D, "3. Anota lo que no coincida", null, "nav:conteo",
                "El botón «Incidencia» de cada bien: Mal estado, En otra área o Faltante",
                "También ahí: cambiar la cantidad o agregar una nota",
                "Las pestañas Pendientes y Con incidencia te dicen qué falta"),
            probar(paso("mdi2c-check-circle-outline", VERDE, VERDE_D, "4. Finaliza cuando termines", null, "nav:conteo",
                "Si cierras la ventana tu avance se guarda solo, y al abrir te ofrece retomarlo",
                "«Finalizar conteo» guarda lo elegido y aplica los ajustes de cantidad, con auditoría",
                "Lo que nadie marcó queda como «sin revisar», no como encontrado"),
                "Abrir el Conteo físico", ir("conteo"))));
    }

    private static Guia variosSeguidos() {
        return new Guia("varios-seguidos", "Corregir o registrar varios bienes seguidos", "Sin volver a la lista por cada uno", "mdi2p-pencil", mas(List.of(
            paso("mdi2p-pencil", GUINDA, GUINDA_D, "Corregir varios", "productos", "#btnEditar",
                "Filtra la lista, selecciona el primero y «Editar» (Ctrl+E); o doble clic y «Editar» en su detalle",
                "«Guardar cambios» está siempre a la vista, en cualquier sección",
                "«Guardar y abrir…» guarda y abre el de abajo en la misma sección, también al cambiar de página"),
            paso("mdi2p-plus-box-outline", GUINDA, GUINDA_D, "Registrar varios", "productos", "#btnNuevoBien",
                "«Nuevo Bien» (Ctrl+N) en el área que tengas filtrada",
                "En el último paso, «Guardar y registrar otro» abre el siguiente",
                "Conserva el área, la categoría, la ubicación y el resguardante; lo demás va en blanco")), deVersionesAnterioresVarios()));
    }

    /** 9-dic-2026: «haz un apartado para enseñar cómo se hace» (the factura of a bien, in PDF; 1.0.50). */
    private static Guia facturaEnPdf() {
        return new Guia("factura-pdf", "Poner la factura en PDF a un bien", "El PDF de su compra, guardado en el bien y a un clic", "mdi2f-file-pdf-box", List.of(
            probar(paso("mdi2p-pencil", GUINDA, GUINDA_D, "1. Abre el bien", "productos", "#btnEditar",
                "En Bienes, busca el bien, selecciónalo y pulsa «Editar» (Ctrl+E); si acaba de llegar, «Nuevo Bien» (Ctrl+N)",
                "Se abre en el primer paso, «Datos básicos»: abajo de «Imagen» está «Factura (PDF)»",
                "Si todavía no tiene, dice «Sin factura»"),
                "Abrir Bienes", ir("productos")),
            paso("mdi2f-file-pdf-box", GUINDA, GUINDA_D, "2. Elige el PDF de su factura", "productos", "#btnEditar",
                "Pulsa «Elegir…»: se abre la carpeta de las facturas, la última que usaste",
                "Elige el PDF que mandó el proveedor. Si solo la tienes en papel, tómale una foto y, abajo en esa ventana, cambia «Factura en PDF» por «Foto de la factura»",
                "Se ve su primera hoja en chiquito y abajo su nombre, por ejemplo «Factura en PDF · Factura A 667.pdf»",
                "Si el archivo no es un PDF de verdad o pesa más de 15 MB, SIBIM te lo dice y no lo pone: elige otro"),
            paso("mdi2c-content-save-outline", GUINDA, GUINDA_D, "3. Guarda y pásala a su compra", "productos", "#btnEditar",
                "«Guardar cambios» (Ctrl+S): el PDF se sube tal cual, sin convertirlo en imagen",
                "Si otros bienes de esa factura no tienen archivo, sale «Lo mismo para la factura…»: deja marcada «Factura (PDF)» y pulsa «Ponérselo a…»; con «Solo a este» queda solo en este bien",
                "Para los que ya estaban registrados: Bienes › Más › «Copiar datos de la misma factura» pasa el PDF que ya tiene uno a los demás de su factura",
                "Sin internet se guarda en la computadora y se sube solo cuando vuelve la conexión"),
            probar(paso("mdi2e-eye-outline", VERDE, VERDE_D, "4. Ábrela cuando la necesites", "productos", "#table",
                "Doble clic en el bien: en su detalle sale la hoja de la factura",
                "«Ver la factura (PDF)», o un clic en la hoja, la abre con el lector de PDF de la computadora, para verla o imprimirla",
                "Para cambiarla, «Editar» y «Elegir…» otra vez; «Quitar» la quita al guardar",
                "Las áreas también la ven en el detalle de sus bienes; ponerla o cambiarla es de Patrimonio (una secretaría la pone al dar de alta un bien)"),
                "Abrir Bienes", ir("productos"))));
    }

    private static Guia completarDatos() {
        return new Guia("completar", "Completar los datos de los bienes", "Lo que le falta a cada bien, sin abrir ficha por ficha", "mdi2c-clipboard-edit-outline", mas(List.of(
            paso("mdi2c-clipboard-edit-outline", GUINDA, GUINDA_D, "1. Ábrelo y elige un área", "productos", "#btnMasBienes",
                "Está en Bienes › Más › Completar datos (y en Inicio › Por hacer)",
                "El número junto a cada área es lo que le falta del dato elegido",
                "Arriba eliges el dato, en tres renglones: para los totales (precio, fecha, vida útil, foto), de la factura (proveedor, folio fiscal, factura) y del bien (color, tipo); solo salen los que faltan"),
            paso("mdi2k-keyboard-outline", GUINDA, GUINDA_D, "2. Escribe y pulsa Enter", "productos", "#btnMasBienes",
                "Escribe el valor en la fila: Enter guarda y pasa al siguiente bien",
                "El costo es por pieza, también en los lotes; al dar de alta un lote ves cuánto suma",
                "La fila queda en verde si se guardó; en amarillo con el motivo si no"),
            probar(paso("mdi2c-calendar-check-outline", GUINDA, GUINDA_D, "3. La vida útil, de una vez", "productos", "#btnMasBienes",
                "En «Sin vida útil» aparece «Revisar y aplicar»: propone la que tiene la mayoría de los bienes de su clave CONAC (o la tabla CONAC donde no hay mayoría)",
                "Te muestra cuántos bienes por años antes de aplicar; cambia la depreciación",
                "Equipo de defensa no tiene valor en el CONAC: busca «chaleco» y «Poner a todos» les pone los mismos años"),
                "Abrir Completar datos", abrir("productos", "completar")),
            probar(paso("mdi2c-check-decagram", GUINDA, GUINDA_D, "4. De muchos a la vez", "productos", "#btnMasBienes",
                "«Por factura»: escribes el proveedor, la fecha y el folio fiscal una vez para todos los bienes de una factura",
                "«Por grupos»: la vida útil, el color y el tipo una vez para todos los bienes del mismo nombre",
                "«Lo seguro, de una vez»: lo que SIBIM pone sin dudas (MUEBLE, el 15 % de valor residual, el color que dice su nombre…), revisado antes de aplicar"),
                "Abrir Lo seguro", abrir("productos", "seguro"))), deVersionesAnterioresCompletar()));
    }

    private static Guia personasYSeries() {
        return new Guia("personas-series", "Corregir personas y series repetidas", "Limpia los nombres y las series que vinieron del Excel", "mdi2a-account-multiple-check-outline", List.of(
            probar(paso("mdi2a-account-multiple-check-outline", GUINDA, GUINDA_D, "Personas repetidas", "productos", "#btnMasBienes",
                "Bienes › Más › Unir personas repetidas: el mismo nombre en otro orden, con título o con una letra distinta",
                "Cuando cambia una letra te avisa: revisa que no sean dos personas (MARIO y MARIA también difieren en una)",
                "Si son la misma persona, marca cómo queda su nombre: se sugiere el que tiene más bienes, o escríbelo",
                "«Son la misma persona» cambia sus bienes y resguardos vigentes; mientras la ventana siga abierta, «Deshacer» lo regresa",
                "«Son personas distintas» las deja igual y no vuelve a preguntar"),
                "Abrir Unir personas", abrir("productos", "unir")),
            probar(paso("mdi2b-barcode-scan", GUINDA, GUINDA_D, "Series repetidas", "productos", "#btnMasBienes",
                "Bienes › Más › Series repetidas: cada serie que está en más de un bien",
                "Corrige la serie en su campo y Enter, o «Sin serie» si no tiene",
                "Si no es una serie de verdad (un modelo, algo de relleno), «Dejar los N sin serie» la quita a todos de una vez",
                "Avisa si está en varias áreas: podrían ser dos registros del mismo bien, revísalo en físico"),
                "Abrir Series repetidas", abrir("productos", "series"))));
    }

    private static Guia etiquetas() {
        boolean patrimonio = SessionManager.isAdmin();
        return new Guia("etiquetas", patrimonio ? "Etiquetar los bienes de un área" : "Imprimir las etiquetas de tus bienes",
            "Imprime por área y lleva la cuenta de lo pegado", "mdi2t-tag-multiple-outline", List.of(
            paso("mdi2t-tag-multiple-outline", DORADO, DORADO_D, "1. Elige el área y los bienes", "productos", "#btnMasBienes",
                patrimonio ? "Está en Bienes › Más › Etiquetas por área; junto a cada área ves el avance"
                           : "Está en Bienes › Más › «Imprimir etiquetas», y en tu Inicio, en el paso 3; si tienes varias áreas, eliges una",
                "«Sin etiquetar» muestra lo que falta; «Marcar todos» los elige de una vez"),
            probar(paso("mdi2p-printer", DORADO, DORADO_D, "2. Imprime y confirma", "productos", "#btnMasBienes",
                "«Imprimir etiquetas»: para pegar (12 por hoja carta), o solo códigos QR (20 por hoja)",
                "Si a la última hoja le sobraron lugares, te pregunta dónde empezar: no se tira media hoja",
                "Al terminar te pregunta si ya están pegadas: imprimir no es pegar",
                "«Ya están pegadas» las marca y dejan de contar en Alertas"),
                patrimonio ? "Abrir Etiquetas por área" : "Imprimir etiquetas", abrir("productos", "etiquetas"))));
    }

    private static Guia resguardosEnLote() {
        return new Guia("lote", "Registrar resguardos en lote", "Varias personas de una vez, con un solo PDF para firmar", "mdi2c-clipboard-multiple-outline", List.of(
            paso("mdi2c-clipboard-multiple-outline", DORADO, DORADO_D, "1. Primero une los nombres repetidos", "resguardos", "#btnMasResguardos",
                "Quien aparece como «Nombre repetido» no se puede marcar: únelo antes",
                "Está en Bienes › Más › Unir personas repetidas",
                "«2 personas» avisa que ese nombre trae a dos: el resguardo saldría a nombre de ambas"),
            probar(paso("mdi2c-clipboard-check-outline", DORADO, DORADO_D, "2. Marca y registra", "resguardos", "#btnMasResguardos",
                "Está en Resguardos › Más › Resguardos en lote",
                "Elige a la izquierda para ver los bienes de cada quien",
                "«Registrar y generar PDF» le da un folio RSG a cada persona y saca un solo PDF",
                "En «Con bienes sueltos», los que sobran entran al resguardo que su persona ya tiene en esa área; sin la casilla, se le hace otro",
                "Si una falla, las demás siguen, y al final te dice cuál"),
                "Abrir Resguardos en lote", abrir("resguardos", "lote"))));
    }

    /** 1-dic-2026: «me dieron otra silla», asked by the people of the áreas; the fastest way, first. */
    private static Guia cambiarDePersona() {
        return new Guia("cambiar-persona", "Cambiar un bien de persona", "Una sola cosa, dos que se intercambiaron o toda la oficina", "mdi2a-account-switch-outline", List.of(
            paso("mdi2a-account-switch-outline", GUINDA, GUINDA_D, "1. Una cosa a otra persona", "productos", "#btnCambiarPersona",
                "En Bienes busca el bien por su número, selecciónalo y pulsa «Persona» (también con clic derecho › «Cambiar de persona»)",
                "Escribe el nombre: salen primero los de su área. Si no existe, «Persona nueva»",
                "Abajo dice qué pasa: de qué resguardo sale y a cuál entra; si la persona no tiene uno ahí, se le hace. Enter y listo",
                "El bien sigue en su área y con su número. Si se va a otra área, eso es «Transferir»"),
            paso("mdi2s-swap-horizontal", GUINDA, GUINDA_D, "2. Si se las intercambiaron", "productos", "#btnCambiarPersona",
                "Con un bien seleccionado: «Persona» › «Intercambiar con otro bien»",
                "Escribe el número del otro (o el nombre de quien lo tiene): cada uno pasa con la otra persona, en un paso",
                "Si algo no se puede (está prestado, alguien lo movió), no cambia ninguno de los dos"),
            paso("mdi2f-file-document-edit-outline", DORADO, DORADO_D, "3. Lo que se firma", "productos", "#btnCambiarPersona",
                "En «Para firma se imprime» eliges: solo la hoja del cambio, los resguardos completos, las dos o nada por ahora. Se queda como lo dejaste",
                "La hoja «Cambio de resguardante» lleva el bien, quién entrega, quién recibe y sus firmas: se anexa a los dos resguardos",
                "¿Te equivocaste? «Deshacer» en el aviso (o Ctrl + Z): todo regresa, también los resguardos"),
            probar(paso("mdi2a-account-group-outline", VERDE, VERDE_D, "4. Se movió toda la oficina", "resguardos", "#btnMasResguardos",
                "Resguardos › Más › «Reacomodo de un área…»: los bienes a la izquierda, las personas a la derecha",
                "Marca los bienes (o código y Enter) y da clic en quien se los queda; sigue con los demás",
                "Nada se guarda hasta «Guardar los cambios»; cada renglón tiene su «Deshacer» antes de guardar"),
                "Abrir Reacomodo", abrir("resguardos", "reacomodo"))));
    }

    private static Guia transferir() {
        return new Guia("transferir", "Transferir bienes a otra área", "Con un clic, con número nuevo y resguardo", "mdi2d-drag-variant", List.of(
            paso("mdi2d-drag-variant", VERDE, VERDE_D, "1. Elige de dónde y qué", "movimientos", "#btnArrastrar",
                "Movimientos › «Transferir bienes»",
                "Elige el área de origen y marca los bienes: un clic en cada uno, o su código y Enter",
                "Lo marcado sigue marcado aunque busques otro: marca todos los que van a la misma persona, así salen en un solo resguardo"),
            probar(paso("mdi2s-swap-horizontal-bold", VERDE, VERDE_D, "2. Llévalos al área que recibe", "movimientos", "#btnArrastrar",
                "Da clic en la tarjeta del área, o arrástralos a ella",
                "Te pide el motivo y quién los recibe (el cargo se llena solo); salen de su resguardo anterior y se crea el nuevo",
                "Otra vuelta a la misma área ya trae el motivo y la persona",
                "Abajo queda lo transferido, con «Deshacer» por si fue un error",
                "Si alguno no se pudo pasar, el aviso dice por qué y sigue en su resguardo de antes"),
                "Abrir Transferir bienes", () -> { NavigationContext.setPendingTransferir(); ir("movimientos").run(); })));
    }

    private static Guia darDeBaja() {
        return new Guia("baja", "Dar de baja un bien", "Con la solicitud firmada del área", "mdi2a-archive-arrow-down-outline", List.of(
            paso("mdi2f-file-remove-outline", DORADO, DORADO_D, "1. La solicitud y el dictamen", "reportes", "#listaFormatos",
                "Reportes › Solicitud de Baja: búscalo en la lista; sale una página por bien",
                "Si el área técnica lo revisó, también el Dictamen Técnico de Baja",
                "El área los firma y los entrega a Patrimonio"),
            paso("mdi2a-archive-arrow-down-outline", DORADO, DORADO_D, "2. Regístrala", "productos", "#btnMasBienes",
                "En Bienes selecciona el bien y «Dar de baja»; anota el folio de la solicitud",
                "Si tiene un resguardo vigente, primero hay que quitarlo: Resguardos › Ver detalle › «Quitar del resguardo»",
                "Sale del inventario activo pero conserva su historial; se consulta en Bajas")));
    }

    private static Guia prepararFormatos() {
        return new Guia("formatos", "Preparar los formatos oficiales", "Los datos que los PDF necesitan y aún no se han capturado", "mdi2f-file-certificate-outline", List.of(
            probar(paso("mdi2c-cog-outline", GRIS, GRIS_D, "1. Datos del municipio y firmas", "configuracion", null,
                "En Configuración, «Completar los datos» abre una sola ventana: RFC, domicilio y quién firma cada formato",
                "Elaboró y Vo. Bo. van en casi todos; las firmas vacías salen como «Nombre y firma»"),
                "Abrir Datos de los formatos", abrir("configuracion", "formatos")),
            paso("mdi2o-office-building-outline", GRIS, GRIS_D, "2. Titular de cada área", "configuracion", null,
                "En la misma ventana, «Titulares de las áreas»: cada área con su campo, por secretaría",
                "Debajo salen sugerencias (quien firma resguardos ahí como director o titular); un clic lo escribe",
                "Es el responsable en el Anexo V.4: sin él, esa columna sale vacía")));
    }

    private static Guia misBienes() {
        return new Guia("mis-bienes", "Mantener al día los bienes de mi área", "Ubicación, estado físico, descripción y fotos", "mdi2p-package-variant", mas(List.of(
            paso("mdi2v-view-dashboard-outline", GUINDA, GUINDA_D, "1. Ve qué falta", "dashboard", null,
                "En Inicio, «Pendientes de tu área» dice cuántos bienes no tienen foto, ubicación o estado físico",
                "Da clic en esa tarjeta: se abre «Revisar mis bienes» con los que les falta algo, cada uno con «Completar»"),
            paso("mdi2p-package-variant", GUINDA, GUINDA_D, "2. Actualízalo", "productos", null,
                "Selecciona el bien y «Actualizar datos» (Ctrl+E)",
                "Arriba contestas si es de tu área: al guardar queda revisado, aunque no cambies nada más",
                "Cambias ubicación, estado físico, descripción y fotos",
                "La marca, el modelo, la serie y el color: si faltan o están mal, escríbelos como vienen en el equipo y Patrimonio los pone",
                com.sibim.session.Permisos.daDeAltaBienes()
                    ? "Un bien que llegó nuevo lo das de alta tú (guía «Dar de alta un bien nuevo»); dar de baja y los movimientos los hace Patrimonio"
                    : "Un bien nuevo lo dan de alta Patrimonio o tu secretaría; dar de baja y los movimientos los hace Patrimonio")),
            deVersionesAnterioresMisBienes()));
    }

    /** 8-dic-2026: «que los secretarios puedan subir bienes, los directores no». */
    private static Guia darDeAltaUnBien() {
        return new Guia("alta-secretaria", "Dar de alta un bien nuevo", "Lo que llegó a tu secretaría, con su factura", "mdi2p-plus-box-outline", List.of(
            probar(paso("mdi2p-plus-box-outline", GUINDA, GUINDA_D, "1. Abre «Nuevo Bien»", "productos", "#btnNuevoBien",
                "En Bienes, «Nuevo Bien» o Ctrl+N",
                "El área es la de tu secretaría o una de sus direcciones: elígela de la lista",
                "El número lo pone SIBIM al guardar, con las letras del área (TES/97)"),
                "Abrir Bienes", ir("productos")),
            paso("mdi2r-receipt", GUINDA, GUINDA_D, "2. Escribe lo de su factura", "productos", "#btnNuevoBien",
                "Nombre, categoría, marca, modelo y serie; la factura, la fecha y el costo",
                "Quién lo va a tener a su cargo y una foto, si ya la tienes; en «Factura (PDF)», abajo de «Imagen», «Elegir…» pone el PDF de su factura",
                "Si llegaron varios iguales, «Guardar y registrar otro»; en el siguiente, «Copiar de…» (Ctrl+D) pone la factura, el proveedor y la fecha"),
            paso("mdi2b-bell-outline", VERDE, VERDE_D, "3. Patrimonio lo revisa", "productos", null,
                "Al guardar, el bien ya está en tu lista con su número",
                "A Patrimonio le llega el aviso en su campana: lo revisa y, si algo no cuadra, lo corrige",
                "Después tú mantienes al día su ubicación, estado físico, descripción y fotos; su etiqueta la imprimes en Bienes › Más › «Imprimir etiquetas»")));
    }

    private static Guia pedirBaja() {
        return new Guia("pedir-baja", "Pedir la baja de un bien", "La solicitud y el dictamen para Patrimonio", "mdi2f-file-remove-outline", mas(List.of(
            paso("mdi2f-file-remove-outline", DORADO, DORADO_D, "1. Genera la solicitud", "reportes", "#listaFormatos",
                "Reportes › Solicitud de Baja: busca el bien; código y Enter lo marca",
                "Sale una página por bien, lista para firmar"),
            paso("mdi2f-file-certificate-outline", DORADO, DORADO_D, "2. El dictamen, si aplica", "reportes", "#listaFormatos",
                "Dictamen Técnico de Baja: lo llena el área técnica que revisó el bien",
                "Entrega todo firmado a Patrimonio, que registra la baja")), deVersionesAnterioresPedirBaja()));
    }

    private static Guia recibirBienes() {
        return new Guia("recibir", "Recibir bienes transferidos", "Confirma que ya tienes lo que te enviaron", "mdi2b-bell-outline", List.of(
            paso("mdi2b-bell-outline", GUINDA, GUINDA_D, "Confirma lo que llegó", "dashboard", null,
                "Cuando Patrimonio te transfiere un bien, aparece «Bienes por recibir» en la campana y en Inicio",
                "Ábrelo y confirma cuando lo tengas físicamente",
                "Lo que tu área necesite se pide a Finanzas, fuera de SIBIM")));
    }

    /** Was in Novedades until 1.0.28 (steps of 1.0.25 and before), now a guide of its own. */
    private static Guia areasYAvance() {
        List<Paso> p = new ArrayList<>();
            // 8-dic-2026: 1.0.48, «que los secretarios puedan subir bienes, los directores no» (in Novedades until 1.0.50).
            p.add(probar(paso("mdi2p-plus-box-outline", GUINDA, GUINDA_D, "Las secretarías dan de alta sus bienes", "productos", null,
                "Las cuentas de las secretarías (y Presidencia) tienen «Nuevo Bien»: dan de alta lo que les llega, en su secretaría o en sus direcciones; las direcciones no",
                "Llenan todo, como tú; el número lo pone SIBIM con las letras del área, y la etiqueta la sigues pegando y marcando tú",
                "Te llega el aviso en la campana y en «Por hacer»: «Ver el bien» y «Revisado»; si son varios, «Todos revisados». Lo que no cuadre lo corriges en Bienes, como siempre",
                "Después del alta ellas solo cambian ubicación, estado físico, descripción y fotos"),
                "Abrir Bienes", ir("productos")));
            p.add(paso("mdi2s-stairs-up", VERDE, VERDE_D, "Avance de las áreas", "organigrama", "#btnAvanceAreas",
                "Cada área da tres pasos: 1 entrar a SIBIM, 2 revisar sus bienes y llenar lo que falte, 3 confirmar sus etiquetas",
                "En el organigrama cada área lleva sus pasos 1·2·3; verde es hecho, dorado es a medias",
                "Un clic en los pasos de un área abre su detalle; «Avance de las áreas» las muestra todas, por dependencia",
                "Arriba, cinco tarjetas dicen cuántas van en cada paso (un clic filtra); cada área dice si ya tiene cuenta",
                "Si un área dice que un bien no es suyo, aparece en «Por hacer» para que lo revises"));
            p.add(probar(paso("mdi2s-stairs-up", VERDE, VERDE_D, "El avance de las áreas, más claro", "organigrama", "#btnAvanceAreas",
                "Arriba, cinco tarjetas: cuántas áreas faltan por entrar, cuántas revisan sus bienes, cuántas ponen etiquetas y cuántas terminaron; un clic filtra",
                "Las áreas van agrupadas por secretaría, cada una con sus tres pasos en una sola barra",
                "Cada área dice si ya tiene cuenta: sin cuenta no puede entrar; «Crear las cuentas» te lleva a hacerlo",
                "Un clic en un área abre su detalle, con el botón del paso que le toca resaltado",
                "En el detalle, el paso 3 abre «Etiquetas por área» ya en esa área: imprimes sus etiquetas y marcas las pegadas"),
                "Abrir el avance", abrir("organigrama", "avance")));
            p.add(paso("mdi2a-account-multiple-outline", GUINDA, GUINDA_D, "Cuentas de las áreas, antes de crearlas", "configuracion", null,
                "Configuración › Usuarios › «Cuentas por área» (o «Crear las cuentas» en el Avance) ahora abre una lista",
                "Cada área dice qué usuario le toca, qué podrá ver y si ya entró",
                "Marca con su casilla cuáles crear: todas de una vez o unas cuantas",
                "Sale un PDF con una hoja para entregar a cada área: su usuario, su contraseña y qué hacer el primer día; la primera es tu control",
                "Si un área pierde su contraseña, «Contraseña nueva» le da otra con su propia hoja"));
            p.add(paso("mdi2c-clipboard-check-multiple-outline", DORADO, DORADO_D, "Revisar bienes, más fácil para las áreas", "organigrama", "#btnAvanceAreas",
                "Cuando un área revisa sus bienes, cada renglón tiene «Sí es» / «No es», «Ya la tiene» y «Completar»",
                "Ya no hace falta Ctrl ni Shift: varios se marcan con su casilla",
                "Debajo del nombre sale marca, modelo, serie y ubicación, para reconocerlo",
                "Cada respuesta se puede deshacer; tú lo ves desde el detalle de cada área en «Avance de las áreas»"));
            p.add(probar(paso("mdi2a-alert-circle-outline", DORADO, DORADO_D, "Los avisos «No es de mi área», ahí mismo", "dashboard", null,
                "Cuando un área dice que un bien no es suyo, en «Por hacer» de tu Inicio sale «Revisar avisos», con lo que escribió",
                "Cada aviso tiene «Pasar a otra área»: abre Transferir con ese bien ya marcado y el aviso como motivo",
                "«Es suyo» se lo regresa a «Por revisar» con un mensaje tuyo, que el área lee junto al bien",
                "«Ver» abre su ficha: quién lo tenía, sus fotos y sus movimientos; cada cosa se puede deshacer",
                "Si el área dice que se dio de baja, también sale «Darlo de baja», con lo que escribió como motivo"),
                "Abrir los avisos", abrir("productos", "observados")));
            p.add(paso("mdi2f-file-remove-outline", GUINDA, GUINDA_D, "Las áreas piden la baja por SIBIM", "bajas", null,
                "Cuando un área pide la baja de un bien te llega el aviso en la campana, en «Por hacer» y aquí en Bajas",
                "El área entrega el formato firmado en Recursos Materiales y Patrimonio: «Recibí el formato» anota su folio",
                "«Revisar» abre cada solicitud: «Ver el bien», «Dar de baja» (con su motivo y el folio ya escritos) o «No procede» con el porqué",
                "El área ve tu respuesta en su Inicio, y si le falta entregar el formato"));
        p.addAll(deVersionesAnterioresAreas());
        return new Guia("areas-avance", "Las áreas: cuentas, avance y avisos", "Crear sus cuentas, ver cómo van y atender lo que te avisan", "mdi2s-stairs-up", p);
    }

    /** Was in Novedades until 1.0.28 (steps of 1.0.25 and before), now a guide of its own. */
    private static Guia resguardosAlDia() {
        List<Paso> p = new ArrayList<>();
            p.add(paso("mdi2c-clipboard-search-outline", DORADO, DORADO_D, "Buscar en Resguardos", "resguardos", "#searchField",
                "Busca por persona, folio, área o el código de un bien: te dice en qué resguardo está",
                "Sin acentos también lo encuentra",
                "Abajo, al seleccionar uno: Ver detalle, Ver a la persona, PDF y Cancelar resguardo",
                "En el detalle ya se leen el código y el valor de cada bien, y puedes reimprimir el PDF"));
            p.add(probar(paso("mdi2c-call-merge", DORADO, DORADO_D, "Juntar resguardos de una persona", "resguardos", "#btnMasResguardos",
                "Está en Resguardos › Más › Juntar resguardos de una persona",
                "Quien tiene varios resguardos en la misma área aparece primero, con cuántos tiene",
                "Marca los que se juntan: quedan cancelados como se firmaron y se hace uno nuevo con todos sus bienes",
                "Imprime el nuevo para que lo firme"),
                "Abrir Juntar resguardos", abrir("resguardos", "juntar")));
            p.add(paso("mdi2a-account-switch-outline", GUINDA, GUINDA_D, "Pasar un resguardo a otra persona", "resguardos", "#btnMasResguardos",
                "Si alguien se da de baja y sus bienes se quedan en el área: selecciona su resguardo y ve a Más › Pasar a otra persona",
                "Elige a quien los recibe y escribe el motivo; también funciona con clic derecho sobre el resguardo",
                "Se cancelan todos sus resguardos de esa área, con una nota de a quién pasaron, y sale uno nuevo para firmar",
                "Si quien recibe ya tenía resguardo en esa área, queda todo en uno solo"));
            p.add(paso("mdi2f-file-document-outline", GUINDA, GUINDA_D, "Resguardo con marca, serie y precio", "productos", "#searchField",
                "La lista de bienes del resguardo trae Marca, Serie y Precio, con el Total al final",
                "Ya no lleva Tipo de bien, Asignación ni Color",
                "En un lote, el precio es el total y abajo dice cuántas piezas por cuánto",
                "Las áreas ven la marca y la serie, pero no el precio"));
            p.add(paso("mdi2c-car-outline", VERDE, VERDE_D, "El resguardo de un vehículo", "productos", "#searchField",
                "Busca el vehículo en Bienes, márcalo y pulsa «Resguardo PDF» en la barra de abajo",
                "Sale la hoja oficial del vehículo: sus datos, fotos, la responsiva y las tres firmas",
                "Antes solo salían los de todos los vehículos juntos, en Reportes › Parque Vehicular",
                "En Configuración del Sistema escribe el RFC, el domicilio y quién firma Elaboró y Vo. Bo.; el color se escribe a mano"));
        p.addAll(deVersionesAnterioresPersonas());
        return new Guia("resguardos-al-dia", "Resguardos: buscar, juntar y pasar", "Encontrar un resguardo, juntar los de una persona o pasarlos a otra", "mdi2c-clipboard-search-outline", p);
    }

    /** Was in Novedades until 1.0.28 (steps of 1.0.25 and before), now a guide of its own. */
    private static Guia encontrarYCorregir() {
        List<Paso> p = new ArrayList<>();
            p.add(paso("mdi2t-tag-text-outline", VERDE, VERDE_D, "Buscar por el número anterior", "productos", "#searchField",
                "En Bienes y con Ctrl+K encuentras un bien por el número que trae pegado, el del inventario anterior",
                "Un número de SIBIM de antes del 9 de diciembre también: arriba de la lista dice cuál es ahora",
                "Sin acentos y en cualquier orden («silla negro tesoreria»); también por placas, serie o factura",
                "En el Conteo físico, en Transferir y con el lector, el número anterior también sirve"));
            p.add(paso("mdi2m-magnify", VERDE, VERDE_D, "Escribe en los filtros", "productos", "#resguardanteFilter",
                "En los filtros de área, persona y categoría ya puedes escribir para encontrarla rápido",
                "Cada palabra cuenta, sin acentos; Enter toma la primera",
                "Borra lo escrito para volver a ver todos"));
            p.add(paso("mdi2p-pencil", GUINDA, GUINDA_D, "Editar sin pasar por los pasos", "productos", "#btnEditar",
                "Al editar, «Guardar cambios» siempre está a la vista, en cualquier sección",
                "«Guardar y abrir…» pasa al bien de abajo en la misma sección: para corregir muchos seguidos",
                "El detalle del bien ya trae «Editar», y al registrar uno nuevo puedes seguir con «Guardar y registrar otro»",
                "Marca, modelo y serie tienen «No tiene»: ya no hace falta escribir «SIN MARCA»",
                "Al escribir el resguardante te sugiere los nombres que ya existen"));
            p.add(paso("mdi2c-calendar-clock", VERDE, VERDE_D, "La columna Garantía", "productos", "#statusChipsBar",
                "En Bienes, la que decía «Estado: Activo» en todos era la garantía: ahora se llama así",
                "Dice «Vencida» si ya venció y «—» si el bien no tiene garantía",
                "El filtro de abajo es «Garantía: Todos · Sin vencer · Vencida»"));
            p.add(paso("mdi2n-numeric", GUINDA, GUINDA_D, "Los números ya no se repiten", "productos", "#searchField",
                "El número de un bien dado de baja o transferido ya no se le da a otro bien",
                "El siguiente bien de un área toma el número que sigue, o el que dejó libre uno que se borró porque se registró por error",
                "Si deshaces una transferencia o reactivas un bien, vuelve con su mismo número"));
            p.add(probar(paso("mdi2c-calculator-variant-outline", GUINDA, GUINDA_D, "Costo de los lotes", "productos", "#btnMasBienes",
                "Bienes › Más › Costo de los lotes: los bienes de varias piezas, de mayor a menor total",
                "Si el costo capturado es el total de la factura, «Es el total del lote» lo divide entre las piezas",
                "Si te equivocas, «Deshacer» en el mismo renglón lo regresa"),
                "Abrir Costo de los lotes", abrir("productos", "lotes")));
            p.add(probar(paso("mdi2c-card-account-details-outline", GUINDA, GUINDA_D, "Solo el nombre, sin Lic. ni Ing.", "productos", "#btnMasBienes",
                "Bienes › Más › Quitar títulos de los nombres: ves cómo queda cada uno antes de cambiarlo",
                "Desde ahora los nombres se guardan sin título al escribirlos",
                "Los resguardos cancelados y los bienes dados de baja se quedan como se firmaron"),
                "Abrir Quitar títulos", abrir("productos", "titulos")));
            p.add(probar(paso("mdi2a-account-edit-outline", DORADO, DORADO_D, "Corregir el nombre de una persona", "reportes", "#listaListados .report-row",
                "Busca a la persona en «Resguardos por resguardante» y pulsa «Corregir nombre»",
                "Se corrige de una vez en sus bienes, sus resguardos vigentes y donde sea titular de área",
                "Es para cómo está escrito el nombre. Si los bienes los tiene ahora otra persona, usa «Pasar a otra persona», ahí mismo: se hace un resguardo nuevo para firma",
                "Al terminar, «Deshacer» lo regresa"),
                "Abrir el reporte", abrir("reportes", "resguardante")));
            p.add(paso("mdi2p-paw-outline", VERDE, VERDE_D, "Activos Biológicos", "categorias", null,
                "Categoría nueva para animales y plantas del municipio (cuenta CONAC 1.2.4.8)",
                "En la clave armonizada de cada bien puedes poner su subcuenta: perros 1.2.4.8.7, caballos 1.2.4.8.6…"));
        // 10-dic-2026: 1.0.51; in Novedades until 1.0.63.
        p.add(probar(borrarPorError(), "Abrir Bienes", ir("productos")));
        p.addAll(deVersionesAnterioresCorregir());
        return new Guia("bienes-corregir", "Encontrar y corregir bienes", "Buscar por el número viejo, filtrar escribiendo y corregir datos de una vez", "mdi2m-magnify", p);
    }

    /** Was in Novedades until 1.0.28 (steps of 1.0.25 and before), now a guide of its own. */
    private static Guia formatosYReportes() {
        List<Paso> p = new ArrayList<>();
            // 7-dic-2026: 1.0.43, the window after a PDF and the charts of Reportes (in Novedades until 1.0.50).
            p.add(probar(ventanaDelPdf(
                "«Imprimir» abre la ventana de impresión de Windows (impresora, copias, qué hojas, por ambos lados) y lo manda directo; si la hoja no cabe en el papel, se ajusta como en el visor",
                "«Guardar como…» propone «Resguardo 07-12-2026.pdf», abre en la última carpeta que usaste y dice ahí mismo dónde quedó, con «Ver en la carpeta»",
                "En Excel, «Abrir en Excel» va primero; «Ver en la carpeta» y «Copiar ruta» están en «Más»"),
                "Abrir Reportes", ir("reportes")));
            p.add(probar(graficasDeUnVistazo(true), "Abrir Reportes", ir("reportes")));
            p.add(paso("mdi2m-magnify", GUINDA, GUINDA_D, "Busca un reporte", "reportes", "#buscarReporte",
                "Arriba en Reportes escribe lo que necesitas: vehículos, baja, resguardo, CONAC…",
                "Encuentra también lo que está dentro de un menú, como el resguardo de cada vehículo",
                "Sin acentos también lo encuentra"));
            p.add(paso("mdi2d-draw", DORADO, DORADO_D, "Firmas: el nombre y abajo el cargo", "configuracion", "#tfFirmaElabora",
                "En todos los formatos que se firman va el nombre de la persona y debajo su cargo",
                "En Configuración del Sistema escribe quién firma: Elaboró, Vo. Bo., Síndico, Jefe de Inventarios, Tesorero, Contador y Presidente",
                "Si un nombre queda vacío, el formato dice «Nombre y firma» para escribirlo a mano"));
            p.add(paso("mdi2s-scale-balance", VERDE, VERDE_D, "Reportes para Tesorería y Transparencia", "reportes", "#listaFormatos .report-row",
                "«Saldos por cuenta contable (CONAC)»: costo, depreciación y valor en libros por cuenta, para cuadrar con Tesorería",
                "«Relación de Bienes Muebles (para publicar)»: el formato CONAC con código, descripción y valor en libros, sin datos personales",
                "Los dos salen en PDF y en Excel"));
        p.addAll(deVersionesAnterioresReportes());
        return new Guia("reportes", "Formatos y reportes", "Encontrar un reporte, quién firma y los de Tesorería", "mdi2f-file-chart-outline", p);
    }

    /** Was in Novedades until 1.0.28 (steps of 1.0.25 and before), now a guide of its own. */
    private static Guia transferenciasYBajas() {
        List<Paso> p = new ArrayList<>();
            p.add(probar(paso("mdi2d-drag-variant", VERDE, VERDE_D, "Transferir varios de una vez", "movimientos", "#btnArrastrar",
                "Un clic marca cada bien, ya no hace falta Ctrl; lo marcado sigue marcado aunque busques otro",
                "Escribe el código y Enter lo marca: así juntas varios y salen en un solo resguardo",
                "A la misma área, la siguiente vuelta ya trae el motivo y la persona",
                "Si la persona ya tiene resguardo en esa área, se agregan al suyo de más bienes en lugar de hacer uno más, aunque escribas su nombre con otro título",
                "Si escribes un nombre casi igual a uno que ya existe, te pregunta si es esa persona"),
                "Abrir Transferir", () -> { NavigationContext.setPendingTransferir(); ir("movimientos").run(); }));
            p.add(paso("mdi2i-inbox-arrow-down-outline", DORADO, DORADO_D, "Por recibir, por área", "movimientos", "#btnPorRecibir",
                "Las transferencias que el área no ha confirmado, juntas por área",
                "Cuando te llegue su acuse firmado en papel, «Confirmar las N» las da por recibidas de una vez",
                "Queda registrado con tu nombre y «acuse en papel»"));
            p.add(paso("mdi2l-lock-check-outline", DORADO, DORADO_D, "Bajas definitivas", "bajas", "#pestanas",
                "En Bajas, las pestañas: «En proceso» son las dadas de baja; «Definitivas», las que ya se destruyeron, donaron o subastaron",
                "Selecciona una o varias y «Baja definitiva» pide la fecha y el documento que la autoriza",
                "Una baja definitiva ya no se puede reactivar"));
        return new Guia("transferencias-bajas", "Transferencias y bajas", "Varios bienes de una vez, lo que falta por recibir y las bajas definitivas", "mdi2s-swap-horizontal-bold", p);
    }

    /** Was in Novedades until 1.0.28 (steps of 1.0.25 and before), now a guide of its own. */
    private static Guia masComodo() {
        List<Paso> p = new ArrayList<>();
            p.add(paso("mdi2f-format-list-checks", GUINDA, GUINDA_D, "«Por hacer» en Inicio", "dashboard", "#porHacerSection",
                "Lo que le falta al inventario, con su número real",
                "Un clic te lleva a la pantalla que lo resuelve; lo que ya quedó deja de aparecer"));
            p.add(paso("mdi2g-gesture-tap-button", VERDE, VERDE_D, "Botones que dicen lo que hacen", null, null,
                "Al confirmar, el botón dice la acción: «Cancelar el resguardo», «Descartar cambios», «Abrir el PDF»",
                "Lo que no tiene vuelta sale en rojo, y Enter no lo aprieta por costumbre",
                "Si algo falla, el aviso lo dice en palabras: sin conexión, dato repetido, sin permiso",
                "El «Deshacer» de los avisos también funciona con Ctrl+Z, y el aviso espera mientras tengas el mouse encima"));
            p.add(paso("mdi2s-speedometer", DORADO, DORADO_D, "Modo ligero para computadoras lentas", "configuracion", "#chkModoLigero",
                "En una computadora sin buena tarjeta de video quita sombras y animaciones: las pantallas y el tutorial ya no se traban",
                "SIBIM lo enciende solo si nota que la computadora va lenta",
                "Está en Configuración › Accesibilidad y rendimiento, por si lo quieres encender o apagar"));
        p.addAll(deVersionesAnterioresComodo());
        return new Guia("comodo", "SIBIM más cómodo", "Por hacer, avisos que se deshacen y una computadora lenta", "mdi2g-gesture-tap-button", p);
    }
}
