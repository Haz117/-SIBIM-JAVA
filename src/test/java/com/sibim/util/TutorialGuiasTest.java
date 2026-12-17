package com.sibim.util;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** The guides: each one must point at things that exist, and only offer an account what it
 *  can do; and the overlay that shows them must keep answering the keyboard. */
class TutorialGuiasTest extends ApplicationTest {

    private StackPane raiz;

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        raiz = new StackPane();
        Scene s = new Scene(raiz, 1280, 800);
        s.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        stage.setScene(s);
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> {
            raiz.getScene().getRoot().requestFocus();
            javafx.event.Event.fireEvent(raiz, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        });
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.sleep(350, TimeUnit.MILLISECONDS);
        WaitForAsyncUtils.waitForFxEvents();
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private static void entrarComo(Rol rol) {
        Usuario u = new Usuario();
        u.setId("guias-" + rol); u.setUsername("guias-" + rol); u.setNombre("Ana Prueba"); u.setRol(rol);
        SessionManager.setCurrentUser(u);
    }

    private static List<TutorialGuias.Guia> todas() {
        List<TutorialGuias.Guia> g = new ArrayList<>(TutorialGuias.disponibles());
        g.add(TutorialGuias.novedades());
        return g;
    }

    /** A guide naming an icon or a button that isn't there would fail at the worst moment. */
    @Test
    void cadaPaso_tieneIconoValido_yLoQueMarcaExisteEnSuPantalla() throws Exception {
        for (Rol rol : new Rol[]{Rol.ADMIN, Rol.SECRETARIO, Rol.DIRECCION}) {
            entrarComo(rol);
            for (TutorialGuias.Guia g : todas()) {
                assertFalse(g.pasos().isEmpty(), g.id());
                new FontIcon(g.icon());
                for (TutorialGuias.Paso p : g.pasos()) {
                    new FontIcon(p.icon());
                    assertTrue(p.bullets().length > 0, p.title());
                    for (String b : p.bullets()) assertFalse(b.isBlank(), p.title());
                    if (p.foco() != null && p.foco().startsWith("#")) {
                        assertNotNull(p.navigateId(), p.title() + ": lo que marca está en una pantalla");
                        String id = p.foco().substring(1).split(" ")[0];
                        try (InputStream in = getClass().getResourceAsStream("/fxml/" + p.navigateId() + ".fxml")) {
                            String fxml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                            assertTrue(fxml.contains("fx:id=\"" + id + "\""), p.title() + ": no existe " + id + " en " + p.navigateId());
                        }
                    }
                    if (p.accion() != null) assertNotNull(p.accionTexto(), p.title());
                }
            }
        }
    }

    @Test
    void unArea_soloVeLoQuePuedeHacer() {
        entrarComo(Rol.DIRECCION);
        List<String> ids = TutorialGuias.disponibles().stream().map(TutorialGuias.Guia::id).toList();
        // 15-dic-2026: «las etiquetas a los directores y secretarios»: the labels guide is theirs too.
        assertTrue(ids.containsAll(List.of("general", "mis-bienes", "resguardo-persona", "etiquetas", "pedir-baja", "recibir")), ids.toString());
        for (String deAdmin : List.of("registrar-resguardo", "conteo", "completar", "personas-series", "lote", "transferir", "baja", "formatos"))
            assertFalse(ids.contains(deAdmin), deAdmin);
        String texto = todas().stream().flatMap(g -> g.pasos().stream()).flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", String::concat);
        assertFalse(texto.contains("Registrar como resguardo"), "un área no ve ese botón");
    }

    /** 8-dic-2026: «que los secretarios puedan subir bienes, los directores no». */
    @Test
    void laGuiaDeDarDeAlta_esDeLasSecretarias_noDeLasDirecciones() {
        entrarComo(Rol.SECRETARIO);
        assertTrue(TutorialGuias.disponibles().stream().anyMatch(g -> g.id().equals("alta-secretaria")));
        assertTrue(TutorialGuias.novedades().pasos().stream().anyMatch(p -> p.title().equals("Das de alta los bienes de tu secretaría")));
        entrarComo(Rol.DIRECCION);
        assertFalse(TutorialGuias.disponibles().stream().anyMatch(g -> g.id().equals("alta-secretaria")));
        String texto = todas().stream().flatMap(g -> g.pasos().stream()).flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", String::concat);
        assertFalse(texto.contains("das de alta"), "una dirección no da de alta");
        assertTrue(texto.contains("Un bien nuevo lo dan de alta Patrimonio o tu secretaría"), texto);
    }

    /** 9-dic-2026: «haz un apartado para enseñar cómo se hace» (the factura of a bien, in PDF). It names
     *  what the form and the detalle say, and an área is only told what it can do. */
    @Test
    void laGuiaDeLaFacturaEnPdf_esDePatrimonio_yLasAreasSoloLaVen() {
        entrarComo(Rol.ADMIN);
        TutorialGuias.Guia g = TutorialGuias.disponibles().stream().filter(x -> x.id().equals("factura-pdf")).findFirst().orElseThrow();
        assertEquals(List.of("1. Abre el bien", "2. Elige el PDF de su factura", "3. Guarda y pásala a su compra", "4. Ábrela cuando la necesites"),
            g.pasos().stream().map(TutorialGuias.Paso::title).toList());
        String texto = g.pasos().stream().flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
        for (String dice : List.of("«Factura (PDF)»", "«Elegir…»", "«Datos básicos»", "«Ver la factura (PDF)»", "«Ponérselo a…»",
                "«Copiar datos de la misma factura»", "15 MB"))
            assertTrue(texto.contains(dice), dice);
        // New in 1.0.50; of the version before from 1.0.51; since 1.0.63 Patrimonio has it only in this guide (F2),
        // and since 1.0.64 the clave SIACOR is in «Fotos, facturas y datos de una vez».
        assertFalse(TutorialGuias.novedades().pasos().stream().anyMatch(p -> p.title().equals("La factura del bien, en PDF")));
        assertFalse(TutorialGuias.novedades().pasos().stream().anyMatch(p -> p.title().equals("La clave SIACOR de cada bien")));
        assertTrue(TutorialGuias.disponibles().stream().filter(x -> x.id().equals("fotos-facturas")).flatMap(x -> x.pasos().stream())
            .anyMatch(p -> p.title().equals("La clave SIACOR de cada bien")));

        entrarComo(Rol.DIRECCION);
        assertFalse(TutorialGuias.disponibles().stream().anyMatch(x -> x.id().equals("factura-pdf")));
        // Since 1.0.64 in «Las pantallas, más claras» (F2): the áreas' Novedades have at most 12 steps.
        TutorialGuias.Paso suya = todas().stream().flatMap(x -> x.pasos().stream())
            .filter(p -> p.title().equals("La factura del bien, en PDF")).findFirst().orElseThrow();
        String deArea = String.join("\n", suya.bullets());
        assertTrue(deArea.contains("«Ver la factura (PDF)»"), deArea);
        assertFalse(deArea.contains("«Elegir…»"), "una dirección no la pone");
        entrarComo(Rol.SECRETARIO);
        String deSecretaria = todas().stream().flatMap(x -> x.pasos().stream()).filter(p -> p.title().equals("La factura del bien, en PDF"))
            .flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", String::concat);
        assertTrue(deSecretaria.contains("Al dar de alta un bien"), "una secretaría la pone al dar de alta");
    }

    /** 10-dic-2026 (1.0.51): «el objetivo es llenar los PDF desde el sistema». Patrimonio uploads the forms and
     *  says what fills each field; an área only fills them, and erasing a bien registered by mistake is not its. */
    @Test
    void laGuiaDeLosFormularios_patrimonioLosSube_yLasAreasLosLlenan() {
        entrarComo(Rol.ADMIN);
        TutorialGuias.Guia g = TutorialGuias.disponibles().stream().filter(x -> x.id().equals("formularios-pdf")).findFirst().orElseThrow();
        assertEquals(List.of("1. Abre los formularios", "2. Sube el PDF del trámite", "3. Revisa con qué se llena cada campo",
                "4. Elige los bienes y llénalo", "5. Corrígelo a mano o imprímelo"),
            g.pasos().stream().map(TutorialGuias.Paso::title).toList());
        String texto = g.pasos().stream().flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
        for (String dice : List.of("«Formularios PDF (trámites)»", "«Agregar PDF…»", "«Se llena con»", "«Un texto que siempre va…»",
                "«Lo dejo en blanco»", "«Marcada siempre»", "«Buscar campo…»", "«Solo los que llena SIBIM»", "«Elegir bienes y llenar…»",
                "«Llenar sin bien»", "«Dejar los campos para corregir a mano»", "«Llenar un formulario PDF…»", "10 MB"))
            assertTrue(texto.contains(dice), dice);
        // Since 1.0.58 they are «De la versión anterior»; the logo went to its guide in 1.0.62 and, for Patrimonio,
        // the forms in 1.0.63 (this guide).
        List<String> anteriores = TutorialGuias.novedades().pasos().stream().filter(p -> TutorialGuias.ANTERIOR.equals(p.grupo()))
            .map(TutorialGuias.Paso::title).toList();
        // Since 1.0.64, erasing a bien registered by mistake is in «Encontrar y corregir bienes» (F2).
        assertFalse(anteriores.contains("Borrar un bien registrado por error"), anteriores.toString());
        assertTrue(TutorialGuias.disponibles().stream().filter(x -> x.id().equals("bienes-corregir")).flatMap(x -> x.pasos().stream())
            .anyMatch(p -> p.title().equals("Borrar un bien registrado por error")));
        assertFalse(anteriores.contains("Formularios PDF para trámites"), anteriores.toString());
        assertTrue(TutorialGuias.disponibles().stream().flatMap(x -> x.pasos().stream()).anyMatch(p -> p.title().equals("El logo de Ixmiquilpan en todos los PDF")));

        for (Rol rol : new Rol[]{Rol.SECRETARIO, Rol.DIRECCION}) {
            entrarComo(rol);
            TutorialGuias.Guia suya = TutorialGuias.disponibles().stream().filter(x -> x.id().equals("formularios-pdf")).findFirst().orElseThrow();
            assertEquals(List.of("1. Abre los formularios", "2. Elige los bienes y llénalo", "3. Corrígelo a mano o imprímelo"),
                suya.pasos().stream().map(TutorialGuias.Paso::title).toList(), rol.name());
            String deArea = todas().stream().flatMap(x -> x.pasos().stream()).flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
            for (String noEsSuyo : List.of("«Agregar PDF…»", "«Llenar un formulario PDF…»", "«Borrar (lo registré por error)…»", "Auditoría consolidada"))
                assertFalse(deArea.contains(noEsSuyo), rol + ": " + noEsSuyo);
            // Since 1.0.65 in «Las pantallas, más claras» (F2), with the factura and the clave SIACOR.
            assertTrue(TutorialGuias.disponibles().stream().filter(x -> x.id().equals("pantallas-area")).flatMap(x -> x.pasos().stream())
                .anyMatch(p -> p.title().equals("Formularios PDF para trámites")), rol.name());
            assertTrue(TutorialGuias.disponibles().stream().flatMap(x -> x.pasos().stream()).anyMatch(p -> p.title().equals("El logo de Ixmiquilpan en todos los PDF")), rol.name());
        }
    }

    /** 11-dic-2026 (1.0.58): what came from 1.0.53 to 1.0.57, which had no Novedades. Only Patrimonio chooses the
     *  connection of a PC, looks at the PCs and their errors and closes a separation; an área keeps its maintenance.
     *  12-dic-2026 (1.0.60): first, that saving a bien answers whether it is the área's.
     *  14-dic-2026 (1.0.62): those are «De la versión anterior»; the new ones, one for the áreas and four for Patrimonio.
     *  15-dic-2026 (1.0.63): the band of a new version for everybody; one clave SIACOR per bien and the version of
     *  each área for Patrimonio; the name already written for the áreas.
     *  15-dic-2026 (1.0.64): more labels per sheet for Patrimonio; the áreas print each person's resguardo.
     *  15-dic-2026 (1.0.65, with 1.0.64 that was never published): the áreas print their labels too.
     *  16-dic-2026 (1.0.66): the claves SIACOR from its Excel, and a transfer that fails, for Patrimonio only; the
     *  connection of each PC and «Equipos y errores» go to «Pantallas más claras» (F2).
     *  16-dic-2026 (1.0.67): the baja from the área's aviso for Patrimonio (with «Sacar a Excel» in the claves SIACOR
     *  step); the ready answers of «No es de mi área» for the áreas; «sin entrega física» goes to the guides.
     *  16-dic-2026 (1.0.68): the labels always with their número, for everybody; «La ficha del bien, por
     *  secciones» goes to the guides.
     *  17-dic-2026 (1.0.70): the datos the áreas write, the titular who hands over his bienes and who uses the
     *  administrator's account, for Patrimonio (with 1.0.69, never published); the marca and the serie for the
     *  áreas. The rest of 1.0.62 and the áreas' maintenance go to the guides. */
    @Test
    void lasNovedades_de1070_patrimonioYLasAreasVenLoSuyo() {
        assertEquals("1.0.70", TutorialGuias.VERSION_NOVEDADES);
        entrarComo(Rol.ADMIN);
        assertEquals(List.of("La marca y la serie que escriben las áreas", "Cuando el titular entrega sus bienes",
                "Quién usa la cuenta de Patrimonio", "Varias claves SIACOR en un bien", "El costo corregido, a todos los iguales de su factura"),
            TutorialGuias.novedades().pasos().stream().filter(p -> TutorialGuias.NUEVO.equals(p.grupo())).map(TutorialGuias.Paso::title).toList());
        assertEquals(List.of("Las etiquetas, siempre con su número", "Darlo de baja desde el aviso del área", "Claves SIACOR desde su Excel",
                "Si un bien no se puede transferir, no se pierde", "Más etiquetas en cada hoja", "Las áreas imprimen sus resguardos y etiquetas"),
            TutorialGuias.novedades().pasos().stream().filter(p -> TutorialGuias.ANTERIOR.equals(p.grupo())).map(TutorialGuias.Paso::title).toList().subList(0, 6));
        assertTrue(TutorialGuias.novedades().pasos().size() <= 16, "" + TutorialGuias.novedades().pasos().size());
        String texto = TutorialGuias.novedades().pasos().stream().flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
        for (String dice : List.of("«Ponerlos»", "«Poner los datos»", "«Poner todos»", "«Cambiar titular»", "«Poner a …»",
                "«Cambiar quién usa la cuenta…»", "5110130109I a 5110130148I", "«Lo mismo para la factura»", "ya buscada",
                "vuelve solo a «Sin etiqueta»", "«Darlo de baja»", "«Sacar a Excel»", "«Claves SIACOR desde su Excel…»", "«Poner»", "«Deshacer»", "resguardo de antes",
                "«¿Dónde empiezo?»", "«Seguir en esa hoja»", "«Imprimir etiquetas oficiales (PDF)»", "«Resguardo»",
                "«Actualizar ahora»", "«Pasársela a este»", "«Clave SIACOR repetida»", "«Errores de equipos»"))
            assertTrue(texto.contains(dice), dice);
        String guias = TutorialGuias.disponibles().stream().flatMap(x -> x.pasos().stream()).flatMap(p -> java.util.Arrays.stream(p.bullets()))
            .reduce("", (a, b) -> a + "\n" + b);
        for (String sigue : List.of("«Elegir el archivo de Patrimonio…»", "«Equipos por cuenta»", "«Claves SIACOR desde su Excel…»",
                "sigue en su resguardo de antes", "«Sin entrega física»", "también sale «Darlo de baja»",
                "su detalle va por secciones", "«¿Este bien es de tu área?»", "«Actividad reciente»", "«SIACOR: todos»", "«Avisarles»"))
            assertTrue(guias.contains(sigue), "en las guías (F2): " + sigue);
        for (Rol rol : new Rol[]{Rol.SECRETARIO, Rol.DIRECCION}) {
            entrarComo(rol);
            assertEquals(List.of("Escribe la marca y la serie de tus bienes"),
                TutorialGuias.novedades().pasos().stream().filter(p -> TutorialGuias.NUEVO.equals(p.grupo())).map(TutorialGuias.Paso::title).toList(), rol.name());
            assertEquals(List.of("Las etiquetas, siempre con su número", "«No es de mi área», de un clic", "Imprime el resguardo de cada persona",
                    "Imprime las etiquetas de tus bienes"),
                TutorialGuias.novedades().pasos().stream().filter(p -> TutorialGuias.ANTERIOR.equals(p.grupo())).map(TutorialGuias.Paso::title).toList().subList(0, 4), rol.name());
            assertEquals("Desde tu Inicio, de un clic", TutorialGuias.disponibles().stream().filter(x -> x.id().equals("resguardo-persona"))
                .findFirst().orElseThrow().pasos().get(0).title(), "su guía también empieza por el botón de su Inicio");
            TutorialGuias.Guia etiquetas = TutorialGuias.disponibles().stream().filter(x -> x.id().equals("etiquetas")).findFirst().orElseThrow();
            assertEquals("Imprimir las etiquetas de tus bienes", etiquetas.titulo(), rol.name());
            assertTrue(String.join("\n", etiquetas.pasos().get(0).bullets()).contains("«Imprimir etiquetas»"), rol.name());
            String deArea = TutorialGuias.novedades().pasos().stream().flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
            for (String noEsSuyo : List.of("«Conexión de esta PC»", "«Equipos por cuenta»", "«Errores de equipos»", "«Marcar las 40 sin entrega»", "«SIACOR: todos»",
                    "«Avisarles»", "«Pasársela a este»", "«¿Dónde empiezo?»", "«Claves SIACOR desde su Excel…»", "resguardo de antes", "«Darlo de baja»",
                    "«Poner todos»", "«Cambiar titular»", "Administrador del Sistema"))
                assertFalse(deArea.contains(noEsSuyo), rol + ": " + noEsSuyo);
            assertTrue(deArea.contains("«Actualizar datos»") && deArea.contains("le llega a Patrimonio"), rol.name());
            assertTrue(deArea.contains("«Se dio de baja»") && deArea.contains("«No lo encuentro»"), rol.name());
            assertTrue(deArea.contains("la lista de las áreas"), rol.name());
            for (String noEsSuyo : List.of("5110130109I", "«Lo mismo para la factura»"))
                assertFalse(deArea.contains(noEsSuyo), rol + ": " + noEsSuyo);
            assertFalse(deArea.contains("2,982"), rol + ": la revisión de todas las etiquetas es de Patrimonio");
            String guiasDeArea = TutorialGuias.disponibles().stream().flatMap(x -> x.pasos().stream())
                .flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
            assertTrue(guiasDeArea.contains("su detalle va por secciones"), rol + ": la ficha por secciones sigue en sus guías");
            assertTrue(guiasDeArea.contains("«Agregar mantenimiento»"), rol + ": el mantenimiento sigue en sus guías");
            assertTrue(guiasDeArea.contains("Patrimonio los pone"), rol + ": «Mantener al día» dice lo de la marca y la serie");
            assertTrue(TutorialGuias.novedades().pasos().size() <= 12, rol + ": " + TutorialGuias.novedades().pasos().size());
        }
    }

    /** 12-dic-2026: an área's Novedades had 23 steps, and two took to Movimientos and Resguardos,
     *  screens of Patrimonio: their button did nothing. */
    @Test
    void unArea_noVaAPantallasDePatrimonio_yTieneNovedadesCortas() {
        for (Rol rol : new Rol[]{Rol.SECRETARIO, Rol.DIRECCION}) {
            entrarComo(rol);
            for (TutorialGuias.Guia g : todas()) for (TutorialGuias.Paso p : g.pasos())
                assertTrue(p.navigateId() == null || List.of("dashboard", "organigrama", "productos", "alertas", "reportes", "configuracion").contains(p.navigateId()),
                    rol + " › " + g.titulo() + " › " + p.title() + " lleva a " + p.navigateId());
            assertTrue(TutorialGuias.novedades().pasos().size() <= 12, rol + ": " + TutorialGuias.novedades().pasos().size());
            assertTrue(TutorialGuias.disponibles().stream().anyMatch(g -> g.id().equals("pantallas-area")), "lo de antes sigue en su guía");
        }
    }

    @Test
    void nadaDiceLoQueYaCambio() {
        entrarComo(Rol.ADMIN);
        String texto = todas().stream().flatMap(g -> g.pasos().stream()).flatMap(p -> java.util.Arrays.stream(p.bullets())).reduce("", (a, b) -> a + "\n" + b);
        for (String viejo : List.of("Crea las categorías PRIMERO", "kanban", "Saltar tutorial", "Cargar los que tiene a su nombre", "Guardar borrador"))
            assertFalse(texto.contains(viejo), viejo);
    }

    private long textos(String contenido) {
        return raiz.lookupAll(".label").stream()
            .filter(n -> n instanceof Label l && l.getText() != null && l.getText().contains(contenido) && n.isVisible()).count();
    }

    @Test
    void elMenu_abreUnaGuia_lasFlechasAvanzan_yEscCierra() throws Exception {
        entrarComo(Rol.ADMIN);
        Platform.runLater(() -> TutorialOverlay.mostrarMenu(raiz, false));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-menu") != null);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(TutorialGuias.disponibles().size() + 1, raiz.lookupAll(".tutorial-guia").size());

        // F2 again with it open: it stacked a second one on top.
        interact(() -> TutorialOverlay.mostrarMenu(raiz, false));
        assertEquals(1, raiz.lookupAll(".tutorial-menu").size());

        Node conteo = raiz.lookupAll(".tutorial-guia").stream().filter(n -> "conteo".equals(n.getUserData())).findFirst().orElseThrow();
        interact(() -> conteo.fireEvent(new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
            javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-card") != null);
        WaitForAsyncUtils.waitForFxEvents();
        assertNull(raiz.lookup(".tutorial-menu"), "el menú se cierra al abrir la guía");
        assertTrue(textos("PASO 1 DE 4") > 0);
        WaitForAsyncUtils.sleep(500, TimeUnit.MILLISECONDS);

        // On the scene, not on the card: a screen that opens takes the focus off it.
        interact(() -> raiz.requestFocus());
        interact(() -> javafx.event.Event.fireEvent(raiz, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> textos("PASO 2 DE 4") > 0);
        WaitForAsyncUtils.sleep(600, TimeUnit.MILLISECONDS);
        interact(() -> javafx.event.Event.fireEvent(raiz, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-card") == null);
    }

    /** The step with something to try says so, and trying it remembers the guide as seen. */
    @Test
    void elUltimoPaso_ofreceProbarlo_yQuedaMarcadaComoVista() throws Exception {
        entrarComo(Rol.ADMIN);
        boolean[] abierta = {false};
        TutorialGuias.Paso paso = new TutorialGuias.Paso("mdi2b-book-open-outline", "#A2232D", "#5A141A", "Prueba", null, null, null,
            "Abrir la prueba", () -> abierta[0] = true, new String[]{"Algo que hacer"}, null);
        TutorialGuias.Guia guia = new TutorialGuias.Guia("prueba-" + System.nanoTime(), "Prueba", "Prueba", "mdi2b-book-open-outline", List.of(paso));
        Platform.runLater(() -> TutorialOverlay.buildAndShow(raiz, guia));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-btn-probar") != null);
        WaitForAsyncUtils.waitForFxEvents();
        Button probar = (Button) raiz.lookup(".tutorial-btn-probar");
        assertTrue(probar.isVisible());
        assertEquals("Probarlo ahora: Abrir la prueba", probar.getText());
        interact(probar::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> abierta[0]);
        assertNull(raiz.lookup(".tutorial-card"), "la guía se quita para dejar ver la ventana");
    }
}
