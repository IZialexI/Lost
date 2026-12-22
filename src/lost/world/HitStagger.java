package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import lost.sprite.Sprite;

/**
 * El <b>tambaleo</b> de un enemigo de a pie tras un golpe o al perder estamina:
 * el cuerpo se dobla según de dónde venga (se echa atrás de frente, se va de
 * bruces por la espalda, se hunde desde arriba, se estira desde abajo).
 * <p>
 * Es solo dibujo: ni caja, ni física, ni tiempos de combate. El fotograma no se
 * gira ni se interpola: se pinta por franjas desplazadas en saltos de 2 px, así
 * el grano del pixel art queda intacto.
 */
final class HitStagger {

    /** De dónde le vino el golpe, respecto a hacia dónde miraba. */
    enum Side { FRONT, BACK, ABOVE, BELOW }

    /** Alto de cada franja que se desplaza (px de pantalla). */
    private static final int BAND = 8;
    /** Margen a cada lado del centro que abarca el recorte: más que la tira más ancha. */
    private static final int HALF_CLIP = 400;
    /** Por la espalda le pilla sin apoyo: se dobla más. */
    private static final double BACK_BONUS = 1.25;
    /** Sin estamina ya no aguanta: se dobla y tarda más en recomponerse. */
    private static final double BROKEN_AMPLITUDE = 1.5;
    private static final double BROKEN_TIME = 1.6;

    private Side side = Side.FRONT;
    private int push = 1;
    private double amplitude;
    private double duration;
    private double left;
    private boolean pending;

    /** Le han dado: la dirección se resuelve en el siguiente paso, cuando ya está la definitiva. */
    void start() {
        pending = true;
    }

    /** De dónde viene un golpe que viaja hacia ({@code dirX}, {@code dirY}) para quien mira hacia {@code facing}. */
    static Side sideOf(double dirX, double dirY, int facing) {
        if (Math.abs(dirY) > Math.abs(dirX)) {
            return dirY > 0 ? Side.ABOVE : Side.BELOW;
        }
        return Math.signum(dirX) == facing ? Side.BACK : Side.FRONT;
    }

    void update(World world, Enemy enemy, double dt) {
        left = Math.max(0, left - dt);
        if (!pending) {
            return;
        }
        pending = false;
        side = sideOf(enemy.hitDirX(), enemy.hitDirY(), enemy.facing);
        push = enemy.hitDirX() != 0 ? (int) Math.signum(enemy.hitDirX()) : -enemy.facing;
        boolean broken = enemy.isBroken();
        // El ligero se va mucho; el ninja se recompone enseguida; el pesado apenas cede mientras tiene estamina.
        switch (enemy.size()) {
            case SMALL -> set(12, 0.30);
            case MEDIUM -> set(8, 0.16);
            case LARGE -> set(broken ? 8 : 2, broken ? 0.25 : 0.10);
        }
        if (broken) {
            amplitude *= BROKEN_AMPLITUDE;
            duration *= BROKEN_TIME;
        }
        if (side == Side.BACK) {
            amplitude *= BACK_BONUS;
        }
        left = duration;
        if (enemy.onGround && amplitude >= 8) {
            // Los pies arrastran: polvo 2×2 hacia donde le empuja.
            world.effects().dust(enemy.centerX(), enemy.y + enemy.height, push, side == Side.BACK ? 4 : 2);
        }
    }

    private void set(double pixels, double time) {
        amplitude = pixels;
        duration = time;
    }

    Side side() {
        return side;
    }

    boolean isActive() {
        return left > 0;
    }

    /** Cuánto se desplaza la cabeza en horizontal ahora (px, con signo, de 2 en 2). */
    int lean() {
        return side == Side.FRONT || side == Side.BACK ? push * even(envelope()) : 0;
    }

    /** Cuánto se hunde (positivo) o se estira (negativo) la cabeza ahora (px, de 2 en 2). */
    int squash() {
        return switch (side) {
            case ABOVE -> even(envelope() * 0.75);
            case BELOW -> -even(envelope() * 0.75);
            default -> 0;
        };
    }

    /** Entra de golpe y vuelve despacio. */
    private double envelope() {
        return duration <= 0 ? 0 : amplitude * Math.sqrt(left / duration);
    }

    private static int even(double value) {
        return (int) Math.round(value / 2) * 2;
    }

    /**
     * Pinta el fotograma doblado: los pies no se mueven y cada franja se desplaza en proporción a su altura sobre
     * ellos, hasta ({@code lean}, {@code squash}) en la coronilla.
     *
     * @param bodyHeight alto del cuerpo (px): por encima, todo se desplaza lo mismo (armas en alto).
     */
    static void drawBent(Graphics2D g, BufferedImage frame, double centerX, double feetY, int facing, Color tint,
            double bodyHeight, int lean, int squash) {
        if (lean == 0 && squash == 0) {
            Sprite.draw(g, frame, centerX, feetY, facing, tint);
            return;
        }
        int feet = (int) Math.round(feetY);
        int x = (int) Math.round(centerX);
        int top = feet - (int) bodyHeight * 2;
        for (int bottom = feet; bottom > top; bottom -= BAND) {
            double height = Math.min(1, (feet - bottom + BAND / 2.0) / bodyHeight);
            int dx = even(lean * height);
            int dy = even(squash * height);
            Graphics2D band = (Graphics2D) g.create();
            band.clipRect(x + dx - HALF_CLIP, bottom - BAND + dy, HALF_CLIP * 2, BAND);
            Sprite.draw(band, frame, x + dx, feet + dy, facing, tint);
            band.dispose();
        }
    }
}
