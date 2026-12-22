package lost.world;

/**
 * Ciclo determinista compartido por todos los peligros periódicos (láseres,
 * suelos electrificados y chorros de vapor).
 * <p>
 * Con {@code offTime > 0}, el periodo total es {@code onTime + offTime} y se
 * reparte en tres fases claras:
 * <ol>
 *   <li>{@link Phase#OFF}: {@code offTime - warnTime} segundos (seguro).</li>
 *   <li>{@link Phase#WARNING}: {@code warnTime} segundos (≥ 0,45 s; aviso visible, seguro).</li>
 *   <li>{@link Phase#ACTIVE}: {@code onTime} segundos (peligro activo).</li>
 * </ol>
 * Con {@code offTime == 0}, el peligro permanece siempre en {@link Phase#ACTIVE}.
 * El reloj interno avanza con {@code dt} del mundo: se congela en {@link HitStop}
 * y vuelve exactamente a su fase inicial al reiniciar nivel o punto de control.
 */
final class HazardCycle {

    enum Phase { OFF, WARNING, ACTIVE }

    private final double onTime;
    private final double offTime;
    private final double warnTime;
    private final double period;
    private double time;

    HazardCycle(double onTime, double offTime, double warnTime, double initialPhase) {
        this.onTime = onTime;
        this.offTime = offTime;
        this.warnTime = Math.min(warnTime, offTime);
        this.period = onTime + offTime;
        this.time = initialPhase;
    }

    void update(double dt) {
        time += dt;
    }

    double time() {
        return time;
    }

    Phase phase() {
        if (offTime <= 0) {
            return Phase.ACTIVE;
        }
        double t = wrapped();
        if (t < offTime - warnTime) {
            return Phase.OFF;
        }
        return t < offTime ? Phase.WARNING : Phase.ACTIVE;
    }

    boolean isActive() {
        return phase() == Phase.ACTIVE;
    }

    boolean isWarning() {
        return phase() == Phase.WARNING;
    }

    /** Progreso de 0 a 1 dentro de la fase de aviso (para acelerar parpadeo/chispas). */
    double warnProgress() {
        if (offTime <= 0 || warnTime <= 0) {
            return 0;
        }
        double start = offTime - warnTime;
        double t = wrapped();
        if (t < start || t >= offTime) {
            return 0;
        }
        return Math.clamp((t - start) / warnTime, 0, 1);
    }

    private double wrapped() {
        double m = time % period;
        return m < 0 ? m + period : m;
    }
}
