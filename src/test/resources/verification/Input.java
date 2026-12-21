public class Input {
    public static void main(String[] args) throws Exception {
        byte[] input = System.in.readAllBytes();
        if (input.length > 0 && input[0] == 'Z') System.out.print("[Z  ]\n");
    }
}
