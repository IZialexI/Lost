package lost.world;

import java.util.ArrayList;
import java.util.List;

import lost.sprite.Animation;
import lost.sprite.SegmentTrack;
import lost.sprite.SegmentTrack.Segment;

/**
 * Mantiene el barrido continuo del arma de un personaje entre el paso anterior
 * y el actual para que un golpe rápido nunca se salte un enemigo ni deje huecos
 * entre fotogramas de la tira.
 */
final class WeaponTracker {

    private Animation lastAnim;
    private double lastProgress = -1;
    private int lastRunStart = -1;
    private double lastCenterX;
    private double lastFeetY;
    private List<Segment> lastSegments = List.of();
    private HitGeometry.Sweep sweep = HitGeometry.Sweep.EMPTY;

    /** Limpia el barrido al empezar, cortar o terminar un ataque. */
    void reset() {
        lastAnim = null;
        lastProgress = -1;
        lastRunStart = -1;
        lastSegments = List.of();
        sweep = HitGeometry.Sweep.EMPTY;
    }

    /**
     * Registra la posición continua del arma en {@code progress} (0 a 1) y
     * construye el barrido desde el paso anterior (o desde el inicio del tramo
     * activo si acaba de entrar en él), pasando por los fotogramas intermedios
     * si un paso avanzó más de uno.
     */
    void update(Animation anim, double progress, double centerX, double feetY, int facing) {
        if (anim == null || anim.weapon() == null) {
            reset();
            return;
        }
        SegmentTrack track = anim.weapon();
        double clamped = Math.clamp(progress, 0, 1);
        int runStart = track.activeRunStart(clamped);
        if (runStart < 0) {
            reset();
            return;
        }
        double scale = anim.scale();
        List<Segment> curr = track.atContinuous(clamped, centerX, feetY, facing, scale);
        if (curr.isEmpty()) {
            reset();
            return;
        }
        int total = track.frameCount();
        if (anim == lastAnim && runStart == lastRunStart && !lastSegments.isEmpty() && clamped >= lastProgress) {
            double stepSpan = (clamped - lastProgress) * total;
            if (stepSpan > 1.0) {
                int samples = Math.min(8, (int) Math.ceil(stepSpan));
                List<List<Segment>> chain = new ArrayList<>(samples + 1);
                chain.add(lastSegments);
                for (int s = 1; s < samples; s++) {
                    double f = s / (double) samples;
                    double mp = lastProgress + (clamped - lastProgress) * f;
                    double mx = lastCenterX + (centerX - lastCenterX) * f;
                    double my = lastFeetY + (feetY - lastFeetY) * f;
                    List<Segment> mid = track.atContinuous(mp, mx, my, facing, scale);
                    if (!mid.isEmpty()) {
                        chain.add(mid);
                    }
                }
                chain.add(curr);
                sweep = new HitGeometry.Sweep(chain);
            } else {
                sweep = new HitGeometry.Sweep(List.of(lastSegments, curr));
            }
        } else {
            // Primer paso dentro de este tramo activo: barre desde el comienzo exacto del tramo hasta progress.
            double runStartProg = runStart / (double) total;
            if (clamped > runStartProg + 1e-4) {
                List<Segment> startSegs = track.atContinuous(runStartProg, centerX, feetY, facing, scale);
                sweep = startSegs.isEmpty() ? new HitGeometry.Sweep(List.of(curr))
                        : new HitGeometry.Sweep(List.of(startSegs, curr));
            } else {
                sweep = new HitGeometry.Sweep(List.of(curr));
            }
        }
        lastAnim = anim;
        lastProgress = clamped;
        lastRunStart = runStart;
        lastCenterX = centerX;
        lastFeetY = feetY;
        lastSegments = curr;
    }

    /** Barrido del paso actual ({@link HitGeometry.Sweep#EMPTY} si el arma no está activa). */
    HitGeometry.Sweep current() {
        return sweep;
    }
}
