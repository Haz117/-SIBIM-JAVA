package com.sibim.util;

import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;

/** Scrolls a long page to one of its sections (index chips, summary cards). */
public final class Desplazamiento {

    /** On a section that can be out of sight (Configuración shows one at a time): what brings it. */
    public static final String MOSTRAR = "seccion.mostrar";

    private Desplazamiento() {}

    /** Brings the section {@code destino} is in, if it isn't showing. */
    public static void mostrar(Node destino) {
        for (Node n = destino; n != null; n = n.getParent())
            if (n.getProperties().get(MOSTRAR) instanceof Runnable r) { if (!n.isVisible()) r.run(); return; }
    }

    /** The page {@code enLaPagina} is in, from its beginning. */
    public static void arriba(Node enLaPagina) {
        for (Parent p = enLaPagina.getParent(); p != null; p = p.getParent())
            if (p instanceof ScrollPane sp) { sp.setVvalue(0); return; }
    }

    /** Brings {@code destino} to the top of the ScrollPane that contains it.
     *  Resolved when called: before a page is shown its ScrollPane has no skin
     *  and its content can't be reached through getParent(). */
    public static void irA(Node destino) {
        if (destino == null) return;
        mostrar(destino);
        ScrollPane scroll = null;
        for (Parent p = destino.getParent(); p != null; p = p.getParent())
            if (p instanceof ScrollPane sp) { scroll = sp; break; }
        if (scroll == null || scroll.getContent() == null) return;
        Node contenido = scroll.getContent();
        double desplazable = contenido.getBoundsInLocal().getHeight() - scroll.getViewportBounds().getHeight();
        if (desplazable <= 0) return;
        Point2D enEscena = destino.localToScene(0, 0);
        Point2D enContenido = contenido.sceneToLocal(enEscena);
        scroll.setVvalue(Math.max(0, Math.min(1, (enContenido.getY() - 12) / desplazable)));
        destino.requestFocus();
    }
}
