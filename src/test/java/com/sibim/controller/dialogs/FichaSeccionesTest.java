package com.sibim.controller.dialogs;

import com.sibim.controller.dialogs.FichaSecciones.Estado;
import com.sibim.controller.dialogs.FichaSecciones.Papel;
import com.sibim.model.Producto;
import com.sibim.util.EstadoFisico;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 11-dic-2026: the ficha by sections shows a vehicle's papers as ✓ and ✗, not inside its descripción. */
class FichaSeccionesTest {

    private static Producto camioneta(String descripcion) {
        Producto p = new Producto();
        p.setDescripcion(descripcion);
        return p;
    }

    @Test
    void losPapelesDeUnVehiculo_comoLosDiceSuDescripcion() {
        Producto p = camioneta("Inventario anterior: DIF-155. F-150 PICK UP. Placas: NO. Estatus: FUNCIONANDO. "
            + "Tarjeta de circulación: NO. Tenencia pagada: NO. Seguro: SI. Verificación: NO.");
        p.setNoPolizaSeguro("1004089");
        p.setCilindraje("6");
        p.setNoMotor("NO");   // 11-dic-2026: DIF/04 has «NO» written there; it is not its número de motor
        List<Papel> papeles = FichaSecciones.papeles(p);
        assertEquals(List.of(
            new Papel("Placas", "No tiene", Estado.NO, null),
            new Papel("Tarjeta de circulación", "No", Estado.NO, null),
            new Papel("Tenencia pagada", "No", Estado.NO, null),
            new Papel("Seguro", "Sí · póliza 1004089", Estado.SI, null),
            new Papel("Verificación", "No", Estado.NO, null),
            new Papel("Cilindros", "6", Estado.OTRO, "mdi2e-engine-outline")), papeles);
    }

    @Test
    void conPlacas_lasDice_yLoQueNoSeEscribioQuedaSinDato() {
        Producto p = camioneta("Placas: HGA-12-34. Tarjeta de circulación: SÍ.");
        List<Papel> papeles = FichaSecciones.papeles(p);
        assertEquals(new Papel("Placas", "HGA-12-34", Estado.SI, null), papeles.get(0));
        assertEquals(new Papel("Tarjeta de circulación", "Sí", Estado.SI, null), papeles.get(1));
        assertEquals(new Papel("Tenencia pagada", "Sin dato", Estado.OTRO, null), papeles.get(2));
        assertEquals(5, papeles.size(), "sin cilindros ni motor no salen");
    }

    @Test
    void laDescripcionDeUnVehiculo_sinLoQueYaDiceSuSeccion() {
        Producto p = camioneta("Inventario anterior: DIF-155. Placas: NO. Estatus: FUNCIONANDO. Seguro: SI.");
        assertEquals("Inventario anterior: DIF-155.", FichaSecciones.descripcion(p, true));
        assertEquals(p.getDescripcion(), FichaSecciones.descripcion(p, false), "de otro bien, completa");
        assertEquals("", FichaSecciones.descripcion(camioneta(null), true));
    }

    @Test
    void elEstadoFisico_conElColorYElDibujoDeBienes() {
        assertEquals("bien-estado-bueno", EstadoFisico.clase("BUENO"));
        assertEquals("bien-estado-regular", EstadoFisico.clase(" regular "));
        assertEquals("bien-estado-malo", EstadoFisico.clase("Deficiente"));
        assertEquals("bien-estado-otro", EstadoFisico.clase(null));
        assertEquals("mdi2c-check-circle-outline", EstadoFisico.icono("Bueno"));
        assertEquals("mdi2a-alert-outline", EstadoFisico.icono("REGULAR"));
        assertEquals("mdi2c-close-circle-outline", EstadoFisico.icono("Malo"));
        assertEquals("mdi2h-help-circle-outline", EstadoFisico.icono("Para reparar"));
    }
}
