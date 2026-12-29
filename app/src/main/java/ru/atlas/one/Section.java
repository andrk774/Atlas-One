package ru.atlas.one;

import android.app.Activity;
import java.util.Locale;

enum Section {
    FILES("Атлас", ru.atlas.FilesActivity.class, R.drawable.atlas_files, 0x80EACC, "файлы папки очистка редактор архивы zip rar sqlite ssh root sftp git termux код flipper tor текстуры юнити unity unitycache texture2d png bundle"),
    MEDIA("Волна", ru.volna.Home.class, R.drawable.atlas_play, 0x83C4FF, "радио музыка фильмы аудио видео плеер плейлисты iptv эпг epg поток wled тв аудиоцентр эквалайзер наушники баланс гарнитура chromecast"),
    PACKAGE("Пакет", ru.paket.Main.class, R.drawable.atlas_box, 0xC5ABFF, "установка приложений apk apks xapk подпись jadx java dex smali мастерская apktool сравнение сертификаты ресурсы манифест сборка"),
    CAPTURE("Кадр", ru.kadr.Main.class, R.drawable.atlas_record, 0xFFA49C, "запись экрана скриншоты монтаж видео микрофон качество проба fps творческая студия фоторедактор видеоредактор художник рисование слои дизайнер анимация gif коллаж ии runway проекты"),
    BRIDGE("Мост", ru.most.Main.class, R.drawable.atlas_transfer, 0x7BDCFF, "обмен передача файлов устройства"),
    PHRASE("Фраза", ru.fraza.Main.class, R.drawable.atlas_phrase, 0xF4ABDF, "словари слова карточки перевод переводчик языки переводчик фото речь офлайн OCR PDF SRT уроки ии локальный поиск"),
    RELEASES("Релизы", ru.reliz.Main.class, R.drawable.atlas_releases, 0xA2DF9A, "обновления github gitlab версии"),
    READER("Читатель", ru.reader.Main.class, R.drawable.atlas_book, 0xFFD089, "книги текст чтение озвучивание epub заметки закладки"),
    DISK("Носитель", ru.nositel.Main.class, R.drawable.atlas_disk, 0x9DBBFF, "диск память хранение размер файлы хеш sha256 sha-256"),
    ROUTE("Маршрут", ru.marshrut.Main.class, R.drawable.atlas_map, 0x6BE0D9, "карта точки остановки автомобиль android auto"),
    ROAD("В дороге", ru.drive.DriveActivity.class, R.drawable.atlas_car, 0xBDB1FF, "автомобиль музыка подкасты радио аудиокниги android auto"),
    LUMEN("Lumen", ru.lumen.Main.class, R.drawable.atlas_scan, 0xFBAC82, "сканер анимация шутка люмен скелет"),
    LAB("Лаборатория",ru.lab.LabActivity.class,R.drawable.atlas_lab,0x85E9D0,"3d ресурсы unity модели текстуры анимация unitypy python py редактор граф схемы csproj pubxml native aot диагностика cuda gpu pytorch llama.cpp .net sha-256 сравнение"),
    TORRENT("Торренты", ru.torrent.Torrents.class, R.drawable.atlas_torrent, 0x80EACC, "торрент загрузки скачать magnet bittorrent torrent p2p раздачи автоматизация лимиты расписание серверы удалённое управление удаленный qBittorrent Transmission RSS NAS"),
    WIFI("Wi-Fi и сети", WifiActivity.class, R.drawable.atlas_wifi, 0x80EACC,
        "wifi wi fi вайфай вай фай сеть сети интернет подключение пароль qr код сканер сигнал частота шлюз ip dns скорость диагностика маршрутизатор роутер история"),
    LIGHT("Свет",ru.volna.LightActivity.class,R.drawable.atlas_light,0xffFFCA78,"освещение лампы лента светомузыка светодиоды led lights wled bluetooth rgb ик пульт комнаты сцены таймер"),
    DEVICES("Центр устройств",DeviceCenter.class,R.drawable.atlas_devices,0x8bc4ff,"устройства телефоны usb wi-fi wifi adb сетка тестирование тесты удаленное управление экраны скриншоты компьютер установка apk сценарии автоматизация журнал"),
    AI("Атлас AI",ru.tools.AiHome.class,R.drawable.atlas_ai,0xAE9AFF,"ии ассистент чат память исследователь интернет github reddit youtube документация rss seo geo сайт аудит разработчик код проект модели навыки mcp история приватность студия кода antigravity агенты сборка тесты github actions"),
    KNOWLEDGE("Атлас Знания",ru.tools.Knowledge.class,R.drawable.atlas_book,0x65d4ba,
        "nomad kiwix zim википедия энциклопедии без интернета книги pdf epub kolibri курсы обучение справочник медицина помощь локальный ии llama rag pmtiles карты синхронизация");

    final String label, index;
    final Class<? extends Activity> screen;
    final int icon, tint;
    Section(String label, Class<? extends Activity> screen, int icon, int color, String keywords) {
        this.label = label;
        this.screen = screen;
        this.icon = icon;
        this.tint = 0xff000000 | color;
        index = normalize(label+" "+keywords);
    }
    private static final class SearchPattern {
        static final java.util.regex.Pattern SEPARATORS=java.util.regex.Pattern.compile("[\\p{Pd}\\p{Z}\\s\\u2212]+");
    }
    static String normalize(String text) {
        // Pasted labels often contain a non-breaking hyphen or a narrow space.
        return SearchPattern.SEPARATORS.matcher(text.toLowerCase(Locale.ROOT).replace('ё','е')).replaceAll(" ").trim();
    }
    boolean matches(String query) {
        for (String word : normalize(query).split("\\s+")) if (!index.contains(word)) return false;
        return true;
    }
}
