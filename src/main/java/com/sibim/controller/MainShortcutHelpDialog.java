package com.sibim.controller;

import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

class MainShortcutHelpDialog {

    static void show() {
        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dlg.getDialogPane().setPrefWidth(540);
        DialogUtil.applyStylesheet(dlg.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2k-keyboard-outline", "Atajos de Teclado",
            "Referencia rápida de todos los atajos disponibles en SIBIM",
            AppColors.INDIGO, AppColors.INDIGO_D);

        // The same column of keys in the four sections: each one had the width of its longest
        // key and the explanations started in four different places (30-nov-2026).
        java.util.List<Label> teclas = new java.util.ArrayList<>();
        java.util.List<ColumnConstraints> columnas = new java.util.ArrayList<>();
        java.util.function.BiFunction<String, String[][], GridPane> makeSection = (title, rows) -> {
            GridPane g = new GridPane();
            g.setHgap(20); g.setVgap(6);
            g.setPadding(new Insets(10, 16, 12, 16));
            ColumnConstraints cTecla = new ColumnConstraints();
            columnas.add(cTecla);
            g.getColumnConstraints().add(cTecla);
            Label tit = new Label(title);
            tit.getStyleClass().addAll("nav-section-label", "shortcut-section");
            g.add(tit, 0, 0, 2, 1);
            for (int i = 0; i < rows.length; i++) {
                Label key = new Label(rows[i][0]);
                key.getStyleClass().add("shortcut-key");
                teclas.add(key);
                // The key is never cut ("Clic en filtro guar…"); the description wraps instead.
                key.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                Label desc = new Label(rows[i][1]);
                desc.getStyleClass().add("shortcut-desc");
                desc.setWrapText(true);
                desc.setMaxWidth(320);
                g.add(key, 0, i + 1);
                g.add(desc, 1, i + 1);
            }
            return g;
        };

        GridPane navGrid = makeSection.apply("NAVEGACIÓN", new String[][]{
            {"Ctrl + 1",      "Inicio"},
            {"Ctrl + 2",      "Organigrama"},
            {"Ctrl + 3",      "Bienes / Inventario"},
            {"Ctrl + 4",      "Categorías"},
            {"Ctrl + 5",      "Movimientos"},
            {"Ctrl + 6",      "Alertas"},
            {"Ctrl + 7",      "Reportes"},
            {"Ctrl + 8",      "Depreciación"},
            {"Ctrl + 9",      "Configuración"},
            {"Ctrl + Alt + G",  "Resguardos"},
            {"Ctrl + Alt + P",  "Préstamos"},
            {"Ctrl + Alt + A",  "Entrega-recepción"},
            {"Ctrl + Alt + C",  "Conteo físico"},
        });

        GridPane accGrid = makeSection.apply("ACCIONES EN TABLA", new String[][]{
            {"Ctrl + N",        "Nuevo registro (Bienes / Movimientos / Categorías)"},
            {"Ctrl + E",        "Editar fila seleccionada (Bienes / Categorías)"},
            {"Ctrl + S",        "En el formulario del bien: guardar (Ctrl + Shift + S: guardar y el siguiente)"},
            {"Ctrl + D",        "En el formulario del bien: copiar los datos de compra del bien anterior"},
            {"Alt + ↓",         "Abrir la lista de un campo que la tiene (Tipo de bien)"},
            {"S / N / E",       "En «Revisar mis bienes»: Sí es / No es / Ya la tiene, y pasa al siguiente"},
            {"Ctrl + I",        "Importar bienes desde CSV (solo en Bienes)"},
            {"Supr",            "Dar de baja / eliminar fila seleccionada"},
            {"Escape",          "Deseleccionar todas las filas de la tabla"},
            {"Doble clic / Enter", "Ver detalle del registro"},
            {"F5",              "Actualizar datos de la vista actual"},
            {"Ctrl / Shift + clic","Selección múltiple — muestra las acciones en lote (solo en Bienes)"},
        });

        GridPane busqGrid = makeSection.apply("BÚSQUEDA Y FILTROS", new String[][]{
            {"Escribir",             "Busca mientras escribes"},
            {"↓ en el buscador",     "Abre las búsquedas recientes (Tab las cierra)"},
            {"✕ (botón)",            "Limpiar campo de búsqueda"},
            {"Hoy / Semana / Mes",   "Atajos de fecha en Movimientos y Reportes"},
            {"Guardar filtro",        "Guarda los filtros activos con un nombre (solo en Bienes)"},
            {"Clic en filtro guardado","Lo aplica o lo borra (solo en Bienes)"},
            {"Clic derecho en fila",  "Menú contextual: Ver detalle · Imprimir ficha técnica · (editar/baja si admin)"},
        });

        GridPane sysGrid = makeSection.apply("SISTEMA", new String[][]{
            {"Ctrl + K",    "Buscar en todo SIBIM"},
            {"F1",          "Mostrar esta ayuda de atajos"},
            {"F2",          "Guías paso a paso: te llevan a cada pantalla"},
            {"F5 / Ctrl + R", "Actualizar vista actual"},
            {"Ctrl + F",    "Enfocar campo de búsqueda"},
            {"Ctrl + «+» / «−»", "Texto más grande / más chico (también en el menú de tu cuenta)"},
            {"Ctrl + 0",    "Auditoría del sistema (solo administrador)"},
        });

        VBox scrollable = new VBox(0, navGrid, new Separator(),
            accGrid, new Separator(), busqGrid,
            new Separator(), sysGrid);
        ScrollPane scroll = new ScrollPane(scrollable);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("dialog-scroll");
        // Cap total height to the screen so this never grows taller than the
        // window it's opening over — with 4 sections + this many rows it
        // easily could, especially at "Grande"/"Extra grande" text size.
        double maxH = javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() * 0.82;
        scroll.setMaxHeight(maxH);

        VBox content = new VBox(0, header, scroll);
        dlg.getDialogPane().setContent(content);
        dlg.getDialogPane().applyCss();
        double ancho = teclas.stream().mapToDouble(k -> k.prefWidth(-1)).max().orElse(0);
        columnas.forEach(c -> { c.setMinWidth(ancho); c.setPrefWidth(ancho); });
        com.sibim.util.AnimationUtils.staggeredFadeInUp(
            java.util.List.of(header, navGrid, accGrid, busqGrid, sysGrid), 260, 60);
        dlg.showAndWait();
    }
}
