package com.sibim.controller;

import java.util.Optional;

/** "¿Quién usa la cuenta?" for a shared área account: at every sign-in, with
 *  the last name used on this PC already typed in (in any account) and the
 *  others offered while typing, and from the user menu to change it. */
final class OperadorDialog {

    private OperadorDialog() {}

    /** An administrator account that signed in on two or more PCs lately: several people use it
     *  (17-dic-2026: Patrimonio's two PCs and the system's entered as «superusuario», and the
     *  Auditoría said «Administrador del Sistema» for every change). */
    static boolean esAdminCompartida(com.sibim.model.Usuario user, int equipos) {
        return user != null && user.getRol() == com.sibim.model.enums.Rol.ADMIN && equipos >= 2;
    }

    /** @param actual the last name used on this PC, or null if none */
    static Optional<String> preguntar(String nombreCuenta, String actual) {
        return preguntarPorque("Esta cuenta la comparte todo el personal de " + nombreCuenta + ".", actual);
    }

    /** The administrator's: it says why it asks, since the account isn't an área's. */
    static Optional<String> preguntarAdmin(String nombreCuenta, int equipos, String actual) {
        return preguntarPorque("La cuenta «" + nombreCuenta + "» se usa en " + equipos + " computadoras.", actual);
    }

    /** From the user menu, without counting the PCs again. */
    static Optional<String> preguntarAdmin(String nombreCuenta, String actual) {
        return preguntarPorque("La cuenta «" + nombreCuenta + "» la usan varias personas.", actual);
    }

    private static Optional<String> preguntarPorque(String porQue, String actual) {
        javafx.scene.control.TextInputDialog dlg = new javafx.scene.control.TextInputDialog(actual != null ? actual : "");
        dlg.setTitle("¿Quién usa la cuenta?");
        // Remembered for good, the name went on every change of whoever sat
        // down next at this PC: now it is confirmed each time, with one key.
        dlg.setHeaderText(porQue + "\n"
            + "Escribe tu nombre para que quede registrado quién hace cada cambio."
            + (actual != null ? "\nSi eres " + actual + ", solo presiona Aceptar." : ""));
        dlg.setContentText("Tu nombre:");
        com.sibim.util.DialogUtil.applyOwner(dlg);
        com.sibim.util.DialogUtil.conEncabezado(dlg, "mdi2a-account-edit-outline");
        javafx.scene.Node ok = dlg.getDialogPane().lookupButton(javafx.scene.control.ButtonType.OK);
        ok.disableProperty().bind(dlg.getEditor().textProperty().map(t -> t == null || t.trim().length() < 3));
        // Selected: someone else just types over it.
        dlg.setOnShown(e -> javafx.application.Platform.runLater(() -> dlg.getEditor().selectAll()));
        // The names given on this PC, offered while typing: the same person is written the same way
        // in every account (15-dic-2026: one name, with and without its accent, at Tesorería).
        com.sibim.util.AutocompleteUtil.attach(dlg.getEditor(), com.sibim.session.OperadorRecordado.recientes());
        return dlg.showAndWait().map(String::trim).filter(t -> t.length() >= 3);
    }

    /** The bitácora says who took the shared account from now on: the sign-in
     *  itself is recorded before anyone has said who they are. */
    static void registrar(String cuentaId, String persona) {
        var u = com.sibim.session.SessionManager.getCurrentUser();
        new com.sibim.repository.AuditLogRepository().logEnFondo("sesion", cuentaId,
            u != null ? u.getNombre() : persona, "operador", "Usa la cuenta compartida: " + persona);
    }
}
