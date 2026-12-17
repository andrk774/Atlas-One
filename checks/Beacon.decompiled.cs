// Восстановлено методов: 3. Пропущено: 0.
// Atlas One · частичная декомпиляция Mono. Исходный текст и комментарии утрачены.

// Atlas.Demo.Beacon
class Beacon {
    public static int Level(int x, int y) {
        return ((x + 2) * y);
    }
    public static string Title() {
        return "Атлас";
    }
    public static int Sign(int value) {
        if (!(value >= 0)) return -1;
        return 1;
    }
}
