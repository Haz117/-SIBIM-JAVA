package com.sibim.controller;

import com.sibim.model.Categoria;
import com.sibim.model.FilterPreset;
import com.sibim.util.FilterPresetStore;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Manages filter preset chips in ProductosController.
 *  Package-private — only used by ProductosController. */
class FilterPresetPanel {

    private final FlowPane presetsBar;
    private final HBox presetsHeader;
    private final ComboBox<Categoria> categoriaFilter;
    private final TextField searchField;
    private final ComboBox<String> areaFilter;
    private final ComboBox<String> resguardanteFilter;
    private final ToggleGroup estadoChipGroup;
    private final DatePicker desde, hasta;
    private final java.util.function.BooleanSupplier sinEtiquetar;
    private final java.util.function.Consumer<Boolean> ponerSinEtiquetar;
    private final Runnable onApply;
    private List<FilterPreset> presets = new ArrayList<>();

    FilterPresetPanel(FlowPane presetsBar, HBox presetsHeader,
                      ComboBox<Categoria> categoriaFilter, TextField searchField,
                      ComboBox<String> areaFilter, ComboBox<String> resguardanteFilter,
                      ToggleGroup estadoChipGroup, DatePicker desde, DatePicker hasta,
                      java.util.function.BooleanSupplier sinEtiquetar,
                      java.util.function.Consumer<Boolean> ponerSinEtiquetar, Runnable onApply) {
        this.presetsBar        = presetsBar;
        this.presetsHeader     = presetsHeader;
        this.categoriaFilter   = categoriaFilter;
        this.searchField       = searchField;
        this.areaFilter        = areaFilter;
        this.resguardanteFilter = resguardanteFilter;
        this.estadoChipGroup   = estadoChipGroup;
        this.desde             = desde;
        this.hasta             = hasta;
        this.sinEtiquetar      = sinEtiquetar;
        this.ponerSinEtiquetar = ponerSinEtiquetar;
        this.onApply           = onApply;
    }

    private java.util.function.Supplier<com.sibim.repository.ProductoFiltro.Siacor> siacor = () -> null;
    private java.util.function.Consumer<com.sibim.repository.ProductoFiltro.Siacor> ponerSiacor = s -> {};

    /** «Con / Sin clave SIACOR» is kept too (14-dic-2026). */
    void conSiacor(java.util.function.Supplier<com.sibim.repository.ProductoFiltro.Siacor> cual,
                   java.util.function.Consumer<com.sibim.repository.ProductoFiltro.Siacor> poner) {
        siacor = cual;
        ponerSiacor = poner;
    }

    /** The one a filtro was saved with, or null (none, or one this version doesn't know). */
    static com.sibim.repository.ProductoFiltro.Siacor siacorDe(FilterPreset fp) {
        for (var s : com.sibim.repository.ProductoFiltro.Siacor.values()) if (s.name().equals(fp.siacor())) return s;
        return null;
    }

    void load() {
        presets = FilterPresetStore.load();
        refresh();
    }

    void refresh() {
        if (presetsBar == null) return;
        presetsBar.getChildren().clear();
        for (FilterPreset fp : presets)
            presetsBar.getChildren().add(buildChip(fp));
        boolean hasPresets = !presets.isEmpty();
        presetsBar.setVisible(hasPresets);
        presetsBar.setManaged(hasPresets);
        if (presetsHeader != null) {
            presetsHeader.setVisible(hasPresets);
            presetsHeader.setManaged(hasPresets);
        }
    }

    private HBox buildChip(FilterPreset fp) {
        Button label = new Button(fp.name());
        label.getStyleClass().add("preset-chip");
        label.setOnAction(e -> apply(fp));
        label.setTooltip(new Tooltip(buildTooltip(fp)));

        Button del = new Button();
        del.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2c-close"));
        del.getStyleClass().add("preset-chip-delete");
        del.setTooltip(new Tooltip("Quitar este filtro guardado"));
        del.setAccessibleText("Quitar el filtro guardado «" + fp.name() + "»");
        del.setOnAction(e -> {
            presets.remove(fp);
            FilterPresetStore.save(presets);
            refresh();
        });

        HBox chip = new HBox(0, label, del);
        chip.getStyleClass().add("preset-chip-box");
        chip.setAlignment(Pos.CENTER_LEFT);
        return chip;
    }

    private String buildTooltip(FilterPreset fp) {
        var sb = new StringBuilder("Al abrirlo filtra por:\n");
        if (fp.search() != null && !fp.search().isBlank())
            sb.append("  Búsqueda: ").append(fp.search()).append("\n");
        if (fp.categoriaId() != null) {
            String catName = com.sibim.util.FiltroEscribible.opciones(categoriaFilter).stream()
                .filter(c -> c != null && c.getId().equals(fp.categoriaId()))
                .map(Categoria::getNombre).findFirst().orElse(fp.categoriaId());
            sb.append("  Categoría: ").append(catName).append("\n");
        }
        if (fp.area() != null)
            sb.append("  Área: ").append(fp.area()).append("\n");
        if (fp.resguardante() != null)
            sb.append("  Resguardante: ").append(fp.resguardante()).append("\n");
        if (fp.estado() != null && !"Todos".equals(fp.estado()))
            sb.append("  Garantía: ").append(fp.estado()).append("\n");
        LocalDate d = fecha(fp.desde()), h = fecha(fp.hasta());
        if (d != null || h != null)
            sb.append("  Registrado").append(d != null ? " desde " + com.sibim.util.FormatUtils.formatDate(d) : "")
              .append(h != null ? " hasta " + com.sibim.util.FormatUtils.formatDate(h) : "").append("\n");
        if (Boolean.TRUE.equals(fp.sinEtiquetar())) sb.append("  Sin etiquetar\n");
        if (siacorDe(fp) != null) sb.append("  ").append(ProductosChipsManager.clave(siacorDe(fp))).append("\n");
        return sb.toString().stripTrailing();
    }

    void apply(FilterPreset fp) {
        searchField.setText(fp.search() != null ? fp.search() : "");
        if (fp.categoriaId() != null) {
            com.sibim.util.FiltroEscribible.opciones(categoriaFilter).stream()
                .filter(c -> c != null && c.getId().equals(fp.categoriaId()))
                .findFirst().ifPresent(categoriaFilter::setValue);
        } else {
            categoriaFilter.setValue(null);
        }
        areaFilter.setValue(fp.area());
        if (resguardanteFilter != null) resguardanteFilter.setValue(fp.resguardante());
        // Every filter is set, not only the ones the filtro has: one left from before (a date)
        // narrowed it without anybody seeing why.
        if (estadoChipGroup != null) {
            String estado = fp.estado() != null ? fp.estado() : "Todos";
            estadoChipGroup.getToggles().stream()
                .filter(t -> estado.equals(ProductosChipsManager.estadoDe(t)))
                .findFirst().ifPresent(estadoChipGroup::selectToggle);
        }
        if (desde != null) desde.setValue(fecha(fp.desde()));
        if (hasta != null) hasta.setValue(fecha(fp.hasta()));
        if (ponerSinEtiquetar != null) ponerSinEtiquetar.accept(Boolean.TRUE.equals(fp.sinEtiquetar()));
        ponerSiacor.accept(siacorDe(fp));
        onApply.run();
    }

    void saveCurrentAs(String name, javafx.scene.Scene scene) {
        String search = searchField.getText().trim();
        Categoria cat = categoriaFilter.getValue();
        String area   = areaFilter.getValue();
        String res    = resguardanteFilter != null ? resguardanteFilter.getValue() : null;
        String estado = estadoChipGroup != null
            ? ProductosChipsManager.estadoDe(estadoChipGroup.getSelectedToggle()) : "Todos";
        if (presets.size() >= 10 && presets.stream().noneMatch(p -> p.name().equalsIgnoreCase(name))) {
            NotificacionUtil.advertencia(scene, "Ya tienes 10 filtros guardados: quita uno (con su ×) para guardar otro");
            return;
        }
        presets.removeIf(p -> p.name().equalsIgnoreCase(name));
        LocalDate d = desde != null ? desde.getValue() : null, h = hasta != null ? hasta.getValue() : null;
        presets.add(new FilterPreset(name, search,
            cat != null ? cat.getId() : null, area, res, estado,
            d != null ? d.toString() : null, h != null ? h.toString() : null,
            sinEtiquetar != null && sinEtiquetar.getAsBoolean() ? Boolean.TRUE : null,
            siacor.get() != null ? siacor.get().name() : null));
        FilterPresetStore.save(presets);
        refresh();
        NotificacionUtil.exito(scene, "Filtro \"" + name + "\" guardado");
    }

    /** A saved date, or null (none, or one this version can't read). */
    static LocalDate fecha(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try { return LocalDate.parse(iso); } catch (java.time.format.DateTimeParseException e) { return null; }
    }
}
