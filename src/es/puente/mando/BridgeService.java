package es.puente.mando;

import android.accessibilityservice.AccessibilityService;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;

/** Es un servicio de accesibilidad porque solo así Android deja enviar un dpad. */
public class BridgeService extends AccessibilityService {
    private static final String TAG = "PuenteMando";
    static final String ADDRESS = "E1:E5:00:00:0E:1A";
    private static final String MOTO_APP = "vn.tftlink";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<BluetoothGattDescriptor> pending = new ArrayDeque<>();
    private BluetoothGatt gatt;
    private enum Mode {
        MUSIC("Modo música"), MOTO("Modo moto"), DPAD("Modo DPAD");
        final String label;
        Mode(String label) { this.label = label; }
    }

    private Mode mode = Mode.MUSIC;
    private String lastPlayer;
    private String lastApp;
    private volatile boolean connected;

    private final BroadcastReceiver bluetooth = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            close();
            connect();
        }
    };

    private static UUID uuid(String shortId) {
        return UUID.fromString("0000" + shortId + "-0000-1000-8000-00805f9b34fb");
    }

    @Override protected void onServiceConnected() {
        mode = Mode.valueOf(getSharedPreferences("puente", MODE_PRIVATE).getString("modo", Mode.MUSIC.name()));
        registerReceiver(bluetooth, new IntentFilter("android.bluetooth.adapter.action.STATE_CHANGED"));
        connect();
    }

    @Override public boolean onUnbind(Intent intent) {
        unregisterReceiver(bluetooth);
        close();
        return false;
    }

    /** Al abrir NConnect: modo moto y, si el mando no está conectado, vuelve a buscarlo. */
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        String app = String.valueOf(event.getPackageName());
        // La barra de volumen y las notificaciones no cuentan como cambiar de app.
        if (app.equals("com.android.systemui") || app.equals(lastApp)) return;
        lastApp = app;
        if (!app.equals(MOTO_APP)) return;
        Log.i(TAG, "NConnect abierta, conectado " + connected);
        if (mode != Mode.MOTO) setMode(Mode.MOTO);
        if (!connected) {
            close();
            connect();
        }
    }

    @Override public void onInterrupt() { }

    private void connect() {
        try {
            var adapter = getSystemService(BluetoothManager.class).getAdapter();
            if (adapter == null || !adapter.isEnabled()) return;
            var device = adapter.getRemoteLeDevice(ADDRESS, BluetoothDevice.ADDRESS_TYPE_PUBLIC);
            // autoConnect: Android reconecta solo cuando el mando vuelve a encenderse.
            gatt = device.connectGatt(this, true, callback, BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException e) {
            say("Falta el permiso de Bluetooth: abre Puente Mando");
        }
    }

    private void close() {
        try {
            if (gatt != null) gatt.close();
        } catch (SecurityException e) {
            Log.w(TAG, e);
        }
        gatt = null;
        connected = false;
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            Log.i(TAG, "estado " + state + " status " + status);
            connected = state == BluetoothProfile.STATE_CONNECTED;
            if (connected) g.discoverServices();
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            pending.clear();
            queueNotify(g, "a2a0", "a2a4");
            // No activar a6a4: el mando pasaría a usar ese canal, que omite arriba, abajo y centro.
            next(g);
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            next(g);
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            if (value.length == 0) return;
            Log.i(TAG, "codigo " + Integer.toHexString(value[0] & 0xFF));
            Keys.Button button = Keys.decode(value[0] & 0xFF);
            if (button != null) main.post(() -> press(button));
            Keys.Button released = Keys.decodeRelease(value[0] & 0xFF);
            if (released != null) main.post(() -> release(released));
        }
    };

    private void queueNotify(BluetoothGatt g, String service, String characteristic) {
        BluetoothGattService s = g.getService(uuid(service));
        BluetoothGattCharacteristic c = s == null ? null : s.getCharacteristic(uuid(characteristic));
        if (c == null) return;
        g.setCharacteristicNotification(c, true);
        BluetoothGattDescriptor d = c.getDescriptor(uuid("2902"));
        if (d != null) pending.add(d);
    }

    /** GATT solo admite una escritura a la vez: primero las notificaciones, luego la activación. */
    private void next(BluetoothGatt g) {
        BluetoothGattDescriptor d = pending.poll();
        if (d != null) {
            g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            return;
        }
        BluetoothGattService s = g.getService(uuid("a2a0"));
        BluetoothGattCharacteristic c = s == null ? null : s.getCharacteristic(uuid("a2a3"));
        if (c == null) return;
        g.writeCharacteristic(c, new byte[]{(byte) 0xFF}, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
        Log.i(TAG, "mando activado");
        main.post(() -> say("Mando conectado · " + mode.label));
    }

    private void press(Keys.Button button) {
        Log.i(TAG, "boton " + button + " modo " + mode);
        if (button == Keys.Button.CAMERA) {
            setMode(Mode.values()[(mode.ordinal() + 1) % Mode.values().length]);
        } else if (mode == Mode.MOTO) {
            moto(button, KeyEvent.ACTION_DOWN);
        } else if (mode == Mode.DPAD) {
            performGlobalAction(switch (button) {
                case UP -> GLOBAL_ACTION_DPAD_UP;
                case DOWN -> GLOBAL_ACTION_DPAD_DOWN;
                case LEFT -> GLOBAL_ACTION_DPAD_LEFT;
                case RIGHT -> GLOBAL_ACTION_DPAD_RIGHT;
                case CENTER -> GLOBAL_ACTION_DPAD_CENTER;
                default -> GLOBAL_ACTION_BACK;
            });
        } else {
            switch (button) {
                case UP -> volume(AudioManager.ADJUST_RAISE);
                case DOWN -> volume(AudioManager.ADJUST_LOWER);
                case LEFT -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
                case RIGHT -> media(KeyEvent.KEYCODE_MEDIA_NEXT);
                case CENTER -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                default -> assistant();
            }
        }
    }

    private void setMode(Mode next) {
        mode = next;
        getSharedPreferences("puente", MODE_PRIVATE).edit().putString("modo", mode.name()).apply();
        say(mode.label);
    }

    private void release(Keys.Button button) {
        if (mode == Mode.MOTO && button != Keys.Button.CAMERA) moto(button, KeyEvent.ACTION_UP);
    }

    /**
     * NConnect aprende y ejecuta las teclas que llegan a su sesión multimedia, también en segundo plano.
     * Son teclas que los auriculares no suelen enviar, para que no se confundan con el mando.
     */
    private void moto(Keys.Button button, int action) {
        int key = switch (button) {
            case UP -> KeyEvent.KEYCODE_MEDIA_REWIND;
            case DOWN -> KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
            case LEFT -> KeyEvent.KEYCODE_MEDIA_STOP;
            case RIGHT -> KeyEvent.KEYCODE_MEDIA_RECORD;
            case CENTER -> KeyEvent.KEYCODE_HEADSETHOOK;
            default -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        };
        try {
            for (MediaController c : sessions()) {
                if (!c.getPackageName().equals(MOTO_APP)) continue;
                boolean ok = c.dispatchMediaButtonEvent(new KeyEvent(action, key));
                Log.i(TAG, "NConnect " + button + (action == KeyEvent.ACTION_DOWN ? " baja " : " sube ") + ok);
                return;
            }
            say("NConnect no está escuchando: ábrela");
        } catch (SecurityException e) {
            say("Falta el permiso: abre Puente Mando");
        }
    }

    private List<MediaController> sessions() {
        return getSystemService(MediaSessionManager.class)
                .getActiveSessions(new ComponentName(this, SessionAccess.class));
    }

    private void volume(int direction) {
        getSystemService(AudioManager.class)
                .adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
    }

    private void media(int key) {
        try {
            MediaController player = player();
            if (player == null) {
                say("Abre antes un reproductor de música");
                return;
            }
            player.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            player.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            Log.i(TAG, "orden a " + player.getPackageName());
            return;
        } catch (SecurityException e) {
            Log.w(TAG, "sin acceso a notificaciones: decide Android el reproductor");
        }
        AudioManager audio = getSystemService(AudioManager.class);
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    /** El que suena; si no suena ninguno, el último que sonó. */
    private MediaController player() {
        MediaController fallback = null;
        for (MediaController c : sessions()) {
            PlaybackState state = c.getPlaybackState();
            // La app de la moto finge estar reproduciendo y abre Maps al recibir "play".
            if (state == null || c.getPackageName().equals(MOTO_APP)) continue;
            if (state.getState() == PlaybackState.STATE_PLAYING) {
                lastPlayer = c.getPackageName();
                return c;
            }
            if (fallback == null || c.getPackageName().equals(lastPlayer)) fallback = c;
        }
        return fallback;
    }

    private void assistant() {
        try {
            startActivity(new Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            say("No hay asistente de voz disponible");
        }
    }

    private void say(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
