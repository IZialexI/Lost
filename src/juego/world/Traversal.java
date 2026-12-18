package juego.world;

/**
 * Un movimiento de un enemigo de una cara del nivel a otra que no es andar:
 * subir un borde (o escalar una pared) o saltar un hueco. Va por un camino
 * fijo, sin física, para que salga siempre igual y no se quede enganchado en
 * una esquina; mientras dura, el enemigo no piensa ni ataca.
 * <p>
 * Subir un borde tiene tres partes: salta hasta colgarse del borde, se aúpa y
 * pasa por encima. Escalar una pared cambia el salto por correr pared arriba.
 */
final class Traversal {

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

    private final NavGraph.Move move;
    private final double x0;
    private final double feet0;
    private final double x1;
    private final double feet1;
    private final double bodyHeight;
    private final double duration;
    private final int side;
    private double time;

    /**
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
    }

    void advance(double dt) {
        time += dt;
    }

    boolean isDone() {
        return time >= duration;
    }

    /** De 0 a 1. */
    double progress() {
        return Math.min(1, time / duration);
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

    /** Centro de los pies, en x. */
    double feetX() {
        double t = progress();
        return switch (move) {
            case JUMP, DROP -> x0 + (x1 - x0) * t;
            case CLIMB -> t < PULL_END ? x0 + (x1 - x0) * 0.15 * smooth((t - HANG_END) / (PULL_END - HANG_END))
                    : x0 + (x1 - x0) * (0.15 + 0.85 * smooth((t - PULL_END) / (1 - PULL_END)));
            case WALL_CLIMB -> t < WALL_RUN_SHARE ? x0 : x0 + (x1 - x0) * smooth((t - WALL_RUN_SHARE) / (1 - WALL_RUN_SHARE));
        };
    }

    /** Altura de los pies. */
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
