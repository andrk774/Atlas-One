package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Cross410Test {
    private static final String EN="eng_Latn", FR="fra_Latn", ES="spa_Latn", DE="deu_Latn";
    private static void check(String src,String dst,String original,String raw,String wanted){
        String result=Cross410.clarify(src,dst,original,raw);
        assertEquals(original,wanted,result);
        assertEquals(original,result,Cross410.clarify(src,dst,original,result));
    }
    private static void unchanged(String src,String dst,String original,String translated){
        check(src,dst,original,translated,translated);
    }

    @Test public void deliveryRequiresAnEmptyRecipientSlot(){
        String original="Der Bote hat die Sendung bei uns abgegeben.";
        check(DE,EN,original,"The messenger dropped the package off.","The messenger dropped the package off with us.");
        check(DE,EN,"Sie hat den Brief bei mir hinterlegt.","She left the letter.","She left the letter with me.");
        check(DE,EN,"Er hat das Paket bei euch abgeliefert.","He dropped off the parcel because I was away.",
                "He dropped off the parcel with you because I was away.");
        unchanged(DE,EN,original,"The messenger left the package with us.");
        unchanged(DE,EN,original,"The messenger left the package at our house.");
        unchanged(DE,EN,"Der Bote hat die Sendung bei der Post abgegeben.","The messenger left the package.");
        unchanged(DE,EN,"Der Bote hat bei uns gearbeitet.","He left the letter.");
    }

    @Test public void pressingDependsOnBusinessOrClothes(){
        check(FR,EN,"Notre pressing ouvre plus tôt le mardi.","Our press opens earlier on Tuesdays.",
                "Our dry cleaner's opens earlier on Tuesdays.");
        check(FR,EN,"Elle a laissé sa robe au pressing.","She left her dress at the pressing.",
                "She left her dress at the dry cleaner's.");
        unchanged(FR,EN,"Le pressing ferme les espaces.","The press closes the gaps.");
        unchanged(FR,EN,"La presse ferme tôt.","The press closes early.");
        unchanged(FR,EN,"Notre pressing ouvre tôt.","Our dry cleaner's opens early.");
        unchanged(FR,EN,"Il résiste au pressing.","He stands up to the press.");
    }

    @Test public void extensionNeedsElectricalEvidence(){
        check(FR,EN,"Prends ta rallonge et ton chargeur.","Take your extension and your charger.",
                "Take your extension cord and your charger.");
        check(FR,EN,"Où est la rallonge électrique?","Where is the extension?","Where is the extension cord?");
        unchanged(FR,EN,"Prends ta rallonge.","Take your extension.");
        unchanged(FR,EN,"La rallonge de la table est près du chargeur.","The extension is near the charger.");
        unchanged(FR,EN,"Prends ta rallonge et ton chargeur.","Take your extension lead and your charger.");
    }

    @Test public void equalSharesAreNotAssumed(){
        check(EN,ES,"Can we divide our bill equally?","¿Podemos dividir la cuenta?",
                "¿Podemos dividir la cuenta a partes iguales?");
        check(EN,ES,"Let's split the cost evenly between us.","Dividamos el coste entre nosotros.",
                "Dividamos el coste a partes iguales entre nosotros.");
        unchanged(EN,ES,"Let's split the cost equally.","Dividamos el costo por igual.");
        unchanged(EN,ES,"Split the bill evenly.","Dividir la cuenta en partes iguales.");
        unchanged(EN,ES,"Can we split the bill?","¿Podemos dividir la cuenta?");
        unchanged(EN,ES,"Do not split the bill evenly.","Dividir la cuenta.");
        unchanged(EN,ES,"Split the bill evenly.","Dividir la cuenta entre dos en montos desiguales.");
        unchanged(EN,ES,"Split the bill unevenly.","Dividir la cuenta.");
        unchanged(EN,ES,"Divide the bill evenly.","Dividir la cuenta por persona.");
    }

    @Test public void doorbellNeedsARingingVerb(){
        check(EN,ES,"Someone rings the doorbell.","Alguien suena la campana.","Alguien toca el timbre.");
        check(EN,ES,"She rang the doorbell twice.","Tocó la campana dos veces.","Tocó el timbre dos veces.");
        unchanged(EN,ES,"She rang the bell.","Tocó la campana.");
        unchanged(EN,ES,"She rang the doorbell.","Tocó la campana de la puerta.");
        unchanged(EN,ES,"Someone rang the doorbell.","Alguien tocó el timbre.");
        unchanged(EN,ES,"Ring the doorbell and the church bell.","Toca la campana.");
        unchanged(EN,ES,"We replaced the doorbell.","Toca la campana.");
    }

    @Test public void wipeRequiresAPhysicalSurfaceAndNoOtherMethod(){
        check(EN,ES,"Could you give our table a quick wipe?","¿Podrías limpiar nuestra mesa rápido?",
                "¿Podrías pasar un paño por nuestra mesa rápido?");
        check(EN,ES,"Give the mirror a brief wipe.","Limpiar el espejo rápidamente.",
                "Pasar un paño por el espejo rápidamente.");
        unchanged(EN,ES,"Using a sponge, give the desk a quick wipe.","Limpiar el escritorio rápidamente.");
        unchanged(EN,ES,"Give the desk a quick wipe with a sponge.","Limpiar el escritorio rápidamente.");
        unchanged(EN,ES,"Can you clean the window quickly?","¿Puedes limpiar la ventana rápidamente?");
        unchanged(EN,ES,"Give the hard drive a quick wipe.","Limpiar el disco rápidamente.");
        unchanged(EN,ES,"Give my table a quick wipe.","Limpiar mi mesa rápidamente con jabón.");
    }

    @Test public void keepProtectedTextAndOtherRoutes(){
        unchanged(EN,FR,"Divide the bill equally.","Dividir la cuenta.");
        unchanged(EN,ES,"See https://foo.com and split the bill evenly.","Dividir la cuenta.");
        unchanged(EN,ES,"Use `split the bill evenly`.","Dividir la cuenta.");
        unchanged(EN,ES,"Divide the bill equally. Divide the bill equally.","Dividir la cuenta.");
        unchanged(EN,ES,"Divide the bill equally.","Dividir la cuenta entre dos o dividir la cuenta entre tres.");
    }
}
