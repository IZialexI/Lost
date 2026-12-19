package lost.world;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Qué trozo del nivel se ve. Sigue a un punto (el jugador, o el punto medio
 * de los jugadores vivos en coop) manteniéndolo centrado (un poco por debajo
 * del centro, {@link #LOOK_UP}) y sin salirse nunca de los bordes del nivel.
 * <p>
 * Tres formas de decidir adónde va, por orden de prioridad:
 * <ol>
 *   <li><b>Cinemática</b> ({@link #lockTo}, {@link #moveTo}): manda quien la
 *       pide hasta que la suelta con {@link #release}.</li>
 *   <li><b>Zona de cámara fija</b>: mientras el punto seguido está dentro de
 *       una, la cámara va a la posición fija de esa zona (una habitación, la
 *       arena de Supervivencia).</li>
 *   <li><b>Seguir</b>: centrada en el punto seguido.</li>
 * </ol>
 * El paso de una a otra es suave: la cámara se acerca a su objetivo de forma
 * exponencial. Siguiendo, el acercamiento es rápido (no se nota retraso ni en
 * el dash); al cambiar de zona es más lento, para que el cambio no salte, y
 * vuelve a ser rápido poco a poco.
 * <p>
 * Solo decide la vista: el temblor de pantalla se suma después, al dibujar, y
 * el HUD se pinta sin ninguno de los dos.
 */
final class Camera {

    /**
     * Rapidez con que alcanza su objetivo siguiendo (1/s): a 14, en un dash
     * de 1400 px/s se queda unos 80 px por detrás, que se lee como suavidad y
     * no como retraso.
     */
    private static final double FOLLOW_RATE = 14;
    /** Rapidez al cambiar de objetivo (entrar o salir de una zona fija): suave, sin marear. */
    private static final double TRANSITION_RATE = 4.5;
    /** Lo que tarda la rapidez en volver de la de transición a la de seguir (1/s por segundo). */
    private static final double RATE_RECOVERY = 12;
    /**
     * Siguiendo, el centro de la vista va esto por encima del jugador: se ve
     * más de lo que hay delante y arriba (plataformas, enemigos) y menos suelo.
     */
    static final double LOOK_UP = 110;
    /** Rapidez por defecto de una cinemática que mueve la cámara. */
    static final double CINEMATIC_RATE = 3;

    /** Una zona de cámara fija: mientras el seguido está en {@code area}, se ve {@code view}. */
    record FixedZone(Rectangle2D.Double area, Point2D.Double viewCenter) {
    }

    private final double viewWidth;
    private final double viewHeight;
    private final double levelWidth;
    private final double levelHeight;
    private final List<FixedZone> zones;

    /** Esquina de arriba a la izquierda de la vista, en coordenadas del nivel. */
    private double x;
    private double y;
    private double rate = FOLLOW_RATE;
    /** El objetivo de la última vez: si cambia de golpe (otra zona), la transición se suaviza. */
    private FixedZone currentZone;
    private boolean hadCinematic;

    /** Cinemática en curso: centro al que va y con qué rapidez (infinita = fijada al instante). */
    private Point2D.Double cinematicTarget;
    private double cinematicRate;

    Camera(double viewWidth, double viewHeight, double levelWidth, double levelHeight, List<FixedZone> zones) {
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.levelWidth = levelWidth;
        this.levelHeight = levelHeight;
        this.zones = List.copyOf(zones);
    }

    /**
     * Coloca la vista centrada en un punto del nivel, limitada a los bordes, sin
     * zonas fijas ni cinemáticas: la usa el fondo de los menús.
     */
    void setCenter(double centerX, double centerY) {
        x = clamp(centerX - viewWidth / 2, levelWidth - viewWidth);
        y = clamp(centerY - viewHeight / 2, levelHeight - viewHeight);
    }

    /** Coloca la cámara ya en su sitio, sin transición: al empezar o reaparecer. */
    void snapTo(double focusX, double focusY) {
        Point2D.Double target = target(focusX, focusY);
        x = target.x;
        y = target.y;
        rate = FOLLOW_RATE;
    }

    /**
     * Avanza la cámara hacia donde toca.
     *
     * @param focusX punto seguido (centro del jugador o punto medio de los vivos).
     * @param dt     segundos reales: la cámara no se frena con la cámara lenta.
     */
    void update(double focusX, double focusY, double dt) {
        Point2D.Double target = target(focusX, focusY);
        if (cinematicTarget != null && Double.isInfinite(cinematicRate)) {
            x = target.x;
            y = target.y;
            return;
        }
        double speed = cinematicTarget != null ? cinematicRate : rate;
        // Acercamiento exponencial independiente del paso: la misma suavidad a 60 que a 30 fps.
        double blend = 1 - Math.exp(-speed * dt);
        x += (target.x - x) * blend;
        y += (target.y - y) * blend;
        rate = Math.min(FOLLOW_RATE, rate + RATE_RECOVERY * dt);
    }

    /** Adónde debería estar la esquina de la vista, ya limitada a los bordes del nivel. */
    private Point2D.Double target(double focusX, double focusY) {
        double centerX = focusX;
        double centerY = focusY - LOOK_UP;
        FixedZone zone = null;
        if (cinematicTarget != null) {
            centerX = cinematicTarget.x;
            centerY = cinematicTarget.y;
        } else {
            zone = zoneAt(focusX, focusY);
            if (zone != null) {
                centerX = zone.viewCenter().x;
                centerY = zone.viewCenter().y;
            }
        }
        // Cambio de objetivo (entrar o salir de una zona, acabar una cinemática): transición suave.
        boolean cinematic = cinematicTarget != null;
        if (zone != currentZone || cinematic != hadCinematic) {
            rate = TRANSITION_RATE;
            currentZone = zone;
            hadCinematic = cinematic;
        }
        return new Point2D.Double(clamp(centerX - viewWidth / 2, levelWidth - viewWidth),
                clamp(centerY - viewHeight / 2, levelHeight - viewHeight));
    }

    /** Limita a [0, max]; si el nivel es más pequeño que la vista, la centra. */
    private static double clamp(double value, double max) {
        return max <= 0 ? max / 2 : Math.clamp(value, 0, max);
    }

    private FixedZone zoneAt(double px, double py) {
        for (FixedZone zone : zones) {
            if (zone.area().contains(px, py)) {
                return zone;
            }
        }
        return null;
    }

    /** Cinemática: la cámara se planta ya centrada en ese punto y no se mueve hasta {@link #release}. */
    void lockTo(double centerX, double centerY) {
        cinematicTarget = new Point2D.Double(centerX, centerY);
        cinematicRate = Double.POSITIVE_INFINITY;
    }

    /** Cinemática: la cámara viaja suave hacia ese punto y se queda allí hasta {@link #release}. */
    void moveTo(double centerX, double centerY, double speed) {
        cinematicTarget = new Point2D.Double(centerX, centerY);
        cinematicRate = speed;
    }

    /** Fin de la cinemática: vuelve (con transición) a seguir o a su zona fija. */
    void release() {
        cinematicTarget = null;
    }

    /** ¿Hay una cinemática mandando? */
    boolean isScripted() {
        return cinematicTarget != null;
    }

    /** Esquina de la vista en píxeles enteros: el pixel art no se emborrona. */
    int viewX() {
        return (int) Math.round(x);
    }

    int viewY() {
        return (int) Math.round(y);
    }

    /** La vista actual, en coordenadas del nivel. */
    Rectangle2D.Double view() {
        return new Rectangle2D.Double(x, y, viewWidth, viewHeight);
    }

    /** ¿Se ve algo de la caja, contando un margen alrededor de la vista? */
    boolean sees(Rectangle2D.Double box, double margin) {
        return box.intersects(x - margin, y - margin, viewWidth + 2 * margin, viewHeight + 2 * margin);
    }
}
