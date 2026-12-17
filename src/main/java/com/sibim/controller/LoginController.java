package com.sibim.controller;

import com.sibim.MainApp;
import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.service.AuthService;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.controller.dialogs.CambiarPasswordDialog;
import org.kordamp.ikonli.javafx.FontIcon;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private TextField passwordRevealField;
    @FXML private Button btnTogglePassword;
    @FXML private FontIcon iconTogglePassword;
    @FXML private Button loginButton;
    @FXML private Label errorLabel;
    @FXML private StackPane brandPanel;
    @FXML private VBox formPanel;
    @FXML private VBox testAccountsBox;
    @FXML private StackPane brandLogoBadge;
    @FXML private VBox brandGrupo;
    @FXML private javafx.scene.layout.Pane cajaGrande;
    @FXML private javafx.scene.text.TextFlow frase;
    @FXML private javafx.scene.layout.Region rayita;
    @FXML private Label lblPie, lblSaludo;
    @FXML private VBox formHeader;
    @FXML private VBox usernameBox;
    @FXML private VBox passwordBox;
    @FXML private Label lblCapsLock;

    private final AuthService authService = new AuthService();
    private int failedAttempts = 0;
    private Timeline lockoutTimer = null;
    private PauseTransition errorDismiss = null;

    @FXML
    public void initialize() {
        errorLabel.setVisible(false);

        // The form no wider than a form: maximized at 1366 px its fields were 840 px wide.
        // The panel keeps its background; the margins grow and the fields stay centered.
        if (formPanel != null) formPanel.widthProperty().addListener((o, antes, ancho) -> {
            double lado = Math.max(64, (ancho.doubleValue() - 460) / 2);
            formPanel.setPadding(new javafx.geometry.Insets(64, lado, 64, lado));
        });

        // Show/hide password — PasswordField itself can't reveal its text,
        // so passwordRevealField is a plain TextField kept in sync and
        // swapped in visually; passwordField.getText() (what handleLogin
        // reads) stays correct either way since they're bound together.
        if (passwordRevealField != null && btnTogglePassword != null) {
            passwordRevealField.textProperty().bindBidirectional(passwordField.textProperty());
            // An icon only: its name, for a screen reader, says what it does now (18-nov-2026).
            btnTogglePassword.setAccessibleText("Mostrar contraseña");
            btnTogglePassword.setOnAction(e -> {
                boolean revealing = !passwordRevealField.isVisible();
                passwordField.setVisible(!revealing);
                passwordField.setManaged(!revealing);
                passwordRevealField.setVisible(revealing);
                passwordRevealField.setManaged(revealing);
                if (iconTogglePassword != null)
                    iconTogglePassword.setIconLiteral(revealing ? "mdi2e-eye-off-outline" : "mdi2e-eye-outline");
                Tooltip.install(btnTogglePassword,
                    new Tooltip(revealing ? "Ocultar contraseña" : "Mostrar contraseña"));
                btnTogglePassword.setAccessibleText(revealing ? "Ocultar contraseña" : "Mostrar contraseña");
                (revealing ? passwordRevealField : passwordField).requestFocus();
                (revealing ? passwordRevealField : passwordField).end();
            });
        }

        // Test-account quick-fill only makes sense against the seeded demo
        // data — a real deployment with a production Postgres has no such
        // accounts, and shipping visible real passwords is bad hygiene.
        if (testAccountsBox != null && !DatabaseConfig.isDemoMode()) {
            testAccountsBox.setVisible(false);
            testAccountsBox.setManaged(false);
        }

        // Enter-to-submit already comes for free from onAction="#handleLogin"
        // on both fields in login.fxml (TextField/PasswordField fire an
        // ActionEvent on Enter natively) — a redundant KEY_PRESSED handler
        // here used to fire handleLogin() a second time for the same
        // keypress, submitting the login (and everything MainController does
        // once on startup — toasts, audit log, timers) twice.

        // Clear error style on typing
        usernameField.textProperty().addListener((obs, o, n) -> {
            if (!n.isBlank()) usernameField.getStyleClass().remove("field-error");
        });
        passwordField.textProperty().addListener((obs, o, n) -> {
            if (!n.isBlank()) passwordField.getStyleClass().remove("field-error");
        });

        // Caps Lock warning — checked on focus and on every key stroke in both password fields
        // JavaFX's own reading: with AWT's the warning showed with the key off (30-oct-2026).
        // Not knowing is not a reason to warn.
        java.util.function.Supplier<Boolean> isCapsOn = () ->
            javafx.application.Platform.isKeyLocked(javafx.scene.input.KeyCode.CAPS).orElse(false);
        javafx.event.EventHandler<javafx.scene.input.KeyEvent> capsCheck = e -> {
            boolean on = isCapsOn.get();
            if (lblCapsLock != null) {
                lblCapsLock.setVisible(on);
                lblCapsLock.setManaged(on);
            }
        };
        // On release too: while the key goes down the state is still the old one, so
        // turning it off left the warning up until the next key.
        passwordField.setOnKeyPressed(capsCheck);
        passwordField.setOnKeyReleased(capsCheck);
        passwordRevealField.setOnKeyPressed(capsCheck);
        passwordRevealField.setOnKeyReleased(capsCheck);
        passwordField.focusedProperty().addListener((obs, o, focused) -> {
            if (lblCapsLock == null) return;
            if (focused) { boolean on = isCapsOn.get(); lblCapsLock.setVisible(on); lblCapsLock.setManaged(on); }
            else          { lblCapsLock.setVisible(false); lblCapsLock.setManaged(false); }
        });

        // The last account that entered on this PC is already written (11-nov-2026: 14 failed
        // sign-ins in two weeks were "superusario" and "supurusuario"); the cursor goes to
        // the password. Another account is typed over it.
        String recordado = UltimoUsuario.leer();
        if (recordado != null && usernameField.getText().isBlank()) {
            usernameField.setText(recordado);
            javafx.application.Platform.runLater(passwordField::requestFocus);
        }

        String saludo = DashboardController.getBienvenida();
        lblSaludo.setText(saludo.endsWith(",") ? saludo.substring(0, saludo.length() - 1) : saludo);
        lblPie.setText("H. Ayuntamiento de Ixmiquilpan  ·  v" + com.sibim.util.UpdateChecker.currentVersion());
        javafx.scene.Group marca = new javafx.scene.Group(com.sibim.util.MarcaSibim.llena(javafx.scene.paint.Color.WHITE));
        marca.setScaleX(30 / 24.0);
        marca.setScaleY(30 / 24.0);
        brandLogoBadge.getChildren().setAll(marca);

        playEntrance();
    }

    /** The user name of the last sign-in on this PC (not the password). */
    static final class UltimoUsuario {
        private static final String NODO = "sibim/login", CLAVE = "ultimoUsuario";
        private UltimoUsuario() {}
        static String leer() {
            try {
                String u = java.util.prefs.Preferences.userRoot().node(NODO).get(CLAVE, null);
                return u == null || u.isBlank() ? null : u;
            } catch (Exception | Error e) {
                return null;
            }
        }
        static void guardar(String usuario) {
            try {
                java.util.prefs.Preferences.userRoot().node(NODO).put(CLAVE, usuario.trim());
            } catch (Exception | Error ignored) {
                // a PC that can't keep preferences just asks for the name again
            }
        }
    }

    /** From the splash, its dark becomes the panel and the form comes in beside it (MainApp moves both and
     *  the mark): here, what comes after. From inside the system (signing out), the panels come in by the sides. */
    private void playEntrance() {
        boolean delInicio = com.sibim.util.Entrada.delInicio();
        int despues = delInicio ? 900 : 420;
        if (!delInicio) {
            AnimationUtils.fadeInLeft(brandPanel, 480, 0);
            AnimationUtils.fadeInRight(formPanel, 480, 140);
        }
        AnimationUtils.fadeInUp(frase, 420, despues);
        AnimationUtils.fadeInUp(lblPie, 420, despues + 260);
        AnimationUtils.fadeInUp(formHeader,  320, despues - 420);
        AnimationUtils.fadeInUp(usernameBox, 320, despues - 330);
        AnimationUtils.fadeInUp(passwordBox, 320, despues - 240);
        AnimationUtils.fadeInUp(loginButton, 320, despues - 150);
        dibujarCajaGrande(despues - 100);
        if (AnimationUtils.isEnabled()) {
            javafx.scene.transform.Scale crece = new javafx.scene.transform.Scale(0, 1, 0, 0);
            rayita.getTransforms().add(crece);
            Timeline t = new Timeline(
                new KeyFrame(Duration.millis(despues + 200), new KeyValue(crece.xProperty(), 0)),
                new KeyFrame(Duration.millis(despues + 800), new KeyValue(crece.xProperty(), 1, Interpolator.EASE_OUT)));
            t.play();
        }
    }

    /** The box behind the panel, very big and faint, drawn line by line. */
    private void dibujarCajaGrande(int desde) {
        double lado = 430;
        javafx.scene.Group trazos = com.sibim.util.MarcaSibim.trazos(javafx.scene.paint.Color.web("#F0BCCB", 0.15), 0.26);
        trazos.getTransforms().add(new javafx.scene.transform.Scale(lado / 24, lado / 24, 0, 0));
        cajaGrande.getChildren().setAll(trazos);
        // Part of it out of the panel, below and at the right.
        javafx.beans.value.ChangeListener<Number> alMedir = (o, a, b) -> {
            trazos.setLayoutX(cajaGrande.getWidth() - lado * 0.68);
            trazos.setLayoutY(cajaGrande.getHeight() - lado * 0.74);
        };
        cajaGrande.widthProperty().addListener(alMedir);
        cajaGrande.heightProperty().addListener(alMedir);
        javafx.scene.shape.Rectangle recorte = new javafx.scene.shape.Rectangle();
        recorte.widthProperty().bind(cajaGrande.widthProperty());
        recorte.heightProperty().bind(cajaGrande.heightProperty());
        cajaGrande.setClip(recorte);
        if (!AnimationUtils.isEnabled()) return;
        Timeline t = new Timeline();
        com.sibim.util.MarcaSibim.dibuja(t, trazos, desde, 2200);
        t.play();
    }

    @FXML
    private void handleLogin() {
        if (loginButton.isDisabled()) return; // already submitting — ignore a second trigger
        String username = usernameField.getText().trim();
        String password = passwordField.getText();

        // Visual validation: highlight empty fields
        boolean hasError = false;
        if (username.isBlank()) {
            usernameField.getStyleClass().add("field-error");
            hasError = true;
        } else {
            usernameField.getStyleClass().remove("field-error");
        }
        if (password.isBlank()) {
            passwordField.getStyleClass().add("field-error");
            hasError = true;
        } else {
            passwordField.getStyleClass().remove("field-error");
        }
        if (hasError) {
            showError("Por favor ingresa usuario y contraseña");
            return;
        }

        setLoading(true);

        Task<com.sibim.service.AuthService.LoginResult> task = new Task<>() {
            /** For an administrator: on how many PCs the account was used lately (17-dic-2026). */
            private volatile int equipos = 1;
            @Override protected com.sibim.service.AuthService.LoginResult call() throws Exception {
                com.sibim.service.AuthService.LoginResult r = authService.login(username, password);
                Usuario u = SessionManager.getCurrentUser();
                if (u != null && SessionManager.isAdmin())
                    equipos = new com.sibim.service.AccesosEquipoService()
                        .equiposRecientes(u.getId(), com.sibim.service.AccesosEquipoService.DIAS_COMPARTIDA);
                return r;
            }
            @Override protected void succeeded() {
                com.sibim.service.AuthService.LoginResult result = getValue();
                Usuario user = SessionManager.getCurrentUser();
                UltimoUsuario.guardar(username);
                // Can't push a password change anywhere while offline (user
                // management isn't in the sync scope — see the offline-mode
                // plan), so the mandatory dialog is deferred rather than
                // shown against a change that would just be lost. The
                // account keeps its known temporary password until they log
                // in again with a real connection.
                boolean canChangePassword = !com.sibim.db.DatabaseConfig.isOfflineMode();
                if (user != null && user.isDebeCambiarPassword() && canChangePassword) {
                    setLoading(false);
                    CambiarPasswordDialog.mostrarObligatorio(user,
                        () -> entrar(null),
                        () -> {
                            SessionManager.logout();
                            passwordField.clear();
                        });
                } else {
                    if (!pedirOperador(user, equipos)) {
                        setLoading(false);
                        SessionManager.logout();
                        passwordField.clear();
                        return;
                    }
                    entrar(result);
                }
            }
            @Override protected void failed() {
                setLoading(false);
                Throwable ex = getException();
                showError(ex.getMessage() != null ? ex.getMessage() : "Error desconocido");
                passwordField.clear();
                passwordField.requestFocus();
                failedAttempts++;
                if (failedAttempts >= 5) {
                    startLockout();
                }
            }
        };
        com.sibim.util.AppExecutor.submit(task);
    }

    /** The button turns green, «Bienvenido», and then the system. */
    private void entrar(com.sibim.service.AuthService.LoginResult result) {
        loginButton.setDisable(true);
        loginButton.getStyleClass().remove("login-btn-ocupado");
        if (!loginButton.getStyleClass().contains("login-btn-listo")) loginButton.getStyleClass().add("login-btn-listo");
        loginButton.setText("Bienvenido");
        loginButton.setGraphic(new FontIcon("mdi2c-check"));
        loginButton.setGraphicTextGap(8);
        PauseTransition verlo = new PauseTransition(Duration.millis(AnimationUtils.isEnabled() ? 520 : 1));
        verlo.setOnFinished(e -> {
            try {
                MainApp.showMain();
                if (result != null && result.hasWarning())
                    javafx.application.Platform.runLater(() ->
                        com.sibim.util.NotificacionUtil.advertencia(
                            com.sibim.MainApp.getPrimaryStage().getScene(),
                            result.offlineWarning()));
            } catch (Exception ex) {
                setLoading(false);
                showError("No se pudo cargar la pantalla principal");
            }
        });
        verlo.play();
    }

    /** A shared área account is used by several people: who it is goes into
     *  the records. Asked at every sign-in, with the last name used on this PC
     *  already typed in — remembered without asking, the changes of whoever
     *  sat down next went under the previous person's name. False if they
     *  cancel the question (back to the login).
     *  17-dic-2026: also an administrator account used on several PCs.
     *  @param equipos on how many PCs the account was used lately (1 for an área's) */
    private boolean pedirOperador(Usuario user, int equipos) {
        if (user == null) return true;
        boolean deArea = com.sibim.service.CuentasAreaService.CARGO_COMPARTIDA.equals(user.getCargo());
        boolean adminCompartida = OperadorDialog.esAdminCompartida(user, equipos);
        if (!deArea && !adminCompartida) return true;
        String recordado = com.sibim.session.OperadorRecordado.paraOfrecer(user.getId());
        var nombre = deArea ? OperadorDialog.preguntar(user.getNombre(), recordado)
                            : OperadorDialog.preguntarAdmin(user.getNombre(), equipos, recordado);
        nombre.ifPresent(n -> {
            SessionManager.setOperador(n);
            com.sibim.session.OperadorRecordado.recordar(user.getId(), n);
            OperadorDialog.registrar(user.getId(), n);
        });
        return nombre.isPresent();
    }

    @FXML
    private void onForgotPassword() {
        var dialog = com.sibim.util.DialogUtil.styledMessage(
            "mdi2l-lock-reset", "Restablecer contraseña", "Contacta al administrador del sistema",
            com.sibim.util.AppColors.PRIMARY_D, com.sibim.util.AppColors.INDIGO,
            "Para restablecer tu contraseña, contacta al administrador del sistema.\n\n"
            + "El administrador puede cambiarte la contraseña desde\n"
            + "Configuración → Usuarios → Cambiar contraseña.",
            MainApp.getPrimaryStage());
        dialog.getDialogPane().getButtonTypes().setAll(javafx.scene.control.ButtonType.OK);
        dialog.showAndWait();
    }

    @FXML private void fillAdmin()     { fill("superusuario",    "admin123456"); }
    @FXML private void fillSecretario(){ fill("secretario.demo", "sec123456"); }
    @FXML private void fillDireccion() { fill("direccion.demo",  "dir123456"); }

    private void fill(String user, String pass) {
        usernameField.setText(user);
        passwordField.setText(pass);
        passwordField.requestFocus();
    }

    // Both call sites (handleLogin direct path + Task.succeeded/failed) run on
    // the FX application thread, so Platform.runLater() is never needed here.
    private void showError(String msg) {
        if (errorDismiss != null) errorDismiss.stop();
        errorLabel.setText(msg);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        AnimationUtils.fadeIn(errorLabel, 200, 0);
        AnimationUtils.shake(passwordField);
        errorDismiss = new PauseTransition(Duration.seconds(5));
        errorDismiss.setOnFinished(e -> {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        });
        errorDismiss.play();
    }

    private void startLockout() {
        loginButton.setDisable(true);
        usernameField.setDisable(true);
        passwordField.setDisable(true);
        if (passwordRevealField != null) passwordRevealField.setDisable(true);
        final int[] remaining = {30};
        showError("Demasiados intentos fallidos. Espera 30 segundos…");
        lockoutTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (--remaining[0] <= 0) {
                lockoutTimer.stop();
                endLockout();
            } else {
                showError("Demasiados intentos fallidos. Espera " + remaining[0] + " segundos…");
            }
        }));
        lockoutTimer.setCycleCount(30);
        lockoutTimer.play();
    }

    private void endLockout() {
        loginButton.setDisable(false);
        usernameField.setDisable(false);
        passwordField.setDisable(false);
        if (passwordRevealField != null) passwordRevealField.setDisable(false);
        failedAttempts = 0;
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        usernameField.requestFocus();
    }

    private void setLoading(boolean loading) {
        loginButton.setDisable(loading);
        loginButton.getStyleClass().removeAll("login-btn-ocupado", "login-btn-listo");
        loginButton.setText(loading ? "Preparando tu inventario…" : "Ingresar al sistema");
        loginButton.setGraphic(null);
        if (loading) {
            loginButton.getStyleClass().add("login-btn-ocupado");
            ProgressIndicator gira = new ProgressIndicator();
            gira.setPrefSize(17, 17);
            gira.setMaxSize(17, 17);
            loginButton.setGraphic(gira);
            loginButton.setGraphicTextGap(10);
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }
}
