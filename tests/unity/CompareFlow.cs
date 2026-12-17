// Only for the self-authored, fixed test fixtures in this directory.
using System;
class CompareFlow {
    static void Check(bool ok) { if (!ok) throw new Exception("Mismatch"); }
    static void Main() {
        for(int i=-50; i<=50; i++){
            Atlas.Demo.RangeMath.Offset = RangeMath.Offset = i%7;
            Check(Beacon.Level(i, 3)==Atlas.Demo.Beacon.Level(i, 3));
            Check(Beacon.Title()==Atlas.Demo.Beacon.Title());
            Check(Beacon.Sign(i)==Atlas.Demo.Beacon.Sign(i));
            Check(RangeMath.Shift(i)==Atlas.Demo.RangeMath.Shift(i));
            Check(RangeMath.Clamp(i,-8,12)==Atlas.Demo.RangeMath.Clamp(i,-8,12));
            Check(RangeMath.Sum(i)==Atlas.Demo.RangeMath.Sum(i));
            Check(RangeMath.IsAbove(i)==Atlas.Demo.RangeMath.IsAbove(i));
            Check(RangeMath.Category(i)==Atlas.Demo.RangeMath.Category(i));
            Check(RangeMath.Positive(i)==Atlas.Demo.RangeMath.Positive(i));
            Check(RangeMath.Tricky(i)==Atlas.Demo.RangeMath.Tricky(i));
            Check(RangeMath.Abs(i)==Atlas.Demo.RangeMath.Abs(i));
        }
        Console.WriteLine("PASS 101 inputs x 11 method comparisons");
    }
}
