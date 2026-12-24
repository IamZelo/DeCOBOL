import org.decobol.runtime.CobolDisplayRuntime;
import org.decobol.runtime.CobolStorageRuntime;

public final class AlphaMove {
    public static void main(String[] args) throws Exception {
        var sourceFive = new CobolStorageRuntime.AlphanumericType(5);
        var sourceThree = new CobolStorageRuntime.AlphanumericType(3);
        String equalSource = CobolStorageRuntime.initializeAlphanumeric("ABCDE", sourceFive);
        String shortSource = CobolStorageRuntime.initializeAlphanumeric(" A ", sourceThree);
        String equal = CobolStorageRuntime.assignAlphanumeric(equalSource, new CobolStorageRuntime.AlphanumericType(5));
        String wider = CobolStorageRuntime.assignAlphanumeric(shortSource, new CobolStorageRuntime.AlphanumericType(6));
        String narrower = CobolStorageRuntime.assignAlphanumeric(equalSource, new CobolStorageRuntime.AlphanumericType(3));
        CobolDisplayRuntime.display(System.out, "[", equal, "][", wider, "][", narrower, "]");
    }
}
