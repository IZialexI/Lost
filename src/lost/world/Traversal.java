package lost.world;

import java.awt.geom.Rectangle2D;

/**
 * Un movimiento de un enemigo de una cara del nivel a otra que no es andar:
 * <ul>
 * <li><b>Subir un borde o escalar una pared</b> ({@code CLIMB}, {@code WALL_CLIMB}):
 *     va por un camino fijo para que no se enganche en esquinas.
 * <li><b>Saltar un hueco o entre plataformas</b> ({@code JUMP}): usa <b>física real</b>
 *     con {@link World#GRAVITY} en tres fases visibles ({@link JumpPhase}): agacharse
 *     breve para tomar impulso, vuelo parabólico movido con {@link Entity#move} (respetando
 *     techos y sólidos, con respaldo seguro si algo lo corta) y aterrizaje con peso, polvo
 *     2×2 y recuperación corta.
 * </ul>
 * Mientras dura, el enemigo no piensa ni ataca.
 */
final class Traversal {

    /** Fases de un salto físico: preparación agachado, vuelo con gravedad y recuperación al caer. */
    enum JumpPhase { CROUCH, AIR, LAND }

    /** Parte del tiempo de subir un borde que pasa saltando hasta colgarse... */
    private static final double HANG_END = 0.3;
    /** ...y aupándose: luego pasa por encima. */
    private static final double PULL_END = 0.65;
    /** Colgado del borde, los pies quedan a esta parte del cuerpo por debajo de él. */
    private static final double HANG_DEPTH = 0.9;
    /** Al acabar de aupar, los pies están a esta parte por debajo. */
    private static final double PULLED_DEPTH = 0.3;
    /** Escalando una pared, cuánto del tiempo es correr hacia arriba. */
    private static final double WALL_RUN_SHARE = 0.75;

    /** Paso de simulación de referencia para compensar el sesgo de Euler semi-implícito en el arco. */
    private static final double STEP_REF = 1.0 / 60.0;
    /** Margen sobre el tiempo de vuelo esperado tras el cual se corta el salto para no quedar colgado. */
    private static final double FLIGHT_TIMEOUT_MARGIN = 0.55;
    /** Alturas extra de arco probadas para librar esquinas al subir y respetar techos. */
    private static final double[] ARC_CANDIDATES = { NavGraph.JUMP_ARC, 58, 80, 108, 140, 28, 18 };

    private final NavGraph.Move move;
    private final double x0;
    private final double feet0;
    private final double x1;
    private final double feet1;
    private final double bodyHeight;
    private final double duration;
    private final int side;
    private double time;

    // Estado de salto físico (solo cuando move == JUMP).
    private JumpPhase jumpPhase;
    private double phaseTime;
    private final double crouchTime;
    private final double landTime;
    private final double launchVx;
    private final double launchVy;
    private final double expectedFlight;
    private double lastAirVy;
    private boolean done;
    private boolean aborted;

    /**
     * Crea un recorrido guiado (subir borde o escalar pared).
     *
     * @param x0 centro de los pies al empezar; {@code feet0}, su altura.
     * @param x1 centro de los pies al acabar; {@code feet1}, la altura de la cara de llegada.
     */
    Traversal(NavGraph.Move move, double x0, double feet0, double x1, double feet1, double bodyHeight,
            double duration, int side) {
        this.move = move;
        this.x0 = x0;
        this.feet0 = feet0;
        this.x1 = x1;
        this.feet1 = feet1;
        this.bodyHeight = bodyHeight;
        this.duration = duration;
        this.side = side;
        this.crouchTime = 0;
        this.landTime = 0;
        this.launchVx = 0;
        this.launchVy = 0;
        this.expectedFlight = 0;
    }

    /**
     * Crea un salto físico entre dos caras: agacharse ({@code crouchTime}), impulso
     * parabólico real con {@link World#GRAVITY} hacia ({@code x1}, {@code feet1}) y
     * aterrizaje con recuperación ({@code landTime}).
     */
    static Traversal physicalJump(World world, double x0, double feet0, double x1, double feet1,
            double bodyWidth, double bodyHeight, int side, double crouchTime, double landTime) {
        double[] ballistic = solveJump(world, x0, feet0, x1, feet1, bodyWidth, bodyHeight);
        return new Traversal(x0, feet0, x1, feet1, bodyHeight, side, crouchTime, landTime,
                ballistic[0], ballistic[1], ballistic[2]);
    }

    private Traversal(double x0, double feet0, double x1, double feet1, double bodyHeight, int side,
            double crouchTime, double landTime, double launchVx, double launchVy, double expectedFlight) {
        this.move = NavGraph.Move.JUMP;
        this.x0 = x0;
        this.feet0 = feet0;
        this.x1 = x1;
        this.feet1 = feet1;
        this.bodyHeight = bodyHeight;
        this.duration = crouchTime + expectedFlight + landTime;
        this.side = side;
        this.jumpPhase = JumpPhase.CROUCH;
        this.crouchTime = crouchTime;
        this.landTime = landTime;
        this.launchVx = launchVx;
        this.launchVy = launchVy;
        this.expectedFlight = expectedFlight;
    }

    /**
     * Calcula {@code (vx, vy0, tiempoVuelo)} bajo {@link World#GRAVITY} eligiendo el arco
     * más bajo que libra el borde de llegada y no choca contra ningún techo ni pared.
     */
    private static double[] solveJump(World world, double x0, double feet0, double x1, double feet1,
            double bodyWidth, double bodyHeight) {
        double[] fallback = null;
        for (double arc : ARC_CANDIDATES) {
            double[] cand = ballisticForArc(x0, feet0, x1, feet1, arc);
            if (fallback == null) {
                fallback = cand;
            }
            if (arcClear(world, x0, feet0, cand[0], cand[1], cand[2], bodyWidth, bodyHeight)) {
                return cand;
            }
        }
        return fallback;
    }

    /** Velocidades iniciales exactas para una parábola con altura libre {@code arc} sobre el punto más alto. */
    private static double[] ballisticForArc(double x0, double feet0, double x1, double feet1, double arc) {
        double top = Math.min(feet0, feet1) - arc;
        double rise = Math.max(8, feet0 - top);
        double drop = Math.max(8, feet1 - top);
        double tUp = Math.sqrt(2 * rise / World.GRAVITY);
        double maxDropBeforeCap = (World.MAX_FALL_SPEED * World.MAX_FALL_SPEED) / (2 * World.GRAVITY);
        double tDown = drop <= maxDropBeforeCap
                ? Math.sqrt(2 * drop / World.GRAVITY)
                : World.MAX_FALL_SPEED / World.GRAVITY + (drop - maxDropBeforeCap) / World.MAX_FALL_SPEED;
        double flight = Math.max(0.12, tUp + tDown);
        double vx = (x1 - x0) / flight;
        // Compensación exacta de medio paso para que Euler semi-implícito alcance la misma cima que la curva continua.
        double vy0 = -Math.sqrt(2 * World.GRAVITY * rise) - 0.5 * World.GRAVITY * STEP_REF;
        return new double[] { vx, vy0, flight };
    }

    /** Comprueba si el cuerpo cabe libre de sólidos durante el vuelo parabólico real. */
    private static boolean arcClear(World world, double x0, double feet0, double vx, double vy0,
            double flight, double bodyWidth, double bodyHeight) {
        if (world == null) {
            return true;
        }
        double half = bodyWidth / 2 - 1;
        double simX = x0;
        double simFeet = feet0;
        double simVy = vy0;
        int steps = Math.max(4, (int) Math.round(flight / STEP_REF));
        for (int i = 1; i < steps; i++) {
            simVy = Math.min(simVy + World.GRAVITY * STEP_REF, World.MAX_FALL_SPEED);
            simX += vx * STEP_REF;
            simFeet += simVy * STEP_REF;
            // En el último paso ya está a punto de posarse sobre la cara destino: dejamos 4 px abajo.
            double bottomMargin = i >= steps - 2 ? 4 : 2;
            Rectangle2D.Double box = new Rectangle2D.Double(
                    simX - half, simFeet - bodyHeight + 2, half * 2, bodyHeight - 2 - bottomMargin);
            if (world.collidesWithSolid(box)) {
                return false;
            }
        }
        return true;
    }

    /** Avanza un recorrido guiado (subir borde o escalar pared). */
    void advance(double dt) {
        time += dt;
    }

    /**
     * Avanza un salto físico con gravedad real y colisiones del mundo.
     * Si el salto se corta por choque lateral inesperado o exceso de tiempo,
     * marca {@link #isAborted()} para que el enemigo caiga con su física normal.
     */
    void stepPhysical(Enemy enemy, World world, double dt) {
        time += dt;
        phaseTime += dt;
        switch (jumpPhase) {
            case CROUCH -> {
                enemy.vx = 0;
                enemy.vy = 0;
                if (phaseTime >= crouchTime) {
                    jumpPhase = JumpPhase.AIR;
                    phaseTime = 0;
                    enemy.vx = launchVx;
                    enemy.vy = launchVy;
                    enemy.onGround = false;
                    lastAirVy = launchVy;
                    world.effects().dust(enemy.centerX(), enemy.y + enemy.height, -side, enemy.takeoffDustCount());
                }
            }
            case AIR -> {
                enemy.vx = launchVx;
                enemy.applyGravity(dt);
                lastAirVy = enemy.vy;
                boolean collided = enemy.move(world, dt);
                if (enemy.onGround && phaseTime > 0.04) {
                    jumpPhase = JumpPhase.LAND;
                    phaseTime = 0;
                    enemy.vx = 0;
                    enemy.vy = 0;
                    world.effects().dust(enemy.centerX(), enemy.y + enemy.height, 0, enemy.landingDustCount(lastAirVy));
                    return;
                }
                // Si un choque lateral frena el avance o pasa demasiado tiempo en el aire, soltamos el arco con seguridad.
                boolean wallBlocked = collided && Math.abs(launchVx) > 20 && Math.abs(enemy.vx) < Math.abs(launchVx) * 0.25;
                if (wallBlocked || phaseTime > expectedFlight + FLIGHT_TIMEOUT_MARGIN) {
                    aborted = true;
                }
            }
            case LAND -> {
                enemy.vx = 0;
                enemy.applyGravity(dt);
                enemy.move(world, dt);
                if (!enemy.onGround) {
                    aborted = true;
                    return;
                }
                if (phaseTime >= landTime) {
                    done = true;
                }
            }
        }
    }

    boolean isPhysicalJump() {
        return jumpPhase != null;
    }

    JumpPhase jumpPhase() {
        return jumpPhase;
    }

    boolean isAborted() {
        return aborted;
    }

    double launchVx() {
        return launchVx;
    }

    double launchVy() {
        return launchVy;
    }

    /** Progreso de 0 a 1 dentro de la fase actual del salto físico. */
    double phaseProgress() {
        if (jumpPhase == null) {
            return progress();
        }
        double span = switch (jumpPhase) {
            case CROUCH -> crouchTime;
            case AIR -> expectedFlight;
            case LAND -> landTime;
        };
        return span <= 0 ? 1 : Math.min(1, phaseTime / span);
    }

    boolean isDone() {
        return isPhysicalJump() ? done : time >= duration;
    }

    /** De 0 a 1. */
    double progress() {
        return duration <= 0 ? 1 : Math.min(1, time / duration);
    }

    NavGraph.Move move() {
        return move;
    }

    /** Hacia dónde va (1 o -1): hacia allí mira. */
    int side() {
        return side;
    }

    /** ¿Está subiendo (borde o pared)? Entonces no está en guardia. */
    boolean isClimb() {
        return move == NavGraph.Move.CLIMB || move == NavGraph.Move.WALL_CLIMB;
    }

    /** ¿Va corriendo pared arriba (la primera parte de escalar una pared)? */
    boolean isWallRunning() {
        return move == NavGraph.Move.WALL_CLIMB && progress() < WALL_RUN_SHARE;
    }

    /** Progreso dentro de la parte de aupar y pasar por encima (de 0 a 1); para el dibujo. */
    double pullProgress() {
        double t = progress();
        if (move == NavGraph.Move.WALL_CLIMB) {
            return Math.max(0, (t - WALL_RUN_SHARE) / (1 - WALL_RUN_SHARE)) * (1 - HANG_END) + HANG_END;
        }
        return t;
    }

    /** Centro de los pies, en x (solo para recorridos guiados de trepar/pared). */
    double feetX() {
        double t = progress();
        return switch (move) {
            case JUMP, DROP -> x0 + (x1 - x0) * t;
            case CLIMB -> t < PULL_END ? x0 + (x1 - x0) * 0.15 * smooth((t - HANG_END) / (PULL_END - HANG_END))
                    : x0 + (x1 - x0) * (0.15 + 0.85 * smooth((t - PULL_END) / (1 - PULL_END)));
            case WALL_CLIMB -> t < WALL_RUN_SHARE ? x0 : x0 + (x1 - x0) * smooth((t - WALL_RUN_SHARE) / (1 - WALL_RUN_SHARE));
        };
    }

    /** Altura de los pies (solo para recorridos guiados de trepar/pared). */
    double feetY() {
        double t = progress();
        double hang = Math.min(feet0, feet1 + bodyHeight * HANG_DEPTH);
        double pulled = feet1 + bodyHeight * PULLED_DEPTH;
        return switch (move) {
            case JUMP, DROP -> NavGraph.jumpFeetY(t, feet0, feet1);
            case CLIMB -> t < HANG_END ? feet0 + (hang - feet0) * easeOut(t / HANG_END)
                    : t < PULL_END ? hang + (pulled - hang) * smooth((t - HANG_END) / (PULL_END - HANG_END))
                    : pulled + (feet1 - pulled) * smooth((t - PULL_END) / (1 - PULL_END));
            case WALL_CLIMB -> t < WALL_RUN_SHARE ? feet0 + (pulled - feet0) * (t / WALL_RUN_SHARE)
                    : pulled + (feet1 - pulled) * smooth((t - WALL_RUN_SHARE) / (1 - WALL_RUN_SHARE));
        };
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double easeOut(double t) {
        t = Math.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t);
    }
}
