package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Situations411Test {
    private static final String RU="rus_Cyrl",EN="eng_Latn",FR="fra_Latn",ES="spa_Latn";

    private static void check(String src,String dst,String text,String before,String after){
        assertEquals(text,after,Situations411.correct(src,dst,text,before));
        assertEquals("Repeated application "+text,after,Situations411.correct(src,dst,text,after));
    }
    private static void keep(String src,String dst,String text,String out){
        check(src,dst,text,out,out);
    }

    @Test public void mealsAndHotelRates(){
        check(RU,EN,"Заодно узнай, входит ли завтрак в стоимость проживания.",
                "See if breakfast is part of the cost of living.",
                "While you're at it, see if breakfast is included in the room rate.");
        check(RU,EN,"Включён ли ужин в стоимость проживания?",
                "Is dinner included in the cost of living?",
                "Is dinner included in the room rate?");
        check(RU,EN,"Уточните стоимость проживания в гостинице.",
                "Check the cost of living in the hotel.",
                "Check the cost of accommodation in the hotel.");
        check(RU,EN,"Цена проживания за ночь выросла.",
                "The cost of living per night went up.",
                "The cost of accommodation per night went up.");
    }
    @Test public void excludeOrdinaryCostOfLiving(){
        keep(RU,EN,"Стоимость жизни растёт, завтраки дорожают.",
                "The cost of living is rising, breakfast is getting expensive.");
        keep(RU,EN,"В этом городе высокая стоимость проживания.",
                "The cost of living is high in this city.");
        keep(RU,EN,"Во время завтрака обсудили стоимость проживания в Москве.",
                "At breakfast we discussed the cost of living in Moscow.");
        keep(RU,EN,"Сравни стоимость проживания в отеле и стоимость жизни в городе.",
                "Compare the room rate with the cost of living in the city.");
        keep(RU,EN,"Входит ли завтрак в стоимость проживания?",
                "Is breakfast included in the rate?");
    }

    @Test public void fruitTextureAndAgreement(){
        check(EN,RU,"The peaches are still too hard to eat.",
                "Персики все еще слишком трудно есть.",
                "Персики всё ещё слишком твёрдые, чтобы их есть.");
        check(EN,RU,"These pears are too hard to eat.",
                "Эти груши слишком сложно есть.",
                "Эти груши слишком твёрдые, чтобы их есть.");
        check(EN,RU,"This plum is still too hard to chew.",
                "Эту сливу всё ещё слишком тяжело жевать.",
                "Эта слива всё ещё слишком твёрдая, чтобы её жевать.");
        check(EN,RU,"The mango is too hard to eat.",
                "Манго слишком трудно съесть.",
                "Манго слишком твёрдое, чтобы его съесть.");
        check(EN,RU,"The peach is too hard to eat.",
                "Персик слишком трудно есть.",
                "Персик слишком твёрдый, чтобы его есть.");
    }
    @Test public void avoidDifficultyWithoutPhysicalHardness(){
        String out="Яблоки слишком трудно есть.";
        for(String text:new String[]{"The apples are too hard to eat with chopsticks.",
                "The apples are too hard to find.","I find it too hard to eat apples.",
                "The apples are too difficult to eat.","The task is too hard to finish.",
                "The apples are not too hard to eat.","The pears are too hard to eat."}){
            keep(EN,RU,text,out);
        }
        keep(EN,RU,"The apples are too hard to eat.","Яблоки не слишком трудно есть.");
        keep(EN,RU,"The apple is too hard to eat.","Эти яблоки слишком трудно есть.");
        keep(EN,RU,"The pears are too hard to eat.","Груши слишком твёрдые, чтобы их есть.");
    }

    @Test public void distinguishCheckoutInMeetingDirections(){
        check(FR,EN,"On se retrouve à l’entrée principale ou devant les caisses ?",
                "I'll meet you at the main entrance or in front of the boxes?",
                "Shall we meet at the main entrance or in front of the checkouts?");
        check(FR,EN,"Je t'attends devant les caisses du supermarché.",
                "I'm waiting for you in front of the boxes at the supermarket.",
                "I'm waiting for you in front of the checkouts at the supermarket.");
        check(FR,EN,"Retrouvons-nous près de la caisse du magasin.",
                "Let's meet near the box in the store.",
                "Let's meet near the checkout in the store.");
    }
    @Test public void distinguishRetailFromTicketOffice(){
        check(FR,EN,"On se retrouve devant les caisses du supermarché ?",
                "I'll meet you at the supermarket box office?",
                "Shall we meet in front of the supermarket checkouts?");
        check(FR,EN,"Je t’attends à côté des caisses du magasin.",
                "I'll be waiting for you by the store boxes.",
                "I'll be waiting for you by the store checkouts.");
        check(FR,EN,"Je t’attends derrière la caisse du magasin.",
                "I'll wait for you at the store box office.",
                "I'll wait for you behind the store checkout.");
        keep(FR,EN,"On se retrouve à l’entrée principale ou devant les caisses ?",
                "I'll meet you at the main entrance or at the box office?");
        keep(FR,EN,"On se retrouve devant les caisses du cinéma ?",
                "I'll meet you at the box office?");
        keep(FR,EN,"On se retrouve à la boutique du musée ou devant les caisses du musée ?",
                "I'll meet you at the museum shop or at the box office?");
        keep(FR,EN,"On se retrouve à la caisse du magasin pour le billet de concert ?",
                "I'll meet you at the store box office for a concert ticket?");
    }

    @Test public void excludeActualContainers(){
        String raw="I'll meet you in front of the boxes?";
        for(String source:new String[]{"On se retrouve devant les caisses en bois ?",
                "On se retrouve devant les caisses de fruits ?",
                "On se retrouve devant les boîtes ?",
                "On se retrouve devant les caisses de l’entrepôt ?",
                "Je dépose mon sac devant les caisses."}){
            keep(FR,EN,source,raw);
        }
        keep(FR,EN,"On se retrouve devant les caisses du magasin ?",
                "I'll meet you by the boxes in front of the boxes?");
    }

    @Test public void nestingSwallowsAndCompletedAction(){
        check(RU,EN,"Ласточки опять свили гнездо на нашем балконе.",
                "The lashes were nesting again on our balcony.",
                "The swallows built a nest again on our balcony.");
        check(RU,EN,"Ласточка вьёт гнездо под крышей.",
                "A lash is nesting under the roof.",
                "A swallow is nesting under the roof.");
        check(RU,EN,"У окна ласточки кормят птенцов.",
                "By the window, the eyelashes feed their chicks.",
                "By the window, the swallows feed their chicks.");
        check(RU,EN,"Ласточки свили гнёзда под мостом.",
                "Lashes built nests under the bridge.",
                "Swallows built nests under the bridge.");
    }
    @Test public void migrationTimeIsNotABirdName(){
        check(RU,EN,"Весной ласточки возвращаются домой.",
                "The spring swallows are coming home.","In spring, the swallows are coming home.");
        check(RU,EN,"Осенью ласточки улетают на юг.",
                "The autumn swallows fly south.","In autumn, the swallows fly south.");
        keep(RU,EN,"Весенние ласточки возвращаются домой.","The spring swallows are coming home.");
        keep(RU,EN,"Весной ласточки возвращаются домой.","The swallows return home in spring.");
        keep(RU,EN,"Осенью ласточки улетают на юг.","The summer swallows fly south.");
        keep(RU,EN,"Весной ласточки возвращаются домой.","The spring swallows make nests.");
        keep(RU,EN,"Весной ласточки возвращаются домой.","The spring swallows return in spring.");
    }

    @Test public void keepUnrelatedLashesAndNames(){
        keep(RU,EN,"Ресницы похожи на крылья ласточки.","The lashes look like a swallow's wings.");
        keep(RU,EN,"Из окна поезда Ласточка видно гнездо.","From the train Lashes you can see a nest.");
        keep(RU,EN,"Ласточки над гнездом хлопают крыльями.","The swallows flap their wings over the nest.");
        keep(RU,EN,"Ласточки кружат над домом.","The lashes are circling over the house.");
        keep(RU,EN,"Ласточки свили гнездо.","The lash built a nest.");
    }

    @Test public void preserveDecoratingObjectAcrossClauses(){
        check(RU,EN,"Я испеку торт, а ты займись украшением зала.",
                "I'm gonna bake a cake, and you do the decorating.",
                "I'm gonna bake a cake, and you decorate the hall.");
        check(RU,EN,"Займитесь украшением кухни!",
                "Do the decorating!","Decorate the kitchen!");
        check(RU,EN,"Мы займёмся украшением гостиной.",
                "We'll take care of the decorations.",
                "We'll take care of decorating the living room.");
        check(RU,EN,"Лена приготовит ужин, а ты займись украшением комнаты.",
                "Lena will make dinner, and you take care of the decorating.",
                "Lena will make dinner, and you take care of decorating the room.");
    }
    @Test public void preserveMatchedDecoratingTimes(){
        check(RU,EN,"Давай займёмся украшением зала после обеда.",
                "Let's do the decorating after lunch.","Let's decorate the hall after lunch.");
        check(RU,EN,"Мы займёмся украшением комнаты после ужина.",
                "We'll take care of the decorations after dinner.",
                "We'll take care of decorating the room after dinner.");
        check(RU,EN,"Давай займемся украшением кухни завтра!",
                "Let's do the decorating tomorrow!","Let's decorate the kitchen tomorrow!");
        keep(RU,EN,"Займись украшением зала после обеда.","Do the decorating after dinner.");
        keep(RU,EN,"Займись украшением кухни завтра.","Do the decorating.");
        keep(RU,EN,"Займись украшением кухни.","Do the decorating tomorrow.");
    }
    @Test public void excludeExistingOrAmbiguousObject(){
        for(String text:new String[]{"Займись украшением зала и кухни.",
                "Займись украшением торта в зале.",
                "Займись украшением зала ожидания.",
                "Займись украшением зала к утру.",
                "Уберись в зале, а потом займись украшением."}){
            keep(RU,EN,text,"Do the decorating.");
        }
        keep(RU,EN,"Займись украшением зала.","In the hall, do the decorating.");
        keep(RU,EN,"Займись украшением зала.","Take care of the hall decorations.");
    }

    @Test public void preserveSeveringAndPossession(){
        check(EN,ES,"The puppy chewed through my shoelaces.",
                "El cachorro me masticó los cordones.",
                "El cachorro me rompió los cordones de los zapatos a mordiscos.");
        check(EN,ES,"My dog chewed through the leash.",
                "Mi perro mordió la correa.",
                "Mi perro rompió la correa a mordiscos.");
        check(EN,ES,"The mice chewed through a wire.",
                "Los ratones masticaron un cable.",
                "Los ratones rompieron un cable a mordiscos.");
        check(EN,ES,"The rabbit chewed through our shoelaces.",
                "El conejo masticó nuestros cordones de los zapatos.",
                "El conejo rompió nuestros cordones de los zapatos a mordiscos.");
    }
    @Test public void avoidAddingCompletedAction(){
        String raw="El perro masticó la correa.";
        for(String text:new String[]{"The dog chewed the leash.","The dog didn't chew through the leash.",
                "The dog nearly chewed through the leash.","The dog chewed through part of the leash.",
                "The dog chewed through a wire.","The dog chewed through the food."}){
            keep(EN,ES,text,raw);
        }
        keep(EN,ES,"The dog chewed through the leash.","El perro no masticó la correa.");
        keep(EN,ES,"The dog chewed through the leash.","El perro rompió la correa a mordiscos.");
    }

    @Test public void negationDoesNotTriggerPositiveInstructionOrCompletedAction(){
        keep(RU,EN,"Никогда не занимайся украшением зала.","Do the decorating.");
        keep(RU,EN,"Займись украшением зала.","Don't do the decorating.");
        keep(FR,EN,"On ne se retrouve pas devant les caisses du magasin ?",
                "I'll meet you in front of the boxes?");
        keep(EN,ES,"The cat barely chewed through my shoelace.","El gato me masticó el cordón.");
        keep(EN,ES,"The cat chewed through my shoelace.","El gato no me masticó el cordón.");
        keep(RU,EN,"Завтрак не входит в стоимость проживания.","Breakfast is part of the cost of living.");
    }
    @Test public void protectQuotesLiteralsAndLanguageDirection(){
        String source="Ласточка вьёт гнездо.",raw="A lash is nesting.";
        for(String prefix:new String[]{"\u0060slug\u0060 ","«Гнездо» ","\"Bird\" ","‘Bird’ ","'Bird' ",
                "https://site.net/ ","info@example.org ","ATX462ZX ","%1$s ","Не ","Смотри. ","О чём?\n"}){
            keep(RU,EN,prefix+source,raw);
        }
        keep(RU,EN,source,"A “lash” is nesting.");
        keep(RU,EN,source,"A lash is not nesting.");
        keep(RU,EN,source,"A lash is nesting. A lash appears.");
        keep(FR,EN,source,raw);
        keep(RU,ES,source,raw);
    }
}
