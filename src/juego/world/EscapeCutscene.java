package juego.world;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import juego.audio.Sound;
import juego.input.Action;
import juego.input.DeviceType;
import juego.input.PlayerInput;
import juego.sprite.Animation;
import juego.sprite.Sprite;
import juego.ui.Glyphs;

/**
 * La cinemática final de la demo, hecha con el propio motor: en la azotea,
 * con las llaves en la mano, Eclipse llama al transporte aéreo blindado;
 * llegan guardias y ninjas por todos lados, el transporte baja, ella salta
 * dentro bajo los disparos y se aleja sobre la ciudad con el eclipse detrás.
 * <p>
 * <b>Todo depende de un único reloj</b> ({@link #time}): cada plano empieza en
 * su segundo y al final se acaba, pase lo que pase con la física. Lo único que
 * se simula de verdad es a los jugadores, que se mueven con una entrada
 * escrita ({@link Script}); si alguno no llegara a subir a tiempo, sube igual.
 * Los enemigos son figurantes ({@link Extra}) y las balas no hieren: aquí no
 * se puede perder.
 * <p>
 * Empieza y acaba en negro: así el combate de antes desaparece y cada uno se
 * coloca en su marca sin que se vea el salto. Lo que pase antes (algún día,
 * el jefe) no le importa: {@link StoryRules} solo tiene que crearla.
 */
final class EscapeCutscene {

    // El guion, en segundos desde que se quita el control.
    private static final double STAGE = 0.4;
    private static final double KEYS_IN = 2.3;
    private static final double KEYS_PRESS = 3.6;
    private static final double KEYS_OUT = 4.9;
    private static final double AMBUSH = 5.0;
    private static final double LOOK_BACK = 7.4;
    private static final double SHIP_COMES = 8;
    private static final double SHIP_HOVERS = 10.8;
    private static final double FIRE = 10.6;
    private static final double RUN = 11.3;
    /** Para entonces están dentro todos, hayan llegado saltando o no. */
    private static final double ABOARD = 13;
    private static final double TAKE_OFF = 13.3;
    private static final double CITY = 15.9;
    private static final double FADE_OUT = 21;
    /** Lo que dura entera si no se salta. */
    static final double DURATION = 22;

    /** No se puede saltar hasta aquí: quien llega a la salida machacando el salto no se la pierde sin querer. */
    static final double SKIP_GUARD = 0.8;
    private static final double SKIP_FADE = 0.3;
    private static final double FADE = 0.4;
    /** El jugador 2 va detrás y sale algo después. */
    private static final double PARTNER_GAP = 80;
    private static final double PARTNER_DELAY = 0.45;

    private static final int BAR_HEIGHT = 84;
    /** La marca, algo a la izquierda del centro de la salida: deja carrera hasta el transporte. */
    private static final double MARK_OFFSET = -70;
    private static final double SHIP_OFFSET = 300;
    /** El vientre del transporte flota a esta altura sobre el suelo. */
    private static final double HOVER = 30;
    private static final double BULLET_SPEED = 1150;
    private static final double SHOT_INTERVAL = 0.09;
    private static final double GRAVITY = 2200;

    private static final Color LASER_ALARM = new Color(255, 40, 60);

    /** Los enemigos que salen. Son dibujo: ni piensan ni hieren. */
    private enum Kind {
        LIGHT("tirador", 62, 150), HEAVY("bruto", 72, 130), NINJA("espadachin", 70, 330);

        final Animation idle;
        final Animation walk;
        final Animation jump;
        final double walkCycle;
        final double speed;

        Kind(String folder, double walkCycle, double speed) {
            idle = Animation.load(folder + "/quieto");
            walk = Animation.load(folder + "/andar");
            jump = Animation.load(folder + "/saltar");
            this.walkCycle = walkCycle;
            this.speed = speed;
        }
    }

    private static final Animation AIM = Animation.load("tirador/apuntar");
    private static final Animation SHOOT = Animation.load("tirador/disparar");

    /** Cómo entra un figurante: andando, cayendo desde arriba o encaramándose por el borde. */
    private enum Entry { WALK, DROP, VAULT }

    /** Un figurante: su sitio y su dibujo salen del reloj, sin estado. */
    private final class Extra {
        private final Kind kind;
        private final Entry entry;
        private final double enter;
        private final double fromX;
        private final double toX;

        Extra(Kind kind, Entry entry, double enter, double fromX, double toX) {
            this.kind = kind;
            this.entry = entry;
            this.enter = enter;
            this.fromX = fromX;
            this.toX = toX;
        }

        /** Segundos que tarda en caer o en pasar el borde. */
        private double airTime() {
            return switch (entry) {
                case WALK -> 0;
                case DROP -> Math.sqrt(2 * 640 / GRAVITY);
                case VAULT -> 0.6;
            };
        }

        double x() {
            double t = time - enter;
            if (entry == Entry.VAULT) {
                return fromX + (toX - fromX) * Math.clamp(t / airTime(), 0, 1);
            }
            double walked = Math.max(0, t - airTime()) * kind.speed * 1.6; // Vienen con prisa.
            double x = fromX + Math.signum(toX - fromX) * Math.min(Math.abs(toX - fromX), walked);
            if (kind != Kind.LIGHT && time > RUN) {
                // Los de cuerpo a cuerpo van a por ella cuando echa a correr, y no llegan.
                double side = Math.signum(shipX - toX);
                x += side * Math.min((time - RUN) * kind.speed, Math.max(0, Math.abs(shipX - toX) - 190));
            }
            return x;
        }

        double feetY() {
            double t = time - enter;
            return switch (entry) {
                case WALK -> floor;
                case DROP -> floor - 640 + Math.min(640, GRAVITY * t * t / 2);
                case VAULT -> {
                    double u = Math.clamp(t / airTime(), 0, 1);
                    yield floor + 170 * (1 - u) - 4 * 110 * u * (1 - u); // Sale de detrás del borde y cae encima.
                }
            };
        }

        boolean isHere() {
            return time >= enter;
        }

        private boolean inAir() {
            return time - enter < airTime();
        }

        private boolean isWalking() {
            return Math.abs(x() - xAt(time - 0.05)) > 1;
        }

        private double xAt(double when) {
            double now = time;
            time = when;
            double x = x();
            time = now;
            return x;
        }

        void render(Graphics2D g) {
            int facing = shipX > x() ? 1 : -1;
            BufferedImage frame;
            if (inAir()) {
                frame = kind.jump.during((time - enter) / airTime());
            } else if (isWalking()) {
                frame = kind.walk.travel(x() * facing, kind.walkCycle);
            } else if (kind == Kind.LIGHT) {
                frame = time > FIRE && time < CITY ? SHOOT.loop(time + enter, 11) : AIM.during((time - enter - 1) * 2);
            } else {
                frame = kind.idle.loop(time + enter, 5);
            }
            Sprite.draw(g, frame, x(), feetY(), facing, null);
        }
    }

    /** La entrada de un jugador durante la escena: solo lo que el guion le manda. */
    private static final class Script implements PlayerInput {
        private double moveX;
        private final Set<Action> down = EnumSet.noneOf(Action.class);
        private final Set<Action> pressed = EnumSet.noneOf(Action.class);
        private boolean dashed;
        private boolean jumped;

        @Override
        public boolean isDown(Action action) {
            return down.contains(action);
        }

        @Override
        public boolean wasPressed(Action action) {
            return pressed.contains(action);
        }

        @Override
        public double stickX() {
            return moveX;
        }

        private void press(Action action) {
            down.add(action);
            pressed.add(action);
        }
    }

    private final World world;
    private final int width;
    private final int height;
    /** La marca de Eclipse y el suelo de la azotea. */
    private final double mark;
    private final double floor;
    /** Centro del transporte parado, donde hay que llegar. */
    private final double shipX;
    private final Rain rain;
    private final List<Extra> extras = new ArrayList<>();
    private final List<Bullet> bullets = new ArrayList<>();
    private final List<Script> scripts = new ArrayList<>();
    private final boolean[] aboard = new boolean[2];
    private final Random random = new Random(1812); // Con semilla: la escena es siempre la misma.

    private final BufferedImage ship = Scenery.image("cine_transporte");
    private final BufferedImage shipOpen = Scenery.image("cine_transporte_abierto");
    private final BufferedImage shipLeaning = Scenery.image("cine_transporte_inclinado");
    private final BufferedImage shipFar = Scenery.image("cine_transporte_lejos");
    private final BufferedImage shipFarther = Scenery.image("cine_transporte_mas_lejos");
    private final BufferedImage keys = Scenery.image("cine_llaves");
    private final BufferedImage keysLit = Scenery.image("cine_llaves_luz");
    private final BufferedImage city = Scenery.image("lejano_cima");

    private double time;
    private boolean staged;
    private double nextShot = FIRE;
    private double nextDust;
    /** Segundo en que se pidió saltarla; infinito si no. */
    private double skippedAt = Double.POSITIVE_INFINITY;

    /**
     * @param exit zona de la salida: Eclipse se coloca en ella y el transporte baja a su derecha.
     */
    EscapeCutscene(World world, Rectangle2D.Double exit, int width, int height) {
        this.world = world;
        this.width = width;
        this.height = height;
        this.mark = exit.getCenterX() + MARK_OFFSET;
        this.floor = exit.getMaxY();
        this.shipX = mark + SHIP_OFFSET;
        this.rain = new Rain(List.of(), width, height);
        scripts.add(new Script());
        scripts.add(new Script());
        castExtras();
    }

    /** Quién entra, por dónde y cuándo: guardias por la izquierda, ninjas de arriba y por el borde de la derecha. */
    private void castExtras() {
        double[] lights = { 250, 330, 415, 505, 610 };
        for (int i = 0; i < lights.length; i++) {
            extras.add(new Extra(Kind.LIGHT, Entry.WALK, AMBUSH + 0.25 * i, mark - 620 - 60 * i, mark - lights[i]));
        }
        double[] heavies = { 290, 375, 560 };
        for (int i = 0; i < heavies.length; i++) {
            extras.add(new Extra(Kind.HEAVY, Entry.WALK, AMBUSH + 0.1 + 0.35 * i, mark - 660 - 90 * i, mark - heavies[i]));
        }
        double[] drops = { 210, 460, 660 };
        for (int i = 0; i < drops.length; i++) {
            extras.add(new Extra(Kind.NINJA, Entry.DROP, AMBUSH + 0.9 + 0.3 * i, mark - drops[i], mark - drops[i]));
        }
        for (int i = 0; i < 2; i++) {
            extras.add(new Extra(Kind.NINJA, Entry.VAULT, LOOK_BACK + 0.1 + 0.35 * i, mark + 570, mark + 510 - 30 * i));
        }
    }

    /** La entrada de ese jugador en este paso: la del guion, no la suya. */
    PlayerInput inputOf(int index) {
        return scripts.get(index);
    }

    /** ¿Se ve a ese jugador? Una vez dentro del transporte, no. */
    boolean shows(int index) {
        return !aboard[index];
    }

    boolean isFinished() {
        return time >= DURATION || time >= skippedAt + SKIP_FADE;
    }

    /** Segundos que lleva en marcha. */
    double time() {
        return time;
    }

    int extrasHere() {
        return (int) extras.stream().filter(Extra::isHere).count();
    }

    boolean isEveryoneAboard() {
        for (int i = 0; i < world.players().size(); i++) {
            if (!aboard[i]) {
                return false;
            }
        }
        return true;
    }

    /** Saltarla: funde a negro y acaba. */
    void skip() {
        if (time >= SKIP_GUARD && skippedAt == Double.POSITIVE_INFINITY) {
            skippedAt = time;
        }
    }

    void update(double dt) {
        time += dt;
        for (int i = 0; i < world.players().size(); i++) {
            PlayerInput real = world.inputOf(i);
            if (real != null && (real.wasPressed(Action.JUMP) || real.wasPressed(Action.EXIT))) {
                skip();
            }
        }
        if (!staged && time >= STAGE) {
            stage();
        }
        if (!staged) {
            return;
        }
        direct();
        for (int i = 0; i < world.players().size(); i++) {
            act(i);
        }
        if (time < CITY) {
            updateShip(dt);
            updateShots(dt);
        }
    }

    /** Con la pantalla en negro: fuera el combate y cada uno, entero y en pie, a su marca. */
    private void stage() {
        staged = true;
        world.clearCombat();
        for (int i = 0; i < world.players().size(); i++) {
            world.revive(i, mark - i * PARTNER_GAP, floor, Player.MAX_HEALTH);
        }
        world.camera().lockTo(mark + 110, floor - 190);
    }

    /** La cámara, plano a plano. Pedir lo mismo en cada paso no la reinicia. */
    private void direct() {
        if (time < KEYS_OUT) {
            if (time > STAGE + 0.6) {
                world.camera().moveTo(mark + 110, floor - 330, 1.2); // Sube hacia el cielo: el eclipse.
            }
        } else if (time < LOOK_BACK) {
            world.camera().moveTo(mark - 330, floor - 190, 3.2);
        } else if (time < SHIP_COMES) {
            world.camera().moveTo(mark + 110, floor - 190, 4);
        } else if (time < SHIP_HOVERS - 0.9) {
            world.camera().moveTo(mark + 150, floor - 380, 1.8);
        } else if (time < TAKE_OFF + 0.2) {
            world.camera().moveTo(mark + 110, floor - 190, 3);
        } else {
            world.camera().moveTo(mark + 390, floor - 420, 1.6);
        }
    }

    /** Lo que hace cada jugador: se gira al oírlos, corre, salta y entra. */
    private void act(int index) {
        Script script = scripts.get(index);
        Player player = world.players().get(index);
        script.pressed.clear();
        script.moveX = 0;
        double delay = index * PARTNER_DELAY;
        if (time > AMBUSH + 0.4 + delay / 2 && time < AMBUSH + 0.55 + delay / 2) {
            script.moveX = -1;
        }
        if (time > SHIP_COMES + 0.5 + delay / 2 && time < SHIP_COMES + 0.65 + delay / 2) {
            script.moveX = 1;
        }
        if (aboard[index] || time < RUN + delay) {
            script.down.clear();
            return;
        }
        script.moveX = 1;
        if (!script.dashed) {
            script.dashed = true;
            script.press(Action.DASH); // Y mantenido: luego corre.
        }
        if (!script.jumped && player.centerX() > shipX - 110 && player.onGround && !player.isDashing()) {
            script.jumped = true;
            script.pressed.add(Action.JUMP); // Sin mantenerlo: un salto corto, a la altura de la puerta.
        }
        boolean inDoor = !player.onGround && player.centerX() > shipX - 20 && door().intersects(player.bounds());
        if (inDoor || time >= ABOARD) {
            aboard[index] = true;
            script.moveX = 0;
            script.down.clear();
            world.sounds().play(Sound.DASH);
        }
    }

    // --- El transporte -------------------------------------------------------

    /** Dónde está su centro en este momento. */
    private double shipCenterX() {
        double coming = ease((time - SHIP_COMES) / (SHIP_HOVERS - SHIP_COMES));
        double going = Math.max(0, time - TAKE_OFF);
        return shipX + 320 * (1 - coming) + 190 * going * going;
    }

    /** Y la altura de su vientre. */
    private double shipBottom() {
        double coming = ease((time - SHIP_COMES) / (SHIP_HOVERS - SHIP_COMES));
        double going = Math.max(0, time - TAKE_OFF);
        return floor - HOVER - 900 * (1 - coming) - 90 * going * going - 40 * Math.min(1, going)
                + 4 * Math.sin(time * 3.2);
    }

    private static double ease(double t) {
        double u = 1 - Math.clamp(t, 0, 1);
        return 1 - u * u * u;
    }

    private boolean isShipHere() {
        return time >= SHIP_COMES && time < CITY;
    }

    /** La puerta lateral abierta. */
    private Rectangle2D.Double door() {
        return new Rectangle2D.Double(shipCenterX() - 34, shipBottom() - 96, 68, 92);
    }

    /** El casco, para que las balas reboten en él. */
    private Rectangle2D.Double hull() {
        return new Rectangle2D.Double(shipCenterX() - 130, shipBottom() - 104, 260, 96);
    }

    /** El chorro levanta polvo y hace temblar el suelo cuando está cerca. */
    private void updateShip(double dt) {
        if (!isShipHere() || floor - shipBottom() > 300) {
            return;
        }
        nextDust -= dt;
        if (nextDust <= 0) {
            nextDust = 0.05;
            world.effects().dust(shipCenterX() - 90, floor, -1, 3);
            world.effects().dust(shipCenterX() + 90, floor, 1, 3);
            world.screenShake().shake(1.6, 0.12);
        }
    }

    // --- Los disparos --------------------------------------------------------

    private void updateShots(double dt) {
        while (time >= nextShot && time < TAKE_OFF + 1.6) {
            nextShot += SHOT_INTERVAL;
            shoot();
        }
        Rectangle2D.Double hull = hull();
        for (Bullet bullet : bullets) {
            bullet.update(world, dt);
            if (bullet.isAlive() && isShipHere() && hull.intersects(bullet.bounds())) {
                bullet.destroy();
                world.effects().impact(bullet.getX(), bullet.getY(), bullet.angle()); // Blindado: solo chispas.
            }
        }
        bullets.removeIf(bullet -> !bullet.isAlive());
    }

    /** Uno de los ligeros, por turnos, dispara al casco: por encima de las cabezas de los jugadores. */
    private void shoot() {
        List<Extra> guns = extras.stream().filter(e -> e.kind == Kind.LIGHT).toList();
        Extra gun = guns.get(random.nextInt(guns.size()));
        double x = gun.x() + 34;
        double y = floor - 46;
        double targetX = shipCenterX() - 100;
        double targetY = shipBottom() - 60 - random.nextInt(50);
        double angle = Math.atan2(targetY - y, targetX - x);
        bullets.add(new Bullet(x, y, Math.cos(angle) * BULLET_SPEED, Math.sin(angle) * BULLET_SPEED, null));
        world.effects().muzzle(x, y, angle);
        world.sounds().play(Sound.SHOT);
    }

    // --- Dibujo --------------------------------------------------------------

    /** En el mundo, detrás de los jugadores: el transporte y los figurantes. */
    void renderScene(Graphics2D g) {
        if (isShipHere()) {
            boolean open = time > SHIP_HOVERS && time < TAKE_OFF;
            BufferedImage image = time > TAKE_OFF + 0.35 ? shipLeaning : open ? shipOpen : ship;
            g.drawImage(image, (int) (shipCenterX() - image.getWidth() / 2.0) & ~1, (int) (shipBottom() - image.getHeight()) & ~1, null);
        }
        for (Extra extra : extras) {
            if (extra.isHere()) {
                extra.render(g);
            }
        }
    }

    /** Lo que brilla por sí mismo: los chorros y las balas. */
    void renderEmissive(Graphics2D g) {
        if (isShipHere()) {
            for (double nozzle : new double[] { -104, 104 }) {
                renderJet(g, (int) (shipCenterX() + nozzle), (int) shipBottom() - 8);
            }
        }
        for (Bullet bullet : bullets) {
            bullet.render(g);
        }
    }

    /** Una llama de pixel art que tiembla: azul por fuera y blanca por dentro. */
    private void renderJet(Graphics2D g, int x, int y) {
        int length = 22 + (int) (6 * Math.sin(time * 43 + x)) + (time > TAKE_OFF ? 14 : 0);
        for (int row = 0; row < length; row += 2) {
            double t = row / (double) length;
            int half = (int) (12 * (1 - t)) & ~1;
            g.setColor(new Color(90, 190, 255, (int) (190 * (1 - t))));
            g.fillRect(x - half, y + row, half * 2, 2);
            if (t < 0.6) {
                int core = (int) (6 * (1 - t)) & ~1;
                g.setColor(new Color(235, 250, 255, (int) (230 * (1 - t))));
                g.fillRect(x - core, y + row, core * 2, 2);
            }
        }
    }

    void collectLights(Lighting lighting) {
        if (!staged) {
            return;
        }
        if (time > AMBUSH && time < CITY) {
            // La alarma: late en rojo a la izquierda, por donde llegan.
            double pulse = 0.5 + 0.5 * Math.sin(time * 7);
            lighting.addLight(mark - 420, floor - 120, 420, LASER_ALARM.getRGB() & 0xFFFFFF, 0.35 + 0.4 * pulse);
        }
        if (isShipHere()) {
            double x = shipCenterX();
            double y = shipBottom();
            lighting.addCone(x + 20, y - 10, Math.min(620, floor - y + 90), Math.PI / 2, Math.toRadians(32), 0xE0F0FF, 0.9); // Foco de aterrizaje.
            lighting.addLight(x - 104, y, 150, 0x60C0FF, 0.9);
            lighting.addLight(x + 104, y, 150, 0x60C0FF, 0.9);
            lighting.addLight(x, y - 60, 230, 0xC0D0FF, 0.7);
            if (time > SHIP_HOVERS && time < TAKE_OFF) {
                lighting.addLight(x, y - 50, 130, 0xFFC878, 1);
            }
        }
        for (Bullet bullet : bullets) {
            lighting.addLight(bullet.getX(), bullet.getY(), 90, bullet.rgb(), 0.8);
        }
    }

    /** Encima de todo, en pantalla: el plano de las llaves, el de la ciudad, las bandas y los fundidos. */
    void renderOverlay(Graphics2D g, DeviceType device) {
        if (time >= KEYS_IN && time < KEYS_OUT) {
            renderKeys(g);
        }
        if (time >= CITY) {
            renderCity(g);
        }
        int bar = (int) (BAR_HEIGHT * Math.min(1, time / STAGE));
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, width, bar);
        g.fillRect(0, height - bar, width, bar);
        veil(g, blackness());
        if (time > SKIP_GUARD && time < FADE_OUT) {
            Composite saved = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
            Glyphs.drawPrompt(g, Action.JUMP, "Saltar escena", device, width - 190, height - 54, 26);
            g.setComposite(saved);
        }
    }

    /** Cuánto tapa el negro: al colocar a todos, entre planos, al saltarla y al final. */
    private double blackness() {
        double black = time < STAGE ? time / STAGE : 1 - (time - STAGE) / FADE;
        black = Math.max(black, 1 - Math.abs(time - KEYS_IN) / 0.15);
        black = Math.max(black, 1 - Math.abs(time - KEYS_OUT) / 0.15);
        black = Math.max(black, 1 - Math.abs(time - CITY) / 0.3);
        black = Math.max(black, (time - FADE_OUT) / (DURATION - FADE_OUT - 0.2));
        black = Math.max(black, (time - skippedAt) / (SKIP_FADE * 0.8));
        return Math.clamp(black, 0, 1);
    }

    private void veil(Graphics2D g, double opacity) {
        if (opacity > 0) {
            g.setColor(new Color(0, 0, 0, (int) (255 * opacity)));
            g.fillRect(0, 0, width, height);
        }
    }

    /** Plano corto: las llaves en su mano; aprieta el mando y se enciende. Se acerca muy despacio. */
    private void renderKeys(Graphics2D g) {
        boolean lit = time > KEYS_PRESS && (time - KEYS_PRESS) % 0.36 < 0.24;
        int drift = (int) ((time - KEYS_IN) * 10) & ~1;
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, width, height);
        g.drawImage(lit ? keysLit : keys, -drift, (height - keys.getHeight()) / 2, null);
    }

    /** Plano final: la ciudad, el eclipse y el transporte, que se hace pequeño hacia él. */
    private void renderCity(Graphics2D g) {
        double t = (time - CITY) / (DURATION - CITY);
        int cityX = (int) (200 - 110 * t);
        int cityY = -20;
        g.setColor(new Color(8, 6, 20)); // El color de arriba del cielo, por si la imagen no llega.
        g.fillRect(0, 0, width, height);
        g.drawImage(city, cityX - city.getWidth(), cityY, null); // Se repite a los lados.
        g.drawImage(city, cityX, cityY, null);
        // El disco del eclipse está en (250, 130) del dibujo: hacia ahí va, frenando con la distancia.
        double sunX = cityX + 500;
        double sunY = cityY + 260;
        double go = 1 - Math.pow(1 - t, 2.2);
        double x = 1180 + (sunX + 26 - 1180) * go;
        double y = 520 + (sunY + 12 - 520) * go - 46 * Math.sin(Math.PI * go);
        BufferedImage image = t < 0.3 ? shipFar : shipFarther;
        // Vuela hacia la izquierda: el dibujo mira a la derecha, así que va en espejo.
        int w = image.getWidth();
        int left = (int) (x - w / 2.0) & ~1;
        int top = (int) (y - image.getHeight() / 2.0) & ~1;
        g.drawImage(image, left + w, top, -w, image.getHeight(), null);
        // Los motores: una estela corta que se apaga.
        for (int i = 0; i < 9; i++) {
            int size = t < 0.3 ? 4 : 2;
            g.setColor(new Color(120, 200, 255, 200 - i * 20));
            g.fillRect(left + w + i * size * 2, top + image.getHeight() / 2 + i * size / 2, size * 2, size);
        }
        rain.renderDrops(g, 0, 0, time);
    }
}
