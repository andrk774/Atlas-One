package ru.atlas.one;

enum QuickAction {
    PAIR("Сравнить два APK","два апк разрешения сертификаты"),
    RECORD("Записать экран","запись экрана кадр"),
    ROOMS("Свет комнаты","свет комнаты управление лентами"),
    MATH("Математика","математика калькулятор уравнение задача график формула сканер по фото photomath алгебра геометрия производная интеграл"),
    JAVA("Java-центр","jar jad class swing j2me midlet эмулятор игры ява java редактор консоль"),
    VERSIONS("Версии файлов","восстановить копия история снимок"),
    HASH("Проверить несколько файлов","пакетная массовая проверка целостность sha256 sha-256 хеш"),
    SYNC("Сверить папки","двусторонняя синхронизация мост"),
    RULES("Конструктор сценариев","если тогда автоматизация правила"),
    NAV("Навигация по точкам","маршрут gps офлайн"),
    MAP("Открыть карту MBTiles","карта маршрут офлайн osm openstreetmap"),
    HOME("Умный дом","управление светом home assistant mqtt matter aqara thread"),
    WIFI("Сведения о Wi-Fi и DNS","wifi вайфай вай фай частный днс сеть интернет"),
    TRAFFIC("Расход трафика","интернет статистика приложений"),
    CAMERA("Распознать объекты на фото","камера распознавание локальный ии"),
    USB("Bluetooth и USB","подключения оборудование блютуз"),
    RIGHTS("Разрешения приложений","безопасность доступ"),
    PEER("Показать экран без ПК","телефон трансляция управление qr"),
    LIMITS("Настроить лимиты","ограничения размеры лимит");
    final String title, index;
    QuickAction(String title,String keywords){this.title=title;index=Section.normalize(title+" "+keywords);}
    Section owner(){
        switch(this){
            case PAIR:return Section.PACKAGE;case RECORD:return Section.CAPTURE;case ROOMS:return Section.LIGHT;
            case VERSIONS:return Section.FILES;
            case HASH:return Section.DISK;
            case SYNC:return Section.BRIDGE;
            case RULES:case PEER:return Section.DEVICES;
            case MAP:case NAV:return Section.ROUTE;
            case WIFI:return Section.WIFI;
            case HOME:return Section.LIGHT;
            default:return null;
        }
    }
    boolean matches(String q){
        for(String part:Section.normalize(q).split("\\s+"))if(!index.contains(part))return false;
        return true;
    }
}
