package com.sibim.util;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The USB memories plugged in right now (7-dic-2026), for «Guardar en la USB»
 * in the «PDF generado» window: a PDF that goes to another office often leaves
 * on one. Windows says which drives are removable; a card reader with no card
 * and the DVD are left out. An external disk counts as fixed, so it isn't here.
 */
public final class UnidadesUsb {

    private UnidadesUsb() {}

    /** A USB: its root (E:\), its letter (E:) and its name if it has one (KINGSTON). */
    public record Usb(Path raiz, String letra, String nombre) {
        /** «la USB (E:)», or «KINGSTON (E:)» when it has a name. */
        public String etiqueta() {
            return nombre == null || nombre.isBlank() ? "la USB (" + letra + ")" : nombre.trim() + " (" + letra + ")";
        }
    }

    /** May take a moment (a drive waking up): call it away from the FX thread. */
    public static List<Usb> conectadas() {
        List<Usb> l = new ArrayList<>();
        for (Path raiz : FileSystems.getDefault().getRootDirectories()) {
            String letra = letra(raiz);
            if (letra.startsWith("A") || letra.startsWith("B")) continue;     // old floppy letters
            try {
                FileStore fs = Files.getFileStore(raiz);
                if (Boolean.TRUE.equals(fs.getAttribute("volume:isRemovable"))
                        && !Boolean.TRUE.equals(fs.getAttribute("volume:isCdrom"))
                        && !fs.isReadOnly()) {
                    l.add(new Usb(raiz, letra, fs.name()));
                }
            } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
                // no card in the reader, or not Windows: not a place to save
            }
        }
        return l;
    }

    /** «E:» from «E:\». */
    static String letra(Path raiz) {
        String s = raiz.toString().replace("\\", "").replace("/", "");
        return s.isEmpty() ? raiz.toString() : s;
    }
}
