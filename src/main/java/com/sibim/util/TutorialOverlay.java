package com.sibim.util;

import com.sibim.controller.MainController;
import com.sibim.model.Usuario;
import com.sibim.session.SessionManager;
import javafx.animation.*;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polygon;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.function.BiConsumer;
import java.util.prefs.Preferences;

/** Shows the guides of {@link TutorialGuias}: a menu of what can be learned, and each
 *  guide over the real screens, marking the exact button and able to open the window. */
public final class TutorialOverlay {

    private static final Preferences PREFS = Preferences.userNodeForPackage(TutorialOverlay.class);
    private static final double CARD_W  = 460;
    /** What a step card needs besides its points (header, «Probarlo ahora», buttons, hint and the
     *  margins around the card): the points get the rest of the window's height. */
    private static final double ALTO_SIN_PUNTOS = 302;
    /** A window lower than this has no room for the animation of a step over its points. */
    private static final double ALTO_PARA_ESCENA = 600;
    private static final double ARROW_W = 16;
    // HBox spacing = -2, so card body starts at (ARROW_W - 2) = 14 px from HBox left

    private record Step(
        String icon, String color, String gradEnd,
        String title, String shortcut, String navigateId, String foco,
        String accionTexto, Runnable accion, String[] bullets, String grupo
    ) {
        Step(TutorialGuias.Paso p) {
            this(p.icon(), p.color(), p.gradEnd(), p.title(), p.shortcut(), p.navigateId(), p.foco(),
                 p.accionTexto(), p.accion(), p.bullets(), p.grupo());
        }
    }

    /** F2 with the tutorial already open used to stack a second one on top of it. */
    private static boolean abierto = false;

    private TutorialOverlay() {}

    private static String usuario() {
        return SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getUsername() : "unknown";
    }

    private static String claveVista(String guia) {
        return "guia.vista." + guia + "." + usuario();
    }

    /** On signing in: the guides the first time; once per version, what changed. */
    public static void showIfFirstTime(StackPane outerStack) {
        String key = "tutorial.v6." + usuario();
        String keyVersion = "novedades." + TutorialGuias.VERSION_NOVEDADES + "." + usuario();
        if (!PREFS.getBoolean(key, false)) {
            PREFS.putBoolean(key, true);
            // Somebody new doesn't need what changed: all of it is new.
            PREFS.putBoolean(keyVersion, true);
            javafx.application.Platform.runLater(() -> mostrarMenu(outerStack, true));
            return;
        }
        // sibim.test is only ever set by surefire: an overlay would sit on the screens under test.
        if (Boolean.getBoolean("sibim.test") || PREFS.getBoolean(keyVersion, false)) return;
        PREFS.putBoolean(keyVersion, true);
        javafx.application.Platform.runLater(() -> buildAndShow(outerStack, TutorialGuias.novedades()));
    }

    /** F2 and the account menu: what can be learned. */
    public static void show(StackPane outerStack) {
        javafx.application.Platform.runLater(() -> mostrarMenu(outerStack, false));
    }

    // ── El menú de guías ──────────────────────────────────────────────────────

    static void mostrarMenu(StackPane outerStack, boolean bienvenida) {
        if (abierto) return;
        abierto = true;

        Region dim = new Region();
        dim.getStyleClass().add("tutorial-dim-layer");
        dim.setOpacity(0.55);
        dim.setOnMousePressed(javafx.event.Event::consume);
        dim.setOnMouseClicked(javafx.event.Event::consume);

        Usuario user = SessionManager.getCurrentUser();
        String primerNombre = user != null && user.getNombre() != null && !user.getNombre().isBlank()
            ? user.getNombre().split("\\s+")[0] : null;
        HBox header = DialogUtil.gradientHeader("mdi2b-book-open-outline",
            bienvenida ? (primerNombre != null ? "¡Bienvenido, " + primerNombre + "!" : "Bienvenido a SIBIM") : "Guías de SIBIM",
            bienvenida ? "¿Por dónde empezamos? Cada guía te lleva a la pantalla y te deja probarlo"
                       : "Elige qué quieres hacer: te lleva a la pantalla, marca el botón y te deja probarlo",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        VBox lista = new VBox(8);
        lista.setPadding(new Insets(2, 6, 2, 2));
        Runnable[] cerrar = {null};
        java.util.function.Consumer<TutorialGuias.Guia> abrirGuia = g -> {
            cerrar[0].run();
            javafx.application.Platform.runLater(() -> buildAndShow(outerStack, g));
        };
        // 22 guides for Patrimonio since the old Novedades became guides (13-nov-2026): a search
        // over each guide's title, description and steps finds «baja» or «resguardo».
        java.util.Map<javafx.scene.Node, String> textoDe = new java.util.LinkedHashMap<>();
        java.util.List<TutorialGuias.Guia> guias = new java.util.ArrayList<>();
        guias.add(TutorialGuias.novedades());
        guias.addAll(TutorialGuias.disponibles());
        for (TutorialGuias.Guia g : guias) {
            HBox fila = filaGuia(g, g == guias.get(0), abrirGuia);
            lista.getChildren().add(fila);
            StringBuilder t = new StringBuilder(g.titulo()).append(' ').append(g.descripcion());
            for (TutorialGuias.Paso p : g.pasos()) {
                t.append(' ').append(p.title());
                if (p.bullets() != null) for (String b : p.bullets()) t.append(' ').append(b);
            }
            textoDe.put(fila, plano(t.toString()));
        }
        javafx.scene.control.TextField buscar = new javafx.scene.control.TextField();
        buscar.setPromptText("Buscar una guía: baja, resguardo, etiquetas…");
        buscar.getStyleClass().add("search-field");
        buscar.setAccessibleText("Buscar una guía");
        Label ninguna = new Label("Ninguna guía habla de eso");
        ninguna.getStyleClass().add("muted-sm");
        ninguna.setVisible(false);
        ninguna.setManaged(false);
        lista.getChildren().add(ninguna);
        buscar.textProperty().addListener((o, a, b) -> {
            String[] palabras = plano(b).split("\\s+");
            boolean alguna = false;
            for (var e : textoDe.entrySet()) {
                boolean ver = java.util.Arrays.stream(palabras).allMatch(w -> w.isEmpty() || e.getValue().contains(w));
                e.getKey().setVisible(ver);
                e.getKey().setManaged(ver);
                alguna |= ver;
            }
            ninguna.setVisible(!alguna);
            ninguna.setManaged(!alguna);
        });
        // Enter opens the first one left.
        buscar.setOnAction(e -> {
            for (int i = 0; i < guias.size(); i++)
                if (lista.getChildren().get(i).isVisible()) { abrirGuia.accept(guias.get(i)); return; }
        });

        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("dialog-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Button pdf = new Button("Guía para imprimir (PDF)");
        pdf.setGraphic(new FontIcon("mdi2b-book-open-page-variant-outline"));
        pdf.getStyleClass().add("btn-secondary");
        pdf.setOnAction(e -> {
            javafx.scene.Scene scene = outerStack.getScene();
            cerrar[0].run();
            DialogUtil.runAsyncWithProgress(scene, "Generando la guía…",
                () -> new com.sibim.service.ReporteGuiaRapidaService().exportGuia(),
                archivo -> DialogUtil.showExportResultDialog(scene, archivo),
                ex -> NotificacionUtil.error(scene, "No se pudo generar la guía"));
        });
        Button salir = new Button(bienvenida ? "Ahora no" : "Cerrar");
        salir.getStyleClass().add("btn-secondary");
        salir.setOnAction(e -> cerrar[0].run());
        Label nota = new Label("F2 abre estas guías cuando quieras");
        nota.getStyleClass().add("muted-sm");
        nota.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nota, Priority.ALWAYS);
        HBox pie = new HBox(10, nota, pdf, salir);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 18, 14, 18));

        VBox cuerpo = new VBox(8, buscar, scroll);
        ConIconos.campo(buscar, "mdi2m-magnify");
        cuerpo.setPadding(new Insets(0, 14, 0, 18));
        VBox.setVgrow(cuerpo, Priority.ALWAYS);
        VBox card = new VBox(12, header, cuerpo, pie);
        card.getStyleClass().add("tutorial-menu");
        card.setMaxSize(640, 620);
        card.setPrefWidth(640);
        StackPane capa = new StackPane(card);
        capa.setPickOnBounds(false);
        capa.setPadding(new Insets(16));
        StackPane.setAlignment(card, Pos.CENTER);

        javafx.scene.Scene scene = outerStack.getScene();
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> teclas = e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) { cerrar[0].run(); e.consume(); }
        };
        if (scene != null) scene.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, teclas);
        cerrar[0] = () -> {
            if (scene != null) scene.removeEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, teclas);
            outerStack.getChildren().removeAll(dim, capa);
            abierto = false;
        };
        outerStack.getChildren().addAll(dim, capa);
        if (!lista.getChildren().isEmpty()) javafx.application.Platform.runLater(lista.getChildren().get(0)::requestFocus);
    }

    /** Lower case, without accents: «Baja» finds «bajas», «Resguardo» finds «resguardos». */
    private static String plano(String s) {
        if (s == null) return "";
        return java.text.Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").trim();
    }

    private static HBox filaGuia(TutorialGuias.Guia g, boolean destacada, java.util.function.Consumer<TutorialGuias.Guia> abrir) {
        FontIcon icono = new FontIcon(g.icon());
        icono.setIconSize(18);
        icono.setIconColor(destacada ? Color.WHITE : Color.web("#9F2241"));
        StackPane fondo = new StackPane(icono);
        fondo.getStyleClass().add(destacada ? "tutorial-guia-icono-destacada" : "tutorial-guia-icono");
        fondo.setMinSize(38, 38); fondo.setPrefSize(38, 38); fondo.setMaxSize(38, 38);
        Label titulo = new Label(g.titulo());
        titulo.getStyleClass().add("tutorial-guia-titulo");
        Label desc = new Label(g.descripcion());
        desc.getStyleClass().add("tutorial-guia-desc");
        desc.setWrapText(true);
        VBox textos = new VBox(2, titulo, desc);
        textos.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(textos, Priority.ALWAYS);
        boolean vista = PREFS.getBoolean(claveVista(g.id()), false);
        Label estado = new Label(vista ? "✓ Vista" : g.pasos().size() == 1 ? "1 paso" : g.pasos().size() + " pasos");
        estado.getStyleClass().add(vista ? "tutorial-guia-vista" : "tutorial-guia-pasos");
        estado.setMinWidth(Region.USE_PREF_SIZE);
        HBox fila = new HBox(12, fondo, textos, estado);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("tutorial-guia");
        if (destacada) fila.getStyleClass().add("tutorial-guia-destacada");
        fila.setOnMouseClicked(e -> abrir.accept(g));
        AccessibilityUtils.asButton(fila, g.titulo());
        fila.setUserData(g.id());
        return fila;
    }

    // ── Una guía ──────────────────────────────────────────────────────────────

    static void buildAndShow(StackPane outerStack, TutorialGuias.Guia guia) {
        if (abierto) return;
        abierto = true;
        final Step[] STEPS = guia.pasos().stream().map(Step::new).toArray(Step[]::new);
        int[]      step      = {0};
        Timeline[] pulseAnim = {null};
        Timeline[] posAnim   = {null};
        boolean[]  firstPos  = {true};

        // ── Size-change listener (handles fullscreen ↔ windowed) ──────────────
        @SuppressWarnings("unchecked")
        ChangeListener<Number>[] sizeListener = new ChangeListener[]{null};

        // ── Layer 1: dim ──────────────────────────────────────────────────────
        Region dimLayer = new Region();
        dimLayer.getStyleClass().add("tutorial-dim-layer");
        dimLayer.setOnMousePressed(javafx.event.Event::consume);
        dimLayer.setOnMouseClicked(javafx.event.Event::consume);

        // ── Layer 2: ring ─────────────────────────────────────────────────────
        Pane ringLayer = new Pane();
        ringLayer.setMouseTransparent(true);
        ringLayer.setPickOnBounds(false);
        StackPane ring = new StackPane();
        ring.setMouseTransparent(true);
        ring.setVisible(false);
        ringLayer.getChildren().add(ring);

        // ── Card header: the wine banner of Inicio (it used to take each step's color,
        // red, green or gold, unlike any other header of the system) ──
        StackPane header = new StackPane();
        header.getStyleClass().add("tutorial-header");

        FontIcon icon = new FontIcon();
        icon.setIconSize(24);
        icon.setIconColor(Color.WHITE);
        StackPane iconBadge = new StackPane(icon);
        iconBadge.getStyleClass().add("tutorial-icon-badge");
        iconBadge.setMinSize(50, 50); iconBadge.setPrefSize(50, 50); iconBadge.setMaxSize(50, 50);

        Label lblCounter = new Label();
        lblCounter.getStyleClass().add("tutorial-counter");
        // Novedades: which version each step came in, so whoever updated from the
        // previous one knows where what they haven't seen ends.
        Label lblGrupo = new Label();
        lblGrupo.getStyleClass().add("tutorial-grupo");
        HBox lineaPaso = new HBox(8, lblCounter, lblGrupo);
        lineaPaso.setAlignment(Pos.CENTER_LEFT);
        Label lblTitle = new Label();
        lblTitle.getStyleClass().add("tutorial-title");
        lblTitle.setWrapText(true);

        FontIcon kbIcon = new FontIcon("mdi2k-keyboard-outline");
        kbIcon.setIconSize(12);
        kbIcon.setIconColor(Color.WHITE);
        Label lblShortcut = new Label();
        lblShortcut.getStyleClass().add("tutorial-shortcut-text");
        HBox shortcutPill = new HBox(6, kbIcon, lblShortcut);
        shortcutPill.getStyleClass().add("tutorial-shortcut-pill");
        shortcutPill.setAlignment(Pos.CENTER_LEFT);
        shortcutPill.setMaxWidth(Region.USE_PREF_SIZE);
        StackPane shortcutWrap = new StackPane(shortcutPill);
        shortcutWrap.setAlignment(Pos.CENTER_LEFT);

        VBox titulos = new VBox(4, lineaPaso, lblTitle, shortcutWrap);
        titulos.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titulos, Priority.ALWAYS);
        HBox headerContent = new HBox(14, iconBadge, titulos);
        headerContent.setAlignment(Pos.CENTER_LEFT);
        headerContent.setPadding(new Insets(13, 52, 13, 20));

        Button btnClose = new Button("×");
        btnClose.getStyleClass().add("tutorial-close-btn");
        btnClose.setFocusTraversable(false);
        btnClose.setAccessibleText("Cerrar tutorial");
        StackPane.setAlignment(btnClose, Pos.TOP_RIGHT);
        StackPane.setMargin(btnClose, new Insets(10, 10, 0, 0));

        header.getChildren().addAll(headerContent, btnClose);

        // ── Progress: one thin bar under the header, instead of twenty dots ──
        Region progressTrack = new Region();
        progressTrack.getStyleClass().add("tutorial-progress-track");
        progressTrack.setPrefHeight(4); progressTrack.setMaxHeight(4);
        Region progressFill = new Region();
        progressFill.getStyleClass().add("tutorial-progress-fill");
        progressFill.setPrefHeight(4); progressFill.setMaxHeight(4);
        progressFill.setPrefWidth(0);
        StackPane progressPane = new StackPane(progressTrack, progressFill);
        progressPane.setAlignment(Pos.CENTER_LEFT);
        progressPane.setPrefHeight(4); progressPane.setMaxHeight(4);
        progressTrack.prefWidthProperty().bind(progressPane.widthProperty());

        // ── Slide content: the step's points, numbered ──
        VBox bulletBox = new VBox(10);
        bulletBox.setAlignment(Pos.CENTER_LEFT);
        bulletBox.setMaxWidth(CARD_W - 44);

        VBox slideContent = new VBox(0, bulletBox);
        slideContent.setAlignment(Pos.CENTER_LEFT);
        slideContent.setMaxWidth(CARD_W - 44);
        // A step taller than the window went out at the bottom with «Siguiente» and «Terminar»
        // (27-nov-2026: «Se ve mejor» had 11 points on a laptop): its points scroll, the buttons stay.
        javafx.scene.control.ScrollPane slideScroll = new javafx.scene.control.ScrollPane(slideContent);
        slideScroll.getStyleClass().add("tutorial-scroll");
        slideScroll.setFitToWidth(true);
        slideScroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        double[] altoEscena = {0};
        Runnable altoDePuntos = () -> slideScroll.setMaxHeight(outerStack.getHeight() - ALTO_SIN_PUNTOS - altoEscena[0]);
        altoDePuntos.run();
        ChangeListener<Number> alCambiarAlto = (o, a, b) -> altoDePuntos.run();
        outerStack.heightProperty().addListener(alCambiarAlto);

        // ── Nav buttons ───────────────────────────────────────────────────────
        Button btnPrev = new Button("← Anterior");
        btnPrev.getStyleClass().add("tutorial-btn-secondary");
        btnPrev.setAccessibleText("Paso anterior");
        Button btnNext = new Button("Siguiente →");
        btnNext.getStyleClass().add("tutorial-btn-primary");
        btnNext.setAccessibleText("Siguiente paso");
        Button btnSkip = new Button("Ver las guías");
        btnSkip.getStyleClass().add("tutorial-btn-skip");
        btnSkip.setAccessibleText("Volver a la lista de guías");
        Region btnSpacer = new Region();
        HBox.setHgrow(btnSpacer, Priority.ALWAYS);
        HBox btnRow = new HBox(8, btnSkip, btnSpacer, btnPrev, btnNext);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        // ── Keyboard hint ─────────────────────────────────────────────────────
        Label kbHint = new Label("← → para avanzar o regresar  ·  Esc para cerrar");
        kbHint.getStyleClass().add("tutorial-kb-hint");

        // ── "Probarlo ahora": opens the real window ───────────────────────────
        Button btnProbar = new Button();
        btnProbar.setGraphic(new FontIcon("mdi2p-play-circle-outline"));
        btnProbar.getStyleClass().add("tutorial-btn-probar");
        btnProbar.setMaxWidth(Double.MAX_VALUE);

        // ── Card body VBox ────────────────────────────────────────────────────
        VBox contentPad = new VBox(12, slideScroll, btnProbar, btnRow, kbHint);
        contentPad.setAlignment(Pos.CENTER);
        contentPad.setPadding(new Insets(14, 24, 12, 24));

        // What the step says, done once in front of whoever reads it (GuiaEscenas).
        StackPane escenaPane = new StackPane();
        escenaPane.setPadding(new Insets(14, 0, 0, 20));
        escenaPane.setAlignment(Pos.CENTER_LEFT);
        escenaPane.managedProperty().bind(escenaPane.visibleProperty());
        escenaPane.setVisible(false);

        VBox card = new VBox(0, header, progressPane, escenaPane, contentPad);
        card.getStyleClass().add("tutorial-card");
        card.setAlignment(Pos.TOP_CENTER);
        card.setPrefWidth(CARD_W);
        card.setMaxWidth(CARD_W);
        // The shadow on its own, behind: on the card, each frame of its animation made the whole of it again.
        Region sombra = new Region();
        sombra.getStyleClass().add("tutorial-card-sombra");
        sombra.setMouseTransparent(true);
        StackPane tarjeta = new StackPane(sombra, card);

        // ── Arrow caret ───────────────────────────────────────────────────────
        Polygon arrowPoly = new Polygon(0.0, 11.0, ARROW_W, 0.0, ARROW_W, 22.0);
        arrowPoly.setFill(Color.WHITE);
        arrowPoly.setEffect(new DropShadow(10, -4, 0, Color.rgb(15, 23, 42, 0.22)));
        arrowPoly.setVisible(false);

        // HBox spacing=-2: arrow overlaps card by 2px, eliminating any pixel gap
        HBox cardWithArrow = new HBox(-2, arrowPoly, tarjeta);
        cardWithArrow.setAlignment(Pos.CENTER_LEFT);

        // ── Layer 3: card container ───────────────────────────────────────────
        Pane cardContainer = new Pane(cardWithArrow);
        cardContainer.setPickOnBounds(false);
        cardContainer.setFocusTraversable(true);

        outerStack.getChildren().addAll(dimLayer, ringLayer, cardContainer);

        // ── Register resize listener (fullscreen ↔ windowed fix) ─────────────
        sizeListener[0] = (obs, ov, nv) -> {
            firstPos[0] = true;   // snap, don't animate on resize
            javafx.application.Platform.runLater(() -> {
                if (posAnim[0] != null) { posAnim[0].stop(); posAnim[0] = null; }
                positionCard(step, firstPos, posAnim, outerStack, ring, arrowPoly,
                             cardWithArrow, card, header, pulseAnim, STEPS);
            });
        };
        outerStack.widthProperty().addListener(sizeListener[0]);
        outerStack.heightProperty().addListener(sizeListener[0]);

        // ── Keys: on the scene, because going to a screen takes the focus off the card ──
        // (and the arrows stopped working after the first step that changed screen).
        javafx.scene.Scene escena = outerStack.getScene();
        @SuppressWarnings("unchecked")
        javafx.event.EventHandler<javafx.scene.input.KeyEvent>[] teclas = new javafx.event.EventHandler[]{null};

        // ── Dismiss ───────────────────────────────────────────────────────────
        java.util.function.Consumer<Runnable> dismiss = despues -> {
            if (escena != null && teclas[0] != null) escena.removeEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, teclas[0]);
            outerStack.widthProperty().removeListener(sizeListener[0]);
            outerStack.heightProperty().removeListener(sizeListener[0]);
            outerStack.heightProperty().removeListener(alCambiarAlto);
            if (pulseAnim[0] != null) { pulseAnim[0].stop(); pulseAnim[0] = null; }
            if (posAnim[0]   != null) { posAnim[0].stop();   posAnim[0]   = null; }
            FadeTransition fadeDim  = new FadeTransition(AnimationUtils.duracion(220), dimLayer);
            fadeDim.setToValue(0);
            FadeTransition fadeCard = new FadeTransition(AnimationUtils.duracion(220), cardContainer);
            fadeCard.setToValue(0);
            ScaleTransition shrink  = new ScaleTransition(AnimationUtils.duracion(220), tarjeta);
            shrink.setToX(0.92); shrink.setToY(0.92);
            shrink.setInterpolator(Interpolator.EASE_IN);
            ParallelTransition exit = new ParallelTransition(fadeDim, fadeCard, shrink);
            exit.setOnFinished(e -> {
                outerStack.getChildren().removeAll(dimLayer, ringLayer, cardContainer);
                abierto = false;
                if (despues != null) despues.run();
            });
            exit.play();
        };

        // ── positionOverlay (inner) ────────────────────────────────────────────
        Runnable[] positionOverlay = {null};
        positionOverlay[0] = () ->
            positionCard(step, firstPos, posAnim, outerStack, ring, arrowPoly,
                         cardWithArrow, card, header, pulseAnim, STEPS);

        // ── render ────────────────────────────────────────────────────────────
        Runnable render = () -> {
            Step s = STEPS[step[0]];
            boolean hasNav = s.navigateId() != null;
            boolean marca = hasNav || s.foco() != null;

            pintarEncabezado(header, card, s, false);

            icon.setIconLiteral(s.icon());
            lblTitle.setText(s.title());

            // Numbered points: each one its own line of reading.
            bulletBox.getChildren().clear();
            int n = 1;
            for (String b : s.bullets()) {
                Label num = new Label(String.valueOf(n++));
                num.getStyleClass().add("tutorial-bullet-num");
                num.setMinSize(22, 22); num.setPrefSize(22, 22); num.setMaxSize(22, 22);
                Label lbl = new Label(b);
                lbl.getStyleClass().add("tutorial-bullet-text");
                lbl.setWrapText(true);
                lbl.setMaxWidth(CARD_W - 98);   // and the scroll bar, when there is one
                HBox row = new HBox(10, num, lbl);
                row.setAlignment(Pos.TOP_LEFT);
                row.getStyleClass().add("tutorial-bullet-row");
                bulletBox.getChildren().add(row);
            }

            // A window with no room for it keeps its points: they say the same.
            escenaPane.getChildren().clear();
            GuiaEscena dibujo = outerStack.getHeight() < ALTO_PARA_ESCENA ? null : GuiaEscenas.de(s.title());
            if (dibujo != null) escenaPane.getChildren().add(dibujo.vista(AnimationUtils.isEnabled() && !Boolean.getBoolean("sibim.test")));
            escenaPane.setVisible(dibujo != null);
            altoEscena[0] = dibujo != null ? GuiaEscena.H + 14 : 0;
            altoDePuntos.run();

            if (s.shortcut() != null) {
                lblShortcut.setText(s.shortcut());
                shortcutWrap.setVisible(true);  shortcutWrap.setManaged(true);
            } else {
                shortcutWrap.setVisible(false); shortcutWrap.setManaged(false);
            }


            boolean isFirst = step[0] == 0;
            boolean isLast  = step[0] == STEPS.length - 1;
            lblCounter.setText("PASO " + (step[0] + 1) + " DE " + STEPS.length);
            boolean conGrupo = s.grupo() != null;
            lblGrupo.setText(conGrupo ? s.grupo() : "");
            lblGrupo.setVisible(conGrupo); lblGrupo.setManaged(conGrupo);
            btnPrev.setVisible(!isFirst); btnPrev.setManaged(!isFirst);
            btnNext.setText(isLast ? "Terminar  ✓" : "Siguiente →");
            btnNext.setAccessibleText(isLast ? "Terminar esta guía" : "Siguiente paso");
            boolean probar = s.accion() != null;
            btnProbar.setVisible(probar); btnProbar.setManaged(probar);
            if (probar) btnProbar.setText("Probarlo ahora: " + s.accionTexto());

            MainController mc = MainController.getInstance();
            // The screen is already there when the step before marked something on it:
            // loading it again was most of what a step took on a slow computer.
            if (hasNav && mc != null && !s.navigateId().equals(mc.getVistaActual())) {
                mc.navigateToView(s.navigateId());
            }
            dimLayer.setOpacity(marca && mc != null ? 0.22 : 0.55);
            javafx.application.Platform.runLater(positionOverlay[0]);
            // Once more when the screen just opened has been laid out: until then what is
            // to be marked measures nothing.
            javafx.animation.PauseTransition otraVez = new javafx.animation.PauseTransition(Duration.millis(320));
            otraVez.setOnFinished(ev -> { if (abierto) positionOverlay[0].run(); });
            otraVez.play();
            // And when its data comes, which moves the buttons of a bar: the ring was left to one side
            // of «Persona» and of «Más» (1-dic-2026). Only if it moved: the ring doesn't beat again.
            for (int ms : new int[]{900, 1800, 3200, 6000}) {
                javafx.animation.PauseTransition luego = new javafx.animation.PauseTransition(Duration.millis(ms));
                luego.setOnFinished(ev -> { if (abierto && corrido(STEPS[step[0]], outerStack, ring)) positionOverlay[0].run(); });
                luego.play();
            }
        };

        // ── Animated step transition ──────────────────────────────────────────
        BiConsumer<Integer, Integer> goTo = (newIdx, dir) -> {
            btnNext.setDisable(true); btnPrev.setDisable(true);
            btnSkip.setDisable(true);

            TranslateTransition slideOut = new TranslateTransition(AnimationUtils.duracion(155), slideContent);
            slideOut.setToX(dir * -48.0);
            slideOut.setInterpolator(Interpolator.EASE_IN);
            FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(135), slideContent);
            fadeOut.setToValue(0);
            ParallelTransition exitAnim = new ParallelTransition(slideOut, fadeOut);

            exitAnim.setOnFinished(ev -> {
                step[0] = newIdx;
                render.run();

                double targetW = progressPane.getWidth() * (newIdx + 1.0) / STEPS.length;
                AnimationUtils.reproducir(new Timeline(
                    new KeyFrame(Duration.ZERO,
                        new KeyValue(progressFill.prefWidthProperty(), progressFill.getPrefWidth())),
                    new KeyFrame(Duration.millis(270),
                        new KeyValue(progressFill.prefWidthProperty(), targetW, Interpolator.EASE_OUT))
                ));

                iconBadge.setScaleX(0.5); iconBadge.setScaleY(0.5);
                AnimationUtils.reproducir(new Timeline(
                    new KeyFrame(Duration.ZERO,
                        new KeyValue(iconBadge.scaleXProperty(), 0.5, Interpolator.EASE_OUT),
                        new KeyValue(iconBadge.scaleYProperty(), 0.5, Interpolator.EASE_OUT)),
                    new KeyFrame(Duration.millis(200),
                        new KeyValue(iconBadge.scaleXProperty(), 1.10, Interpolator.EASE_OUT),
                        new KeyValue(iconBadge.scaleYProperty(), 1.10, Interpolator.EASE_OUT)),
                    new KeyFrame(Duration.millis(300),
                        new KeyValue(iconBadge.scaleXProperty(), 1.0, Interpolator.EASE_BOTH),
                        new KeyValue(iconBadge.scaleYProperty(), 1.0, Interpolator.EASE_BOTH))
                ));

                slideContent.setTranslateX(dir * 48.0);
                TranslateTransition slideIn = new TranslateTransition(AnimationUtils.duracion(210), slideContent);
                slideIn.setToX(0); slideIn.setInterpolator(Interpolator.EASE_OUT);
                FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(190), slideContent);
                fadeIn.setFromValue(0); fadeIn.setToValue(1);
                ParallelTransition enterAnim = new ParallelTransition(slideIn, fadeIn);
                enterAnim.setOnFinished(done -> {
                    btnNext.setDisable(false); btnPrev.setDisable(false);
                    btnSkip.setDisable(false);
                });
                enterAnim.play();

                bulletBox.getChildren().forEach(n -> { n.setOpacity(0); n.setTranslateY(11); });
                int[] idx = {0};
                bulletBox.getChildren().forEach(n -> {
                    int delay = 75 + idx[0] * 55;
                    FadeTransition bf = new FadeTransition(AnimationUtils.duracion(195), n);
                    bf.setFromValue(0); bf.setToValue(1); bf.setDelay(Duration.millis(delay));
                    TranslateTransition bt = new TranslateTransition(AnimationUtils.duracion(195), n);
                    bt.setFromY(11); bt.setToY(0); bt.setDelay(Duration.millis(delay));
                    bt.setInterpolator(Interpolator.EASE_OUT);
                    new ParallelTransition(bf, bt).play();
                    idx[0]++;
                });

                if (shortcutWrap.isVisible()) {
                    shortcutPill.setOpacity(0);
                    shortcutPill.setScaleX(0.65); shortcutPill.setScaleY(0.65);
                    FadeTransition sf = new FadeTransition(AnimationUtils.duracion(200), shortcutPill);
                    sf.setFromValue(0); sf.setToValue(1); sf.setDelay(Duration.millis(180));
                    ScaleTransition sp = new ScaleTransition(AnimationUtils.duracion(240), shortcutPill);
                    sp.setFromX(0.65); sp.setFromY(0.65);
                    sp.setToX(1); sp.setToY(1);
                    sp.setInterpolator(Interpolator.EASE_OUT); sp.setDelay(Duration.millis(180));
                    new ParallelTransition(sf, sp).play();
                }
            });
            exitAnim.play();
        };

        Runnable alMenu = () -> mostrarMenu(outerStack, false);
        btnClose.setOnAction(e -> dismiss.accept(null));

        btnNext.setOnAction(e -> {
            if (step[0] < STEPS.length - 1) goTo.accept(step[0] + 1, 1);
            else {
                PREFS.putBoolean(claveVista(guia.id()), true);
                dismiss.accept(alMenu);
            }
        });
        // Seen too: whoever goes to try it has got what the guide had to say.
        btnProbar.setOnAction(e -> {
            Runnable accion = STEPS[step[0]].accion();
            PREFS.putBoolean(claveVista(guia.id()), true);
            dismiss.accept(accion);
        });
        btnPrev.setOnAction(e -> {
            if (step[0] > 0) goTo.accept(step[0] - 1, -1);
        });
        btnSkip.setOnAction(e -> dismiss.accept(alMenu));

        teclas[0] = e -> {
            switch (e.getCode()) {
                case RIGHT -> { if (!btnNext.isDisabled()) btnNext.fire(); e.consume(); }
                case LEFT  -> { if (step[0] > 0 && !btnPrev.isDisabled()) btnPrev.fire(); e.consume(); }
                case ESCAPE -> { dismiss.accept(null); e.consume(); }
                default -> {}
            }
        };
        if (escena != null) escena.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, teclas[0]);

        // ── Initial render ────────────────────────────────────────────────────
        render.run();
        double targetDimOpacity = dimLayer.getOpacity();

        javafx.application.Platform.runLater(() -> {
            double w = progressPane.getWidth();
            if (w > 0) progressFill.setPrefWidth(w / STEPS.length);
        });

        // Step 0 is centered (no arrow); card body center = outerStack center
        double arrowOffset = ARROW_W - 2; // px before card body in HBox
        cardWithArrow.setLayoutX(alPixel(outerStack, Math.max(12, (outerStack.getWidth()  - CARD_W) / 2 - arrowOffset)));
        cardWithArrow.setLayoutY(alPixel(outerStack, Math.max(12, (outerStack.getHeight() - 340)    / 2)));

        // ── Entrance animation ────────────────────────────────────────────────
        dimLayer.setOpacity(0);
        cardContainer.setOpacity(0);
        tarjeta.setScaleX(0.86); tarjeta.setScaleY(0.86);
        tarjeta.setTranslateY(16);

        FadeTransition  dimIn     = new FadeTransition(AnimationUtils.duracion(280), dimLayer);
        dimIn.setToValue(targetDimOpacity);
        FadeTransition  ctrIn     = new FadeTransition(AnimationUtils.duracion(280), cardContainer);
        ctrIn.setFromValue(0); ctrIn.setToValue(1);
        ScaleTransition cardScale = new ScaleTransition(AnimationUtils.duracion(380), tarjeta);
        cardScale.setFromX(0.86); cardScale.setFromY(0.86);
        cardScale.setToX(1.0);   cardScale.setToY(1.0);
        cardScale.setInterpolator(Interpolator.EASE_OUT);
        TranslateTransition cardRise = new TranslateTransition(AnimationUtils.duracion(380), tarjeta);
        cardRise.setFromY(16); cardRise.setToY(0);
        cardRise.setInterpolator(Interpolator.EASE_OUT);
        FadeTransition  cardFade  = new FadeTransition(AnimationUtils.duracion(380), tarjeta);
        cardFade.setFromValue(0); cardFade.setToValue(1);

        ParallelTransition entrance = new ParallelTransition(dimIn, ctrIn, cardScale, cardRise, cardFade);
        entrance.setOnFinished(ev -> {
            cardContainer.requestFocus();
            bulletBox.getChildren().forEach(n -> { n.setOpacity(0); n.setTranslateY(10); });
            int[] idx = {0};
            bulletBox.getChildren().forEach(n -> {
                int delay = idx[0] * 60;
                FadeTransition bf = new FadeTransition(AnimationUtils.duracion(195), n);
                bf.setFromValue(0); bf.setToValue(1); bf.setDelay(Duration.millis(delay));
                TranslateTransition bt = new TranslateTransition(AnimationUtils.duracion(195), n);
                bt.setFromY(10); bt.setToY(0); bt.setDelay(Duration.millis(delay));
                bt.setInterpolator(Interpolator.EASE_OUT);
                new ParallelTransition(bf, bt).play();
                idx[0]++;
            });
        });
        entrance.play();
    }

    /** The arrow takes the card's left corners when it is showing. */
    private static void pintarEncabezado(StackPane header, VBox card, Step s, boolean conFlecha) {
        header.setStyle("-fx-background-radius: " + (conFlecha ? "0 16 0 0" : "16 16 0 0") + ";");
        card.getStyleClass().remove("tutorial-card-with-arrow");
        if (conFlecha) card.getStyleClass().add("tutorial-card-with-arrow");
    }

    /** What the step marks: its button on the screen, a button of the side menu, or the
     *  screen's own button of the menu when that one isn't there (a narrow window hides some). */
    private static javafx.scene.Node objetivo(Step s, StackPane outerStack) {
        MainController mc = MainController.getInstance();
        if (mc == null) return null;
        javafx.scene.Node n = null;
        if (s.foco() != null) {
            if (s.foco().startsWith("nav:")) n = mc.getNavButton(s.foco().substring(4));
            else if (outerStack.getScene() != null) n = outerStack.getScene().getRoot().lookup(s.foco());
            if (n != null) Desplazamiento.mostrar(n);
        }
        if (!seVe(n) && s.navigateId() != null) n = mc.getNavButton(s.navigateId());
        return seVe(n) ? n : null;
    }

    private static boolean seVe(javafx.scene.Node n) {
        if (n == null || n.getScene() == null) return false;
        for (javafx.scene.Node p = n; p != null; p = p.getParent()) if (!p.isVisible()) return false;
        Bounds b = n.localToScene(n.getBoundsInLocal());
        return b.getWidth() > 0 && b.getHeight() > 0;
    }

    private static final double ARO = 5;

    /** The ring is no longer around what it marks. */
    private static boolean corrido(Step s, StackPane outerStack, StackPane ring) {
        javafx.scene.Node n = objetivo(s, outerStack);
        if (n == null || outerStack.getScene() == null) return false;
        Bounds b = outerStack.sceneToLocal(n.localToScene(n.getBoundsInLocal()));
        return !ring.isVisible()
            || Math.abs(b.getMinX() - ARO - ring.getLayoutX()) > 1 || Math.abs(b.getMinY() - ARO - ring.getLayoutY()) > 1
            || Math.abs(b.getWidth() + ARO * 2 - ring.getPrefWidth()) > 1;
    }

    // ── Card + ring positioning (extracted to allow resize-listener to call it) ──
    private static void positionCard(
            int[] step, boolean[] firstPos, Timeline[] posAnim,
            StackPane outerStack, StackPane ring, Polygon arrowPoly,
            HBox cardWithArrow, VBox card, StackPane header, Timeline[] pulseAnim, Step[] steps) {

        Step s = steps[step[0]];
        if (pulseAnim[0] != null) { pulseAnim[0].stop(); ring.setScaleX(1); ring.setScaleY(1); }

        double stackW = outerStack.getWidth();
        double stackH = outerStack.getHeight();
        // HBox total width: ARROW_W + (-2 spacing) + CARD_W
        double totalW = ARROW_W - 2 + CARD_W;

        javafx.scene.Node marcado = objetivo(s, outerStack);
        if (marcado != null) {
            Bounds bScene = marcado.localToScene(marcado.getBoundsInLocal());
            Bounds bStack = outerStack.sceneToLocal(bScene);

            // Ring
            double pad = ARO;
            ring.setLayoutX(bStack.getMinX() - pad);
            ring.setLayoutY(bStack.getMinY() - pad);
            ring.setPrefWidth(bStack.getWidth()   + pad * 2);
            ring.setPrefHeight(bStack.getHeight() + pad * 2);
            if (!ring.getStyleClass().contains("tutorial-ring")) ring.getStyleClass().add("tutorial-ring");
            ring.setVisible(true);

            double cardH = cardWithArrow.getHeight() > 20 ? cardWithArrow.getHeight() : 360;
            double btnCY = (bStack.getMinY() + bStack.getMaxY()) / 2;
            double targetX, targetY;
            boolean conFlecha = false;
            if (bStack.getMaxX() + 12 + totalW <= stackW - 12) {
                // Beside it, the arrow pointing at it: the buttons of the side menu.
                conFlecha = true;
                targetX = bStack.getMaxX() + 12;
                targetY = Math.max(12, Math.min(btnCY - cardH / 2, stackH - cardH - 12));
                double arrowH = 22;
                double arrowTarget = Math.max(arrowH, Math.min(btnCY - targetY, cardH - arrowH * 1.2));
                arrowPoly.setTranslateY(alPixel(outerStack, arrowTarget - cardH / 2));
            } else if (bStack.getWidth() > stackW * 0.5) {
                // A whole row: on its left, so the button at its right end stays in view.
                targetX = bStack.getMinX() + 16;
                targetY = Math.max(12, Math.min(bStack.getMaxY() + 12, stackH - cardH - 12));
            } else if (bStack.getMaxY() + 12 + cardH <= stackH - 12) {
                // Under it, its right edge lined up: a button at the top of a screen.
                targetX = Math.max(12, Math.min(bStack.getMaxX() - totalW, stackW - totalW - 12));
                targetY = bStack.getMaxY() + 12;
            } else if (bStack.getMinY() - cardH - 12 < 12 && bStack.getMinX() - 12 - totalW >= 12) {
                // Neither under nor above (the card is taller with its animation): at its left.
                targetX = bStack.getMinX() - 12 - totalW;
                targetY = Math.max(12, Math.min(bStack.getMinY(), stackH - cardH - 12));
            } else {
                // Above it, or as near as it fits: it must not sit on what it marks.
                targetX = Math.max(12, Math.min(bStack.getMaxX() - totalW, stackW - totalW - 12));
                targetY = Math.max(12, bStack.getMinY() - cardH - 12);
            }
            arrowPoly.setVisible(conFlecha);
            pintarEncabezado(header, card, s, conFlecha);
            animateCardTo(firstPos, posAnim, cardWithArrow, alPixel(outerStack, targetX), alPixel(outerStack, targetY));

            // Pulsing ring
            pulseAnim[0] = new Timeline(
                new KeyFrame(Duration.ZERO,
                    new KeyValue(ring.scaleXProperty(), 1.0, Interpolator.EASE_BOTH),
                    new KeyValue(ring.scaleYProperty(), 1.0, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(900),
                    new KeyValue(ring.scaleXProperty(), 1.06, Interpolator.EASE_BOTH),
                    new KeyValue(ring.scaleYProperty(), 1.06, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(1800),
                    new KeyValue(ring.scaleXProperty(), 1.0, Interpolator.EASE_BOTH),
                    new KeyValue(ring.scaleYProperty(), 1.0, Interpolator.EASE_BOTH))
            );
            // Three beats to catch the eye, then still: beating for as long as the step was
            // open redrew the whole screen sixty times a second.
            pulseAnim[0].setCycleCount(3);
            if (AnimationUtils.isEnabled()) pulseAnim[0].play();
            return;
        }

        // Nothing to mark: card body in the center of the screen, no ring or arrow
        ring.setVisible(false);
        arrowPoly.setVisible(false);
        pintarEncabezado(header, card, s, false);
        double cardH   = cardWithArrow.getHeight() > 20 ? cardWithArrow.getHeight() : 360;
        double arrowOffset = ARROW_W - 2; // px before card body in HBox
        double targetX = Math.max(12, (stackW - CARD_W) / 2 - arrowOffset);
        double targetY = Math.max(12, Math.min((stackH - cardH) / 2, stackH - cardH - 12));
        animateCardTo(firstPos, posAnim, cardWithArrow, alPixel(outerStack, targetX), alPixel(outerStack, targetY));
    }

    /** A whole pixel of the screen: in half a one (a window 967 px wide, 1-dic-2026) the shadow of the
     *  card takes its letters with it and all of them come out blurred. */
    private static double alPixel(javafx.scene.Node en, double v) {
        javafx.stage.Window w = en.getScene() == null ? null : en.getScene().getWindow();
        double escala = w == null || w.getOutputScaleX() <= 0 ? 1 : w.getOutputScaleX();
        return Math.round(v * escala) / escala;
    }

    private static void animateCardTo(
            boolean[] firstPos, Timeline[] posAnim,
            HBox cardWithArrow, double targetX, double targetY) {
        if (posAnim[0] != null) posAnim[0].stop();
        if (firstPos[0]) {
            cardWithArrow.setLayoutX(targetX);
            cardWithArrow.setLayoutY(targetY);
            firstPos[0] = false;
        } else {
            posAnim[0] = new Timeline(
                new KeyFrame(Duration.ZERO,
                    new KeyValue(cardWithArrow.layoutXProperty(), cardWithArrow.getLayoutX(), Interpolator.EASE_OUT),
                    new KeyValue(cardWithArrow.layoutYProperty(), cardWithArrow.getLayoutY(), Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(300),
                    new KeyValue(cardWithArrow.layoutXProperty(), targetX, Interpolator.EASE_OUT),
                    new KeyValue(cardWithArrow.layoutYProperty(), targetY, Interpolator.EASE_OUT))
            );
            posAnim[0].play();
        }
    }
}
