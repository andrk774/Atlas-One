// Runs only with the self-authored ProjectData test fixture.
using System;
using M = AtlasEstimates.Module1;
class VerifyArm {
    static void Main() {
        int[] values = { int.MinValue, int.MinValue + 1, -100003, -10, -1, 0, 1, 2, 42, 12345, int.MaxValue - 1, int.MaxValue };
        foreach (int x in values) foreach (int y in values) foreach (int z in values)
            Console.WriteLine(string.Join(" ", new int[]{x,y,z,M.M2_Add(x,y),M.M3_Seed(),M.M4_Larger(x,y),M.M5_Mixed(x),
                M.M6_Mixed(x,y),M.M7_Affine(x,y,z),M.M8_Limit(x,y,z),M.M9_Pick(x,y),M.M10_Repeat(x%17,y),M.M11_Offset(x),M.M12_Shift(x)}));
    }
}
