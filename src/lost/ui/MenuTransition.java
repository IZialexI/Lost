package lost.ui;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;

/**
 * Transiciones cortas y con vida entre pantallas de menú y hacia la partida
 * (≤ 0,3 s). Son puramente visuales: {@code Game} cambia de estado y atiende
 * la entrada en el mismo instante, sin bloquear ni retrasar nunca el control.
 */
public final class MenuTransition {

    /** Tipo de transición activa. */
    public enum Kind { NONE, MENU_SWAP, TO_GAME }

    /** Duración entre dos pantallas de menú, s (≤ 0,3 s). */
    public static final double MENU_SWAP_TIME = 0.20;
    /** Duración al entrar en una partida desde un menú, s (≤ 0,3 s). */
    public static final double TO_GAME_TIME = 0.25;
    /** Desplazamiento horizontal inicial de entrada de una pantalla de menú, px. */
    private static final double SLIDE_DISTANCE = 26;

    private Kind kind = Kind.NONE;
    private double time;
    private double duration;

    /** Arranca un cambio ágil entre pantallas de menú. */
    public void triggerMenuSwap() {
        kind = Kind.MENU_SWAP;
        time = 0;
        duration = MENU_SWAP_TIME;
    }

    /** Arranca el destello de entrada a la partida. */
    public void triggerToGame() {
        kind = Kind.TO_GAME;
        time = 0;
        duration = TO_GAME_TIME;
    }

    /** Avanza la transición un paso fijo. */
    public void update(double dt) {
        if (kind == Kind.NONE) {
            return;
        }
        time += dt;
        if (time >= duration) {
            kind = Kind.NONE;
            time = 0;
            duration = 0;
        }
    }

    /** Si hay una transición en curso. */
    public boolean isActive() {
        return kind != Kind.NONE;
    }

    /** Tipo de transición en curso. */
    public Kind kind() {
        return kind;
    }

    /** Progreso normalizado de 0 (acaba de empezar) a 1 (terminada). */
    public double progress() {
        return kind == Kind.NONE || duration <= 0 ? 1 : Math.clamp(time / duration, 0, 1);
    }

    /** Desplazamiento horizontal en píxeles para deslizar la pantalla entrante (0 si no aplica). */
    public double slideOffsetX() {
        if (kind != Kind.MENU_SWAP) {
            return 0;
        }
        double p = progress();
        double inv = 1 - p;
        return SLIDE_DISTANCE * inv * inv * inv; // easeOutCubic: llega seca y sin rebote.
    }

    /**
     * Dibuja la capa visual de transición por encima de la pantalla actual:
     * barrido de escaneo cian-violeta en menús o velo cian que se disuelve al
     * arrancar la partida.
     */
    public void renderOverlay(Graphics2D g, int width, int height) {
        if (kind == Kind.NONE) {
            return;
        }
        double p = progress();
        double inv = 1 - p;
        Graphics2D copy = (Graphics2D) g.create();
        try {
            if (kind == Kind.MENU_SWAP) {
                // Breve velo oscuro que desaparece y haz fino de escaneo cruzando la pantalla.
                int veilAlpha = (int) Math.round(95 * inv * inv);
                if (veilAlpha > 0) {
                    copy.setColor(new Color(0x05, 0x07, 0x10, veilAlpha));
                    copy.fillRect(0, 0, width, height);
                }
                int scanX = (int) Math.round(width * (1 - inv * inv));
                int bandW = 140;
                int lineAlpha = (int) Math.round(135 * inv);
                copy.setPaint(new GradientPaint(scanX - bandW, 0, new Color(0x40, 0xF0, 0xFF, 0),
                        scanX, 0, new Color(0x40, 0xF0, 0xFF, lineAlpha)));
                copy.fillRect(scanX - bandW, 0, bandW, height);
                copy.setColor(new Color(0x40, 0xF0, 0xFF, Math.min(220, lineAlpha * 2)));
                copy.fillRect(scanX, 0, 2, height);
            } else if (kind == Kind.TO_GAME) {
                // Cortina oscura cyberpunk con pulso cian que se abre al instante sobre la partida.
                int alpha = (int) Math.round(215 * inv * inv);
                copy.setColor(new Color(0x06, 0x0A, 0x16, alpha));
                copy.fillRect(0, 0, width, height);
                int stripeAlpha = (int) Math.round(160 * inv);
                int spread = (int) Math.round((height / 2.0) * p);
                copy.setColor(new Color(0x40, 0xF0, 0xFF, stripeAlpha));
                copy.fillRect(0, height / 2 - spread, width, 2);
                copy.setColor(new Color(0xA8, 0x55, 0xFF, stripeAlpha));
                copy.fillRect(0, height / 2 + spread, width, 2);
            }
        } finally {
            copy.dispose();
        }
    }
}
