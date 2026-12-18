package juego.world;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import juego.input.PlayerInput;
import juego.level.Level;

/**
 * Historia: una pantalla con sus enemigos colocados a mano, que se juega de
 * un extremo al otro.
 * <ul>
 *   <li><b>Sigilo</b>: los enemigos nacen sin activar (quietos o de ronda) y
 *       entran en combate si ven a un jugador (con un aviso de 0,35 s) o si
 *       les dan sin matarlos; el que entra avisa a los que tiene muy cerca.
 *       Sin activar mueren de un golpe.</li>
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

    /** «Muy cerca»: a esta distancia (entre centros) el que entra en combate avisa a los demás. */
    static final double ALARM_RANGE = 300;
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
    /** Los que ya están en combate y han tenido su ocasión de avisar. */
    private final Set<Enemy> fighting = Collections.newSetFromMap(new IdentityHashMap<>());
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
            if (spawn.patrols()) {
                enemy.patrol(spawn.patrolLeft(), spawn.patrolRight());
            }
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
     * Sigilo: el enemigo sin activar que ve a un jugador empieza a darse cuenta
     * (en {@link Enemy#NOTICE_TIME} entra en combate) y el que entra en combate,
     * por lo que sea, avisa a los que tiene muy cerca en su misma sala (o, sin
     * sala, a los que tampoco la tienen), que entran a la vez. Los avisados no
     * avisan a su vez: el aviso no recorre la planta entera.
     */
    private void wakeEnemies(World world) {
        for (Enemy enemy : world.enemies()) {
            if (enemy.isAlert() || enemy.isNoticing()) {
                continue;
            }
            for (Player player : world.players()) {
                if (player.isAlive() && enemy.sees(world, player)) {
                    enemy.notice();
                }
            }
        }
        for (Enemy enemy : world.enemies()) {
            if (!enemy.isAlert() || !fighting.add(enemy)) {
                continue; // Sin activar, o ya avisó (o le avisaron) antes.
            }
            Level.EnemySpawn spawn = spawns.get(enemy);
            for (Enemy mate : world.enemies()) {
                Level.EnemySpawn other = spawns.get(mate);
                if (!mate.isAlert() && spawn != null && other != null && other.room() == spawn.room()
                        && mate.distanceTo(enemy) <= ALARM_RANGE) {
                    mate.alert();
                    fighting.add(mate);
                }
            }
        }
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
