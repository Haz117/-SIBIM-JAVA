package com.sibim.service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * The photos a PDF came out without because the internet failed while they were downloaded.
 *
 * 11-dic-2026: during a two-minute outage a PDF of DIF/03 and DIF/04 came out without its 5
 * photos, and nobody was told: FotosPdf skips a photo it can't read so the report never fails.
 * FotosPdf now notes each one it gave up on (after trying again), and the «Listo» window of the
 * next PDF says so, so it's made again before it's printed. Only network failures are noted: a
 * photo that no longer exists, or that lives on another PC, wouldn't come back by trying again.
 */
public final class FotosQueFaltaron {

    /** Older notes belong to a PDF whose window was never shown (one made in the background). */
    static final long VIGENCIA_MS = 10 * 60_000L;
    private static final int MAXIMO = 500;

    private record Falta(String codigo, long cuando) {}

    private static final ConcurrentLinkedDeque<Falta> FALTAS = new ConcurrentLinkedDeque<>();

    private FotosQueFaltaron() {}

    /** What a PDF lacks: how many photos, of which bienes (in order, without repeats). */
    public record Faltantes(int fotos, List<String> bienes) {
        /** «Salió sin 5 fotos de DIF/03 y DIF/04: …». */
        public String texto() {
            String de;
            if (bienes.size() <= 3) {
                de = bienes.size() == 1 ? bienes.get(0)
                    : String.join(", ", bienes.subList(0, bienes.size() - 1)) + " y " + bienes.get(bienes.size() - 1);
            } else {
                int mas = bienes.size() - 3;
                de = String.join(", ", bienes.subList(0, 3)) + " y " + mas + (mas == 1 ? " bien más" : " bienes más");
            }
            return "Salió sin " + fotos + (fotos == 1 ? " foto" : " fotos") + " de " + de
                + (fotos == 1 ? ": no se pudo descargar" : ": no se pudieron descargar")
                + " porque falló el internet. Vuelve a generarlo antes de imprimirlo o guardarlo.";
        }
    }

    static void anotar(String codigo) {
        FALTAS.addLast(new Falta(codigo == null || codigo.isBlank() ? "un bien sin número" : codigo.trim(),
            System.currentTimeMillis()));
        while (FALTAS.size() > MAXIMO) FALTAS.pollFirst();
    }

    /** What was noted in the last minutes, forgetting it; null when nothing was. */
    public static Faltantes tomar() {
        long desde = System.currentTimeMillis() - VIGENCIA_MS;
        int fotos = 0;
        LinkedHashSet<String> bienes = new LinkedHashSet<>();
        for (Iterator<Falta> it = FALTAS.iterator(); it.hasNext(); ) {
            Falta f = it.next();
            it.remove();
            if (f.cuando() < desde) continue;
            fotos++;
            bienes.add(f.codigo());
        }
        return fotos == 0 ? null : new Faltantes(fotos, new ArrayList<>(bienes));
    }

    /** For tests: forget everything. */
    static void olvidar() { FALTAS.clear(); }
}
