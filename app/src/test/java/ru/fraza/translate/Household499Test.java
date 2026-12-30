package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Household499Test {
    private static final String EN="eng_Latn",RU="rus_Cyrl",ES="spa_Latn",FR="fra_Latn";
    @Test public void valveIsNotAKey(){
        assertEquals("We closed the water valve.",Sense499.clarify(ES,EN,
                "Cerramos la llave del agua.","We locked the water key."));
        assertEquals("Close the gas valve.",Sense499.clarify(ES,EN,
                "Cierre la llave del gas.","Lock the gas key."));
        assertEquals("He did not close the gas valve.",Sense499.clarify(ES,EN,
                "No cerró la llave del gas.","He did not lock the gas key."));
        for(String s:new String[]{"Encontramos la llave.","Cerró la puerta.","Abrió la llave del gas."})
            assertEquals("Lock the gas key.",Sense499.clarify(ES,EN,s,"Lock the gas key."));
    }
    @Test public void gardenContextAndGrinder(){
        assertEquals("The plants need potting soil.",Sense499.clarify(FR,EN,
                "Les plantes ont besoin de terreau.","The plants need dirt."));
        assertEquals("Dirt.",Sense499.clarify(FR,EN,"Un terreau de conflit.","Dirt."));
        assertEquals("A coffee grinder.",Sense499.clarify(RU,EN,"Кофемолка.","A coffee chick."));
        assertEquals("A coffee chick.",Sense499.clarify(RU,EN,"Цыплёнок.","A coffee chick."));
    }
    @Test public void temperatureIsAnImperativeOnlyInASingleDirectCommand(){
        assertEquals("Установите температуру духовки на 200 °C!",Sense499.clarify(EN,RU,
                "Set your oven to 200 °C!","Настройка духовки на 200 °C!"));
        String noun="Настройка духовки на 200 °C.";
        for(String s:new String[]{"How to set the oven to 200 °C.","Do not set the oven to 200 °C.",
                "I set the oven to 200 °C.","Set the thermostat to 200 °C."})
            assertEquals(noun,Sense499.clarify(EN,RU,s,noun));
    }
}
