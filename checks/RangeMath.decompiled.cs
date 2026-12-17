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
        goto L22;
    L9:
        v0 = (v0 + Shift(v1));
        v1 = (v1 + 1);
    L22:
        if (v1 < n) goto L9;
        return v0;
    }
    public static bool IsAbove(int value) {
        return (value > 0);
    }
    public static int Category(int k) {
        switch (k) {
            case 0: goto L27;
            case 1: goto L30;
            case 2: goto L32;
            case 3: goto L34;
        }
        goto L37;
    L27:
        return -2;
    L30:
        return 8;
    L32:
        return 3;
    L34:
        return 12;
    L37:
        return 0;
    }
    public static int Positive(int i) {
        if (!(i >= 0)) return 0;
        return i;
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
