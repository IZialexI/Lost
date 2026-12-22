package lost.world;

import java.awt.Color;

/**
 * Reacción visual de un personaje al recibir un golpe: un <b>destello blanco</b>
 * breve en el impacto (seguido opcionalmente de un tinte rojo corto en enemigos)
 * y un <b>retroceso visual</b> en la dirección 2D del golpe que vuelve solo a su sitio.
 * <p>
 * Solo afecta al dibujo (posición pintada y tinte), nunca a la caja de choque ni
 * a la física: así incluso un enemigo con armadura o en medio de un ataque acusa
 * visualmente el golpe sin romper el combate ni la navegación.
 */
final class HitReaction {

    /** Destello blanco seco justo al impactar (s): visible durante la parada al impacto. */
    static final double WHITE_FLASH_TIME = 0.055;
    /** Duración total del destello en enemigos (blanco + cola roja). */
    static final double TOTAL_FLASH_TIME = 0.12;
    /** Tiempo que tarda el retroceso visual en volver a cero (s). */
    static final double RECOIL_TIME = 0.12;
    /** Desplazamiento visual en píxeles de pantalla según la fuerza del golpe. */
    static final double LIGHT_RECOIL = 6;
    static final double HEAVY_RECOIL = 11;

    private static final Color WHITE_FLASH = new Color(255, 255, 255, 235);
    private static final Color HURT_RED = new Color(255, 60, 70, 190);

    private double flashTimer;
    private boolean redTail;
    private double recoilTimer;
    private double recoilX;
    private double recoilY;

    /**
     * Dispara destello y retroceso en la dirección ({@code dirX}, {@code dirY}).
     *
     * @param pixels  cuántos píxeles se desplaza el dibujo al instante.
     * @param redTail si tras el destello blanco queda una cola roja breve.
     */
    void trigger(double dirX, double dirY, double pixels, boolean redTail) {
        this.redTail = redTail;
        this.flashTimer = redTail ? TOTAL_FLASH_TIME : WHITE_FLASH_TIME;
        double len = Math.hypot(dirX, dirY);
        if (len > 1e-6 && pixels > 0) {
            recoilX = dirX / len * pixels;
            recoilY = dirY / len * pixels;
            recoilTimer = RECOIL_TIME;
        }
    }

    /** Decae destello y retroceso. */
    void update(double dt) {
        if (flashTimer > 0) {
            flashTimer = Math.max(0, flashTimer - dt);
        }
        if (recoilTimer > 0) {
            recoilTimer = Math.max(0, recoilTimer - dt);
        }
    }

    /** Desplazamiento horizontal del dibujo en este fotograma (px). */
    double offsetX() {
        double t = recoilTimer / RECOIL_TIME;
        return recoilX * t * t;
    }

    /** Desplazamiento vertical del dibujo en este fotograma (px). */
    double offsetY() {
        double t = recoilTimer / RECOIL_TIME;
        return recoilY * t * t;
    }

    /** ¿Está en el destello blanco inicial? Mientras dura, el jugador no desaparece al parpadear. */
    boolean isWhiteFlash() {
        return flashTimer > (redTail ? TOTAL_FLASH_TIME - WHITE_FLASH_TIME : 0);
    }

    /** ¿Sigue activo el destello? */
    boolean isFlashing() {
        return flashTimer > 0;
    }

    /** El tinte que toca ahora, o {@code fallback} si no hay destello activo. */
    Color tint(Color fallback) {
        if (flashTimer <= 0) {
            return fallback;
        }
        return isWhiteFlash() ? WHITE_FLASH : HURT_RED;
    }
}
