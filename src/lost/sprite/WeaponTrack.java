package lost.sprite;

import java.awt.geom.Line2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Recorrido del arma de un ataque ({@code .arma}), apoyado en {@link SegmentTrack}.
 * Conserva la consulta de un único segmento ({@link #at}, {@link #radius}) para
 * compatibilidad y expone la pista completa con varios segmentos por fotograma
 * ({@link #allAt}, {@link #segments}).
 */
public final class WeaponTrack {

    private static final Map<String, WeaponTrack> LOADED = new HashMap<>();

    private final String name;
    private final SegmentTrack track;

    private WeaponTrack(String name, SegmentTrack track) {
        this.name = name;
        this.track = track;
    }

    /** @param name carpeta del personaje y nombre de la animación, como {@code "bruto/porrazo"}. */
    public static WeaponTrack load(String name) {
        return LOADED.computeIfAbsent(name, key -> new WeaponTrack(key, SegmentTrack.loadWeapon(key)));
    }

    /** La pista completa (admite 0, 1 o varios segmentos por fotograma). */
    public SegmentTrack segments() {
        return track;
    }

    /** Todos los segmentos activos del arma en ese momento (vacía si el fotograma era {@code -}). */
    public List<SegmentTrack.Segment> allAt(double progress, double centerX, double feetY, int facing) {
        return track.at(progress, centerX, feetY, facing, Animation.scaleFor(name));
    }

    /**
     * El primer segmento del arma en pantalla, repartido igual que {@link Animation#during},
     * o {@code null} si ese fotograma no tiene arma activa.
     *
     * @param progress de 0 a 1, el mismo que se le pasa a la animación.
     * @param centerX  centro del personaje; {@code feetY}, sus pies.
     * @param facing   1 si mira a la derecha, -1 a la izquierda.
     */
    public Line2D.Double at(double progress, double centerX, double feetY, int facing) {
        List<SegmentTrack.Segment> segs = allAt(progress, centerX, feetY, facing);
        if (segs.isEmpty()) {
            return null;
        }
        SegmentTrack.Segment s = segs.get(0);
        return new Line2D.Double(s.x0(), s.y0(), s.x1(), s.y1());
    }

    /** Medio grosor del primer segmento del arma en ese momento, en píxeles de pantalla. */
    public double radius(double progress) {
        List<SegmentTrack.Segment> segs = track.at(progress, 0, 0, 1, Animation.scaleFor(name));
        return segs.isEmpty() ? 0 : segs.get(0).radius();
    }
}
