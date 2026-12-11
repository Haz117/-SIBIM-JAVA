package com.sibim.util;

/** Named color constants for dialog gradient headers and button accents.
 *  Semantic pairs: each color has a _D (dark) variant used as the gradient endpoint. */
public final class AppColors {
    private AppColors() {}

    public static final String SUCCESS      = "#059669";
    public static final String SUCCESS_D    = "#047857";
    public static final String SUCCESS_DD   = "#065F46";
    public static final String GREEN        = "#166534";
    public static final String GREEN_D      = "#15803D";
    // INFO and CYAN were the neutral dialog accents (blue, teal): guinda shades
    // now, like the rest of the interface. Green, amber and red keep their
    // meaning (done, careful, danger).
    public static final String INFO         = "#9F2241";
    public static final String INFO_D       = "#861C38";
    public static final String WARNING      = "#D97706";
    public static final String WARNING_D    = "#B45309";
    public static final String WARNING_DD   = "#92400E";
    public static final String DANGER       = "#DC2626";
    public static final String DANGER_D     = "#B91C1C";
    // The brand color (names kept from when it was indigo): the institutional
    // guinda, Pantone 1805 C, as in the PDFs and the CSS tokens sibim-indigo*.
    public static final String PRIMARY      = "#9F2241";
    public static final String PRIMARY_D    = "#861C38";
    public static final String INDIGO       = "#691C32";
    public static final String INDIGO_D     = "#521628";
    // Dialog accents that used to be violet: guinda shades now, so no dialog
    // header or button stays purple next to the guinda interface.
    public static final String PURPLE       = "#861C38";
    public static final String PURPLE_D     = "#691C32";
    public static final String DEEP_PURPLE  = "#41111F";
    public static final String CYAN         = "#861C38";
    public static final String CYAN_D       = "#691C32";
    public static final String SLATE        = "#3F4C5E";
    public static final String SLATE_D      = "#334155";
    public static final String SCENE_BG     = "#0F172A";

    /** A color given as an icon on a white row: an icon needs 3:1 against what is behind it
     *  (WCAG 1.4.11). A category color picked by hand that doesn't reach it (18-nov-2026 in
     *  Categorías: amber #F59E0B 2.15:1, cyan #06B6D4 2.43:1, emerald #10B981 2.43:1) is
     *  darkened, keeping its hue, until it does (3.3:1, for the tinted rows); one that already
     *  does comes back as it was. */
    public static String legibleSobreBlanco(String hex) {
        javafx.scene.paint.Color c;
        try { c = javafx.scene.paint.Color.web(hex); }
        catch (IllegalArgumentException | NullPointerException e) { return hex; }
        if (contrasteConBlanco(c) >= 3.3) return hex;
        for (int i = 0; i < 30 && contrasteConBlanco(c) < 3.3; i++) c = c.deriveColor(0, 1, 0.93, 1);
        return String.format("#%02X%02X%02X", (int) Math.round(c.getRed() * 255),
            (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255));
    }

    /** WCAG: what a text needs (4.5:1) and what an icon or a big bold text needs (3:1). */
    public static final double CONTRASTE_TEXTO = 4.5, CONTRASTE_ICONO = 3.0;

    /**
     * A color drawn on a light tint of itself — a categoría's name in its pill, its icon in its
     * circle — darkened, keeping its hue, until it reaches {@code minimo} against that tint.
     * 11-dic-2026: measured against white only, «Cómputo» (#3B82F6) read 3.23:1 in Bienes and the
     * icon of Activos Biológicos (#0EA070) 2.87:1 in Categorías: the tint behind takes contrast.
     *
     * @param alfa how much of the color the tint behind has (the pill 0.08, the circle 0.17)
     */
    public static String legibleSobreTinte(String hex, double alfa, double minimo) {
        javafx.scene.paint.Color c;
        try { c = javafx.scene.paint.Color.web(hex); }
        catch (IllegalArgumentException | NullPointerException e) { return hex; }
        javafx.scene.paint.Color fondo = javafx.scene.paint.Color.WHITE.interpolate(
            javafx.scene.paint.Color.color(c.getRed(), c.getGreen(), c.getBlue()), alfa);
        if (contraste(c, fondo) >= minimo) return hex;
        for (int i = 0; i < 40 && contraste(c, fondo) < minimo; i++) c = c.deriveColor(0, 1, 0.93, 1);
        return String.format("#%02X%02X%02X", (int) Math.round(c.getRed() * 255),
            (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255));
    }

    /** The WCAG contrast between two colors (1 to 21). */
    public static double contraste(javafx.scene.paint.Color a, javafx.scene.paint.Color b) {
        double la = luminancia(a), lb = luminancia(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminancia(javafx.scene.paint.Color c) {
        double[] v = {c.getRed(), c.getGreen(), c.getBlue()};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    /** A color with its transparency, for CSS: «#9F2241» plus «14» was only good for six-digit colors. */
    public static String rgba(javafx.scene.paint.Color c, double alfa) {
        return String.format(java.util.Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
            (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255), alfa);
    }

    static double contrasteConBlanco(javafx.scene.paint.Color c) {
        double[] v = {c.getRed(), c.getGreen(), c.getBlue()};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        double l = 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
        return 1.05 / (l + 0.05);
    }
}
