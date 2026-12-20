public class Hello17 {
    public static void main(String[] args) {
        int n = args.length == 0 ? 5 : Integer.parseInt(args[0]);
        int sum = 0;
        for (int i = 1; i <= n; i++) sum += i;
        System.out.println("Сумма = " + sum);
    }
}
