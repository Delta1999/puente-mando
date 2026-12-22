package es.puente.mando;

/** Códigos del LIVALL BR80V3. Al soltar manda otro código (0x2x) que aquí se ignora. */
public final class Keys {
    public enum Button { UP, DOWN, LEFT, RIGHT, CENTER, CAMERA, VOICE }

    public static Button decode(int code) {
        switch (code) {
            case 0x05: return Button.UP;
            case 0x06: return Button.DOWN;
            case 0x08: return Button.LEFT;
            case 0x07: return Button.RIGHT;
            case 0x09: return Button.CENTER;
            case 0x1D: return Button.CAMERA;
            case 0x02: return Button.VOICE;
            default: return null;
        }
    }
}
