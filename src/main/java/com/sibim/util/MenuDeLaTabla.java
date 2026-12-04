package com.sibim.util;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.List;

/**
 * The table's «⋮» (the corner at the right of its titles) as a menu of its own: what the
 * screen had in buttons of a row above the table, the columns to show and «Restaurar
 * columnas», which was an icon without a name. Movimientos first (3-dic-2026), then
 * Categorías and Resguardos. Right-click on the titles still gives the columns too.
 * Needs {@code tableMenuButtonVisible="true"}: that corner is the table's own button.
 */
public final class MenuDeLaTabla {

    private MenuDeLaTabla() {}

    /** @param primero    what goes first (the screen's own actions); may be empty
     *  @param opcionales the columns one may hide; none leaves out «Columnas que se ven»
     *  @param restaurar  from {@code DialogUtil.captureColumnReset}
     *  @param ayuda      the corner's tooltip */
    public static ContextMenu instalar(TableView<?> table, List<MenuItem> primero,
                                       List<? extends TableColumn<?, ?>> opcionales,
                                       Runnable restaurar, String ayuda) {
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("menu-de-la-tabla");
        if (!primero.isEmpty()) {
            menu.getItems().addAll(primero);
            menu.getItems().add(new SeparatorMenuItem());
        }
        if (!opcionales.isEmpty()) {
            Menu columnas = new Menu("Columnas que se ven", new FontIcon("mdi2t-table-eye"));
            for (TableColumn<?, ?> c : opcionales) {
                CheckMenuItem item = new CheckMenuItem(c.getText());
                item.selectedProperty().bindBidirectional(c.visibleProperty());
                columnas.getItems().add(item);
            }
            menu.getItems().add(columnas);
        }
        MenuItem restaurarColumnas = new MenuItem("Restaurar columnas", new FontIcon("mdi2t-table-refresh"));
        restaurarColumnas.setOnAction(e -> restaurar.run());
        menu.getItems().add(restaurarColumnas);

        Tooltip tip = new Tooltip(ayuda);
        tip.setWrapText(true);
        tip.setMaxWidth(260);
        Runnable enLaEsquina = () -> Platform.runLater(() -> {
            Node esquina = table.lookup(".show-hide-columns-button");
            if (esquina == null || esquina.getProperties().containsKey(MenuDeLaTabla.class)) return;
            esquina.getProperties().put(MenuDeLaTabla.class, menu);
            Tooltip.install(esquina, tip);
            // Instead of the table's own list of columns (it had no «Restaurar»).
            esquina.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (menu.isShowing()) menu.hide();
                else menu.show(esquina, Side.BOTTOM, 0, 4);
                e.consume();
            });
            esquina.addEventFilter(MouseEvent.MOUSE_RELEASED, Event::consume);
            esquina.addEventFilter(MouseEvent.MOUSE_CLICKED, Event::consume);
        });
        table.skinProperty().addListener((obs, old, skin) -> { if (skin != null) enLaEsquina.run(); });
        if (table.getSkin() != null) enLaEsquina.run();
        return menu;
    }
}
