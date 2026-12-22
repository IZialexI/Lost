package lost.world;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

import lost.audio.Sound;
import lost.input.Action;
import lost.input.DeviceType;
import lost.level.Level;
import lost.ui.Glyphs;
import lost.ui.MenuPainter;

/**
 * Entrenamiento: una arena sin rondas donde el jugador pide enemigos con el
 * menú de enemigos y salen por el ascensor, de uno en uno. No hay forma de
 * terminarla: se sale por la pausa.
 * <ul>
 *   <li><b>Pedidos</b>: {@link #request} los intercala por tipo y los encola,
 *       hasta un tope de vivos y en cola; lo que no quepa se ignora.</li>
 *   <li><b>Ascensor</b>: con cola y puerta cerrada la abre; tras su animación
 *       saca un enemigo cada poco. Con la cola vacía espera y la cierra.</li>
 *   <li><b>Coop</b>: un abatido vuelve con toda la vida a los 2 s de caer,
 *       si el compañero sigue en pie.</li>
 * </ul>
 */
final class TrainingRules implements GameRules {

    /** Vivos y en cola a la vez: más que no caben en la arena o se amontonan. */
    static final int MAX_ENEMIES = 20;
    /** Segundos desde que se abre la puerta hasta el primer enemigo. */
    private static final double FIRST_SPAWN_DELAY = 0.6;
    /** Segundos entre enemigos mientras quede cola. */
    private static final double SPAWN_INTERVAL = 0.35;
    /** Segundos con la cola vacía antes de cerrar la puerta. */
    private static final double CLOSE_DELAY = 0.8;
    /** Segundos que un abatido espera antes de volver, con toda la vida. */
    private static final double REVIVE_DELAY = 2;
    /** El dron sale de la cabina a esta altura sobre el suelo y sube solo hasta la suya de vuelo. */
    private static final double DRONE_SPAWN_HEIGHT = 60;
    /** Separación entre los sitios de salida del jugador 1 y del 2. */
    private static final double SECOND_PLAYER_OFFSET = 100;

    private final Level level;
    private Elevator elevator;
    /** Pedidos que aún no han salido, intercalados por tipo. */
    private final Deque<Level.EnemyType> queue = new ArrayDeque<>();
    /** Segundos que faltan para lo siguiente: primer enemigo o el que viene. */
    private double spawnTimer;
    /** Segundos con la cola vacía y la puerta abierta. */
    private double idleTimer;
    /** Segundos que el abatido lleva caído; 0 si nadie está esperando. */
    private double downTimer;
    /** El mundo en curso: se guarda en {@link #start} porque {@link #hudText} no lo recibe. */
    private World world;

    TrainingRules(Level level) {
        this.level = level;
    }

    @Override
    public void start(World world) {
        this.world = world;
        elevator = new Elevator(level.elevator().area(), false); // Aquí nadie entra: los enemigos salen.
    }

    /**
     * Añade los pedidos a la cola, intercalando tipos para que la mezcla pedida
     * salga repartida y no en tandas. Entre vivos y en cola no hay más que
     * {@link #MAX_ENEMIES}: lo que no quepa se ignora.
     */
    @Override
    public void request(Map<Level.EnemyType, Integer> counts) {
        int room = MAX_ENEMIES - world.enemies().size() - queue.size();
        int rounds = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        // En cada vuelta, uno de cada tipo al que aún le queden.
        for (int round = 0; round < rounds; round++) {
            for (Level.EnemyType type : Level.EnemyType.values()) {
                if (counts.getOrDefault(type, 0) > round && room > 0) {
                    queue.add(type);
                    room--;
                }
            }
        }
    }

    @Override
    public void update(World world, double dt) {
        elevator.update(dt);
        updateSpawning(world, dt);
        reviveFallen(world, dt);
    }

    /** Abre con cola, saca un enemigo cada {@link #SPAWN_INTERVAL} y, vaciándola, cierra tras una pausa. */
    private void updateSpawning(World world, double dt) {
        if (!queue.isEmpty()) {
            idleTimer = 0;
            if (!elevator.isOpen()) {
                elevator.open();
                world.sounds().play(Sound.ELEVATOR);
                spawnTimer = FIRST_SPAWN_DELAY; // Cuenta desde que se abrió.
                return;
            }
            spawnTimer -= dt;
            if (spawnTimer <= 0) {
                spawnOne(world);
                spawnTimer = SPAWN_INTERVAL;
            }
            return;
        }
        if (elevator.isOpen()) {
            idleTimer += dt;
            if (idleTimer >= CLOSE_DELAY) {
                elevator.close();
                idleTimer = 0;
            }
        }
    }

    /** Saca el siguiente pedido por el centro de la cabina, mirando a la izquierda. */
    private void spawnOne(World world) {
        Level.EnemyType type = queue.poll();
        double floorY = elevator.area().getMaxY(); // Pies en el suelo de la cabina.
        Enemy enemy = switch (type) {
            case LIGHT_GUARD -> new Gunner(elevator.area().getCenterX(), floorY, world.sounds());
            case HEAVY_GUARD -> new Brute(elevator.area().getCenterX(), floorY, world.sounds());
            case NINJA -> new Swordsman(elevator.area().getCenterX(), floorY, world.sounds());
            case DRONE -> new Drone(elevator.area().getCenterX(), floorY - DRONE_SPAWN_HEIGHT, world.sounds());
        };
        enemy.x -= enemy.width / 2; // En los ficheros la x es el centro de los pies; aquí también.
        enemy.facing = -1;
        world.addEnemy(enemy); // Ya nace en combate: nada de sleep().
    }

    /** Un abatido vuelve con toda la vida junto al punto de salida, 2 s después de caer, si el otro sigue en pie. */
    private void reviveFallen(World world, double dt) {
        for (int i = 0; i < world.players().size(); i++) {
            Player fallen = world.players().get(i);
            if (fallen.isAlive()) {
                continue;
            }
            boolean partnerAlive = world.players().stream().anyMatch(p -> p != fallen && p.isAlive());
            if (!partnerAlive) {
                downTimer = 0; // Los dos caídos: ya no cuenta la espera (manda el fin de partida).
                return;
            }
            downTimer += dt;
            if (downTimer >= REVIVE_DELAY) {
                Point2D.Double at = spawnPoint(world, i);
                world.revive(i, at.x, at.y, Player.MAX_HEALTH);
                downTimer = 0;
            }
            return;
        }
        downTimer = 0;
    }

    @Override
    public Point2D.Double spawnPoint(World world, int index) {
        Point2D.Double start = world.level().start();
        return new Point2D.Double(start.x + index * SECOND_PLAYER_OFFSET, start.y);
    }

    @Override
    public String hudText() {
        int alive = world.enemies().size();
        return "Entrenamiento" + (alive == 0 ? "" : " · " + alive + (alive == 1 ? " enemigo" : " enemigos"));
    }

    @Override
    public void renderHud(Graphics2D g, DeviceType device, int width) {
        // Debajo de la placa del modo, arriba a la derecha: botón del menú de enemigos en pastilla legible.
        int pillW = 190;
        int pillH = 38;
        int px = width - pillW - 18;
        int py = 58;
        MenuPainter.chamferPanel(g, px, py, pillW, pillH, 7,
                new java.awt.Color(0x06, 0x09, 0x14, 196), MenuPainter.BORDER_VIOLET);
        Glyphs.drawPrompt(g, Action.ENEMY_MENU, "Enemigos", device, px + 14, py + 6, 26);
    }

    @Override
    public void renderScene(Graphics2D g, double clock) {
        elevator.render(g, clock);
    }

    @Override
    public void collectLights(Lighting lighting, double clock) {
        elevator.collectLights(lighting, clock);
    }
}