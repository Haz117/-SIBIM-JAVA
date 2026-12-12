package com.sibim.controller;

import com.sibim.config.Areas;
import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.enums.EstadoProducto;
import com.sibim.session.SessionManager;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.FormatUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

class OrganigramaTreeBuilder {

    @FunctionalInterface
    interface AreaDialogHandler {
        void show(String areaName, List<Producto> prods, boolean soloAlertasOnly);
    }

    private final Map<String, List<Producto>>  productosPorArea;
    private final Map<String, List<Resguardo>> resguardosPorArea;
    private final Map<String, List<Prestamo>>  prestamosPorArea;
    private final Map<String, List<Comodato>>  comodatosPorArea;
    private final boolean soloAlertas;
    private final AreaDialogHandler onAreaClick;
    private final BiConsumer<String, List<Resguardo>> onRsgClick;
    private final BiConsumer<String, List<Prestamo>>  onPrestClick;
    private final BiConsumer<String, List<Comodato>>  onComodClick;
    private Map<String, com.sibim.service.AvanceAreasService.Avance> avance = Map.of();
    private Runnable alCambiarAvance = () -> { };

    /** Each área's 1·2·3 avance chip; {@code alCambiar} reloads after a review. */
    OrganigramaTreeBuilder conAvance(Map<String, com.sibim.service.AvanceAreasService.Avance> avance, Runnable alCambiar) {
        this.avance = avance != null ? avance : Map.of();
        this.alCambiarAvance = alCambiar;
        return this;
    }

    private void agregarAvance(HBox header, String area) {
        // A dirección's secretaría is there only as its heading: «Paso 1 · sin entrar» read as its own (12-dic-2026).
        if (!SessionManager.isAreaAccessible(area)) return;
        var a = avance.get(area);
        if (a != null) header.getChildren().add(AvanceAreaView.chip(a, alCambiarAvance));
    }

    OrganigramaTreeBuilder(Map<String, List<Producto>> productosPorArea,
                           Map<String, List<Resguardo>> resguardosPorArea,
                           boolean soloAlertas,
                           Map<String, List<Prestamo>> prestamosPorArea,
                           Map<String, List<Comodato>> comodatosPorArea,
                           AreaDialogHandler onAreaClick,
                           BiConsumer<String, List<Resguardo>> onRsgClick,
                           BiConsumer<String, List<Prestamo>> onPrestClick,
                           BiConsumer<String, List<Comodato>> onComodClick) {
        this.productosPorArea  = productosPorArea;
        this.resguardosPorArea = resguardosPorArea;
        this.soloAlertas       = soloAlertas;
        this.prestamosPorArea  = prestamosPorArea;
        this.comodatosPorArea  = comodatosPorArea;
        this.onAreaClick       = onAreaClick;
        this.onRsgClick        = onRsgClick;
        this.onPrestClick      = onPrestClick;
        this.onComodClick      = onComodClick;
    }

    void build(VBox orgTree, String filter) {
        orgTree.getChildren().clear();
        String q = filter == null ? "" : filter.toLowerCase();
        Set<String> accessible = SessionManager.getAccessibleAreas();

        if (accessible == null || accessible.contains(Areas.PRESIDENCIA)
                || anyAccessible(accessible, Areas.direccionesPresidencia()))
            addAreaSection(orgTree, Areas.PRESIDENCIA, Areas.direccionesPresidencia(), q, true, accessible);

        for (Areas.SecretariaInfo sec : Areas.secretarias()) {
            if (accessible == null || accessible.contains(sec.nombre())
                    || anyAccessible(accessible, sec.direcciones()))
                addAreaSection(orgTree, sec.nombre(), sec.direcciones(), q, false, accessible);
        }

        if (accessible == null || anyAccessible(accessible, Areas.autonomos()))
            addAreaSection(orgTree, "Organismos Autónomos", Areas.autonomos(), q, false, accessible);

        if (orgTree.getChildren().isEmpty()) {
            FontIcon icon = new FontIcon("mdi2o-office-building-outline");
            icon.setIconSize(44);
            icon.getStyleClass().add("empty-icon-lg");
            Label msg = new Label(q.isBlank()
                ? "No hay áreas con bienes registrados"
                : "No se encontraron áreas para \"" + filter + "\"");
            msg.getStyleClass().add("empty-state-msg");
            Label hint = new Label(q.isBlank()
                ? "Registra bienes con área asignada en la sección Bienes"
                : "Intenta con otro término de búsqueda");
            hint.getStyleClass().add("empty-state-hint");
            VBox empty = new VBox(10, icon, msg, hint);
            empty.setAlignment(Pos.CENTER);
            empty.getStyleClass().add("empty-state-pane");
            empty.setPadding(new Insets(48, 24, 48, 24));
            orgTree.getChildren().add(empty);
        }
        AnimationUtils.staggeredFadeInUp(orgTree.getChildren(), 270, 50);
    }

    /** No bienes, resguardos, préstamos or comodatos recorded under this exact area name. */
    private boolean isEmptyArea(String area) {
        return productosPorArea.getOrDefault(area, List.of()).isEmpty()
            && resguardosPorArea.getOrDefault(area, List.of()).isEmpty()
            && prestamosPorArea.getOrDefault(area, List.of()).isEmpty()
            && comodatosPorArea.getOrDefault(area, List.of()).isEmpty();
    }

    private static boolean isOwnArea(String area) {
        return !SessionManager.isAdmin() && SessionManager.getCurrentUser() != null
            && area.equals(SessionManager.getCurrentUser().getArea());
    }

    private void addAreaSection(VBox orgTree, String parentName, List<String> children,
                                 String filter, boolean expanded, Set<String> accessible) {
        List<Producto> allAreaProds = new ArrayList<>(
            productosPorArea.getOrDefault(parentName, List.of()));
        children.forEach(c -> allAreaProds.addAll(productosPorArea.getOrDefault(c, List.of())));

        // Areas with nothing registered only add scrolling; they still show
        // when a search names them, and a user always sees their own area.
        if (filter.isBlank() && isEmptyArea(parentName) && !isOwnArea(parentName)
                && children.stream().allMatch(c -> isEmptyArea(c) && !isOwnArea(c)))
            return;

        if (soloAlertas) {
            boolean hasAlert = allAreaProds.stream().anyMatch(
                p -> p.getEstado() == EstadoProducto.VENCIDO);
            if (!hasAlert) return;
        }

        if (!filter.isBlank()) {
            boolean nameMatch = parentName.toLowerCase().contains(filter)
                || children.stream().anyMatch(c -> c.toLowerCase().contains(filter));
            if (!nameMatch && !matchesFilter(allAreaProds, filter)) return;
        }

        TitledPane section = new TitledPane();
        section.getStyleClass().add("org-titled-section");
        section.setExpanded(expanded || !filter.isBlank());

        // ── Header ────────────────────────────────────────────────────
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(2, 4, 2, 0));

        StackPane iconBadge = new StackPane();
        iconBadge.getStyleClass().add("org-section-icon-badge");
        FontIcon iconLbl = new FontIcon("mdi2o-office-building-outline");
        iconLbl.setIconSize(18);
        iconLbl.getStyleClass().add("org-section-icon");
        iconBadge.getChildren().add(iconLbl);

        Label nameLabel = new Label(parentName);
        nameLabel.getStyleClass().add("org-area-name");
        HBox.setHgrow(nameLabel, Priority.ALWAYS);

        int totalBienes = allAreaProds.size();
        Label countLabel = new Label(FormatUtils.plural(totalBienes, "bien", "bienes"));
        countLabel.getStyleClass().add("org-area-count");
        if (totalBienes > 0) {
            countLabel.getStyleClass().add("org-area-count-clickable");
            countLabel.setOnMouseClicked(e -> { e.consume(); onAreaClick.show(parentName, allAreaProds, false); });
            AccessibilityUtils.asButton(countLabel, "Ver " + totalBienes + " bienes de " + parentName);
            Tooltip.install(countLabel, new Tooltip("Ver todos los bienes de " + parentName + " y sus dependencias"));
        }

        Label valorLabel = new Label(FormatUtils.formatCurrency(valorPatrimonial(allAreaProds)));
        valorLabel.getStyleClass().add("org-area-valor");
        soloSiVeValores(valorLabel);

        header.getChildren().addAll(iconBadge, nameLabel);
        agregarAvance(header, parentName);
        header.getChildren().addAll(valorLabel, countLabel);

        long alertasArea = allAreaProds.stream()
            .filter(p -> p.getEstado() == EstadoProducto.VENCIDO)
            .count();
        if (alertasArea > 0) {
            FontIcon alertIcon = new FontIcon("mdi2a-alert-circle");
            alertIcon.setIconSize(12);
            Label alertDot = new Label(" " + alertasArea);
            alertDot.setGraphic(alertIcon);
            alertDot.setContentDisplay(ContentDisplay.LEFT);
            alertDot.getStyleClass().addAll("org-alert-badge", "org-alert-badge-clickable");
            alertDot.setOnMouseClicked(e -> { e.consume(); onAreaClick.show(parentName, allAreaProds, true); });
            AccessibilityUtils.asButton(alertDot, "Ver bienes con alerta de " + parentName);
            Tooltip.install(alertDot, new Tooltip(FormatUtils.plural(alertasArea, "bien", "bienes") + " con garantía vencida en esta área — clic para verlos"));
            header.getChildren().add(alertDot);
        }

        List<Resguardo> rsgArea = new ArrayList<>(resguardosPorArea.getOrDefault(parentName, List.of()));
        for (String child : children) rsgArea.addAll(resguardosPorArea.getOrDefault(child, List.of()));
        if (!rsgArea.isEmpty()) {
            FontIcon rsgIcon = new FontIcon("mdi2c-clipboard-account-outline");
            rsgIcon.setIconSize(12);
            Label rsgDot = new Label(" " + rsgArea.size());
            rsgDot.setGraphic(rsgIcon);
            rsgDot.setContentDisplay(ContentDisplay.LEFT);
            rsgDot.getStyleClass().addAll("org-resguardo-badge", "org-alert-badge-clickable");
            final List<Resguardo> rsgFinal = List.copyOf(rsgArea);
            rsgDot.setOnMouseClicked(e -> { e.consume(); onRsgClick.accept(parentName, rsgFinal); });
            AccessibilityUtils.asButton(rsgDot, "Ver resguardos de " + parentName);
            Tooltip.install(rsgDot, new Tooltip(FormatUtils.plural(rsgArea.size(), "resguardo activo", "resguardos activos") + " en esta área — clic para verlos"));
            header.getChildren().add(rsgDot);
        }

        List<Prestamo> prestArea = new ArrayList<>(prestamosPorArea.getOrDefault(parentName, List.of()));
        for (String child : children) prestArea.addAll(prestamosPorArea.getOrDefault(child, List.of()));
        if (!prestArea.isEmpty()) {
            FontIcon prestIcon = new FontIcon("mdi2c-clipboard-arrow-right-outline");
            prestIcon.setIconSize(12);
            Label prestDot = new Label(" " + prestArea.size());
            prestDot.setGraphic(prestIcon);
            prestDot.setContentDisplay(ContentDisplay.LEFT);
            prestDot.getStyleClass().addAll("org-prestamo-badge", "org-alert-badge-clickable");
            final List<Prestamo> prestFinal = List.copyOf(prestArea);
            prestDot.setOnMouseClicked(e -> { e.consume(); onPrestClick.accept(parentName, prestFinal); });
            AccessibilityUtils.asButton(prestDot, "Ver préstamos de " + parentName);
            Tooltip.install(prestDot, new Tooltip(FormatUtils.plural(prestArea.size(), "préstamo activo", "préstamos activos") + " en esta área — clic para verlos"));
            header.getChildren().add(prestDot);
        }

        List<Comodato> comodArea = new ArrayList<>(comodatosPorArea.getOrDefault(parentName, List.of()));
        for (String child : children) comodArea.addAll(comodatosPorArea.getOrDefault(child, List.of()));
        if (!comodArea.isEmpty()) {
            FontIcon comodIcon = new FontIcon("mdi2h-handshake-outline");
            comodIcon.setIconSize(12);
            Label comodDot = new Label(" " + comodArea.size());
            comodDot.setGraphic(comodIcon);
            comodDot.setContentDisplay(ContentDisplay.LEFT);
            comodDot.getStyleClass().addAll("org-comodato-badge", "org-alert-badge-clickable");
            final List<Comodato> comodFinal = List.copyOf(comodArea);
            comodDot.setOnMouseClicked(e -> { e.consume(); onComodClick.accept(parentName, comodFinal); });
            AccessibilityUtils.asButton(comodDot, "Ver comodatos de " + parentName);
            Tooltip.install(comodDot, new Tooltip(FormatUtils.plural(comodArea.size(), "comodato activo", "comodatos activos") + " en esta área — clic para verlos"));
            header.getChildren().add(comodDot);
        }

        if (!SessionManager.isAdmin()
                && SessionManager.getCurrentUser().getArea() != null
                && SessionManager.getCurrentUser().getArea().equals(parentName)) {
            Label badge = new Label("Tu área");
            badge.getStyleClass().add("org-my-area-badge");
            header.getChildren().add(badge);
        }
        section.setGraphic(header);

        // ── Content ───────────────────────────────────────────────────
        VBox content = new VBox(8);
        content.setPadding(new Insets(10, 8, 10, 12));

        List<Producto> directProds = productosPorArea.getOrDefault(parentName, List.of());
        if (!directProds.isEmpty()) {
            addProductPreview(content, directProds, parentName);
            if (!children.isEmpty()) {
                Separator sep = new Separator();
                sep.getStyleClass().add("org-sep");
                content.getChildren().add(sep);
            }
        }

        for (String child : children) {
            if (accessible != null && !accessible.contains(child)) continue;
            List<Producto> childProds = productosPorArea.getOrDefault(child, List.of());
            if (!filter.isBlank() && !child.toLowerCase().contains(filter)
                    && !matchesFilter(childProds, filter)) continue;
            if (filter.isBlank() && isEmptyArea(child) && !isOwnArea(child)) continue;

            boolean isMyArea = !SessionManager.isAdmin()
                && child.equals(SessionManager.getCurrentUser().getArea());

            VBox childCard = new VBox(0);
            childCard.getStyleClass().add("org-child-card");
            if (isMyArea) childCard.getStyleClass().add("org-child-card-myarea");
            VBox.setMargin(childCard, new Insets(0, 0, 0, 8));

            HBox childHeader = new HBox(8);
            childHeader.getStyleClass().add("org-child-header");
            childHeader.setAlignment(Pos.CENTER_LEFT);
            childHeader.setPadding(new Insets(9, 12, 9, 12));

            FontIcon dirIcon = new FontIcon("mdi2f-folder-outline");
            dirIcon.setIconSize(14);
            dirIcon.getStyleClass().add("org-dir-icon");
            Label childName = new Label(child);
            childName.getStyleClass().add("org-child-label");
            childName.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(childName, Priority.ALWAYS);

            Label childValor = new Label(FormatUtils.formatCurrency(valorPatrimonial(childProds)));
            childValor.getStyleClass().add("org-area-valor");
            soloSiVeValores(childValor);

            Label childCount = new Label(String.valueOf(childProds.size()));
            childCount.getStyleClass().add("org-area-count");
            if (isMyArea) childCount.getStyleClass().add("org-area-count-myarea");

            childHeader.getChildren().addAll(dirIcon, childName);
            agregarAvance(childHeader, child);
            childHeader.getChildren().addAll(childValor, childCount);

            long alertasChild = childProds.stream()
                .filter(p -> p.getEstado() == EstadoProducto.VENCIDO)
                .count();
            if (alertasChild > 0) {
                FontIcon alertIcon = new FontIcon("mdi2a-alert-circle");
                alertIcon.setIconSize(12);
                Label alertDot = new Label(" " + alertasChild);
                alertDot.setGraphic(alertIcon);
                alertDot.setContentDisplay(ContentDisplay.LEFT);
                alertDot.getStyleClass().addAll("org-alert-badge", "org-alert-badge-clickable");
                alertDot.setOnMouseClicked(e -> { e.consume(); onAreaClick.show(child, childProds, true); });
                AccessibilityUtils.asButton(alertDot, "Ver bienes con alerta de " + child);
                Tooltip.install(alertDot, new Tooltip(FormatUtils.plural(alertasChild, "bien", "bienes") + " con garantía vencida en " + child + " — clic para verlos"));
                childHeader.getChildren().add(alertDot);
            }

            List<Resguardo> rsgChild = resguardosPorArea.getOrDefault(child, List.of());
            if (!rsgChild.isEmpty()) {
                FontIcon rsgIcon = new FontIcon("mdi2c-clipboard-account-outline");
                rsgIcon.setIconSize(12);
                Label rsgDot = new Label(" " + rsgChild.size());
                rsgDot.setGraphic(rsgIcon);
                rsgDot.setContentDisplay(ContentDisplay.LEFT);
                rsgDot.getStyleClass().addAll("org-resguardo-badge", "org-alert-badge-clickable");
                final List<Resguardo> rsgChildFinal = List.copyOf(rsgChild);
                rsgDot.setOnMouseClicked(e -> { e.consume(); onRsgClick.accept(child, rsgChildFinal); });
                AccessibilityUtils.asButton(rsgDot, "Ver resguardos de " + child);
                Tooltip.install(rsgDot, new Tooltip(FormatUtils.plural(rsgChild.size(), "resguardo activo", "resguardos activos") + " en " + child + " — clic para verlos"));
                childHeader.getChildren().add(rsgDot);
            }

            List<Prestamo> prestChild = prestamosPorArea.getOrDefault(child, List.of());
            if (!prestChild.isEmpty()) {
                FontIcon prestIcon = new FontIcon("mdi2c-clipboard-arrow-right-outline");
                prestIcon.setIconSize(12);
                Label prestDot = new Label(" " + prestChild.size());
                prestDot.setGraphic(prestIcon);
                prestDot.setContentDisplay(ContentDisplay.LEFT);
                prestDot.getStyleClass().addAll("org-prestamo-badge", "org-alert-badge-clickable");
                final List<Prestamo> prestChildFinal = List.copyOf(prestChild);
                prestDot.setOnMouseClicked(e -> { e.consume(); onPrestClick.accept(child, prestChildFinal); });
                AccessibilityUtils.asButton(prestDot, "Ver préstamos de " + child);
                Tooltip.install(prestDot, new Tooltip(FormatUtils.plural(prestChild.size(), "préstamo activo", "préstamos activos") + " en " + child + " — clic para verlos"));
                childHeader.getChildren().add(prestDot);
            }

            List<Comodato> comodChild = comodatosPorArea.getOrDefault(child, List.of());
            if (!comodChild.isEmpty()) {
                FontIcon comodIcon = new FontIcon("mdi2h-handshake-outline");
                comodIcon.setIconSize(12);
                Label comodDot = new Label(" " + comodChild.size());
                comodDot.setGraphic(comodIcon);
                comodDot.setContentDisplay(ContentDisplay.LEFT);
                comodDot.getStyleClass().addAll("org-comodato-badge", "org-alert-badge-clickable");
                final List<Comodato> comodChildFinal = List.copyOf(comodChild);
                comodDot.setOnMouseClicked(e -> { e.consume(); onComodClick.accept(child, comodChildFinal); });
                AccessibilityUtils.asButton(comodDot, "Ver comodatos de " + child);
                Tooltip.install(comodDot, new Tooltip(FormatUtils.plural(comodChild.size(), "comodato activo", "comodatos activos") + " en " + child + " — clic para verlos"));
                childHeader.getChildren().add(comodDot);
            }

            if (isMyArea) {
                Label badge = new Label("Tu área");
                badge.getStyleClass().add("org-my-area-badge");
                childHeader.getChildren().add(badge);
            }
            if (!childProds.isEmpty()) {
                String areaKey = child;
                childHeader.setOnMouseClicked(e -> onAreaClick.show(areaKey, childProds, false));
                AccessibilityUtils.asButton(childHeader, "Ver bienes de " + child);
                Tooltip.install(childHeader, new Tooltip("Ver todos los bienes de " + child));
            }
            childCard.getChildren().add(childHeader);

            if (!childProds.isEmpty()) {
                VBox prodsBox = new VBox(0);
                prodsBox.getStyleClass().add("org-products-inner-box");
                prodsBox.setPadding(new Insets(0, 8, 8, 8));
                addProductPreview(prodsBox, childProds, child);
                childCard.getChildren().add(prodsBox);
            }

            content.getChildren().add(childCard);
        }

        section.setContent(content);
        orgTree.getChildren().add(section);
    }

    private HBox buildProductRow(Producto p) {
        HBox row = new HBox(8);
        row.getStyleClass().add("org-product-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(4, 8, 4, 12));
        // 11-dic-2026: with icons, as every other list — its categoría in its color, and the person.
        FontIcon cat = com.sibim.util.CategoriaIcons.iconFor(p.getCategoriaNombre());
        String hex = p.getCategoriaColor() != null && p.getCategoriaColor().matches("#[0-9A-Fa-f]{6}") ? p.getCategoriaColor() : "#64748B";
        // Its color as a looked-up color of the box, which the icon's CSS reads: in this screen the
        // theme's own icon color won over setIconColor (they came out #24292F).
        cat.getStyleClass().add("org-product-cat");
        StackPane catBox = new StackPane(cat);
        catBox.setStyle("-cat-color: " + com.sibim.util.AppColors.legibleSobreBlanco(hex) + ";");
        catBox.setMinWidth(18);
        if (p.getCategoriaNombre() != null) Tooltip.install(catBox, new Tooltip(p.getCategoriaNombre()));
        Label code = new Label(p.getCodigo());
        code.getStyleClass().add("org-product-code");
        code.setMinWidth(80);
        Label name = new Label(p.getNombre());
        name.getStyleClass().add("org-product-name");
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        // Who holds it matters more than a quantity that is 1 for almost every bien.
        String resguardante = p.getResguardante() != null && !p.getResguardante().isBlank()
            ? p.getResguardante() : "Sin resguardante";
        Label stock = new Label(p.getStockActual() == 1 ? resguardante
            : resguardante + " · Cant. " + p.getStockActual());
        stock.getStyleClass().add("org-product-stock");
        boolean sinQuien = p.getResguardante() == null || p.getResguardante().isBlank();
        stock.setGraphic(new FontIcon(sinQuien ? "mdi2a-account-question-outline" : "mdi2a-account-outline"));
        if (sinQuien) stock.getStyleClass().add("org-product-sin-quien");
        // The resguardante whole (a name read «SAN…» at 1366 px, 18-nov-2026); the long
        // name of the bien gives way instead, and says itself whole on hover.
        stock.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        name.setTooltip(new javafx.scene.control.Tooltip(p.getNombre()));
        stock.getStyleClass().add(switch (p.getEstado()) {
            default         -> "stock-ok";
        });
        row.getChildren().addAll(catBox, code, name, stock);
        return row;
    }

    /** The first five bienes of an área; the rest open in its dialog, whose
     *  table only draws the rows on screen. They used to be built here too,
     *  hidden, for every área on every rebuild (load, each search, "solo
     *  alertas"): some 13 000 nodes for 3 300 bienes, which froze the screen. */
    private void addProductPreview(Pane container, List<Producto> prods, String areaName) {
        int preview = Math.min(prods.size(), 5);
        for (int i = 0; i < preview; i++)
            container.getChildren().add(buildProductRow(prods.get(i)));

        if (prods.size() > 5) {
            Hyperlink more = new Hyperlink("  +" + (prods.size() - 5) + " bienes más — ver todos");
            more.getStyleClass().add("org-more-link");
            more.setOnAction(e -> onAreaClick.show(areaName, prods, false));
            container.getChildren().add(more);
        }
    }

    /** What an área's bienes are worth is not shown to a dirección. */
    private static void soloSiVeValores(Label valor) {
        boolean ve = com.sibim.session.Permisos.veValores();
        valor.setVisible(ve);
        valor.setManaged(ve);
    }

    static BigDecimal valorPatrimonial(List<Producto> prods) {
        return prods.stream()
            .map(Producto::getValorTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean matchesFilter(List<Producto> prods, String filter) {
        return prods.stream().anyMatch(p ->
            p.getNombre().toLowerCase().contains(filter)
            || (p.getCodigo() != null && p.getCodigo().toLowerCase().contains(filter)));
    }

    private boolean anyAccessible(Set<String> accessible, List<String> areas) {
        return accessible == null || areas.stream().anyMatch(accessible::contains);
    }
}
