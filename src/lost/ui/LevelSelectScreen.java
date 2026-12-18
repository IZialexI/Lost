package lost.ui;

import java.awt.Font;
import java.awt.Graphics2D;
import java.util.List;

import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Selector de pantallas de Historia: una opción por pantalla y «Volver» al
 * final. En esta demo todas están abiertas desde el principio.
 * <p>
 * {@link #update} no devuelve un enum sino un índice, porque las opciones
 * llegan construidas desde fuera: el índice es la pantalla elegida.
 */
public final class LevelSelectScreen {

    /** «Volver» (también con ESC o START): de vuelta al menú de historia. */
    public static final int BACK = -2;
    /** Nada confirmado en este paso. */
    private static final int NONE = -1;

    private final int width;
    private final int height;
    /** «Volver» es la última opción: confirmar esa cuenta como volver. */
    private final int options;
    private final MenuList list;

    public LevelSelectScreen(int width, int height, SoundPlayer sounds, List<String> names) {
        this.width = width;
        this.height = height;
        String[] labels = new String[names.size() + 1];
        names.toArray(labels);
        labels[labels.length - 1] = "Volver";
        this.options = labels.length;
        this.list = new MenuList(sounds, labels); // Todas habilitadas: es una demo.
    }

    /**
     * Avanza la navegación un paso y dice qué eligió el jugador.
     *
     * @return el índice de la pantalla elegida, {@link #BACK} si se vuelve,
     *         o -1 si no se confirmó ninguna.
     */
    public int update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return BACK; // ESC o START vuelven al menú de historia.
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? NONE : chosen == options - 1 ? BACK : chosen;
    }

    /** Dibuja el selector: título y las pantallas centradas. */
    public void render(Graphics2D g, DeviceType device) {
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            MenuPainter.centered(copy, width, "Selector de niveles", 180);
            list.render(copy, width, 300);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Volver");
    }
}