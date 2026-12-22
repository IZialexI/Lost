package lost.ui;

import java.awt.event.KeyEvent;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.Button;
import lost.input.Input;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Navegación común de los menús: la selección se mueve con W/S, las
 * flechas, la cruceta o el stick (al mantener la dirección se repite), y
 * se confirma con A/X o Espacio (teclado: Espacio o Intro).
 * <p>
 * La entrada llega como {@link PlayerInput} para que funcione igual con
 * teclado, con el mando del jugador 1 o con cualquier otro conectado.
 * <p>
 * También pone el sonido: cambiar de opción suena a dash y confirmar, a parry.
 */
final class MenuNav {

    /** Al mantener la dirección, la opción se repite cada este tiempo. */
    private static final double REPEAT_INTERVAL = 0.3;
    /** Un stick más allá de esto cuenta como dirección marcada. */
    private static final double STICK_THRESHOLD = 0.4;

    private final int optionCount;
    private final SoundPlayer sounds;
    private int selected;
    /** Cuenta atrás para la repetición; 0 significa «la siguiente cuenta ya». */
    private double repeatTimer;

    MenuNav(int optionCount, SoundPlayer sounds) {
        this.optionCount = optionCount;
        this.sounds = sounds;
    }

    /** Opción marcada en este paso. */
    int selected() {
        return selected;
    }

    /**
     * Marca esa opción sin sonido, para fijar la selección inicial de un menú
     * (cambiar de opción suena; decidir dónde empezar, no). Se limita al
     * rango de la lista.
     */
    void select(int index) {
        selected = Math.clamp(index, 0, optionCount - 1);
    }

    /**
     * Avanza la navegación un paso.
     *
     * @return si se ha pulsado confirmar en este paso.
     */
    boolean update(PlayerInput input, Keyboard keyboard, double dt) {
        // Las flechas no están mapeadas como acción de juego (W/S sí), así
        // que se leen directas del teclado.
        if (keyboard.wasPressed(KeyEvent.VK_DOWN)) {
            move(1);
        }
        if (keyboard.wasPressed(KeyEvent.VK_UP)) {
            move(-1);
        }

        // W/S, cruceta y stick llegan como moveY: al moverse se avanza en el
        // momento y, mientras se mantenga, cada REPEAT_INTERVAL.
        double vertical = input.moveY();
        if (Math.abs(vertical) > STICK_THRESHOLD) {
            repeatTimer -= dt;
            if (repeatTimer <= 0) {
                move(vertical > 0 ? 1 : -1);
                repeatTimer = REPEAT_INTERVAL;
            }
        } else {
            repeatTimer = 0;
        }

        // El clic izquierdo (atacar) no confirma: aquí no se apunta con el ratón y
        // elegiría la opción marcada aunque se pinchase en otra.
        boolean attack = input.wasPressed(Action.ATTACK) && !keyboard.wasPressed(Action.ATTACK.getKey());
        boolean confirmed = input.wasPressed(Action.JUMP) || attack || keyboard.wasPressed(KeyEvent.VK_ENTER);
        if (confirmed) {
            sounds.play(Sound.PARRY);
        }
        return confirmed;
    }

    private void move(int delta) {
        selected = Math.floorMod(selected + delta, optionCount);
        sounds.play(Sound.DASH);
    }

    /**
     * Atrás en los menús: Esc / Start ({@link Action#EXIT}) o botón B / Círculo
     * ({@link Button#EAST}) en el mando, sin disparar con Ctrl en el teclado.
     * Si se vuelve con B / Círculo, suena como confirmar (con {@code EXIT} ya
     * lo reproduce {@code Game}).
     */
    static boolean isBack(PlayerInput input, Keyboard keyboard, SoundPlayer sounds) {
        if (input.wasPressed(Action.EXIT)) {
            return true;
        }
        if (isGamepadBack(input, keyboard)) {
            if (sounds != null) {
                sounds.play(Sound.PARRY);
            }
            return true;
        }
        return false;
    }

    /** Si se ha pulsado B (Xbox) o Círculo (PlayStation) en el mando en este paso. */
    static boolean isGamepadBack(PlayerInput input, Keyboard keyboard) {
        if (input instanceof Input in && in.justPressedButton() == Button.EAST) {
            return true;
        }
        return input.wasPressed(Action.CROUCH) && !keyboard.wasPressed(Action.CROUCH.getKey());
    }
}