package com.sibim.session;

/**
 * Small hand-off for cross-view navigation that needs to carry a bit of
 * state (e.g. Organigrama → Bienes filtered by area). MainController
 * reloads each view's FXML fresh on every navigation, so there is no
 * standing reference between controllers — the source sets a pending value
 * here right before triggering navigation, and the destination consumes
 * (reads + clears) it once, in its own initialize().
 */
public final class NavigationContext {

    private NavigationContext() {}

    private static String  pendingAreaFilter;
    private static String  pendingCategoryFilter;
    private static String  pendingProductId;
    private static boolean pendingNuevoBien;
    private static boolean pendingTransferir;
    private static String  pendingAccionMovimientos;

    private static String pendingBusqueda;

    /** Set before navigating to Bienes to open on this search (a person's bienes), or to Resguardos
     *  and Préstamos to open on that folio with its detail. */
    public static void setPendingBusqueda(String texto) { pendingBusqueda = texto; }

    /** Reads and clears it; null when none. */
    public static String consumePendingBusqueda() {
        String v = pendingBusqueda;
        pendingBusqueda = null;
        return v;
    }

    private static String pendingPestanaBienes;

    /** Set before navigating to Bienes to open on one of its tabs («En mal estado», from an área's
     *  Inicio): the name of a {@code ProductoFiltro.Pendiente}. */
    public static void setPendingPestanaBienes(String cual) { pendingPestanaBienes = cual; }

    /** Reads and clears it; null when none. */
    public static String consumePendingPestanaBienes() {
        String v = pendingPestanaBienes;
        pendingPestanaBienes = null;
        return v;
    }

    private static String pendingAbrir;

    /** Set before navigating to a screen to open one of its windows on arriving
     *  (a guide's "Probarlo ahora"). */
    public static void setPendingAbrir(String accion) { pendingAbrir = accion; }

    /** Reads and clears it; "" when none. */
    public static String consumePendingAbrir() {
        String v = pendingAbrir;
        pendingAbrir = null;
        return v != null ? v : "";
    }

    /** Set before navigating to Movimientos to open one of its panels
     *  ("por-recibir" or "pendientes") — used by the notification bell. */
    public static void setPendingAccionMovimientos(String accion) { pendingAccionMovimientos = accion; }

    /** Reads and clears it; "" when none. */
    public static String consumePendingAccionMovimientos() {
        String v = pendingAccionMovimientos;
        pendingAccionMovimientos = null;
        return v != null ? v : "";
    }

    public static void setPendingAreaFilter(String area) {
        pendingAreaFilter = area;
    }

    /** Reads and clears the pending area filter — null if none was set. */
    public static String consumePendingAreaFilter() {
        String value = pendingAreaFilter;
        pendingAreaFilter = null;
        return value;
    }

    /** Set before navigating to Productos — the controller will apply this
     *  category name as the initial filter (used by Dashboard PieChart). */
    public static void setPendingCategoryFilter(String categoryName) {
        pendingCategoryFilter = categoryName;
    }

    /** Reads and clears the pending category filter — null if none was set. */
    public static String consumePendingCategoryFilter() {
        String value = pendingCategoryFilter;
        pendingCategoryFilter = null;
        return value;
    }

    /** Set before navigating to Productos — the controller will scroll to
     *  and select the bien with this ID on first load. */
    public static void setPendingProductId(String id) {
        pendingProductId = id;
    }

    /** Reads and clears the pending product ID — null if none was set. */
    public static String consumePendingProductId() {
        String value = pendingProductId;
        pendingProductId = null;
        return value;
    }

    public static void setPendingNuevoBien() { pendingNuevoBien = true; }

    /** Reads and clears the flag. Returns true if Ctrl+N triggered a new-bien request. */
    public static boolean consumePendingNuevoBien() {
        boolean v = pendingNuevoBien;
        pendingNuevoBien = false;
        return v;
    }

    /** Set before navigating to Movimientos to open "Transferir arrastrando"
     *  (the Inicio's quick action). */
    public static void setPendingTransferir() { pendingTransferir = true; }

    public static boolean consumePendingTransferir() {
        boolean v = pendingTransferir;
        pendingTransferir = false;
        return v;
    }
}
