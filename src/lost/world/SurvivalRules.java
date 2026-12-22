package lost.world;

import java.awt.geom.Point2D;

/**
 * Supervivencia por rondas: cada ronda lanza una oleada (la 1 es un guardia
 * pesado y un guardia ligero; cada ronda siguiente añade un enemigo más,
 * hasta un tope) y, cuando todos caen, pasa una corta pasada antes de la
 * siguiente. Los abatidos vuelven al empezar la ronda.
 */
final class SurvivalRules implements GameRules {

    /** Pasada corta entre la ronda que cae y la siguiente. */
    private static final double WAVE_BREAK = 1.5;
    /** Tope de enemigos por oleada: más que no caben o se amontonan. */
    private static final int MAX_ENEMIES_PER_ROUND = 8;
    /** Parte de la vida con la que vuelve un abatido. */
    private static final double REVIVE_HEALTH = 0.5;
    /** Separación entre los sitios de salida del jugador 1 y del 2. */
    private static final double SECOND_PLAYER_OFFSET = 100;
    /** Los enemigos salen en la parte derecha de la arena, entre estas fracciones del ancho y el margen. */
    private static final double SPAWN_FROM = 0.4;
    private static final double SPAWN_RIGHT_MARGIN = 140;

    /** Ronda en curso (empieza en 1) y cuenta atrás de la pasada entre rondas. */
    private int round = 1;
    private double waveTimer;

    @Override
    public void start(World world) {
        spawnEnemies(world);
        world.announce("RONDA " + round);
    }

    /**
     * Avanza las rondas: mientras quede algún enemigo no pasa nada; con la
     * oleada caída, cuenta una pasada corta y lanza la siguiente.
     */
    @Override
    public void update(World world, double dt) {
        if (!world.enemies().isEmpty() || world.allPlayersDead()) {
            return; // Con todos caídos no cuenta ninguna ronda más.
        }
        waveTimer += dt;
        if (waveTimer >= WAVE_BREAK) {
            round++;
            reviveFallen(world);
            spawnEnemies(world);
            world.announce("RONDA " + round);
        }
    }

    /** Los abatidos vuelven al empezar la ronda, como recién llegados pero con media vida: barras vacías. */
    private void reviveFallen(World world) {
        for (int i = 0; i < world.players().size(); i++) {
            if (!world.players().get(i).isAlive()) {
                Point2D.Double at = spawnPoint(world, i);
                world.revive(i, at.x, at.y, Player.MAX_HEALTH * REVIVE_HEALTH);
            }
        }
    }

    /**
     * Lanza la oleada de la ronda actual: 1 pesado + 1 ligero en la 1 y un
     * enemigo más por ronda (mezcla de tipos; desde la 2, uno de cada tres es
     * ninja), hasta el tope. Se reparten por la derecha de la arena para no
     * aparecer encima del jugador.
     */
    private void spawnEnemies(World world) {
        world.enemies().clear();
        int count = Math.min(round + 1, MAX_ENEMIES_PER_ROUND);
        double floorY = world.level().start().y;
        double left = world.level().width() * SPAWN_FROM;
        double right = world.level().width() - SPAWN_RIGHT_MARGIN;
        for (int i = 0; i < count; i++) {
            double x = count == 1 ? right : left + (right - left) * i / (count - 1);
            // Alternando tipos: la ronda 1 queda como 1 pesado + 1 ligero.
            Enemy enemy;
            if (round >= 2 && i % 3 == 2) {
                enemy = new Swordsman(x, floorY, world.sounds()); // Desde la ronda 2, uno de cada tres.
            } else {
                enemy = i % 2 == 0 ? new Brute(x, floorY, world.sounds()) : new Gunner(x, floorY, world.sounds());
            }
            world.addEnemy(enemy);
        }
        waveTimer = 0;
    }

    @Override
    public Point2D.Double spawnPoint(World world, int index) {
        Point2D.Double start = world.level().start();
        return new Point2D.Double(start.x + index * SECOND_PLAYER_OFFSET, start.y);
    }

    @Override
    public String hudText() {
        return "Ronda " + round;
    }

    @Override
    public int round() {
        return round;
    }
}
