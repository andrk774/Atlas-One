extern alias original;
extern alias rebuilt;
using System;
class Proof {
    public static void Main() {
        var a = new original::Atlas.Demo.Complex<string>();
        var b = new rebuilt::Atlas.Demo.Complex<string>();
        for(int i=-50;i<=50;i++) {
            int x=i,y=i;
            int[] v={i,5,-2};
            a.Name=b.Name=i.ToString();
            if(a.Name!=b.Name || a.Echo(i)!=b.Echo(i) ||
               a.Total(ref x,v,"abc")!=b.Total(ref y,v,"abc") || x!=y ||
               a.Later(i).GetAwaiter().GetResult()!=b.Later(i).GetAwaiter().GetResult() ||
               a.Guard(i)!=b.Guard(i))throw new Exception("Difference at "+i);
        }
        Console.WriteLine("PASS original and recompiled ILSpy output, 101 inputs (-50..50), Name, Echo, Total(ref), Later, Guard.");
    }
}
