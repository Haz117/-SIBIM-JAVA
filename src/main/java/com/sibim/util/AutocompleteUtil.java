package com.sibim.util;

import javafx.geometry.Side;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;

import java.util.List;

/** Attaches a live-filter suggestion dropdown to a TextField.
 *  Matches every word typed, in any order and without accents ("hernandez" offers "HERNÁNDEZ",
 *  so a person isn't written a second way). Empty suggestion list is a no-op. */
public final class AutocompleteUtil {

    private AutocompleteUtil() {}

    public static void attach(TextField tf, List<String> suggestions) {
        if (tf == null || suggestions == null || suggestions.isEmpty()) return;

        ContextMenu popup = new ContextMenu();
        popup.setAutoHide(true);

        tf.textProperty().addListener((obs, oldVal, newVal) -> {
            popup.hide();
            // Only for what is being typed: a value filled in by the program (a bien
            // opened to edit, the motivo of the last batch) opened it out of place.
            if (newVal == null || newVal.isBlank() || !tf.isFocused()) return;
            String q = Busqueda.plana(newVal).trim();
            Busqueda busca = Busqueda.de(newVal);
            // Values that start with what was typed first, then the ones that
            // contain it; each group keeps the given order (most used first).
            List<MenuItem> items = suggestions.stream()
                .filter(s -> (Busqueda.plana(s).contains(q) || busca.en(s)) && !s.equalsIgnoreCase(newVal))
                .sorted(java.util.Comparator.comparing((String s) -> !Busqueda.plana(s).startsWith(q)))
                .limit(8)
                .map(s -> {
                    MenuItem mi = new MenuItem(s);
                    mi.setOnAction(e -> { tf.setText(s); tf.positionCaret(s.length()); });
                    return mi;
                })
                .toList();
            if (items.isEmpty()) return;
            popup.getItems().setAll(items);
            if (!popup.isShowing()) popup.show(tf, Side.BOTTOM, 0, 0);
        });

        tf.focusedProperty().addListener((obs, o, focused) -> {
            if (!focused) popup.hide();
        });
    }
}
