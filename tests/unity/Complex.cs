using System;
using System.Collections.Generic;
using System.Threading.Tasks;
namespace Atlas.Demo {
    public sealed class Complex<T> {
        public int[,] Grid;
        public Dictionary<string, List<T[]>> Groups;
        public string Name {get; set;}
        public int Total(ref int value, int[] points, T item) {
            foreach (var p in points) value += p;
            return value;
        }
        public U Echo<U>(U item) => item;
        public async Task<int> Later(int input) { await Task.Yield(); return input + 1; }
        public int Guard(int x) {
            try { if(x < 0)throw new ArgumentException();return 250/x; }
            catch(DivideByZeroException){return 0;}
            catch(ArgumentException){return -1;}
        }
    }
}
