public class Variant {
    public static void main(String[] args) throws Exception {
        String expected = "[ABC  ][ X Y ][   ][LON]\n+012.30|-012.30|012.30|000.00\n0012.30\n";
        String output = switch (args[0]) {
            case "padding" -> expected.replace("ABC  ", "ABC");
            case "zero" -> expected.replace("012.30|", "12.30|");
            case "decimal" -> expected.replace("000.00", "000.0");
            case "sign" -> expected.replace("+012.30", "012.30");
            case "newline" -> expected.substring(0, expected.length() - 1);
            case "prefix" -> expected.substring(0, 3);
            case "empty" -> "";
            default -> expected;
        };
        if (args[0].equals("binary")) { System.out.write(new byte[]{(byte) 0xff, 0}); return; }
        System.out.print(output);
        if (args[0].equals("stderr")) System.err.print("extra");
        if (args[0].equals("exit")) System.exit(7);
    }
}
