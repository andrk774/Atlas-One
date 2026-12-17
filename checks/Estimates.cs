// Atlas One. Approximate expressions from named ARM64 methods.
namespace AtlasEstimates { public static class Module1 {
    public static int M2_Add(int @x, int @y) { return unchecked(@y + @x); }
    public static int M3_Seed() { return unchecked(42); }
    public static int M4_Larger(int @a, int @b) { return unchecked((@a > @b) ? @a : @b); }
    public static int M5_Mixed(int @x) { return unchecked(@x + 10); }
    public static int M6_Mixed(int @x, int @y) { return unchecked(@x - @y); }
    public static int M7_Affine(int @x, int @y, int @z) { return unchecked((@y * @x) + @z); }
    public static int M8_Limit(int @x, int @low, int @high) { return unchecked((((@x > @low) ? @x : @low) < @high) ? ((@x > @low) ? @x : @low) : @high); }
    public static int M9_Pick(int @x, int @y) { return unchecked((@x == 0) ? @y : (@y + 1)); }
    public static int M10_Repeat(int @count, int @factor) { unchecked {
        int accumulator = 1;
        for (int remaining = @count; remaining > 0; --remaining) {
            accumulator = accumulator * @factor + 1;
        }
        return accumulator;
    } }
    public static int M11_Offset(int @x) { return unchecked(@x + 5); }
    public static int M12_Shift(int @x) { return unchecked(@M11_Offset(@x) + 7); }
} }
