package com.sibim.util;

import com.sibim.util.GuiaEscena.Campo;
import com.sibim.util.GuiaEscena.Fila;
import com.sibim.util.GuiaEscena.Pieza;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static com.sibim.util.GuiaEscena.*;

/**
 * Which animation goes with each step of the guides ({@link GuiaEscena} draws them). By the step's
 * title: {@code GuiaEscenasTest} fails when a step is renamed and its scene would be lost. The people,
 * the numbers and the bienes are made up.
 */
final class GuiaEscenas {

    private GuiaEscenas() {}

    private static final String ANA = "ANA EJEMPLO", LUIS = "LUIS PRUEBA", EVA = "EVA MUESTRA";
    private static final String SILLA = "mdi2s-seat-outline", COMPU = "mdi2l-laptop", ESCRITORIO = "mdi2d-desk", CARRO = "mdi2c-car-outline";

    private static final Map<String, Supplier<GuiaEscena>> POR_TITULO = new HashMap<>();

    private static void para(Supplier<GuiaEscena> escena, String... titulos) {
        for (String t : titulos)
            if (POR_TITULO.put(t, escena) != null) throw new IllegalStateException("Dos escenas para «" + t + "»");
    }

    /** The scene of a step, or null when its words are enough. */
    static GuiaEscena de(String titulo) {
        Supplier<GuiaEscena> s = POR_TITULO.get(titulo);
        if (s == null && titulo != null && titulo.startsWith("¡Hola,")) s = POR_TITULO.get("Bienvenido a SIBIM");
        return s == null ? null : s.get();
    }

    static Set<String> titulos() { return POR_TITULO.keySet(); }

    static {
        // Cambiar un bien de persona
        para(GuiaEscenas::cambiarDePersona, "1. Una cosa a otra persona", "Cambiar de persona, una sola cosa", "Quién tiene cada cosa");
        para(GuiaEscenas::intercambio, "2. Si se las intercambiaron");
        para(GuiaEscenas::loQueSeFirma, "3. Lo que se firma");
        para(GuiaEscenas::reacomodo, "4. Se movió toda la oficina");
        // Transferir, recibir, bajas
        para(GuiaEscenas::elegirBienes, "1. Elige de dónde y qué");
        para(GuiaEscenas::transferir, "2. Llévalos al área que recibe", "Transferir varios de una vez");
        para(GuiaEscenas::recibir, "Confirma lo que llegó", "Por recibir, por área");
        para(GuiaEscenas::movimientos, "Movimientos", "Movimientos y Depreciación, a la vista");
        para(GuiaEscenas::solicitudDeBaja, "1. La solicitud y el dictamen", "1. Genera la solicitud", "2. El dictamen, si aplica", "Pedir una baja es más fácil", "Pide una baja",
            "Las áreas piden la baja por SIBIM");
        para(GuiaEscenas::baja, "2. Regístrala", "Bajas definitivas");
        para(GuiaEscenas::candidatosABaja, "Candidatos a baja");
        // Resguardos
        para(GuiaEscenas::abrirNuevo, "1. Abre Nuevo Resguardo");
        para(GuiaEscenas::elegirPersona, "2. Elige a la persona", "Busca a la persona");
        para(GuiaEscenas::guardarResguardo, "3. Revisa y guarda", "De PENDIENTE a vigente");
        para(GuiaEscenas::elegirResguardos, "Elige qué imprimir", "Resguardo con marca, serie y precio");
        para(GuiaEscenas::enLote, "2. Marca y registra");
        para(GuiaEscenas::juntarResguardos, "Juntar resguardos de una persona");
        para(GuiaEscenas::pasarResguardo, "Pasar un resguardo a otra persona");
        para(() -> buscar("TES/40", "Un resguardo se encuentra también por el número de un bien"), "Buscar en Resguardos");
        para(GuiaEscenas::documentos, "Documentos");
        // Buscar y filtrar
        para(() -> buscar("1520", "El buscador encuentra el bien por su número anterior"), "Buscar por el número anterior");
        para(GuiaEscenas::filtro, "Escribe en los filtros");
        para(GuiaEscenas::reporte, "Reportes", "Busca un reporte", "Reportes para Tesorería y Transparencia");
        para(GuiaEscenas::bienes, "Bienes");
        // Corregir y completar
        para(GuiaEscenas::siguiente, "Corregir varios", "2. Escribe y pulsa Enter", "Completar datos, con más datos");
        para(GuiaEscenas::registrarVarios, "Registrar varios", "Copiar lo del bien anterior");
        para(GuiaEscenas::formulario, "El formulario, en el orden de la factura", "Editar sin pasar por los pasos", "Menos tecleo en el formulario", "Menos tecleo",
            "2. Escribe lo de su factura");
        // Las secretarías dan de alta (8-dic-2026)
        para(GuiaEscenas::altaDeSecretaria, "Das de alta los bienes de tu secretaría", "1. Abre «Nuevo Bien»");
        para(GuiaEscenas::avisoDeAlta, "Las secretarías dan de alta sus bienes", "3. Patrimonio lo revisa");
        para(GuiaEscenas::elegirArea, "1. Ábrelo y elige un área", "1. Elige qué contar");
        para(GuiaEscenas::seguro, "Lo seguro, de una vez", "4. De muchos a la vez");
        para(GuiaEscenas::porFactura, "Completar por factura", "Lo mismo para toda la factura");
        para(GuiaEscenas::leerArchivo, "El folio fiscal, sin teclearlo", "Las facturas en PDF");
        para(GuiaEscenas::porGrupos, "Completar por grupos", "Tomar de los del mismo nombre", "El nombre nuevo, a los que se llamaban igual");
        para(GuiaEscenas::color, "El color que ya dice su nombre", "El tipo y el color que ya se saben");
        para(() -> antesYAhora("La factura se escribe como viene en su XML", "Factura", "CFDI905", "CFDI 905", "A667", "A 667"), "Las facturas, escritas igual");
        para(() -> antesYAhora("Lo mismo escrito de dos formas queda de una sola", "Proveedor", "PAPELERIA SOL", "PAPELERÍA SOL", "Papeleria  Sol", "PAPELERÍA SOL"),
            "Lo escrito de dos formas", "Folios fiscales y proveedores en orden");
        para(() -> antesYAhora("El nombre queda sin título", "Resguardante", "LIC. " + ANA, ANA, "ING. " + LUIS, LUIS), "Solo el nombre, sin Lic. ni Ing.");
        para(GuiaEscenas::corregirNombre, "Corregir el nombre de una persona");
        para(GuiaEscenas::mismaUOtra, "¿La misma persona, u otra?");
        para(GuiaEscenas::unir, "Personas repetidas", "1. Primero une los nombres repetidos");
        para(GuiaEscenas::mismoBien, "Son el mismo bien", "¿Ya está registrado?");
        para(() -> antesYAhora("Dos bienes con la misma serie: se corrige la que estaba mal", "Serie", "SN-4471", "SN-4471", "SN-4471 ", "SN-4417"), "Series repetidas");
        para(GuiaEscenas::cambiarDatosDeVarios, "Cambiar datos de varios bienes a la vez", "Los datos de cada vehículo, en su campo");
        para(GuiaEscenas::pregunta, "Pregunta antes de guardar");
        para(GuiaEscenas::vidaUtil, "3. La vida útil, de una vez", "La vida útil, con el criterio del municipio", "El valor residual y el costo de su compra");
        para(GuiaEscenas::lote, "Costo de los lotes");
        para(() -> elegirDeLista("El tipo de bien se elige de una lista", "Tipo de bien", "MUEBLE", "INMUEBLE", "VEHÍCULO"), "El tipo de bien, de una lista");
        para(() -> elegirDeLista("Los animales tienen su categoría", "Categoría", "ACTIVOS BIOLÓGICOS", "CÓMPUTO", "MUEBLES"), "Activos Biológicos");
        para(GuiaEscenas::numeros, "Los números ya no se repiten");
        para(GuiaEscenas::garantia, "La columna Garantía", "Alertas");
        // Fotos, etiquetas y QR
        para(GuiaEscenas::fotosDeCarpeta, "Las fotos de una carpeta");
        para(GuiaEscenas::fotoYSerie, "La foto, junto a su serie");
        para(GuiaEscenas::fotoPrincipal, "La foto nueva, la principal");
        para(GuiaEscenas::listaParaFotos, "La lista para tomar las fotos");
        para(GuiaEscenas::fotosRepetidas, "Fotos repetidas");
        para(GuiaEscenas::etiquetas, "1. Elige el área y los bienes", "2. Imprime y confirma");
        para(GuiaEscenas::qr, "Los QR, hechos para el teléfono");
        // Conteo
        para(GuiaEscenas::conteo, "2. Marca lo que tengas enfrente");
        para(GuiaEscenas::noCoincide, "3. Anota lo que no coincida");
        para(GuiaEscenas::finalizarConteo, "4. Finaliza cuando termines");
        // Áreas
        para(GuiaEscenas::organigrama, "Organigrama y avance de las áreas", "El Organigrama dice más");
        para(GuiaEscenas::avance, "Avance de las áreas", "El avance de las áreas, más claro", "Tu avance, en tres pasos", "1. Ve qué falta");
        para(GuiaEscenas::revisarMisBienes, "Revisar bienes, más fácil para las áreas", "Revisa tus bienes con el teclado");
        para(GuiaEscenas::noEsDelArea, "Los avisos «No es de mi área», ahí mismo");
        para(GuiaEscenas::cuentas, "Cuentas de las áreas, antes de crearlas");
        para(GuiaEscenas::cuentaCompartida, "Cuenta compartida", "Tu usuario ya está escrito");
        para(GuiaEscenas::separarArea, "Separar un área en una nueva");
        para(GuiaEscenas::actualizarDatos, "2. Actualízalo");
        para(GuiaEscenas::quienTieneLosBienes, "Tu Inicio dice quién tiene los bienes");
        para(GuiaEscenas::actividadReciente, "Inicio y Alertas dicen más");
        para(GuiaEscenas::contestarAlActualizar, "Al actualizar un bien, ya queda revisado", "Las áreas contestan al actualizar un bien");
        para(GuiaEscenas::municipio, "1. Datos del municipio y firmas", "2. Titular de cada área", "Firmas: el nombre y abajo el cargo");
        // Vehículos
        para(GuiaEscenas::vehiculos, "La situación de los vehículos", "Un solo vehículo o una sola área", "El resguardo de un vehículo");
        // El sistema
        para(GuiaEscenas::bienvenida, "Bienvenido a SIBIM", "Lo nuevo en esta versión");
        para(GuiaEscenas::porHacer, "Inicio", "«Por hacer» en Inicio", "«Por hacer», en orden", "Más avisos en «Por hacer»",
            "De abrir a trabajar, todo seguido");
        para(GuiaEscenas::menuMas, "Muchos bienes a la vez", "Más ordenado");
        para(GuiaEscenas::sinInternet, "Sin internet", "Cuando vuelve el internet");
        para(GuiaEscenas::atajos, "Atajos que ahorran tiempo", "Con el teclado");
        para(GuiaEscenas::deshacer, "Botones que dicen lo que hacen", "Todo más parejo", "Detalles que se arreglaron");
        para(GuiaEscenas::textoGrande, "Menos tecleo y texto más grande", "Más fácil de leer", "Se lee mejor", "Se ve mejor");
        para(GuiaEscenas::masEspacio, "Más espacio, menos bajar", "Más espacio donde hacía falta", "Las ventanas, más claras");
        para(GuiaEscenas::historial, "El detalle, más claro");
        para(GuiaEscenas::bienesConFoto, "Bienes, con su foto y lo que le falta");
        para(GuiaEscenas::listasConDibujos, "Las demás listas, con dibujos y pestañas");
        para(GuiaEscenas::auditoria, "Auditoría, como una historia");
        para(GuiaEscenas::conTeclado, "Más fácil con el teclado");
        para(GuiaEscenas::guiaImpresa, "La guía para imprimir, con ejemplos");
        para(GuiaEscenas::loPocoUsado, "Lo que casi no se usaba, ya funciona");
        para(GuiaEscenas::movimientosALaVista, "Movimientos, con todo a la vista");
        para(GuiaEscenas::tarjetasParejas, "Las Tarjetas del Organigrama, parejas");
        para(GuiaEscenas::resguardosALaVista, "Resguardos, con todo a la vista");
        para(GuiaEscenas::categoriasJuntas, "Categorías, más juntas");
        para(GuiaEscenas::documentosALaVista, "Préstamos, Comodatos y Entrega-recepción, a la vista");
        para(GuiaEscenas::depreciacionTabla, "La tabla de Depreciación, en dos líneas");
        para(GuiaEscenas::prestar, "Prestar varios a la vez");
        para(GuiaEscenas::temporal, "En lo que llega la persona nueva");
        para(GuiaEscenas::loQueSeFirma, "Resguardo con fotografías, cilindraje y borrar un error", "Acta de entrega de quien se va");
        para(GuiaEscenas::avisos, "Avisos que dicen lo que te toca");
        para(GuiaEscenas::ligero, "Modo ligero para computadoras lentas");
        // 1.0.42 (4-dic-2026)
        para(GuiaEscenas::sinRayas, "Sin rayas de color a los lados");
        para(GuiaEscenas::tableroDePrestamos, "El tablero de Préstamos, con sus colores");
        para(GuiaEscenas::serieEnElInventario, "La serie en el Inventario por Área");
        para(GuiaEscenas::instalador, "El instalador, en español");
        para(GuiaEscenas::ventanaDelPdf, "La ventana del PDF, con su hoja");
        para(GuiaEscenas::graficasDeUnVistazo, "Las gráficas de Reportes, de un vistazo");
        // 1.0.50 (9-dic-2026): the factura of a bien, in PDF, and the clave SIACOR
        para(GuiaEscenas::abrirElBien, "1. Abre el bien");
        para(GuiaEscenas::elegirFacturaPdf, "2. Elige el PDF de su factura", "La factura del bien, en PDF");
        para(GuiaEscenas::facturaASuCompra, "3. Guarda y pásala a su compra");
        para(GuiaEscenas::verFactura, "4. Ábrela cuando la necesites");
        para(GuiaEscenas::claveSiacor, "La clave SIACOR de cada bien");
        // 1.0.70 (17-dic-2026)
        para(GuiaEscenas::datosDeLasAreas, "La marca y la serie que escriben las áreas");
        para(GuiaEscenas::titularQueEntrega, "Cuando el titular entrega sus bienes");
        para(GuiaEscenas::quienUsaLaCuenta, "Quién usa la cuenta de Patrimonio");
        para(GuiaEscenas::escribeLaMarcaYLaSerie, "Escribe la marca y la serie de tus bienes");
        // 1.0.69 (16-dic-2026, tarde)
        para(GuiaEscenas::clavesDeVariasPiezas, "Varias claves SIACOR en un bien");
        para(GuiaEscenas::costoATodaLaFactura, "El costo corregido, a todos los iguales de su factura");
        // 1.0.68 (16-dic-2026, tarde)
        para(GuiaEscenas::etiquetasSiempreAlDia, "Las etiquetas, siempre con su número");
        // 1.0.67 (16-dic-2026, tarde)
        para(GuiaEscenas::avisosConLaBaja, "Darlo de baja desde el aviso del área");
        para(GuiaEscenas::noEsDeMiAreaDeUnClic, "«No es de mi área», de un clic");
        // 1.0.66 (16-dic-2026)
        para(GuiaEscenas::clavesDesdeElExcel, "Claves SIACOR desde su Excel");
        para(GuiaEscenas::siUnaTransferenciaFalla, "Si un bien no se puede transferir, no se pierde");
        // 1.0.64 (15-dic-2026, tarde)
        para(GuiaEscenas::masEtiquetasPorHoja, "Más etiquetas en cada hoja");
        para(GuiaEscenas::imprimirResguardo, "Las áreas imprimen sus resguardos y etiquetas", "Imprime el resguardo de cada persona", "Desde tu Inicio, de un clic");
        para(GuiaEscenas::imprimeTusEtiquetas, "Imprime las etiquetas de tus bienes");
        // 1.0.63 (15-dic-2026)
        para(GuiaEscenas::versionNuevaALaVista, "La versión nueva, a la vista");
        para(GuiaEscenas::unaClaveUnBien, "Una clave SIACOR, un solo bien");
        para(GuiaEscenas::versionDeCadaArea, "Qué versión tiene cada área");
        para(GuiaEscenas::tuNombreYaEscrito, "Tu nombre ya está escrito");
        // 1.0.62 (14-dic-2026)
        para(GuiaEscenas::buscarComoTeAcuerdes, "Busca como te acuerdes");
        para(GuiaEscenas::conOSinSiacor, "Los bienes con o sin clave SIACOR");
        para(GuiaEscenas::avisarALasAreas, "Avísales a las áreas lo que les toca");
        para(GuiaEscenas::facturasConSuPdf, "Las facturas de una carpeta, con su PDF");
        // 1.0.51 (10-dic-2026): the forms with fields of a trámite, erasing a bien registered by mistake, the logo
        para(GuiaEscenas::abrirFormularios, "1. Abre los formularios");
        para(GuiaEscenas::subirFormulario, "2. Sube el PDF del trámite");
        para(GuiaEscenas::camposDelFormulario, "3. Revisa con qué se llena cada campo");
        para(GuiaEscenas::llenarFormulario, "4. Elige los bienes y llénalo", "2. Elige los bienes y llénalo", "Formularios PDF para trámites");
        para(GuiaEscenas::corregirOImprimir, "5. Corrígelo a mano o imprímelo", "3. Corrígelo a mano o imprímelo");
        para(GuiaEscenas::borrarPorError, "Borrar un bien registrado por error");
        para(GuiaEscenas::logoVisible, "El logo de Ixmiquilpan en todos los PDF");
        // 1.0.53 to 1.0.57 (11-dic-2026)
        para(GuiaEscenas::conexionDeLaPc, "La conexión de cada computadora");
        para(GuiaEscenas::equiposYErrores, "Equipos y errores, más claros");
        para(GuiaEscenas::fichaPorSecciones, "La ficha del bien, por secciones");
        para(GuiaEscenas::sinEntregaFisica, "Separar un área: sin entrega física");
        para(GuiaEscenas::pdfSinFotos, "Si un PDF sale sin fotos, te lo dice");
        para(GuiaEscenas::mantenimientoDeTusBienes, "El mantenimiento de tus bienes");
    }

    // ── Temporales (2-dic-2026) ───────────────────────────────────────────────

    private static GuiaEscena temporal() {
        GuiaEscena e = new GuiaEscena("los bienes de quien se fue quedan con alguien marcados «Temporal»; cuando llega la persona nueva se le pasan con un clic");
        Fila f = e.fila(0, "TES/12", "SILLA EJECUTIVA", ANA);
        Fila g = e.fila(1, "TES/13", "ESCRITORIO EN L", ANA);
        Pieza t1 = e.oculto(e.chip(198, 14, 72, "Temporal", AMBAR_F, AMBAR));
        Pieza t2 = e.oculto(e.chip(198, 44, 72, "Temporal", AMBAR_F, AMBAR));
        Pieza boton = e.oculto(e.boton(12, 86, 170, "Pasar a quien llegó…", "mdi2a-account-arrow-right-outline", true));
        Pieza ok = e.oculto(e.chip(196, 92, 190, "Ahora los tiene " + LUIS, VERDE_F, VERDE));
        e.junto(() -> e.ilumina(f), () -> e.ilumina(g)).junto(() -> e.aparece(t1), () -> e.aparece(t2)).espera(500);
        e.aparece(boton).clic(boton);
        e.junto(() -> e.cambia(f.persona, LUIS, GUINDA), () -> e.cambia(g.persona, LUIS, GUINDA),
            () -> e.desaparece(t1), () -> e.desaparece(t2)).sube(ok);
        return e;
    }

    // ── Préstamos (2-dic-2026) ────────────────────────────────────────────────

    private static GuiaEscena prestar() {
        GuiaEscena e = new GuiaEscena("se escribe el número anterior o el código y Enter: se marcan los bienes, se elige el área y se registran juntos, con Deshacer");
        Campo k = e.campo(12, 2, 150, "Bienes", "Código o número anterior");
        Pieza t = e.tecla(12, 54, 64, "Enter ↵");
        Fila[] f = new Fila[3];
        Pieza[] m = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(206, 10 + i * 32, 192, "TES/" + (58 + i), "SILLA DE VISITA", null);
            m[i] = e.casilla(182, 15 + i * 32);
        }
        Campo a = e.oculto(e.campo(12, 84, 150, "Área que recibe", "Elige el área"));
        Pieza b = e.oculto(e.boton(206, 108, 164, "Registrar 2 préstamos", "mdi2s-swap-horizontal", true));
        Pieza ok = e.oculto(e.chip(206, 108, 192, "2 préstamos registrados · Deshacer", VERDE_F, VERDE));
        // Enter leaves the search empty for the next one: a fresh field in the same place.
        Campo k2 = e.oculto(e.campo(12, 2, 150, "Bienes", "Código o número anterior"));
        e.escribe(k, "STM-02").pulsa(t).junto(() -> e.marca(m[0]), () -> e.ilumina(f[0]));
        e.junto(() -> e.desaparece(k), () -> e.aparece(k2));
        e.escribe(k2, "TES/60").pulsa(t).junto(() -> e.marca(m[2]), () -> e.ilumina(f[2]));
        e.aparece(a).escribe(a, "Presidencia").aparece(b).clic(b).desaparece(b).sube(ok);
        return e;
    }

    // ── Cambiar de persona ────────────────────────────────────────────────────

    private static GuiaEscena cambiarDePersona() {
        GuiaEscena e = new GuiaEscena("se elige la silla, se pulsa «Persona», se escribe el nombre y pasa a la otra persona con su hoja para firmar");
        Fila f = e.fila(0, "TES/12", "SILLA SECRETARIAL", ANA);
        Pieza transferir = e.boton(12, 46, 88, "Transferir", "mdi2s-swap-horizontal-bold", false);
        Pieza persona = e.boton(106, 46, 84, "Persona", "mdi2a-account-switch-outline", false);
        e.opacidadInicial(transferir, 0.55);
        Campo c = e.oculto(e.campo(12, 82, 178, "¿Quién lo va a tener?", "Escribe el nombre"));
        Pieza enter = e.oculto(e.tecla(200, 95, 58, "Enter ↵"));
        Pieza h = e.oculto(e.hoja(304, 46, 84, 82, "CAMBIO"));
        Pieza a = e.oculto(e.chip(12, 98, 214, "Ahora la tiene " + LUIS + " · Deshacer", VERDE_F, VERDE));
        e.clic(f).ilumina(f).clic(persona).junto(() -> e.aparece(c), () -> e.aparece(enter));
        e.escribe(c, LUIS).pulsa(enter).junto(() -> e.desaparece(c), () -> e.desaparece(enter));
        e.cambia(f.persona, LUIS, GUINDA).espera(350).sube(h).sube(a);
        return e;
    }

    private static GuiaEscena intercambio() {
        GuiaEscena e = new GuiaEscena("dos personas con su silla; cada silla pasa con la otra persona en un solo paso");
        e.persona(16, 10, ANA, null);
        e.persona(W - 128, 10, LUIS, null);
        Pieza s1 = e.bien(38, 80, SILLA, GUINDA), n1 = e.texto(78, 86, 56, "TES/12", 11, true, GUINDA);
        Pieza s2 = e.bien(W - 112, 80, SILLA, DORADO), n2 = e.texto(W - 72, 86, 56, "TES/40", 11, true, DORADO);
        Pieza b = e.boton(147, 52, 118, "Intercambiar", "mdi2s-swap-horizontal", true);
        Pieza ok = e.oculto(e.chip(152, 88, 108, "Cada quien la suya", VERDE_F, VERDE));
        e.clic(b).late(b);
        e.junto(() -> e.lleva(s1, W - 112, 80, 900), () -> e.lleva(n1, W - 72, 86, 900), () -> e.lleva(s2, 38, 80, 900), () -> e.lleva(n2, 78, 86, 900));
        e.junto(() -> e.late(s1), () -> e.late(s2)).aparece(ok);
        return e;
    }

    private static GuiaEscena loQueSeFirma() {
        GuiaEscena e = new GuiaEscena("se elige la hoja del cambio, sale, la firman las dos personas y se anexa a los dos resguardos");
        Pieza[] o = { e.chip(12, 12, 98, "La hoja", ROSA, GUINDA), e.chip(116, 12, 98, "Los resguardos", "#EEF2F7", TINTA), e.chip(220, 12, 72, "Las dos", "#EEF2F7", TINTA),
            e.chip(298, 12, 100, "Nada por ahora", "#EEF2F7", TINTA) };
        Pieza m = e.marco(o[0]);
        Pieza h = e.oculto(e.hoja(134, 42, 144, 86, "CAMBIO DE RESGUARDANTE", false));
        e.llevaRenglones(h, 2);
        Pieza f1 = e.oculto(e.centrado(170, 107, 60, "Entrega", 9, false, GRIS)), f2 = e.oculto(e.centrado(242, 107, 60, "Recibe", 9, false, GRIS));
        Pieza p1 = e.oculto(e.icono(158, 86, "mdi2d-draw", 20, GUINDA)), p2 = e.oculto(e.icono(230, 86, "mdi2d-draw", 20, GUINDA));
        Pieza r1 = e.oculto(e.chip(12, 74, 110, "Resguardo de Ana", DORADO_F, DORADO)), r2 = e.oculto(e.chip(290, 74, 110, "Resguardo de Luis", DORADO_F, DORADO));
        e.clic(o[0]).aparece(m).sube(h).junto(() -> e.aparece(f1), () -> e.aparece(f2));
        e.aparece(p1).espera(200).aparece(p2).espera(300).junto(() -> e.sube(r1), () -> e.sube(r2));
        return e;
    }

    private static GuiaEscena reacomodo() {
        GuiaEscena e = new GuiaEscena("se marcan los bienes de la izquierda, un clic en la persona de la derecha se los pasa y al final se guarda todo junto");
        Fila[] f = new Fila[3];
        Pieza[] c = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(34, 8 + i * 30, 186, "TES/" + (4 + i), new String[]{"SILLA", "ESCRITORIO", "ARCHIVERO"}[i], null);
            c[i] = e.casilla(12, 13 + i * 30);
        }
        Pieza p1 = e.persona(258, 3, ANA, "3 bienes"), p2 = e.persona(258, 69, LUIS, "1 bien");
        Pieza g = e.boton(12, 101, 122, "Guardar los cambios", null, true);
        e.opacidadInicial(g, 0.45);
        Pieza m = e.marco(p2);
        e.clic(c[0]).marca(c[0]).clic(c[2]).marca(c[2]).clic(p2).aparece(m);
        e.junto(() -> e.cambia(p1, "1 bien"), () -> e.cambia(p2, "3 bienes", GUINDA), () -> e.ilumina(f[0]), () -> e.ilumina(f[2]), () -> e.opacidad(g, 1, 300));
        e.espera(300).clic(g);
        Pieza a = e.oculto(e.chip(142, 104, 84, "Guardado", VERDE_F, VERDE));
        e.sube(a);
        return e;
    }

    // ── Transferir, recibir, bajas ────────────────────────────────────────────

    private static GuiaEscena elegirBienes() {
        GuiaEscena e = new GuiaEscena("se elige el área de origen y se marcan los bienes: un clic en cada uno, o su código y Enter");
        Campo c = e.campo(12, 2, 150, "De qué área", "Elige un área");
        Campo k = e.campo(12, 48, 150, "Código", "TES/…");
        Pieza t = e.tecla(12, 100, 64, "Enter ↵");
        Fila[] f = new Fila[3];
        Pieza[] m = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(206, 10 + i * 32, 192, "TES/" + (12 + i), new String[]{"COMPUTADORA", "ESCRITORIO", "SILLA"}[i], null);
            m[i] = e.casilla(182, 15 + i * 32);
        }
        Pieza n = e.oculto(e.chip(206, 108, 110, "2 bienes marcados", ROSA, GUINDA));
        e.escribe(c, "Tesorería").clic(f[0]).junto(() -> e.marca(m[0]), () -> e.ilumina(f[0]));
        e.escribe(k, "TES/14").pulsa(t).junto(() -> e.marca(m[2]), () -> e.ilumina(f[2])).sube(n);
        return e;
    }

    private static GuiaEscena transferir() {
        GuiaEscena e = new GuiaEscena("con un clic en la tarjeta del área los bienes se van a ella y toman su número nuevo");
        e.area(12, 10, 150, "Tesorería");
        Pieza o = e.area(W - 162, 10, 150, "Obras Públicas"), m = e.marco(o);
        Pieza b1 = e.bien(26, 44, COMPU, GUINDA), n1 = e.texto(66, 50, 70, "TES/12", 11, true, GUINDA);
        Pieza b2 = e.bien(26, 84, ESCRITORIO, GUINDA), n2 = e.texto(66, 90, 70, "TES/15", 11, true, GUINDA);
        Pieza fl = e.icono(194, 44, "mdi2a-arrow-right", 24, GUINDA);
        e.junto(() -> e.late(b1), () -> e.late(b2)).clic(o).aparece(m).late(fl);
        e.junto(() -> e.lleva(b1, W - 148, 44, 900), () -> e.lleva(n1, W - 108, 50, 900), () -> e.lleva(b2, W - 148, 84, 900), () -> e.lleva(n2, W - 108, 90, 900));
        e.junto(() -> e.cambia(n1, "OP/41", VERDE), () -> e.cambia(n2, "OP/42", VERDE)).junto(() -> e.late(b1), () -> e.late(b2));
        Pieza a = e.oculto(e.chip(169, 88, 74, "Deshacer", VERDE_F, VERDE));
        e.sube(a);
        return e;
    }

    private static GuiaEscena recibir() {
        GuiaEscena e = new GuiaEscena("llega el aviso, se confirma que el bien ya está y queda recibido");
        Pieza campana = e.icono(16, 12, "mdi2b-bell-outline", 26, GUINDA), n = e.chip(36, 8, 22, "1", GUINDA, "white");
        e.texto(68, 14, 300, "Te transfirieron un bien", 12, true, TINTA);
        Fila f = e.fila(12, 48, W - 24, "OP/41", "COMPUTADORA", null);
        Pieza st = e.chip(W - 132, 51, 110, "Por recibir", AMBAR_F, AMBAR);
        Pieza b = e.boton(12, 86, 146, "Confirmar recepción", "mdi2c-check", true);
        e.late(campana).espera(200).clic(b).ilumina(f);
        Pieza ok = e.oculto(e.chip(W - 132, 51, 110, "Recibido", VERDE_F, VERDE));
        e.junto(() -> e.desaparece(st), () -> e.aparece(ok), () -> e.desaparece(n)).late(ok);
        return e;
    }

    // ── Altas de las secretarías (8-dic-2026) ─────────────────────────────────

    private static GuiaEscena altaDeSecretaria() {
        GuiaEscena e = new GuiaEscena("la secretaría da de alta el bien que llegó: SIBIM le pone su número y a Patrimonio le llega el aviso");
        Pieza b = e.boton(12, 6, 112, "Nuevo Bien", "mdi2p-plus-box-outline", true);
        Campo a = e.oculto(e.campo(12, 44, 170, "Área", "Elige el área"));
        Campo n = e.oculto(e.campo(196, 44, 204, "Nombre", "—"));
        Pieza g = e.oculto(e.boton(12, 98, 96, "Guardar", "mdi2c-content-save-outline", true));
        Pieza num = e.oculto(e.chip(118, 102, 186, "Quedó con el número TES/97", VERDE_F, VERDE));
        Pieza campana = e.oculto(e.icono(338, 100, "mdi2b-bell-outline", 24, GUINDA));
        Pieza uno = e.oculto(e.chip(358, 96, 22, "1", GUINDA, "white"));
        e.clic(b).junto(() -> e.aparece(a), () -> e.aparece(n));
        e.escribe(a, "Tesorería Municipal").escribe(n, "SILLA SECRETARIAL");
        e.aparece(g).clic(g).sube(num);
        e.junto(() -> e.aparece(campana), () -> e.aparece(uno)).late(campana);
        return e;
    }

    private static GuiaEscena avisoDeAlta() {
        GuiaEscena e = new GuiaEscena("a Patrimonio le llega el aviso: ve el bien y lo marca «Revisado»");
        Pieza campana = e.icono(16, 12, "mdi2b-bell-outline", 26, GUINDA), n = e.chip(36, 8, 22, "1", GUINDA, "white");
        e.texto(68, 14, 330, "Bien nuevo de Tesorería Municipal", 12, true, TINTA);
        Fila f = e.fila(12, 48, W - 24, "TES/97", "SILLA SECRETARIAL", null);
        Pieza st = e.chip(W - 132, 51, 110, "Por revisar", AMBAR_F, AMBAR);
        Pieza ver = e.boton(12, 86, 112, "Ver el bien", "mdi2e-eye-outline", false);
        Pieza listo = e.boton(134, 86, 104, "Revisado", "mdi2c-check-circle-outline", true);
        Pieza ok = e.oculto(e.chip(W - 132, 51, 110, "Revisado", VERDE_F, VERDE));
        e.late(campana).espera(200).clic(ver).ilumina(f).espera(250).clic(listo);
        e.junto(() -> e.desaparece(st), () -> e.aparece(ok), () -> e.desaparece(n)).late(ok);
        return e;
    }

    private static GuiaEscena movimientos() {
        GuiaEscena e = new GuiaEscena("cada transferencia queda en el historial: el número de antes, el nuevo y a qué área fue");
        Fila f = e.fila(0, "TES/12", "COMPUTADORA", "Tesorería");
        Fila h = e.oculto(e.fila(1, "Hoy", "TES/12 → OP/41", "Obras Públicas"));
        Fila h2 = e.oculto(e.fila(2, "Ayer", "Lote: de 4 a 6 piezas", "Almacén"));
        e.mueve(f).ilumina(f).junto(() -> e.cambia(f.codigo, "OP/41", VERDE), () -> e.cambia(f.persona, "Obras Públicas", VERDE));
        e.espera(250).sube(h).espera(250).sube(h2);
        return e;
    }

    private static GuiaEscena solicitudDeBaja() {
        GuiaEscena e = new GuiaEscena("el área elige el bien, sale la solicitud, se firma con su dictamen y llega a Patrimonio");
        Fila f = e.fila(0, "OP/18", "IMPRESORA (NO SIRVE)", null);
        Pieza b = e.boton(12, 48, 118, "Solicitud de baja", "mdi2f-file-remove-outline", true);
        Pieza h1 = e.oculto(e.hoja(148, 44, 78, 84, "SOLICITUD")), h2 = e.oculto(e.hoja(236, 44, 78, 84, "DICTAMEN"));
        Pieza s1 = e.oculto(e.icono(176, 98, "mdi2d-draw", 20, GUINDA)), s2 = e.oculto(e.icono(264, 98, "mdi2d-draw", 20, GUINDA));
        Pieza ok = e.oculto(e.chip(14, 92, 116, "A Patrimonio", VERDE_F, VERDE));
        e.clic(f).ilumina(f).clic(b).sube(h1).aparece(s1).espera(150).sube(h2).aparece(s2).espera(200).sube(ok);
        return e;
    }

    private static GuiaEscena baja() {
        GuiaEscena e = new GuiaEscena("con la solicitud firmada se registra la baja; el bien sale del inventario y su historial se conserva");
        Fila f = e.fila(0, "OP/18", "IMPRESORA", null);
        Fila g = e.fila(1, "OP/19", "ESCRITORIO", null);
        Pieza doc = e.hoja(16, 74, 56, 54, "FIRMADA");
        Pieza b = e.boton(88, 86, 104, "Dar de baja", "mdi2a-archive-arrow-down-outline", true);
        Pieza archivo = e.icono(312, 76, "mdi2a-archive-outline", 40, DORADO);
        Pieza t = e.oculto(e.texto(280, 116, 120, "Su historial se queda", 10, true, DORADO));
        e.clic(f).ilumina(f).late(doc).clic(b);
        e.junto(() -> e.lleva(f, 290, 84, 700), () -> e.tamano(f, 0.12, 700), () -> e.opacidad(f, 0, 700));
        e.late(archivo).junto(() -> e.lleva(g, 12, 10, 300), () -> e.aparece(t));
        return e;
    }

    private static GuiaEscena candidatosABaja() {
        GuiaEscena e = new GuiaEscena("los bienes en mal estado se juntan en una lista por área, los más viejos primero");
        Fila a = e.fila(12, 10, 270, "OP/18", "IMPRESORA 2009", null), b = e.fila(12, 40, 270, "OP/22", "SILLA 2021", null), c = e.fila(12, 70, 270, "OP/30", "CPU 2012", null);
        Pieza m1 = e.oculto(e.chip(212, 13, 62, "MALO", "#FEE2E2", "#B91C1C")), m2 = e.oculto(e.chip(212, 73, 62, "MALO", "#FEE2E2", "#B91C1C"));
        Pieza h = e.oculto(e.hoja(300, 24, 96, 96, "CANDIDATOS", false));
        e.junto(() -> e.aparece(m1), () -> e.aparece(m2)).junto(() -> e.opacidad(b, 0.25, 300), () -> e.ilumina(a), () -> e.ilumina(c));
        e.espera(300).sube(h);
        Pieza x1 = e.oculto(e.texto(307, 58, 86, "OP/18 · 17 años", 9.5, true, TINTA)), x2 = e.oculto(e.texto(307, 78, 86, "OP/30 · 14 años", 9.5, true, TINTA));
        e.aparece(x1).aparece(x2);
        return e;
    }

    // ── Resguardos ────────────────────────────────────────────────────────────

    private static GuiaEscena abrirNuevo() {
        GuiaEscena e = new GuiaEscena("arriba a la derecha de Resguardos se pulsa «Nuevo Resguardo», o Ctrl + N");
        e.caja(12, 10, W - 24, 42, "white", LINEA, 10);
        e.texto(26, 20, 160, "Resguardos", 14, true, TINTA);
        Pieza b = e.boton(W - 160, 18, 136, "Nuevo Resguardo", "mdi2p-plus", true);
        Pieza k1 = e.tecla(26, 78, 48, "Ctrl"), mas = e.texto(80, 80, 12, "+", 13, true, GRIS), k2 = e.tecla(94, 78, 34, "N");
        Pieza v = e.oculto(e.caja(176, 64, 210, 60, "white", GUINDA, 10)), t = e.oculto(e.texto(190, 72, 180, "Nuevo resguardo", 12, true, GUINDA));
        Pieza l = e.oculto(e.caja(190, 98, 150, 12, "#EEF2F7", null, 6));
        e.clic(b).late(b).junto(() -> e.sube(v), () -> e.sube(t), () -> e.sube(l)).espera(300).junto(() -> e.pulsa(k1), () -> e.pulsa(k2));
        return e;
    }

    private static GuiaEscena elegirPersona() {
        GuiaEscena e = new GuiaEscena("se escribe parte del nombre, se elige con las flechas y Enter, y salen los bienes que tiene");
        Campo c = e.campo(12, 4, 190, "Persona", "Nombre o área…");
        Fila p1 = e.oculto(e.fila(12, 46, 190, "", "", null)), p2 = e.oculto(e.fila(12, 74, 190, "", "", null));
        Pieza n1 = e.oculto(e.texto(24, 49, 170, "LUIS PRUEBA", 11, true, TINTA)), n2 = e.oculto(e.texto(24, 77, 170, "LUISA EJEMPLO", 11, true, TINTA));
        Pieza k = e.oculto(e.tecla(144, 103, 58, "Enter ↵"));
        Fila[] b = new Fila[3];
        for (int i = 0; i < 3; i++) b[i] = e.oculto(e.fila(218, 19 + i * 32, 180, "TES/" + (40 + i), new String[]{"SILLA", "ESCRITORIO", "TELÉFONO"}[i], null));
        e.clic(c).escribe(c, "luis").junto(() -> e.aparece(p1), () -> e.aparece(n1), () -> e.aparece(p2), () -> e.aparece(n2));
        e.ilumina(p1).aparece(k).pulsa(k).cascada(170, () -> e.sube(b[0]), () -> e.sube(b[1]), () -> e.sube(b[2]));
        return e;
    }

    private static GuiaEscena guardarResguardo() {
        GuiaEscena e = new GuiaEscena("se revisan los bienes marcados, se guarda y sale el resguardo con su folio para firmar");
        Pieza[] c = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            e.fila(34, 8 + i * 30, 200, "TES/" + (40 + i), new String[]{"SILLA", "ESCRITORIO", "TELÉFONO"}[i], null);
            c[i] = e.casilla(12, 13 + i * 30);
        }
        Pieza g = e.boton(34, 101, 136, "Guardar resguardo", "mdi2c-content-save-outline", true);
        Pieza h = e.oculto(e.hoja(268, 10, 96, 114, "RESGUARDO")), folio = e.oculto(e.chip(274, 46, 84, "RSG · vigente", VERDE_F, VERDE)), s = e.oculto(e.icono(304, 96, "mdi2d-draw", 20, GUINDA));
        e.cascada(140, () -> e.marca(c[0]), () -> e.marca(c[1]), () -> e.marca(c[2]));
        e.clic(g).late(g).sube(h).aparece(folio).espera(200).aparece(s);
        return e;
    }

    private static GuiaEscena elegirResguardos() {
        GuiaEscena e = new GuiaEscena("se marcan los resguardos de la persona y salen juntos en un solo PDF");
        e.persona(12, 10, ANA, "3 resguardos");
        Pieza[] c = new Pieza[3], r = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            r[i] = e.chip(164, 14 + i * 34, 104, "RSG-00" + (i + 1), DORADO_F, DORADO);
            c[i] = e.casilla(142, 16 + i * 34);
        }
        Pieza b = e.boton(12, 92, 112, "Generar PDF", "mdi2f-file-pdf-box", true);
        Pieza h = e.oculto(e.hoja(304, 16, 84, 102, "RESGUARDOS"));
        e.clic(c[0]).marca(c[0]).clic(c[2]).marca(c[2]).clic(b).late(b).sube(h);
        return e;
    }

    private static GuiaEscena enLote() {
        GuiaEscena e = new GuiaEscena("se marcan varias personas, se registran de una vez y sale un solo PDF con todos los resguardos");
        Pieza[] c = new Pieza[3];
        String[] n = {ANA, LUIS, EVA};
        for (int i = 0; i < 3; i++) {
            e.fila(34, 8 + i * 30, 206, n[i].split(" ")[0], (4 + i) + " bienes sin resguardo", null);
            c[i] = e.casilla(12, 13 + i * 30);
        }
        Pieza g = e.boton(34, 101, 152, "Registrar resguardos", "mdi2c-clipboard-check-outline", true);
        Pieza h3 = e.oculto(e.hoja(310, 12, 80, 100, "RSG 3")), h2 = e.oculto(e.hoja(296, 18, 80, 100, "RSG 2")), h1 = e.oculto(e.hoja(282, 24, 80, 100, "RSG 1"));
        e.cascada(160, () -> e.marca(c[0]), () -> e.marca(c[1]), () -> e.marca(c[2])).clic(g).late(g);
        e.cascada(200, () -> e.sube(h3), () -> e.sube(h2), () -> e.sube(h1));
        return e;
    }

    private static GuiaEscena juntarResguardos() {
        GuiaEscena e = new GuiaEscena("los resguardos sueltos de una persona se juntan en uno");
        e.persona(12, 34, ANA, null);
        Pieza h1 = e.hoja(170, 10, 64, 50, "RSG 14"), h2 = e.hoja(170, 72, 64, 50, "RSG 31");
        Pieza f = e.oculto(e.hoja(300, 16, 88, 104, "RSG 52"));
        Pieza ok = e.oculto(e.chip(306, 54, 76, "12 bienes", VERDE_F, VERDE));
        e.espera(300).junto(() -> e.lleva(h1, 312, 34, 800), () -> e.lleva(h2, 312, 50, 800));
        e.junto(() -> e.opacidad(h1, 0, 260), () -> e.opacidad(h2, 0, 260), () -> e.opacidad(f, 1, 260)).aparece(ok).late(ok);
        return e;
    }

    private static GuiaEscena pasarResguardo() {
        GuiaEscena e = new GuiaEscena("el resguardo completo de una persona pasa a otra");
        e.persona(14, 34, ANA, "se va");
        e.persona(W - 126, 34, LUIS, "llega");
        Pieza h = e.hoja(142, 26, 64, 78, "RSG 14"), fl = e.icono(197, 106, "mdi2a-arrow-right", 22, GUINDA);
        Pieza ok = e.oculto(e.chip(W - 126, 102, 112, "Todo a su nombre", VERDE_F, VERDE));
        e.late(fl).lleva(h, 214, 26, 900).late(h).sube(ok);
        return e;
    }

    private static GuiaEscena documentos() {
        GuiaEscena e = new GuiaEscena("resguardos, préstamos, comodatos, actas y bajas: los documentos del control patrimonial");
        String[] n = {"Resguardos", "Préstamos", "Comodatos", "Actas", "Bajas"};
        String[] i = {"mdi2c-clipboard-account-outline", "mdi2h-handshake-outline", "mdi2o-office-building-outline", "mdi2f-file-document-outline", "mdi2a-archive-outline"};
        Pieza[] t = new Pieza[5];
        for (int k = 0; k < 5; k++) {
            t[k] = e.caja(12 + k * 78, 26, 72, 80, "white", LINEA, 10);
            e.icono(33 + k * 78, 42, i[k], 26, GUINDA);
            e.centrado(48 + k * 78, 76, 70, n[k], 11, true, TINTA);
        }
        Pieza[] m = new Pieza[5];
        for (int k = 0; k < 5; k++) m[k] = e.marco(t[k]);
        for (int k = 0; k < 5; k++) { Pieza x = m[k]; e.aparece(x).espera(120); if (k < 4) e.desaparece(x); }
        return e;
    }

    // ── Buscar ────────────────────────────────────────────────────────────────

    private static GuiaEscena buscar(String texto, String que) {
        GuiaEscena e = new GuiaEscena(que);
        Campo c = e.campo(12, 1, W - 24, "Buscar", "Código, número anterior, nombre…");
        boolean num = texto.matches("\\d+");
        Fila a = e.fila(12, 46, W - 24, "TES/12", "SILLA SECRETARIAL", ANA), b = e.fila(12, 75, W - 24, "TES/40", num ? "ESCRITORIO · antes 1520" : "ESCRITORIO", LUIS),
            d = e.fila(12, 104, W - 24, "TES/51", "TELÉFONO", EVA);
        e.escribe(c, texto).junto(() -> e.opacidad(a, 0, 260), () -> e.opacidad(d, 0, 260)).lleva(b, 12, 46, 360).ilumina(b);
        return e;
    }

    private static GuiaEscena filtro() {
        GuiaEscena e = new GuiaEscena("en un filtro se escribe y la lista se queda con lo que coincide");
        Campo c = e.campo(12, 4, 180, "Área", "Todas las áreas");
        String[] n = {"Catastro", "Obras Públicas", "Tesorería", "Deportes"};
        Pieza[] r = new Pieza[4], t = new Pieza[4];
        for (int i = 0; i < 4; i++) {
            r[i] = e.caja(12, 48 + i * 21, 180, 20, "white", LINEA, 5);
            t[i] = e.texto(22, 48 + i * 21, 160, n[i], 11, false, TINTA);
        }
        Fila[] f = new Fila[3];
        for (int i = 0; i < 3; i++) f[i] = e.oculto(e.fila(212, 19 + i * 32, 186, "OP/" + (11 + i), new String[]{"PALA", "REVOLVEDORA", "ESCRITORIO"}[i], null));
        e.clic(c).escribe(c, "obras");
        e.junto(() -> e.desaparece(r[0]), () -> e.desaparece(t[0]), () -> e.desaparece(r[2]), () -> e.desaparece(t[2]), () -> e.desaparece(r[3]), () -> e.desaparece(t[3]));
        e.junto(() -> e.lleva(r[1], 12, 48, 260), () -> e.lleva(t[1], 22, 48, 260)).clic(r[1]);
        e.cascada(140, () -> e.sube(f[0]), () -> e.sube(f[1]), () -> e.sube(f[2]));
        return e;
    }

    private static GuiaEscena reporte() {
        GuiaEscena e = new GuiaEscena("se busca el reporte por su nombre y sale en PDF o Excel");
        Campo c = e.campo(12, 4, 200, "Buscar un reporte", "Nombre del reporte…");
        Fila a = e.fila(12, 52, 272, "PDF", "Inventario general", null), b = e.fila(12, 82, 272, "PDF", "Situación de los vehículos", null);
        Pieza h = e.oculto(e.hoja(304, 20, 84, 102, "VEHÍCULOS"));
        e.escribe(c, "vehículos").desaparece(a).lleva(b, 12, 52, 260).clic(b).ilumina(b).sube(h);
        return e;
    }

    private static GuiaEscena bienes() {
        GuiaEscena e = new GuiaEscena("doble clic en un bien abre su ficha: foto, código QR e historial");
        Fila f = e.fila(0, "TES/12", "SILLA SECRETARIAL", ANA), g = e.fila(1, "TES/13", "ESCRITORIO", ANA);
        Pieza v = e.oculto(e.caja(70, 42, 272, 84, "white", GUINDA, 10));
        Pieza foto = e.oculto(e.foto(82, 52, 70, 64, SILLA, "#B56576")), qr = e.oculto(e.icono(290, 60, "mdi2q-qrcode", 38, TINTA));
        Pieza t1 = e.oculto(e.texto(164, 52, 116, "SILLA SECRETARIAL", 11, true, TINTA)), t2 = e.oculto(e.texto(164, 72, 116, "Tesorería · " + ANA, 10, false, GRIS)), t3 = e.oculto(e.chip(164, 94, 90, "Historial", ROSA, GUINDA));
        e.clic(f).ilumina(f).clic(f).junto(() -> e.opacidad(g, 0.2, 200), () -> e.sube(v));
        e.cascada(110, () -> e.aparece(foto), () -> e.aparece(t1), () -> e.aparece(t2), () -> e.aparece(t3), () -> e.aparece(qr));
        return e;
    }

    // ── Corregir y completar ──────────────────────────────────────────────────

    private static GuiaEscena siguiente() {
        GuiaEscena e = new GuiaEscena("se escribe el dato, Enter guarda y ya está el siguiente bien");
        Pieza cuenta = e.texto(14, 8, 200, "Bien 1 de 12", 11, true, GRIS), cod = e.texto(14, 26, 200, "TES/12 · SILLA", 13, true, TINTA);
        Campo c1 = e.campo(14, 56, 170, "Marca", "Sin marca"), c2 = e.oculto(e.campo(14, 56, 170, "Marca", "Sin marca"));
        Pieza k = e.tecla(204, 69, 64, "Enter ↵");
        Pieza b = e.barra(14, 114, 254, 0.08);
        Pieza ok = e.oculto(e.icono(300, 48, "mdi2c-check-circle", 46, VERDE));
        e.escribe(c1, "REQUIEZ").pulsa(k).aparece(ok).junto(() -> e.desaparece(ok), () -> e.desaparece(c1), () -> e.cambia(cuenta, "Bien 2 de 12"), () -> e.cambia(cod, "TES/13 · ESCRITORIO"), () -> e.llena(b, 0.17, 400));
        e.aparece(c2).escribe(c2, "GEBESA").pulsa(k).junto(() -> e.aparece(ok), () -> e.llena(b, 0.25, 400));
        return e;
    }

    private static GuiaEscena registrarVarios() {
        GuiaEscena e = new GuiaEscena("«Guardar y otro» deja escritos los datos de la compra para el siguiente bien");
        e.texto(14, 6, 180, "El bien anterior", 11, true, GRIS);
        e.texto(222, 6, 180, "El nuevo", 11, true, GUINDA);
        Campo a1 = e.campo(14, 24, 160, "Factura", ""), a2 = e.campo(14, 70, 160, "Proveedor", "");
        Campo b1 = e.campo(222, 24, 160, "Factura", "—"), b2 = e.campo(222, 70, 160, "Proveedor", "—");
        e.escribirDeInicio(a1, "A 667");
        e.escribirDeInicio(a2, "MUEBLES SOL");
        Pieza v1 = e.oculto(e.texto(23, 41, 80, "A 667", 11, true, GUINDA)), v2 = e.oculto(e.texto(23, 87, 110, "MUEBLES SOL", 11, true, GUINDA));
        e.espera(300).junto(() -> e.opacidad(v1, 1, 120), () -> e.opacidad(v2, 1, 120));
        e.junto(() -> e.lleva(v1, 231, 41, 800), () -> e.lleva(v2, 231, 87, 800));
        e.junto(() -> e.pone(b1, "A 667"), () -> e.pone(b2, "MUEBLES SOL"), () -> e.opacidad(v1, 0, 200), () -> e.opacidad(v2, 0, 200));
        Pieza k = e.oculto(e.chip(222, 112, 130, "Solo falta la serie", VERDE_F, VERDE));
        e.sube(k);
        return e;
    }

    private static GuiaEscena formulario() {
        GuiaEscena e = new GuiaEscena("los campos van en el orden de la factura; Tab pasa al siguiente y Ctrl + Enter guarda");
        Campo a = e.campo(12, 6, 120, "Factura", "—"), b = e.campo(142, 6, 120, "Fecha", "—"), c = e.campo(272, 6, 126, "Costo", "—");
        Pieza t = e.tecla(12, 64, 48, "Tab"), k1 = e.tecla(72, 64, 48, "Ctrl"), k2 = e.tecla(126, 64, 64, "Enter ↵");
        Pieza g = e.boton(272, 64, 100, "Guardar", "mdi2c-content-save-outline", true);
        e.escribe(a, "A 667").pulsa(t).escribe(b, "01/12/2026").pulsa(t).escribe(c, "$2,320.00");
        e.junto(() -> e.pulsa(k1), () -> e.pulsa(k2)).late(g);
        Pieza ok = e.oculto(e.chip(12, 106, 150, "Guardado con su número", VERDE_F, VERDE));
        e.sube(ok);
        return e;
    }

    private static GuiaEscena elegirArea() {
        GuiaEscena e = new GuiaEscena("a la izquierda se elige un área, que dice cuántos lleva, y a la derecha salen sus bienes");
        String[] n = {"Catastro", "Obras Públicas", "Tesorería"}, v = {"41 de 41", "0 de 38", "12 de 96"};
        Pieza[] a = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            a[i] = e.caja(12, 10 + i * 40, 160, 34, "white", LINEA, 8);
            e.texto(22, 16 + i * 40, 92, n[i], 11, true, TINTA);
            e.texto(114, 16 + i * 40, 56, v[i], 10, false, i == 0 ? VERDE : GRIS);
        }
        Pieza m = e.marco(a[1]);
        Fila[] f = new Fila[3];
        for (int i = 0; i < 3; i++) f[i] = e.oculto(e.fila(192, 12 + i * 40, 206, "OP/" + (11 + i), new String[]{"REVOLVEDORA", "ESCRITORIO", "PALA"}[i], null));
        e.clic(a[1]).aparece(m).cascada(180, () -> e.sube(f[0]), () -> e.sube(f[1]), () -> e.sube(f[2]));
        return e;
    }

    private static GuiaEscena seguro() {
        GuiaEscena e = new GuiaEscena("se ve qué va a cambiar, se aplica lo marcado y cada arreglo se puede deshacer");
        String[] n = {"Factura de su compra · 54 bienes", "El color que dice su nombre · 31", "Facturas escritas igual · 12"};
        Pieza[] c = new Pieza[3], ok = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            e.fila(36, 8 + i * 30, 262, "", "", null);
            e.texto(48, 11 + i * 30, 246, n[i], 11, false, TINTA);
            c[i] = e.casilla(12, 13 + i * 30);
            ok[i] = e.oculto(e.chip(310, 11 + i * 30, 84, "Deshacer", VERDE_F, VERDE));
        }
        Pieza b = e.boton(36, 101, 138, "Aplicar lo marcado", "mdi2c-check-decagram", true);
        e.cascada(150, () -> e.marca(c[0]), () -> e.marca(c[1]), () -> e.marca(c[2])).clic(b).late(b);
        e.cascada(220, () -> e.sube(ok[0]), () -> e.sube(ok[1]), () -> e.sube(ok[2]));
        return e;
    }

    private static GuiaEscena porFactura() {
        GuiaEscena e = new GuiaEscena("lo que se escribe una vez en la factura se pone a todos sus bienes");
        e.hoja(14, 12, 84, 108, "FACTURA 1215");
        Campo c = e.campo(112, 8, 130, "Proveedor", "—");
        Fila[] f = new Fila[4];
        Pieza[] p = new Pieza[4];
        for (int i = 0; i < 4; i++) {
            f[i] = e.fila(262, 8 + i * 30, 136, "TES/" + (20 + i), "", null);
            p[i] = e.oculto(e.chip(320, 11 + i * 30, 74, "MUEBLES SOL", VERDE_F, VERDE));
        }
        Pieza k = e.tecla(112, 62, 64, "Enter ↵");
        e.escribe(c, "MUEBLES SOL").pulsa(k).cascada(170, () -> e.sube(p[0]), () -> e.sube(p[1]), () -> e.sube(p[2]), () -> e.sube(p[3]));
        return e;
    }

    private static GuiaEscena leerArchivo() {
        GuiaEscena e = new GuiaEscena("SIBIM lee el PDF o el XML de la factura y llena los campos");
        Pieza x = e.hoja(14, 24, 72, 86, "FACTURA");
        Pieza b = e.boton(96, 54, 122, "Leer su PDF o XML…", null, true);
        Campo c1 = e.campo(226, 2, 172, "Proveedor", "—"), c2 = e.campo(226, 44, 172, "Fecha", "—"), c3 = e.campo(226, 86, 150, "Folio fiscal", "—");
        e.clic(b).junto(() -> e.lleva(x, 190, 24, 700), () -> e.opacidad(x, 0.15, 700));
        e.cascada(220, () -> e.pone(c1, "MUEBLES SOL"), () -> e.pone(c2, "01/12/2026"), () -> e.pone(c3, "…9F2A-41C7"));
        e.junto(() -> e.lleva(x, 14, 24, 400), () -> e.opacidad(x, 1, 400));
        return e;
    }

    private static GuiaEscena porGrupos() {
        GuiaEscena e = new GuiaEscena("los bienes del mismo nombre se completan juntos: el dato se escribe una vez");
        e.texto(14, 6, 240, "SILLA SECRETARIAL · 24 iguales", 12, true, TINTA);
        Campo c = e.campo(14, 28, 150, "Marca", "—");
        Pieza k = e.tecla(174, 43, 64, "Enter ↵");
        Pieza[] b = new Pieza[6], ok = new Pieza[6];
        for (int i = 0; i < 6; i++) {
            b[i] = e.bien(14 + i * 60, 82, SILLA, "#94A3B8");
            ok[i] = e.oculto(e.icono(38 + i * 60, 76, "mdi2c-check-circle", 15, VERDE));
        }
        e.escribe(c, "REQUIEZ").pulsa(k);
        e.cascada(110, () -> e.aparece(ok[0]), () -> e.aparece(ok[1]), () -> e.aparece(ok[2]), () -> e.aparece(ok[3]), () -> e.aparece(ok[4]), () -> e.aparece(ok[5]));
        return e;
    }

    private static GuiaEscena color() {
        GuiaEscena e = new GuiaEscena("el color que ya dice el nombre del bien pasa a su campo");
        e.texto(16, 14, 70, "Nombre", 10, true, GRIS);
        e.caja(14, 32, 250, 28, "white", LINEA, 7);
        e.texto(24, 34, 120, "SILLA EJECUTIVA", 12, true, TINTA);
        Pieza p = e.texto(132, 34, 60, "NEGRA", 12, true, GUINDA);
        Campo c = e.campo(14, 76, 150, "Color", "—");
        Pieza v = e.texto(132, 34, 60, "NEGRA", 12, true, GUINDA);
        Pieza gota = e.oculto(e.caja(180, 94, 18, 18, "#1F2937", "#94A3B8", 9));
        Pieza s = e.bien(318, 44, SILLA, "#94A3B8"), s2 = e.oculto(e.bien(318, 44, SILLA, "#1F2937"));
        e.late(p).lleva(v, 24, 92, 800).opacidad(v, 0, 120).pone(c, "NEGRO").junto(() -> e.aparece(gota), () -> e.aparece(s2), () -> e.opacidad(s, 0, 200)).late(s2);
        return e;
    }

    private static GuiaEscena antesYAhora(String que, String campo, String a1, String d1, String a2, String d2) {
        GuiaEscena e = new GuiaEscena(que);
        e.texto(16, 6, 160, campo + ": como estaba", 10.5, true, GRIS);
        e.texto(232, 6, 160, "Como queda", 10.5, true, VERDE);
        String[] a = {a1, a2}, d = {d1, d2};
        for (int i = 0; i < 2; i++) {
            double y = 30 + i * 46;
            e.caja(14, y, 160, 34, "#FEF2F2", "#F3C4C4", 8);
            e.texto(24, y + 7, 146, a[i].trim(), 11.5, true, "#B91C1C");
            Pieza fl = e.oculto(e.icono(188, y + 5, "mdi2a-arrow-right", 22, GUINDA));
            Pieza c = e.oculto(e.caja(230, y, 160, 34, VERDE_F, "#86D3A8", 8)), t = e.oculto(e.texto(240, y + 7, 146, d[i], 11.5, true, VERDE));
            e.espera(200).aparece(fl).junto(() -> e.sube(c), () -> e.sube(t));
        }
        return e;
    }

    private static GuiaEscena corregirNombre() {
        GuiaEscena e = new GuiaEscena("se corrige el nombre una vez y cambia en todos sus bienes y resguardos");
        Campo c = e.campo(12, 4, 170, "Nombre correcto", "ANA EGENPLO");
        Pieza k = e.tecla(192, 19, 64, "Enter ↵");
        Fila[] f = new Fila[2];
        for (int i = 0; i < 2; i++) f[i] = e.fila(12, 54 + i * 31, W - 24, "TES/" + (12 + i), new String[]{"SILLA", "ESCRITORIO"}[i], "ANA EGENPLO");
        e.escribe(c, ANA).pulsa(k).cascada(180, () -> e.cambia(f[0].persona, ANA, VERDE), () -> e.cambia(f[1].persona, ANA, VERDE));
        Pieza a = e.oculto(e.chip(274, 22, 124, "2 bienes · Deshacer", VERDE_F, VERDE));
        e.sube(a);
        return e;
    }

    private static GuiaEscena mismaUOtra() {
        GuiaEscena e = new GuiaEscena("si el nombre escrito ya es de alguien, SIBIM pregunta si es la misma persona u otra");
        Pieza p1 = e.persona(16, 12, ANA, "8 bienes"), p2 = e.persona(W - 128, 12, "ANA EJEMPLO R.", "5 bienes");
        Pieza q = e.icono(188, 18, "mdi2c-comment-question-outline", 32, GUINDA);
        Pieza b1 = e.boton(64, 92, 136, "Es la misma persona", null, false), b2 = e.boton(212, 92, 120, "Es otra persona", null, true);
        Pieza ok = e.oculto(e.chip(150, 64, 112, "Cada quien lo suyo", VERDE_F, VERDE));
        e.late(q).mueve(b1).espera(200).clic(b2).late(b2).junto(() -> e.late(p1), () -> e.late(p2), () -> e.aparece(ok));
        return e;
    }

    private static GuiaEscena unir() {
        GuiaEscena e = new GuiaEscena("dos formas de escribir a la misma persona quedan en un solo nombre");
        Pieza p1 = e.persona(16, 14, "ANA EJEMPLO", "8 bienes"), p2 = e.persona(W - 128, 14, "ANNA EJENPLO", "3 bienes");
        Pieza b = e.boton(158, 96, 96, "Unir", "mdi2c-call-merge", true);
        Pieza u = e.oculto(e.persona(150, 14, "ANA EJEMPLO", "11 bienes"));
        e.clic(b).late(b).junto(() -> e.lleva(p1, 150, 14, 700), () -> e.lleva(p2, 150, 14, 700));
        e.junto(() -> e.opacidad(p1, 0, 120), () -> e.opacidad(p2, 0, 120), () -> e.opacidad(u, 1, 120)).late(u);
        return e;
    }

    private static GuiaEscena mismoBien() {
        GuiaEscena e = new GuiaEscena("SIBIM avisa que el bien ya está registrado; se comparan y queda uno");
        Fila a = e.fila(0, "TES/12", "COMPUTADORA · serie SN-4471", null), b = e.fila(1, "TES/98", "COMPUTADORA · serie SN-4471", null);
        Pieza av = e.oculto(e.chip(12, 76, 210, "La misma serie: ¿son el mismo?", AMBAR_F, AMBAR));
        Pieza bt = e.boton(12, 102, 130, "Son el mismo bien", "mdi2c-call-merge", true);
        e.junto(() -> e.ilumina(a), () -> e.ilumina(b)).sube(av).clic(bt).late(bt);
        e.junto(() -> e.lleva(b, 12, 10, 600), () -> e.opacidad(b, 0, 600), () -> e.desaparece(av)).apaga(a).late(a);
        Pieza ok = e.oculto(e.chip(12, 76, 210, "Queda uno, con su historial", VERDE_F, VERDE));
        e.sube(ok);
        return e;
    }

    private static GuiaEscena cambiarDatosDeVarios() {
        GuiaEscena e = new GuiaEscena("se seleccionan varios bienes, se escribe el dato una vez y cambia en todos");
        Fila[] f = new Fila[3];
        String[] n = {"PATRULLA 1", "PATRULLA 2", "PATRULLA 3"};
        Pieza[] c = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(34, 6 + i * 29, 196, "SP/" + (1 + i), n[i], null);
            c[i] = e.casilla(12, 11 + i * 29);
        }
        Campo p = e.campo(246, 2, 152, "Póliza", "—");
        Pieza g = e.boton(246, 50, 120, "Cambiar datos", "mdi2p-pencil-box-multiple-outline", true);
        Pieza[] ok = new Pieza[3];
        for (int i = 0; i < 3; i++) ok[i] = e.oculto(e.chip(182, 9 + i * 29, 44, "P-778", VERDE_F, VERDE));
        e.cascada(200, () -> e.marca(c[0]), () -> e.marca(c[1]), () -> e.marca(c[2]));
        e.escribe(p, "P-778").clic(g).late(g).cascada(150, () -> e.aparece(ok[0]), () -> e.aparece(ok[1]), () -> e.aparece(ok[2]));
        Pieza a = e.oculto(e.chip(34, 98, 150, "3 bienes · Deshacer", VERDE_F, VERDE));
        e.sube(a);
        return e;
    }

    private static GuiaEscena pregunta() {
        GuiaEscena e = new GuiaEscena("antes de guardar un costo que no coincide con su factura, SIBIM pregunta y se elige");
        Campo c = e.campo(12, 8, 130, "Costo", "—");
        Pieza g = e.boton(12, 62, 96, "Guardar", null, true);
        Pieza v = e.oculto(e.caja(160, 10, 238, 112, "white", GUINDA, 10)), t = e.oculto(e.texto(174, 18, 210, "¿Le falta el IVA?", 12, true, GUINDA)),
            s = e.oculto(e.texto(174, 38, 214, "Los demás de su factura: $2,320.00", 10.5, false, TINTA));
        Pieza b1 = e.oculto(e.boton(174, 64, 104, "Poner $2,320", null, true)), b2 = e.oculto(e.boton(284, 64, 104, "Dejar $2,000", null, false));
        e.escribe(c, "$2,000.00").clic(g).late(g).junto(() -> e.sube(v), () -> e.sube(t), () -> e.sube(s), () -> e.sube(b1), () -> e.sube(b2));
        e.espera(250).clic(b1).late(b1);
        Pieza ok = e.oculto(e.chip(174, 96, 130, "Guardado: $2,320.00", VERDE_F, VERDE));
        e.aparece(ok);
        return e;
    }

    private static GuiaEscena vidaUtil() {
        GuiaEscena e = new GuiaEscena("el valor baja cada año de la vida útil hasta el valor residual del 15 por ciento");
        e.texto(14, 4, 240, "COMPUTADORA · vida útil 3 años", 11.5, true, TINTA);
        double[] h = {84, 60, 36, 13};
        String[] n = {"Compra", "Año 1", "Año 2", "Año 3"}, v = {"$10,000", "$7,167", "$4,333", "$1,500"};
        Pieza[] b = new Pieza[4], t = new Pieza[4];
        for (int i = 0; i < 4; i++) {
            b[i] = e.oculto(e.caja(30 + i * 84, 112 - h[i], 46, h[i], i == 3 ? DORADO : GUINDA, null, 5));
            t[i] = e.oculto(e.texto(80 + i * 84, 112 - Math.max(h[i], 14), 52, v[i], 9.5, true, i == 3 ? DORADO : TINTA));
            e.centrado(53 + i * 84, 113, 70, n[i], 10, false, GRIS);
        }
        e.cascada(380, () -> e.junto(() -> e.sube(b[0]), () -> e.aparece(t[0])), () -> e.junto(() -> e.sube(b[1]), () -> e.aparece(t[1])),
            () -> e.junto(() -> e.sube(b[2]), () -> e.aparece(t[2])), () -> e.junto(() -> e.sube(b[3]), () -> e.aparece(t[3])));
        Pieza r = e.oculto(e.chip(258, 30, 140, "15 % de valor residual", DORADO_F, DORADO));
        e.sube(r);
        return e;
    }

    private static GuiaEscena lote() {
        GuiaEscena e = new GuiaEscena("el costo de un lote se reparte entre sus piezas");
        e.hoja(14, 20, 84, 90, "FACTURA", false);
        Pieza t = e.centrado(56, 58, 70, "$4,000", 14, true, GUINDA);
        Pieza[] s = new Pieza[4], p = new Pieza[4];
        for (int i = 0; i < 4; i++) {
            s[i] = e.bien(136 + i * 66, 34, SILLA, "#64748B");
            p[i] = e.oculto(e.chip(124 + i * 66, 80, 58, "$1,000", VERDE_F, VERDE));
        }
        e.late(t).cascada(180, () -> e.sube(p[0]), () -> e.sube(p[1]), () -> e.sube(p[2]), () -> e.sube(p[3]));
        return e;
    }

    private static GuiaEscena elegirDeLista(String que, String etiqueta, String elegido, String b, String c) {
        GuiaEscena e = new GuiaEscena(que);
        Campo f = e.campo(106, 4, 200, etiqueta, "Elige…");
        String[] n = {b, elegido, c};
        Pieza[] r = new Pieza[3], t = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            r[i] = e.oculto(e.caja(106, 50 + i * 25, 200, 24, "white", LINEA, 6));
            t[i] = e.oculto(e.texto(118, 52 + i * 25, 180, n[i], 11, true, TINTA));
        }
        e.clic(f).junto(() -> e.aparece(r[0]), () -> e.aparece(t[0]), () -> e.aparece(r[1]), () -> e.aparece(t[1]), () -> e.aparece(r[2]), () -> e.aparece(t[2]));
        e.clic(r[1]).cambia(t[1], elegido, GUINDA).pone(f, elegido).espera(350);
        e.junto(() -> e.desaparece(r[0]), () -> e.opacidad(t[0], 0, 220), () -> e.desaparece(r[1]), () -> e.opacidad(t[1].conLetra(), 0, 220), () -> e.desaparece(r[2]), () -> e.opacidad(t[2], 0, 220));
        return e;
    }

    private static GuiaEscena numeros() {
        GuiaEscena e = new GuiaEscena("cada bien nuevo toma un número que nunca se usó, aunque el de antes se haya dado de baja");
        Fila a = e.fila(0, "TES/50", "SILLA", null), b = e.fila(1, "TES/51", "ESCRITORIO", null), c = e.oculto(e.fila(2, "TES/52", "BIEN NUEVO", null));
        Pieza x = e.oculto(e.chip(W - 132, 43, 112, "Dado de baja", "#FEE2E2", "#B91C1C")), ok = e.oculto(e.chip(W - 132, 73, 112, "Número nuevo", VERDE_F, VERDE));
        e.aparece(x).opacidad(b, 0.45, 260).espera(250).sube(c).ilumina(c).aparece(ok).apaga(a);
        return e;
    }

    private static GuiaEscena garantia() {
        GuiaEscena e = new GuiaEscena("SIBIM avisa solo cuando una garantía está por vencer");
        Fila f = e.fila(0, "TES/12", "COMPUTADORA", null);
        Pieza g1 = e.chip(W - 142, 13, 120, "Garantía: 45 días", VERDE_F, VERDE), g2 = e.oculto(e.chip(W - 142, 13, 120, "Vence en 7 días", AMBAR_F, AMBAR));
        Pieza cal = e.icono(40, 62, "mdi2c-calendar-clock", 46, GUINDA);
        Pieza bell = e.icono(190, 66, "mdi2b-bell-outline", 40, GUINDA), n = e.oculto(e.chip(218, 62, 24, "1", GUINDA, "white"));
        Pieza t = e.oculto(e.texto(258, 76, 130, "Te avisa en Alertas", 11.5, true, TINTA));
        e.late(cal).junto(() -> e.desaparece(g1), () -> e.aparece(g2)).ilumina(f).late(bell).aparece(n).aparece(t);
        return e;
    }

    // ── Fotos, etiquetas y QR ─────────────────────────────────────────────────

    private static GuiaEscena fotosDeCarpeta() {
        GuiaEscena e = new GuiaEscena("se marca la foto del bien, Enter la guarda y pasa al siguiente con la foto que sigue");
        Fila a = e.fila(12, 10, 150, "TES/12", "SILLA", null), b = e.fila(12, 42, 150, "TES/13", "LAPTOP", null), c = e.fila(12, 74, 150, "TES/14", "CARRO", null);
        Pieza f1 = e.foto(184, 10, 66, 52, SILLA, "#B56576"), f2 = e.foto(258, 10, 66, 52, COMPU, "#6D7F95"), f3 = e.foto(332, 10, 66, 52, CARRO, "#8A7A5C");
        Pieza m1 = e.marco(f1), m2 = e.marco(f2);
        Pieza k = e.tecla(258, 82, 66, "Enter ↵");
        Pieza o1 = e.oculto(e.icono(140, 13, "mdi2c-check-circle", 16, VERDE)), o2 = e.oculto(e.icono(140, 45, "mdi2c-check-circle", 16, VERDE));
        Pieza bar = e.barra(12, 114, 150, 0);
        e.ilumina(a).clic(f1).aparece(m1).pulsa(k).junto(() -> e.aparece(o1), () -> e.desaparece(m1), () -> e.apaga(a), () -> e.llena(bar, 0.33, 300));
        e.junto(() -> e.ilumina(b), () -> e.aparece(m2)).espera(200).pulsa(k).junto(() -> e.aparece(o2), () -> e.desaparece(m2), () -> e.apaga(b), () -> e.llena(bar, 0.66, 300)).ilumina(c);
        return e;
    }

    private static GuiaEscena fotoYSerie() {
        GuiaEscena e = new GuiaEscena("la foto se abre en grande junto a la serie del bien, para comparar lo que se lee en ella");
        Pieza chica = e.foto(16, 44, 60, 46, "mdi2b-barcode", "#6D7F95"), grande = e.oculto(e.foto(120, 10, 150, 114, "mdi2b-barcode", "#6D7F95"));
        Pieza s = e.oculto(e.chip(134, 98, 122, "SN-4471-B", "white", TINTA));
        Pieza t = e.oculto(e.texto(288, 30, 116, "Serie del bien", 10, true, GRIS)), v = e.oculto(e.texto(288, 46, 116, "SN-4471-B", 13, true, TINTA)), ok = e.oculto(e.chip(288, 76, 92, "Es la misma", VERDE_F, VERDE));
        e.clic(chica).aparece(grande).aparece(s).junto(() -> e.aparece(t), () -> e.aparece(v)).espera(200).junto(() -> e.late(s), () -> e.late(v)).sube(ok);
        return e;
    }

    private static GuiaEscena fotoPrincipal() {
        GuiaEscena e = new GuiaEscena("la foto nueva queda primero: es la principal");
        Pieza v = e.foto(30, 34, 90, 66, SILLA, "#94A3B8"), n = e.oculto(e.foto(30, 34, 90, 66, SILLA, "#B56576"));
        Pieza p = e.oculto(e.chip(36, 106, 78, "Principal", GUINDA, "white"));
        Pieza b = e.boton(270, 52, 120, "Agregar foto", "mdi2c-camera-plus-outline", true);
        e.clic(b).late(b).lleva(v, 136, 34, 500).sube(n).aparece(p).late(p);
        return e;
    }

    private static GuiaEscena listaParaFotos() {
        GuiaEscena e = new GuiaEscena("la lista sale por área con el número que trae pegado cada bien; se toma la foto y se palomea");
        e.hoja(24, 8, 150, 118, "SIN FOTO · TESORERÍA", false);
        Pieza[] c = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            e.texto(56, 44 + i * 26, 110, new String[]{"1520 · SILLA", "1521 · LAPTOP", "1522 · MESA"}[i], 10.5, true, TINTA);
            c[i] = e.casilla(34, 46 + i * 26);
        }
        Pieza cam = e.icono(238, 34, "mdi2c-camera-outline", 60, GUINDA), fl = e.oculto(e.caja(330, 40, 60, 48, "#B56576", "#B9C4D3", 6));
        e.late(cam).aparece(fl).marca(c[0]).espera(150).late(cam).marca(c[1]).espera(150).late(cam).marca(c[2]);
        return e;
    }

    private static GuiaEscena fotosRepetidas() {
        GuiaEscena e = new GuiaEscena("la misma foto en dos bienes: se ve de cuál es y se quita del otro");
        Pieza f1 = e.foto(40, 18, 90, 66, SILLA, "#B56576"), f2 = e.foto(W - 130, 18, 90, 66, SILLA, "#B56576");
        e.texto(50, 90, 90, "TES/12 · SILLA", 10.5, true, TINTA);
        e.texto(W - 122, 90, 100, "TES/19 · MESA", 10.5, true, TINTA);
        Pieza ig = e.texto(192, 38, 30, "=", 22, true, GUINDA), b = e.boton(146, 98, 120, "No es de este", "mdi2i-image-remove", true);
        e.late(ig).clic(b).late(b).junto(() -> e.opacidad(f2, 0.12, 400), () -> e.desaparece(ig)).late(f1);
        return e;
    }

    private static GuiaEscena etiquetas() {
        GuiaEscena e = new GuiaEscena("se imprimen las etiquetas del área, se pegan y SIBIM lleva la cuenta");
        Pieza im = e.icono(24, 30, "mdi2p-printer", 58, GUINDA);
        Pieza et = e.oculto(e.caja(96, 46, 62, 32, "white", "#64748B", 4)), q = e.oculto(e.icono(99, 50, "mdi2q-qrcode", 20, TINTA)), n = e.oculto(e.texto(124, 53, 40, "TES/12", 9, true, TINTA));
        Pieza s = e.bien(282, 34, SILLA, GUINDA);
        Pieza cuenta = e.texto(176, 88, 160, "11 de 40 pegadas", 11, true, TINTA), bar = e.barra(176, 112, 190, 0.27);
        e.late(im).junto(() -> e.sube(et), () -> e.sube(q), () -> e.sube(n)).espera(150);
        e.junto(() -> e.lleva(et, 268, 62, 800), () -> e.lleva(q, 271, 66, 800), () -> e.lleva(n, 296, 69, 800)).late(s);
        e.junto(() -> e.cambia(cuenta, "12 de 40 pegadas", VERDE), () -> e.llena(bar, 0.3, 400));
        return e;
    }

    private static GuiaEscena qr() {
        GuiaEscena e = new GuiaEscena("el teléfono lee el QR de la etiqueta y abre la ficha del bien");
        e.caja(36, 32, 110, 70, "white", "#64748B", 6);
        Pieza q = e.icono(44, 40, "mdi2q-qrcode", 50, TINTA);
        e.texto(104, 56, 40, "TES/12", 10, true, TINTA);
        e.caja(262, 4, 74, 126, "#1F2937", null, 12);
        e.caja(267, 12, 64, 110, "white", null, 6);
        Pieza mira = e.icono(277, 42, "mdi2q-qrcode-scan", 40, GUINDA);
        Pieza foto = e.oculto(e.foto(274, 20, 50, 38, SILLA, "#B56576")), t1 = e.oculto(e.texto(272, 62, 58, "SILLA", 10, true, TINTA)), t2 = e.oculto(e.texto(272, 78, 58, "Tesorería", 9, false, GRIS)), ok = e.oculto(e.chip(272, 98, 54, "ACTIVO", VERDE_F, VERDE));
        Pieza l = e.oculto(e.raya(150, 66, 258, 66, GUINDA));
        e.late(q).aparece(l).late(mira).junto(() -> e.desaparece(l), () -> e.desaparece(mira));
        e.cascada(140, () -> e.aparece(foto), () -> e.aparece(t1), () -> e.aparece(t2), () -> e.aparece(ok));
        return e;
    }

    // ── Conteo ────────────────────────────────────────────────────────────────

    private static GuiaEscena conteo() {
        GuiaEscena e = new GuiaEscena("se marca cada bien que está enfrente y la barra dice cuántos faltan");
        Fila[] f = new Fila[3];
        Pieza[] c = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(36, 8 + i * 30, W - 48, "TES/" + (12 + i), new String[]{"SILLA", "LAPTOP", "ESCRITORIO"}[i], null);
            c[i] = e.casilla(12, 13 + i * 30);
        }
        Pieza n = e.texto(36, 98, 120, "0 de 3", 11, true, TINTA), b = e.barra(96, 104, 200, 0);
        e.clic(c[0]).junto(() -> e.marca(c[0]), () -> e.ilumina(f[0]), () -> e.llena(b, 0.33, 300), () -> e.cambia(n, "1 de 3"));
        e.clic(c[1]).junto(() -> e.marca(c[1]), () -> e.ilumina(f[1]), () -> e.llena(b, 0.66, 300), () -> e.cambia(n, "2 de 3"));
        e.clic(c[2]).junto(() -> e.marca(c[2]), () -> e.ilumina(f[2]), () -> e.llena(b, 1, 300), () -> e.cambia(n, "3 de 3", VERDE));
        return e;
    }

    private static GuiaEscena noCoincide() {
        GuiaEscena e = new GuiaEscena("«Incidencia» anota si está en mal estado, en otra área o si falta");
        Fila a = e.fila(0, "TES/12", "SILLA", null), b = e.fila(1, "TES/13", "LAPTOP", null);
        Pieza ok = e.oculto(e.chip(W - 128, 13, 104, "Visto", VERDE_F, VERDE)), in = e.boton(W - 128, 40, 104, "Incidencia", "mdi2a-alert-circle-outline", false);
        String[] n = {"Mal estado", "En otra área", "Faltante"};
        Pieza[] o = new Pieza[3];
        for (int i = 0; i < 3; i++) o[i] = e.oculto(e.chip(12 + i * 104, 78, 96, n[i], "#EEF2F7", TINTA));
        Pieza m = e.marco(o[1]);
        Pieza q = e.oculto(e.chip(W - 128, 43, 104, "En otra área", AMBAR_F, AMBAR));
        Pieza t = e.oculto(e.texto(12, 104, 260, "Nota: la tiene Catastro", 11, false, GRIS));
        e.ilumina(a).aparece(ok).apaga(a).clic(in).junto(() -> e.ilumina(b), () -> e.aparece(o[0]), () -> e.aparece(o[1]), () -> e.aparece(o[2]));
        e.clic(o[1]).aparece(m).junto(() -> e.desaparece(in), () -> e.aparece(q)).sube(t);
        return e;
    }

    private static GuiaEscena finalizarConteo() {
        GuiaEscena e = new GuiaEscena("al finalizar se guarda lo encontrado y las incidencias; lo que nadie marcó queda sin revisar");
        e.texto(16, 12, 180, "Tesorería", 13, true, TINTA);
        Pieza b = e.barra(16, 40, 200, 0.86);
        Pieza n = e.texto(16, 54, 200, "33 de 38", 11, true, TINTA);
        Pieza g = e.boton(16, 86, 130, "Finalizar conteo", "mdi2c-check-circle-outline", true);
        Pieza p = e.oculto(e.caja(252, 12, 144, 110, "white", LINEA, 10));
        Pieza x1 = e.oculto(e.chip(264, 24, 120, "36 encontrados", VERDE_F, VERDE)), x2 = e.oculto(e.chip(264, 56, 120, "1 con incidencia", AMBAR_F, AMBAR)), x3 = e.oculto(e.chip(264, 88, 120, "1 sin revisar", "#EEF2F7", TINTA));
        e.junto(() -> e.llena(b, 0.97, 700), () -> e.cambia(n, "37 de 38")).clic(g).late(g).sube(p).cascada(180, () -> e.aparece(x1), () -> e.aparece(x2), () -> e.aparece(x3));
        return e;
    }

    // ── Áreas ─────────────────────────────────────────────────────────────────

    private static GuiaEscena organigrama() {
        GuiaEscena e = new GuiaEscena("cada secretaría con sus direcciones, sus bienes y su avance");
        Pieza r1 = e.oculto(e.raya(206, 32, 90, 66, "#94A3B8")), r2 = e.oculto(e.raya(206, 32, 206, 66, "#94A3B8")), r3 = e.oculto(e.raya(206, 32, 322, 66, "#94A3B8"));
        e.chip(130, 12, 152, "Presidencia", GUINDA, "white");
        String[] n = {"Tesorería", "Obras Públicas", "Catastro"}, v = {"96 bienes", "214 bienes", "41 bienes"};
        Pieza[] c = new Pieza[3], t = new Pieza[3], s = new Pieza[3], b = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double x = 36 + i * 116;
            c[i] = e.oculto(e.caja(x, 66, 108, 64, "white", LINEA, 9));
            t[i] = e.oculto(e.texto(x + 10, 68, 94, n[i], 11, true, TINTA));
            s[i] = e.oculto(e.texto(x + 10, 84, 94, v[i], 10, false, GRIS));
            b[i] = e.oculto(e.chip(x + 8, 104, 92, new String[]{"Terminó", "Va en el paso 2", "Terminó"}[i], i == 1 ? AMBAR_F : VERDE_F, i == 1 ? AMBAR : VERDE));
        }
        e.junto(() -> e.aparece(r1), () -> e.aparece(r2), () -> e.aparece(r3));
        for (int i = 0; i < 3; i++) { int k = i; e.junto(() -> e.sube(c[k]), () -> e.aparece(t[k]), () -> e.aparece(s[k]), () -> e.aparece(b[k])); }
        return e;
    }

    private static GuiaEscena avance() {
        GuiaEscena e = new GuiaEscena("los tres pasos del área: entrar a SIBIM, revisar sus bienes y confirmar sus etiquetas");
        String[] n = {"Entrar a SIBIM", "Revisar bienes", "Etiquetas"};
        Pieza[] c = new Pieza[3], ok = new Pieza[3];
        Pieza bar = e.barra(80, 48, 252, 0);
        for (int i = 0; i < 3; i++) {
            double x = 62 + i * 126;
            e.caja(x, 34, 36, 36, "white", "#94A3B8", 18);
            e.centrado(x + 18, 41, 30, String.valueOf(i + 1), 14, true, GRIS);
            c[i] = e.oculto(e.caja(x, 34, 36, 36, VERDE, null, 18));
            ok[i] = e.oculto(e.icono(x + 6, 40, "mdi2c-check", 20, "#FFFFFF"));
            e.centrado(x + 18, 76, 100, n[i], 12, true, TINTA);
        }
        e.junto(() -> e.aparece(c[0]), () -> e.aparece(ok[0])).llena(bar, 0.5, 600).junto(() -> e.aparece(c[1]), () -> e.aparece(ok[1])).llena(bar, 1, 600).junto(() -> e.aparece(c[2]), () -> e.aparece(ok[2]));
        Pieza f = e.oculto(e.chip(136, 106, 140, "Los tres, hechos", VERDE_F, VERDE));
        e.sube(f);
        return e;
    }

    private static GuiaEscena revisarMisBienes() {
        GuiaEscena e = new GuiaEscena("con las flechas y Enter se revisan los bienes del área uno tras otro");
        Fila[] f = new Fila[3];
        Pieza[] ok = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(12, 8 + i * 30, 270, "OP/" + (11 + i), new String[]{"REVOLVEDORA", "ESCRITORIO", "PALA"}[i], null);
            ok[i] = e.oculto(e.chip(206, 11 + i * 30, 70, "Revisado", VERDE_F, VERDE));
        }
        Pieza k = e.tecla(306, 26, 70, "Enter ↵"), d = e.tecla(324, 62, 34, "↓");
        for (int i = 0; i < 3; i++) {
            int j = i;
            e.ilumina(f[j]).pulsa(k).aparece(ok[j]);
            if (j < 2) e.pulsa(d).apaga(f[j]);
        }
        return e;
    }

    private static GuiaEscena noEsDelArea() {
        GuiaEscena e = new GuiaEscena("el área avisa que el bien no es suyo y Patrimonio lo pasa a donde está, o dice que sí es suyo");
        Fila f = e.fila(0, "OP/18", "IMPRESORA", null);
        Pieza av = e.chip(W - 152, 13, 132, "«No es de mi área»", AMBAR_F, AMBAR);
        Pieza b1 = e.boton(12, 50, 146, "Pasar a Catastro", "mdi2s-swap-horizontal-bold", true), b2 = e.boton(168, 50, 92, "Es suyo", null, false);
        Pieza ok = e.oculto(e.chip(12, 92, 180, "Ya está en Catastro: CAT/42", VERDE_F, VERDE));
        e.late(av).mueve(b2).espera(150).clic(b1).late(b1).junto(() -> e.cambia(f.codigo, "CAT/42", VERDE), () -> e.desaparece(av)).sube(ok);
        return e;
    }

    private static GuiaEscena cuentas() {
        GuiaEscena e = new GuiaEscena("se ven las cuentas que se van a crear, una por área, y salen en hojas para entregar");
        String[] n = {"Tesorería", "Obras Públicas", "Catastro"};
        Pieza[] u = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            e.fila(12, 8 + i * 30, 252, "", "", null);
            e.texto(24, 11 + i * 30, 100, n[i], 11, true, TINTA);
            u[i] = e.oculto(e.chip(150, 11 + i * 30, 108, "cuenta lista", VERDE_F, VERDE));
        }
        Pieza b = e.boton(12, 101, 144, "Crear las cuentas", "mdi2a-account-multiple-plus-outline", true);
        Pieza h3 = e.oculto(e.hoja(314, 10, 72, 92, "CATASTRO")), h2 = e.oculto(e.hoja(302, 18, 72, 92, "OBRAS P.")), h1 = e.oculto(e.hoja(290, 26, 72, 92, "TESORERÍA"));
        e.clic(b).late(b).cascada(180, () -> e.aparece(u[0]), () -> e.aparece(u[1]), () -> e.aparece(u[2]));
        e.cascada(160, () -> e.sube(h3), () -> e.sube(h2), () -> e.sube(h1));
        return e;
    }

    private static GuiaEscena cuentaCompartida() {
        GuiaEscena e = new GuiaEscena("al entrar se confirma quién usa la cuenta; así cada cambio queda a su nombre");
        e.caja(16, 8, 180, 118, "white", LINEA, 12);
        e.icono(26, 16, "mdi2a-account-outline", 22, GUINDA);
        e.texto(56, 18, 130, "Cuenta de Catastro", 11.5, true, TINTA);
        Campo c = e.campo(30, 46, 152, "¿Quién usa la cuenta?", "Tu nombre");
        Pieza b = e.boton(30, 94, 84, "Entrar", null, true);
        Fila f = e.oculto(e.fila(216, 30, 182, "Hoy", "Ubicación", null));
        Pieza p = e.oculto(e.chip(216, 66, 130, "por " + EVA, VERDE_F, VERDE));
        e.escribe(c, EVA).clic(b).late(b).sube(f).aparece(p);
        return e;
    }

    private static GuiaEscena separarArea() {
        GuiaEscena e = new GuiaEscena("los bienes elegidos se van a un área nueva, con sus números nuevos");
        e.area(14, 10, 170, "Reglamentos");
        Pieza nueva = e.oculto(e.area(W - 184, 10, 170, "Mercado (nueva)"));
        Pieza b1 = e.bien(26, 42, SILLA, "#64748B"), b2 = e.bien(70, 42, COMPU, "#64748B"), b3 = e.bien(114, 42, ESCRITORIO, GUINDA), b4 = e.bien(26, 82, "mdi2f-fridge-outline", GUINDA);
        e.aparece(nueva).junto(() -> e.late(b3), () -> e.late(b4));
        e.junto(() -> e.lleva(b3, W - 170, 42, 800), () -> e.lleva(b4, W - 126, 42, 800));
        Pieza ok = e.oculto(e.chip(W - 170, 90, 116, "MER/1 y MER/2", VERDE_F, VERDE));
        e.sube(ok).junto(() -> e.late(b1), () -> e.late(b2));
        return e;
    }

    private static GuiaEscena actualizarDatos() {
        GuiaEscena e = new GuiaEscena("el área pone la ubicación, el estado y la foto de su bien, y guarda");
        Pieza v = e.foto(14, 24, 92, 80, "mdi2i-image-off-outline", "#94A3B8"), f = e.oculto(e.foto(14, 24, 92, 80, SILLA, "#B56576"));
        Campo u = e.campo(124, 4, 180, "Ubicación", "¿Dónde está?");
        Pieza b1 = e.chip(124, 58, 72, "BUENO", "#EEF2F7", TINTA), b2 = e.chip(202, 58, 72, "REGULAR", "#EEF2F7", TINTA), m = e.marco(b1);
        Pieza g = e.boton(124, 94, 96, "Guardar", "mdi2c-content-save-outline", true);
        e.escribe(u, "Oficina 2, ventana").clic(b1).aparece(m).clic(v).junto(() -> e.aparece(f), () -> e.opacidad(v, 0, 260)).clic(g).late(g);
        Pieza a = e.oculto(e.chip(236, 98, 110, "Datos al día", VERDE_F, VERDE));
        e.sube(a);
        return e;
    }

    /** Inicio of an área: its people with how many bienes each one has, and how many are in bad shape. */
    private static GuiaEscena quienTieneLosBienes() {
        GuiaEscena e = new GuiaEscena("cada persona del área con cuántos bienes tiene; un clic en una abre los suyos");
        e.texto(12, 0, 260, "Quién tiene los bienes", 11, true, TINTA);
        String[] quien = {"Ana Ejemplo", "Luis Prueba", "Rosa Muestra"};
        String[] cuantos = {"26 bienes", "14 bienes", "6 bienes"};
        double[] largo = {1, 0.54, 0.23};
        Pieza[] renglon = new Pieza[3], barra = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double y = 22 + i * 27;
            renglon[i] = e.caja(8, y - 2, 240, 26, "white", null, 6);
            e.texto(12, y, 150, quien[i], 10, false, TINTA);
            e.texto(172, y, 70, cuantos[i], 10, true, TINTA).letra.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
            barra[i] = e.barra(12, y + 17, 230, 0, GUINDA, "#F3EBEE", 5);
        }
        Pieza malos = e.caja(272, 24, 132, 72, "white", "#E2E8F0", 10);
        e.texto(284, 32, 110, "EN MAL ESTADO", 9, true, GRIS);
        Pieza cifra = e.texto(284, 48, 60, "0", 18, true, TINTA);
        e.texto(284, 76, 110, "Ver cuáles →", 9.5, false, GRIS);
        Pieza abre = e.oculto(e.chip(12, 108, 190, "Los 26 bienes de Ana Ejemplo", VERDE_F, VERDE));
        e.espera(250).cascada(140,
                () -> e.llena(barra[0], 1, 520), () -> e.llena(barra[1], largo[1], 520), () -> e.llena(barra[2], largo[2], 520))
            .cambia(cifra, "3").late(malos).espera(300).clic(renglon[0]).sube(abre);
        return e;
    }

    /** Inicio › Actividad reciente: from which área to which, its new número, and then «Recibido». */
    private static GuiaEscena actividadReciente() {
        GuiaEscena e = new GuiaEscena("una transferencia dice de qué área a cuál se fue el bien, su número nuevo y cuándo ya lo recibieron");
        e.texto(12, 0, 200, "Actividad reciente", 11, true, TINTA);
        e.caja(8, 22, 396, 46, "white", "#E2E8F0", 10);
        e.bien(16, 29, SILLA, "#B56576");
        Pieza numeros = e.oculto(e.texto(62, 27, 190, "OBR/12 → CUL/08", 11.5, true, GUINDA_D));
        Pieza deA = e.oculto(e.texto(62, 45, 220, "de Obras Públicas a Cultura", 10, false, GRIS));
        Pieza falta = e.chip(312, 34, 84, "Por recibir", AMBAR_F, AMBAR), ya = e.oculto(e.chip(312, 34, 84, "Recibido", VERDE_F, VERDE));
        Pieza alerta = e.oculto(e.chip(12, 88, 250, "Alertas: primero los que no tienen resguardo", "#EEF2F7", TINTA));
        e.espera(250).aparece(numeros).aparece(deA).late(falta).espera(500)
            .junto(() -> e.desaparece(falta), () -> e.aparece(ya)).late(ya).espera(300).sube(alerta);
        return e;
    }

    private static GuiaEscena contestarAlActualizar() {
        GuiaEscena e = new GuiaEscena("el área contesta si el bien es suyo, guarda y su avance sube");
        e.foto(14, 24, 92, 80, SILLA, "#B56576");
        e.texto(124, 8, 230, "¿Este bien es de tu área?", 11.5, true, TINTA);
        Pieza si = e.chip(124, 30, 92, "Sí es de mi área", "#EEF2F7", TINTA), m = e.marco(si);
        e.chip(222, 30, 56, "No es", "#EEF2F7", TINTA);
        Pieza g = e.boton(124, 68, 96, "Guardar", "mdi2c-content-save-outline", true);
        Pieza a0 = e.texto(236, 74, 120, "Revisados: 7 de 34", 10.5, false, GRIS), a1 = e.oculto(e.chip(232, 70, 124, "Revisados: 8 de 34", VERDE_F, VERDE));
        e.clic(si).aparece(m).clic(g).late(g).junto(() -> e.opacidad(a0, 0, 200), () -> e.sube(a1)).late(a1);
        return e;
    }

    private static GuiaEscena municipio() {
        GuiaEscena e = new GuiaEscena("los nombres que se capturan una vez salen en las firmas de todos los formatos");
        Campo a = e.campo(12, 6, 170, "Titular del área", "—"), b = e.campo(12, 56, 170, "Cargo", "—");
        e.hoja(246, 6, 132, 122, "RESGUARDO");
        e.caja(252, 74, 120, 48, "white", null, 2);
        e.raya(262, 92, 362, 92, "#64748B");
        Pieza n = e.oculto(e.texto(270, 92, 100, EVA, 10, true, TINTA)), c = e.oculto(e.texto(270, 106, 100, "Directora de área", 9, false, GRIS));
        e.escribe(a, EVA).escribe(b, "Directora de área").espera(150).sube(n).sube(c);
        return e;
    }

    private static GuiaEscena vehiculos() {
        GuiaEscena e = new GuiaEscena("los datos de cada vehículo pasan a su anexo y a su resguardo");
        Pieza v = e.icono(24, 18, CARRO, 64, GUINDA);
        Campo a = e.campo(112, 4, 110, "Placas", "—"), b = e.campo(112, 48, 110, "Póliza", "—"), c = e.campo(112, 90, 110, "Tarjeta", "—");
        Pieza h = e.oculto(e.hoja(268, 10, 104, 114, "VEHÍCULO"));
        Pieza s1 = e.oculto(e.chip(274, 44, 92, "Placas: sí", VERDE_F, VERDE)), s2 = e.oculto(e.chip(274, 68, 92, "Póliza: sí", VERDE_F, VERDE)), s3 = e.oculto(e.chip(274, 92, 92, "Tarjeta: sí", VERDE_F, VERDE));
        e.late(v).escribe(a, "HX-000-A").escribe(b, "P-778").escribe(c, "T-1520").sube(h).cascada(160, () -> e.aparece(s1), () -> e.aparece(s2), () -> e.aparece(s3));
        return e;
    }

    // ── El sistema ────────────────────────────────────────────────────────────

    private static GuiaEscena bienvenida() {
        GuiaEscena e = new GuiaEscena("cada paso marca su botón en la pantalla y deja probarlo");
        e.caja(14, 8, 240, 118, "white", LINEA, 10);
        e.caja(14, 8, 56, 118, "#EEF2F7", LINEA, 10);
        for (int i = 0; i < 4; i++) e.caja(22, 22 + i * 24, 40, 8, "#C3CEDB", null, 4);
        e.caja(80, 18, 90, 10, "#C3CEDB", null, 5);
        Pieza b = e.boton(180, 14, 64, "Nuevo", null, true), m = e.marco(b);
        for (int i = 0; i < 3; i++) e.caja(80, 50 + i * 24, 162, 16, "#F1F5F9", LINEA, 5);
        Pieza p = e.oculto(e.caja(270, 22, 126, 76, "white", GUINDA, 10)), t = e.oculto(e.texto(282, 28, 106, "Paso 1 de 4", 10.5, true, GUINDA)),
            l1 = e.oculto(e.caja(282, 52, 96, 6, "#C3CEDB", null, 3)), l2 = e.oculto(e.caja(282, 64, 76, 6, "#C3CEDB", null, 3)), pr = e.oculto(e.chip(282, 76, 102, "Probarlo ahora", ROSA, GUINDA));
        e.aparece(m).junto(() -> e.sube(p), () -> e.sube(t), () -> e.sube(l1), () -> e.sube(l2)).sube(pr).clic(pr).late(pr);
        return e;
    }

    private static GuiaEscena porHacer() {
        GuiaEscena e = new GuiaEscena("«Por hacer» dice qué falta; un clic lo abre y el número baja hasta quedar listo");
        String[] n = {"Empieza aquí", "Sin factura", "Sin foto"}, v = {"12", "48", "739"};
        Pieza[] c = new Pieza[3], x = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            c[i] = e.caja(14 + i * 132, 20, 122, 88, "white", i == 0 ? GUINDA : LINEA, 12);
            e.texto(26 + i * 132, 26, 104, n[i], 11.5, true, i == 0 ? GUINDA : TINTA);
            x[i] = e.texto(26 + i * 132, 48, 80, v[i], 24, true, TINTA);
            e.texto(26 + i * 132, 82, 80, "bienes", 10.5, false, GRIS);
        }
        Pieza ok = e.oculto(e.icono(96, 54, "mdi2c-check-circle", 26, VERDE));
        e.clic(c[0]).cambia(x[0], "8").espera(220).cambia(x[0], "3").espera(220).cambia(x[0], "0", VERDE).aparece(ok).late(ok);
        return e;
    }

    private static GuiaEscena menuMas() {
        GuiaEscena e = new GuiaEscena("«Más» de Bienes abre, por secciones, lo que trabaja con muchos bienes a la vez");
        Pieza b = e.boton(16, 10, 76, "··· Más ▾", null, false);
        Pieza m = e.oculto(e.caja(16, 40, 200, 88, "white", LINEA, 9));
        String[] n = {"Completar datos", "Completar por factura", "Lo seguro, de una vez"};
        Pieza[] t = new Pieza[3], l = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            l[i] = e.oculto(e.caja(22, 46 + i * 27, 188, 24, ROSA, null, 6));
            t[i] = e.oculto(e.texto(32, 48 + i * 27, 170, n[i], 11, true, TINTA));
        }
        Fila[] f = new Fila[3];
        Pieza[] ok = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            f[i] = e.fila(236, 16 + i * 34, 162, "TES/" + (12 + i), "", null);
            ok[i] = e.oculto(e.chip(304, 19 + i * 34, 88, "completo", VERDE_F, VERDE));
        }
        e.clic(b).sube(m).junto(() -> e.aparece(t[0]), () -> e.aparece(t[1]), () -> e.aparece(t[2]));
        e.mueve(t[0]).aparece(l[0]).desaparece(l[0]).mueve(t[1]).aparece(l[1]).clic(t[1]);
        e.cascada(160, () -> e.aparece(ok[0]), () -> e.aparece(ok[1]), () -> e.aparece(ok[2]));
        return e;
    }

    private static GuiaEscena sinInternet() {
        GuiaEscena e = new GuiaEscena("sin internet se sigue capturando; al volver, todo se sube solo");
        Pieza red = e.icono(30, 40, "mdi2w-web", 44, VERDE), no = e.oculto(e.icono(30, 40, "mdi2w-wifi-off", 44, "#B45309"));
        Pieza fr = e.oculto(e.chip(12, 10, 92, "Sin conexión", AMBAR_F, AMBAR));
        e.icono(176, 34, "mdi2l-laptop", 60, TINTA);
        Pieza a = e.oculto(e.chip(166, 100, 92, "1 guardado aquí", "#EEF2F7", TINTA));
        Pieza nube = e.icono(316, 40, "mdi2c-cloud-upload-outline", 46, GUINDA), ok = e.oculto(e.chip(302, 100, 78, "Subido", VERDE_F, VERDE));
        Pieza d = e.oculto(e.bien(189, 46, SILLA, GUINDA));
        e.junto(() -> e.desaparece(red), () -> e.aparece(no), () -> e.aparece(fr)).espera(250).aparece(d).sube(a).espera(400);
        e.junto(() -> e.aparece(red), () -> e.desaparece(no), () -> e.desaparece(fr)).junto(() -> e.lleva(d, 324, 46, 800), () -> e.desaparece(a)).opacidad(d, 0, 160).late(nube).aparece(ok);
        return e;
    }

    private static GuiaEscena guiaImpresa() {
        GuiaEscena e = new GuiaEscena("el menú de tu cuenta saca la guía para imprimir: cada tema con sus pasos y un ejemplo");
        e.caja(12, 16, 156, 102, "white", LINEA, 8);
        e.texto(24, 26, 136, "Guías y tutorial (F2)", 10, false, TINTA);
        Pieza g = e.chip(18, 50, 144, "Guía para imprimir", ROSA, GUINDA), m = e.marco(g);
        e.texto(24, 88, 136, "Acerca de SIBIM", 10, false, GRIS);
        Pieza h = e.oculto(e.hoja(196, 8, 200, 118, "GUÍA RÁPIDA DE SIBIM", false));
        e.llevaRenglones(h, 3);
        Pieza ej = e.oculto(e.chip(204, 66, 150, "Un ejemplo por tema", ROSA, GUINDA));
        Pieza k = e.oculto(e.chip(204, 96, 110, "Si algo no sale", "#EEF2F7", TINTA));
        e.aparece(m).clic(g).sube(h).espera(200).sube(ej).espera(150).sube(k);
        return e;
    }

    private static GuiaEscena loPocoUsado() {
        GuiaEscena e = new GuiaEscena("lo que casi no se usaba ya funciona: el mantenimiento sale en Alertas y restaurar dice de cuándo es el respaldo");
        Pieza a = e.oculto(e.chip(16, 14, 184, "Mantenimiento en Alertas", ROSA, GUINDA));
        Pieza b = e.oculto(e.chip(212, 14, 184, "Filtros con sus fechas", ROSA, GUINDA));
        Pieza c = e.oculto(e.chip(16, 50, 184, "Un correo de prueba", "#EEF2F7", TINTA));
        Pieza d = e.oculto(e.chip(212, 50, 184, "Reportes: Generar ahora", "#EEF2F7", TINTA));
        Pieza r = e.oculto(e.chip(16, 92, 380, "Restaurar: de cuándo es, y una copia de lo de hoy", ROSA, GUINDA));
        e.sube(a).espera(120).sube(b).espera(120).sube(c).espera(120).sube(d).espera(250).sube(r).late(r);
        return e;
    }

    // ── Bienes «A» (4-dic-2026) ───────────────────────────────────────────────

    private static GuiaEscena bienesConFoto() {
        GuiaEscena e = new GuiaEscena("en Bienes, cada renglón con su foto y quién lo tiene; las pestañas dicen cuántos no tienen foto, costo o resguardo");
        Pieza todos = e.chip(16, 10, 112, "Todos  2,981", GUINDA, "white");
        Pieza todosNo = e.oculto(e.chip(16, 10, 112, "Todos  2,981", "#EEF2F7", TINTA));
        Pieza sinFoto = e.chip(136, 10, 112, "Sin foto  267", "#EEF2F7", TINTA);
        Pieza sinFotoSi = e.oculto(e.chip(136, 10, 112, "Sin foto  267", GUINDA, "white"));
        e.chip(256, 10, 140, "En mal estado  85", "#EEF2F7", TINTA);
        // A bien with its photo...
        Pieza foto = e.oculto(e.foto(16, 46, 44, 44, SILLA, "#B56576"));
        Pieza n = e.oculto(e.texto(70, 48, 170, "SILLA SECRETARIAL", 12, true, TINTA));
        Pieza c = e.oculto(e.texto(70, 68, 170, "TES/12 · REQUIEZ", 11, false, GRIS));
        Pieza ini = e.oculto(e.chip(250, 56, 28, "AE", ROSA, GUINDA));
        Pieza p = e.oculto(e.texto(286, 48, 116, ANA, 11, true, TINTA));
        Pieza a = e.oculto(e.texto(286, 68, 116, "Tesorería", 11, false, GRIS));
        // ...and, on «Sin foto», one without.
        Pieza hueco = e.oculto(e.caja(16, 46, 44, 44, "#F8FAFC", "#B9C4D3", 6));
        Pieza camara = e.oculto(e.icono(26, 56, "mdi2c-camera-off", 20, GRIS));
        Pieza k = e.oculto(e.texto(16, 104, 380, "Un clic en la foto la abre en grande; en la persona, su ficha", 11, false, GRIS));
        e.sube(foto).sube(n).sube(c).espera(150).sube(ini).sube(p).sube(a).espera(400)
            .clic(sinFoto).junto(() -> e.desaparece(todos), () -> e.aparece(todosNo), () -> e.aparece(sinFotoSi),
                () -> e.desaparece(foto), () -> e.aparece(hueco), () -> e.aparece(camara),
                () -> e.cambia(n, "ESCRITORIO EN L"), () -> e.cambia(c, "TES/13 · GEBESA"))
            .late(sinFotoSi).sube(k);
        return e;
    }

    /** 4-dic-2026: the icons and tabs of Bienes in the other lists. */
    private static GuiaEscena listasConDibujos() {
        GuiaEscena e = new GuiaEscena("en las demás listas, pestañas con su número y cada bien con el dibujo de su categoría en su color");
        Pieza todos = e.chip(16, 10, 112, "Todos  133", GUINDA, "white");
        Pieza todosNo = e.oculto(e.chip(16, 10, 112, "Todos  133", "#EEF2F7", TINTA));
        Pieza por = e.chip(136, 10, 130, "Por recibir  12", AMBAR_F, AMBAR);
        Pieza porSi = e.oculto(e.chip(136, 10, 130, "Por recibir  12", GUINDA, "white"));
        e.chip(274, 10, 122, "Recibidos  121", "#EEF2F7", TINTA);
        // A bien with the drawing of its categoría, and where it went.
        Pieza fondo = e.oculto(e.caja(16, 50, 32, 32, "#DBEAFE", "#DBEAFE", 8));
        Pieza dibujo = e.oculto(e.icono(23, 57, "mdi2l-laptop", 18, "#1D4ED8"));
        Pieza n = e.oculto(e.texto(58, 48, 220, "COMPUTADORA PORTÁTIL", 12, true, TINTA));
        Pieza edificio = e.oculto(e.icono(56, 66, "mdi2o-office-building-outline", 12, GRIS));
        Pieza a = e.oculto(e.texto(74, 68, 200, "de Tesorería a Catastro", 11, false, GRIS));
        Pieza estado = e.oculto(e.chip(286, 56, 110, "Por recibir", AMBAR_F, AMBAR));
        Pieza k = e.oculto(e.texto(16, 104, 380, "Con el mouse sobre el dibujo dice su categoría: «Equipo de cómputo»", 11, false, GRIS));
        e.sube(fondo).sube(dibujo).sube(n).espera(120).sube(edificio).sube(a).espera(200).aparece(estado).espera(400)
            .clic(por).junto(() -> e.desaparece(todos), () -> e.aparece(todosNo), () -> e.aparece(porSi))
            .late(porSi).sube(k);
        return e;
    }

    private static GuiaEscena movimientosALaVista() {
        GuiaEscena e = new GuiaEscena("en Movimientos cada renglón dice de qué área a cuál, quién lo hizo y si ya lo recibieron");
        Pieza f = e.oculto(e.chip(16, 14, 380, "Buscar · Tipo · Área · Categoría · Periodo", "#EEF2F7", TINTA));
        Pieza n = e.oculto(e.texto(16, 56, 250, "TES/67 → DCAT/80", 13, true, GUINDA));
        Pieza d = e.oculto(e.texto(16, 78, 250, "de Tesorería a Dirección de Catastro", 11, false, GRIS));
        Pieza q = e.oculto(e.texto(16, 98, 250, "25 nov 10:44 · Patrimonio", 11, false, GRIS));
        Pieza por = e.oculto(e.chip(286, 62, 110, "Por recibir", "#FEF3C7", "#78350F"));
        Pieza rec = e.oculto(e.chip(286, 62, 110, "Recibido", "#D1FAE5", "#064E3B"));
        e.sube(f).espera(200).sube(n).sube(d).sube(q).espera(150).aparece(por).espera(500)
            .junto(() -> e.desaparece(por), () -> e.aparece(rec)).late(rec);
        return e;
    }

    private static GuiaEscena resguardosALaVista() {
        GuiaEscena e = new GuiaEscena("en Resguardos cada renglón dice quién, su cargo, cuántos bienes y cuál es el primero");
        Pieza f = e.oculto(e.chip(16, 14, 380, "Vigentes  320 · Con temporales  4 · Cancelados  36", "#EEF2F7", TINTA));
        Pieza n = e.oculto(e.texto(16, 56, 250, "11 bienes", 13, true, TINTA));
        Pieza b = e.oculto(e.texto(16, 78, 250, "PRES/47 ESCRITORIO…  y 10 más", 11, false, GRIS));
        Pieza q = e.oculto(e.texto(16, 98, 250, "RSG-2026-000357 · 1 dic 2026", 11, false, GRIS));
        Pieza v = e.oculto(e.chip(286, 62, 110, "Vigente", "#D1FAE5", "#064E3B"));
        e.sube(f).espera(200).sube(n).sube(b).sube(q).espera(150).aparece(v).late(v);
        return e;
    }

    private static GuiaEscena categoriasJuntas() {
        GuiaEscena e = new GuiaEscena("en Categorías, el nombre con su partida y una barra con cuántos bienes tiene");
        Pieza c = e.oculto(e.caja(16, 18, 30, 30, "#EDE9FE", "#EDE9FE", 8));
        Pieza n = e.oculto(e.texto(56, 18, 220, "Muebles de Oficina y Estantería", 12, true, TINTA));
        Pieza p = e.oculto(e.texto(56, 36, 220, "Partida 511 · 1.2.4.1.1.511", 11, false, GRIS));
        Pieza k = e.oculto(e.texto(16, 74, 60, "1,307", 14, true, TINTA));
        Pieza pista = e.oculto(e.caja(82, 80, 300, 7, "#F1E4E8", "#F1E4E8", 4));
        Pieza lleno = e.oculto(e.caja(82, 80, 300, 7, GUINDA, GUINDA, 4));
        e.sube(c).sube(n).sube(p).espera(200).sube(k).aparece(pista).aparece(lleno).late(lleno);
        return e;
    }

    private static GuiaEscena documentosALaVista() {
        GuiaEscena e = new GuiaEscena("en Préstamos cada renglón dice el bien con su número, cuándo se devuelve y cuántos días faltan");
        Pieza f = e.oculto(e.chip(16, 12, 380, "Buscar · Estado · Área · Periodo", "#EEF2F7", TINTA));
        Pieza n = e.oculto(e.texto(16, 50, 220, "SILLAS NEGRAS CROMADAS", 12, true, TINTA));
        Pieza c = e.oculto(e.texto(16, 68, 220, "RMP/70 · Jornada de vacunación", 11, false, GUINDA));
        Pieza d = e.oculto(e.texto(232, 50, 90, "15 dic 2026", 12, false, TINTA));
        Pieza q = e.oculto(e.texto(232, 68, 90, "faltan 12 días", 11, false, GRIS));
        Pieza v = e.oculto(e.chip(320, 54, 80, "Prestado", VERDE_F, VERDE));
        Pieza q2 = e.oculto(e.texto(232, 68, 90, "venció ayer", 11, true, AMBAR));
        Pieza v2 = e.oculto(e.chip(320, 54, 80, "Vencido", AMBAR_F, AMBAR));
        Pieza k = e.oculto(e.texto(16, 104, 380, "5 prestados · 1 vencido · 1 devuelto", 11, false, GRIS));
        e.sube(f).espera(200).sube(n).sube(c).espera(150).sube(d).sube(q).aparece(v).espera(400)
            .junto(() -> e.desaparece(q), () -> e.desaparece(v), () -> e.aparece(q2), () -> e.aparece(v2)).late(v2).sube(k);
        return e;
    }

    private static GuiaEscena depreciacionTabla() {
        GuiaEscena e = new GuiaEscena("en Depreciación, el bien con su categoría y área, lo que le queda de vida útil y una barra con lo depreciado");
        Pieza n = e.oculto(e.texto(16, 22, 200, "ADAPTADOR MONTURA", 12, true, TINTA));
        Pieza a = e.oculto(e.texto(16, 40, 200, "Cámaras · Comunicación Social", 11, false, GRIS));
        Pieza v = e.oculto(e.texto(222, 22, 90, "3 años", 12, false, TINTA));
        Pieza q = e.oculto(e.texto(222, 40, 90, "le queda 1 año", 11, false, GRIS));
        Pieza m = e.oculto(e.texto(16, 80, 120, "$5,958.78", 13, true, TINTA));
        Pieza pista = e.oculto(e.caja(140, 86, 200, 7, "#F1E4E8", "#F1E4E8", 4));
        Pieza lleno = e.oculto(e.caja(140, 86, 88, 7, GUINDA, GUINDA, 4));
        Pieza pct = e.oculto(e.texto(350, 80, 50, "44 %", 12, true, TINTA));
        e.sube(n).sube(a).espera(150).sube(v).sube(q).espera(200).sube(m).aparece(pista).aparece(lleno).aparece(pct).late(lleno);
        return e;
    }

    private static GuiaEscena tarjetasParejas() {
        GuiaEscena e = new GuiaEscena("las tarjetas del Organigrama, de tres en tres y del mismo alto, con sus cifras dichas");
        Pieza t1 = e.oculto(e.caja(16, 14, 120, 104, "white", GUINDA, 10));
        Pieza t2 = e.oculto(e.caja(146, 14, 120, 104, "white", LINEA, 10));
        Pieza t3 = e.oculto(e.caja(276, 14, 120, 104, "white", LINEA, 10));
        Pieza c = e.oculto(e.texto(28, 28, 100, "312", 18, true, TINTA));
        Pieza l = e.oculto(e.texto(28, 54, 100, "bienes", 11, false, GRIS));
        Pieza a = e.oculto(e.chip(26, 84, 100, "1 alerta", "#FEE2E2", "#7F1D1D"));
        e.junto(() -> e.sube(t1), () -> e.sube(t2), () -> e.sube(t3)).sube(c).sube(l).espera(200).aparece(a).late(a);
        return e;
    }

    private static GuiaEscena atajos() {
        GuiaEscena e = new GuiaEscena("los atajos del teclado: Ctrl + K busca, Ctrl + N crea, F2 abre las guías");
        Pieza c1 = e.tecla(20, 14, 48, "Ctrl"), k = e.tecla(74, 14, 34, "K"), c2 = e.tecla(20, 54, 48, "Ctrl"), n = e.tecla(74, 54, 34, "N"), f2 = e.tecla(74, 94, 34, "F2");
        Pieza r1 = e.oculto(e.chip(126, 18, 180, "Busca en todo SIBIM", ROSA, GUINDA)), r2 = e.oculto(e.chip(126, 58, 180, "Un registro nuevo", ROSA, GUINDA)), r3 = e.oculto(e.chip(126, 98, 180, "Estas guías", ROSA, GUINDA));
        e.junto(() -> e.pulsa(c1), () -> e.pulsa(k)).aparece(r1).espera(250).junto(() -> e.pulsa(c2), () -> e.pulsa(n)).aparece(r2).espera(250).pulsa(f2).aparece(r3);
        return e;
    }

    private static GuiaEscena deshacer() {
        GuiaEscena e = new GuiaEscena("después de cada cambio, «Deshacer» o Ctrl + Z lo regresa como estaba");
        Fila f = e.fila(12, 48, W - 24, "TES/12", "SILLA", ANA);
        Pieza a = e.aviso("Cambió de persona", true);
        Pieza d = new Pieza(a.nodo, W - 82, 12, 66, 20);
        Pieza k1 = e.tecla(12, 90, 48, "Ctrl"), k2 = e.tecla(66, 90, 34, "Z"), t = e.texto(110, 94, 160, "hace lo mismo", 11, false, GRIS);
        e.cambia(f.persona, LUIS, GUINDA).aparece(a).espera(250).clic(d).desaparece(a).cambia(f.persona, ANA, VERDE).espera(200).junto(() -> e.pulsa(k1), () -> e.pulsa(k2)).late(t);
        return e;
    }

    private static GuiaEscena textoGrande() {
        GuiaEscena e = new GuiaEscena("«Texto: Grande» hace crecer la letra y las columnas para que nada se corte");
        Pieza b = e.boton(16, 14, 116, "Texto: Normal", "mdi2f-format-size", false), b2 = e.oculto(e.boton(16, 14, 116, "Texto: Grande", "mdi2f-format-size", true));
        Pieza a1 = e.texto(34, 58, 60, "Aa", 18, true, GUINDA);
        Pieza a2 = e.oculto(e.texto(28, 50, 90, "Aa", 34, true, GUINDA));
        Pieza f1 = e.caja(160, 34, 236, 30, "white", LINEA, 7), t1 = e.texto(172, 38, 216, "SILLA SECRETARIAL", 11, true, TINTA), t2 = e.oculto(e.texto(172, 36, 216, "SILLA SECRETARIAL", 15, true, TINTA));
        Pieza u1 = e.texto(172, 78, 216, "Tesorería · Oficina 2", 11, false, GRIS), u2 = e.oculto(e.texto(172, 76, 216, "Tesorería · Oficina 2", 14, false, GRIS));
        e.clic(b).junto(() -> e.aparece(b2), () -> e.desaparece(a1), () -> e.aparece(a2), () -> e.desaparece(t1), () -> e.aparece(t2), () -> e.desaparece(u1), () -> e.aparece(u2)).junto(() -> e.late(a2), () -> e.late(f1));
        return e;
    }

    private static GuiaEscena masEspacio() {
        GuiaEscena e = new GuiaEscena("el nombre que salía cortado ahora se lee completo");
        e.texto(16, 8, 120, "Antes", 11, true, GRIS);
        e.fila(16, 28, 150, "TES/12", "SILLA SEC…", null);
        e.texto(16, 68, 120, "Ahora", 11, true, VERDE);
        Pieza c = e.caja(16, 88, 150, 30, "white", GUINDA, 7), l = e.oculto(e.caja(16, 88, 372, 30, "white", GUINDA, 7));
        Pieza co = e.texto(26, 91, 60, "TES/12", 11, true, GUINDA), t = e.texto(92, 91, 70, "SILLA SEC…", 11, false, TINTA);
        Pieza t2 = e.oculto(e.texto(92, 91, 290, "SILLA SECRETARIAL CON RODAJAS, COLOR NEGRO", 11, true, TINTA));
        e.espera(400).junto(() -> e.aparece(l), () -> e.opacidad(c, 0, 300)).junto(() -> e.desaparece(t), () -> e.aparece(t2)).late(co);
        return e;
    }

    private static GuiaEscena historial() {
        GuiaEscena e = new GuiaEscena("el historial dice qué cambió: de qué valor a cuál, quién y cuándo");
        e.raya(26, 22, 26, 116, "#C3CEDB");
        String[] q = {"Transferencia", "Cambio de persona", "Cambio de precio"}, d = {"TES/12 → OP/41", ANA + " → " + LUIS, "$2,000 → $2,320"};
        String[] i = {"mdi2s-swap-horizontal", "mdi2a-account-switch-outline", "mdi2c-cash"};
        for (int k = 0; k < 3; k++) {
            double y = 8 + k * 41;
            Pieza p = e.oculto(e.caja(16, y + 6, 22, 22, ROSA, GUINDA, 11)), ic = e.oculto(e.icono(19, y + 9, i[k], 12, GUINDA));
            Pieza t = e.oculto(e.texto(50, y, 170, q[k], 11.5, true, TINTA)), v = e.oculto(e.texto(50, y + 16, 260, d[k], 11, false, GRIS));
            e.junto(() -> e.aparece(p), () -> e.aparece(ic), () -> e.sube(t), () -> e.sube(v)).espera(220);
        }
        return e;
    }

    // ── Auditoría (2-dic-2026) ───────────────────────────────────────────────

    private static GuiaEscena auditoria() {
        GuiaEscena e = new GuiaEscena("la Auditoría cuenta cada cosa en una frase, por día; al elegir una, al lado sale qué cambió: antes y ahora");
        e.texto(12, 2, 120, "AYER", 10, true, GUINDA);
        Pieza luz = e.oculto(e.caja(6, 18, 242, 46, ROSA, ROSA, 8));
        String[][] r = {{"23:39", "mdi2s-swap-horizontal", "TES/12 SILLA pasó de", ANA + " a " + LUIS}, {"22:08", "mdi2p-plus", "Se registró TES/40", "TALADRO · Tesorería"}};
        String[][] tono = {{DORADO_F, DORADO}, {VERDE_F, VERDE}};
        Pieza primera = null;
        for (int i = 0; i < 2; i++) {
            double y = 22 + i * 50;
            Pieza h = e.oculto(e.texto(12, y + 8, 40, r[i][0], 10, false, GRIS));
            Pieza d = e.oculto(e.caja(48, y + 2, 26, 26, tono[i][0], tono[i][0], 13));
            Pieza ic = e.oculto(e.icono(53, y + 7, r[i][1], 15, tono[i][1]));
            Pieza t1 = e.oculto(e.texto(82, y, 166, r[i][2], 10.5, true, TINTA));
            Pieza t2 = e.oculto(e.texto(82, y + 15, 166, r[i][3], 10.5, i == 0, i == 0 ? GUINDA : GRIS));
            if (i == 0) primera = t1;
            e.junto(() -> e.aparece(h), () -> e.aparece(d), () -> e.aparece(ic), () -> e.sube(t1), () -> e.sube(t2)).espera(160);
        }
        e.caja(258, 6, 146, 122, "white", LINEA, 10);
        Pieza vacio = e.texto(268, 58, 130, "Elige un renglón", 10.5, false, GRIS);
        Pieza q = e.oculto(e.texto(268, 14, 130, "QUÉ CAMBIÓ", 9.5, true, GRIS));
        Pieza c = e.oculto(e.caja(266, 32, 130, 64, FONDO, LINEA, 8));
        Pieza campo = e.oculto(e.texto(274, 37, 116, "Resguardante", 10, true, TINTA));
        Pieza antes = e.oculto(e.texto(274, 53, 116, ANA, 10.5, false, "#8A94A6"));
        Pieza ahora = e.oculto(e.texto(274, 71, 116, "→ " + LUIS, 10.5, true, TINTA));
        e.espera(300).clic(primera).junto(() -> e.aparece(luz), () -> e.desaparece(vacio));
        e.junto(() -> e.aparece(q), () -> e.sube(c), () -> e.sube(campo)).espera(120).sube(antes).espera(160).sube(ahora);
        return e;
    }

    private static GuiaEscena conTeclado() {
        GuiaEscena e = new GuiaEscena("con Tab llegas a cada barra de la gráfica y Enter abre sus bienes; el estado de un resguardo se lee completo");
        e.texto(12, 2, 200, "Bienes por área", 11, true, TINTA);
        String[] a = {"Seguridad Pública", "Obras Públicas", "Presidencia"};
        double[] w = {150, 110, 74};
        Pieza[] b = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double y = 24 + i * 26;
            e.texto(12, y + 2, 110, a[i], 10, false, GRIS);
            b[i] = e.caja(124, y, w[i], 18, i == 0 ? GUINDA : "#C9A3AF", i == 0 ? GUINDA : "#C9A3AF", 4);
        }
        Pieza tab = e.tecla(300, 26, 50, "Tab ⇥"), enter = e.tecla(300, 62, 64, "Enter ↵");
        Pieza m1 = e.oculto(e.marco(b[0])), m2 = e.oculto(e.marco(b[1]));
        Pieza ok = e.oculto(e.chip(124, 106, 210, "Bienes de Obras Públicas", VERDE_F, VERDE));
        e.pulsa(tab).aparece(m1).espera(250).pulsa(tab).junto(() -> e.desaparece(m1), () -> e.aparece(m2)).espera(250).pulsa(enter).sube(ok);
        return e;
    }

    private static GuiaEscena avisos() {
        GuiaEscena e = new GuiaEscena("la campana cuenta solo lo que tú atiendes");
        Pieza b = e.icono(40, 36, "mdi2b-bell-outline", 54, GUINDA), n1 = e.chip(78, 30, 40, "99+", GUINDA, "white"), n2 = e.oculto(e.chip(78, 30, 30, "3", GUINDA, "white"));
        Fila f1 = e.oculto(e.fila(152, 14, 246, "Tú", "3 bienes sin resguardo", null)), f2 = e.oculto(e.fila(152, 48, 246, "El área", "96 esperan su acuse", null));
        e.late(b).junto(() -> e.desaparece(n1), () -> e.aparece(n2)).late(n2).sube(f1).ilumina(f1).sube(f2).opacidad(f2, 0.55, 260);
        return e;
    }

    private static GuiaEscena ligero() {
        GuiaEscena e = new GuiaEscena("en una computadora lenta se marca «Modo ligero» y las pantallas abren antes");
        Pieza c = e.casilla(16, 18);
        e.texto(40, 15, 200, "Modo ligero", 13, true, TINTA);
        Pieza v = e.icono(48, 56, "mdi2s-speedometer", 54, GUINDA);
        e.texto(176, 54, 120, "Antes", 11, true, GRIS);
        e.texto(176, 90, 120, "Con modo ligero", 11, true, VERDE);
        Pieza b1 = e.barra(176, 74, 200, 0), b2 = e.barra(176, 110, 200, 0);
        e.junto(() -> e.llena(b1, 1, 1600)).clic(c).marca(c).late(v).llena(b2, 1, 450);
        return e;
    }

    // ── 1.0.42 (4-dic-2026) ───────────────────────────────────────────────────

    /** The stripe on the left goes; a fine gray border all around stays, and the chosen row no longer moves. */
    private static GuiaEscena sinRayas() {
        GuiaEscena e = new GuiaEscena("los encabezados y la fila elegida ya no llevan raya a la izquierda: un borde gris fino alrededor");
        e.caja(16, 10, 380, 42, "white", null, 10);
        Pieza borde = e.oculto(e.caja(16, 10, 380, 42, "transparent", "#E3DCDF", 10));
        Pieza raya = e.caja(16, 10, 4, 42, GUINDA, null, 2);
        e.texto(32, 18, 260, "Bienes Patrimoniales", 13, true, TINTA);
        e.caja(16, 62, 380, 28, "#F6DADD", null, 6);
        Pieza rayaFila = e.caja(16, 62, 3, 28, GUINDA, null, 1);
        Pieza fila = e.texto(34, 66, 300, "TES/12 · SILLA SECRETARIAL", 11, true, GUINDA_D);
        Pieza nota = e.oculto(e.texto(16, 102, 380, "Solo el menú conserva su raya: marca dónde estás", 11, false, GRIS));
        e.espera(500).junto(() -> e.desaparece(raya), () -> e.aparece(borde)).espera(400)
            .desaparece(rayaFila).lleva(fila, 28, 66, 320).espera(300).sube(nota);
        return e;
    }

    /** Each column of the board takes its color: the icon in a circle and the count in a pill. */
    private static GuiaEscena tableroDePrestamos() {
        GuiaEscena e = new GuiaEscena("en el tablero de Préstamos cada columna trae su ícono en un circulito de su color y su número en una pastilla");
        String[][] c = {{"Prestados", "mdi2s-swap-horizontal", "#235B4E", "#D3E6E0", "2", "PRE-2026-0007"},
                        {"Vencidos", "mdi2a-alert-circle-outline", "#B45309", "#FEF3C7", "1", "PRE-2026-0004"},
                        {"Devueltos", "mdi2c-check-all", GUINDA_D, "#F9DEE0", "2", "PRE-2026-0002"}};
        Runnable[] color = new Runnable[c.length];
        Pieza vencidos = null;
        for (int i = 0; i < c.length; i++) {
            double x = 12 + i * 132;
            e.caja(x, 10, 124, 114, "#F1F5F9", null, 10);
            Pieza gris = e.icono(x + 10, 20, c[i][1], 14, "#64748B");
            Pieza circulo = e.oculto(e.caja(x + 8, 17, 24, 24, c[i][3], null, 12));
            Pieza icono = e.oculto(e.icono(x + 10, 19, c[i][1], 16, c[i][2]));
            e.texto(x + 36, 20, 62, c[i][0], 11, true, TINTA);
            Pieza numGris = e.texto(x + 104, 20, 14, c[i][4], 11, true, "#64748B");
            Pieza num = e.oculto(e.chip(x + 98, 20, 20, c[i][4], c[i][3], c[i][2]));
            e.caja(x + 8, 50, 108, 30, "white", LINEA, 6);
            e.texto(x + 14, 56, 96, c[i][5], 10, true, GUINDA);
            if (i == 1) vencidos = circulo;
            color[i] = () -> e.junto(() -> e.desaparece(gris), () -> e.desaparece(numGris),
                () -> e.aparece(circulo), () -> e.aparece(icono), () -> e.aparece(num));
        }
        e.espera(500).cascada(320, color).espera(300).late(vencidos);
        return e;
    }

    /** The sheet of Inventario por Área takes the column «Serie», with «—» when there is none. */
    private static GuiaEscena serieEnElInventario() {
        GuiaEscena e = new GuiaEscena("el Inventario por Área trae la serie de cada bien después de su número; «—» si no la tiene");
        e.hoja(16, 6, 380, 122, "INVENTARIO POR ÁREA · DIRECCIÓN JURÍDICA", false);
        e.texto(26, 34, 140, "Bien", 10, true, GRIS);
        e.texto(176, 34, 70, "Código", 10, true, GRIS);
        Pieza titulo = e.oculto(e.texto(250, 34, 120, "Serie", 10, true, GUINDA));
        String[][] r = {{"LAPTOP HP PROBOOK", "DJ/30", "5CG2041XQZ"}, {"ARCHIVERO 4 GAVETAS", "DJ/10", "—"}, {"IMPRESORA LÁSER", "DJ/12", "VNB3K41207"}};
        Runnable[] series = new Runnable[r.length];
        for (int i = 0; i < r.length; i++) {
            double y = 56 + i * 22;
            e.texto(26, y, 146, r[i][0], 10.5, false, TINTA);
            e.texto(176, y, 70, r[i][1], 10.5, true, GUINDA);
            Pieza serie = e.oculto(e.texto(250, y, 120, r[i][2], 10.5, false, TINTA));
            series[i] = () -> e.sube(serie);
        }
        e.espera(400).aparece(titulo).cascada(260, series).espera(250).late(titulo);
        return e;
    }

    /** The installer says «Actualizar SIBIM», keeps what was captured and offers to open it. */
    private static GuiaEscena instalador() {
        GuiaEscena e = new GuiaEscena("el instalador dice «Actualizar SIBIM», que lo capturado no se pierde, y al terminar ofrece abrirlo");
        e.caja(16, 6, 380, 122, "white", LINEA, 8);
        e.caja(16, 6, 380, 30, GUINDA_D, null, 8);
        Pieza titulo = e.texto(28, 12, 300, "Actualizar SIBIM", 12, true, "#FFFFFF");
        Pieza texto = e.texto(28, 46, 356, "Reemplaza a la versión anterior; lo capturado no se pierde", 11, false, TINTA);
        Pieza boton = e.boton(296, 94, 88, "Actualizar", null, true);
        // The box of «Abrir SIBIM ahora» comes with the end, so not casilla(), whose frame is there from the start.
        Pieza marco = e.oculto(e.caja(28, 98, 16, 16, "white", "#94A3B8", 4));
        Pieza lleno = e.oculto(e.caja(28, 98, 16, 16, GUINDA, null, 4));
        Pieza palomita = e.oculto(e.icono(28, 98, "mdi2c-check", 12, "#FFFFFF"));
        Pieza abrir = e.oculto(e.texto(50, 96, 180, "Abrir SIBIM ahora", 11, true, TINTA));
        e.espera(500).clic(boton).junto(() -> e.cambia(titulo, "SIBIM quedó actualizado"),
                () -> e.cambia(texto, "Ya tienes la versión 1.0.42; ábrelo como siempre"),
                () -> e.desaparece(boton), () -> e.aparece(marco), () -> e.aparece(abrir))
            .espera(350).junto(() -> e.aparece(lleno), () -> e.aparece(palomita)).late(lleno);
        return e;
    }

    // ── 1.0.43 (7-dic-2026) ───────────────────────────────────────────────────

    /** The window after a PDF: its sheet small (‹ › the others), Guardar como… says where it went, Imprimir prints. */
    private static GuiaEscena ventanaDelPdf() {
        GuiaEscena e = new GuiaEscena("al hacer un PDF se ve su hoja; «Guardar como…» dice dónde quedó e «Imprimir» lo manda a la impresora");
        e.caja(16, 4, 380, 126, "white", LINEA, 8);
        e.caja(26, 12, 22, 22, GUINDA, null, 6);
        e.icono(29, 15, "mdi2c-check", 16, "#FFFFFF");
        e.texto(56, 14, 200, "Listo: Resguardo", 12, true, TINTA);
        Pieza hoja = e.hoja(26, 40, 74, 76, "RESGUARDO");
        Pieza pie = e.texto(30, 118, 70, "Hoja 1 de 2", 8.5, false, GRIS);
        e.texto(112, 44, 200, "Resguardo · 7 dic 2026", 11, true, TINTA);
        e.texto(112, 60, 200, "PDF · 2 hojas · 58 KB", 10, false, GRIS);
        Pieza guardar = e.boton(112, 98, 120, "Guardar como…", "mdi2c-content-save-outline", true);
        Pieza imprimir = e.boton(238, 98, 88, "Imprimir", "mdi2p-printer", false);
        e.boton(332, 98, 58, "Abrir", null, false);
        Pieza guardado = e.oculto(e.chip(112, 76, 278, "Guardado en «Documentos» como «Resguardo 07-12-2026.pdf»", "#FBEFF3", GUINDA_D));
        Pieza impreso = e.oculto(e.chip(112, 76, 278, "Se mandó a imprimir a EPSON L3210: 2 copias", "#FBEFF3", GUINDA_D));
        e.espera(400).late(hoja).cambia(pie, "Hoja 2 de 2").espera(250).cambia(pie, "Hoja 1 de 2")
            .clic(guardar).sube(guardado).espera(700)
            .clic(imprimir).junto(() -> e.desaparece(guardado), () -> e.aparece(impreso)).late(impreso);
        return e;
    }

    // ── 1.0.45 (7-dic-2026) ───────────────────────────────────────────────────

    /** Reportes › Gráficas del período: the áreas grow in their list, the donut follows the mouse, a clic opens Bienes. */
    private static GuiaEscena graficasDeUnVistazo() {
        GuiaEscena e = new GuiaEscena("las áreas en una lista con su barra y el valor en una dona: al pasar el mouse dice cuánto es de cada tipo");
        e.texto(12, 0, 180, "Bienes por área", 11, true, TINTA);
        String[] areas = {"Seguridad Pública", "Obras Públicas", "Presidencia"};
        String[] cuantos = {"317", "177", "73"};
        double[] largo = {1, 0.56, 0.23};
        Pieza[] renglon = new Pieza[3], barra = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double y = 22 + i * 27;
            renglon[i] = e.caja(8, y - 2, 192, 26, "white", null, 6);
            e.texto(12, y, 150, areas[i], 10, false, TINTA);
            e.texto(166, y, 30, cuantos[i], 10, true, TINTA).letra.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
            barra[i] = e.barra(12, y + 17, 184, 0, GUINDA, "#F3EBEE", 5);
        }
        e.texto(222, 0, 180, "Valor por categoría", 11, true, TINTA);
        double[] partes = {64, 12, 8, 16};
        Pieza dona1 = e.dona(222, 26, 74, partes, 0);
        Pieza dona2 = e.oculto(e.dona(222, 26, 74, partes, 1));
        Pieza pct = e.centrado(259, 54, 50, "64 %", 12, true, GUINDA_D);
        String[] cats = {"Vehículos", "Maquinaria", "Cámaras", "Otras 6"};
        String[] valores = {"64 %", "12 %", "8 %", "16 %"};
        Pieza luz1 = e.caja(306, 24, 98, 20, ROSA, null, 6);
        Pieza luz2 = e.oculto(e.caja(306, 46, 98, 20, ROSA, null, 6));
        Pieza[] cat = new Pieza[4];
        for (int i = 0; i < 4; i++) {
            double y = 26 + i * 22;
            cat[i] = e.texto(312, y, 58, cats[i], 9.5, false, TINTA);
            e.texto(372, y, 30, valores[i], 9.5, true, TINTA);
        }
        Pieza abre = e.oculto(e.chip(12, 108, 190, "Bienes de Seguridad Pública", VERDE_F, VERDE));
        e.espera(250).cascada(140,
                () -> e.llena(barra[0], 1, 520), () -> e.llena(barra[1], largo[1], 520), () -> e.llena(barra[2], largo[2], 520))
            .espera(350).mueve(cat[1])
            .junto(() -> e.desaparece(luz1), () -> e.aparece(luz2), () -> e.desaparece(dona1), () -> e.aparece(dona2), () -> e.cambia(pct, "12 %"))
            .espera(700).clic(renglon[0]).sube(abre);
        return e;
    }

    // ── 1.0.50 (9-dic-2026) ───────────────────────────────────────────────────

    /** The bien is chosen in the list and «Editar» opens it: «Factura (PDF)» is under «Imagen». */
    private static GuiaEscena abrirElBien() {
        GuiaEscena e = new GuiaEscena("se elige el bien en la lista y «Editar» abre su formulario; en «Datos básicos», abajo de «Imagen», está «Factura (PDF)»");
        Fila f = e.fila(12, 6, 262, "TES/20", "ESCRITORIO EJECUTIVO", null);
        Pieza editar = e.boton(286, 6, 88, "Editar", "mdi2p-pencil", false);
        Pieza forma = e.oculto(e.caja(12, 40, 388, 90, "white", LINEA, 8));
        Pieza paso = e.oculto(e.chip(22, 46, 104, "Datos básicos", ROSA, GUINDA_D));
        Pieza imagen = e.oculto(e.texto(24, 74, 96, "Imagen", 10.5, true, GRIS));
        Pieza foto = e.oculto(e.foto(124, 70, 40, 24, "mdi2d-desk", "#C9A27E"));
        Pieza etiqueta = e.oculto(e.texto(24, 104, 96, "Factura (PDF)", 10.5, true, TINTA));
        Pieza caja = e.oculto(e.caja(124, 99, 40, 26, FONDO, LINEA, 5));
        Pieza icono = e.oculto(e.icono(134, 101, "mdi2f-file-pdf-box", 18, GRIS));
        Pieza sin = e.oculto(e.texto(174, 104, 120, "Sin factura", 10.5, false, GRIS));
        Pieza marco = e.marco(caja);
        e.espera(300).clic(f).ilumina(f).espera(200).clic(editar)
            .junto(() -> e.aparece(forma), () -> e.aparece(paso))
            .junto(() -> e.aparece(imagen), () -> e.aparece(foto))
            .junto(() -> e.aparece(etiqueta), () -> e.aparece(caja), () -> e.aparece(icono), () -> e.aparece(sin))
            .aparece(marco).late(caja);
        return e;
    }

    /** «Elegir…» opens the folder of the facturas; the PDF chosen shows its first sheet and its name. */
    private static GuiaEscena elegirFacturaPdf() {
        GuiaEscena e = new GuiaEscena("«Elegir…» abre la carpeta de las facturas; el PDF elegido enseña su primera hoja y su nombre, y «Ver» lo abre");
        e.texto(14, 4, 110, "Factura (PDF)", 11, true, TINTA);
        e.caja(14, 28, 74, 100, FONDO, LINEA, 6);
        Pieza icono = e.icono(39, 58, "mdi2f-file-pdf-box", 20, GRIS);
        Pieza sin = e.centrado(51, 86, 70, "Sin factura", 9.5, false, GRIS);
        Pieza hoja = e.oculto(e.hoja(18, 32, 66, 92, "FACTURA"));
        Pieza elegir = e.boton(104, 28, 88, "Elegir…", "mdi2f-file-pdf-box", false);
        Pieza ver = e.boton(198, 28, 62, "Ver", "mdi2e-eye-outline", false);
        Pieza quitar = e.boton(266, 28, 80, "Quitar", "mdi2c-close-circle-outline", false);
        e.opacidadInicial(ver, 0.4);
        e.opacidadInicial(quitar, 0.4);
        Pieza carpeta = e.oculto(e.caja(104, 62, 294, 66, "white", LINEA, 8));
        Pieza titulo = e.oculto(e.texto(114, 66, 200, "Facturas", 10, true, GRIS));
        Fila archivo = e.oculto(e.fila(112, 90, 278, "PDF", "Factura A 667.pdf", null));
        Pieza nombre = e.oculto(e.texto(104, 66, 294, "Factura en PDF · Factura A 667.pdf", 10.5, false, GRIS));
        e.espera(300).clic(elegir).junto(() -> e.aparece(carpeta), () -> e.aparece(titulo), () -> e.aparece(archivo))
            .espera(250).clic(archivo).ilumina(archivo)
            .junto(() -> e.desaparece(carpeta), () -> e.desaparece(titulo), () -> e.desaparece(archivo),
                () -> e.desaparece(icono), () -> e.desaparece(sin))
            .sube(hoja)
            .junto(() -> e.aparece(nombre), () -> e.opacidad(ver, 1, 220), () -> e.opacidad(quitar, 1, 220))
            .late(hoja);
        return e;
    }

    /** On saving, the other bienes of the same factura get the PDF too. */
    private static GuiaEscena facturaASuCompra() {
        GuiaEscena e = new GuiaEscena("al guardar, SIBIM ofrece poner el mismo PDF a los demás bienes de esa factura que no tienen archivo");
        Pieza guardar = e.boton(14, 8, 150, "Guardar cambios", "mdi2c-content-save-outline", true);
        String[][] r = {{"TES/20", "ESCRITORIO"}, {"TES/21", "ESCRITORIO"}, {"TES/22", "SILLA"}};
        Pieza[] pdf = new Pieza[r.length];
        for (int i = 0; i < r.length; i++) {
            e.fila(196, 8 + i * 32, 202, r[i][0], r[i][1], null);
            pdf[i] = e.oculto(e.icono(368, 11 + i * 32, "mdi2f-file-pdf-box", 16, GUINDA));
        }
        Pieza titulo = e.oculto(e.texto(14, 42, 176, "Lo mismo para la factura", 10.5, true, TINTA));
        Pieza marco = e.oculto(e.caja(14, 70, 16, 16, "white", "#94A3B8", 4));
        Pieza lleno = e.oculto(e.caja(14, 70, 16, 16, GUINDA, null, 4));
        Pieza palomita = e.oculto(e.icono(14, 70, "mdi2c-check", 12, "#FFFFFF"));
        Pieza dato = e.oculto(e.texto(36, 68, 150, "Factura (PDF)", 10.5, false, TINTA));
        Pieza poner = e.oculto(e.boton(14, 100, 176, "Ponérselo a 2 bienes", "mdi2c-check", true));
        e.espera(300).clic(guardar).aparece(pdf[0])
            .junto(() -> e.aparece(titulo), () -> e.aparece(marco), () -> e.aparece(dato))
            .junto(() -> e.aparece(lleno), () -> e.aparece(palomita))
            .aparece(poner).clic(poner)
            .cascada(220, () -> e.aparece(pdf[1]), () -> e.aparece(pdf[2]))
            .late(pdf[2]);
        return e;
    }

    /** In the detalle of the bien, its sheet; «Ver la factura (PDF)» opens it in the PC's reader. */
    private static GuiaEscena verFactura() {
        GuiaEscena e = new GuiaEscena("en el detalle del bien se ve la hoja de su factura; «Ver la factura (PDF)» la abre con el lector de la computadora");
        e.caja(14, 6, 200, 122, "white", LINEA, 8);
        e.texto(24, 12, 184, "TES/20 · ESCRITORIO", 11, true, TINTA);
        e.texto(24, 34, 80, "Factura", 10, true, GRIS);
        Pieza chica = e.hoja(24, 52, 66, 48, "FACTURA", true);
        Pieza ver = e.texto(24, 104, 184, "Ver la factura (PDF)", 11, true, GUINDA);
        Pieza lector = e.oculto(e.caja(226, 6, 172, 122, FONDO, LINEA, 8));
        Pieza titulo = e.oculto(e.texto(236, 10, 150, "Lector de PDF", 9.5, true, GRIS));
        Pieza grande = e.oculto(e.hoja(240, 30, 144, 92, "FACTURA A 667"));
        e.espera(300).late(chica).clic(ver)
            .junto(() -> e.aparece(lector), () -> e.aparece(titulo))
            .sube(grande).late(grande);
        return e;
    }

    /** The ficha técnica says the clave SIACOR under the clave armonizada, and Bienes finds a bien by it. */
    private static GuiaEscena claveSiacor() {
        GuiaEscena e = new GuiaEscena("la ficha técnica dice la clave SIACOR abajo de la clave armonizada, y el buscador de Bienes encuentra el bien por ella");
        e.hoja(14, 6, 236, 122, "FICHA TÉCNICA · TES/20", false);
        e.texto(24, 36, 112, "Clave armonizada", 9.5, true, GRIS);
        e.texto(140, 36, 104, "1.2.4.1.1.511", 10, false, TINTA);
        Pieza etiqueta = e.oculto(e.texto(24, 60, 112, "Clave SIACOR", 9.5, true, GUINDA));
        Pieza clave = e.oculto(e.texto(140, 60, 104, "5110010049I", 10, true, TINTA));
        Campo buscar = e.campo(264, 14, 134, "Buscar en Bienes", "Nombre, serie…");
        Pieza hallado = e.oculto(e.chip(264, 70, 134, "TES/20 ESCRITORIO", VERDE_F, VERDE));
        e.espera(300).junto(() -> e.aparece(etiqueta), () -> e.aparece(clave)).late(clave)
            .espera(200).escribe(buscar, "5110010049I").sube(hallado);
        return e;
    }

    // ── 1.0.68 (16-dic-2026, tarde) ───────────────────────────────────────────

    /** The bien goes to another área with a new número: its label no longer says it, so it is «Sin etiqueta». */
    // ── 1.0.70 (17-dic-2026) ──────────────────────────────────────────────────

    /** What the área wrote, next to what the bien has: «Poner los datos» and it is on the bien. */
    private static GuiaEscena datosDeLasAreas() {
        GuiaEscena e = new GuiaEscena("el área escribió la serie y la marca que faltaban: las ves junto a lo que tiene y las pones de un clic");
        e.caja(12, 4, 388, 92, "white", LINEA, 8);
        e.icono(22, 12, "mdi2l-laptop", 16, GUINDA);
        e.texto(44, 12, 340, "CAT/22 · LAPTOP", 11, true, TINTA);
        Pieza serie = e.texto(22, 36, 370, "Serie: — → 8CC1234", 10.5, false, TINTA);
        Pieza marca = e.texto(22, 54, 370, "Marca: — → HP", 10.5, false, TINTA);
        e.texto(22, 74, 200, "Catastro · escrito por Ana", 9.5, false, GRIS);
        Pieza poner = e.boton(274, 66, 118, "Poner los datos", null, true);
        Pieza hecho = e.oculto(e.chip(12, 106, 220, "Datos puestos en CAT/22", VERDE_F, VERDE));
        e.espera(300).late(poner).clic(poner)
            .junto(() -> e.cambia(serie, "Serie: 8CC1234", VERDE), () -> e.cambia(marca, "Marca: HP", VERDE))
            .aparece(hecho);
        return e;
    }

    /** The titular hands over all his bienes: the box already marked makes the one who receives them titular. */
    private static GuiaEscena titularQueEntrega() {
        GuiaEscena e = new GuiaEscena("el titular pasa sus bienes a otra persona: la casilla ya marcada la hace titular, y los formatos salen con su nombre");
        e.texto(12, 4, 388, "Pasar todo a otra persona · REGLAMENTOS", 11, true, TINTA);
        e.persona(12, 26, ANA, "Titular");
        Pieza flecha = e.oculto(e.icono(136, 46, "mdi2a-arrow-right", 20, GUINDA));
        e.persona(166, 26, LUIS, "Recibe");
        Pieza casilla = e.casilla(12, 98);
        e.texto(34, 97, 366, "Desde hoy LUIS PRUEBA es titular de REGLAMENTOS", 10.5, false, TINTA);
        Pieza hecho = e.oculto(e.chip(290, 40, 110, "Titular nuevo", VERDE_F, VERDE));
        e.espera(300).aparece(flecha).marca(casilla).late(casilla).espera(200).aparece(hecho);
        return e;
    }

    /** The administrator's account used on two PCs: it asks who it is, and the Auditoría says it. */
    private static GuiaEscena quienUsaLaCuenta() {
        GuiaEscena e = new GuiaEscena("la cuenta de Patrimonio se usa en dos computadoras: al entrar pregunta tu nombre y la Auditoría dice quién fue");
        e.texto(14, 4, 388, "La cuenta «Administrador» se usa en 2 computadoras", 11, true, TINTA);
        Campo nombre = e.campo(14, 24, 230, "Tu nombre", "Nombre y apellido");
        Pieza aceptar = e.oculto(e.boton(260, 38, 100, "Aceptar", null, true));
        Pieza antes = e.oculto(e.chip(14, 78, 386, "Antes: «Administrador del Sistema» cambió la serie", AMBAR_F, AMBAR));
        Pieza ahora = e.oculto(e.chip(14, 106, 386, "Ahora: «EVA MUESTRA · Administrador» cambió la serie", VERDE_F, VERDE));
        e.espera(250).pone(nombre, EVA).aparece(aceptar).clic(aceptar).aparece(antes).espera(300).aparece(ahora);
        return e;
    }

    /** The área writes the serie it reads on the equipo, and it goes to Patrimonio. */
    private static GuiaEscena escribeLaMarcaYLaSerie() {
        GuiaEscena e = new GuiaEscena("escribes la serie como viene en el equipo; le llega a Patrimonio para ponerla");
        e.texto(12, 4, 388, "Actualizar datos · CAT/22 LAPTOP", 11, true, TINTA);
        e.campo(12, 24, 186, "Marca", "Marca");
        Campo serie = e.campo(212, 24, 188, "Serie", "La de la placa del equipo");
        Pieza guardar = e.oculto(e.boton(300, 72, 100, "Guardar", null, true));
        Pieza llega = e.oculto(e.chip(12, 106, 330, "Patrimonio recibió lo que escribiste en serie", VERDE_F, VERDE));
        e.espera(300).escribe(serie, "8CC1234").aparece(guardar).late(guardar).clic(guardar).aparece(llega);
        return e;
    }

    // ── 1.0.69 (16-dic-2026, tarde) ───────────────────────────────────────────

    /** 40 sillas in one bien: the first and the last clave, and the 40 are there; none goes to another bien. */
    private static GuiaEscena clavesDeVariasPiezas() {
        GuiaEscena e = new GuiaEscena("un bien de 40 sillas: escribes la primera y la última clave y quedan las 40; ninguna se puede poner en otro bien");
        e.icono(12, 4, "mdi2p-pound", 16, GUINDA);
        e.texto(34, 4, 366, "RMP/52 · 40 SILLAS PLEGABLES", 11, true, TINTA);
        Campo clave = e.campo(12, 28, 388, "", "Ej. 5110010049I");
        Pieza cuantas = e.oculto(e.chip(12, 70, 282, "40 claves: 5110130109I a 5110130148I", ROSA, GUINDA_D));
        Pieza guardar = e.oculto(e.boton(302, 68, 98, "Guardar", null, true));
        Pieza otro = e.oculto(e.chip(12, 104, 388, "En otro bien, 5110130120I: «ya la tiene RMP/52»", AMBAR_F, AMBAR));
        e.espera(300).escribe(clave, "5110130109I a 5110130148I").aparece(cuantas).aparece(guardar).late(guardar)
            .clic(guardar).espera(300).aparece(otro);
        return e;
    }

    /** The costo of one IdeaCentre corrected: its twins of the factura take it, however their name is written. */
    private static GuiaEscena costoATodaLaFactura() {
        GuiaEscena e = new GuiaEscena("corriges el costo de una computadora: sus iguales de la factura lo reciben, aunque su nombre esté escrito distinto o difieran en un centavo");
        e.texto(12, 0, 388, "Lo mismo para la factura N00046 · Costo", 11, true, TINTA);
        Fila a = e.fila(12, 20, 388, "SERM/12", "IDEA CENTRE A 9-9410 6G", "$11,948.10");
        Fila b = e.fila(12, 48, 388, "CONT/04", "IDEA CENTRE A9-94106G", "$11,948.10");
        Fila c = e.fila(12, 76, 388, "RCE/04", "IDEA CENTRE AIO21.5\"AMD", "$11,948.09");
        Pieza pasar = e.oculto(e.boton(290, 106, 110, "Pasar", null, true));
        e.espera(300).aparece(pasar).late(pasar).clic(pasar)
            .cascada(200, () -> e.cambia(a.persona, "$17,142.86", VERDE), () -> e.cambia(b.persona, "$17,142.86", VERDE),
                () -> e.cambia(c.persona, "$17,142.86", VERDE));
        return e;
    }

    private static GuiaEscena etiquetasSiempreAlDia() {
        GuiaEscena e = new GuiaEscena("el bien pasó a otra área con número nuevo: su etiqueta ya no sirve y vuelve a «Sin etiqueta»");
        e.caja(14, 6, 150, 84, "white", "#C0504D", 6);
        e.texto(24, 14, 130, "ESCRITORIO · LENOVO", 9.5, false, GRIS);
        Pieza viejo = e.texto(24, 40, 130, "SGM/01", 22, true, "#C8283C");
        Pieza nuevo = e.oculto(e.texto(24, 40, 130, "TESRH/01", 22, true, "#C8283C"));
        Pieza tiene = e.chip(14, 100, 150, "Ya tiene etiqueta", VERDE_F, VERDE);
        Pieza falta = e.oculto(e.chip(14, 100, 150, "Sin etiqueta", AMBAR_F, AMBAR));
        e.icono(180, 34, "mdi2s-swap-horizontal", 20, GUINDA);
        Pieza paso = e.oculto(e.texto(208, 30, 192, "Transferido a Recursos Humanos", 11, true, TINTA));
        Pieza aviso = e.oculto(e.texto(208, 52, 192, "Su número cambió: imprime la nueva", 10, false, GRIS));
        Pieza imprimir = e.oculto(e.boton(208, 96, 150, "Imprimir etiquetas", "mdi2p-printer", true));
        e.espera(300).aparece(paso)
            .junto(() -> e.desaparece(viejo), () -> e.aparece(nuevo))
            .junto(() -> e.desaparece(tiene), () -> e.aparece(falta)).late(falta)
            .aparece(aviso).aparece(imprimir);
        return e;
    }

    // ── 1.0.67 (16-dic-2026, tarde) ───────────────────────────────────────────

    /** The área said it was already given de baja: «Darlo de baja» opens the baja with its words as the motivo. */
    private static GuiaEscena avisosConLaBaja() {
        GuiaEscena e = new GuiaEscena("el área dijo que ya se dio de baja: «Darlo de baja» abre la baja con lo que escribió como motivo");
        e.caja(12, 4, 388, 58, "white", LINEA, 8);
        e.texto(22, 10, 230, "PARQ/07 · ARCHIVERO METÁLICO", 10.5, true, TINTA);
        e.texto(22, 32, 230, "«No está en la oficina, se dio de baja»", 10, false, AMBAR);
        e.boton(262, 8, 64, "Pasar", null, false);
        e.boton(332, 8, 62, "Es suyo", null, false);
        Pieza baja = e.oculto(e.boton(262, 34, 132, "Darlo de baja", null, true));
        Pieza motivo = e.oculto(e.caja(12, 70, 388, 28, ROSA, null, 7));
        Pieza texto = e.oculto(e.texto(22, 76, 372, "Motivo: Aviso de Parque: No está en la oficina, se dio de baja", 10, false, GUINDA_D));
        Pieza hecho = e.oculto(e.chip(12, 106, 200, "PARQ/07 dado de baja", VERDE_F, VERDE));
        Pieza deshacer = e.oculto(e.chip(220, 106, 96, "Deshacer", "white", GUINDA));
        e.espera(300).aparece(baja).late(baja).clic(baja)
            .junto(() -> e.aparece(motivo), () -> e.aparece(texto)).espera(400)
            .aparece(hecho).aparece(deshacer);
        return e;
    }

    /** Three ready answers over the text: one click writes it, and it can still be added to. */
    private static GuiaEscena noEsDeMiAreaDeUnClic() {
        GuiaEscena e = new GuiaEscena("tres respuestas listas: un clic la escribe y todavía puedes agregar el año o el área");
        e.texto(12, 4, 388, "¿Por qué? (Patrimonio lo revisa)", 11, true, TINTA);
        Pieza baja = e.boton(12, 26, 116, "Se dio de baja", null, false);
        e.boton(134, 26, 136, "Lo tiene otra área", null, false);
        e.boton(276, 26, 124, "No lo encuentro", null, false);
        Campo porque = e.campo(12, 58, 388, "", "Ej. lo tiene Obras Públicas; no está en la oficina");
        Pieza avisar = e.oculto(e.boton(240, 104, 160, "Avisar a Patrimonio", null, true));
        e.espera(300).clic(baja).escribe(porque, "Se dio de baja en 2023").aparece(avisar).late(avisar);
        return e;
    }

    // ── 1.0.66 (16-dic-2026) ──────────────────────────────────────────────────

    /** Next to a clave of SIACOR's Excel, the bien without clave most like it and why; «Poner» saves it there. */
    private static GuiaEscena clavesDesdeElExcel() {
        GuiaEscena e = new GuiaEscena("junto a cada clave del Excel, el bien sin clave que más se le parece y por qué; «Poner» la guarda en ese bien");
        e.caja(12, 4, 180, 58, "white", LINEA, 8);
        e.icono(20, 10, "mdi2k-key-outline", 14, GUINDA);
        e.texto(40, 10, 146, "5150010045I", 11, true, TINTA);
        e.texto(20, 28, 166, "LAP TOP HP", 10, false, TINTA);
        e.texto(20, 44, 166, "En SIACOR: serie AB12CD3", 9.5, false, GRIS);
        Pieza bien = e.oculto(e.caja(204, 4, 132, 26, "white", LINEA, 6));
        Pieza nombre = e.oculto(e.texto(212, 9, 120, "PRES/08 · LAPTOP", 10.5, true, TINTA));
        Pieza poner = e.oculto(e.boton(342, 2, 58, "Poner", null, true));
        Pieza porque = e.oculto(e.texto(204, 38, 196, "Clara: misma serie, mismo costo", 10, true, VERDE));
        Pieza puesta = e.oculto(e.chip(204, 36, 196, "Puesta en PRES/08", VERDE_F, VERDE));
        e.caja(12, 74, 180, 52, "white", LINEA, 8);
        e.icono(20, 80, "mdi2k-key-outline", 14, GUINDA);
        e.texto(40, 80, 146, "5650140001I", 11, true, TINTA);
        e.texto(20, 100, 166, "RADIO PORTÁTIL · serie RA01", 9.5, false, GRIS);
        Pieza otra = e.oculto(e.chip(204, 88, 196, "Otra serie: tú eliges", AMBAR_F, AMBAR));
        e.espera(250).junto(() -> e.aparece(bien), () -> e.aparece(nombre)).aparece(porque).aparece(poner)
            .clic(poner).desaparece(porque).aparece(puesta).late(puesta).aparece(otra);
        return e;
    }

    /** A bien that can't be transferred goes back to its resguardo; the other one goes. */
    private static GuiaEscena siUnaTransferenciaFalla() {
        GuiaEscena e = new GuiaEscena("al transferir, el bien que no se puede pasar regresa a su resguardo de antes; los demás sí pasan");
        e.texto(12, 6, 186, "Parque · RSG-2026-000050", 11, true, TINTA);
        e.caja(208, 4, 192, 92, ROSA, null, 10);
        e.icono(218, 10, "mdi2o-office-building-outline", 16, GUINDA);
        e.texto(240, 10, 150, "Comunicación", 11, true, GUINDA_D);
        Fila a = e.fila(12, 30, 180, "PARQ/01", "ESCRITORIO", null);
        Fila b = e.fila(12, 62, 180, "PARQ/02", "SILLA", null);
        Pieza paso = e.oculto(e.chip(12, 104, 186, "PARQ/01 pasó", VERDE_F, VERDE));
        Pieza sigue = e.oculto(e.chip(206, 104, 194, "PARQ/02 sigue en su resguardo", AMBAR_F, AMBAR));
        e.espera(300).junto(() -> e.lleva(a, 214, 34, 700), () -> e.lleva(b, 214, 64, 700))
            .espera(150).lleva(b, 12, 62, 600)
            .aparece(paso).aparece(sigue).late(sigue);
        return e;
    }

    // ── 1.0.64 (15-dic-2026, tarde) ───────────────────────────────────────────

    /** The sheet that was left with free places: the new labels go there, twelve per sheet. */
    private static GuiaEscena masEtiquetasPorHoja() {
        GuiaEscena e = new GuiaEscena("a la hoja le sobraron cinco lugares: «Seguir en esa hoja» pone ahí las etiquetas; doce por hoja");
        e.caja(14, 4, 100, 126, "white", LINEA, 4);
        double w = 26, h = 26, x0 = 22, y0 = 12;
        List<Runnable> nuevas = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            double x = x0 + (i % 3) * (w + 4), y = y0 + (i / 3) * (h + 4);
            if (i < 7) { e.caja(x, y, w, h, "#E2E8F0", null, 3); continue; }
            Pieza c = e.oculto(e.caja(x, y, w, h, GUINDA, null, 3));
            Pieza n = e.oculto(e.centrado(x + w / 2, y + 4, w, String.valueOf(i - 6), 10, true, "#FFFFFF"));
            nuevas.add(() -> e.junto(() -> e.aparece(c), () -> e.aparece(n)));
        }
        e.texto(132, 6, 268, "¿Dónde empiezo?", 12, true, TINTA);
        e.texto(132, 28, 268, "A la última hoja le quedaron 5 lugares", 10.5, false, GRIS);
        Pieza seguir = e.oculto(e.boton(132, 56, 150, "Seguir en esa hoja", null, true));
        Pieza doce = e.oculto(e.chip(132, 100, 136, "12 oficiales por hoja", ROSA, GUINDA_D));
        Pieza veinte = e.oculto(e.chip(276, 100, 124, "20 QR por hoja", ROSA, GUINDA_D));
        e.espera(300).aparece(seguir).clic(seguir).cascada(140, nuevas.toArray(new Runnable[0]))
            .junto(() -> e.aparece(doce), () -> e.aparece(veinte)).late(doce);
        return e;
    }

    /** An área marks its bienes without a label, prints the sheet and says they are stuck on. */
    private static GuiaEscena imprimeTusEtiquetas() {
        GuiaEscena e = new GuiaEscena("se marcan los bienes sin etiqueta, sale la hoja y «Ya están pegadas» los cuenta en el avance");
        Fila a = e.fila(12, 8, 250, "TES/20", "ESCRITORIO", null);
        Fila b = e.fila(12, 40, 250, "TES/21", "SILLA", null);
        e.fila(12, 72, 250, "TES/22", "ARCHIVERO", null);
        Pieza imprimir = e.boton(12, 104, 150, "Imprimir etiquetas", "mdi2p-printer", false);
        Pieza hoja = e.oculto(e.hoja(278, 6, 122, 70, "ETIQUETAS", false));
        Pieza pegadas = e.oculto(e.boton(278, 84, 122, "Ya están pegadas", null, true));
        Pieza listo = e.oculto(e.chip(172, 107, 228, "Cuentan en el avance de tu área", VERDE_F, VERDE));
        e.espera(300).ilumina(a).ilumina(b).clic(imprimir).sube(hoja)
            .aparece(pegadas).clic(pegadas).junto(() -> e.desaparece(pegadas), () -> e.aparece(listo)).late(listo);
        return e;
    }

    /** Beside each person of the área's Inicio, «Resguardo»: the PDF comes out and «Imprimir» sends it. */
    private static GuiaEscena imprimirResguardo() {
        GuiaEscena e = new GuiaEscena("junto a cada persona, «Resguardo» saca su PDF y «Imprimir» lo manda a la impresora");
        e.texto(14, 2, 250, "Quién tiene los bienes", 11, true, TINTA);
        String[][] gente = {{ANA, "12 bienes"}, {LUIS, "3 bienes"}};
        Pieza primero = null;
        for (int i = 0; i < gente.length; i++) {
            double y = 26 + i * 36;
            e.caja(12, y, 252, 32, "white", LINEA, 8);
            e.texto(22, y + 7, 92, gente[i][0], 10, true, TINTA);
            e.texto(114, y + 7, 54, gente[i][1], 10, false, GRIS);
            Pieza b = e.boton(170, y + 3, 88, "Resguardo", "mdi2p-printer", false);
            if (primero == null) primero = b;
        }
        Pieza hoja = e.oculto(e.hoja(278, 6, 122, 84, "RESGUARDO"));
        Pieza imprimir = e.oculto(e.boton(278, 98, 122, "Imprimir", "mdi2p-printer", true));
        Pieza nada = e.oculto(e.chip(12, 104, 252, "Solo se imprime: no cambia nada", VERDE_F, VERDE));
        e.espera(300).clic(primero).sube(hoja).aparece(imprimir).clic(imprimir).aparece(nada).late(nada);
        return e;
    }

    // ── 1.0.63 (15-dic-2026) ──────────────────────────────────────────────────

    /** The band on top that stays until the PC updates. */
    private static GuiaEscena versionNuevaALaVista() {
        GuiaEscena e = new GuiaEscena("arriba sale la franja de la versión nueva y se queda; «Actualizar ahora» la instala");
        Pieza franja = e.oculto(e.caja(10, 6, 392, 34, ROSA, "#E7B3C2", 8));
        Pieza icono = e.oculto(e.icono(20, 14, "mdi2d-download-outline", 16, GUINDA));
        Pieza dice = e.oculto(e.texto(44, 14, 220, "Hay una versión nueva de SIBIM", 11, true, GUINDA_D));
        Pieza actualizar = e.oculto(e.boton(278, 10, 116, "Actualizar ahora", null, true));
        e.fila(14, 52, 384, "TES/20", "ESCRITORIO", null);
        e.fila(14, 86, 384, "TES/21", "SILLA", null);
        Pieza listo = e.oculto(e.chip(150, 110, 230, "Se instala en unos minutos", VERDE_F, VERDE));
        e.espera(300).junto(() -> e.aparece(franja), () -> e.aparece(icono), () -> e.aparece(dice), () -> e.aparece(actualizar))
            .late(franja).espera(300).clic(actualizar).aparece(listo);
        return e;
    }

    /** The clave written is another bien's: the window shows both and «Pasársela a este» moves it. */
    private static GuiaEscena unaClaveUnBien() {
        GuiaEscena e = new GuiaEscena("la clave ya la tiene otro bien: se ven los dos y «Pasársela a este» se la quita al otro");
        Campo clave = e.campo(14, 4, 170, "Clave SIACOR de TES/22", "Ej. 5110010050I");
        Pieza aviso = e.oculto(e.caja(196, 6, 206, 62, AMBAR_F, "#F3C969", 8));
        Pieza a1 = e.oculto(e.texto(206, 12, 190, "Ya la tiene CAT/07", 10.5, true, AMBAR));
        Pieza a2 = e.oculto(e.texto(206, 30, 190, "LAPTOP · serie AB12CD3", 10, false, AMBAR));
        Pieza a3 = e.oculto(e.texto(206, 47, 190, "Catastro", 10, false, AMBAR));
        Pieza pasar = e.oculto(e.boton(14, 60, 150, "Pasársela a este", "mdi2k-key-chain-variant", true));
        Pieza hecho = e.oculto(e.chip(14, 104, 260, "TES/22 la tiene · CAT/07 quedó sin ella", VERDE_F, VERDE));
        e.espera(250).escribe(clave, "5110010051I").aparece(aviso)
            .cascada(150, () -> e.aparece(a1), () -> e.aparece(a2), () -> e.aparece(a3))
            .aparece(pasar).clic(pasar).aparece(hecho).late(hecho);
        return e;
    }

    /** Next to the last access, the version of each área; in amber when it is older. */
    private static GuiaEscena versionDeCadaArea() {
        GuiaEscena e = new GuiaEscena("en el Avance, junto al último acceso de cada área, la versión con la que entró; en ámbar si es anterior");
        String[] areas = {"Dirección Jurídica", "Tesorería Municipal"};
        for (int i = 0; i < areas.length; i++) {
            e.caja(12, 6 + i * 50, 388, 44, "white", LINEA, 8);
            e.icono(22, 18 + i * 50, "mdi2o-office-building-outline", 16, GUINDA);
            e.texto(46, 18 + i * 50, 180, areas[i], 11, true, TINTA);
        }
        e.texto(240, 10, 150, "Ayer", 11, true, TINTA);
        e.texto(240, 60, 150, "Hoy", 11, true, TINTA);
        Pieza vieja = e.oculto(e.chip(240, 27, 150, "v1.0.52 · anterior", AMBAR_F, AMBAR));
        Pieza nueva = e.oculto(e.texto(240, 78, 150, "v1.0.63", 10.5, false, GRIS));
        Pieza pide = e.oculto(e.texto(14, 112, 384, "Pídeles que den «Actualizar ahora»", 10.5, true, GUINDA_D));
        e.espera(300).junto(() -> e.aparece(vieja), () -> e.aparece(nueva)).late(vieja).aparece(pide);
        return e;
    }

    /** On changing account in the same PC, the name of whoever was there is already written. */
    private static GuiaEscena tuNombreYaEscrito() {
        GuiaEscena e = new GuiaEscena("al cambiar de cuenta, tu nombre ya sale escrito y solo das «Aceptar»");
        e.texto(14, 4, 300, "¿Quién usa la cuenta?", 11.5, true, TINTA);
        Campo nombre = e.campo(14, 24, 230, "Tu nombre", "Nombre y apellido");
        Pieza sugerido = e.oculto(e.chip(14, 70, 230, "ANA EJEMPLO", ROSA, GUINDA_D));
        Pieza aceptar = e.oculto(e.boton(260, 38, 100, "Aceptar", null, true));
        Pieza listo = e.oculto(e.chip(14, 106, 260, "Queda escrito siempre igual", VERDE_F, VERDE));
        e.espera(250).pone(nombre, ANA).aparece(sugerido).aparece(aceptar).clic(aceptar).aparece(listo);
        return e;
    }

    // ── 1.0.62 (14-dic-2026) ──────────────────────────────────────────────────

    /** The words in any order and without accents, and the bien comes with its photo and its número. */
    private static GuiaEscena buscarComoTeAcuerdes() {
        GuiaEscena e = new GuiaEscena("se escribe «negra silla», sin importar el orden, y sale el bien con su foto");
        Campo buscar = e.campo(14, 6, 200, "Buscar en Bienes", "Nombre, serie, placas…");
        Pieza foto = e.oculto(e.foto(236, 14, 92, 80, SILLA, "#B56576"));
        Pieza hallado = e.oculto(e.chip(226, 102, 172, "TES/20 · SILLA NEGRA", VERDE_F, VERDE));
        Pieza placas = e.oculto(e.texto(14, 72, 200, "También por placas, serie o factura", 10, false, GRIS));
        Pieza anterior = e.oculto(e.texto(14, 92, 200, "y por su número de antes", 10, false, GRIS));
        e.espera(250).escribe(buscar, "negra silla").sube(foto).sube(hallado).late(hallado)
            .cascada(200, () -> e.aparece(placas), () -> e.aparece(anterior));
        return e;
    }

    /** The list at the end of the tabs leaves only those that have their clave. */
    private static GuiaEscena conOSinSiacor() {
        GuiaEscena e = new GuiaEscena("en la lista de SIACOR se elige «Con clave SIACOR» y quedan solo los que ya la tienen");
        e.chip(14, 8, 84, "Todos", GUINDA, "#FFFFFF");
        Pieza lista = e.caja(232, 6, 168, 26, "white", LINEA, 12);
        e.icono(240, 11, "mdi2p-pound", 14, GUINDA);
        Pieza todos = e.texto(260, 11, 130, "SIACOR: todos", 10.5, true, TINTA);
        Pieza con = e.oculto(e.texto(260, 11, 130, "Con clave SIACOR", 10.5, true, GUINDA));
        e.fila(14, 42, 220, "TES/20", "ESCRITORIO", null);
        Fila sin = e.fila(14, 102, 220, "TES/22", "SILLA", null);
        e.fila(14, 72, 220, "TES/21", "ARCHIVERO", null);
        Pieza a = e.oculto(e.chip(246, 43, 154, "SIACOR 5110010049I", VERDE_F, VERDE));
        Pieza b = e.oculto(e.chip(246, 73, 154, "SIACOR 5110010050I", VERDE_F, VERDE));
        e.espera(300).clic(lista).junto(() -> e.opacidad(todos, 0, 200), () -> e.aparece(con))
            .desaparece(sin).junto(() -> e.aparece(a), () -> e.aparece(b)).late(a);
        return e;
    }

    /** «Avisarles» writes the message with what the área still has to do, to copy it into WhatsApp. */
    private static GuiaEscena avisarALasAreas() {
        GuiaEscena e = new GuiaEscena("«Avisarles» escribe el mensaje de cada área con lo que le falta y se copia para mandarlo");
        e.fila(14, 8, 190, "Tesorería", "faltan 34", null);
        e.fila(14, 40, 190, "Catastro", "faltan 12", null);
        Pieza avisar = e.boton(14, 92, 120, "Avisarles (2)", "mdi2m-message-text-outline", true);
        Pieza hoja = e.oculto(e.caja(222, 6, 178, 84, VERDE_F, LINEA, 10));
        Pieza t1 = e.oculto(e.texto(232, 12, 160, "Tesorería:", 10.5, true, TINTA));
        Pieza t2 = e.oculto(e.texto(232, 32, 160, "te faltan 34 bienes", 10.5, false, TINTA));
        Pieza t3 = e.oculto(e.texto(232, 52, 160, "por revisar en SIBIM", 10.5, false, TINTA));
        Pieza copiar = e.oculto(e.boton(222, 98, 120, "Copiar", "mdi2c-content-copy", false));
        e.espera(300).clic(avisar).aparece(hoja)
            .cascada(180, () -> e.aparece(t1), () -> e.aparece(t2), () -> e.aparece(t3))
            .aparece(copiar).clic(copiar).late(hoja);
        return e;
    }

    /** One PDF of the folder goes to every bien of its factura. */
    private static GuiaEscena facturasConSuPdf() {
        GuiaEscena e = new GuiaEscena("el PDF de una factura de la carpeta queda en todos los bienes de esa compra");
        Pieza factura = e.hoja(30, 12, 110, 108, "FACTURA A 667");
        String[][] r = {{"TES/20", "ESCRITORIO"}, {"TES/21", "ESCRITORIO"}, {"TES/22", "SILLA"}};
        Pieza[] pdf = new Pieza[r.length];
        for (int i = 0; i < r.length; i++) {
            e.fila(176, 12 + i * 36, 222, r[i][0], r[i][1], null);
            pdf[i] = e.oculto(e.icono(368, 15 + i * 36, "mdi2f-file-pdf-box", 16, GUINDA));
        }
        e.espera(300).late(factura)
            .cascada(260, () -> e.aparece(pdf[0]), () -> e.aparece(pdf[1]), () -> e.aparece(pdf[2]))
            .late(pdf[2]);
        return e;
    }

    // ── 1.0.51 (10-dic-2026) ──────────────────────────────────────────────────

    /** The light blue of a field one can write in, as the PDF readers paint it. */
    private static final String CAMPO_PDF = "#E8F0FE", CAMPO_PDF_BORDE = "#9DB7E5";

    /** Reportes › Formatos › «Formularios PDF (trámites)» › «Abrir»: the forms on the left and, on choosing
     *  one, what fills each of its fields. */
    private static GuiaEscena abrirFormularios() {
        GuiaEscena e = new GuiaEscena("en Reportes, «Formularios PDF (trámites)» › «Abrir»: a la izquierda los formularios y, al elegir uno, con qué se llena cada campo");
        e.caja(12, 4, 388, 32, "white", LINEA, 8);
        e.icono(20, 10, "mdi2f-form-select", 16, "#4F46E5");
        e.texto(44, 9, 230, "Formularios PDF (trámites)", 11, true, TINTA);
        Pieza abrir = e.boton(318, 7, 74, "Abrir", null, false);
        Pieza ventana = e.oculto(e.caja(12, 42, 388, 88, FONDO, LINEA, 8));
        Fila placas = e.oculto(e.formulario(20, 50, 176, "Trámite de placas", "12 campos · SIBIM llena 7"));
        Fila uso = e.oculto(e.formulario(20, 88, 176, "Permiso de uso", "8 campos · SIBIM llena 5"));
        String[] campos = {"No. de inventario", "Marca del equipo", "Fecha"};
        String[] datos = {"Número", "Marca", "Fecha de hoy"};
        Pieza[] campo = new Pieza[3], dato = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double y = 52 + i * 25;
            campo[i] = e.oculto(e.texto(206, y, 96, campos[i], 9.5, false, TINTA));
            dato[i] = e.oculto(e.chip(304, y, 90, datos[i], ROSA, GUINDA_D));
        }
        e.espera(300).clic(abrir).aparece(ventana)
            .junto(() -> e.aparece(placas), () -> e.aparece(uso))
            .espera(200).clic(placas).ilumina(placas)
            .cascada(170,
                () -> e.junto(() -> e.aparece(campo[0]), () -> e.aparece(dato[0])),
                () -> e.junto(() -> e.aparece(campo[1]), () -> e.aparece(dato[1])),
                () -> e.junto(() -> e.aparece(campo[2]), () -> e.aparece(dato[2])))
            .late(dato[0]);
        return e;
    }

    /** «Agregar PDF…» and the PDF of the trámite: SIBIM reads its fields and the form comes into the list. */
    private static GuiaEscena subirFormulario() {
        GuiaEscena e = new GuiaEscena("«Agregar PDF…» y el PDF del trámite: SIBIM lee sus campos y propone con qué dato se llena cada uno");
        e.texto(14, 2, 160, "Formularios", 11, true, TINTA);
        e.formulario(14, 24, 180, "Permiso de uso", "8 campos · SIBIM llena 5");
        Fila nuevo = e.oculto(e.formulario(14, 62, 180, "Trámite de placas", "12 campos · SIBIM llena 7"));
        Pieza agregar = e.boton(14, 102, 128, "Agregar PDF…", "mdi2p-plus", false);
        Pieza carpeta = e.oculto(e.caja(206, 24, 194, 74, "white", LINEA, 8));
        Pieza titulo = e.oculto(e.texto(216, 28, 170, "Descargas", 10, true, GRIS));
        Fila archivo = e.oculto(e.fila(214, 54, 178, "PDF", "Placas.pdf", null));
        Pieza leyendo = e.oculto(e.chip(206, 62, 194, "Leyendo los campos…", FONDO, GRIS));
        Pieza aviso = e.aviso("SIBIM propone 7 campos", false);
        e.espera(300).clic(agregar).junto(() -> e.aparece(carpeta), () -> e.aparece(titulo), () -> e.aparece(archivo))
            .espera(200).clic(archivo).ilumina(archivo)
            .junto(() -> e.desaparece(carpeta), () -> e.desaparece(titulo), () -> e.desaparece(archivo))
            .aparece(leyendo).espera(400).desaparece(leyendo)
            .sube(nuevo).aparece(aviso).late(nuevo);
        return e;
    }

    /** Each field with «Se llena con»: one becomes a text that always goes, and «Guardar». */
    private static GuiaEscena camposDelFormulario() {
        GuiaEscena e = new GuiaEscena("en cada campo, «Se llena con» un dato del bien, un texto que siempre va o nada; «Guardar» lo deja igual en todas las computadoras");
        e.texto(38, 0, 112, "Campo", 9.5, true, GRIS);
        e.texto(158, 0, 150, "Se llena con", 9.5, true, GRIS);
        String[] campos = {"No. de inventario", "Marca del equipo", "Observaciones"};
        String[] datos = {"Número", "Marca", "Lo dejo en blanco"};
        Pieza combo = null, dato = null;
        for (int i = 0; i < 3; i++) {
            double y = 20 + i * 28;
            e.caja(10, y, 392, 26, "white", LINEA, 7);
            e.icono(15, y + 4, "mdi2f-form-textbox", 14, GRIS);
            e.texto(38, y + 4, 112, campos[i], 10.5, false, TINTA);
            combo = e.caja(156, y + 3, 176, 20, FONDO, LINEA, 5);
            dato = e.texto(162, y + 4, 150, datos[i], 10, true, TINTA);
            e.icono(314, y + 4, "mdi2c-chevron-down", 12, GRIS);
        }
        Pieza fijo = e.oculto(e.caja(338, 79, 60, 20, "white", GUINDA, 5));
        Pieza texto = e.oculto(e.texto(343, 80, 52, "NINGUNA", 10, true, TINTA));
        Pieza guardar = e.boton(10, 106, 110, "Guardar", "mdi2c-content-save-outline", true);
        // As the window says it once there is nothing left to save.
        e.espera(300).clic(combo).cambia(dato, "Un texto que siempre va…")
            .junto(() -> e.aparece(fijo), () -> e.aparece(texto)).late(texto)
            .espera(250).clic(guardar).cambia(guardar, "Guardado").late(guardar);
        return e;
    }

    /** The bienes are marked and «Llenar»: one copy per bien, with its data written, in one PDF. */
    private static GuiaEscena llenarFormulario() {
        GuiaEscena e = new GuiaEscena("se marcan los bienes y «Llenar»: una copia del formulario por bien, con sus datos ya escritos, todas en un solo PDF");
        String[][] r = {{"TES/20", "ESCRITORIO"}, {"TES/21", "SILLA"}, {"TES/22", "ARCHIVERO"}};
        Pieza[] casilla = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double y = 6 + i * 30;
            casilla[i] = e.casilla(12, y + 5);
            e.fila(36, y, 172, r[i][0], r[i][1], null);
        }
        Pieza llenar = e.boton(12, 100, 110, "Llenar", "mdi2f-file-pdf-box", true);
        Pieza[] hoja = new Pieza[2];
        Pieza[][] escrito = new Pieza[2][];
        for (int i = 0; i < 2; i++) {
            double x = 222 + i * 92;
            hoja[i] = e.oculto(e.hoja(x, 6, 84, 96, "TRÁMITE", false));
            escrito[i] = new Pieza[]{
                e.oculto(e.caja(x + 5, 32, 74, 18, CAMPO_PDF, null, 3)),
                e.oculto(e.caja(x + 5, 54, 74, 18, CAMPO_PDF, null, 3)),
                e.oculto(e.caja(x + 5, 76, 74, 18, CAMPO_PDF, null, 3)),
                e.oculto(e.texto(x + 9, 32, 68, r[i][0], 10, true, GUINDA)),
                e.oculto(e.texto(x + 9, 54, 68, r[i][1], 9.5, false, TINTA))};
        }
        Pieza listo = e.oculto(e.chip(222, 108, 176, "1 PDF · 2 copias", VERDE_F, VERDE));
        e.espera(300).clic(casilla[0]).marca(casilla[0]).clic(casilla[1]).marca(casilla[1])
            .espera(150).clic(llenar);
        for (int i = 0; i < 2; i++) {
            Pieza[] cs = escrito[i];
            e.sube(hoja[i]).junto(() -> e.aparece(cs[0]), () -> e.aparece(cs[1]), () -> e.aparece(cs[2]),
                () -> e.aparece(cs[3]), () -> e.aparece(cs[4]));
        }
        e.aparece(listo).late(listo);
        return e;
    }

    /** Marked, the PDF keeps its fields to write in; unmarked, what is written stays fixed, for printing. */
    private static GuiaEscena corregirOImprimir() {
        GuiaEscena e = new GuiaEscena("con «Dejar los campos para corregir a mano» marcada el PDF sale con sus campos para escribir; sin marcar, queda fijo para imprimir");
        e.hoja(14, 4, 156, 126, "TRÁMITE DE PLACAS", false);
        e.texto(22, 30, 140, "No. de inventario", 9, true, GRIS);
        Pieza campo1 = e.caja(22, 47, 140, 20, CAMPO_PDF, CAMPO_PDF_BORDE, 3);
        e.texto(27, 48, 130, "TES/20", 10, true, TINTA);
        e.texto(22, 74, 140, "Observaciones", 9, true, GRIS);
        Pieza campo2 = e.caja(22, 91, 140, 20, CAMPO_PDF, CAMPO_PDF_BORDE, 3);
        Pieza obs = e.oculto(e.texto(27, 92, 130, "NINGUNA", 10, true, TINTA));
        Pieza marcada = e.casilla(186, 12);
        e.opacidadInicial(marcada, 1);
        e.texto(208, 10, 200, "Dejar los campos para corregir a mano", 9.5, false, TINTA);
        Pieza como = e.texto(208, 30, 200, "Se corrige en el lector de PDF", 9.5, false, GRIS);
        Pieza imprimir = e.boton(208, 98, 100, "Imprimir", "mdi2p-printer", true);
        e.espera(300).clic(campo2).aparece(obs).espera(300)
            .clic(marcada)
            .junto(() -> e.opacidad(marcada, 0, 140), () -> e.desaparece(campo1), () -> e.desaparece(campo2),
                () -> e.cambia(como, "Lo escrito queda fijo, para imprimir"))
            .espera(250).clic(imprimir).late(imprimir);
        return e;
    }

    /** Right clic on the bien › «Borrar (lo registré por error)…», the question, and it is gone with its history. */
    private static GuiaEscena borrarPorError() {
        GuiaEscena e = new GuiaEscena("clic derecho en el bien › «Borrar (lo registré por error)…»: se borra con su historial, sin importar cuándo se registró, y su número queda libre para el siguiente");
        e.fila(12, 8, 230, "TES/44", "ESCRITORIO", null);
        Fila mal = e.fila(12, 38, 230, "TES/45", "SILLA REPETIDA", null);
        Fila sigue = e.fila(12, 68, 230, "TES/46", "ARCHIVERO", null);
        Pieza menu = e.oculto(e.caja(150, 58, 252, 56, "white", LINEA, 8));
        Pieza editar = e.oculto(e.texto(162, 62, 230, "Editar", 10.5, false, TINTA));
        Pieza borrar = e.oculto(e.texto(162, 86, 234, "Borrar (lo registré por error)…", 10.5, true, "#B91C1C"));
        Pieza confirma = e.oculto(e.caja(150, 46, 252, 84, "white", LINEA, 8));
        Pieza pregunta = e.oculto(e.texto(162, 52, 230, "¿Borrar TES/45?", 11, true, TINTA));
        Pieza historial = e.oculto(e.texto(162, 72, 230, "Se va con 2 movimientos", 9.5, false, GRIS));
        Pieza si = e.oculto(e.boton(162, 98, 100, "Borrar", "mdi2d-delete-outline", true));
        Pieza aviso = e.aviso("TES/45 queda libre", false);
        e.espera(300).clic(mal).ilumina(mal)
            .junto(() -> e.aparece(menu), () -> e.aparece(editar), () -> e.aparece(borrar))
            .espera(200).clic(borrar)
            .junto(() -> e.desaparece(menu), () -> e.desaparece(editar), () -> e.desaparece(borrar),
                () -> e.aparece(confirma), () -> e.aparece(pregunta), () -> e.aparece(historial), () -> e.aparece(si))
            .espera(250).clic(si)
            .junto(() -> e.desaparece(confirma), () -> e.desaparece(pregunta), () -> e.desaparece(historial), () -> e.desaparece(si))
            .desaparece(mal).lleva(sigue, 12, 38, 320).aparece(aviso);
        return e;
    }

    /** The heading of the Solicitud de baja: the logo, lost on the guinda band, gets its white box. */
    private static GuiaEscena logoVisible() {
        GuiaEscena e = new GuiaEscena("en la solicitud y el dictamen de baja, el logo de Ixmiquilpan ya no se pierde en la franja guinda: va en un recuadro blanco");
        e.caja(14, 6, 384, 122, "white", "#B9C4D3", 4);
        e.caja(22, 14, 368, 50, GUINDA, null, 4);
        Pieza perdido = e.icono(46, 22, "mdi2b-bank-outline", 30, GUINDA_D);
        Pieza blanco = e.oculto(e.caja(28, 19, 70, 40, "white", null, 4));
        Pieza logo = e.oculto(e.icono(46, 22, "mdi2b-bank-outline", 30, GUINDA));
        e.texto(108, 20, 276, "SOLICITUD DE BAJA DE BIEN PATRIMONIAL", 10, true, "#FFFFFF");
        e.texto(108, 40, 276, "H. Ayuntamiento de Ixmiquilpan", 9.5, false, "#F3D3DC");
        for (int i = 0; i < 4; i++) e.caja(24, 76 + i * 12, i == 3 ? 180 : 364, 4, "#DDE4EC", null, 2);
        e.espera(400).late(perdido).espera(250)
            .junto(() -> e.aparece(blanco), () -> e.aparece(logo)).late(logo);
        return e;
    }

    // ── 1.0.53 a 1.0.57 (11-dic-2026) ─────────────────────────────────────────

    private static final String ROJO = "#B91C1C", ROJO_F = "#FEE2E2";

    /** «Conexión de esta PC» › «Elegir el archivo de Patrimonio…» › the file on the USB: it enters as Patrimonio. */
    private static GuiaEscena conexionDeLaPc() {
        GuiaEscena e = new GuiaEscena("en una computadora de Patrimonio, «Conexión de esta PC» › «Elegir el archivo de Patrimonio…» y el archivo de la USB: desde ahí entra como Patrimonio");
        e.caja(12, 4, 388, 126, "white", LINEA, 8);
        e.icono(22, 10, "mdi2l-lan-connect", 16, GUINDA);
        e.texto(46, 10, 150, "Conexión de esta PC", 11, true, TINTA);
        e.texto(22, 42, 70, "Entra con", 9.5, true, GRIS);
        Pieza areas = e.chip(96, 40, 140, "La de las áreas", AMBAR_F, AMBAR);
        Pieza patrimonio = e.oculto(e.chip(96, 40, 140, "La de Patrimonio", VERDE_F, VERDE));
        Pieza elegir = e.boton(22, 96, 236, "Elegir el archivo de Patrimonio…", "mdi2f-folder-open-outline", true);
        Pieza usb = e.oculto(e.caja(266, 30, 128, 62, FONDO, LINEA, 8));
        Pieza unidad = e.oculto(e.icono(272, 34, "mdi2u-usb-flash-drive-outline", 13, GRIS));
        Pieza nombreUsb = e.oculto(e.texto(292, 34, 90, "USB (E:)", 9.5, true, GRIS));
        Pieza archivo = e.oculto(e.caja(272, 58, 116, 26, "white", LINEA, 7));
        Pieza nombre = e.oculto(e.texto(277, 61, 110, "conexion-patrimonio", 9, true, TINTA));
        Pieza aviso = e.aviso("Vuelve a abrir SIBIM", false);
        e.espera(300).late(areas).clic(elegir)
            .junto(() -> e.aparece(usb), () -> e.aparece(unidad), () -> e.aparece(nombreUsb), () -> e.aparece(archivo), () -> e.aparece(nombre))
            .espera(200).clic(archivo)
            .junto(() -> e.desaparece(usb), () -> e.desaparece(unidad), () -> e.desaparece(nombreUsb), () -> e.desaparece(archivo), () -> e.desaparece(nombre))
            .junto(() -> e.desaparece(areas), () -> e.aparece(patrimonio)).late(patrimonio).aparece(aviso);
        return e;
    }

    /** Three of the numbers of «Equipos por cuenta», and a problem of «Errores de equipos» that is already fixed. */
    private static GuiaEscena equiposYErrores() {
        GuiaEscena e = new GuiaEscena("«Equipos por cuenta» empieza con sus números y «Errores de equipos» junta los reportes por problema, con si ya se arregló");
        String[] numero = {"4", "8", "55"}, que = {"YA ENTRARON", "COMPUTADORAS", "SIN INGRESO"};
        Pieza[] n = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double x = 12 + i * 132;
            e.caja(x, 4, 124, 54, "white", LINEA, 8);
            n[i] = e.oculto(e.texto(x + 10, 8, 100, numero[i], 16, true, TINTA));
            e.texto(x + 10, 34, 106, que[i], 9, true, GRIS);
        }
        Pieza tarjeta = e.oculto(e.caja(12, 66, 388, 64, "white", LINEA, 8));
        Pieza icono = e.oculto(e.icono(22, 78, "mdi2w-wifi-off", 18, AMBAR));
        Pieza titulo = e.oculto(e.texto(50, 72, 200, "Se cortó el internet", 11, true, TINTA));
        Pieza explica = e.oculto(e.texto(50, 94, 214, "Falló la red mientras se usaba SIBIM", 9.5, false, GRIS));
        Pieza veces = e.oculto(e.chip(286, 72, 106, "5 veces", FONDO, TINTA));
        Pieza arreglado = e.oculto(e.chip(286, 100, 106, "Ya se arregló", VERDE_F, VERDE));
        e.espera(300).cascada(180, () -> e.aparece(n[0]), () -> e.aparece(n[1]), () -> e.aparece(n[2]))
            .espera(300).sube(tarjeta)
            .junto(() -> e.aparece(icono), () -> e.aparece(titulo), () -> e.aparece(explica), () -> e.aparece(veces))
            .espera(200).aparece(arreglado).late(arreglado);
        return e;
    }

    /** The detail of a vehicle: its sections come one by one, and its papers with ✓ and ✗. */
    private static GuiaEscena fichaPorSecciones() {
        GuiaEscena e = new GuiaEscena("el detalle del bien, por secciones con su dibujo; en un vehículo, sus papeles con ✓ o ✗");
        e.foto(12, 4, 40, 40, CARRO, GUINDA);
        e.texto(60, 4, 220, "CAMIONETA NISSAN", 11, true, TINTA);
        e.chip(60, 24, 70, "DIF/04", FONDO, TINTA);
        e.chip(136, 24, 70, "Activo", VERDE_F, VERDE);
        String[] icono = {"mdi2m-map-marker-radius-outline", "mdi2c-cube-outline", "mdi2c-car-outline"};
        String[] titulo = {"Dónde y quién", "El bien", "Vehículo"};
        String[][] dato = {{"Sistema DIF", ANA}, {"Estado: Bueno", "Serie (NIV)"}, {"✓ Placas", "✗ Tenencia"}};
        String[][] color = {{TINTA, TINTA}, {VERDE, TINTA}, {VERDE, ROJO}};
        Pieza[][] seccion = new Pieza[3][];
        for (int i = 0; i < 3; i++) {
            double x = 12 + i * 132;
            seccion[i] = new Pieza[]{
                e.oculto(e.caja(x, 52, 124, 78, "white", LINEA, 8)),
                e.oculto(e.icono(x + 8, 58, icono[i], 14, GUINDA)),
                e.oculto(e.texto(x + 30, 58, 90, titulo[i], 10, true, TINTA)),
                e.oculto(e.texto(x + 10, 84, 108, dato[i][0], 9.5, true, color[i][0])),
                e.oculto(e.texto(x + 10, 104, 108, dato[i][1], 9.5, true, color[i][1]))};
        }
        e.espera(300);
        e.cascada(320,
            () -> e.junto(() -> e.sube(seccion[0][0]), () -> e.aparece(seccion[0][1]), () -> e.aparece(seccion[0][2]), () -> e.aparece(seccion[0][3]), () -> e.aparece(seccion[0][4])),
            () -> e.junto(() -> e.sube(seccion[1][0]), () -> e.aparece(seccion[1][1]), () -> e.aparece(seccion[1][2]), () -> e.aparece(seccion[1][3]), () -> e.aparece(seccion[1][4])),
            () -> e.junto(() -> e.sube(seccion[2][0]), () -> e.aparece(seccion[2][1]), () -> e.aparece(seccion[2][2]), () -> e.aparece(seccion[2][3]), () -> e.aparece(seccion[2][4])));
        e.espera(200).late(seccion[2][4]);
        return e;
    }

    /** Por recibir of a separated área: «Marcar las 40 sin entrega» and each one says «Sin entrega física». */
    private static GuiaEscena sinEntregaFisica() {
        GuiaEscena e = new GuiaEscena("en «Por recibir», los bienes de un área separada se cierran con «Marcar las 40 sin entrega»: nadie firma un acuse por ellos");
        e.texto(12, 4, 190, "Rastro Municipal · 40 bienes", 11, true, TINTA);
        Pieza marcar = e.boton(208, 0, 192, "Marcar las 40 sin entrega", "mdi2c-check-all", false);
        String[][] r = {{"RAST/01", "ESCRITORIO"}, {"RAST/02", "PIZARRÓN"}, {"RAST/03", "ARCHIVERO"}};
        Pieza[] espera = new Pieza[3], listo = new Pieza[3];
        for (int i = 0; i < 3; i++) {
            double y = 34 + i * 32;
            e.fila(12, y, W - 24, r[i][0], r[i][1], null);
            espera[i] = e.chip(W - 146, y + 3, 128, "Por recibir", AMBAR_F, AMBAR);
            listo[i] = e.oculto(e.chip(W - 146, y + 3, 128, "Sin entrega física", VERDE_F, VERDE));
        }
        e.espera(300).clic(marcar)
            .cascada(160,
                () -> e.junto(() -> e.desaparece(espera[0]), () -> e.aparece(listo[0])),
                () -> e.junto(() -> e.desaparece(espera[1]), () -> e.aparece(listo[1])),
                () -> e.junto(() -> e.desaparece(espera[2]), () -> e.aparece(listo[2])))
            .late(listo[0]);
        return e;
    }

    /** A photo that didn't come down is tried again; if it still is missing, the window of the PDF says it in red. */
    private static GuiaEscena pdfSinFotos() {
        GuiaEscena e = new GuiaEscena("si una foto no baja, SIBIM la intenta otra vez; si aun así falta, la ventana del PDF lo dice en rojo");
        e.hoja(14, 4, 150, 126, "FOTOS · DIF/03", false);
        e.foto(24, 34, 62, 44, CARRO, GUINDA);
        Pieza hueco = e.caja(94, 34, 62, 44, FONDO, LINEA, 6);
        Pieza intento = e.oculto(e.chip(24, 90, 132, "Otra vez…", FONDO, GRIS));
        Pieza rota = e.oculto(e.icono(112, 42, "mdi2i-image-broken-variant", 22, GRIS));
        e.caja(178, 4, 222, 126, "white", LINEA, 8);
        e.icono(186, 10, "mdi2c-check-circle-outline", 15, VERDE);
        e.texto(208, 10, 180, "Listo: el PDF quedó", 11, true, TINTA);
        Pieza falta = e.oculto(e.caja(186, 38, 206, 46, ROJO_F, null, 6));
        Pieza dice = e.oculto(e.texto(194, 42, 192, "Salió sin 1 foto de DIF/03", 10, true, ROJO));
        Pieza haz = e.oculto(e.texto(194, 60, 192, "Vuélvelo a generar", 9.5, false, ROJO));
        Pieza otra = e.boton(186, 98, 150, "Generar otra vez", "mdi2r-refresh", true);
        e.espera(300).late(hueco).aparece(intento).espera(500).desaparece(intento)
            .aparece(rota)
            .junto(() -> e.aparece(falta), () -> e.aparece(dice), () -> e.aparece(haz)).late(dice)
            .espera(200).mueve(otra);
        return e;
    }

    /** «Agregar mantenimiento»: what was done and the next revisión; «Completar» when it was done. */
    private static GuiaEscena mantenimientoDeTusBienes() {
        GuiaEscena e = new GuiaEscena("en el detalle del bien, «Agregar mantenimiento»: qué se le hizo y la próxima revisión; «Completar» cuando quedó hecho");
        e.caja(12, 4, 388, 126, "white", LINEA, 8);
        e.icono(22, 10, "mdi2w-wrench-outline", 16, GUINDA);
        e.texto(46, 10, 150, "Mantenimiento", 11, true, TINTA);
        Pieza agregar = e.boton(222, 7, 170, "Agregar mantenimiento", "mdi2p-plus", false);
        Campo que = e.oculto(e.campo(22, 40, 200, "Qué se le hizo", "—"));
        Campo cuando = e.oculto(e.campo(232, 40, 160, "Próxima revisión", "—"));
        Pieza pendiente = e.oculto(e.chip(22, 100, 100, "Pendiente", AMBAR_F, AMBAR));
        Pieza hecho = e.oculto(e.chip(22, 100, 100, "Hecho", VERDE_F, VERDE));
        Pieza completar = e.oculto(e.boton(132, 97, 110, "Completar", "mdi2c-check", false));
        e.espera(300).clic(agregar).junto(() -> e.aparece(que), () -> e.aparece(cuando))
            .escribe(que, "Cambio de aceite").escribe(cuando, "15/03/2027")
            .junto(() -> e.aparece(pendiente), () -> e.aparece(completar))
            .espera(200).clic(completar)
            .junto(() -> e.desaparece(pendiente), () -> e.aparece(hecho)).late(hecho);
        return e;
    }
}
