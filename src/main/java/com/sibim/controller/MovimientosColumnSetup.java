package com.sibim.controller;

import com.sibim.util.EtiquetasAuditoria;
import com.sibim.model.Movimiento;
import com.sibim.model.enums.TipoMovimiento;
import com.sibim.util.ConIconos;
import com.sibim.util.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

import java.util.function.Supplier;

/** Static column-setup helpers extracted from MovimientosController.
 *  Package-private — only used by MovimientosController.
 *  3-dic-2026 (the one she chose, «A»): every row two lines, so 10 fit at 1366×768 and
 *  nothing that matters is cut: the bien in two lines, from which área to which, who did it
 *  under the hour, and Estado as a word. */
class MovimientosColumnSetup {

    private MovimientosColumnSetup() {}

    /** Text in up to two lines, always as tall as two: a long name ends in «…» on the second
     *  line instead of making its row taller, so every row is as tall as the others. */
    static final class DosLineas extends Label {
        private Font fuenteMedida;
        private double altoMedido;

        DosLineas(String clase) {
            getStyleClass().add(clase);
            setWrapText(true);
            setMinWidth(0);
            setTextOverrun(OverrunStyle.ELLIPSIS);
            setAlignment(Pos.CENTER_LEFT);
        }

        private double dosLineas() {
            Font f = getFont();
            if (f != fuenteMedida) {
                Text t = new Text("Ag\nAg");
                t.setFont(f);
                t.setLineSpacing(getLineSpacing());
                altoMedido = Math.ceil(t.getLayoutBounds().getHeight());
                fuenteMedida = f;
            }
            return altoMedido + snappedTopInset() + snappedBottomInset();
        }

        @Override protected double computePrefHeight(double ancho) { return dosLineas(); }
        @Override protected double computeMinHeight(double ancho)  { return dosLineas(); }
        @Override protected double computeMaxHeight(double ancho)  { return dosLineas(); }
    }

    /** «de X a Y» of a transfer in one line. When it doesn't fit, X (where it came from) is
     *  shortened with «…»; Y, where it went, stays whole, in bold. */
    static final class DeA extends Region {
        private static final double GAP = 3;
        private final Label de = sub("de"), origen = sub(""), a = sub("a"), destino = sub("");

        private static Label sub(String texto) {
            Label l = new Label(texto);
            l.getStyleClass().add("mov-sub");
            l.setTextOverrun(OverrunStyle.ELLIPSIS);
            l.setMinWidth(0);
            return l;
        }

        DeA() {
            destino.getStyleClass().add("mov-sub-fuerte");
            getChildren().addAll(de, origen, a, destino);
            setMinWidth(0);
            Rectangle recorte = new Rectangle();
            recorte.widthProperty().bind(widthProperty());
            recorte.heightProperty().bind(heightProperty());
            setClip(recorte);
        }

        void poner(String desde, String hacia) {
            boolean con = desde != null && !desde.isBlank();
            de.setVisible(con);
            origen.setVisible(con);
            origen.setText(con ? desde : "");
            destino.setText(hacia != null ? hacia : "");
            requestLayout();
        }

        /** What it says whole, as in its tooltip. */
        String completo() {
            return (origen.isVisible() ? "de " + origen.getText() + " " : "") + "a " + destino.getText();
        }

        boolean origenCortado()   { return origen.isVisible() && origen.getWidth() + 0.5 < origen.prefWidth(-1); }
        boolean origenQuitado()   { return origen.isVisible() && origen.getWidth() < 0.5; }
        boolean destinoCompleto() { return destino.getWidth() + 0.5 >= destino.prefWidth(-1); }

        @Override protected double computePrefWidth(double alto) {
            double w = snappedLeftInset() + snappedRightInset() + a.prefWidth(-1) + GAP + destino.prefWidth(-1);
            if (origen.isVisible()) w += de.prefWidth(-1) + GAP + origen.prefWidth(-1) + GAP;
            return w;
        }

        @Override protected double computePrefHeight(double ancho) {
            return snappedTopInset() + snappedBottomInset() + Math.max(a.prefHeight(-1), destino.prefHeight(-1));
        }

        @Override protected double computeMinWidth(double alto) { return 0; }

        @Override protected void layoutChildren() {
            double x = snappedLeftInset();
            double w = getWidth() - x - snappedRightInset();
            boolean con = origen.isVisible();
            double wDe = con ? de.prefWidth(-1) + GAP : 0;
            double wA = a.prefWidth(-1) + GAP;
            double wDestino = destino.prefWidth(-1);
            double wOrigen = con ? origen.prefWidth(-1) + GAP : 0;
            // No room even for «de …»: only «a Y», so Y has those pixels too (the whole line on hover).
            if (con && w - wA - wDestino < wDe + 18) {
                con = false;
                wDe = 0;
                wOrigen = 0;
                de.resize(0, 0);
                origen.resize(0, 0);
            }
            double paraOrigen = Math.max(0, Math.min(wOrigen, w - wDe - wA - wDestino));
            if (con) paraOrigen = Math.max(paraOrigen, Math.min(wOrigen, 18));   // at least its «…»
            double paraDestino = Math.max(0, Math.min(wDestino, w - wDe - paraOrigen - wA));
            if (con) {
                poner(de, x, wDe - GAP);
                x += wDe;
                poner(origen, x, paraOrigen - GAP);
                x += paraOrigen;
            }
            poner(a, x, wA - GAP);
            x += wA;
            poner(destino, x, paraDestino);
        }

        private void poner(Label l, double x, double ancho) {
            double h = l.prefHeight(-1);
            double y = snappedTopInset() + Math.max(0, (getHeight() - snappedTopInset() - snappedBottomInset() - h) / 2);
            l.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(Math.max(0, ancho)), snapSizeY(h));
        }
    }

    /** A cell of free text (the bien, the motivo) in up to two lines, whole on hover. */
    private static <S> TableCell<S, String> celdaDeDosLineas() {
        return new TableCell<>() {
            private final DosLineas texto = new DosLineas("mov-texto");
            private final Tooltip tip = new Tooltip();
            {
                tip.setWrapText(true);
                tip.setMaxWidth(360);
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                if (empty || item == null || item.isBlank()) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                texto.setText(item);
                tip.setText(item);
                setTooltip(tip);
                setAccessibleText(item);
                setGraphic(texto);
            }
        };
    }

    /** The bien in two lines, after the icon of its categoría in its color (4-dic-2026, as in
     *  Bienes). (Its search highlight never had a style: nothing was in bold.) */
    static void configureProducto(TableColumn<Movimiento, String> col, Supplier<String> searchText) {
        col.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getProductoNombre() != null ? c.getValue().getProductoNombre() : ""));
        col.setCellFactory(column -> new TableCell<>() {
            private final ConIconos.Chip chip = new ConIconos.Chip();
            private final DosLineas texto = new DosLineas("mov-texto");
            private final HBox caja = new HBox(10, chip, texto);
            private final Tooltip tip = new Tooltip();
            {
                caja.setAlignment(Pos.CENTER_LEFT);
                caja.setMinWidth(0);
                tip.setWrapText(true);
                tip.setMaxWidth(360);
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                Movimiento m = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (m == null || item == null || item.isBlank()) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                chip.categoria(m.getCategoriaNombre(), m.getCategoriaColor());
                texto.setText(item);
                String cat = m.getCategoriaNombre();
                tip.setText(item + (cat != null && !cat.isBlank() ? "\n" + cat : ""));
                setTooltip(tip);
                setAccessibleText(item);
                setGraphic(caja);
            }
        });
    }

    /** The drawing of each tipo, before its word (4-dic-2026). */
    static String iconoDeTipo(TipoMovimiento t) {
        if (t == null) return "mdi2s-swap-horizontal";
        return switch (t) {
            case ENTRADA       -> "mdi2p-plus-circle-outline";
            case SALIDA        -> "mdi2m-minus-circle-outline";
            case AJUSTE        -> "mdi2c-clipboard-check-outline";
            case TRANSFERENCIA -> "mdi2s-swap-horizontal";
        };
    }

    /** The tipo as one gray pill with its drawing in guinda: one color, the drawing tells
     *  them apart (before, green, red, amber and blue said the same as the word). */
    static void configureTipo(TableColumn<Movimiento, String> col) {
        col.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTipo().getEtiqueta()));
        col.setCellFactory(column -> new TableCell<>() {
            private final Label pastilla = new Label();
            {
                pastilla.getStyleClass().addAll("cell-badge", "mov-tipo");
                pastilla.setMinWidth(Label.USE_PREF_SIZE);
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                Movimiento m = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (m == null || item == null) { setGraphic(null); setAccessibleText(null); return; }
                pastilla.setText(item);
                ConIconos.pastilla(pastilla, iconoDeTipo(m.getTipo()));
                setAccessibleText(item);
                setGraphic(pastilla);
            }
        });
    }

    static void configureCantidad(TableColumn<Movimiento, Integer> col) {
        col.setCellValueFactory(new PropertyValueFactory<>("cantidad"));
        col.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(Integer value, boolean empty) {
                super.updateItem(value, empty);
                setText(null); getStyleClass().removeAll("stock-ok", "stock-low", "stock-warn");
                if (empty || value == null) return;
                setText(String.valueOf(value));
                if (getTableRow() != null && getTableRow().getItem() != null) {
                    String tipo = getTableRow().getItem().getTipo().getEtiqueta();
                    if ("Entrada".equals(tipo)) getStyleClass().add("stock-ok");
                    else if ("Salida".equals(tipo)) getStyleClass().add("stock-low");
                    else getStyleClass().add("stock-warn");
                }
            }
        });
    }

    /** «de X a Y» of a transfer, in one line: if it doesn't fit, X is shortened; Y, where it
     *  went, stays whole. */
    static String deA(Movimiento m) {
        return (m.getAreaOrigen() != null && !m.getAreaOrigen().isBlank() ? "De " + m.getAreaOrigen() + " a " : "A ")
            + m.getAreaDestino();
    }

    static void configureStock(TableColumn<Movimiento, String> col) {
        col.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getStockAnterior() + " → " + c.getValue().getStockNuevo()));
        col.setCellFactory(column -> new TableCell<>() {
            private final Label lblAntes   = new Label();
            private final Label lblArrow   = new Label();
            private final Label lblDespues = new Label();
            private final HBox  box        = new HBox(4, lblAntes, lblArrow, lblDespues);
            // A transfer moves the whole bien, so its quantity doesn't change ("1 · 1"):
            // what changed is its número and from which área to which.
            private final Label lblNumeros = new Label();
            private final DeA deA = new DeA();
            private final HBox linea2 = new HBox(4, ConIconos.icono("mdi2o-office-building-outline", "dl-icono-abajo"), deA);
            private final VBox transferencia = new VBox(1, lblNumeros, linea2);
            private final Tooltip tip = new Tooltip();
            {
                lblAntes.getStyleClass().add("stock-before");
                box.setAlignment(Pos.CENTER_LEFT);
                lblNumeros.getStyleClass().add("mov-numeros");
                transferencia.setAlignment(Pos.CENTER_LEFT);
                transferencia.setMinWidth(0);
                linea2.setAlignment(Pos.CENTER_LEFT);
                linea2.setMinWidth(0);
                HBox.setHgrow(deA, javafx.scene.layout.Priority.ALWAYS);
                tip.setWrapText(true);
                tip.setMaxWidth(320);
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null); setText(null);
                if (empty || item == null || getTableRow() == null) return;
                Movimiento m = getTableRow().getItem();
                setTooltip(null);
                setAccessibleText(null);
                if (m == null) return;
                if (m.getTipo() == TipoMovimiento.TRANSFERENCIA && m.getAreaDestino() != null) {
                    boolean conNumeros = m.getCodigoAnterior() != null && m.getCodigoNuevo() != null;
                    lblNumeros.setText(conNumeros ? m.getCodigoAnterior() + " → " + m.getCodigoNuevo() : "Pendiente de aplicar");
                    deA.poner(m.getAreaOrigen(), m.getAreaDestino());
                    tip.setText(deA(m));
                    setTooltip(tip);
                    setAccessibleText(lblNumeros.getText() + ". " + deA(m));
                    setGraphic(transferencia);
                    return;
                }
                int antes = m.getStockAnterior(), despues = m.getStockNuevo();
                lblAntes.setText(String.valueOf(antes));
                lblArrow.setText(antes < despues ? "↑" : (antes > despues ? "↓" : "·"));
                lblArrow.getStyleClass().setAll(
                    antes < despues ? "stock-arrow-up" : (antes > despues ? "stock-arrow-down" : "stock-arrow-neutral"));
                lblDespues.setText(String.valueOf(despues));
                lblDespues.getStyleClass().setAll(
                    despues <= 0 ? "stock-after-empty" : (despues < antes ? "stock-after-warn" : "stock-after-ok"));
                setGraphic(box);
            }
        });
    }

    static void configureMotivo(TableColumn<Movimiento, String> col) {
        col.setCellValueFactory(c ->
            new SimpleStringProperty(c.getValue().getMotivo() != null ? c.getValue().getMotivo() : ""));
        col.setCellFactory(column -> celdaDeDosLineas());
    }

    /** A date, so it sorts as one: as text «31/10/2026» went above «13/11/2026» (19-nov-2026).
     *  Shown short («Hoy 14:40», «13 nov 14:40») with who did it below; the whole date on hover. */
    static void configureFecha(TableColumn<Movimiento, java.time.LocalDateTime> col) {
        col.setCellValueFactory(c -> new javafx.beans.property.SimpleObjectProperty<>(c.getValue().getCreadoEn()));
        col.setCellFactory(column -> new TableCell<>() {
            private final Label cuando = new Label();
            private final Label quien = new Label();
            private final HBox linea2 = new HBox(4, ConIconos.icono("mdi2a-account-outline", "dl-icono-abajo"), quien);
            private final VBox caja = new VBox(1, cuando, linea2);
            private final Tooltip tip = new Tooltip();
            {
                quien.getStyleClass().add("mov-quien");
                quien.setTextOverrun(OverrunStyle.ELLIPSIS);
                quien.setMinWidth(0);
                linea2.setAlignment(Pos.CENTER_LEFT);
                linea2.setMinWidth(0);
                caja.setAlignment(Pos.CENTER_LEFT);
                caja.setMinWidth(0);
            }
            @Override protected void updateItem(java.time.LocalDateTime t, boolean empty) {
                super.updateItem(t, empty);
                setText(null);
                if (empty || t == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                Movimiento m = getTableRow() != null ? getTableRow().getItem() : null;
                String nombre = m != null && m.getUsuarioNombre() != null ? m.getUsuarioNombre() : "";
                cuando.setText(EtiquetasAuditoria.cuando(t, java.time.LocalDate.now()));
                quien.setText(nombre);
                linea2.setVisible(!nombre.isBlank());
                linea2.setManaged(!nombre.isBlank());
                String largo = FormatUtils.formatDateTime(t) + (nombre.isBlank() ? "" : " · " + nombre);
                tip.setText(largo);
                setTooltip(tip);
                setAccessibleText(largo);
                setGraphic(caja);
            }
        });
    }

    /** Estado as a word, its pill color and what it means on hover. */
    record Estado(String palabra, String clase, String explicacion) {
        /** Its drawing before the word (4-dic-2026): a clock while something is missing, a tick
         *  when done, a cross when it was not approved. */
        String icono() {
            return switch (palabra) {
                case "Por aprobar", "Por recibir" -> "mdi2c-clock-outline";
                case "Rechazado" -> "mdi2c-close-circle-outline";
                case "Recibido" -> "mdi2c-check-circle-outline";
                default -> "mdi2c-check";
            };
        }
    }

    static Estado estadoDe(Movimiento m) {
        if (m.isPendiente())
            return new Estado("Por aprobar", "cell-badge-warning", "Una transferencia pedida que espera que Patrimonio la apruebe");
        if (m.isRechazado())
            return new Estado("Rechazado", "cell-badge-danger", "Patrimonio no la aprobó: el bien se quedó donde estaba");
        if (m.getTipo() == TipoMovimiento.TRANSFERENCIA) {
            if (m.getRecibidoEn() == null)
                return new Estado("Por recibir", "cell-badge-warning",
                    "Falta que " + (m.getAreaDestino() != null ? m.getAreaDestino() : "el área que lo recibe")
                        + " confirme que lo recibió");
            return new Estado("Recibido", "cell-badge-success",
                "Lo recibió " + (m.getRecibidoPor() != null && !m.getRecibidoPor().isBlank() ? m.getRecibidoPor() + " " : "")
                    + "el " + FormatUtils.formatDateTime(m.getRecibidoEn()));
        }
        return new Estado("Registrado", "cell-badge-blue", "Quedó registrado y ya se aplicó a la cantidad del bien");
    }

    static void configureEstado(TableColumn<Movimiento, String> col) {
        // The word sorts them too: «Por recibir» together, «Recibido» together (3-dic-2026; it
        // was a green tick on all 133 while none had been received).
        col.setCellValueFactory(c -> new SimpleStringProperty(estadoDe(c.getValue()).palabra()));
        col.setCellFactory(column -> new TableCell<>() {
            private final Label pastilla = new Label();
            private final Tooltip tip = new Tooltip();
            {
                pastilla.getStyleClass().add("cell-badge");
                pastilla.setMinWidth(Label.USE_PREF_SIZE);
                tip.setWrapText(true);
                tip.setMaxWidth(300);
            }
            @Override protected void updateItem(String palabra, boolean empty) {
                super.updateItem(palabra, empty);
                setText(null);
                Movimiento m = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || palabra == null || m == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                Estado e = estadoDe(m);
                pastilla.setText(e.palabra());
                pastilla.getStyleClass().removeIf(c -> c.startsWith("cell-badge-"));
                pastilla.getStyleClass().add(e.clase());
                ConIconos.pastilla(pastilla, e.icono());
                tip.setText(e.explicacion());
                setTooltip(tip);
                setAccessibleText(e.palabra() + ": " + e.explicacion());
                setGraphic(pastilla);
            }
        });
    }

    /** Row tints by movement type; new-row flash via pendingHighlightId. */
    static void configureRowFactory(TableView<Movimiento> table, Supplier<String> pendingHighlightId) {
        table.setRowFactory(tv -> new TableRow<>() {
            @Override protected void updateItem(Movimiento m, boolean empty) {
                super.updateItem(m, empty);
                getStyleClass().removeAll("row-entrada", "row-salida", "row-ajuste", "row-transferencia", "row-new");
                if (!empty && m != null) {
                    String clase = switch (m.getTipo().getEtiqueta()) {
                        case "Entrada"       -> "row-entrada";
                        case "Salida"        -> "row-salida";
                        case "Ajuste"        -> "row-ajuste";
                        case "Transferencia" -> "row-transferencia";
                        default              -> null;
                    };
                    if (clase != null) getStyleClass().add(clase);
                    if (m.getId() != null && m.getId().equals(pendingHighlightId.get()))
                        getStyleClass().add("row-new");
                }
            }
        });
    }
}
