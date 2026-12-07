package com.sibim.util;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** The window after a PDF/Excel is made (7-dic-2026): muestra A with the sheet of B. */
class ArchivoListoTest {

    @BeforeAll
    static void arrancarFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaArrancado) { /* ok */ }
    }

    private static <T> T enFx(Callable<T> c) throws Exception {
        var listo = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try { listo.complete(c.call()); } catch (Throwable t) { listo.completeExceptionally(t); }
        });
        // The first window of the run loads all of SIBIM's styles: slow without a screen.
        return listo.get(60, TimeUnit.SECONDS);
    }

    private static void esperar(String que, Callable<Boolean> cond) throws Exception {
        long fin = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < fin) {
            if (enFx(cond)) return;
            Thread.sleep(60);
        }
        fail("No pasó a tiempo: " + que);
    }

    /** The content in a DialogPane of the real width, with SIBIM's styles, laid out. */
    private static ArchivoListo.Vista armar(File f) throws Exception {
        return enFx(() -> {
            ArchivoListo.Vista v = new ArchivoListo.Vista(null, f, () -> {}, () -> null);
            DialogPane pane = new DialogPane();
            pane.setPrefWidth(620);
            DialogUtil.applyStylesheet(pane);
            pane.setContent(v.raiz);
            new Scene(pane, 620, 560);       // the window's width: a Scene without size is 0 wide until shown
            pane.applyCss();
            pane.layout();
            return v;
        });
    }

    private static void acomodar(ArchivoListo.Vista v) throws Exception {
        enFx(() -> { v.raiz.getScene().getRoot().applyCss(); v.raiz.getScene().getRoot().layout(); return null; });
    }

    @Test
    void pdf_laHojaSeDibujaYLosBotonesVanEnUnRenglonSinCortarse() throws Exception {
        File f = PdfDePrueba.hacer("sibim_resguardo_", 3, false);
        ArchivoListo.Vista v = armar(f);
        enFx(() -> { v.empezar(); return null; });
        esperar("la primera hoja dibujada", () -> v.total() == 3 && v.imagen.getImage() != null);
        acomodar(v);

        enFx(() -> {
            assertTrue(textos(v.raiz).contains("Listo: Resguardo"));
            assertTrue(v.lblDetalle.getText().startsWith("PDF · 3 hojas · "), v.lblDetalle.getText());
            assertEquals("Hoja 1 de 3", v.lblHoja.getText());
            assertTrue(v.btnAntes.isDisabled() && !v.btnDespues.isDisabled());
            assertTrue(v.btnGuardar.isDefaultButton(), "Enter guarda");

            List<ButtonBase> fila = List.of(v.btnGuardar, v.btnImprimir, v.btnAbrir, v.btnMas, v.btnCerrar);
            double y = fila.get(0).localToScene(0, 0).getY();
            double ancho = v.raiz.getScene().getWidth();
            for (ButtonBase b : fila) {
                assertEquals(y, b.localToScene(0, 0).getY(), 1, b.getText() + " en el mismo renglón");
                assertFalse(cortado(b), "«" + b.getText() + "» se ve cortado");
                assertTrue(b.localToScene(b.getWidth(), 0).getX() <= ancho + 0.5, b.getText() + " cabe en la ventana");
            }
            assertTrue(v.nota.isVisible(), "dice que es copia de paso");
            return null;
        });

        // Av Pág: the second sheet.
        enFx(() -> { Event.fireEvent(v.raiz, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.PAGE_DOWN, false, false, false, false)); return null; });
        esperar("la hoja 2", () -> v.actual() == 1 && "Hoja 2 de 3".equals(v.lblHoja.getText()) && v.imagen.getImage() != null);
        enFx(() -> { v.cerrar(); return null; });
    }

    @Test
    void excel_abrirEnExcelPrimeroYSinImprimir() throws Exception {
        File f = File.createTempFile("sibim_inventario_", ".xlsx");
        f.deleteOnExit();
        Files.write(f.toPath(), new byte[2048]);
        ArchivoListo.Vista v = armar(f);
        enFx(() -> {
            assertTrue(textos(v.raiz).contains("Listo: Inventario"));
            assertEquals("Abrir en Excel", v.btnAbrir.getText());
            assertTrue(v.btnAbrir.isDefaultButton());
            assertNull(v.btnImprimir.getParent(), "un Excel no se imprime desde aquí");
            assertEquals("Excel · 2 KB", v.lblDetalle.getText());
            assertNull(v.marco.getParent(), "no hay hoja que dibujar");
            return null;
        });
    }

    /** «Guardar en la USB»: one click, with its name, without stepping on a file already there. */
    @Test
    void guardarEnLaUsb_conSuNombreYDiceDonde(@TempDir Path usb) throws Exception {
        File f = PdfDePrueba.hacer("sibim_resguardo_", 1, false);
        String nombre = NombreDelArchivo.paraGuardar(f, LocalDate.now());
        Files.writeString(usb.resolve(nombre), "ya estaba");
        ArchivoListo.Vista v = armar(f);
        enFx(() -> {
            v.ponerUsb(List.of(new UnidadesUsb.Usb(usb, "E:", "KINGSTON")));
            ButtonBase b = (ButtonBase) v.lugarUsb.getChildren().get(0);
            assertEquals("Guardar en KINGSTON (E:)", b.getText());
            b.fire();
            return null;
        });
        String segundo = nombre.replace(".pdf", " (2).pdf");
        esperar("el archivo en la USB", () -> Files.exists(usb.resolve(segundo)) && v.aviso.isVisible());
        enFx(() -> {
            assertEquals("ya estaba", Files.readString(usb.resolve(nombre)), "no pisó el que ya estaba");
            assertEquals("Guardado en KINGSTON (E:) como «" + segundo + "».", v.lblAviso.getText());
            assertEquals("Ver en la carpeta", v.lnkAviso.getText());
            assertFalse(v.nota.isVisible(), "ya no es copia de paso");
            return null;
        });
        assertEquals(Files.size(f.toPath()), Files.size(usb.resolve(segundo)));
    }

    @Test
    void carpetas_conSuNombre() {
        assertEquals("Documentos", ArchivoListo.nombreDeCarpeta(new File("C:\\Users\\x\\Documents\\a.pdf")));
        assertEquals("Resguardos 2026", ArchivoListo.nombreDeCarpeta(new File("C:\\Users\\x\\Resguardos 2026\\a.pdf")));
        assertEquals("E:", ArchivoListo.nombreDeCarpeta(new File("E:\\a.pdf")));
        assertEquals("7 dic 2026", ArchivoListo.fecha(LocalDate.of(2026, 12, 7)));
        assertEquals("1 hoja", ArchivoListo.hojas(1));
        assertEquals("1,250 hojas", ArchivoListo.hojas(1250));
    }

    private static boolean cortado(ButtonBase b) {
        for (Node n : b.lookupAll(".text")) {
            if (n instanceof Text t && t.getText() != null && b.getText() != null
                    && !t.getText().equals(b.getText()) && (t.getText().endsWith("…") || t.getText().endsWith("...")))
                return true;
        }
        return false;
    }

    private static List<String> textos(Node raiz) {
        List<String> l = new ArrayList<>();
        for (Node n : raiz.lookupAll(".label")) if (n instanceof Label lb) l.add(lb.getText());
        return l;
    }
}
