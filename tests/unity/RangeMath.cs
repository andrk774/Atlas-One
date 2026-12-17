namespace Atlas.Demo {
    public static class RangeMath {
        public static int Offset;
        public static int Shift(int value) { return value + Offset; }
        public static int Clamp(int value, int min, int max) {
            if (value < min) return min;
            if (value > max) return max;
            return value;
        }
        public static int Sum(int n) {
            int total = 0;
            for (int i = 0; i < n; i++) total += Shift(i);
            return total;
        }
        public static bool IsAbove(int value) { return value > 0; }
        public static int Category(int k) {
            switch (k) {
                case 0: return -2;
                case 1: return 8;
                case 2: return 3;
                case 3: return 12;
                default: return 0;
            }
        }
        public static int Positive(int i) { return i < 0 ? 0 : i; }
        public static int Abs(int n) { return System.Math.Abs(n); }
        public static int Tricky(int x) {
            try { return 100/x; } catch (System.DivideByZeroException) { return 0; }
        }
    }
}
