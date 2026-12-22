package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.event.KeyEvent;
import java.awt.geom.RoundRectangle2D;

import lost.input.Action;
import lost.input.Button;
import lost.input.DeviceType;
import lost.input.Keyboard;

/**
 * Dibuja el glifo de una acción según el dispositivo activo: la tecla o el
 * botón del ratón, o el botón con el aspecto de cada mando (A verde en Xbox, cruz
 * azul en PlayStation...).
 * <p>
 * Se dibujan con formas de Java2D en lugar de imágenes: se ven nítidos a
 * cualquier tamaño y no dependen de ficheros externos.
 */
public final class Glyphs {

    private static final Color BUTTON_FILL = new Color(34, 38, 52);
    private static final Color BUTTON_BORDER = new Color(110, 125, 160, 145);
    private static final Color BUTTON_TEXT = new Color(238, 240, 248);
    private static final Color KEY_FILL = new Color(224, 228, 238);
    private static final Color KEY_BORDER = new Color(140, 150, 175);
    private static final Color KEY_TEXT = new Color(20, 24, 34);
    /** El botón del ratón que hay que pulsar, sobre el cuerpo claro. */
    private static final Color MOUSE_PRESSED = new Color(220, 60, 70);
    private static final Color PROMPT_TEXT = new Color(235, 235, 235);

    // Colores de los botones principales en cada marca.
    private static final Color XBOX_A = new Color(96, 176, 64);
    private static final Color XBOX_B = new Color(220, 50, 50);
    private static final Color XBOX_X = new Color(40, 120, 215);
    private static final Color XBOX_Y = new Color(240, 185, 0);
    private static final Color PS_CROSS = new Color(125, 175, 230);
    private static final Color PS_CIRCLE = new Color(240, 90, 90);
    private static final Color PS_SQUARE = new Color(230, 140, 210);
    private static final Color PS_TRIANGLE = new Color(60, 210, 180);

    private Glyphs() {
        // Solo métodos estáticos: no se crean objetos de esta clase.
    }

    /**
     * Dibuja el glifo de {@code action} con su esquina superior izquierda en
     * ({@code x}, {@code y}).
     *
     * @param size alto del glifo en píxeles.
     * @return el ancho dibujado, para poder colocar lo siguiente a su derecha.
     */
    public static int draw(Graphics2D g, Action action, DeviceType device, int x, int y, int size) {
        return draw(g, action, device, x, y, size, 0);
    }

    /**
     * Igual que {@link #draw}, pero con un tamaño mínimo de texto para las
     * teclas y botones con nombre («ESCAPE», «Options»…): en glifos
     * pequeños el 55 % del tamaño sale ilegible, y la tecla se ensancha
     * lo necesario para que quepa.
     */
    public static int draw(Graphics2D g, Action action, DeviceType device, int x, int y, int size, float minTextSize) {
        // Se trabaja sobre una copia del contexto gráfico: así los cambios de
        // color, fuente o grosor de línea no afectan a quien nos llama.
        Graphics2D copy = (Graphics2D) g.create();
        try {
            if (device == DeviceType.KEYBOARD) {
                return switch (action.getKey()) {
                    case Keyboard.MOUSE_LEFT, Keyboard.MOUSE_MIDDLE, Keyboard.MOUSE_RIGHT ->
                        drawMouse(copy, action.getKey(), x, y, size);
                    default -> drawLabel(copy, KeyEvent.getKeyText(action.getKey()), KEY_FILL, KEY_TEXT, x, y, size, minTextSize);
                };
            }
            Button button = action.getButton();
            return switch (button) {
                case SOUTH, EAST, WEST, NORTH -> drawFaceButton(copy, button, device, x, y, size);
                case DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT -> drawDpad(copy, button, x, y, size);
                default -> drawLabel(copy, label(button, device), BUTTON_FILL, BUTTON_TEXT, x, y, size, minTextSize);
            };
        } finally {
            copy.dispose();
        }
    }

    /**
     * Dibuja un botón concreto del mando (o la tecla de {@code Action.EXIT} si
     * el dispositivo es teclado) sin pasar por {@link Action}: sirve para
     * indicar «Atrás» con B / Círculo en los menús.
     */
    public static int drawButton(Graphics2D g, Button button, DeviceType device, int x, int y, int size) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            if (device == DeviceType.KEYBOARD) {
                return drawLabel(copy, KeyEvent.getKeyText(Action.EXIT.getKey()), KEY_FILL, KEY_TEXT, x, y, size, 0);
            }
            return switch (button) {
                case SOUTH, EAST, WEST, NORTH -> drawFaceButton(copy, button, device, x, y, size);
                case DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT -> drawDpad(copy, button, x, y, size);
                default -> drawLabel(copy, label(button, device), BUTTON_FILL, BUTTON_TEXT, x, y, size, 0);
            };
        } finally {
            copy.dispose();
        }
    }

    /**
     * Aviso de «Volver» / «Atrás» adaptado al dispositivo: tecla Esc en teclado,
     * botón B en Xbox y Círculo en PlayStation.
     */
    public static int drawBackPrompt(Graphics2D g, String label, DeviceType device, int x, int y, int size) {
        int glyphWidth = drawButton(g, Button.EAST, device, x, y, size);
        int gap = size / 4;
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setFont(Fonts.text(size * 0.72f));
            int textWidth = copy.getFontMetrics().stringWidth(label);
            drawCenteredText(copy, label, PROMPT_TEXT, x + glyphWidth + gap, y, textWidth, size);
            return glyphWidth + gap + textWidth;
        } finally {
            copy.dispose();
        }
    }

    /**
     * Dibuja un aviso completo, glifo y texto: "[A] Saltar".
     *
     * @param label texto junto al glifo. Suele ser {@link Action#getLabel()},
     *              pero la misma acción puede significar otra cosa según el
     *              momento (tras una esquiva perfecta, atacar es "Golpear").
     * @return el ancho total dibujado.
     */
    public static int drawPrompt(Graphics2D g, Action action, String label, DeviceType device, int x, int y, int size) {
        int glyphWidth = draw(g, action, device, x, y, size);
        int gap = size / 4;

        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setFont(Fonts.text(size * 0.72f));
            int textWidth = copy.getFontMetrics().stringWidth(label);
            drawCenteredText(copy, label, PROMPT_TEXT, x + glyphWidth + gap, y, textWidth, size);
            return glyphWidth + gap + textWidth;
        } finally {
            copy.dispose();
        }
    }

    /** Botones principales: círculo con la letra (Xbox) o el símbolo (PlayStation). */
    private static int drawFaceButton(Graphics2D g, Button button, DeviceType device, int x, int y, int size) {
        g.setColor(BUTTON_FILL);
        g.fillOval(x, y, size, size);
        g.setColor(BUTTON_BORDER);
        g.setStroke(new BasicStroke(1.3f));
        g.drawOval(x, y, size, size);
        g.setStroke(new BasicStroke());

        if (device == DeviceType.PLAYSTATION) {
            drawPlayStationSymbol(g, button, x, y, size);
        } else {
            g.setFont(Fonts.text(size * 0.7f));
            drawCenteredText(g, xboxLetter(button), xboxColor(button), x, y, size, size);
        }
        return size;
    }

    private static void drawPlayStationSymbol(Graphics2D g, Button button, int x, int y, int size) {
        // El símbolo ocupa la mitad central del círculo.
        int margin = size / 4;
        int left = x + margin;
        int top = y + margin;
        int inner = size - 2 * margin;

        g.setStroke(new BasicStroke(size / 12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (button) {
            case SOUTH -> {
                g.setColor(PS_CROSS);
                g.drawLine(left, top, left + inner, top + inner);
                g.drawLine(left, top + inner, left + inner, top);
            }
            case EAST -> {
                g.setColor(PS_CIRCLE);
                g.drawOval(left, top, inner, inner);
            }
            case WEST -> {
                g.setColor(PS_SQUARE);
                g.drawRect(left, top, inner, inner);
            }
            case NORTH -> {
                g.setColor(PS_TRIANGLE);
                int[] xs = { x + size / 2, left, left + inner };
                int[] ys = { top, top + inner, top + inner };
                g.drawPolygon(xs, ys, 3);
            }
            default -> throw new IllegalArgumentException("No es un botón principal: " + button);
        }
    }

    private static String xboxLetter(Button button) {
        return switch (button) {
            case SOUTH -> "A";
            case EAST -> "B";
            case WEST -> "X";
            case NORTH -> "Y";
            default -> throw new IllegalArgumentException("No es un botón principal: " + button);
        };
    }

    private static Color xboxColor(Button button) {
        return switch (button) {
            case SOUTH -> XBOX_A;
            case EAST -> XBOX_B;
            case WEST -> XBOX_X;
            case NORTH -> XBOX_Y;
            default -> throw new IllegalArgumentException("No es un botón principal: " + button);
        };
    }

    /** Ratón visto desde arriba, con el botón que toca coloreado. */
    private static int drawMouse(Graphics2D g, int button, int x, int y, int size) {
        int width = size * 3 / 4;
        int half = width / 2;
        int buttonHeight = size * 2 / 5;
        RoundRectangle2D body = new RoundRectangle2D.Double(x, y, width, size, width, width);
        g.setColor(KEY_FILL);
        g.fill(body);

        Shape fullClip = g.getClip();
        g.clip(body); // Los botones siguen la curva del cuerpo.
        g.setColor(MOUSE_PRESSED);
        if (button == Keyboard.MOUSE_LEFT) {
            g.fillRect(x, y, half, buttonHeight);
        } else if (button == Keyboard.MOUSE_RIGHT) {
            g.fillRect(x + half, y, width - half, buttonHeight);
        }
        g.setClip(fullClip);

        g.setColor(KEY_TEXT);
        g.drawLine(x, y + buttonHeight, x + width - 1, y + buttonHeight);
        g.drawLine(x + half, y, x + half, y + buttonHeight);
        // La rueda, entre los dos botones; más grande si es la que hay que pulsar.
        boolean wheel = button == Keyboard.MOUSE_MIDDLE;
        int wheelWidth = Math.max(3, size / (wheel ? 4 : 8));
        g.setColor(wheel ? MOUSE_PRESSED : KEY_TEXT);
        g.fillRoundRect(x + half - wheelWidth / 2, y + size / 10, wheelWidth, size * 3 / 10, wheelWidth, wheelWidth);
        return width;
    }

    /** Cruceta: una cruz con resaltado el brazo de la dirección. */
    private static int drawDpad(Graphics2D g, Button button, int x, int y, int size) {
        int arm = size / 3;
        g.setColor(BUTTON_FILL);
        g.fillRect(x + arm, y, arm, size); // Brazo vertical.
        g.fillRect(x, y + arm, size, arm); // Brazo horizontal.

        g.setColor(BUTTON_TEXT);
        switch (button) {
            case DPAD_UP -> g.fillRect(x + arm, y, arm, arm);
            case DPAD_DOWN -> g.fillRect(x + arm, y + 2 * arm, arm, arm);
            case DPAD_LEFT -> g.fillRect(x, y + arm, arm, arm);
            case DPAD_RIGHT -> g.fillRect(x + 2 * arm, y + arm, arm, arm);
            default -> throw new IllegalArgumentException("No es de la cruceta: " + button);
        }
        return size;
    }

    /** Nombre impreso en los botones que no tienen símbolo propio. */
    private static String label(Button button, DeviceType device) {
        boolean ps = device == DeviceType.PLAYSTATION;
        return switch (button) {
            case LEFT_SHOULDER -> ps ? "L1" : "LB";
            case RIGHT_SHOULDER -> ps ? "R1" : "RB";
            case LEFT_TRIGGER -> ps ? "L2" : "LT";
            case RIGHT_TRIGGER -> ps ? "R2" : "RT";
            case LEFT_STICK -> ps ? "L3" : "LS";
            case RIGHT_STICK -> ps ? "R3" : "RS";
            case BACK -> ps ? "Create" : "View";
            case START -> ps ? "Options" : "Menu";
            case GUIDE -> ps ? "PS" : "Xbox";
            default -> throw new IllegalArgumentException("Tiene glifo propio: " + button);
        };
    }

    /** Rectángulo redondeado con texto: teclas y botones con nombre. */
    private static int drawLabel(Graphics2D g, String text, Color fill, Color textColor, int x, int y, int size,
            float minTextSize) {
        g.setFont(Fonts.text(Math.max(minTextSize, size * 0.55f)));
        // Como mínimo es cuadrado; si el texto es largo ("Tabulador"), se ensancha.
        int width = Math.max(size, g.getFontMetrics().stringWidth(text) + size / 2);

        g.setColor(fill);
        g.fillRoundRect(x, y, width, size, size / 3, size / 3);
        g.setColor(fill == KEY_FILL ? KEY_BORDER : BUTTON_BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.drawRoundRect(x, y, width, size, size / 3, size / 3);
        g.setStroke(new BasicStroke());
        drawCenteredText(g, text, textColor, x, y, width, size);
        return width;
    }

    /** Escribe el texto centrado en el rectángulo dado, con la fuente actual. */
    private static void drawCenteredText(Graphics2D g, String text, Color color, int x, int y, int width, int height) {
        FontMetrics metrics = g.getFontMetrics();
        int textX = x + (width - metrics.stringWidth(text)) / 2;
        // drawString coloca la línea base, no la parte de arriba del texto.
        int textY = y + (height - metrics.getHeight()) / 2 + metrics.getAscent();
        g.setColor(color);
        g.drawString(text, textX, textY);
    }
}
