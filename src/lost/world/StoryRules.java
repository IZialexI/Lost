package lost.world;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lost.audio.Sound;
import lost.input.PlayerInput;
import lost.level.Level;

/**
 * Historia: una pantalla con sus enemigos colocados a mano, que se juega de
 * un extremo al otro.
 * <ul>
 *   <li><b>Sigilo</b>: los enemigos nacen sin activar (quietos o de ronda) y
 *       entran en combate si ven a un jugador (con un aviso de 0,25, 0,5 o 1 s
 *       según el tipo) o si les dan sin matarlos; el que entra avisa a los que
 *       tiene muy cerca. Sin activar mueren de un golpe. Todos hacen una ronda
 *       (la del nivel o una automática), y Eclipse puede esconderse o rematarlos
 *       en silencio.</li>
 *   <li><b>Puntos de control</b>: al entrar en el área de control de un
 *       tramo, se guarda. Reintentando se empieza en él, con los enemigos de
 *       ese tramo y los siguientes; los de antes ya no vuelven.</li>
 *   <li><b>Ascensor</b>: se abre al limpiar su tramo; dentro y pulsando
 *       arriba, la pantalla termina.</li>
 *   <li><b>Oleadas</b>: en un tramo con varias, cada una llega, ya en
 *       combate, al caer la anterior.</li>
 *   <li><b>Salida</b> al aire libre: se abre al limpiar su tramo y entrar en
 *       ella lanza la {@link EscapeCutscene cinemática final}; al acabar (o
 *       saltarla), la pantalla termina.</li>
 *   <li><b>Abatidos</b> (coop): vuelven junto al compañero cuando ningún
 *       enemigo despierto queda en pie.</li>
 * </ul>
 */
final class StoryRules implements GameRules {

    /** «Muy cerca»: a esta distancia (entre centros) el que entra en combate avisa a los demás. */
    static final double ALARM_RANGE = 300;
    /** Parte de la vida con la que vuelve un abatido. */
    private static final double REVIVE_HEALTH = 0.5;
    /** Quien está en combate «ve esconderse» a un jugador hasta esta distancia (con línea de visión). */
    static final double HIDE_WITNESS_RANGE = 800;
    /** Esperando fuera de un escondite: a 120, 140 y 160 px de él, por turnos. */
    static final double STAKEOUT_MIN = 120;
    private static final double STAKEOUT_STEP = 20;
    private static final int STAKEOUT_SLOTS = 3;
    /** Bajo un conducto, con varias salidas, se ponen así de cerca de la suya. */
    static final double DUCT_STAKEOUT_MIN = 60;
    /** Ronda automática: alcance a cada lado, margen contra bordes y paredes, y recorrido mínimo. */
    static final double AUTO_PATROL_RANGE = 240;
    static final double AUTO_PATROL_MARGIN = 20;
    static final double AUTO_PATROL_MIN = 60;
    private static final double AUTO_PATROL_STEP = 8;
    /** Lo máximo que dura la protección de la reaparición, quieto. */
    static final double RESPAWN_GRACE = 6;
    /** Lo que se puede mover (px) sin perder la protección: un respiro, no una carrera. */
    private static final double RESPAWN_MOVE = 48;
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
    /**
     * Quien acaba de reaparecer en un punto de control: nadie lo ve hasta que se mueva, ataque, reciba daño o pasen
     * {@link #RESPAWN_GRACE} segundos. Los puntos de control caen en mitad de las salas y, sin esto, quien patrulla
     * o mira hacia allí lo ve nada más cargar y todos entran en combate antes de que el jugador pueda hacer nada.
     */
    private final Map<Player, Protection> protections = new IdentityHashMap<>();
    private Elevator elevator;
    private RooftopExit exit;
    /** Los de las oleadas que aún no han llegado, en el orden del fichero. */
    private final List<Level.EnemySpawn> reinforcements = new ArrayList<>();
    private EscapeCutscene cutscene;
    private boolean complete;

    StoryRules(Level level, int startSection) {
        this.level = level;
        this.startSection = Math.clamp(startSection, 0, Math.max(0, level.sections().size() - 1));
        this.checkpoint = this.startSection;
    }

    @Override
    public void start(World world) {
        int patrolled = 0;
        for (Level.EnemySpawn spawn : level.enemies()) {
            if (spawn.section() < startSection) {
                continue; // Tramo ya superado antes del punto de control.
            }
            if (spawn.wave() > 1) {
                reinforcements.add(spawn);
                continue;
            }
            Enemy enemy = place(world, spawn);
            enemy.sleep();
            if (spawn.patrols()) {
                enemy.patrol(spawn.patrolLeft(), spawn.patrolRight());
            } else if (!spawn.still()) {
                autoPatrol(world, enemy, patrolled++);
            }
        }
        if (startSection > 0) {
            for (Player player : world.players()) {
                protections.put(player, new Protection(player));
            }
        }
        if (level.exit() != null) {
            exit = new RooftopExit(level.exit().area());
        }
        if (level.elevator() != null) {
            elevator = new Elevator(level.elevator().area());
        }
    }

    /**
     * Ronda automática del que no tiene {@code patrulla} en el nivel ni es {@code quieto}: hasta
     * {@link #AUTO_PATROL_RANGE} px a cada lado de donde nace, sin salirse de lo que pisa ni atravesar nada, con
     * {@link #AUTO_PATROL_MARGIN} px de margen contra bordes y paredes. Si no llega a {@link #AUTO_PATROL_MIN} px de
     * recorrido se queda en su sitio, pero se gira cada 2-3 s. Cada ronda empieza a destiempo (la {@code index}-ésima).
     */
    private void autoPatrol(World world, Enemy enemy, int index) {
        // Lo que vuela no sigue el suelo que tiene debajo: solo lo frenan los sólidos de su altura.
        NavGraph.Surface surface = enemy.isFlying() ? null
                : world.navGraph().under(enemy.centerX(), enemy.y + enemy.height, enemy.width / 2);
        double left = enemy.centerX();
        double right = enemy.centerX();
        if (surface != null || enemy.isFlying()) {
            left = freeEnd(world, enemy, surface, -1);
            right = freeEnd(world, enemy, surface, 1);
        }
        if (right - left < AUTO_PATROL_MIN) {
            enemy.lookAround(2 + (index % 5) * 0.25, 2 + (index % 3) * 0.5);
        } else {
            enemy.patrol(left, right, (index % 6) * 0.5);
        }
    }

    /** Hasta dónde llega el centro del enemigo andando hacia ese lado, ya con el margen (o a {@link #AUTO_PATROL_RANGE}). */
    private static double freeEnd(World world, Enemy enemy, NavGraph.Surface surface, int dir) {
        double from = enemy.centerX();
        double feet = enemy.y + enemy.height;
        double edge = surface == null ? dir * Double.MAX_VALUE : dir > 0 ? surface.right() : surface.left();
        double reached = from;
        boolean blocked = false;
        for (double d = AUTO_PATROL_STEP; d <= enemy.autoPatrolRange(); d += AUTO_PATROL_STEP) {
            double x = from + dir * d;
            java.awt.geom.Rectangle2D.Double body = new java.awt.geom.Rectangle2D.Double(
                    x - enemy.width / 2, feet - enemy.height, enemy.width, enemy.height - 2);
            if (dir * (edge - x) < 0 || world.collidesWithSolid(body)) {
                blocked = true;
                break;
            }
            reached = x;
        }
        double end = blocked ? reached - dir * AUTO_PATROL_MARGIN : reached;
        return dir * (end - from) < 0 ? from : end;
    }

    /** Crea ese enemigo en su sitio, ya en combate, y lo mete en el mundo. */
    private Enemy place(World world, Level.EnemySpawn spawn) {
        Enemy enemy = switch (spawn.type()) {
            case LIGHT_GUARD -> new Gunner(spawn.x(), spawn.feetY(), world.sounds());
            case HEAVY_GUARD -> new Brute(spawn.x(), spawn.feetY(), world.sounds());
            case NINJA -> new Swordsman(spawn.x(), spawn.feetY(), world.sounds());
            case DRONE -> new Drone(spawn.x(), spawn.feetY(), world.sounds()); // Aquí la y es la altura de su centro.
        };
        enemy.x -= enemy.width / 2; // En el fichero va el centro de los pies.
        enemy.facing = spawn.facing();
        if (spawn.type() == Level.EnemyType.LIGHT_GUARD) {
            enemy.keepToLedges(); // El tirador defiende su plataforma: no se tira de ella.
        }
        enemy.rememberHome(spawn.x(), spawn.feetY());
        world.addEnemy(enemy);
        spawns.put(enemy, spawn);
        return enemy;
    }

    @Override
    public void update(World world, double dt) {
        if (cutscene != null) {
            cutscene.update(dt);
            complete = cutscene.isFinished();
            return;
        }
        reachCheckpoints(world);
        updateProtections(dt);
        wakeEnemies(world);
        bringReinforcements(world);
        reviveFallen(world);
        updateElevator(world, dt);
        updateExit(world);
    }

    /** Caída una oleada entera, llega la siguiente de ese tramo, si la hay. */
    private void bringReinforcements(World world) {
        if (reinforcements.isEmpty()) {
            return;
        }
        Level.EnemySpawn next = reinforcements.getFirst();
        if (countStanding(world, next.section()) > 0) {
            return;
        }
        for (Level.EnemySpawn spawn : List.copyOf(reinforcements)) {
            if (spawn.section() == next.section() && spawn.wave() == next.wave()) {
                place(world, spawn);
                reinforcements.remove(spawn);
            }
        }
        world.announce("REFUERZOS");
    }

    /**
     * La salida se abre al limpiar su tramo y, al entrar un jugador, empieza la
     * cinemática. Es el único punto de enganche: un combate que tenga que ir
     * justo antes (el jefe) se pone en el nivel, en un tramo con la salida
     * detrás, y esto no cambia.
     */
    private void updateExit(World world) {
        if (exit == null) {
            return;
        }
        if (!exit.isOpen() && isSectionClear(world, level.exit().section())) {
            exit.open();
            world.announce("HELIPUERTO DESPEJADO");
        }
        if (!exit.isOpen()) {
            return;
        }
        for (Player player : world.players()) {
            if (player.isAlive() && exit.contains(player)) {
                cutscene = world.createEscape(exit.area());
                return;
            }
        }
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
                if (player.isAlive() && enemy.sees(world, player)) { // sees() ya cuenta la protección (isConcealed).
                    enemy.notice();
                }
            }
        }
        for (Enemy enemy : world.enemies()) {
            if (!enemy.isAlert() || !fighting.add(enemy)) {
                continue; // Sin activar, o ya avisó (o le avisaron) antes.
            }
            raiseAlarm(world, enemy);
        }
    }

    /** Avisa a los de su sala que no están en combate y tiene a {@link #ALARM_RANGE} o menos: entran a la vez. */
    private void raiseAlarm(World world, Enemy source) {
        Level.EnemySpawn spawn = spawns.get(source);
        for (Enemy mate : world.enemies()) {
            Level.EnemySpawn other = spawns.get(mate);
            if (mate != source && mate.isAlive() && !mate.isAlert() && spawn != null && other != null && other.room() == spawn.room()
                    && mate.distanceTo(source) <= ALARM_RANGE) {
                mate.alert();
                fighting.add(mate);
            }
        }
    }

    /**
     * Eclipse se mete en un escondite o en un conducto. <b>Si alguien la ve</b> (un enemigo en combate con línea de visión hacia ella, o
     * uno sin activar que la tiene en su cono), ese y los que avise esperan fuera a que salga. <b>Si nadie la ve</b>,
     * los que la perseguían (los que no tienen a otro jugador a la vista) pierden el rastro: van al último sitio donde
     * la vieron, buscan unos 3 s y vuelven a patrullar, otra vez sin activar.
     */
    @Override
    public void playerHid(World world, Player player, List<Point2D.Double> exits) {
        List<Enemy> witnesses = new ArrayList<>();
        for (Enemy enemy : world.enemies()) {
            if (!enemy.isAlive() || enemy.isThrown()) {
                continue;
            }
            boolean sees = enemy.isAlert()
                    ? enemy.distanceTo(player) <= HIDE_WITNESS_RANGE && world.lineOfSight(enemy.centerX(), enemy.centerY(), player.centerX(), player.centerY())
                    : enemy.sees(world, player);
            if (sees) {
                witnesses.add(enemy);
            }
        }
        if (witnesses.isEmpty()) {
            boolean someoneElse = false;
            for (Player other : world.players()) {
                someoneElse |= other != player && other.isAlive() && !other.isOutOfReach();
            }
            if (!someoneElse) {
                for (Enemy enemy : world.enemies()) {
                    if (enemy.isAlert() && enemy.isAlive()) {
                        enemy.loseTrack(exits.getFirst().x, exits.getFirst().y);
                        fighting.remove(enemy); // Si vuelve a verla, podrá avisar otra vez.
                    }
                }
            }
            return;
        }
        // La ven: ellos y los que avisan entran en combate y esperan fuera (cada uno a su distancia, para no taparle la salida).
        for (Enemy witness : witnesses) {
            if (!witness.isAlert()) {
                witness.alert();
            }
            if (fighting.add(witness)) {
                raiseAlarm(world, witness);
            }
        }
        stakeExits(world, player, exits);
    }

    /**
     * Los que están en combate se reparten por las salidas (cada uno a la más cercana que no esté ya llena) y, en cada
     * lado de cada una, se ponen a 120, 140 y 160 px. Con un solo sitio (un escondite) es lo de siempre; con varias
     * salidas (un conducto) se acercan más, a mirar cada una.
     */
    private void stakeExits(World world, Player player, List<Point2D.Double> exits) {
        List<Enemy> waiting = world.enemies().stream().filter(e -> e.isAlert() && e.isAlive()).toList();
        int full = (waiting.size() + exits.size() - 1) / exits.size();
        int[] taken = new int[exits.size()];
        int[][] onSide = new int[exits.size()][2];
        double near = exits.size() == 1 ? STAKEOUT_MIN : DUCT_STAKEOUT_MIN;
        for (Enemy enemy : waiting) {
            int best = -1;
            double bestCost = Double.MAX_VALUE;
            for (int i = 0; i < exits.size(); i++) {
                double cost = Math.hypot(exits.get(i).x - enemy.centerX(), exits.get(i).y - enemy.y - enemy.height);
                if (taken[i] < full && cost < bestCost) {
                    best = i;
                    bestCost = cost;
                }
            }
            Point2D.Double exit = exits.get(best);
            taken[best]++;
            int side = enemy.centerX() >= exit.x ? 1 : 0;
            double distance = near + (onSide[best][side]++ % STAKEOUT_SLOTS) * STAKEOUT_STEP;
            enemy.stakeOut(player, exit.x, exit.y, distance);
        }
    }

    @Override
    public void loudKill(World world, Enemy victim) {
        fighting.add(victim);
        raiseAlarm(world, victim);
    }

    @Override
    public boolean isConcealed(Player player) {
        return protections.containsKey(player);
    }

    /** Quita la protección de quien ya se ha movido, ha hecho daño o recibido, o ha esperado demasiado. */
    private void updateProtections(double dt) {
        protections.values().removeIf(protection -> protection.ended(dt));
    }

    /** La protección de un jugador recién reaparecido: dónde estaba, cuánta vida tenía y cuánto le queda. */
    private static final class Protection {
        private final Player player;
        private final double x;
        private final double y;
        private final double health;
        private double left = RESPAWN_GRACE;

        Protection(Player player) {
            this.player = player;
            this.x = player.centerX();
            this.y = player.y;
            this.health = player.getHealth();
        }

        boolean ended(double dt) {
            left -= dt;
            return left <= 0 || Math.abs(player.centerX() - x) > RESPAWN_MOVE || Math.abs(player.y - y) > RESPAWN_MOVE
                    || player.getHealth() < health || player.attackHitbox() != null || player.isDashing();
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
            world.sounds().play(Sound.ELEVATOR);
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

    /** ¿No queda en pie ningún enemigo de ese tramo, ni ninguna oleada por llegar? */
    boolean isSectionClear(World world, int section) {
        return countStanding(world, section) == 0
                && reinforcements.stream().noneMatch(spawn -> spawn.section() == section);
    }

    private int countStanding(World world, int section) {
        int standing = 0;
        for (Enemy enemy : world.enemies()) {
            Level.EnemySpawn spawn = spawns.get(enemy);
            if (enemy.isAlive() && spawn != null && spawn.section() == section) {
                standing++;
            }
        }
        return standing;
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
        if (cutscene != null) {
            cutscene.renderScene(g);
        } else if (exit != null) {
            exit.render(g, clock);
        }
    }

    @Override
    public void collectLights(Lighting lighting, double clock) {
        if (elevator != null) {
            elevator.collectLights(lighting, clock);
        }
        if (cutscene != null) {
            cutscene.collectLights(lighting);
        } else if (exit != null) {
            exit.collectLights(lighting, clock);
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
    public EscapeCutscene cutscene() {
        return cutscene;
    }

    @Override
    public boolean isComplete() {
        return complete;
    }

    @Override
    public int checkpoint() {
        return checkpoint;
    }

    /** La salida al aire libre, o {@code null} si la pantalla no tiene. */
    RooftopExit exit() {
        return exit;
    }

    /** El ascensor, o {@code null} si la pantalla no tiene. */
    Elevator elevator() {
        return elevator;
    }
}
