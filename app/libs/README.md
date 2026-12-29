# OCR в «Атлас One»

`tesseract4android-4.9.0.aar` — [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android) от Adaptech, обычный вариант для четырёх ABI. [Условия и лицензия Apache 2.0](../src/main/assets/licenses/translate46.txt).

Включён тот же архив, из которого собраны Universal и Full 0.49.1. Используется как локальная зависимость Gradle, поскольку в CI координаты `com.github.adaptech-cz.Tesseract4Android:tesseract4android:4.9.0` не разрешались через JitPack. Проверка из корня проекта выполняется командой `sha256sum -c app/libs/SHA256SUMS.txt`.
