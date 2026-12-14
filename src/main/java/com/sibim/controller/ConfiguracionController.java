package com.sibim.controller;

import com.sibim.MainApp;
import com.sibim.controller.dialogs.OutboxErrorsDialog;
import com.sibim.controller.dialogs.UsuarioDialogFactory;
import com.sibim.db.DatabaseConfig;
import com.sibim.db.offline.SyncService;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.repository.ConteoRepository;
import com.sibim.repository.UsuarioRepository;
import com.sibim.service.BackupService;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppExecutor;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.EmptyStateUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import java.io.File;
import java.time.LocalDateTime;
import javafx.stage.FileChooser;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
public class ConfiguracionController {

    @FXML private VBox  profileCard;
    @FXML private VBox  sysInfoCard;
    @FXML private VBox  configCard;
    @FXML private Label lblNombreUsuario;
    @FXML private Label lblUsernameUsuario;
    @FXML private Label lblRolUsuario;
    @FXML private Label lblAreaUsuario;
    @FXML private Label lblAvatarPerfil;
    @FXML private Label lblDecoNombre;
    @FXML private Label lblDecoSub;
    @FXML private Label dotSistemaModo;
    @FXML private Label lblSistemaModo;
    @FXML private Label lblSistemaVersion;
    @FXML private Button btnPublicarActualizacion;
    @FXML private Button btnErroresEquipos;
    @FXML private Button btnConexionEquipo;
    @FXML private Label helpUsuarios;
    @FXML private Label helpAuditoria;
    @FXML private Label helpRespaldo;
    @FXML private Label lblSistemaHora;
    @FXML private Label lblConfigHint;

    @FXML private TextField                               tfNombreAyuntamiento;
    @FXML private TextField                               tfMunicipio;
    @FXML private TextField                               tfResponsable;
    @FXML private TextField                               tfCorreoContacto;
    @FXML private TextField                               tfRfc;
    @FXML private TextField                               tfDomicilio;
    @FXML private TextField                               tfFirmaElabora;
    @FXML private TextField                               tfFirmaVoBo;
    @FXML private TextField                               tfFirmaSindico, tfFirmaJefeInventarios, tfFirmaTesorero,
                                                          tfFirmaContador, tfFirmaPresidente;
    @FXML private TextField                               tfLogoPath;
    @FXML private Button                                  btnLogoPath;
    @FXML private Button                                  btnGuardarConfig;
    @FXML private Spinner<Integer>   spInactividadTimeout;

    @FXML private TableView<Usuario> usersTable;
    @FXML private TableColumn<Usuario, String>  colNombre;
    @FXML private TableColumn<Usuario, String>  colUsername;
    @FXML private TableColumn<Usuario, String>  colCargo;
    @FXML private TableColumn<Usuario, String>  colRol;
    @FXML private TableColumn<Usuario, String>  colArea;
    @FXML private TableColumn<Usuario, Boolean> colActivo;
    @FXML private VBox adminSection;
    @FXML private VBox auditSection;
    @FXML private VBox backupSection;
    @FXML private CheckBox chkAnimaciones;
    @FXML private CheckBox chkModoLigero;
    @FXML private Label lblModoLigeroAuto;
    @FXML private Button btnGenerarRespaldo;
    @FXML private Button btnRestaurar;
    @FXML private Button btnEditUser;
    @FXML private Button btnPasswordUser;
    @FXML private Button btnDeleteUser;
    @FXML private TextField userSearchField;
    @FXML private Button btnClearUserSearch;
    @FXML private ProgressIndicator usersSpinner;

    private boolean configDirty = false;

    private final UsuarioRepository usuarioRepo = new UsuarioRepository();
    private List<Usuario> allUsers = new ArrayList<>();
    private final AuditLogRepository auditRepo = new AuditLogRepository();
    private final ConteoRepository conteoRepo = new ConteoRepository();
    private final BackupService backupService = new BackupService();
    private final ConfiguracionRepository configRepo = new ConfiguracionRepository();
    private ConfiguracionBackupManager backupManager;

    @FXML
    public void initialize() {
        for (Label badge : new Label[]{ helpUsuarios, helpAuditoria, helpRespaldo }) {
            if (badge != null) DialogUtil.enableClickToShowTooltip(badge);
        }

        if (chkAnimaciones != null) chkAnimaciones.setSelected(AnimationUtils.preferido());
        if (chkModoLigero != null) chkModoLigero.setSelected(com.sibim.util.ModoLigero.activo());
        if (lblModoLigeroAuto != null) {
            boolean solo = com.sibim.util.ModoLigero.automatico();
            lblModoLigeroAuto.setVisible(solo);
            lblModoLigeroAuto.setManaged(solo);
        }

        Usuario me = SessionManager.getCurrentUser();
        if (me == null) return;
        String nombre = me.getNombre();
        lblNombreUsuario.setText(nombre);
        lblUsernameUsuario.setText("@" + me.getUsername());
        lblRolUsuario.setText(me.getRol().getEtiqueta());
        lblAreaUsuario.setText(me.getArea() != null ? me.getArea() : "—");
        if (lblAvatarPerfil != null && nombre != null && !nombre.isBlank()) {
            lblAvatarPerfil.setText(String.valueOf(nombre.charAt(0)).toUpperCase());
        }

        // System info — mirrors the status bar's own tri-state check
        // (MainController#updateStatusBar): this used to only ever check
        // isDemoMode(), so a PC working offline (real, unplanned case) saw
        // "Base de datos activa" with a green dot here — actively wrong at
        // exactly the moment a user most needs to know they're offline.
        if (lblSistemaVersion != null)
            lblSistemaVersion.setText("SIBIM v" + com.sibim.util.UpdateChecker.currentVersion());
        if (btnPublicarActualizacion != null) {
            boolean puede = SessionManager.isAdmin() && !DatabaseConfig.isDemoMode();
            btnPublicarActualizacion.setVisible(puede);
            btnPublicarActualizacion.setManaged(puede);
            if (btnErroresEquipos != null) { btnErroresEquipos.setVisible(puede); btnErroresEquipos.setManaged(puede); }
            if (btnConexionEquipo != null) { btnConexionEquipo.setVisible(puede); btnConexionEquipo.setManaged(puede); }
        }
        if (lblSistemaModo != null) {
            boolean demo    = DatabaseConfig.isDemoMode();
            boolean offline = DatabaseConfig.isOfflineMode();
            String texto, dotClass;
            if (offline) {
                texto = "Modo offline · " + FormatUtils.plural(SyncService.pendingCount(), "pendiente", "pendientes");
                dotClass = "dot-amber";
            } else if (demo) {
                texto = "Modo demostración";
                dotClass = "dot-amber";
            } else {
                texto = "Base de datos activa";
                dotClass = "dot-green";
            }
            lblSistemaModo.setText(texto);
            lblSistemaModo.getStyleClass().removeAll("sys-info-demo", "sys-info-ok");
            lblSistemaModo.getStyleClass().add((demo || offline) ? "sys-info-demo" : "sys-info-ok");
            if (dotSistemaModo != null) {
                dotSistemaModo.getStyleClass().removeAll("dot-amber", "dot-green");
                dotSistemaModo.getStyleClass().add(dotClass);
            }
        }
        if (lblSistemaHora != null)
            lblSistemaHora.setText(FormatUtils.formatDateTime(LocalDateTime.now()));

        boolean isAdmin = SessionManager.isAdmin();
        adminSection.setVisible(isAdmin);
        adminSection.setManaged(isAdmin);
        if (auditSection != null) {
            auditSection.setVisible(isAdmin);
            auditSection.setManaged(isAdmin);
        }
        if (backupSection != null) {
            backupSection.setVisible(isAdmin);
            backupSection.setManaged(isAdmin);
        }

        // Config card — only the admin sees it: an área saw a whole page of fields it couldn't
        // change and a grey «Guardar configuración» (11-dic-2026). The data still loads for the
        // badge of the profile card.
        loadConfigCard(isAdmin);
        if (configCard != null) {
            configCard.setVisible(isAdmin);
            configCard.setManaged(isAdmin);
            AnimationUtils.fadeInUp(configCard, 320, 105);
            configCard.sceneProperty().addListener((obs, old, scene) -> {
                if (scene == null) return;
                scene.getAccelerators().put(
                    new KeyCodeCombination(KeyCode.S,
                        KeyCombination.CONTROL_DOWN),
                    () -> { if (btnGuardarConfig != null && !btnGuardarConfig.isDisable()) onGuardarConfig(); }
                );
            });
        }

        // Entrance animations — cards cascade in from below
        if (profileCard  != null) AnimationUtils.fadeInUp(profileCard,  320,   0);
        if (sysInfoCard  != null) AnimationUtils.fadeInUp(sysInfoCard,  320,  70);
        if (isAdmin) {
            if (adminSection  != null) AnimationUtils.fadeInUp(adminSection,  320, 175);
            if (auditSection  != null) AnimationUtils.fadeInUp(auditSection,  320, 245);
            if (backupSection != null) AnimationUtils.fadeInUp(backupSection, 320, 315);
        }

        if (isAdmin) {
            areasBuilder = new ConfigAreasSectionBuilder(backupSection, this::refrescarAvisoFormatos)
                .conCapturarTitulares(() -> abrirDatosFormatos(com.sibim.controller.dialogs.DatosFormatosDialog.Seccion.TITULARES));
            areasBuilder.build();
            // «Completar datos» in the Inicio's Por hacer opens the window right away.
            String abrir = com.sibim.session.NavigationContext.consumePendingAbrir();
            if ("formatos".equals(abrir)) javafx.application.Platform.runLater(() -> abrirDatosFormatos(null));
            // Inicio › Por hacer › computers with an older SIBIM.
            if ("equipos".equals(abrir)) javafx.application.Platform.runLater(this::onEquiposPorCuenta);
            // The Novedades of 1.0.58 («Probarlo ahora»).
            if ("conexion".equals(abrir)) javafx.application.Platform.runLater(this::onConexionEquipo);
            if ("errores".equals(abrir)) javafx.application.Platform.runLater(this::onErroresEquipos);
        }

        if (isAdmin) {
            AppExecutor.submit(() -> {
                Map<String, String> cfg;
                try { cfg = configRepo.findAll(); }
                catch (Exception e) { cfg = Map.of(); }
                final var cfgFinal = cfg;
                javafx.application.Platform.runLater(() -> {
                    new ConfigEmailSectionBuilder(backupSection, configRepo).build(cfgFinal);
                    new ConfigSchedulerSectionBuilder(backupSection, configRepo).build(cfgFinal);
                    ConfigIndice.actualizar(profileCard);
                });
            });
        }
        javafx.application.Platform.runLater(() -> ConfigIndice.actualizar(profileCard));

        if (isAdmin) {
            setupUsersTable();
            loadUsers();
            if (userSearchField != null) {
                userSearchField.textProperty().addListener((obs, o, n) -> {
                    if (btnClearUserSearch != null) btnClearUserSearch.setVisible(!n.isBlank());
                    applyUserFilter();
                });
                if (btnClearUserSearch != null)
                    btnClearUserSearch.setOnAction(e -> { userSearchField.clear(); userSearchField.requestFocus(); });
            }
            usersTable.getSelectionModel().selectedItemProperty().addListener((obs, o, sel) -> {
                boolean s = sel != null;
                if (btnEditUser     != null) btnEditUser.setDisable(!s);
                if (btnPasswordUser != null) btnPasswordUser.setDisable(!s);
                if (btnDeleteUser   != null) btnDeleteUser.setDisable(!s);
            });
            usersTable.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && usersTable.getSelectionModel().getSelectedItem() != null)
                    onEditUsuario();
            });
            usersTable.setOnKeyPressed(ev -> {
                if (ev.getCode() == KeyCode.ESCAPE) {
                    usersTable.getSelectionModel().clearSelection(); ev.consume(); return;
                }
                if (ev.getCode() == KeyCode.F && ev.isControlDown()) {
                    if (userSearchField != null) { userSearchField.requestFocus(); userSearchField.selectAll(); }
                    ev.consume(); return;
                }
                if (ev.getCode() == KeyCode.N && ev.isControlDown()) {
                    onNuevoUsuario(); ev.consume(); return;
                }
                if (usersTable.getSelectionModel().getSelectedItem() == null) return;
                if (ev.getCode() == KeyCode.ENTER) {
                    onEditUsuario(); ev.consume();
                } else if (ev.getCode() == KeyCode.DELETE) {
                    onDeleteUsuario(); ev.consume();
                } else if (ev.getCode() == KeyCode.E && ev.isControlDown()) {
                    onEditUsuario(); ev.consume();
                }
            });

            // Context menu
            ContextMenu cm = new ContextMenu();
            MenuItem cmEditar     = new MenuItem("Editar");
            cmEditar.setGraphic(new FontIcon("mdi2p-pencil"));
            MenuItem cmPassword   = new MenuItem("Cambiar contraseña");
            cmPassword.setGraphic(new FontIcon("mdi2k-key-outline"));
            MenuItem cmReactivar  = new MenuItem("Reactivar cuenta");
            cmReactivar.setGraphic(new FontIcon("mdi2a-account-check-outline"));
            MenuItem cmEliminar   = new MenuItem("Eliminar / Desactivar");
            cmEliminar.setGraphic(new FontIcon("mdi2d-delete-outline"));
            cmEditar.setOnAction(e -> onEditUsuario());
            cmPassword.setOnAction(e -> onCambiarPassword());
            cmReactivar.setOnAction(e -> onReactivarUsuario());
            cmEliminar.setOnAction(e -> onDeleteUsuario());
            cm.setOnShowing(e -> {
                Usuario sel = usersTable.getSelectionModel().getSelectedItem();
                cmReactivar.setVisible(sel != null && !sel.isActivo());
            });
            cm.getItems().addAll(cmEditar, cmPassword, cmReactivar, new SeparatorMenuItem(), cmEliminar);
            usersTable.setContextMenu(cm);
        }
        backupManager = new ConfiguracionBackupManager(backupService, backupSection);
    }

    @FXML private VBox avisoFormatos;
    private ConfigAreasSectionBuilder areasBuilder;

    /** RFC, domicilio, firmas and titulares in one window (9-nov-2026); on saving, this
     *  screen's fields, the warning and the áreas table show what was saved. */
    private void abrirDatosFormatos(com.sibim.controller.dialogs.DatosFormatosDialog.Seccion seccion) {
        javafx.scene.Scene escena = configCard != null ? configCard.getScene() : null;
        com.sibim.controller.dialogs.DatosFormatosDialog.abrir(escena, seccion, () -> {
            refrescarAvisoFormatos();
            if (areasBuilder != null) areasBuilder.recargarTitulares();
            // What is being typed in the card is not overwritten.
            if (!configDirty) DialogUtil.runAsync(() -> configRepo.findAll(), cfg -> {
                if (tfRfc          != null) tfRfc.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_RFC, ""));
                if (tfDomicilio    != null) tfDomicilio.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_DOMICILIO, ""));
                if (tfFirmaElabora != null) tfFirmaElabora.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_ELABORA, ""));
                if (tfFirmaVoBo    != null) tfFirmaVoBo.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_VOBO, ""));
                firmantes().forEach((tf, clave) -> tf.setText(cfg.getOrDefault(clave, "")));
                clearConfigDirty();
            }, e -> { });
        });
    }

    /** What the official formats print and nobody has typed. It wasn't said anywhere:
     *  the PDFs just came out with those blanks. */
    private void pintarAvisoFormatos(java.util.Map<String, String> cfg) {
        if (avisoFormatos == null) return;
        java.util.List<String> faltan = com.sibim.service.CalidadDatosService.faltanEnConfiguracion(
            cfg, com.sibim.config.Areas.getAllAreaNames().size());
        boolean hay = !faltan.isEmpty();
        avisoFormatos.setVisible(hay);
        avisoFormatos.setManaged(hay);
        avisoFormatos.getChildren().clear();
        if (!hay) return;
        Label que = new Label("Para los formatos oficiales falta: " + String.join(", ", faltan));
        que.setWrapText(true);
        que.getStyleClass().add("rsg-tarjeta-titulo");
        Label porque = new Label("Sin estos datos, la hoja de resguardo de vehículos y el Anexo V.4 salen con esos espacios en blanco. "
            + "Se capturan todos en una sola ventana, con sugerencias de quién es titular de cada área.");
        porque.setWrapText(true);
        porque.getStyleClass().add("muted-sm");
        porque.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        Button completar = new Button("Completar los datos");
        completar.getStyleClass().addAll("btn-primary", "btn-sm");
        FontIcon icono = new FontIcon("mdi2f-file-document-edit-outline");
        icono.getStyleClass().add("avance-aviso-boton-icono");
        completar.setGraphic(icono);
        completar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        completar.setOnAction(e -> abrirDatosFormatos(null));
        javafx.scene.layout.VBox textos = new javafx.scene.layout.VBox(2, que, porque);
        javafx.scene.layout.HBox.setHgrow(textos, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox fila = new javafx.scene.layout.HBox(14, textos, completar);
        fila.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        avisoFormatos.getChildren().add(fila);
    }

    /** The Ayuntamiento whole in one line («H. Ayuntamiento de» / «Ixmiquilpan» was split in two) and
     *  its municipio below. */
    private void ponerInsignia(String nombre, String municipio) {
        if (lblDecoNombre != null) lblDecoNombre.setText(nombre);
        if (lblDecoSub != null) lblDecoSub.setText(municipio);
    }

    /** Once something was saved: the warning has to stop asking for it right away. */
    private void refrescarAvisoFormatos() {
        DialogUtil.runAsync(() -> configRepo.findAll(), this::pintarAvisoFormatos, e -> { });
    }

    private void irA(javafx.scene.Node destino) {
        com.sibim.util.Desplazamiento.mostrar(destino);
        for (javafx.scene.Node n = destino.getParent(); n != null; n = n.getParent()) {
            if (!(n instanceof javafx.scene.control.ScrollPane sp)) continue;
            double total = sp.getContent().getBoundsInLocal().getHeight() - sp.getViewportBounds().getHeight();
            if (total > 0) sp.setVvalue(Math.min(1, destino.getBoundsInParent().getMinY() / total));
            return;
        }
    }

    private void loadConfigCard(boolean isAdmin) {
        DialogUtil.runAsync(
            () -> configRepo.findAll(),
            cfg -> {
                String nombre = cfg.getOrDefault("nombre_ayuntamiento", "H. Ayuntamiento");
                String municipio = cfg.getOrDefault("municipio", "");
                if (isAdmin) pintarAvisoFormatos(cfg);
                if (tfNombreAyuntamiento != null) tfNombreAyuntamiento.setText(nombre);
                if (tfMunicipio         != null) tfMunicipio.setText(municipio);
                if (tfResponsable       != null) tfResponsable.setText(cfg.getOrDefault("responsable", ""));
                if (tfCorreoContacto    != null) tfCorreoContacto.setText(cfg.getOrDefault("correo_contacto", ""));
                if (tfRfc               != null) tfRfc.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_RFC, ""));
                if (tfDomicilio         != null) tfDomicilio.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_DOMICILIO, ""));
                if (tfFirmaElabora      != null) tfFirmaElabora.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_ELABORA, ""));
                if (tfFirmaVoBo         != null) tfFirmaVoBo.setText(cfg.getOrDefault(com.sibim.service.ReporteResguardoVehicularService.CLAVE_VOBO, ""));
                firmantes().forEach((tf, clave) -> tf.setText(cfg.getOrDefault(clave, "")));
                if (tfLogoPath          != null) tfLogoPath.setText(cfg.getOrDefault("logo_path", ""));
                if (spInactividadTimeout != null) {
                    try { spInactividadTimeout.getValueFactory().setValue(
                        Integer.parseInt(cfg.getOrDefault("inactividad_timeout_minutos", "30")));
                    } catch (NumberFormatException ignored) {}
                    spInactividadTimeout.setDisable(!isAdmin);
                    // Its box is what a screen reader lands on: it had no name (18-nov-2026).
                    spInactividadTimeout.getEditor().setAccessibleText("Tiempo de inactividad, en minutos");
                }
                // update decorative badge in profile card
                ponerInsignia(nombre, municipio);
                if (btnGuardarConfig != null) btnGuardarConfig.setDisable(!isAdmin);
                if (tfNombreAyuntamiento != null) tfNombreAyuntamiento.setEditable(isAdmin);
                if (tfMunicipio         != null) tfMunicipio.setEditable(isAdmin);
                if (tfResponsable       != null) tfResponsable.setEditable(isAdmin);
                if (tfCorreoContacto    != null) tfCorreoContacto.setEditable(isAdmin);
                if (tfLogoPath          != null) tfLogoPath.setEditable(isAdmin);
                for (javafx.scene.control.TextField tf : new javafx.scene.control.TextField[]{tfRfc, tfDomicilio, tfFirmaElabora, tfFirmaVoBo})
                    if (tf != null) tf.setEditable(isAdmin);
                firmantes().keySet().forEach(tf -> tf.setEditable(isAdmin));
                if (btnLogoPath         != null) btnLogoPath.setDisable(!isAdmin);
                if (lblConfigHint != null)
                    lblConfigHint.setText(isAdmin ? "Los cambios afectan reportes y documentos" : "Solo el administrador puede guardar cambios");
                // Dirty tracking — deferred so setText() above doesn't trigger it
                if (isAdmin) javafx.application.Platform.runLater(() -> {
                    configDirty = false;
                    for (javafx.scene.control.TextField tf : new javafx.scene.control.TextField[]{
                            tfNombreAyuntamiento, tfMunicipio, tfResponsable, tfCorreoContacto, tfLogoPath,
                            tfRfc, tfDomicilio, tfFirmaElabora, tfFirmaVoBo}) {
                        if (tf != null) tf.textProperty().addListener((o, a, b) -> markConfigDirty());
                    }
                    firmantes().keySet().forEach(tf -> tf.textProperty().addListener((o, a, b) -> markConfigDirty()));
                    if (spInactividadTimeout != null)
                        spInactividadTimeout.valueProperty().addListener((o, a, b) -> markConfigDirty());
                });
            },
            e -> {}
        );
    }

    /** The other signers of the formats (6-nov-2026), each field with its configuracion key. */
    private java.util.Map<TextField, String> firmantes() {
        java.util.Map<TextField, String> m = new java.util.LinkedHashMap<>();
        if (tfFirmaSindico != null)         m.put(tfFirmaSindico,         com.sibim.service.ReporteService.FIRMA_SINDICO);
        if (tfFirmaJefeInventarios != null) m.put(tfFirmaJefeInventarios, com.sibim.service.ReporteService.FIRMA_JEFE_INVENTARIOS);
        if (tfFirmaTesorero != null)        m.put(tfFirmaTesorero,        com.sibim.service.ReporteService.FIRMA_TESORERO);
        if (tfFirmaContador != null)        m.put(tfFirmaContador,        com.sibim.service.ReporteService.FIRMA_CONTADOR);
        if (tfFirmaPresidente != null)      m.put(tfFirmaPresidente,      com.sibim.service.ReporteService.FIRMA_PRESIDENTE);
        return m;
    }

    private void markConfigDirty() {
        if (configDirty) return;
        configDirty = true;
        if (lblConfigHint != null) lblConfigHint.setText("• Cambios sin guardar  (Ctrl+S)");
    }

    private void clearConfigDirty() {
        configDirty = false;
        if (lblConfigHint != null)
            lblConfigHint.setText(SessionManager.isAdmin()
                ? "Los cambios afectan reportes y documentos"
                : "Solo el administrador puede guardar cambios");
    }

    @FXML
    private void onGuardarConfig() {
        String nombre    = tfNombreAyuntamiento != null ? tfNombreAyuntamiento.getText().strip() : "";
        String municipio = tfMunicipio != null ? tfMunicipio.getText().strip() : "";
        String resp      = tfResponsable != null ? tfResponsable.getText().strip() : "";
        String correo    = tfCorreoContacto != null ? tfCorreoContacto.getText().strip() : "";
        String rfc       = tfRfc != null ? tfRfc.getText().strip() : "";
        String domicilio = tfDomicilio != null ? tfDomicilio.getText().strip() : "";
        String elabora   = tfFirmaElabora != null ? tfFirmaElabora.getText().strip() : "";
        String vobo      = tfFirmaVoBo != null ? tfFirmaVoBo.getText().strip() : "";
        String logoPath  = tfLogoPath != null ? tfLogoPath.getText().strip() : "";
        java.util.Map<String, String> otrasFirmas = new java.util.LinkedHashMap<>();
        firmantes().forEach((tf, clave) -> otrasFirmas.put(clave, tf.getText().strip()));
        int inactividadMin = spInactividadTimeout != null && spInactividadTimeout.getValue() != null
            ? Math.max(6, spInactividadTimeout.getValue()) : 30;
        DialogUtil.runAsync(
            () -> {
                configRepo.set("nombre_ayuntamiento",        nombre);
                configRepo.set("municipio",                  municipio);
                configRepo.set("responsable",                resp);
                configRepo.set("correo_contacto",            correo);
                configRepo.set(com.sibim.service.ReporteResguardoVehicularService.CLAVE_RFC,       rfc);
                configRepo.set(com.sibim.service.ReporteResguardoVehicularService.CLAVE_DOMICILIO, domicilio);
                configRepo.set(com.sibim.service.ReporteResguardoVehicularService.CLAVE_ELABORA,   elabora);
                configRepo.set(com.sibim.service.ReporteResguardoVehicularService.CLAVE_VOBO,      vobo);
                for (var f : otrasFirmas.entrySet()) configRepo.set(f.getKey(), f.getValue());
                configRepo.set("logo_path",                  logoPath);
                // The image itself goes to the database so every PC prints the
                // same logo (logo_path alone only exists on this PC). A path
                // that isn't on this PC — picked on another one — leaves the
                // stored image as it is.
                if (logoPath.isEmpty())
                    configRepo.set(com.sibim.service.LogoMunicipal.CLAVE_IMAGEN, "");
                else if (java.nio.file.Files.isRegularFile(java.nio.file.Path.of(logoPath)))
                    configRepo.set(com.sibim.service.LogoMunicipal.CLAVE_IMAGEN,
                        com.sibim.service.LogoMunicipal.codificar(java.nio.file.Path.of(logoPath)));
                configRepo.set("inactividad_timeout_minutos", String.valueOf(inactividadMin));
                new AuditLogRepository().log("configuracion", "general", "Datos generales",
                    "actualizar", "Datos generales del ayuntamiento actualizados");
                return null;
            },
            v -> {
                clearConfigDirty();
                NotificacionUtil.exito(configCard != null ? configCard.getScene() : null, "Configuración guardada");
                refrescarAvisoFormatos();
                // refresh decorative badge
                ponerInsignia(nombre, municipio);
                if (configCard != null) AnimationUtils.statCardPop(configCard);
            },
            e -> NotificacionUtil.error(configCard != null ? configCard.getScene() : null,
                e instanceof IllegalArgumentException ? e.getMessage()
                    : "No se pudo guardar la configuración. " + com.sibim.util.MensajeError.de(e))
        );
    }

    @FXML
    private void onSeleccionarLogo() {
        if (!SessionManager.isAdmin()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Seleccionar logo del ayuntamiento");
        chooser.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Imágenes", "*.png", "*.jpg", "*.jpeg", "*.gif"));
        File file = chooser.showOpenDialog(MainApp.getPrimaryStage());
        if (file != null && tfLogoPath != null) {
            tfLogoPath.setText(file.getAbsolutePath());
        }
    }

    private void setupUsersTable() {
        usersTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        usersTable.setPlaceholder(EmptyStateUtil.build(
            "mdi2a-account-multiple-outline",
            "Sin usuarios registrados",
            "Usa el botón \"Nuevo usuario\" para crear el primero"));
        com.sibim.util.Esqueleto.conCirculo(usersTable, usersSpinner);
        colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        colUsername.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getUsername()));
        colCargo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCargo()));
        colRol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRol().getEtiqueta()));
        colRol.setCellFactory(col -> new TableCell<>() {
            private final Label   badge  = new Label();
            private final ComboBox<Rol> combo  = new ComboBox<>();
            private final StackPane pane  = new StackPane(badge);
            { combo.getItems().addAll(Rol.values());
              combo.setConverter(new javafx.util.StringConverter<>() {
                  public String toString(Rol r) { return r == null ? "" : r.getEtiqueta(); }
                  public Rol fromString(String s) { return null; }
              });
              combo.setOnAction(e -> commitRolEdit(combo.getValue()));
              combo.focusedProperty().addListener((ob, o, n) -> { if (!n) cancelRolEdit(); });
              setOnMouseClicked(ev -> { if (ev.getButton() == MouseButton.PRIMARY && ev.getClickCount() == 2
                  && !isEmpty() && canEditRol()) startRolEdit(); }); }

            private boolean canEditRol() {
                Usuario u = getTableView().getItems().get(getIndex());
                Usuario me = SessionManager.getCurrentUser();
                return SessionManager.isAdmin() && (me == null || !me.getId().equals(u.getId()));
            }
            private void startRolEdit() {
                Usuario u = getTableView().getItems().get(getIndex());
                combo.setValue(u.getRol());
                pane.getChildren().setAll(combo);
                combo.requestFocus();
                combo.show();
            }
            private void cancelRolEdit() {
                pane.getChildren().setAll(badge);
                updateBadge(getItem());
            }
            private void commitRolEdit(Rol newRol) {
                if (newRol == null) { cancelRolEdit(); return; }
                Usuario u = getTableView().getItems().get(getIndex());
                if (u.getRol() == newRol) { cancelRolEdit(); return; }
                u.setRol(newRol);
                DialogUtil.runAsync(() -> usuarioRepo.save(u),
                    () -> {
                        loadUsers();
                        NotificacionUtil.exito(getTableView().getScene(),
                            "Rol de \"" + u.getNombre() + "\" actualizado a " + newRol.getEtiqueta());
                    },
                    ex -> {
                        u.setRol(u.getRol()); // revert (already set above — moot, reload fixes it)
                        NotificacionUtil.error(getTableView().getScene(), "No se pudo actualizar el rol");
                        loadUsers();
                    });
                pane.getChildren().setAll(badge);
            }
            private void updateBadge(String item) {
                if (item == null) { setText(null); setGraphic(null); return; }
                badge.setText(item);
                badge.getStyleClass().removeAll("cell-badge-purple", "cell-badge-blue", "cell-badge-teal");
                badge.getStyleClass().addAll("cell-badge", switch (item) {
                    case "Administrador" -> "cell-badge-purple";
                    case "Secretario"    -> "cell-badge-blue";
                    default              -> "cell-badge-teal";
                });
                if (canEditRol()) badge.setTooltip(new Tooltip("Doble clic para cambiar el rol"));
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                pane.getChildren().setAll(badge);
                if (empty || item == null) { setText(null); setGraphic(null); return; }
                updateBadge(item);
                setText(null); setGraphic(pane);
            }
        });
        colArea.setCellValueFactory(c ->
            new SimpleStringProperty(c.getValue().getArea() != null ? c.getValue().getArea() : "—"));
        colArea.setCellFactory(col -> new TableCell<>() {
            private final Tooltip tip = new Tooltip();
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setTooltip(null); return; }
                setText(item);
                tip.setText(item);
                setTooltip(tip);
            }
        });

        if (colActivo != null) {
            colActivo.setCellValueFactory(c ->
                new SimpleBooleanProperty(c.getValue().isActivo()).asObject());
            colActivo.setCellFactory(col -> new TableCell<>() {
                private final Label badge = new Label();
                @Override protected void updateItem(Boolean value, boolean empty) {
                    super.updateItem(value, empty);
                    setText(null);
                    if (empty || value == null) { setGraphic(null); return; }
                    badge.setText(value ? "Activo" : "Inactivo");
                    badge.getStyleClass().removeAll("cell-badge-success", "cell-badge-danger");
                    badge.getStyleClass().addAll("cell-badge", value ? "cell-badge-success" : "cell-badge-danger");
                    setGraphic(badge);
                }
            });
        }

        usersTable.setRowFactory(tv -> new javafx.scene.control.TableRow<>() {
            @Override protected void updateItem(Usuario u, boolean empty) {
                super.updateItem(u, empty);
                getStyleClass().remove("row-inactive");
                if (!empty && u != null && !u.isActivo()) getStyleClass().add("row-inactive");
            }
        });
    }

    private void refreshProfileCard(Usuario u) {
        SessionManager.setCurrentUser(u);
        lblNombreUsuario.setText(u.getNombre());
        lblUsernameUsuario.setText("@" + u.getUsername());
        lblRolUsuario.setText(u.getRol().getEtiqueta());
        lblAreaUsuario.setText(u.getArea() != null ? u.getArea() : "—");
        if (lblAvatarPerfil != null && u.getNombre() != null && !u.getNombre().isBlank())
            lblAvatarPerfil.setText(String.valueOf(u.getNombre().charAt(0)).toUpperCase());
        if (profileCard != null) AnimationUtils.statCardPop(profileCard);
    }

    private void loadUsers() {
        if (usersSpinner != null) { usersSpinner.setVisible(true); usersSpinner.setManaged(true); }
        DialogUtil.runAsync(
            () -> usuarioRepo.findAll(),
            users -> {
                if (usersSpinner != null) { usersSpinner.setVisible(false); usersSpinner.setManaged(false); }
                allUsers = new ArrayList<>(users);
                applyUserFilter();
            },
            e -> {
                if (usersSpinner != null) { usersSpinner.setVisible(false); usersSpinner.setManaged(false); }
                NotificacionUtil.error(usersTable.getScene(), "No se pudo cargar la lista de usuarios");
            }
        );
    }

    private void applyUserFilter() {
        String q = userSearchField != null ? userSearchField.getText().toLowerCase().trim() : "";
        if (q.isBlank()) {
            usersTable.getItems().setAll(allUsers);
        } else {
            usersTable.getItems().setAll(allUsers.stream()
                .filter(u -> (u.getNombre()   != null && u.getNombre().toLowerCase().contains(q))
                          || (u.getUsername() != null && u.getUsername().toLowerCase().contains(q))
                          || (u.getCargo()    != null && u.getCargo().toLowerCase().contains(q))
                          || (u.getArea()     != null && u.getArea().toLowerCase().contains(q)))
                .toList());
        }
        AnimationUtils.staggerTableRows(usersTable);
    }

    @FXML
    private void onNuevoUsuario() { showUserDialog(null, false); }

    /** Uploads a newer installer (packaging/dist) so every PC can update itself
     *  at startup (see ActualizacionService and MainStartupChecks). Only an
     *  installer signed by TI is accepted; its version comes from that signature. */
    @FXML
    private void onPublicarActualizacion() {
        var scene = usersTable.getScene();
        FileChooser fc = new FileChooser();
        fc.setTitle("Instalador de la nueva versión");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Instalador de SIBIM (*.exe, *.msi)", "*.exe", "*.msi"));
        File dist = new File("packaging/dist");
        if (dist.isDirectory()) fc.setInitialDirectory(dist);
        File exe = fc.showOpenDialog(scene.getWindow());
        if (exe == null) return;

        // 10-dic-2026: only this PC applies migrations, so a newer version is opened here first.
        File firma = com.sibim.service.FirmaActualizaciones.archivoFirma(exe);
        if (firma.isFile()) {
            String noSePuede;
            try {
                noSePuede = com.sibim.service.ActualizacionService.porQueNoSePublica(
                    com.sibim.service.FirmaActualizaciones.leer(firma).version(),
                    com.sibim.util.UpdateChecker.currentVersion());
            } catch (java.io.IOException e) {
                noSePuede = null; // publicar() reads it again and says what is wrong
            }
            if (noSePuede != null) {
                Dialog<ButtonType> aviso = DialogUtil.styledMessage("mdi2a-alert-circle-outline",
                    "Primero instálala en esta computadora", "Así la base de datos recibe sus cambios",
                    com.sibim.util.AppColors.WARNING, com.sibim.util.AppColors.WARNING_D, noSePuede);
                aviso.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
                DialogUtil.styleButton(aviso.getDialogPane(), ButtonType.OK, com.sibim.util.AppColors.WARNING);
                aviso.showAndWait();
                return;
            }
        }

        TextInputDialog dlgNotas = new TextInputDialog();
        dlgNotas.setTitle("Publicar actualización");
        dlgNotas.setHeaderText(exe.getName() + " (" + (exe.length() / (1024 * 1024)) + " MB)\n"
            + "¿Qué trae esta versión? (opcional, lo verán al actualizar)");
        dlgNotas.setContentText("Novedades:");
        DialogUtil.applyOwner(dlgNotas);
        DialogUtil.conEncabezado(dlgNotas, "mdi2c-cloud-upload-outline");
        String notas = dlgNotas.showAndWait().map(String::trim).orElse(null);
        if (notas == null) return;

        DialogUtil.runAsyncWithProgress(scene, "Publicando " + exe.getName() + "…",
            (DialogUtil.TareaConAvance<String>) avance ->
                new com.sibim.service.ActualizacionService().publicar(exe, notas, avance),
            v -> NotificacionUtil.exito(scene, "Versión " + v + " publicada: las PCs la verán al abrir SIBIM"),
            e -> NotificacionUtil.error(scene, "No se pudo publicar: " + com.sibim.util.MensajeError.de(e)));
    }

    /** What has been failing on the áreas' PCs (see ErroresEquipoAppender). */
    @FXML
    private void onErroresEquipos() {
        com.sibim.controller.dialogs.ErroresEquipoDialog.show(usersTable.getScene());
    }

    /** 11-dic-2026: the áreas' connection or Patrimonio's, changed with the file on a USB. */
    @FXML
    private void onConexionEquipo() {
        com.sibim.controller.dialogs.ConexionEquipoDialog.show(usersTable.getScene());
    }

    @FXML
    private void onRespaldoAutomatico() { backupManager.onRespaldoAutomatico(); }

    /** Which PCs each account has signed in on (ready to work offline there). */
    @FXML
    private void onEquiposPorCuenta() {
        com.sibim.controller.dialogs.AccesosEquipoDialog.show(usersTable.getScene());
    }

    /** One shared account per área that doesn't have one yet, plus a PDF with
     *  the credentials to hand out (see CuentasAreaService). */
    @FXML
    private void onCuentasPorArea() {
        // «Cuentas de las áreas» (9-nov-2026): see them first, create the ones ticked.
        com.sibim.controller.dialogs.CuentasAreaDialog.abrir(usersTable.getScene(), null, this::loadUsers);
    }

    @FXML
    private void onEditUsuario() {
        Usuario sel = usersTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            NotificacionUtil.advertencia(usersTable.getScene(), "Selecciona un usuario para editar");
            return;
        }
        showUserDialog(sel, false);
    }

    @FXML
    private void onCambiarPassword() {
        Usuario sel = usersTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            NotificacionUtil.advertencia(usersTable.getScene(), "Selecciona un usuario primero");
            return;
        }
        showUserDialog(sel, true);
    }

    public static boolean canDeleteUser(Usuario selectedUser, Usuario currentUser) {
        if (selectedUser == null || currentUser == null) return false;
        String selectedId = selectedUser.getId();
        String currentId = currentUser.getId();
        if (selectedId == null || currentId == null) return false;
        return !selectedId.equals(currentId);
    }

    public static boolean canUseDatabaseBackup(boolean offline, boolean demo) {
        return !offline && !demo;
    }

    @FXML
    private void onDeleteUsuario() {
        Usuario sel = usersTable.getSelectionModel().getSelectedItem();
        Usuario me = SessionManager.getCurrentUser();
        if (sel == null) return;
        if (!canDeleteUser(sel, me)) {
            NotificacionUtil.error(usersTable.getScene(),
                me == null ? "No hay una sesión activa para continuar" : "No puedes eliminar tu propia cuenta");
            return;
        }
        if (sel.getRol() == Rol.ADMIN) {
            long admins = allUsers.stream()
                .filter(u -> u.getRol() == Rol.ADMIN && u.isActivo()).count();
            if (admins <= 1) {
                NotificacionUtil.error(usersTable.getScene(),
                    "No se puede eliminar el único administrador del sistema");
                return;
            }
        }
        if (!ConfirmacionUtil.confirmarEliminar(sel.getNombre())) return;
        DialogUtil.runAsync(
            () -> { usuarioRepo.delete(sel.getId()); return null; },
            v -> { loadUsers(); NotificacionUtil.exito(usersTable.getScene(), "Usuario \"" + sel.getNombre() + "\" eliminado"); },
            e -> {
                if (e instanceof IllegalStateException) {
                    // FK violation — user has associated records; offer soft-delete instead
                    if (ConfirmacionUtil.confirmar("No se puede eliminar",
                            sel.getNombre() + " tiene movimientos u operaciones registradas a su nombre.\n"
                            + "¿Desactivar la cuenta para que no pueda iniciar sesión?", "Desactivar la cuenta")) {
                        DialogUtil.runAsync(
                            () -> { usuarioRepo.setActivo(sel.getId(), false); return null; },
                            v2 -> { loadUsers(); NotificacionUtil.info(usersTable.getScene(), "Cuenta de \"" + sel.getNombre() + "\" desactivada"); },
                            ex -> NotificacionUtil.error(usersTable.getScene(), "No se pudo desactivar el usuario")
                        );
                    }
                } else {
                    NotificacionUtil.error(usersTable.getScene(), "No se pudo eliminar el usuario");
                }
            }
        );
    }

    @FXML
    private void onReactivarUsuario() {
        Usuario sel = usersTable.getSelectionModel().getSelectedItem();
        if (sel == null || sel.isActivo()) return;
        DialogUtil.runAsync(
            () -> { usuarioRepo.setActivo(sel.getId(), true); return null; },
            v -> { loadUsers(); NotificacionUtil.exito(usersTable.getScene(), "Cuenta de \"" + sel.getNombre() + "\" reactivada"); },
            e -> NotificacionUtil.error(usersTable.getScene(), "No se pudo reactivar el usuario")
        );
    }

    private void showUserDialog(Usuario existing, boolean passwordOnly) {
        UsuarioDialogFactory.show(existing, passwordOnly, usersTable.getScene(), usuarioRepo, u -> {
            loadUsers();
            if (u != null && !passwordOnly
                    && u.getId().equals(SessionManager.getCurrentUser().getId())) {
                refreshProfileCard(u);
            }
        });
    }

    @FXML
    private void onVerAuditoria() {
        DialogUtil.runAsync(
            () -> auditRepo.findAll(300),
            entries -> new AuditoriaDialog().show(entries),
            e -> NotificacionUtil.error(usersTable.getScene(), "No se pudo cargar el historial de auditoría")
        );
    }

    @FXML
    private void onVerConteos() {
        DialogUtil.runAsync(
            () -> conteoRepo.findAll(100),
            conteos -> new ConteosDialog(conteoRepo).show(conteos),
            e -> NotificacionUtil.error(usersTable.getScene(), "No se pudo cargar el historial de conteos")
        );
    }

    @FXML
    private void onVerErroresOutbox() {
        OutboxErrorsDialog.show();
    }

    @FXML
    private void onToggleAnimaciones() {
        AnimationUtils.setEnabled(chkAnimaciones.isSelected());
    }

    @FXML
    private void onToggleModoLigero() {
        com.sibim.util.ModoLigero.elegir(chkModoLigero.isSelected());
        if (lblModoLigeroAuto != null) { lblModoLigeroAuto.setVisible(false); lblModoLigeroAuto.setManaged(false); }
    }

    // ── Respaldo y restauración ──────────────────────────────────────────

    @FXML
    private void onGenerarRespaldo() { backupManager.onGenerarRespaldo(); }

    @FXML
    private void onRestaurar() { backupManager.onRestaurar(); }
}
