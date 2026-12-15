package com.sibim.util;

import com.sibim.util.UnidadesUsb.Usb;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

/**
 * The window after a PDF, Excel or CSV is made (7-dic-2026, muestra «A» with the
 * sheet of «B»). One window for every report, formato and export in SIBIM.
 *
 * <p>What it was: a green tick, «sibim_resguardo_5187070986004325316.pdf» in the
 * Temp folder, five buttons alike (one fell to a second row), a grey band for
 * «Cerrar», and the viewer opening on top by itself. Now: the first sheet drawn
 * small (‹ › to see the others, clic opens it big), a name that reads
 * («Resguardo · 7 dic 2026», «PDF · 3 hojas · 58 KB»), Guardar como… / Imprimir
 * / Abrir / Más in one row with «Cerrar», «Guardar en la USB» when one is
 * plugged in, «Imprimir» that prints (Windows' print window), and it says
 * where it was saved. The viewer no longer opens by itself: the sheet is here.
 */
public final class ArchivoListo {

    private static final Logger log = LoggerFactory.getLogger(ArchivoListo.class);

    /** Where «Guardar como…» last saved: it opens there next time. */
    static final Preferences PREFS = Preferences.userRoot().node("sibim/archivos");
    static final String CLAVE_CARPETA = "carpeta";

    static final double ANCHO_HOJA = 150;
    static final double ALTO_MAXIMO = 212;

    private static final String[] MESES = {"ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic"};

    private ArchivoListo() {}

    public static void mostrar(Scene scene, File file) {
        mostrar(scene, file, false);
    }

    /** @param paraImprimir «Imprimir» goes first and is the main button: the área's resguardo from
     *                      its Inicio, made to be printed (15-dic-2026: «solo imprimir») */
    public static void mostrar(Scene scene, File file, boolean paraImprimir) {
        if (file == null || !file.exists()) {
            NotificacionUtil.error(scene, "El archivo no pudo generarse. Intenta de nuevo.");
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        DialogPane pane = dialog.getDialogPane();
        // Its button is hidden (Cerrar lives in the row), but it's what lets Esc and the × close.
        pane.getButtonTypes().add(ButtonType.CLOSE);
        pane.setPrefWidth(620);
        DialogUtil.applyStylesheet(pane);
        Vista v = new Vista(scene, file,
            () -> { dialog.setResult(ButtonType.CLOSE); dialog.close(); },
            () -> pane.getScene() == null ? null : pane.getScene().getWindow(), paraImprimir);
        dialog.setTitle("Listo: " + v.titulo);
        // A photo the internet didn't let through (FotosPdf already tried twice): said here,
        // before it's printed or saved, in the line that says what happened.
        com.sibim.service.FotosQueFaltaron.Faltantes faltan = com.sibim.service.FotosQueFaltaron.tomar();
        if (faltan != null && v.esPdf) v.avisar(faltan.texto(), null, null, true);
        pane.setContent(v.raiz);
        dialog.setOnShowing(e -> DialogUtil.sinBarraDeBotones(pane));
        dialog.setOnShown(e -> v.empezar());
        dialog.setOnHidden(e -> v.cerrar());
        dialog.showAndWait();
    }

    /** «7 dic 2026». */
    static String fecha(LocalDate d) {
        return d.getDayOfMonth() + " " + MESES[d.getMonthValue() - 1] + " " + d.getYear();
    }

    /** «1 hoja», «12 hojas». */
    static String hojas(int n) {
        return String.format(Locale.ROOT, "%,d", n) + (n == 1 ? " hoja" : " hojas");
    }

    /** The folder «Guardar como…» opens in: the last one used, or Documentos. */
    static File carpetaInicial() {
        String ultima = PREFS.get(CLAVE_CARPETA, null);
        if (ultima != null) {
            File f = new File(ultima);
            if (f.isDirectory()) return f;            // a USB that's no longer there: Documentos
        }
        File docs = new File(System.getProperty("user.home", ""), "Documents");
        return docs.isDirectory() ? docs : null;
    }

    /** «Documentos», «Resguardos 2026», or «E:» for a drive's root. */
    static String nombreDeCarpeta(File destino) {
        File padre = destino.getAbsoluteFile().getParentFile();
        if (padre == null) return "";
        if (padre.getParentFile() == null) return padre.getPath().replace("\\", "");
        String n = padre.getName();
        return "Documents".equalsIgnoreCase(n) ? "Documentos" : n;
    }

    /** The window's content. Package-private so a test can build it and look. */
    static final class Vista {
        final Scene scene;
        final File file;
        final Runnable cerrarVentana;
        final Supplier<Window> ventana;
        final String tipo;
        final boolean esPdf;
        final String titulo;
        final VBox raiz;

        // The sheet
        final StackPane marco = new StackPane();
        final ImageView imagen = new ImageView();
        final Region cargando = new Region();
        final Label lblHoja = new Label();
        final Button btnAntes = iconoChico("mdi2c-chevron-left", "Hoja anterior");
        final Button btnDespues = iconoChico("mdi2c-chevron-right", "Hoja siguiente");
        final HBox navegar;

        final Label lblNombre = new Label();
        final Label lblDetalle = new Label();
        final HBox nota;
        final HBox aviso;
        final Label lblAviso = new Label();
        final FontIcon icoAviso = new FontIcon("mdi2c-check-circle-outline");
        final Hyperlink lnkAviso = new Hyperlink();
        final StackPane lugarUsb = new StackPane();

        final Button btnGuardar = new Button("Guardar como…");
        final Button btnImprimir = new Button("Imprimir");
        final Button btnAbrir;
        final MenuButton btnMas = new MenuButton("Más");
        final Button btnCerrar = new Button("Cerrar");

        private final Timeline palomita;
        private final Map<Integer, Image> hechas = new HashMap<>();
        private HojasDelPdf pdf;
        private int actual = 0;
        private int total = 0;
        private volatile boolean cerrada = false;

        Vista(Scene scene, File file, Runnable cerrarVentana, Supplier<Window> ventana) {
            this(scene, file, cerrarVentana, ventana, false);
        }

        Vista(Scene scene, File file, Runnable cerrarVentana, Supplier<Window> ventana, boolean paraImprimir) {
            this.scene = scene;
            this.file = file;
            this.cerrarVentana = cerrarVentana;
            this.ventana = ventana;
            this.tipo = NombreDelArchivo.tipo(file);
            this.esPdf = "PDF".equals(tipo);
            this.titulo = NombreDelArchivo.titulo(file);
            this.btnAbrir = new Button("Excel".equals(tipo) ? "Abrir en Excel" : "Abrir");

            String sub = esPdf ? "Revisa la hoja aquí y guárdalo o imprímelo."
                : "Excel".equals(tipo) ? "Ábrelo en Excel o guarda una copia." : "Ábrelo o guarda una copia.";
            HBox header = DialogUtil.gradientHeader("mdi2c-check-circle-outline", "Listo: " + titulo, sub,
                AppColors.PRIMARY_D, AppColors.INDIGO);
            Group dibujo = new Group();
            palomita = palomitaQueSeDibuja(dibujo);
            if (header.getChildren().get(0) instanceof StackPane badge) badge.getChildren().setAll(dibujo);

            // ── What it is ──
            LocalDate dia = Instant.ofEpochMilli(file.lastModified()).atZone(ZoneId.systemDefault()).toLocalDate();
            lblNombre.setText(titulo + " · " + fecha(dia));
            lblNombre.getStyleClass().add("al-nombre");
            lblNombre.setWrapText(true);
            lblDetalle.setText(tipo + " · " + NombreDelArchivo.tamano(file.length()));
            lblDetalle.getStyleClass().add("al-detalle");

            FontIcon icoNota = new FontIcon("mdi2i-information-outline");
            icoNota.getStyleClass().add("al-nota-icono");
            Label lblNota = new Label("Es una copia de paso: guárdala si la quieres conservar.");
            lblNota.setWrapText(true);
            lblNota.getStyleClass().add("al-nota");
            nota = new HBox(7, icoNota, lblNota);
            nota.setAlignment(Pos.CENTER_LEFT);

            icoAviso.getStyleClass().add("al-aviso-icono");
            lblAviso.setWrapText(true);
            lblAviso.getStyleClass().add("al-aviso-texto");
            HBox.setHgrow(lblAviso, Priority.ALWAYS);
            lblAviso.setMaxWidth(Double.MAX_VALUE);
            lnkAviso.getStyleClass().add("al-aviso-liga");
            lnkAviso.setMinWidth(Region.USE_PREF_SIZE);
            aviso = new HBox(8, icoAviso, lblAviso, lnkAviso);
            aviso.setAlignment(Pos.CENTER_LEFT);
            aviso.getStyleClass().add("al-aviso");
            mostrar(aviso, false);
            mostrar(lugarUsb, false);
            lugarUsb.setAlignment(Pos.CENTER_LEFT);

            VBox info = new VBox(8);
            if (esPdf) {
                info.getChildren().addAll(lblNombre, lblDetalle);
            } else {
                FontIcon ico = new FontIcon("Excel".equals(tipo) ? "mdi2f-file-excel-outline" : "mdi2f-file-delimited-outline");
                StackPane caja = new StackPane(ico);
                caja.getStyleClass().addAll("al-icono-archivo", "Excel".equals(tipo) ? "al-icono-excel" : "al-icono-otro");
                VBox textos = new VBox(2, lblNombre, lblDetalle);
                HBox tarjeta = new HBox(14, caja, textos);
                tarjeta.setAlignment(Pos.CENTER_LEFT);
                tarjeta.getStyleClass().add("al-tarjeta");
                info.getChildren().add(tarjeta);
            }
            Region aire = new Region();
            aire.setMinHeight(esPdf ? 4 : 0);
            info.getChildren().addAll(aire, aviso, nota, lugarUsb);
            HBox.setHgrow(info, Priority.ALWAYS);

            HBox cuerpo = new HBox(18);
            cuerpo.setPadding(new Insets(4, 22, 0, 22));
            if (esPdf) {
                marco.getStyleClass().add("al-hoja");
                marco.setFocusTraversable(true);
                marco.setCursor(Cursor.HAND);
                marco.setAccessibleRole(AccessibleRole.BUTTON);
                Tooltip.install(marco, new Tooltip("Ábrelo en grande"));
                cargando.getStyleClass().add("al-hoja-cargando");
                imagen.setPreserveRatio(true);
                imagen.setSmooth(true);
                imagen.setFitWidth(ANCHO_HOJA - 2);
                marco.getChildren().addAll(cargando, imagen);
                tamanoDelMarco(1.294);              // carta, until the PDF says
                marco.setOnMouseClicked(e -> ArchivoUtil.abrir(file, scene));
                marco.setOnKeyPressed(this::teclaEnLaHoja);
                lblHoja.getStyleClass().add("al-hoja-pie");
                btnAntes.setOnAction(e -> irA(actual - 1));
                btnDespues.setOnAction(e -> irA(actual + 1));
                navegar = new HBox(2, btnAntes, lblHoja, btnDespues);
                navegar.setAlignment(Pos.CENTER);
                mostrar(btnAntes, false);
                mostrar(btnDespues, false);
                VBox colHoja = new VBox(6, marco, navegar);
                colHoja.setAlignment(Pos.TOP_CENTER);
                colHoja.setMinWidth(ANCHO_HOJA);
                cuerpo.getChildren().add(colHoja);
            } else {
                navegar = new HBox();
            }
            cuerpo.getChildren().add(info);

            // ── The row: Guardar como… · Imprimir · Abrir · Más ··· Cerrar ──
            conIcono(btnGuardar, "mdi2c-content-save-outline");
            conIcono(btnImprimir, "mdi2p-printer");
            conIcono(btnAbrir, esPdf ? "mdi2o-open-in-new" : "Excel".equals(tipo) ? "mdi2f-file-excel-outline" : "mdi2o-open-in-new");
            btnMas.setGraphic(new FontIcon("mdi2d-dots-horizontal"));
            btnMas.getStyleClass().addAll("btn-secondary", "al-mas");
            btnMas.setMinWidth(Region.USE_PREF_SIZE);
            MenuItem verCarpeta = new MenuItem("Ver en la carpeta", new FontIcon("mdi2f-folder-outline"));
            verCarpeta.setOnAction(e -> ArchivoUtil.mostrarEnCarpeta(file, scene));
            MenuItem copiarRuta = new MenuItem("Copiar ruta", new FontIcon("mdi2c-content-copy"));
            copiarRuta.setOnAction(e -> copiarRuta());
            btnMas.getItems().addAll(verCarpeta, copiarRuta);
            btnCerrar.getStyleClass().addAll("btn-secondary", "al-cerrar");
            btnCerrar.setMinWidth(Region.USE_PREF_SIZE);
            btnCerrar.setOnAction(e -> cerrarVentana.run());

            btnGuardar.setOnAction(e -> guardarComo());
            btnImprimir.setOnAction(e -> imprimir());
            btnAbrir.setOnAction(e -> ArchivoUtil.abrir(file, scene));
            btnAbrir.setTooltip(new Tooltip(esPdf ? "Ábrelo en tu visor de PDF, en grande" : "Ábrelo con su programa"));
            btnImprimir.setTooltip(new Tooltip("Elige impresora, copias y hojas (Ctrl+P)"));

            HBox acciones = new HBox(8);
            acciones.setAlignment(Pos.CENTER_LEFT);
            acciones.setPadding(new Insets(16, 22, 18, 22));
            Region resorte = new Region();
            HBox.setHgrow(resorte, Priority.ALWAYS);
            if (esPdf && paraImprimir) {
                btnImprimir.getStyleClass().add("btn-primary");
                btnImprimir.setDefaultButton(true);
                btnGuardar.getStyleClass().add("btn-secondary");
                btnAbrir.getStyleClass().add("btn-secondary");
                acciones.getChildren().addAll(btnImprimir, btnGuardar, btnAbrir, btnMas, resorte, btnCerrar);
            } else if (esPdf) {
                btnGuardar.getStyleClass().add("btn-primary");
                btnGuardar.setDefaultButton(true);
                btnImprimir.getStyleClass().add("btn-secondary");
                btnAbrir.getStyleClass().add("btn-secondary");
                acciones.getChildren().addAll(btnGuardar, btnImprimir, btnAbrir, btnMas, resorte, btnCerrar);
            } else {
                btnAbrir.getStyleClass().add("btn-primary");
                btnAbrir.setDefaultButton(true);
                btnGuardar.getStyleClass().add("btn-secondary");
                acciones.getChildren().addAll(btnAbrir, btnGuardar, btnMas, resorte, btnCerrar);
            }

            raiz = new VBox(0, header, cuerpo, acciones);
            raiz.getStyleClass().add("archivo-listo");
            raiz.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (esPdf && e.isShortcutDown() && e.getCode() == KeyCode.P) { imprimir(); e.consume(); }
                else if (esPdf && e.getCode() == KeyCode.PAGE_DOWN) { irA(actual + 1); e.consume(); }
                else if (esPdf && e.getCode() == KeyCode.PAGE_UP) { irA(actual - 1); e.consume(); }
            });
            AnimationUtils.staggeredFadeInUp(List.of(header, cuerpo, acciones), 260, 60);
        }

        /** Once the window is on screen: the tick draws itself, the sheet and the USBs load. */
        void empezar() {
            AnimationUtils.reproducir(palomita);
            if (esPdf) cargarPdf();
            AppExecutor.submit(() -> {
                List<Usb> usbs = UnidadesUsb.conectadas();
                Platform.runLater(() -> { if (!cerrada) ponerUsb(usbs); });
            });
            if (esPdf) marco.requestFocus();
        }

        void cerrar() {
            cerrada = true;
            HojasDelPdf p;
            synchronized (this) { p = pdf; pdf = null; }
            if (p != null) AppExecutor.submit(p::close);
        }

        int total() { return total; }
        int actual() { return actual; }

        // ── The sheet ─────────────────────────────────────────────

        private void cargarPdf() {
            AppExecutor.submit(() -> {
                try {
                    HojasDelPdf p = HojasDelPdf.abrir(file);
                    int n = p.hojas();
                    double prop = n > 0 ? p.proporcion(0) : 1.294;
                    synchronized (this) {
                        if (cerrada) { p.close(); return; }
                        pdf = p;
                    }
                    Platform.runLater(() -> {
                        if (cerrada) return;
                        total = n;
                        lblDetalle.setText(tipo + " · " + hojas(n) + " · " + NombreDelArchivo.tamano(file.length()));
                        tamanoDelMarco(prop);
                        irA(0);
                    });
                } catch (Exception e) {
                    log.warn("No se pudo leer {} para dibujar su hoja", file, e);
                    Platform.runLater(this::sinHoja);
                }
            });
        }

        /** The PDF couldn't be read here: its icon instead of the sheet; Abrir still works. */
        private void sinHoja() {
            if (cerrada) return;
            FontIcon ico = new FontIcon("mdi2f-file-pdf-box");
            ico.getStyleClass().add("al-hoja-sin");
            marco.getChildren().setAll(ico);
            lblHoja.setText("");
        }

        private void irA(int i) {
            if (total <= 0 || i < 0 || i >= total) return;
            actual = i;
            lblHoja.setText("Hoja " + String.format(Locale.ROOT, "%,d", i + 1) + " de " + String.format(Locale.ROOT, "%,d", total));
            mostrar(btnAntes, total > 1);
            mostrar(btnDespues, total > 1);
            btnAntes.setDisable(i == 0);
            btnDespues.setDisable(i >= total - 1);
            marco.setAccessibleText(lblHoja.getText() + ". Enter la abre en grande.");
            Image ya = hechas.get(i);
            if (ya != null) { poner(ya, false); return; }
            mostrar(cargando, true);
            int px = (int) Math.round(ANCHO_HOJA * Math.max(1.5, escalaDePantalla()));
            AppExecutor.submit(() -> {
                HojasDelPdf p;
                synchronized (this) { p = pdf; }
                if (p == null) return;
                try {
                    double prop = p.proporcion(i);
                    Image img = HojasDelPdf.aFx(p.hoja(i, px));
                    Platform.runLater(() -> {
                        if (cerrada) return;
                        hechas.put(i, img);
                        if (actual == i) {
                            tamanoDelMarco(prop);
                            poner(img, true);
                        }
                    });
                } catch (Exception e) {
                    log.warn("No se pudo dibujar la hoja {} de {}", i + 1, file, e);
                    Platform.runLater(this::sinHoja);
                }
            });
        }

        private void poner(Image img, boolean suave) {
            imagen.setImage(img);
            mostrar(cargando, false);
            if (suave && AnimationUtils.isEnabled()) {
                imagen.setOpacity(0);
                FadeTransition f = new FadeTransition(Duration.millis(180), imagen);
                f.setToValue(1);
                f.play();
            } else {
                imagen.setOpacity(1);
            }
        }

        private void tamanoDelMarco(double proporcion) {
            double alto = Math.min(ALTO_MAXIMO, Math.round(ANCHO_HOJA * proporcion));
            marco.setMinSize(ANCHO_HOJA, alto);
            marco.setPrefSize(ANCHO_HOJA, alto);
            marco.setMaxSize(ANCHO_HOJA, alto);
            // A sheet taller than the frame (an oficio) is drawn to the frame's height.
            imagen.setFitHeight(alto - 2);
            cargando.setMaxSize(ANCHO_HOJA - 2, alto - 2);
        }

        private void teclaEnLaHoja(KeyEvent e) {
            switch (e.getCode()) {
                case LEFT, UP -> { irA(actual - 1); e.consume(); }
                case RIGHT, DOWN -> { irA(actual + 1); e.consume(); }
                case ENTER, SPACE -> { ArchivoUtil.abrir(file, scene); e.consume(); }
                default -> { }
            }
        }

        private static double escalaDePantalla() {
            try {
                return Screen.getPrimary().getOutputScaleX();
            } catch (Exception e) {
                return 1;
            }
        }

        // ── Saving ───────────────────────────────────────────────

        private void guardarComo() {
            FileChooser fc = new FileChooser();
            fc.setTitle("Guardar " + tipo + " como…");
            fc.setInitialFileName(NombreDelArchivo.paraGuardar(file, LocalDate.now()));
            File inicial = carpetaInicial();
            if (inicial != null) fc.setInitialDirectory(inicial);
            String ext = extension();
            String desc = esPdf ? "Archivo PDF" : "Excel".equals(tipo) ? "Libro de Excel" : "Archivo " + tipo;
            if (!ext.isEmpty()) fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(desc, "*." + ext));
            File dest = fc.showSaveDialog(ventana.get());
            if (dest == null) return;
            if (!ext.isEmpty() && !dest.getName().toLowerCase(Locale.ROOT).endsWith("." + ext)) {
                dest = new File(dest.getParentFile(), dest.getName() + "." + ext);
            }
            File destino = dest;
            copiar(destino, "«" + nombreDeCarpeta(destino) + "»", true);
        }

        private void guardarEnUsb(Usb usb) {
            File destino = NombreDelArchivo.libre(usb.raiz().toFile(), NombreDelArchivo.paraGuardar(file, LocalDate.now()));
            copiar(destino, usb.etiqueta(), false);
        }

        private void copiar(File destino, String donde, boolean recordar) {
            AppExecutor.submit(() -> {
                String error = null;
                try {
                    Files.copy(file.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ex) {
                    log.warn("No se pudo guardar {} en {}", file, destino, ex);
                    error = recordar ? "No se pudo guardar el archivo ahí. Prueba en otra carpeta."
                        : "No se pudo guardar en " + donde + ". ¿Sigue conectada?";
                }
                String err = error;
                Platform.runLater(() -> {
                    if (err != null) {
                        avisar(err, null, null, true);
                        if (cerrada) NotificacionUtil.error(scene, err);
                        return;
                    }
                    if (recordar && destino.getParent() != null) PREFS.put(CLAVE_CARPETA, destino.getParent());
                    String texto = "Guardado en " + donde + " como «" + destino.getName() + "».";
                    avisar(texto, "Ver en la carpeta", () -> ArchivoUtil.mostrarEnCarpeta(destino, scene), false);
                    if (cerrada) NotificacionUtil.exito(scene, texto);
                });
            });
        }

        void ponerUsb(List<Usb> usbs) {
            if (usbs.isEmpty()) return;
            Node n;
            if (usbs.size() == 1) {
                Usb u = usbs.get(0);
                Button b = new Button("Guardar en " + u.etiqueta());
                conIcono(b, "mdi2u-usb-flash-drive-outline");
                b.getStyleClass().addAll("btn-secondary", "al-usb");
                b.setOnAction(e -> guardarEnUsb(u));
                n = b;
            } else {
                MenuButton m = new MenuButton("Guardar en la USB");
                m.setGraphic(new FontIcon("mdi2u-usb-flash-drive-outline"));
                m.getStyleClass().addAll("btn-secondary", "al-usb");
                for (Usb u : usbs) {
                    MenuItem it = new MenuItem(u.etiqueta());
                    it.setOnAction(e -> guardarEnUsb(u));
                    m.getItems().add(it);
                }
                n = m;
            }
            lugarUsb.getChildren().setAll(n);
            mostrar(lugarUsb, true);
            AnimationUtils.fadeInUp(n, 220, 0);
        }

        // ── Printing ─────────────────────────────────────────────

        private void imprimir() {
            if (!esPdf) return;
            ImprimirPdf.imprimir(file, titulo, total, ventana.get(),
                bien -> { avisarConIcono("mdi2p-printer", bien); if (cerrada) NotificacionUtil.exito(scene, bien); },
                mal -> { avisar(mal, null, null, true); if (cerrada) NotificacionUtil.error(scene, mal); });
        }

        // ── Small things ─────────────────────────────────────────

        private void copiarRuta() {
            ClipboardContent c = new ClipboardContent();
            c.putString(file.getAbsolutePath());
            Clipboard.getSystemClipboard().setContent(c);
            avisarConIcono("mdi2c-content-copy", "Ruta copiada: pégala con Ctrl+V.");
        }

        private void avisarConIcono(String icono, String texto) {
            avisar(texto, null, null, false);
            icoAviso.setIconLiteral(icono);
        }

        /** The line that says what just happened (saved, printed, couldn't). */
        void avisar(String texto, String liga, Runnable alLiga, boolean error) {
            icoAviso.setIconLiteral(error ? "mdi2a-alert-circle-outline" : "mdi2c-check-circle-outline");
            aviso.getStyleClass().remove("al-aviso-error");
            if (error) aviso.getStyleClass().add("al-aviso-error");
            lblAviso.setText(texto);
            lnkAviso.setText(liga == null ? "" : liga);
            lnkAviso.setOnAction(alLiga == null ? null : e -> alLiga.run());
            mostrar(lnkAviso, liga != null);
            boolean nuevo = !aviso.isVisible();
            mostrar(aviso, true);
            // Once it's saved somewhere, «copia de paso» is no longer the point.
            if (!error && texto.startsWith("Guardado")) mostrar(nota, false);
            if (nuevo) AnimationUtils.fadeInUp(aviso, 200, 0);
        }

        private String extension() {
            String n = file.getName();
            int p = n.lastIndexOf('.');
            return p > 0 ? n.substring(p + 1).toLowerCase(Locale.ROOT) : "";
        }

        private static void conIcono(javafx.scene.control.Labeled b, String icono) {
            b.setGraphic(new FontIcon(icono));
            b.setContentDisplay(ContentDisplay.LEFT);
            b.setMinWidth(Region.USE_PREF_SIZE);
        }

        private static Button iconoChico(String icono, String nombre) {
            Button b = new Button();
            b.setGraphic(new FontIcon(icono));
            b.getStyleClass().addAll("btn-ghost", "al-hoja-flecha");
            b.setAccessibleText(nombre);
            b.setTooltip(new Tooltip(nombre));
            b.setFocusTraversable(false);       // the sheet itself takes ← →
            return b;
        }

        private static void mostrar(Node n, boolean si) {
            n.setVisible(si);
            n.setManaged(si);
        }
    }

    /** The white tick on the guinda square, drawn: the ring, then the tick (like the
     *  logo at login). Returned stopped; with animations off, already drawn. */
    static Timeline palomitaQueSeDibuja(Group g) {
        Circle aro = new Circle(10);
        aro.setFill(Color.TRANSPARENT);
        aro.setStroke(Color.color(1, 1, 1, 0.55));
        aro.setStrokeWidth(2);
        Polyline raya = new Polyline(-4.7, 0.4, -1.5, 3.6, 4.8, -3.0);
        raya.setFill(Color.TRANSPARENT);
        raya.setStroke(Color.WHITE);
        raya.setStrokeWidth(2.4);
        raya.setStrokeLineCap(StrokeLineCap.ROUND);
        raya.setStrokeLineJoin(StrokeLineJoin.ROUND);
        g.getChildren().setAll(aro, raya);
        double largoAro = 2 * Math.PI * 10, largoRaya = 14;
        aro.getStrokeDashArray().setAll(largoAro, largoAro);
        raya.getStrokeDashArray().setAll(largoRaya, largoRaya);
        aro.setStrokeDashOffset(largoAro);
        raya.setStrokeDashOffset(largoRaya);
        return new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(aro.strokeDashOffsetProperty(), largoAro),
                new KeyValue(raya.strokeDashOffsetProperty(), largoRaya)),
            new KeyFrame(Duration.millis(420), new KeyValue(aro.strokeDashOffsetProperty(), 0, Interpolator.EASE_OUT),
                new KeyValue(raya.strokeDashOffsetProperty(), largoRaya)),
            new KeyFrame(Duration.millis(720), new KeyValue(raya.strokeDashOffsetProperty(), 0, Interpolator.EASE_BOTH)));
    }
}
