package ru.atlas.one;

enum QuickAction {
    MAP("Открыть карту MBTiles","карта маршрут офлайн osm openstreetmap"),
    HOME("Умный дом","управление светом home assistant mqtt matter aqara thread"),
    WIFI("Сведения о Wi-Fi и DNS","wifi частный днс сеть интернет"),
    TRAFFIC("Расход трафика","интернет статистика приложений"),
    CAMERA("Распознать объекты на фото","камера распознавание локальный ии"),
    USB("Bluetooth и USB","подключения оборудование блютуз"),
    RIGHTS("Разрешения приложений","безопасность доступ"),
    PEER("Показать экран без ПК","телефон трансляция управление qr"),
    LIMITS("Настроить лимиты","ограничения размеры лимит");
    final String title, index;
    QuickAction(String title,String keywords){this.title=title;index=Section.normalize(title+" "+keywords);}
    boolean matches(String q){
        for(String part:Section.normalize(q).split("\\s+"))if(!index.contains(part))return false;
        return true;
    }
}
