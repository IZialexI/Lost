package juego.input;

import java.util.EnumMap;
import java.util.Map;

/**
 * La tecla y el botón actuales de cada acción: lo que todo el juego lee
 * (a través de {@link Action#getKey()} y {@link Action#getButton()}) y lo que
 * la pantalla de controles puede cambiar.
 * <p>
 * Empieza con los valores por defecto declarados en {@link Action} y aquí
 * nunca se toca el disco: quien guarda y carga (core/BindingsStore) aplica
 * sus valores desde fuera. Así crear el juego sin fichero alguno funciona con
 * los controles de siempre.
 * <p>
 * Las teclas (incluidos los botones del ratón) y los botones del mando son
 * dominios separados, pero dentro de cada uno no pueden coincidir dos
 * acciones: asignar una en uso las <b>intercambia</b>, así cada acción se
 * queda siempre con algo propio.
 */
public final class Bindings {

    private static final Map<Action, Integer> keys = new EnumMap<>(Action.class);
    private static final Map<Action, Button> buttons = new EnumMap<>(Action.class);

    static {
        resetDefaults();
    }

    private Bindings() {
        // Solo métodos estáticos: no se instancia.
    }

    /** La tecla (o botón del ratón) actual de la acción. */
    public static int keyOf(Action action) {
        return keys.get(action);
    }

    /** El botón del mando actual de la acción. */
    public static Button buttonOf(Action action) {
        return buttons.get(action);
    }

    /**
     * Reasigna la tecla de la acción. Si otra la usaba ya, pasa a tener la
     * tecla que quedó libre: nunca quedan dos acciones con la misma.
     */
    public static void setKey(Action action, int keyCode) {
        Integer previous = keys.get(action);
        for (Action other : Action.values()) {
            if (other != action && keyCode == keys.get(other)) {
                keys.put(other, previous);
                break;
            }
        }
        keys.put(action, keyCode);
    }

    /** Reasigna el botón del mando, con el mismo intercambio que la tecla. */
    public static void setButton(Action action, Button button) {
        Button previous = buttons.get(action);
        for (Action other : Action.values()) {
            if (other != action && button == buttons.get(other)) {
                buttons.put(other, previous);
                break;
            }
        }
        buttons.put(action, button);
    }

    /** Vuelve a la asignación declarada en {@link Action}. */
    public static void resetDefaults() {
        keys.clear();
        buttons.clear();
        for (Action action : Action.values()) {
            keys.put(action, action.getDefaultKey());
            buttons.put(action, action.getDefaultButton());
        }
    }
}