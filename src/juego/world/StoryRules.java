package juego.world;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.IdentityHashMap;
import java.util.Map;

import juego.input.PlayerInput;
import juego.level.Level;

/**
 * Historia: una pantalla con sus enemigos colocados a mano, que se juega de
 * un extremo al otro.
 * <ul>
 *   <li><b>Enemigos sin activar</b>: nacen dormidos y despiertan cuando un
 *       jugador entra en su sala o se les acerca (o si les dan). Despierta
 *       uno de una sala y despiertan todos los de ella.</li>
 *   <li><b>Puntos de control</b>: al entrar en el área de control de un
 *       tramo, se guarda. Reintentando se empieza en él, con los enemigos de
 *       ese tramo y los siguientes; los de antes ya no vuelven.</li>
 *   <li><b>Ascensor</b>: se abre al limpiar su tramo; dentro y pulsando
 *       arriba, la pantalla termina.</li>
 *   <li><b>Abatidos</b> (coop): vuelven junto al compañero cuando ningún
 *       enemigo despierto queda en pie.</li>
 * </ul>
 */
final class StoryRules implements GameRules {

    /** Distancia a la que un enemigo sin sala se da cuenta del jugador: algo menos de media pantalla. */
    static final double WAKE_RANGE_X = 560;
    static final double WAKE_RANGE_Y = 320;
    /** Parte de la vida con la que vuelve un abatido. */
    private static final double REVIVE_HEALTH = 0.5;
    /** El jugador 2 entra o vuelve a este lado del 1. */
    private static final double PARTNER_OFFSET = 60;

    private final Level level;
    /** Tramo desde el que se empieza (0, o el del punto de control al reintentar). */
    private final int startSection;
    private int checkpoint;
    /** De dónde salió cada enemigo: su tramo y su sala. */
    private final Map<Enemy, Level.EnemySpawn> spawns = new IdentityHashMap<>();
    private Elevator elevator;
    private boolean complete;

    StoryRules(Level level, int startSection) {
        this.level = level;
        this.startSection = Math.clamp(startSection, 0, Math.max(0, level.sections().size() - 1));
        this.checkpoint = this.startSection;
    }

    @Override
    public void start(World world) {
        for (Level.EnemySpawn spawn : level.enemies()) {
            if (spawn.section() < startSection) {
                continue; // Tramo ya superado antes del punto de control.
            }
            Enemy enemy = switch (spawn.type()) {
                case LIGHT_GUARD -> new Gunner(spawn.x(), spawn.feetY(), world.sounds());
                case HEAVY_GUARD -> new Brute(spawn.x(), spawn.feetY(), world.sounds());
                case NINJA -> new Swordsman(spawn.x(), spawn.feetY(), world.sounds());
            };
            enemy.x -= enemy.width / 2; // En el fichero va el centro de los pies.
            enemy.facing = spawn.facing();
            enemy.sleep();
            if (spawn.type() == Level.EnemyType.LIGHT_GUARD) {
                enemy.keepToLedges(); // El tirador defiende su plataforma: no se tira de ella.
            }
            world.addEnemy(enemy);
            spawns.put(enemy, spawn);
        }
        if (level.elevator() != null) {
            elevator = new Elevator(level.elevator().area());
        }
    }

    @Override
    public void update(World world, double dt) {
        reachCheckpoints(world);
        wakeEnemies(world);
        reviveFallen(world);
        updateElevator(world, dt);
    }

    /** El tramo más avanzado cuya área de control pisa algún jugador vivo pasa a ser el punto de control. */
    private void reachCheckpoints(World world) {
        for (int i = checkpoint + 1; i < level.sections().size(); i++) {
            for (Player player : world.players()) {
                if (player.isAlive() && level.sections().get(i).checkpoint().intersects(player.bounds())) {
                    checkpoint = i;
                    world.popup("PUNTO DE CONTROL", player);
                }
            }
        }
    }

    /**
     * Despierta a los enemigos que se enteran: un jugador en su sala o cerca
     * (los que no tienen sala). Si uno de una sala está despierto (también
     * porque le han dado), despiertan todos los de esa sala.
     */
    private void wakeEnemies(World world) {
        for (Enemy enemy : world.enemies()) {
            if (enemy.isAlert()) {
                continue;
            }
            Level.EnemySpawn spawn = spawns.get(enemy);
            for (Player player : world.players()) {
                if (player.isAlive() && notices(enemy, spawn, player)) {
                    enemy.alert();
                }
            }
        }
        for (Enemy enemy : world.enemies()) {
            Level.EnemySpawn spawn = spawns.get(enemy);
            if (!enemy.isAlert() || spawn == null || spawn.room() < 0) {
                continue;
            }
            for (Enemy mate : world.enemies()) {
                Level.EnemySpawn other = spawns.get(mate);
                if (other != null && other.room() == spawn.room()) {
                    mate.alert();
                }
            }
        }
    }

    private boolean notices(Enemy enemy, Level.EnemySpawn spawn, Player player) {
        if (spawn != null && spawn.room() >= 0) {
            return level.rooms().get(spawn.room()).area().intersects(player.bounds());
        }
        return Math.abs(player.centerX() - enemy.centerX()) < WAKE_RANGE_X
                && Math.abs(player.centerY() - enemy.centerY()) < WAKE_RANGE_Y;
    }

    /** Un abatido vuelve, con media vida, junto al compañero cuando nadie despierto queda en pie. */
    private void reviveFallen(World world) {
        if (world.allPlayersDead()) {
            return;
        }
        for (Enemy enemy : world.enemies()) {
            if (enemy.isAlert()) {
                return; // Aún le persiguen.
            }
        }
        for (int i = 0; i < world.players().size(); i++) {
            if (!world.players().get(i).isAlive()) {
                Point2D.Double at = spawnPoint(world, i);
                world.revive(i, at.x, at.y, Player.MAX_HEALTH * REVIVE_HEALTH);
            }
        }
    }

    /** El ascensor se abre al limpiar su tramo y, dentro, arriba termina la pantalla. */
    private void updateElevator(World world, double dt) {
        if (elevator == null) {
            return;
        }
        elevator.update(dt);
        if (!elevator.isOpen() && isSectionClear(world, level.elevator().section())) {
            elevator.open();
            world.announce("ASCENSOR ACTIVO");
        }
        if (!elevator.isOpen()) {
            return;
        }
        for (int i = 0; i < world.players().size(); i++) {
            Player player = world.players().get(i);
            PlayerInput input = world.inputOf(i);
            if (player.isAlive() && player.onGround && input != null && elevator.contains(player)
                    && input.moveY() < -Elevator.UP_THRESHOLD) {
                complete = true;
            }
        }
    }

    /** ¿No queda en pie ningún enemigo de ese tramo? */
    boolean isSectionClear(World world, int section) {
        for (Enemy enemy : world.enemies()) {
            Level.EnemySpawn spawn = spawns.get(enemy);
            if (enemy.isAlive() && spawn != null && spawn.section() == section) {
                return false;
            }
        }
        return true;
    }

    /**
     * Junto a un compañero vivo, por detrás de él (el 2 al entrar, o
     * cualquiera al revivir); si no hay nadie, en el último punto de control.
     */
    @Override
    public Point2D.Double spawnPoint(World world, int index) {
        for (int i = 0; i < world.players().size(); i++) {
            Player partner = world.players().get(i);
            if (i != index && partner.isAlive()) {
                return new Point2D.Double(partner.centerX() - partner.facing * PARTNER_OFFSET, partner.y + partner.height);
            }
        }
        if (checkpoint == 0 || level.sections().isEmpty()) {
            return level.start();
        }
        return level.sections().get(checkpoint).respawn();
    }

    @Override
    public void renderScene(Graphics2D g, double clock) {
        if (elevator != null) {
            elevator.render(g, clock);
        }
    }

    @Override
    public void collectLights(Lighting lighting, double clock) {
        if (elevator != null) {
            elevator.collectLights(lighting, clock);
        }
    }

    @Override
    public String hudText() {
        if (level.sections().isEmpty()) {
            return level.name();
        }
        return level.name() + " · " + level.sections().get(checkpoint).name().replace('_', ' ');
    }

    @Override
    public boolean isComplete() {
        return complete;
    }

    @Override
    public int checkpoint() {
        return checkpoint;
    }

    /** El ascensor, o {@code null} si la pantalla no tiene. */
    Elevator elevator() {
        return elevator;
    }
}
