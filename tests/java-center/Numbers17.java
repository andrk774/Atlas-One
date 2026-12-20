public class Numbers17 {
    static double average(long a,long b){return (a+b)/2.0;}
    public static void main(String[] args){
        long first=args.length==0?7:Long.parseLong(args[0]);
        System.out.println("Среднее = "+average(first,10));
    }
}
