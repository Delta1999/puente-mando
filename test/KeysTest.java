import es.puente.mando.Keys;
import es.puente.mando.Keys.Button;

/** Comprueba el mapa de códigos contra la captura real del mando. */
public class KeysTest {
    public static void main(String[] args) {
        int[] codes = {0x06, 0x05, 0x07, 0x08, 0x09, 0x02, 0x1D};
        for (int i = 0; i < codes.length; i++)
            check(Keys.decode(codes[i]) == Button.values()[i], codes[i]);
        int[] releases = {0x26, 0x25, 0x27, 0x28, 0x29, 0x22, 0x2D};
        for (int i = 0; i < releases.length; i++) {
            check(Keys.decode(releases[i]) == null, releases[i]);
            check(Keys.decodeRelease(releases[i]) == Button.values()[i], releases[i]);
            check(Keys.decodeRelease(codes[i]) == null, codes[i]);
        }
        check(Keys.decode(0xFF) == null && Keys.decodeRelease(0xFF) == null, 0xFF);
        System.out.println("OK");
    }

    private static void check(boolean ok, int code) {
        if (!ok) throw new AssertionError("código " + Integer.toHexString(code));
    }
}
