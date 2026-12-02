package com.sibim.util;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Window;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;

public class NotificacionUtil {

    public enum Tipo { EXITO, ERROR, INFO, ADVERTENCIA }

    private static int activeToasts = 0;
    private static final double TOAST_OFFSET  = 64;
    private static final int    MAX_TOASTS    = 4;

    /** Toasts requested while MAX_TOASTS are already showing wait here instead
     *  of being silently dropped — a burst (e.g. import results) would
     *  otherwise lose feedback past the 4th message with no sign anything
     *  was missed. Drained one at a time as slots free up, see releaseSlot(). */
    private static final java.util.ArrayDeque<Runnable> pendingQueue = new java.util.ArrayDeque<>();

    private static void releaseSlot() {
        activeToasts--;
        Runnable next = pendingQueue.poll();
        if (next != null) Platform.runLater(next);
    }

    public static void mostrar(Scene scene, String mensaje, Tipo tipo) {
        if (scene == null) return;
        Platform.runLater(() -> show(scene.getWindow(), mensaje, tipo));
    }

    public static void exito(Scene scene, String mensaje)       { mostrar(scene, mensaje, Tipo.EXITO); }
    public static void error(Scene scene, String mensaje)       { mostrar(scene, mensaje, Tipo.ERROR); }
    public static void info(Scene scene, String mensaje)        { mostrar(scene, mensaje, Tipo.INFO); }
    public static void advertencia(Scene scene, String mensaje) { mostrar(scene, mensaje, Tipo.ADVERTENCIA); }

    /** For what must not go unread: a dialog that stays until someone closes
     *  it, not a toast that leaves on its own after a few seconds (and while
     *  you look elsewhere). Doesn't wait for the answer; safe from any thread. */
    public static void importante(String titulo, String mensaje) {
        Platform.runLater(() -> dialogoImportante(titulo, mensaje).show());
    }

    /** The same, waiting until it is closed — FX thread only: for a warning
     *  that must be read before what comes next. */
    public static void importanteYEspera(String titulo, String mensaje) {
        dialogoImportante(titulo, mensaje).showAndWait();
    }

    private static javafx.scene.control.Dialog<javafx.scene.control.ButtonType> dialogoImportante(String titulo, String mensaje) {
        var dlg = DialogUtil.styledMessage("mdi2a-alert-circle-outline", titulo, "Léelo antes de continuar",
            AppColors.WARNING_D, AppColors.WARNING_DD, mensaje);
        dlg.getDialogPane().getButtonTypes().setAll(javafx.scene.control.ButtonType.OK);
        return dlg;
    }

    /** Toast de éxito con botón de acción (p.ej. "↶ Deshacer"). Se oculta a los 8 s o al pulsar el botón. */
    public static void exitoConAccion(Scene scene, String mensaje, String btnLabel, Runnable onAction) {
        if (scene == null) return;
        Platform.runLater(() -> showConAccion(scene.getWindow(), mensaje, btnLabel, onAction, Tipo.EXITO));
    }

    /** Seconds the countdown toast offers its Deshacer (it waits while the
     *  mouse is over it). Five was too short to read the message and reach it. */
    static final int SEGUNDOS_PARA_DESHACER = 8;

    /** Toast de éxito con botón de acción Y una barra de cuenta regresiva visible de
     *  {@link #SEGUNDOS_PARA_DESHACER} segundos.
     *  Úsalo para acciones "deshacer" donde el usuario necesita ver cuánto tiempo le queda. */
    public static void exitoConAccionCountdown(Scene scene, String mensaje, String btnLabel, Runnable onAction) {
        if (scene == null) return;
        Platform.runLater(() -> showConAccionCountdown(scene.getWindow(), mensaje, btnLabel, onAction));
    }

    /** Toast de error con botón de acción (p.ej. "Reintentar"). Se oculta a los 8 s o al pulsar el botón. */
    public static void errorConAccion(Scene scene, String mensaje, String btnLabel, Runnable onAction) {
        if (scene == null) return;
        Platform.runLater(() -> showConAccion(scene.getWindow(), mensaje, btnLabel, onAction, Tipo.ERROR));
    }

    /** Success toast for a Transferencia — same position/timing/style as every
     *  other toast (no separate floating overlay), just with the origin →
     *  destino route shown as a small chip row under the message so the route
     *  detail doesn't need a second, differently-placed animation. */
    public static void exitoTransferencia(Scene scene, String producto, String from, String to) {
        if (scene == null) return;
        Platform.runLater(() -> showTransferencia(scene.getWindow(), producto, from, to));
    }

    /** Same centered-card celebration as {@link #exitoTransferencia}, for the
     *  "physical count closed with zero discrepancies" case — simpler content
     *  (no route chips), same card look so both share one visual language. */
    public static void exitoConteo(Scene scene, int totalItems) {
        if (scene == null) return;
        Platform.runLater(() -> showConteoOk(scene.getWindow(), totalItems));
    }

    /** Centered card for "database restore finished" — same card language as
     *  the other one-off system events, but a calmer entrance (no bounce) and
     *  a neutral/info tone instead of a festive one: this is a critical,
     *  rare action (it replaces all data), not something to celebrate. */
    public static void restauracionCompletada(Scene scene, String archivoNombre) {
        if (scene == null) return;
        Platform.runLater(() -> showRestauracion(scene.getWindow(), archivoNombre));
    }

    /** The tick of what was done, drawn: the green comes and the tick goes over it (1-dic-2026). */
    private static javafx.scene.Node palomita() {
        javafx.scene.shape.Circle lleno = new javafx.scene.shape.Circle(9, javafx.scene.paint.Color.web("#047857"));
        javafx.scene.shape.Polyline raya = new javafx.scene.shape.Polyline(-4, 0.4, -1.2, 3.2, 4.2, -2.8);
        raya.setStroke(javafx.scene.paint.Color.WHITE);
        raya.setStrokeWidth(2);
        raya.setFill(javafx.scene.paint.Color.TRANSPARENT);
        raya.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        raya.setStrokeLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        javafx.scene.Group g = new javafx.scene.Group(lleno, raya);
        if (!AnimationUtils.isEnabled()) return g;
        raya.getStrokeDashArray().setAll(14.0, 14.0);
        raya.setStrokeDashOffset(14);
        lleno.setScaleX(0.3);
        lleno.setScaleY(0.3);
        Timeline t = new Timeline(
            new KeyFrame(Duration.millis(240), new KeyValue(lleno.scaleXProperty(), 1, Interpolator.EASE_OUT), new KeyValue(lleno.scaleYProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(raya.strokeDashOffsetProperty(), 14)),
            new KeyFrame(Duration.millis(620), new KeyValue(raya.strokeDashOffsetProperty(), 0, Interpolator.EASE_BOTH)));
        t.play();
        return g;
    }

    private static void show(Window owner, String mensaje, Tipo tipo) {
        if (owner == null) return;
        if (activeToasts >= MAX_TOASTS) { pendingQueue.add(() -> show(owner, mensaje, tipo)); return; }

        String iconLiteral, toastClass, iconClass;
        switch (tipo) {
            case EXITO       -> { iconLiteral = "mdi2c-check-circle";      toastClass = "toast-success"; iconClass = "toast-icon-success"; }
            case ERROR       -> { iconLiteral = "mdi2c-close-circle";      toastClass = "toast-error";   iconClass = "toast-icon-error"; }
            case ADVERTENCIA -> { iconLiteral = "mdi2a-alert-circle";      toastClass = "toast-warning"; iconClass = "toast-icon-warning"; }
            default          -> { iconLiteral = "mdi2i-information-outline"; toastClass = "toast-info";  iconClass = "toast-icon-info"; }
        }

        FontIcon iconNode = new FontIcon(iconLiteral);
        iconNode.setIconSize(16);
        iconNode.getStyleClass().add(iconClass);

        StackPane iconBadge = new StackPane(tipo == Tipo.EXITO ? palomita() : iconNode);
        iconBadge.getStyleClass().addAll("toast-icon-badge", iconClass);

        Label lbl = new Label(mensaje);
        lbl.getStyleClass().add("toast-msg");
        lbl.setWrapText(true);
        lbl.setMaxWidth(390);
        HBox.setHgrow(lbl, javafx.scene.layout.Priority.ALWAYS);

        FontIcon closeBtn = new FontIcon("mdi2c-close");
        closeBtn.setIconSize(14);
        closeBtn.getStyleClass().add("toast-close");

        HBox box = new HBox(12, iconBadge, lbl, closeBtn);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(13, 16, 13, 16));
        box.getStyleClass().addAll("toast-box", toastClass);

        // Popup is not in the main scene, so apply stylesheet directly to the root node
        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);

        box.setOpacity(0);
        box.setTranslateY(-16);
        iconBadge.setScaleX(0.55);
        iconBadge.setScaleY(0.55);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);

        double x = owner.getX() + (owner.getWidth() - 500) / 2.0;
        double y = owner.getY() + 22 + (activeToasts * TOAST_OFFSET);
        activeToasts++;
        popup.show(owner, x, y);

        FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(200), box);
        fadeIn.setFromValue(0); fadeIn.setToValue(1);
        TranslateTransition slideIn = new TranslateTransition(AnimationUtils.duracion(200), box);
        slideIn.setFromY(-16); slideIn.setToY(0);
        slideIn.setInterpolator(Interpolator.EASE_OUT);
        ScaleTransition iconPop = new ScaleTransition(AnimationUtils.duracion(240), iconBadge);
        iconPop.setFromX(0.55); iconPop.setFromY(0.55);
        iconPop.setToX(1.0);   iconPop.setToY(1.0);
        iconPop.setInterpolator(Interpolator.EASE_OUT);

        // Reading time grows with the text: a two-line error needs longer than "Guardado".
        long base = (tipo == Tipo.ERROR || tipo == Tipo.ADVERTENCIA) ? 4500 : 2800;
        long ms = Math.min(12_000, base + 45L * Math.max(0, (mensaje == null ? 0 : mensaje.length()) - 40));
        // Screen readers get the message from the toast itself.
        box.setAccessibleRole(javafx.scene.AccessibleRole.TEXT);
        box.setAccessibleText((tipo == Tipo.ERROR ? "Error: " : tipo == Tipo.ADVERTENCIA ? "Aviso: " : "") + mensaje);
        PauseTransition pause = new PauseTransition(Duration.millis(ms));

        TranslateTransition slideOut = new TranslateTransition(AnimationUtils.duracion(260), box);
        slideOut.setToX(54);
        slideOut.setInterpolator(Interpolator.EASE_IN);
        FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(260), box);
        fadeOut.setFromValue(1); fadeOut.setToValue(0);
        ParallelTransition dismissAnim = new ParallelTransition(slideOut, fadeOut);
        dismissAnim.setOnFinished(e -> { popup.hide(); releaseSlot(); });

        ParallelTransition entrada = new ParallelTransition(fadeIn, slideIn, iconPop);
        SequentialTransition seq = new SequentialTransition(entrada, pause, dismissAnim);
        seq.play();
        // Reading a long one takes longer than its timer: the pointer on the
        // toast holds it (only during the reading pause, not mid-movement).
        box.setOnMouseEntered(e -> {
            double t = seq.getCurrentTime().toMillis(), ini = entrada.getTotalDuration().toMillis();
            if (seq.getStatus() == Animation.Status.RUNNING && t >= ini && t < ini + ms) seq.pause();
        });
        box.setOnMouseExited(e -> { if (seq.getStatus() == Animation.Status.PAUSED) seq.play(); });

        // Guards against a fast double-click: without it, a second click
        // during the 150ms quickFade below re-enters this handler and plays
        // a second fade whose onFinished decrements activeToasts a second
        // time for the same toast, throwing off the vertical stacking
        // offset of whichever toasts show next.
        boolean[] closing = { false };
        AccessibilityUtils.asButton(closeBtn, "Cerrar notificación");
        closeBtn.setOnMouseClicked(e -> {
            if (closing[0]) return;
            closing[0] = true;
            seq.stop();
            TranslateTransition quickSlide = new TranslateTransition(AnimationUtils.duracion(190), box);
            quickSlide.setToX(54);
            quickSlide.setInterpolator(Interpolator.EASE_IN);
            FadeTransition quickFade = new FadeTransition(AnimationUtils.duracion(190), box);
            quickFade.setFromValue(box.getOpacity()); quickFade.setToValue(0);
            ParallelTransition quickDismiss = new ParallelTransition(quickSlide, quickFade);
            quickDismiss.setOnFinished(ev -> { popup.hide(); releaseSlot(); });
            quickDismiss.play();
        });
    }

    /** Centered (not stacked with the corner toasts — this is a one-off,
     *  standalone celebration), a bit bigger than a normal toast, with a
     *  proper entrance flourish: the card pops in with a slight overshoot,
     *  then the arrow slides in and the destination chip pops in right after. */
    private static void showTransferencia(Window owner, String producto, String from, String to) {
        if (owner == null) return;

        FontIcon iconLbl = new FontIcon("mdi2c-check-circle");
        iconLbl.getStyleClass().add("transfer-cel-check");

        Label titleLbl = new Label("Transferencia registrada");
        titleLbl.getStyleClass().add("transfer-cel-title");

        Label productLbl = new Label(producto != null ? producto : "");
        productLbl.getStyleClass().add("transfer-cel-product");
        productLbl.setWrapText(true);

        // Vertical route (origen ↓ destino): área names are long ("Comunicación
        // Social y Marketing Digital"), and side by side they were cut to "Direcció…"
        // with the arrow squeezed into "…". Each chip gets the full width and wraps.
        Label fromLbl = routeChip("De", from, "transfer-cel-chip-from");
        FontIcon arrowLbl = new FontIcon("mdi2a-arrow-down");
        arrowLbl.setIconSize(18);
        arrowLbl.getStyleClass().add("transfer-cel-arrow");
        arrowLbl.setTranslateY(-8);
        arrowLbl.setOpacity(0);
        Label toLbl = routeChip("A", to, "transfer-cel-chip-to");
        toLbl.setScaleX(0.6); toLbl.setScaleY(0.6);
        toLbl.setOpacity(0);
        javafx.scene.layout.VBox routeRow = new javafx.scene.layout.VBox(6, fromLbl, arrowLbl, toLbl);
        routeRow.setAlignment(Pos.CENTER);
        routeRow.setFillWidth(true);

        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(10, iconLbl, titleLbl, productLbl, routeRow);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(22, 26, 22, 26));
        box.setPrefWidth(360);
        box.setMaxWidth(360);
        box.getStyleClass().add("transfer-cel-card");

        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);

        box.setOpacity(0);
        box.setScaleX(0.85); box.setScaleY(0.85);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);
        popup.show(owner, owner.getX() + owner.getWidth() / 2.0, owner.getY() + owner.getHeight() / 2.0);

        // Re-center now that the box has a real width/height, then start
        // the entrance animation — width/height are 0 until after the first
        // layout pass, so this has to happen post-show.
        Platform.runLater(() -> {
            popup.setX(owner.getX() + (owner.getWidth() - box.getWidth()) / 2.0);
            popup.setY(owner.getY() + (owner.getHeight() - box.getHeight()) / 2.0);

            ScaleTransition popIn = new ScaleTransition(AnimationUtils.duracion(340), box);
            popIn.setToX(1.04); popIn.setToY(1.04);
            popIn.setInterpolator(Interpolator.EASE_OUT);
            ScaleTransition settle = new ScaleTransition(AnimationUtils.duracion(140), box);
            settle.setToX(1); settle.setToY(1);
            settle.setInterpolator(Interpolator.EASE_IN);
            FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(260), box);
            fadeIn.setToValue(1);

            TranslateTransition arrowSlide = new TranslateTransition(AnimationUtils.duracion(280), arrowLbl);
            arrowSlide.setToY(0);
            arrowSlide.setDelay(Duration.millis(260));
            arrowSlide.setInterpolator(Interpolator.EASE_OUT);
            FadeTransition arrowFade = new FadeTransition(AnimationUtils.duracion(220), arrowLbl);
            arrowFade.setToValue(1);
            arrowFade.setDelay(Duration.millis(260));

            ScaleTransition toPop = new ScaleTransition(AnimationUtils.duracion(280), toLbl);
            toPop.setToX(1.12); toPop.setToY(1.12);
            toPop.setDelay(Duration.millis(440));
            toPop.setInterpolator(Interpolator.EASE_OUT);
            ScaleTransition toSettle = new ScaleTransition(AnimationUtils.duracion(140), toLbl);
            toSettle.setToX(1); toSettle.setToY(1);
            toSettle.setDelay(Duration.millis(720));
            toSettle.setInterpolator(Interpolator.EASE_IN);
            FadeTransition toFade = new FadeTransition(AnimationUtils.duracion(220), toLbl);
            toFade.setToValue(1);
            toFade.setDelay(Duration.millis(440));

            FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(280), box);
            fadeOut.setToValue(0);
            fadeOut.setOnFinished(e -> popup.hide());

            new SequentialTransition(
                new ParallelTransition(fadeIn, new SequentialTransition(popIn, settle),
                    arrowSlide, arrowFade, toPop, toSettle, toFade),
                new PauseTransition(Duration.millis(1900)),
                fadeOut
            ).play();
        });
    }

    private static Label routeChip(String prefijo, String area, String styleClass) {
        Label chip = new Label(prefijo + ":  " + (area != null && !area.isBlank() ? area : "—"));
        chip.getStyleClass().add(styleClass);
        chip.setWrapText(true);
        chip.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        chip.setAlignment(Pos.CENTER);
        chip.setMaxWidth(Double.MAX_VALUE);
        chip.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        return chip;
    }

    /** Centered pop-in card, simpler than {@link #showTransferencia} (no
     *  route chips) — just icon, title and a subtitle with the item count. */
    private static void showConteoOk(Window owner, int totalItems) {
        if (owner == null) return;

        FontIcon iconLbl = new FontIcon("mdi2c-check-circle");
        iconLbl.getStyleClass().add("transfer-cel-check");

        Label titleLbl = new Label("Conteo completado");
        titleLbl.getStyleClass().add("transfer-cel-title");

        Label subtitleLbl = new Label("Sin diferencias en " + FormatUtils.plural(totalItems, "bien", "bienes"));
        subtitleLbl.getStyleClass().add("transfer-cel-product");
        subtitleLbl.setWrapText(true);

        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(9, iconLbl, titleLbl, subtitleLbl);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(22, 30, 22, 30));
        box.setMaxWidth(340);
        box.getStyleClass().add("transfer-cel-card");

        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);

        box.setOpacity(0);
        box.setScaleX(0.85); box.setScaleY(0.85);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);
        popup.show(owner, owner.getX() + owner.getWidth() / 2.0, owner.getY() + owner.getHeight() / 2.0);

        Platform.runLater(() -> {
            popup.setX(owner.getX() + (owner.getWidth() - box.getWidth()) / 2.0);
            popup.setY(owner.getY() + (owner.getHeight() - box.getHeight()) / 2.0);

            ScaleTransition popIn = new ScaleTransition(AnimationUtils.duracion(340), box);
            popIn.setToX(1.04); popIn.setToY(1.04);
            popIn.setInterpolator(Interpolator.EASE_OUT);
            ScaleTransition settle = new ScaleTransition(AnimationUtils.duracion(140), box);
            settle.setToX(1); settle.setToY(1);
            settle.setInterpolator(Interpolator.EASE_IN);
            FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(260), box);
            fadeIn.setToValue(1);

            FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(280), box);
            fadeOut.setToValue(0);
            fadeOut.setOnFinished(e -> popup.hide());

            new SequentialTransition(
                new ParallelTransition(fadeIn, new SequentialTransition(popIn, settle)),
                new PauseTransition(Duration.millis(1700)),
                fadeOut
            ).play();
        });
    }

    /** Calmer cousin of {@link #showConteoOk}: no bounce overshoot on entry
     *  (a plain fade+scale-up feels more "confirmed" than "celebrated"), an
     *  info-blue icon instead of success-green, and a longer hold time since
     *  the restart reminder in the subtitle actually needs to be read. */
    private static void showRestauracion(Window owner, String archivoNombre) {
        if (owner == null) return;

        FontIcon iconLbl = new FontIcon("mdi2s-shield-check-outline");
        iconLbl.setIconSize(26);
        iconLbl.getStyleClass().add("toast-icon-info");

        Label titleLbl = new Label("Base de datos restaurada");
        titleLbl.getStyleClass().add("transfer-cel-title");

        Label subtitleLbl = new Label("Desde \"" + (archivoNombre != null ? archivoNombre : "") + "\" — "
            + "reinicia la aplicación para ver los datos actualizados");
        subtitleLbl.getStyleClass().add("transfer-cel-product");
        subtitleLbl.setWrapText(true);
        subtitleLbl.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(9, iconLbl, titleLbl, subtitleLbl);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(22, 30, 22, 30));
        box.setMaxWidth(360);
        box.getStyleClass().add("transfer-cel-card");

        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);

        box.setOpacity(0);
        box.setScaleX(0.94); box.setScaleY(0.94);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);
        popup.show(owner, owner.getX() + owner.getWidth() / 2.0, owner.getY() + owner.getHeight() / 2.0);

        Platform.runLater(() -> {
            popup.setX(owner.getX() + (owner.getWidth() - box.getWidth()) / 2.0);
            popup.setY(owner.getY() + (owner.getHeight() - box.getHeight()) / 2.0);

            ScaleTransition growIn = new ScaleTransition(AnimationUtils.duracion(240), box);
            growIn.setToX(1); growIn.setToY(1);
            growIn.setInterpolator(Interpolator.EASE_OUT);
            FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(240), box);
            fadeIn.setToValue(1);

            FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(280), box);
            fadeOut.setToValue(0);
            fadeOut.setOnFinished(e -> popup.hide());

            new SequentialTransition(
                new ParallelTransition(fadeIn, growIn),
                new PauseTransition(Duration.millis(3400)),
                fadeOut
            ).play();
        });
    }

    private static void showConAccionCountdown(Window owner, String mensaje, String btnLabel, Runnable onAction) {
        if (owner == null) return;
        if (activeToasts >= MAX_TOASTS) {
            pendingQueue.add(() -> showConAccionCountdown(owner, mensaje, btnLabel, onAction));
            return;
        }

        FontIcon iconLbl = new FontIcon("mdi2c-check-circle");
        iconLbl.setIconSize(16);
        iconLbl.getStyleClass().add("toast-icon-success");
        StackPane iconBadge = new StackPane(palomita());
        iconBadge.getStyleClass().addAll("toast-icon-badge", "toast-icon-success");

        Label lbl = new Label(mensaje);
        lbl.getStyleClass().add("toast-msg");
        lbl.setWrapText(true);
        lbl.setMaxWidth(220);
        HBox.setHgrow(lbl, Priority.ALWAYS);

        javafx.scene.control.Button actionBtn = new javafx.scene.control.Button(btnLabel);
        actionBtn.getStyleClass().add("toast-action-btn");

        FontIcon closeIcon = new FontIcon("mdi2c-close");
        closeIcon.setIconSize(14);
        closeIcon.getStyleClass().add("toast-close");

        HBox content = new HBox(10, iconBadge, lbl, actionBtn, closeIcon);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(13, 16, 13, 16));
        content.getStyleClass().addAll("toast-box", "toast-success", "toast-box-top");

        ProgressBar countdownBar = new ProgressBar(1.0);
        countdownBar.getStyleClass().add("toast-countdown");
        countdownBar.setMaxWidth(Double.MAX_VALUE);
        countdownBar.setPrefHeight(4);
        countdownBar.setMaxHeight(4);
        countdownBar.setMinHeight(4);

        VBox box = new VBox(0, content, countdownBar);

        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);

        box.setOpacity(0);
        box.setTranslateY(-16);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);

        double x = owner.getX() + (owner.getWidth() - 500) / 2.0;
        double y = owner.getY() + 22 + (activeToasts * TOAST_OFFSET);
        activeToasts++;
        popup.show(owner, x, y);

        FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(200), box);
        fadeIn.setFromValue(0); fadeIn.setToValue(1);
        TranslateTransition slideIn = new TranslateTransition(AnimationUtils.duracion(200), box);
        slideIn.setFromY(-16); slideIn.setToY(0);
        slideIn.setInterpolator(Interpolator.EASE_OUT);
        new ParallelTransition(fadeIn, slideIn).play();

        Timeline countdown = new Timeline(
            new KeyFrame(Duration.ZERO,      new KeyValue(countdownBar.progressProperty(), 1.0)),
            new KeyFrame(Duration.seconds(SEGUNDOS_PARA_DESHACER), new KeyValue(countdownBar.progressProperty(), 0.0, Interpolator.LINEAR))
        );

        TranslateTransition slideOut = new TranslateTransition(AnimationUtils.duracion(260), box);
        slideOut.setToX(54);
        slideOut.setInterpolator(Interpolator.EASE_IN);
        FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(260), box);
        fadeOut.setFromValue(1); fadeOut.setToValue(0);
        ParallelTransition dismissAnim = new ParallelTransition(slideOut, fadeOut);
        dismissAnim.setOnFinished(e -> { popup.hide(); releaseSlot(); });
        countdown.setOnFinished(e -> dismissAnim.play());
        countdown.play();
        pausarConElMouse(box, countdown);

        boolean[] closing = { false };
        Runnable dismiss = () -> {
            if (closing[0]) return;
            closing[0] = true;
            countdown.stop();
            TranslateTransition qs = new TranslateTransition(AnimationUtils.duracion(190), box);
            qs.setToX(54); qs.setInterpolator(Interpolator.EASE_IN);
            FadeTransition qf = new FadeTransition(AnimationUtils.duracion(190), box);
            qf.setFromValue(box.getOpacity()); qf.setToValue(0);
            ParallelTransition qd = new ParallelTransition(qs, qf);
            qd.setOnFinished(ev -> { popup.hide(); releaseSlot(); });
            qd.play();
        };

        Runnable accion = () -> { dismiss.run(); onAction.run(); };
        actionBtn.setOnAction(e -> accion.run());
        closeIcon.setOnMouseClicked(e -> dismiss.run());
        AccessibilityUtils.asButton(closeIcon, "Cerrar notificación");
        ofrecerDeshacer(owner, btnLabel, actionBtn, accion);
        popup.setOnHidden(e -> retirarDeshacer(accion));
    }

    private static void showConAccion(Window owner, String mensaje, String btnLabel, Runnable onAction, Tipo tipo) {
        if (owner == null) return;
        if (activeToasts >= MAX_TOASTS) {
            pendingQueue.add(() -> showConAccion(owner, mensaje, btnLabel, onAction, tipo));
            return;
        }

        String iconLiteral, toastClass, iconClass;
        switch (tipo) {
            case ERROR       -> { iconLiteral = "mdi2c-close-circle";      toastClass = "toast-error";   iconClass = "toast-icon-error"; }
            case ADVERTENCIA -> { iconLiteral = "mdi2a-alert-circle";      toastClass = "toast-warning"; iconClass = "toast-icon-warning"; }
            default          -> { iconLiteral = "mdi2c-check-circle";      toastClass = "toast-success"; iconClass = "toast-icon-success"; }
        }

        FontIcon iconLbl = new FontIcon(iconLiteral);
        iconLbl.setIconSize(16);
        iconLbl.getStyleClass().add(iconClass);
        StackPane iconBadge = new StackPane(tipo == Tipo.ERROR || tipo == Tipo.ADVERTENCIA ? iconLbl : palomita());
        iconBadge.getStyleClass().addAll("toast-icon-badge", iconClass);

        Label lbl = new Label(mensaje);
        lbl.getStyleClass().add("toast-msg");
        lbl.setWrapText(true);
        lbl.setMaxWidth(220);
        HBox.setHgrow(lbl, javafx.scene.layout.Priority.ALWAYS);

        javafx.scene.control.Button actionBtn = new javafx.scene.control.Button(btnLabel);
        actionBtn.getStyleClass().add("toast-action-btn");

        FontIcon closeBtn = new FontIcon("mdi2c-close");
        closeBtn.setIconSize(14);
        closeBtn.getStyleClass().add("toast-close");

        HBox box = new HBox(10, iconBadge, lbl, actionBtn, closeBtn);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(13, 16, 13, 16));
        box.getStyleClass().addAll("toast-box", toastClass);

        box.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(box);

        box.setOpacity(0);
        box.setTranslateY(-16);

        Popup popup = new Popup();
        popup.setAutoHide(false);
        popup.getContent().add(box);

        double x = owner.getX() + (owner.getWidth() - 500) / 2.0;
        double y = owner.getY() + 22 + (activeToasts * TOAST_OFFSET);
        activeToasts++;
        popup.show(owner, x, y);

        FadeTransition fadeIn = new FadeTransition(AnimationUtils.duracion(200), box);
        fadeIn.setFromValue(0); fadeIn.setToValue(1);
        TranslateTransition slideIn = new TranslateTransition(AnimationUtils.duracion(200), box);
        slideIn.setFromY(-16); slideIn.setToY(0);
        slideIn.setInterpolator(Interpolator.EASE_OUT);
        PauseTransition pause = new PauseTransition(Duration.millis(8000));
        TranslateTransition slideOut = new TranslateTransition(AnimationUtils.duracion(260), box);
        slideOut.setToX(54);
        slideOut.setInterpolator(Interpolator.EASE_IN);
        FadeTransition fadeOut = new FadeTransition(AnimationUtils.duracion(260), box);
        fadeOut.setFromValue(1); fadeOut.setToValue(0);
        ParallelTransition dismissAnim = new ParallelTransition(slideOut, fadeOut);
        dismissAnim.setOnFinished(e -> { popup.hide(); releaseSlot(); });

        SequentialTransition seq = new SequentialTransition(
            new ParallelTransition(fadeIn, slideIn), pause, dismissAnim);
        seq.play();
        pausarConElMouse(box, seq);

        Runnable dismiss = () -> {
            seq.stop();
            TranslateTransition qs = new TranslateTransition(AnimationUtils.duracion(190), box);
            qs.setToX(54); qs.setInterpolator(Interpolator.EASE_IN);
            FadeTransition qf = new FadeTransition(AnimationUtils.duracion(190), box);
            qf.setFromValue(box.getOpacity()); qf.setToValue(0);
            ParallelTransition qd = new ParallelTransition(qs, qf);
            qd.setOnFinished(ev -> { popup.hide(); releaseSlot(); });
            qd.play();
        };

        Runnable accion = () -> { dismiss.run(); onAction.run(); };
        actionBtn.setOnAction(e -> accion.run());
        closeBtn.setOnMouseClicked(e -> dismiss.run());
        AccessibilityUtils.asButton(closeBtn, "Cerrar notificación");
        ofrecerDeshacer(owner, btnLabel, actionBtn, accion);
        popup.setOnHidden(e -> retirarDeshacer(accion));
    }

    // ── Deshacer from the keyboard, and time to read ───────────────────────
    // A toast lives in a popup that never takes the keyboard focus, so its
    // "Deshacer" could only be clicked. Ctrl+Z runs the newest one still on
    // screen (inside a text field Ctrl+Z keeps undoing the typing: the field
    // consumes it first). And a toast waits while the mouse is over it, so
    // whoever goes for the button doesn't see it leave under the pointer.

    private static Runnable deshacerVigente;

    private static void ofrecerDeshacer(Window owner, String btnLabel, javafx.scene.control.Button boton, Runnable accion) {
        if (btnLabel == null || !btnLabel.toLowerCase(java.util.Locale.ROOT).contains("deshacer")) return;
        Scene escena = owner.getScene();
        if (escena == null) return;
        deshacerVigente = accion;
        boton.setTooltip(new javafx.scene.control.Tooltip("Ctrl+Z"));
        boton.setAccessibleHelp("También con Ctrl+Z");
        if (escena.getProperties().putIfAbsent("sibim.toast.deshacer", Boolean.TRUE) != null) return;
        escena.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != javafx.scene.input.KeyCode.Z || !e.isShortcutDown() || e.isShiftDown() || e.isAltDown()) return;
            Runnable r = deshacerVigente;
            if (r == null) return;
            deshacerVigente = null;
            e.consume();
            r.run();
        });
    }

    private static void retirarDeshacer(Runnable accion) {
        if (deshacerVigente == accion) deshacerVigente = null;
    }

    private static void pausarConElMouse(javafx.scene.Node caja, Animation reloj) {
        // Only while it is fully shown: caught half-way out it would stay half-faded.
        caja.setOnMouseEntered(e -> { if (reloj.getStatus() == Animation.Status.RUNNING && caja.getOpacity() > 0.99) reloj.pause(); });
        caja.setOnMouseExited(e -> { if (reloj.getStatus() == Animation.Status.PAUSED) reloj.play(); });
    }
}
