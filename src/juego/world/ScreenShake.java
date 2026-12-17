package juego.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Temblor de pantalla. Cualquiera que tenga el {@link World} lo pide con
 * {@link #shake(double, double)} y se olvida: el temblor decae solo.
 * <p>
 * Solo desplaza el <b>dibujo</b> del mundo, nunca la lógica: las cajas de
 * choque no se enteran. El HUD y los menús se pintan sin él.
 * <ul>
 *   <li><b>Varios a la vez se suman</b>, con un tope ({@link #MAX_OFFSET}):
 *       tres golpes seguidos tiemblan más que uno, pero nunca marean.</li>
 *   <li><b>Decae suave</b>: la fuerza de cada uno baja con el cuadrado del
 *       tiempo que le queda, así que pega fuerte al principio y se apaga sin
 *       cortes.</li>
 *   <li><b>Va en tiempo real</b>, no en el del mundo: en la cámara lenta de
 *       la esquiva perfecta (20 %) un temblor de 0,15 s duraría 0,75 s y
 *       parecería un terremoto. Se pide en el momento del golpe y dura lo
 *       mismo vaya el tiempo como vaya. En la pausa se queda quieto, porque
 *       el mundo deja de actualizarse.</li>
 * </ul>
 * La oscilación es una suma de senos de frecuencias distintas en cada eje:
 * se mueve de forma continua (no salta a posiciones al azar en cada
 * fotograma), así que se lee como un golpe y no como ruido.
 */
public final class ScreenShake {

    /** Ningún temblor, ni sumando varios, desplaza más que esto (píxeles de pantalla). */
    static final double MAX_OFFSET = 12;
    /** Vueltas por segundo de la oscilación: rápida, para que sea seca. */
    private static final double FREQUENCY_X = 31;
    private static final double FREQUENCY_Y = 23;

    /** Un temblor en marcha: su fuerza inicial, cuánto dura y cuánto lleva. */
    private static final class Shake {
        final double intensity;
        final double duration;
        double age;

        Shake(double intensity, double duration) {
            this.intensity = intensity;
            this.duration = duration;
        }

        /** Fuerza ahora mismo: cae de {@code intensity} a 0 con curva suave. */
        double strength() {
            double left = 1 - age / duration;
            return left <= 0 ? 0 : intensity * left * left;
        }
    }

    private final List<Shake> shakes = new ArrayList<>();
    /** Fases al azar: cada partida tiembla un poco distinto, sin dejar de ser continuo. */
    private final double phaseX;
    private final double phaseY;
    private double clock;
    private double offsetX;
    private double offsetY;

    ScreenShake() {
        Random random = new Random();
        phaseX = random.nextDouble() * Math.PI * 2;
        phaseY = random.nextDouble() * Math.PI * 2;
    }

    /**
     * Hace temblar la pantalla.
     *
     * @param intensity desplazamiento máximo al empezar, en píxeles de pantalla (1280×720).
     * @param duration  segundos reales hasta que se apaga del todo.
     */
    public void shake(double intensity, double duration) {
        if (intensity > 0 && duration > 0) {
            shakes.add(new Shake(intensity, duration));
        }
    }

    /** Avanza los temblores con el tiempo real (ver la clase). */
    void update(double realDt) {
        clock += realDt;
        double strength = 0;
        for (Shake shake : shakes) {
            shake.age += realDt;
            strength += shake.strength();
        }
        shakes.removeIf(shake -> shake.age >= shake.duration);
        strength = Math.min(strength, MAX_OFFSET);
        offsetX = strength * wave(FREQUENCY_X, phaseX);
        offsetY = strength * wave(FREQUENCY_Y, phaseY);
    }

    /** Oscilación entre -1 y 1: un seno principal y otro más rápido que la desordena un poco. */
    private double wave(double frequency, double phase) {
        double t = clock * 2 * Math.PI * frequency + phase;
        return 0.75 * Math.sin(t) + 0.25 * Math.sin(t * 2.3 + 1.7);
    }

    /** Desplazamiento horizontal del dibujo en este fotograma, en píxeles enteros (el pixel art no se emborrona). */
    int offsetX() {
        return (int) Math.round(offsetX);
    }

    int offsetY() {
        return (int) Math.round(offsetY);
    }

    /** ¿Hay algún temblor en marcha? */
    boolean isActive() {
        return !shakes.isEmpty();
    }
}
