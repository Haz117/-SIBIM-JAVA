package com.sibim.controller.dialogs;

import com.sibim.util.HojaDeEtiquetas.Tipo;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 15-dic-2026: «se desperdicia mucho espacio». «¿Dónde empiezo?» draws the sheet that was left
 *  with free places and says where the labels go. */
class DondeEmpezarDialogTest extends ApplicationTest {

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new Pane(), 200, 100));
        stage.show();
    }

    @Test
    void diceCuantasVanEnEsaHoja_yCuantasEnHojasNuevas() {
        assertEquals("Van las 3 en esa hoja, del lugar 10 al 12.", DondeEmpezarDialog.cuantoVa(Tipo.OFICIAL, 9, 3));
        assertEquals("Va en el lugar 10 de esa hoja.", DondeEmpezarDialog.cuantoVa(Tipo.OFICIAL, 9, 1));
        assertEquals("Van 3 en esa hoja y 5 en 1 hoja nueva.", DondeEmpezarDialog.cuantoVa(Tipo.OFICIAL, 9, 8));
        assertEquals("Van 5 en esa hoja y 30 en 2 hojas nuevas.", DondeEmpezarDialog.cuantoVa(Tipo.QR, 15, 35));
        assertEquals("Van en 2 hojas nuevas.", DondeEmpezarDialog.cuantoVa(Tipo.OFICIAL, 0, 13));
    }

    @Test
    void laHojaSeDibuja_conLoUsado_loLibre_yDondeVan() {
        Dialog<Integer>[] d = new Dialog[1];
        interact(() -> d[0] = DondeEmpezarDialog.crear(Tipo.OFICIAL, 2, 9));
        DialogPane panel = d[0].getDialogPane();
        GridPane hoja = (GridPane) panel.lookup("#" + DondeEmpezarDialog.ID_HOJA);
        List<Label> lugares = hoja.getChildren().stream().map(n -> (Label) n).toList();
        assertEquals(12, lugares.size(), "tres por cuatro, como la hoja");
        assertTrue(lugares.get(0).getStyleClass().contains("hoja-etq-usado"));
        assertTrue(lugares.get(9).getStyleClass().contains("hoja-etq-va"));
        assertEquals("1", lugares.get(9).getText());
        assertEquals("2", lugares.get(10).getText());
        assertTrue(lugares.get(11).getStyleClass().contains("hoja-etq-libre"));
        Label cuenta = (Label) panel.lookup("#dondeEmpezarCuenta");
        assertEquals("Van las 2 en esa hoja, del lugar 10 al 11.", cuenta.getText());

        interact(() -> lugares.get(10).getOnMouseClicked().handle(null));
        assertEquals("Van las 2 en esa hoja, del lugar 11 al 12.", cuenta.getText(), "tocar un lugar lo elige");
        assertTrue(lugares.get(9).getStyleClass().contains("hoja-etq-libre"), "el 10 se queda libre");

        ButtonType aqui = boton(panel, ButtonBar.ButtonData.OK_DONE), nueva = boton(panel, ButtonBar.ButtonData.OTHER);
        assertEquals(10, d[0].getResultConverter().call(aqui), "empieza en el lugar 11");
        assertEquals(0, d[0].getResultConverter().call(nueva), "hoja nueva");
        assertNull(d[0].getResultConverter().call(ButtonType.CANCEL), "cancelar no imprime");
    }

    @Test
    void laHojaDeQr_cuatroPorCinco() {
        Dialog<Integer>[] d = new Dialog[1];
        interact(() -> d[0] = DondeEmpezarDialog.crear(Tipo.QR, 30, 18));
        GridPane hoja = (GridPane) d[0].getDialogPane().lookup("#" + DondeEmpezarDialog.ID_HOJA);
        assertEquals(20, hoja.getChildren().size());
        assertEquals(4, hoja.getChildren().stream().mapToInt(n -> GridPane.getColumnIndex(n)).max().orElse(0) + 1);
        assertEquals("Van 2 en esa hoja y 28 en 2 hojas nuevas.", ((Label) d[0].getDialogPane().lookup("#dondeEmpezarCuenta")).getText());
    }

    private static ButtonType boton(DialogPane p, ButtonBar.ButtonData data) {
        return p.getButtonTypes().stream().filter(t -> t.getButtonData() == data).findFirst().orElseThrow();
    }
}
