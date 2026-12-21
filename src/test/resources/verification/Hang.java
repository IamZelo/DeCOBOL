public class Hang {
    public static void main(String[] args) {
        while (true) Thread.onSpinWait();
    }
}
