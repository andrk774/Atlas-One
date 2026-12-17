// Восстановлено методов: 8. Пропущено: 0.
// Atlas One · частичная декомпиляция Mono. Исходный текст и комментарии утрачены.

// Atlas.Demo.RangeMath
class RangeMath {
    public static int Offset;
    public static int Shift(int value) {
        return (value + Offset);
    }
    public static int Clamp(int value, int min, int max) {
        if (!(value >= min)) return min;
        if (!(value <= max)) return max;
        return value;
    }
    public static int Sum(int n) {
        int v0 = default(int);
        int v1 = default(int);
        v0 = 0;
        v1 = 0;
        goto L19;
    L6:
        v0 = (v0 + Shift(v1));
        v1 = (v1 + 1);
    L19:
        if (v1 < n) goto L6;
        return v0;
    }
    public static bool IsAbove(int value) {
        return (value > 0);
    }
    public static int Category(int k) {
        switch (k) {
            case 0: goto L24;
            case 1: goto L27;
            case 2: goto L29;
            case 3: goto L31;
        }
        goto L34;
    L24:
        return -2;
    L27:
        return 8;
    L29:
        return 3;
    L31:
        return 12;
    L34:
        return 0;
    }
    public static int Positive(int i) {
        if (!(i < 0)) return i;
        return 0;
    }
    public static int Abs(int n) {
        return System.Math.Abs(n);
    }
    public static int Tricky(int x) {
        int v0 = default(int);
        try {
            v0 = (100 / x);
        } catch (System.DivideByZeroException) {
            v0 = 0;
        }
        return v0;
    }
}
