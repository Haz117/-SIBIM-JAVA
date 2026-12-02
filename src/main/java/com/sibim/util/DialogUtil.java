package com.sibim.util;

import com.sibim.MainApp;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Popup;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Callback;
import javafx.util.Duration;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.prefs.Preferences;

/**
 * Shared utilities for styled dialogs across the application.
 * Eliminates repeated gradient-header, grid-setup, and async-save patterns.
 */
public final class DialogUtil {

    private DialogUtil() {}

    // ── Table cell factories ─────────────────────────────────────────────

    /** Builds a TableCell factory that renders a String column value as a
     *  "cell-badge" pill, colored by {@code cssClassOf(value)} (e.g.
     *  "cell-badge-success"). Shared by every status/type/role column across
     *  the app so the badge cell markup and CSS-class swap logic live in one
     *  place instead of being copy-pasted per controller. */
    public static <S> Callback<TableColumn<S, String>, TableCell<S, String>> badgeCellFactory(
            Function<String, String> cssClassOf) {
        return col -> new TableCell<>() {
            private final Label badge = new Label();
            { badge.getStyleClass().add("cell-badge"); }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null); setText(null);
                if (empty || item == null) return;
                String css = cssClassOf.apply(item);
                if (css == null) { setText(item); return; }
                badge.setText(item);
                badge.getStyleClass().removeIf(c -> c.startsWith("cell-badge-"));
                badge.getStyleClass().add(css);
                setGraphic(badge);
            }
        };
    }

    /** Like {@link #badgeCellFactory} but prepends a small FontIcon to each
     *  badge, making status columns more scannable at a glance. */
    public static <S> Callback<TableColumn<S, String>, TableCell<S, String>> iconBadgeCellFactory(
            Function<String, String> cssClassOf,
            Function<String, String> iconLiteralOf) {
        return col -> new TableCell<>() {
            private final FontIcon fi  = new FontIcon();
            private final Label    txt = new Label();
            private final HBox     box;
            {
                fi.setIconSize(11);
                txt.getStyleClass().add("cell-badge-text");
                box = new HBox(4, fi, txt);
                box.setAlignment(Pos.CENTER);
                box.getStyleClass().add("cell-badge");
                // Pill hugs its content: without this it stretches to the full
                // row height and the label ellipsizes to "…" in narrow columns.
                box.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
                txt.setMinWidth(Region.USE_PREF_SIZE);
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null); setText(null);
                if (empty || item == null) return;
                String css = cssClassOf.apply(item);
                if (css == null) { setText(item); return; }
                txt.setText(item);
                box.getStyleClass().removeIf(c -> c.startsWith("cell-badge-"));
                fi.getStyleClass().removeIf(c -> c.startsWith("cell-badge-icon-"));
                box.getStyleClass().addAll("cell-badge", css);
                fi.setIconLiteral(iconLiteralOf.apply(item));
                fi.getStyleClass().add("cell-badge-icon-" + css.replace("cell-badge-", ""));
                setGraphic(box);
            }
        };
    }

    // ── Dialog creation ──────────────────────────────────────────────────

    /** Create a dialog with CSS applied and OK+Cancel buttons. */
    public static <T> Dialog<T> create(double prefWidth) {
        Dialog<T> dialog = new Dialog<>();
        if (MainApp.getPrimaryStage() != null) dialog.initOwner(MainApp.getPrimaryStage());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(prefWidth);
        applyStylesheet(dialog.getDialogPane());
        return dialog;
    }

    /** Create a button-type dialog (used when result is just OK/Cancel, not a typed value). */
    public static Dialog<ButtonType> createButtonDialog(double prefWidth) {
        Dialog<ButtonType> dialog = new Dialog<>();
        if (MainApp.getPrimaryStage() != null) dialog.initOwner(MainApp.getPrimaryStage());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(prefWidth);
        applyStylesheet(dialog.getDialogPane());
        return dialog;
    }

    /** Set owner + APPLICATION_MODAL on any dialog not created via create()/createButtonDialog(). */
    public static void applyOwner(Dialog<?> d) {
        if (MainApp.getPrimaryStage() != null) d.initOwner(MainApp.getPrimaryStage());
        d.initModality(Modality.APPLICATION_MODAL);
    }

    /** Apply the app stylesheet to any dialog pane. Every dialog builder in the
     *  app calls this, which makes it the one place to also backfill
     *  screen-reader labels for icon-only buttons (see AccessibilityUtils) —
     *  deferred to the pane's sceneProperty so it runs after the caller has
     *  finished adding its buttons/content, right when the dialog is shown. */
    public static void applyStylesheet(DialogPane pane) {
        pane.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(pane);
        anchoSegunTexto(pane, AccessibilityUtils.getTextScaleIndex());
        sinTopeDelTema(pane);
        TextoCompleto.instalar(pane);
        // A Dialog's pane already has its scene when it is created, so hook the
        // things callers add afterwards (buttons, content) instead. The "?" help
        // badges turn into tooltips here too: a scene listener never fired for a
        // dialog, and they were still showing in "Registrar Movimiento".
        Runnable ajustar = () -> {
            AccessibilityUtils.applyAccessibleTextFromTooltips(pane);
            sinTextosCortados(pane);
            TablaRedondeada.instalarTodas(pane);
        };
        pane.getButtonTypes().addListener(
            (javafx.collections.ListChangeListener<ButtonType>) c -> Platform.runLater(ajustar));
        pane.contentProperty().addListener((o, a, b) -> Platform.runLater(ajustar));
        Platform.runLater(ajustar);
    }

    /** The theme caps every dialog at 600 px wide (AtlantaFX's .dialog-pane max-width): a
     *  window that asks for more — Transferir, Completar datos, the resguardo's detail, Cambiar
     *  datos — was squeezed to 600 (17-nov-2026: Transferir cut its second column, Completar
     *  datos stacked its filters and ran its hint under «Cerrar»). One that asks for more gets
     *  the «dialog-ancho» class, whose cap (1400 px, 20-accesibilidad.css) only holds it inside
     *  the screen; the rest keep the theme's. Also for a width set after this call. */
    static void sinTopeDelTema(DialogPane pane) {
        Runnable revisar = () -> {
            boolean ancho = pane.getPrefWidth() > 600;
            if (ancho && !pane.getStyleClass().contains("dialog-ancho")) pane.getStyleClass().add("dialog-ancho");
            else if (!ancho && pane.getProperties().containsKey("sibim.anchoPorPref")) pane.getStyleClass().remove("dialog-ancho");
            if (ancho) pane.getProperties().put("sibim.anchoPorPref", Boolean.TRUE);
        };
        revisar.run();
        pane.prefWidthProperty().addListener((o, a, b) -> revisar.run());
    }

    /** At "Texto: Grande / Extra" a dialog is as much wider as its text is
     *  bigger, so a form keeps the layout it has at "Normal" instead of
     *  pushing labels into their fields; never wider than the screen. Covers
     *  the width set before this call and any set after it. {@code escala} is
     *  the index of {@link AccessibilityUtils#TEXT_SCALE_CLASSES}. */
    static void anchoSegunTexto(DialogPane pane, int escala) {
        if (escala == 0 || pane.getProperties().putIfAbsent("sibim.anchoSegunTexto", Boolean.TRUE) != null) return;
        double factor = EscalaTexto.FACTORES[escala - 1];
        double tope = Screen.getPrimary().getVisualBounds().getWidth() * 0.92;
        // The theme's 600px cap on a dialog grows in 20-accesibilidad.css (the
        // theme's own CSS overrides a maxWidth set here).
        boolean[] propio = { false };
        Runnable ensanchar = () -> {
            double ancho = pane.getPrefWidth();
            if (ancho <= 0) return;   // computed: it already follows its content
            propio[0] = true;
            pane.setPrefWidth(Math.max(ancho, Math.min(ancho * factor, tope)));
            propio[0] = false;
        };
        ensanchar.run();
        pane.prefWidthProperty().addListener((o, antes, ahora) -> { if (!propio[0]) ensanchar.run(); });
    }

    /** Dialog buttons and message text never shrink below their own text:
     *  the button bar squeezed "Continuar en modo demo" into "Continuar en
     *  modo …" and cut the message body short with "…". Runs when the pane
     *  is shown, after the caller added its buttons. */
    static void sinTextosCortados(DialogPane pane) {
        for (ButtonType bt : pane.getButtonTypes()) {
            Node b = pane.lookupButton(bt);
            if (b instanceof Button button) button.setMinWidth(Region.USE_PREF_SIZE);
        }
        if (pane.getContent() instanceof Parent content) {
            for (Node n : content.lookupAll(".dlg-message-body")) {
                if (n instanceof Label l) l.setMinHeight(Region.USE_PREF_SIZE);
            }
        }
        pane.setMinHeight(Region.USE_PREF_SIZE);
        // The window keeps the size it was given before the text grew: without
        // this the full message pushed the buttons ("Continuar", "Salir") out
        // of sight and the dialog could not be answered.
        Scene scene = pane.getScene();
        Window w = scene != null ? scene.getWindow() : null;
        if (w == null) return;
        if (w.isShowing()) { w.sizeToScene(); caberEnPantalla(pane, w); }
        else if (w.getProperties().putIfAbsent("sibim.ajusteAlMostrar", Boolean.TRUE) == null)
            w.addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWN, e -> { w.sizeToScene(); caberEnPantalla(pane, w); });
    }

    /** A dialog taller than the screen gets its height capped and its content
     *  scrolls: "Registrar Movimiento" and other long forms grew past the bottom
     *  of the screen and their buttons were out of reach. Content that can
     *  shrink by itself (a list, a scroll pane) just shrinks; anything else is
     *  wrapped in a scroll pane. Then the window is moved back inside the screen. */
    static void caberEnPantalla(DialogPane pane, Window w) {
        if (w == null || w.getHeight() <= 0) return;
        javafx.geometry.Rectangle2D zona = pantallaDe(w).getVisualBounds();
        double tope = Math.floor(zona.getHeight() * 0.94);
        if (w.getHeight() > tope + 1) {
            double marco = w.getHeight() - pane.getHeight();   // title bar and borders
            double alto = tope - Math.max(0, marco);
            Node content = pane.getContent();
            if (content instanceof Parent p && !(content instanceof ScrollPane)) {
                double resto = pane.getHeight() - content.getLayoutBounds().getHeight();
                if (p.minHeight(pane.getWidth()) + resto > alto) {
                    ScrollPane scroll = new ScrollPane(content);
                    scroll.setFitToWidth(true);
                    scroll.getStyleClass().add("dialog-scroll");
                    pane.setContent(scroll);
                }
            }
            pane.setMinHeight(Region.USE_COMPUTED_SIZE);
            pane.setPrefHeight(alto);
            pane.setMaxHeight(alto);
            w.sizeToScene();
            w.setY(zona.getMinY() + (zona.getHeight() - w.getHeight()) / 2);
        }
        if (w.getY() + w.getHeight() > zona.getMaxY()) w.setY(Math.max(zona.getMinY(), zona.getMaxY() - w.getHeight()));
        if (w.getY() < zona.getMinY()) w.setY(zona.getMinY());
    }

    private static Screen pantallaDe(Window w) {
        var hay = Screen.getScreensForRectangle(w.getX(), w.getY(), Math.max(1, w.getWidth()), Math.max(1, w.getHeight()));
        return hay.isEmpty() ? Screen.getPrimary() : hay.get(0);
    }

    // ── OK button ────────────────────────────────────────────────────────

    /** Color the default OK button with the given hex color.
     *  Uses a disabledProperty listener + inline styles so the button stays
     *  visible regardless of Modena's opacity:0.4 rule for :disabled buttons. */
    public static void styleOkButton(DialogPane pane, String hexColor) {
        styleButton(pane, ButtonType.OK, hexColor);
    }

    /** Same as {@link #styleOkButton} but for any ButtonType, not just OK —
     *  needed for dialogs that use a custom primary action (e.g. "Continuar
     *  en modo demo" instead of a generic OK). */
    public static void styleButton(DialogPane pane, ButtonType type, String hexColor) {
        Node btn = pane.lookupButton(type);
        if (btn == null) return;
        btn.getStyleClass().add("dialog-ok-btn");
        // Active state needs inline style for the dynamic hexColor; disabled state
        // clears inline and falls through to .dialog-ok-btn:disabled in styles.css
        // (which sets opacity:1 to prevent Modena's default 0.4 dimming).
        String activeStyle = "-fx-background-color:" + hexColor + ";-fx-text-fill:white;"
                           + "-fx-font-weight:bold;-fx-padding:8 22;-fx-background-radius:8;"
                           + "-fx-opacity:1;-fx-cursor:hand;";
        Runnable sync = () -> btn.setStyle(btn.isDisabled() ? null : activeStyle);
        sync.run();
        btn.disabledProperty().addListener((obs, o, n) -> sync.run());
    }

    /** Return the OK button node, or null if not found. */
    public static Node getOkButton(DialogPane pane) {
        return pane.lookupButton(ButtonType.OK);
    }

    // ── Gradient header ──────────────────────────────────────────────────

    /**
     * A dialog's content that starts with its {@link #gradientHeader}: the header
     * edge to edge, the rest of {@code contenido} with the padding it was given.
     * The dialog stylesheet sets the content's own padding to 0 so the header can
     * reach the borders, and that won over setPadding: the body touched them too.
     * {@code contenido} keeps the body (adding to it later still works).
     */
    public static VBox conEncabezadoArriba(VBox contenido) {
        Node header = contenido.getChildren().remove(0);
        VBox todo = new VBox(contenido.getSpacing(), header, contenido);
        VBox.setVgrow(contenido, Priority.ALWAYS);
        return todo;
    }

    /** For a dialog whose buttons live in its content: its own bar takes no height. Not shown alone
     *  it still left its band empty under them (the pane measures it even when it isn't managed). */
    public static void sinBarraDeBotones(DialogPane pane) {
        if (!(pane.lookup(".button-bar") instanceof javafx.scene.layout.Region barra)) return;
        barra.setVisible(false);
        barra.setMinHeight(0);
        barra.setPrefHeight(0);
        barra.setMaxHeight(0);
        barra.setPadding(Insets.EMPTY);
    }

    /** Build the standard gradient header used in all app dialogs. */
    public static HBox gradientHeader(String icon, String title, String subtitle,
                                      String color1, String color2) {
        FontIcon iconNode = new FontIcon(icon);
        iconNode.setIconSize(22);
        iconNode.getStyleClass().add("dlg-header-icon");

        StackPane badge = new StackPane(iconNode);
        badge.getStyleClass().add("dlg-header-icon-badge");
        // The dialog's own color lives only here now (see below).
        badge.setStyle("-fx-background-color: linear-gradient(from 0% 0% to 100% 100%,"
            + color1 + "," + color2 + ");");

        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("dlg-header-title");

        Label subLbl = new Label(subtitle);
        subLbl.getStyleClass().add("dlg-header-subtitle");
        subLbl.setWrapText(true);

        VBox text = new VBox(3, titleLbl, subLbl);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);

        HBox header = new HBox(16, badge, text);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(18, 22, 18, 22));
        // Same calm header on every dialog (white, dark title, thin divider). Each
        // dialog used to paint the whole band in its own loud gradient — purple,
        // blue, red — which made the modals look unrelated and heavy.
        header.getStyleClass().add("dlg-header");
        return header;
    }

    /**
     * Appends a small clipboard-copy icon button to an existing gradient header.
     * Clicking it copies {@code value} to the system clipboard and briefly swaps
     * the icon to a checkmark so the user sees confirmation without a toast that
     * would overlap the dialog.
     */
    public static void addCopyButton(HBox header, String value) {
        FontIcon copyIcon  = new FontIcon("mdi2c-content-copy");
        copyIcon.getStyleClass().add("dlg-header-action-icon");
        copyIcon.setIconSize(16);
        Button btn = new Button();
        btn.setGraphic(copyIcon);
        btn.setMinWidth(Button.USE_PREF_SIZE);
        btn.getStyleClass().addAll("btn-ghost", "dlg-copy-folio-btn");
        btn.setTooltip(new Tooltip("Copiar " + value));
        btn.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(value);
            Clipboard.getSystemClipboard().setContent(cc);
            FontIcon ok = new FontIcon("mdi2c-check");
            ok.getStyleClass().add("dlg-header-action-icon");
            ok.setIconSize(16);
            btn.setGraphic(ok);
            PauseTransition reset = new PauseTransition(Duration.millis(1200));
            reset.setOnFinished(ev -> btn.setGraphic(copyIcon));
            reset.play();
        });
        header.getChildren().add(btn);
    }

    /** Builds a message-style dialog (gradient header + wrapped body text) —
     *  a drop-in replacement for a plain {@link Alert}, which renders with a
     *  default JavaFX header (icon + bold text on a flat white background)
     *  that looks jarringly plain next to every other dialog in the app, all
     *  of which use {@link #gradientHeader}. Caller still adds its own
     *  ButtonTypes and, if it wants a colored primary action, calls
     *  {@link #styleButton} afterwards — this only builds the header+body. */
    public static Dialog<ButtonType> styledMessage(String icon, String title, String subtitle,
                                                    String color1, String color2, String body) {
        return styledMessage(icon, title, subtitle, color1, color2, body, null);
    }

    /** Same as {@link #styledMessage(String, String, String, String, String, String)}
     *  but with an explicit owner window — for a message dialog raised from
     *  inside another already-open dialog (e.g. a form-validation warning),
     *  which must be owned by that dialog rather than the primary stage so
     *  modality stacks correctly. */
    public static Dialog<ButtonType> styledMessage(String icon, String title, String subtitle,
                                                    String color1, String color2, String body,
                                                    Window owner) {
        Dialog<ButtonType> dialog = new Dialog<>();
        if (owner != null) dialog.initOwner(owner);
        else if (MainApp.getPrimaryStage() != null) dialog.initOwner(MainApp.getPrimaryStage());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(title);
        dialog.getDialogPane().setPrefWidth(460);
        applyStylesheet(dialog.getDialogPane());

        HBox header = gradientHeader(icon, title, subtitle, color1, color2);

        Label bodyLbl = new Label(body);
        bodyLbl.setWrapText(true);
        bodyLbl.getStyleClass().add("dlg-message-body");
        VBox bodyBox = new VBox(bodyLbl);
        bodyBox.setPadding(new Insets(20, 24, 22, 24));

        dialog.getDialogPane().setContent(new VBox(header, bodyBox));
        return dialog;
    }

    /** Opens a full-size view of a bien's photo — every other place in the
     *  app only ever shows it as a ~40-50px thumbnail, which isn't enough to
     *  actually verify "is this really the camera the inventory says it is"
     *  from a photo. No-ops silently if there's no photo or it fails to
     *  load (thumbnails already handle that case with a placeholder icon;
     *  this is only reachable by clicking one that loaded). */
    public static void showPhotoViewer(String fotoUrl, String titulo) {
        if (fotoUrl == null || fotoUrl.isBlank()) return;
        Image img;
        try {
            // In the background: a photo kept in Storage is a download, and
            // loading it here froze the whole window until it arrived — or,
            // with the connection stalled, until the system gave up on it.
            img = new Image(ImageUtils.uri(fotoUrl), true);
        } catch (Exception e) {
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        applyOwner(dialog);
        dialog.setTitle(titulo != null && !titulo.isBlank() ? titulo : "Foto del bien");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        applyStylesheet(dialog.getDialogPane());

        ImageView iv = new ImageView(img);
        iv.setPreserveRatio(true);
        iv.getStyleClass().add("photo-viewer-image");

        ProgressIndicator cargando = new ProgressIndicator();
        cargando.setMaxSize(44, 44);
        StackPane frame = new StackPane(cargando, iv);
        frame.setMinSize(264, 264);
        frame.setPadding(new Insets(12));
        frame.getStyleClass().add("photo-viewer-frame");

        Runnable mostrar = () -> {
            if (img.isError()) {
                Label aviso = new Label("No se pudo cargar la foto");
                aviso.getStyleClass().add("muted-sm");
                frame.getChildren().setAll(aviso);
                return;
            }
            iv.setFitWidth(Math.min(560, Math.max(img.getWidth(), 240)));
            iv.setFitHeight(Math.min(560, Math.max(img.getHeight(), 240)));
            frame.getChildren().remove(cargando);
            javafx.stage.Window ventana = dialog.getDialogPane().getScene() != null
                ? dialog.getDialogPane().getScene().getWindow() : null;
            if (ventana != null) ventana.sizeToScene();
        };
        if (img.getProgress() >= 1 || img.isError()) mostrar.run();
        else {
            img.progressProperty().addListener((o, a, b) -> { if (b.doubleValue() >= 1) mostrar.run(); });
            img.errorProperty().addListener((o, a, b) -> { if (b) mostrar.run(); });
        }

        dialog.getDialogPane().setContent(frame);
        dialog.showAndWait();
    }

    /**
     * Wraps dialog content in a ScrollPane and caps the DialogPane's height to
     * ~85% of the screen's visual height. Without this, a form with many
     * fields (Actas, Resguardos, Préstamos, etc.) can render taller than the
     * screen — the OS places the window at the top and the OK/Cancel buttons
     * end up below the visible area, behind the taskbar, unreachable.
     */
    public static void setScrollableContent(DialogPane pane, Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("dialog-scroll");
        pane.setContent(scroll);
        double maxH = Screen.getPrimary().getVisualBounds().getHeight() * 0.85;
        pane.setMaxHeight(maxH);
    }

    // ── Form grid ────────────────────────────────────────────────────────

    /** Standard two-column form grid with label column + expanding field column. */
    public static GridPane formGrid(double labelColWidth) {
        GridPane g = new GridPane();
        g.setHgap(12);
        // Row spacing as a top margin on each cell instead of vgap: GridPane adds
        // vgap even for a row whose fields are hidden (e.g. "Área destino" when the
        // movement isn't a transfer), which left big holes in the form.
        g.setVgap(0);
        g.getChildren().addListener((javafx.collections.ListChangeListener<Node>) ch -> {
            while (ch.next()) {
                for (Node n : ch.getAddedSubList()) {
                    Integer r = GridPane.getRowIndex(n);
                    if (r != null && r > 0 && GridPane.getMargin(n) == null)
                        GridPane.setMargin(n, new Insets(12, 0, 0, 0));
                }
            }
        });
        g.setPadding(new Insets(18, 22, 20, 22));
        // labelColWidth is the least the label column takes; a longer label widens it
        // instead of being cut to "Costo de adquisi…". The least lives in an empty
        // node, not in the column: a column minimum let a wide field column squeeze
        // the labels back to it, and the "?" of "Código CONAC" went under its field.
        Region ancho = new Region();
        ancho.setMinWidth(labelColWidth);
        ancho.setPrefWidth(labelColWidth);
        ancho.setMaxHeight(0);
        ancho.setVisible(false);
        g.add(ancho, 0, 0);
        ColumnConstraints c0 = new ColumnConstraints(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE, Double.MAX_VALUE);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c0, c1);
        return g;
    }

    /** Gives a stock JavaFX input dialog (TextInputDialog, ChoiceDialog) the
     *  same header as every other dialog: its title and header text move into
     *  the system header with {@code icon}, instead of the default grey strip. */
    public static void conEncabezado(Dialog<?> dialog, String icon) {
        DialogPane pane = dialog.getDialogPane();
        applyStylesheet(pane);
        String titulo = dialog.getTitle() != null ? dialog.getTitle() : "";
        String detalle = pane.getHeaderText() != null ? pane.getHeaderText() : "";
        pane.setHeaderText(null);
        pane.setGraphic(null);
        pane.setHeader(gradientHeader(icon, titulo, detalle, AppColors.PRIMARY_D, AppColors.INDIGO));
        if (pane.getPrefWidth() < 460) pane.setPrefWidth(460);
        // The stock grid is the pane's ".content", which the stylesheet sets to padding 0
        // (our own dialogs bring their margins): this class gives it its margins back.
        if (pane.getContent() != null) pane.getContent().getStyleClass().add("dialog-input-content");
        Node ok = pane.lookupButton(ButtonType.OK);
        if (ok != null && !ok.getStyleClass().contains("dialog-ok-btn")) ok.getStyleClass().add("dialog-ok-btn");
    }

    /** Bold form field label using the dialog-field-label CSS class. */
    public static Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("dialog-field-label");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    /** Field label with a small `?` badge that shows helpText in a tooltip. */
    public static HBox fieldLabelWithHelp(String text, String helpText) {
        Label badge = new Label("?");
        badge.getStyleClass().add("help-badge");
        Tooltip tip = new Tooltip(helpText);
        tip.setWrapText(true);
        tip.setMaxWidth(270);
        Tooltip.install(badge, tip);
        enableClickToShowTooltip(badge, tip);
        HBox row = new HBox(5, fieldLabel(text), badge);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinWidth(Region.USE_PREF_SIZE);
        badge.setMinWidth(Region.USE_PREF_SIZE);
        return row;
    }

    /** Makes a "?" help icon respond to a click, not just JavaFX's default
     *  ~1s hover delay — users click these expecting instant feedback rather
     *  than hovering and waiting, and on a small icon a hover can easily miss
     *  anyway. Shortens the hover delay too, forces wrapping so long help
     *  text can't run past the window edge, and anchors the popup just below
     *  the icon (not at the raw click point, which can land the tooltip in
     *  an inconsistent spot depending on exactly where inside the icon was
     *  clicked) before auto-hiding it a few seconds later. */
    public static void enableClickToShowTooltip(Node node, Tooltip tip) {
        tip.setShowDelay(Duration.millis(150));
        tip.setWrapText(true);
        if (tip.getMaxWidth() <= 0 || tip.getMaxWidth() == Double.MAX_VALUE) tip.setMaxWidth(280);
        node.setOnMouseClicked(e -> {
            var b = node.localToScreen(node.getBoundsInLocal());
            tip.show(node, b.getMinX(), b.getMaxY() + 6);
            PauseTransition hide = new PauseTransition(Duration.seconds(5));
            hide.setOnFinished(ev -> tip.hide());
            hide.play();
            // Consumed so a badge sitting inside a clickable container (e.g.
            // a whole dashboard stat card wired to navigate on click) shows
            // the tooltip instead of also firing the container's own handler.
            e.consume();
        });
        // Reachable with Tab and opened with Enter/Space too, not only with the mouse.
        AccessibilityUtils.asButton(node, "Ayuda: " + (tip.getText() != null ? tip.getText() : ""));
    }

    /** Same as {@link #enableClickToShowTooltip(Node, Tooltip)} but for a
     *  node whose Tooltip was already attached elsewhere (e.g. via FXML's
     *  &lt;tooltip&gt; element) — reads it back off the control instead of
     *  taking it as a parameter. */
    public static void enableClickToShowTooltip(Control node) {
        Tooltip tip = node.getTooltip();
        if (tip != null) enableClickToShowTooltip(node, tip);
    }

    // ── Column visibility toggle ─────────────────────────────────────────

    private static final Preferences UI_PREFS =
        Preferences.userNodeForPackage(DialogUtil.class);

    /**
     * Adds a right-click context menu on a TableView's header that lets the
     * user show/hide individual columns. Columns passed in {@code alwaysVisible}
     * are omitted from the menu. Visibility choices are persisted in
     * Preferences under {@code prefKeyPrefix.<columnText>} so the layout
     * survives restarts. Call this inside {@code setupTable()} after all
     * columns are configured — the lookup needs the skin, which is resolved
     * lazily via skinProperty().
     */
    private static final String DEFAULT_VISIBLE = "sibim.col.defaultVisible";

    /** A column's visibility as first declared (FXML), before any saved preference. */
    private static boolean defaultVisible(TableColumn<?, ?> col) {
        return (boolean) col.getProperties().getOrDefault(DEFAULT_VISIBLE, Boolean.TRUE);
    }

    public static void setupColumnVisibilityMenu(String prefKeyPrefix,
            TableView<?> table, List<? extends TableColumn<?, ?>> alwaysVisible) {
        table.skinProperty().addListener((obs, old, skin) -> {
            if (skin == null) return;
            Platform.runLater(() -> {
                Node headerBg = table.lookup(".column-header-background");
                if (headerBg == null) return;

                ContextMenu menu = new ContextMenu();
                Label hint = new Label("Columnas visibles  (clic derecho en encabezado)");
                hint.getStyleClass().addAll("muted-sm");
                hint.setPadding(new Insets(4, 10, 2, 10));
                CustomMenuItem hintItem = new CustomMenuItem(hint, false);
                menu.getItems().addAll(hintItem, new SeparatorMenuItem());

                java.util.List<TableColumn<?, ?>> toggleable = new java.util.ArrayList<>();
                for (TableColumn<?, ?> col : table.getColumns()) {
                    if (alwaysVisible.contains(col) || col.getText() == null || col.getText().isBlank())
                        continue;
                    String prefKey = prefKeyPrefix + "." + col.getText();
                    // Default = what the FXML declares (e.g. Mín./Máx. start hidden),
                    // not "everything visible".
                    boolean porDefecto = col.isVisible();
                    col.getProperties().put(DEFAULT_VISIBLE, porDefecto);
                    col.setVisible(UI_PREFS.getBoolean(prefKey, porDefecto));
                    CheckMenuItem item = new CheckMenuItem(col.getText());
                    item.setSelected(col.isVisible());
                    col.visibleProperty().addListener((o, ov, nv) -> item.setSelected(nv));
                    item.selectedProperty().addListener((o, ov, nv) -> {
                        col.setVisible(nv);
                        UI_PREFS.putBoolean(prefKey, nv);
                    });
                    menu.getItems().add(item);
                    toggleable.add(col);
                }

                menu.getItems().add(new SeparatorMenuItem());
                MenuItem resetItem = new MenuItem("Restaurar columnas predeterminadas");
                resetItem.setGraphic(new FontIcon("mdi2r-refresh"));
                resetItem.setOnAction(e -> {
                    for (TableColumn<?, ?> col : toggleable) {
                        String prefKey = prefKeyPrefix + "." + col.getText();
                        col.setVisible(defaultVisible(col));
                        UI_PREFS.remove(prefKey);
                    }
                });
                menu.getItems().add(resetItem);

                headerBg.setOnContextMenuRequested(e -> {
                    menu.show(headerBg, e.getScreenX(), e.getScreenY());
                    e.consume();
                });
            });
        });
    }

    // ── Collapsible section ─────────────────────────────────────────────

    /**
     * Wires {@code toggle} to show/hide {@code content} (a filter bar, most
     * likely) — list pages with many filter controls (Bienes, Movimientos)
     * eat a lot of vertical space that could go to the table instead, so
     * this lets the user collapse them out of the way. State is remembered
     * across restarts under {@code prefKey} (unique per page).
     */
    public static void makeCollapsible(String prefKey, Button toggle, Region content) {
        makeCollapsible(prefKey, toggle, content, "Mostrar filtros", "Ocultar filtros");
    }

    /** @param plegadoEnPantallaBaja a filter bar that also starts folded on a low screen,
     *                               until the user chooses */
    public static void makeCollapsible(String prefKey, Button toggle, Region content, boolean plegadoEnPantallaBaja) {
        boolean collapsed = UI_PREFS.getBoolean(prefKey, plegadoEnPantallaBaja && pantallaBaja());
        applyCollapsed(toggle, content, collapsed, "Mostrar filtros", "Ocultar filtros");
        toggle.setOnAction(e -> {
            boolean wasExpanded = content.isVisible();
            applyCollapsed(toggle, content, wasExpanded, "Mostrar filtros", "Ocultar filtros");
            UI_PREFS.putBoolean(prefKey, wasExpanded);
        });
    }

    /** Same as {@link #makeCollapsible(String, Button, Region)} but with
     *  custom show/hide labels — for sections that aren't a filter bar
     *  (e.g. a summary/stats block on a dashboard-like page). */
    public static void makeCollapsible(String prefKey, Button toggle, Region content, String showLabel, String hideLabel) {
        // Summary blocks start folded on a low screen (a 1366x768 laptop left the
        // table 3 rows); once the user toggles one, their choice is what counts.
        boolean resumen = !"Mostrar filtros".equals(showLabel);
        boolean collapsed = UI_PREFS.getBoolean(prefKey, resumen && pantallaBaja());
        applyCollapsed(toggle, content, collapsed, showLabel, hideLabel);
        toggle.setOnAction(e -> {
            boolean wasExpanded = content.isVisible();
            applyCollapsed(toggle, content, wasExpanded, showLabel, hideLabel);
            UI_PREFS.putBoolean(prefKey, wasExpanded);
        });
    }

    private static boolean pantallaBaja() {
        try {
            javafx.stage.Stage ventana = MainApp.getPrimaryStage();
            double alto = ventana != null && ventana.getHeight() > 0 ? ventana.getHeight()
                : javafx.stage.Screen.getPrimary().getVisualBounds().getHeight();
            return alto < 800;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void applyCollapsed(Button toggle, Region content, boolean collapsed, String showLabel, String hideLabel) {
        content.setVisible(!collapsed);
        content.setManaged(!collapsed);
        toggle.setText(collapsed ? showLabel : hideLabel);
        FontIcon icon = new FontIcon(collapsed ? "mdi2c-chevron-down" : "mdi2c-chevron-up");
        icon.getStyleClass().add("btn-icon");
        toggle.setGraphic(icon);
    }

    // ── ComboBox ─────────────────────────────────────────────────────────

    /**
     * Turns a plain (non-editable) ComboBox into a type-to-filter picker —
     * scrolling a dropdown of hundreds/thousands of items (e.g. every
     * product in inventory) to find one by eye doesn't scale, this lets the
     * user just type part of the name/code. {@code toText} must be the same
     * function used by the combo's StringConverter, so what's shown while
     * filtering matches what's shown once an item is picked.
     */
    /** How wide a filter's list may get when its field is narrower. */
    private static final double ANCHO_DE_LISTA = 350;

    /** An option of a list that opens under {@code combo}: the field's width or, in a narrow one,
     *  what it says. The áreas filter (200 px) read «Despacho de Preside...», «Comunicación
     *  Social ...», «Oficialía del Registro ...» (30-nov-2026). */
    public static double anchoDeOpcion(ComboBox<?> combo, double natural) {
        return Math.max(combo.getWidth() - 24, Math.min(natural, ANCHO_DE_LISTA * EscalaTexto.factorActual()));
    }

    public static <T> void makeFilterable(ComboBox<T> combo, java.util.List<T> allItems, Function<T, String> toText) {
        combo.setEditable(true);
        combo.setItems(FXCollections.observableArrayList(allItems));
        combo.setVisibleRowCount(9);
        // The list is as wide as the field, and in a narrow field as its longest option up to
        // ANCHO_DE_LISTA: one very long name used to stretch it across the whole screen. What is
        // longer still ends in "…".
        if (combo.getCellFactory() == null) {
            combo.setCellFactory(lv -> {
                ListCell<T> celda = new ListCell<>() {
                    @Override protected void updateItem(T item, boolean empty) {
                        super.updateItem(item, empty);
                        setText(empty || item == null ? null : toText.apply(item));
                    }
                    @Override protected double computePrefWidth(double alto) {
                        return anchoDeOpcion(combo, super.computePrefWidth(alto));
                    }
                };
                celda.setTextOverrun(OverrunStyle.ELLIPSIS);
                return celda;
            });
        }
        Label vacio = new Label();
        vacio.getStyleClass().add("muted-sm");
        vacio.setPadding(new Insets(10));
        combo.setPlaceholder(vacio);
        // Said when the list opens: a filter's options often arrive after it is set up.
        Runnable textoVacio = () -> vacio.setText(allItems.isEmpty()
            ? "No hay registros cargados (¿sin conexión?)" : "Ningún resultado coincide con lo escrito");
        textoVacio.run();
        combo.showingProperty().addListener((o, antes, ahora) -> { if (ahora) textoVacio.run(); });
        // A click in the field always opens the list. Opening only when the field
        // GAINED focus meant that, in a dialog where it already had focus, clicking
        // it did nothing — it looked like an empty, dead picker.
        combo.getEditor().addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> {
            if (!combo.isShowing()) {
                String text = combo.getEditor().getText();
                T selected = combo.getValue();
                boolean filtrando = text != null && !text.isBlank()
                    && (selected == null || !toText.apply(selected).equals(text));
                if (!filtrando) combo.setItems(FXCollections.observableArrayList(allItems));
                combo.show();
            }
        });
        // Distinguishes the user typing from this method's own programmatic
        // edits to the editor text (e.g. restoring the label after a pick) —
        // without it, that restore would re-trigger the filter and fight itself.
        boolean[] guard = { false };
        java.util.concurrent.atomic.AtomicReference<T> lastSelection =
            new java.util.concurrent.atomic.AtomicReference<>();
        combo.getEditor().textProperty().addListener((obs, old, text) -> {
            if (guard[0]) return;
            // The skin turns the empty field from null into "" when the dialog
            // shows: that is not a search, and it opened the list on its own.
            if ((old == null || old.isEmpty()) && (text == null || text.isEmpty())) return;
            T selected = combo.getValue();
            if (selected != null && toText.apply(selected).equals(text)) return;
            if (selected != null) lastSelection.set(null);
            // Once the key press that changed the text is over: replacing the items in
            // the middle of it made the combo rewrite the field while the field was
            // still deleting over its old text — Backspace after picking an item threw
            // "The start must be <= the end" (reported by a PC on 26-oct-2026).
            Platform.runLater(() -> {
                TextField editor = combo.getEditor();
                String actual = editor.getText();
                T elegido = combo.getValue();
                if (elegido != null && toText.apply(elegido).equals(actual)) return;
                if (elegido != null) {
                    // Editing a picked item lets go of it — the new items would anyway —
                    // but the value listener empties the field, so what was typed goes back.
                    int caret = editor.getCaretPosition();
                    combo.setValue(null);
                    guard[0] = true;
                    editor.setText(actual);
                    editor.positionCaret(Math.min(caret, actual.length()));
                    guard[0] = false;
                }
                combo.setItems(FXCollections.observableArrayList(coincidencias(allItems, toText, actual)));
                // Stays open even with no match: the "ningún resultado" note is the answer,
                // a list that just vanishes looks like a broken search. Only for someone
                // typing in it: text a form puts there by itself doesn't open the list.
                Node dueno = combo.getScene() != null ? combo.getScene().getFocusOwner() : null;
                if (dueno == editor || dueno == combo) combo.show();
            });
        });
        // With the list open, the window redirects every key press to the popup's
        // list, and a list treats the space bar as "pick the highlighted row": typing
        // a second word replaced the whole text with the first result. The list is
        // told to ignore the space bar; the field still receives the character.
        Runnable sinEspacioEnLaLista = () -> {
            if (combo.getSkin() instanceof javafx.scene.control.skin.ComboBoxListViewSkin<?> skin
                    && skin.getPopupContent() instanceof ListView<?> lista
                    && lista.getProperties().putIfAbsent("sibim.sinEspacio", Boolean.TRUE) == null) {
                lista.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
                    if (e.getCode() == javafx.scene.input.KeyCode.SPACE) e.consume();
                });
            }
        };
        sinEspacioEnLaLista.run();
        combo.skinProperty().addListener((obs, antes, ahora) -> sinEspacioEnLaLista.run());
        combo.showingProperty().addListener((obs, antes, ahora) -> sinEspacioEnLaLista.run());
        // Enter picks the first match, so "type a few letters, Enter" is enough.
        combo.getEditor().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != javafx.scene.input.KeyCode.ENTER) return;
            String text = combo.getEditor().getText();
            T selected = combo.getValue();
            boolean pendiente = text != null && !text.isBlank()
                && (selected == null || !toText.apply(selected).equals(text));
            if (!pendiente) return;
            if (!combo.getItems().isEmpty()) {
                T primero = combo.getSelectionModel().getSelectedItem() != null
                    && combo.getItems().contains(combo.getSelectionModel().getSelectedItem())
                    ? combo.getSelectionModel().getSelectedItem() : combo.getItems().get(0);
                combo.setValue(primero);
                combo.hide();
            }
            e.consume();   // never let a half-typed search trigger the dialog's default button
        });
        combo.valueProperty().addListener((obs, old, val) -> {
            if (val != null) {
                lastSelection.set(val);
            } else if (lastSelection.get() != null
                    && toText.apply(lastSelection.get()).equals(combo.getEditor().getText())) {
                guard[0] = true;
                combo.setValue(lastSelection.get());
                guard[0] = false;
                return;
            }
            guard[0] = true;
            combo.getEditor().setText(val == null ? "" : toText.apply(val));
            combo.getEditor().positionCaret(combo.getEditor().getText().length());
            guard[0] = false;
        });
        combo.getEditor().focusedProperty().addListener((obs, was, is) -> {
            if (is) {
                // Clicking straight into the field (not the dropdown arrow)
                // must open the list immediately — otherwise it looks like a
                // dead text field instead of a searchable picker until
                // the user already knows to start typing.
                combo.setItems(FXCollections.observableArrayList(allItems));
                if (!combo.getItems().isEmpty()) combo.show();
                return;
            }
            // Losing focus without picking an item from the filtered list
            // leaves stale typed text that doesn't match any product — snap
            // back to whatever was actually selected (or blank) instead of
            // leaving that dangling text in the field.
            // Do not replace the items here. JavaFX may clear the selected
            // value while replacing items during the same focus event.
            Platform.runLater(() -> {
                T selected = combo.getValue();
                String expected = selected == null ? "" : toText.apply(selected);
                if (!expected.equals(combo.getEditor().getText())) {
                    guard[0] = true;
                    combo.getEditor().setText(expected);
                    guard[0] = false;
                }
            });
        });
    }

    /** What the user typed against every item: each word must appear (in any
     *  order), ignoring case and accents — "camara dahua" finds "Cámara
     *  videovigilancia PTZ Dahua". Items that start with the text come first. */
    public static <T> java.util.List<T> coincidencias(java.util.List<T> items, Function<T, String> toText, String texto) {
        String q = sinAcentos(texto);
        if (q.isBlank()) return items;
        String[] palabras = q.trim().split("\\s+");
        java.util.List<T> empiezan = new java.util.ArrayList<>(), contienen = new java.util.ArrayList<>();
        for (T item : items) {
            String t = sinAcentos(toText.apply(item));
            boolean todas = true;
            for (String palabra : palabras) if (!t.contains(palabra)) { todas = false; break; }
            if (!todas) continue;
            (t.startsWith(palabras[0]) ? empiezan : contienen).add(item);
        }
        empiezan.addAll(contienen);
        return empiezan;
    }

    /** One text against what was typed, as {@link #coincidencias} does: every word, without
     *  accents or case. For lists filtered with a predicate (Bajas, Actas). */
    public static boolean coincide(String texto, String consulta) {
        String q = sinAcentos(consulta);
        if (q.isBlank()) return true;
        String t = sinAcentos(texto);
        for (String palabra : q.trim().split("\\s+")) if (!t.contains(palabra)) return false;
        return true;
    }

    private static String sinAcentos(String s) {
        if (s == null) return "";
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").toLowerCase();
    }

    /** A type-to-filter picker over a fixed list of names (e.g. the áreas):
     *  only a name from the list can end up selected, never free text. */
    public static void makeFilterable(ComboBox<String> combo, java.util.List<String> nombres) {
        combo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String s) { return s == null ? "" : s; }
            @Override public String fromString(String s) {
                if (s == null) return null;
                String buscado = s.trim();
                return nombres.stream().filter(n -> n.equalsIgnoreCase(buscado)).findFirst().orElse(null);
            }
        });
        makeFilterable(combo, nombres, s -> s == null ? "" : s);
    }

    // ── Spinner ──────────────────────────────────────────────────────────por areas

    /**
     * Works around a known JavaFX bug (JDK-8150946): an editable Spinner does not
     * commit its editor text unless Enter or the arrow buttons are used. This commits
     * the typed value when the spinner loses focus (e.g. clicking a dialog's OK button).
     */
    public static void commitOnFocusLoss(Spinner<Integer> spinner) {
        spinner.focusedProperty().addListener((obs, wasFocused, isNowFocused) -> {
            if (!isNowFocused) commitSpinner(spinner);
        });
    }

    /** Force-commits the spinner's editor text into its value factory right now. */
    public static void commitSpinner(Spinner<Integer> spinner) {
        var vf = spinner.getValueFactory();
        if (vf == null) return;
        try {
            Integer value = vf.getConverter().fromString(spinner.getEditor().getText());
            if (value != null) vf.setValue(value);
        } catch (NumberFormatException ignored) {}
    }

    // ── Async pattern ────────────────────────────────────────────────────

    /** Runnable variant that allows checked exceptions — usable as a lambda. */
    @FunctionalInterface
    public interface CheckedRunnable {
        void run() throws Exception;
    }

    /**
     * Run a background task and deliver success/failure back on the FX thread.
     * Accepts checked-exception-throwing lambdas (e.g. repository calls).
     */
    public static void runAsync(CheckedRunnable background, Runnable onSuccess, Consumer<Exception> onError) {
        AppExecutor.submit(() -> {
            try {
                background.run();
                if (onSuccess != null) Platform.runLater(onSuccess);
            } catch (Exception ex) {
                if (onError != null) Platform.runLater(() -> onError.accept(ex));
            } catch (Error err) {
                reportarError(err, onError);
            }
        });
    }

    /** An Error (out of memory on a large export, a class missing from the
     *  build) is not an Exception: without this the task just died, and the
     *  screen that started it stayed on "Guardando…" with nothing in the log. */
    private static void reportarError(Error err, Consumer<Exception> onError) {
        org.slf4j.LoggerFactory.getLogger(DialogUtil.class).error("Una tarea en segundo plano falló", err);
        if (onError != null) Platform.runLater(() -> onError.accept(new RuntimeException(err)));
    }

    /** Async with a typed result returned from the background thread. */
    public static <R> void runAsync(java.util.concurrent.Callable<R> task,
                                    Consumer<R> onSuccess, Consumer<Exception> onError) {
        AppExecutor.submit(() -> {
            try {
                R result = task.call();
                if (onSuccess != null) Platform.runLater(() -> onSuccess.accept(result));
            } catch (Exception ex) {
                if (onError != null) Platform.runLater(() -> onError.accept(ex));
            } catch (Error err) {
                reportarError(err, onError);
            }
        });
    }

    /**
     * Wraps {@link #runAsync(java.util.concurrent.Callable, Consumer, Consumer)} with the
     * show-spinner / hide-spinner / log-and-toast-on-error boilerplate that was duplicated
     * nearly identically across the loadData() of Actas/Resguardos/Prestamos (and is a
     * reasonable template for any future "load a list into a table" screen with an inline
     * ProgressIndicator, as opposed to {@link #runAsyncWithProgress} which pops its own toast).
     */
    public static <R> void loadAsync(ProgressIndicator spinner, Scene scene,
            java.util.concurrent.Callable<R> task, Consumer<R> onSuccess, String errorMsg, Logger log) {
        if (spinner != null) { spinner.setVisible(true); spinner.setManaged(true); }
        runAsync(task,
            result -> {
                onSuccess.accept(result);
                if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
            },
            ex -> {
                log.error(errorMsg, ex);
                if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
                NotificacionUtil.error(scene, errorMsg);
            });
    }

    /** Same as {@link #runAsync(java.util.concurrent.Callable, Consumer, Consumer)} but shows a
     *  non-dismissable "working…" toast while the task runs. Use for exports and other
     *  operations that can take a noticeable moment so the user knows something is happening. */
    public static <R> void runAsyncWithProgress(Scene scene, String mensaje,
            java.util.concurrent.Callable<R> task,
            Consumer<R> onSuccess, Consumer<Exception> onError) {
        runAsyncWithProgress(scene, mensaje, (TareaConAvance<R>) avance -> task.call(), onSuccess, onError);
    }

    /** A long task that reports how far it is (0..1), e.g. a download. */
    @FunctionalInterface
    public interface TareaConAvance<R> {
        R call(java.util.function.DoubleConsumer avance) throws Exception;
    }

    /** Like {@link #runAsyncWithProgress(Scene, String, java.util.concurrent.Callable, Consumer, Consumer)}
     *  but the toast shows the percentage the task reports. */
    public static <R> void runAsyncWithProgress(Scene scene, String mensaje,
            TareaConAvance<R> task,
            Consumer<R> onSuccess, Consumer<Exception> onError) {
        Window owner = scene == null ? null : scene.getWindow();

        ProgressIndicator spinner = new ProgressIndicator(-1);
        spinner.setPrefSize(18, 18);
        spinner.setMaxSize(18, 18);
        spinner.getStyleClass().add("toast-spinner");

        Label lbl = new Label(mensaje);
        lbl.getStyleClass().add("toast-msg");
        HBox.setHgrow(lbl, Priority.ALWAYS);

        HBox box = new HBox(12, spinner, lbl);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(13, 18, 13, 16));
        box.getStyleClass().addAll("toast-box", "toast-info");

        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);
        box.setOpacity(0);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);

        if (owner != null) {
            double x = owner.getX() + (owner.getWidth() - 500) / 2.0;
            double y = owner.getY() + 22;
            popup.show(owner, x, y);
            FadeTransition ft = new FadeTransition(AnimationUtils.duracion(180), box);
            ft.setToValue(1); ft.play();
        }

        AppExecutor.submit(() -> {
            R result = null;
            Exception error = null;
            // Every caller only shows a generic toast, so the cause has to be
            // logged here or it is lost; an Error (e.g. a class missing from
            // the build) would otherwise leave the "working…" toast up forever.
            int[] ultimo = { -1 };
            java.util.function.DoubleConsumer avance = p -> {
                int pct = (int) Math.round(Math.max(0, Math.min(1, p)) * 100);
                if (pct == ultimo[0]) return;
                ultimo[0] = pct;
                Platform.runLater(() -> {
                    spinner.setProgress(pct / 100.0);
                    lbl.setText(mensaje + " " + pct + "%");
                });
            };
            try { result = task.call(avance); }
            catch (Exception ex) { error = ex; }
            catch (Error err) { error = new RuntimeException(err); }
            if (error != null)
                org.slf4j.LoggerFactory.getLogger(DialogUtil.class).warn("Falló: {}", mensaje, error);
            final R finalResult = result;
            final Exception finalError = error;
            Platform.runLater(() -> {
                FadeTransition ft = new FadeTransition(AnimationUtils.duracion(160), box);
                ft.setToValue(0);
                ft.setOnFinished(e -> popup.hide());
                ft.play();
                if (finalError == null && onSuccess != null) onSuccess.accept(finalResult);
                if (finalError != null && onError   != null) onError.accept(finalError);
            });
        });
    }

    // ── Export result dialog ─────────────────────────────────────────────

    /** Shows a "file generated" dialog with Abrir/Guardar como.../Carpeta/Copiar ruta/Imprimir
     *  actions for a just-exported report file. Shared by every screen that
     *  exports a PDF/Excel/CSV (Reportes, Depreciación) so this ~80-line
     *  dialog isn't duplicated per controller. For PDFs the file is auto-opened
     *  in the system viewer and "Guardar como..." becomes the primary action. */
    public static void showExportResultDialog(Scene scene, File file) {
        Dialog<ButtonType> dialog = new Dialog<>();
        applyOwner(dialog);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(560);
        applyStylesheet(dialog.getDialogPane());

        if (file == null || !file.exists()) {
            NotificacionUtil.error(scene, "El archivo no pudo generarse. Intenta de nuevo.");
            return;
        }

        String name  = file.getName();
        String ext   = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toUpperCase() : "";

        // PDFs open as a preview right away (in the background; a failure says so).
        if ("PDF".equals(ext)) ArchivoUtil.abrir(file, scene);

        HBox header;
        if ("PDF".equals(ext)) {
            header = gradientHeader("mdi2c-check-circle-outline", "PDF generado",
                "Se abre en tu visor de PDF. Desde aquí puedes guardarlo, imprimirlo o volver a abrirlo.",
                AppColors.SUCCESS_D, AppColors.SUCCESS_DD);
        } else {
            header = gradientHeader("mdi2c-check-circle-outline", "Reporte generado",
                "El archivo fue exportado exitosamente.", AppColors.SUCCESS_D, AppColors.SUCCESS_DD);
        }

        long   bytes = file.length();
        String size  = bytes < 1024 ? bytes + " B"
            : bytes < 1024 * 1024 ? (bytes / 1024) + " KB"
            : String.format("%.1f MB", bytes / (1024.0 * 1024));

        FontIcon iconLbl = new FontIcon("PDF".equals(ext) ? "mdi2f-file-pdf-box"
            : "XLSX".equals(ext) ? "mdi2f-file-excel-outline" : "mdi2f-file-delimited-outline");
        iconLbl.setIconSize(22);
        Label nameLbl  = new Label(name);
        nameLbl.getStyleClass().add("dlg-detail-value");
        nameLbl.setWrapText(true);
        Label sizeLbl  = new Label(size + " · " + file.getParent());
        sizeLbl.getStyleClass().add("muted-sm");
        sizeLbl.setWrapText(true);

        VBox info = new VBox(3, nameLbl, sizeLbl);
        HBox.setHgrow(info, Priority.ALWAYS);
        HBox fileCard = new HBox(14, iconLbl, info);
        fileCard.setAlignment(Pos.CENTER_LEFT);
        fileCard.setPadding(new Insets(14, 18, 14, 18));
        fileCard.getStyleClass().add("dlg-detail-header");

        Button btnAbrir   = new Button("Abrir");
        Button btnCarpeta = new Button("Carpeta");
        Button btnCopiar  = new Button("Copiar ruta");
        Button btnImpr    = new Button("Imprimir");
        Button btnGuardar = new Button("Guardar como…");
        btnAbrir.setGraphic(new FontIcon("mdi2f-folder-open-outline"));
        btnCarpeta.setGraphic(new FontIcon("mdi2f-folder-outline"));
        btnCopiar.setGraphic(new FontIcon("mdi2c-content-copy"));
        btnImpr.setGraphic(new FontIcon("mdi2p-printer"));
        btnGuardar.setGraphic(new FontIcon("mdi2c-content-save-outline"));
        btnAbrir.setContentDisplay(ContentDisplay.LEFT);
        btnCarpeta.setContentDisplay(ContentDisplay.LEFT);
        btnCopiar.setContentDisplay(ContentDisplay.LEFT);
        btnImpr.setContentDisplay(ContentDisplay.LEFT);
        btnGuardar.setContentDisplay(ContentDisplay.LEFT);

        // For PDFs: "Guardar como..." is primary, "Abrir" is secondary
        // For non-PDFs: "Abrir" is primary, "Guardar como..." is secondary
        if ("PDF".equals(ext)) {
            btnGuardar.getStyleClass().add("btn-primary");
            btnAbrir.getStyleClass().add("btn-secondary");
        } else {
            btnAbrir.getStyleClass().add("btn-primary");
            btnGuardar.getStyleClass().add("btn-secondary");
        }
        btnCarpeta.getStyleClass().add("btn-secondary");
        btnCopiar.getStyleClass().add("btn-secondary");
        btnImpr.getStyleClass().add("btn-secondary");
        btnImpr.setVisible("PDF".equals(ext));
        btnImpr.setManaged("PDF".equals(ext));

        btnAbrir.setOnAction(e -> ArchivoUtil.abrir(file, scene));
        btnCarpeta.setOnAction(e -> ArchivoUtil.mostrarEnCarpeta(file, scene));
        btnCopiar.setOnAction(e -> {
            var content = new ClipboardContent();
            content.putString(file.getAbsolutePath());
            Clipboard.getSystemClipboard().setContent(content);
            NotificacionUtil.info(scene, "Ruta copiada al portapapeles");
        });
        btnImpr.setOnAction(e -> ArchivoUtil.imprimir(file, scene));
        btnGuardar.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Guardar " + ext + " como…");
            fc.setInitialFileName(name);
            String filterDesc = "PDF".equals(ext) ? "Archivo PDF" : "XLSX".equals(ext) ? "Libro de Excel" : "Archivo CSV";
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(filterDesc, "*." + ext.toLowerCase()));
            Window w = dialog.getDialogPane().getScene() != null ? dialog.getDialogPane().getScene().getWindow() : null;
            File dest = fc.showSaveDialog(w);
            if (dest != null) {
                try {
                    java.nio.file.Files.copy(file.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    NotificacionUtil.info(scene, "Archivo guardado: " + dest.getName());
                } catch (Exception ex) {
                    NotificacionUtil.error(scene, "No se pudo guardar el archivo");
                }
            }
        });

        // A FlowPane wraps to a second line instead of squeezing the labels
        // into "Guarda…" / "…" when the buttons don't fit.
        javafx.scene.layout.FlowPane actions = new javafx.scene.layout.FlowPane(8, 8);
        if ("PDF".equals(ext)) actions.getChildren().addAll(btnGuardar, btnImpr, btnAbrir, btnCarpeta, btnCopiar);
        else                   actions.getChildren().addAll(btnAbrir, btnGuardar, btnCarpeta, btnCopiar);
        for (var n : actions.getChildren()) ((Button) n).setMinWidth(Region.USE_PREF_SIZE);
        actions.setPadding(new Insets(10, 18, 8, 18));
        actions.setAlignment(Pos.CENTER_LEFT);

        AnimationUtils.staggeredFadeInUp(java.util.List.of(header, fileCard, actions), 260, 60);
        dialog.getDialogPane().setContent(new VBox(0, header, fileCard, actions));
        dialog.showAndWait();
    }

    // ── Table UX utilities ───────────────────────────────────────────────

    /** Cell factory that bolds + colors the substring matching the live search
     *  query.  {@code queryGetter} is called on every cell render, so it should
     *  just return the current field value (e.g. {@code () -> searchField.getText()}).
     *  Falls back to plain text when the query is blank or yields no match. */
    public static <T> Callback<TableColumn<T, String>, TableCell<T, String>> highlightCellFactory(
            java.util.function.Supplier<String> queryGetter) {
        return col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setGraphic(null); return; }
                String q = queryGetter.get();
                if (q == null || q.isBlank()) { setText(item); setGraphic(null); return; }
                int idx = item.toLowerCase().indexOf(q.toLowerCase());
                if (idx < 0) { setText(item); setGraphic(null); return; }
                Text pre = new Text(item.substring(0, idx));
                Text hl  = new Text(item.substring(idx, idx + q.length()));
                hl.getStyleClass().add("search-highlight");
                Text suf = new Text(item.substring(idx + q.length()));
                setGraphic(new TextFlow(pre, hl, suf));
                setText(null);
            }
        };
    }

    /** Saves and restores the sort column + direction for {@code table} using
     *  {@code prefs} with keys {@code keyPrefix + ".sortIdx"} and
     *  {@code keyPrefix + ".sortDir"}.  Call once after all columns are added. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void persistTableSort(TableView<?> table, Preferences prefs, String keyPrefix) {
        // Restore
        int savedIdx = prefs.getInt(keyPrefix + ".sortIdx", -1);
        if (savedIdx >= 0 && savedIdx < table.getColumns().size()) {
            TableColumn col = table.getColumns().get(savedIdx);
            col.setSortType("DESC".equals(prefs.get(keyPrefix + ".sortDir", "ASC"))
                ? TableColumn.SortType.DESCENDING : TableColumn.SortType.ASCENDING);
            ((TableView) table).getSortOrder().setAll(col);
        }
        // Persist on change
        table.getSortOrder().addListener((ListChangeListener) c -> {
            if (table.getSortOrder().isEmpty()) {
                prefs.remove(keyPrefix + ".sortIdx");
                prefs.remove(keyPrefix + ".sortDir");
            } else {
                TableColumn col = (TableColumn) table.getSortOrder().get(0);
                prefs.putInt(keyPrefix + ".sortIdx", table.getColumns().indexOf(col));
                prefs.put(keyPrefix + ".sortDir",
                    col.getSortType() == TableColumn.SortType.DESCENDING ? "DESC" : "ASC");
            }
        });
    }

    /** Wires {@code btnReset} to put every column in {@code table} back the
     *  way it started: visible, original width, original order, no sort —
     *  for tables with the built-in column-visibility menu
     *  (tableMenuButtonVisible="true"), where a user who hides a few columns
     *  via that checkbox list has no way to remember or undo which ones,
     *  short of restarting the app. Must be called BEFORE
     *  {@link #persistColumnWidths} / {@link #persistTableSort} on the same
     *  table, so the widths captured here are the FXML-authored defaults,
     *  not whatever a previous session had already restored from prefs.
     *  {@code prefs}/{@code keyPrefix} may be null when this table doesn't
     *  persist width/sort — visibility and order still get reset either way. */
    public static void setupColumnReset(TableView<?> table, Button btnReset,
                                         Preferences prefs) {
        if (btnReset == null || table == null) return;
        Runnable reset = captureColumnReset(table, prefs);
        btnReset.setOnAction(e -> reset.run());
    }

    /** Same idea as {@link #setupColumnReset}, but returns the reset action
     *  instead of wiring it to a button — for a screen with several tables
     *  (e.g. Alertas' four tabs) sharing a single "Restaurar columnas"
     *  button, whose handler just runs each table's captured reset in turn.
     *  {@code prefs} may be null for a table that doesn't call
     *  {@link #persistColumnWidths}/{@link #persistTableSort} at all —
     *  visibility and order still get reset either way. The "colW"/"sort"
     *  prefixes below are hardcoded because every caller of those two
     *  methods in this codebase already uses exactly those two literals. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Runnable captureColumnReset(TableView table, Preferences prefs) {
        List<TableColumn> defaultOrder = new java.util.ArrayList<>(table.getColumns());
        double[] defaultWidths = new double[defaultOrder.size()];
        for (int i = 0; i < defaultOrder.size(); i++) {
            defaultWidths[i] = defaultOrder.get(i).getPrefWidth();
            defaultOrder.get(i).getProperties().putIfAbsent(DEFAULT_VISIBLE, defaultOrder.get(i).isVisible());
        }

        return () -> {
            for (int i = 0; i < defaultOrder.size(); i++) {
                TableColumn col = defaultOrder.get(i);
                col.setVisible(defaultVisible(col));
                col.setPrefWidth(defaultWidths[i]);
                if (prefs != null) prefs.remove("colW.colW." + i);
            }
            table.getColumns().setAll(defaultOrder);
            table.getSortOrder().clear();
            if (prefs != null) {
                prefs.remove("sort.sortIdx");
                prefs.remove("sort.sortDir");
            }
        };
    }

    /** Saves and restores column widths for {@code table} so the user's manual
     *  resizes survive navigation.  Call once after all columns are added. */
    public static void persistColumnWidths(TableView<?> table, Preferences prefs, String keyPrefix) {
        // Restore (deferred so layout has run at least once)
        Platform.runLater(() -> {
            for (int i = 0; i < table.getColumns().size(); i++) {
                double w = prefs.getDouble(keyPrefix + ".colW." + i, -1);
                if (w > 20) table.getColumns().get(i).setPrefWidth(w);
            }
        });
        // Save on change
        for (int i = 0; i < table.getColumns().size(); i++) {
            final String k = keyPrefix + ".colW." + i;
            table.getColumns().get(i).widthProperty().addListener((obs, o, n) -> prefs.putDouble(k, n.doubleValue()));
        }
    }

    /** Takes the Excel and CSV choices out of every export menu under {@code root};
     *  a menu left empty is hidden. The áreas export PDFs only (the services refuse
     *  the rest too — see ReporteService.tempFile). */
    public static void quitarHojasDeCalculo(Node root) {
        if (!(root instanceof javafx.scene.Parent parent)) return;
        for (Node n : parent.lookupAll(".menu-button")) {
            if (!(n instanceof MenuButton menu)) continue;
            boolean tenia = !menu.getItems().isEmpty();
            quitarHojasDeCalculo(menu.getItems());
            if (tenia && menu.getItems().isEmpty()) { menu.setVisible(false); menu.setManaged(false); }
        }
    }

    private static void quitarHojasDeCalculo(java.util.List<MenuItem> items) {
        items.removeIf(it -> {
            if (it instanceof Menu sub) {
                quitarHojasDeCalculo(sub.getItems());
                return sub.getItems().isEmpty();
            }
            String t = it.getText() == null ? "" : it.getText().toLowerCase();
            return t.contains("excel") || t.contains("csv");
        });
        // No separator left dangling at either end.
        while (!items.isEmpty() && items.get(0) instanceof SeparatorMenuItem) items.remove(0);
        while (!items.isEmpty() && items.get(items.size() - 1) instanceof SeparatorMenuItem) items.remove(items.size() - 1);
    }
}
