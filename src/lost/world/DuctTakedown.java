package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import lost.sprite.Sprite;

/**
 * Los remates desde un conducto, a lo Batman: qué se le puede hacer ahora al de abajo desde una rejilla, y lo que se
 * ve del que se lleva mientras dura (ya no está en el mundo: solo es un dibujo que sube o se desploma).
 * <ul>
 *   <li><b>Subirlo</b> (atacar): se abre la rejilla y desaparece por ella, sin ruido ni cuerpo. Los pesados no caben,
 *       y una rejilla usada se queda abierta.</li>
 *   <li><b>Caer encima</b> (abajo + atacar): lo derriba contra el suelo. Vale con cualquiera, pero suena y ella acaba
 *       en la sala.</li>
 * </ul>
 */
final class DuctTakedown {

    /** Lo que puede estar el enemigo del centro de la rejilla, en horizontal, y lo más abajo que puede estar. */
    static final double REACH_X = 60;
    static final double REACH_DOWN = 220;
    /** Lo que puede estar ella del centro de una rejilla cerrada para usarla; abierta, asomada al borde. */
    private static final double OVER_CLOSED = 40;
    private static final double OVER_OPEN = 54;
    /** Cuánto tarda subirlo; el tirón empieza tras echarle la mano. */
    static final double PULL_TIME = 0.7;
    private static final double GRAB_TIME = 0.18;
    /** La caída entera y el momento en que llega al suelo. */
    static final double DROP_TIME = 0.5;
    static final double FALL_TIME = 0.22;
    /** El golpe sordo de caerle encima: hasta dónde se oye. */
    static final double DROP_NOISE = 160;
    private static final Color CABLE = new Color(205, 190, 235);
    private static final Color MARK = new Color(80, 240, 255, 220);
    private static final Color MARK_EDGE = new Color(0, 0, 0, 180);

    /** A quién y por qué rejilla; {@code canPull}: además de caerle encima, se le puede subir. */
    record Option(Duct duct, Duct.Grate grate, Enemy enemy, boolean canPull) {
    }

    private DuctTakedown() {
    }

    /** El remate que tiene a tiro ese jugador, o {@code null}. */
    static Option find(World world, Player player) {
        if (!player.canStrikeFromDuct()) {
            return null;
        }
        Duct duct = player.duct();
        Option best = null;
        double nearest = REACH_X;
        for (Duct.Grate grate : duct.grates()) {
            if (Math.abs(player.centerX() - grate.x()) > (grate.isOpen() ? OVER_OPEN : OVER_CLOSED)) {
                continue;
            }
            for (Enemy enemy : world.enemies()) {
                double dx = Math.abs(enemy.centerX() - grate.x());
                double below = enemy.centerY() - grate.y();
                if (enemy.isAlive() && !enemy.isAlert() && !enemy.isThrown() && enemy.canBeTakenDown() && dx <= nearest
                        && below > 0 && below <= REACH_DOWN
                        // Se mira por la rejilla: desde justo debajo de ella.
                        && world.lineOfSight(grate.x(), grate.box().getMaxY() + 1, enemy.centerX(), enemy.centerY())) {
                    nearest = dx;
                    best = new Option(duct, grate, enemy, !grate.isOpen() && enemy.fitsInDuct());
                }
            }
        }
        return best;
    }

    /** El aviso discreto sobre el enemigo marcado: una punta de flecha que late. */
    static void renderMark(Graphics2D g, Enemy enemy, double clock) {
        int x = (int) enemy.centerX();
        // Con el «?» puesto, la marca va por encima de él.
        int lift = enemy.isStaringAtGrate() || enemy.isNoticing() ? 48 : 14;
        int y = (int) (enemy.y - lift + Math.round(Math.sin(clock * 6) * 2));
        g.setColor(MARK_EDGE);
        g.fillPolygon(new int[] { x - 9, x + 9, x }, new int[] { y - 8, y - 8, y + 3 }, 3);
        g.setColor(MARK);
        g.fillPolygon(new int[] { x - 6, x + 6, x }, new int[] { y - 6, y - 6, y }, 3);
    }

    /** El que se está llevando: un dibujo que sube por la rejilla o cae bajo ella. */
    static final class Victim {
        private final Enemy enemy;
        private final Option option;
        private final boolean pulled;
        private final double x;
        private final double feet;
        private final int facing;
        private double time;
        private boolean struck;

        Victim(Option option, boolean pulled) {
            this.option = option;
            this.pulled = pulled;
            this.enemy = option.enemy();
            this.x = enemy.centerX();
            this.feet = enemy.y + enemy.height;
            this.facing = enemy.facing;
        }

        /** @return si este es el paso en el que llega el golpe (una sola vez). */
        boolean update(double dt) {
            time += dt;
            if (struck || time < (pulled ? GRAB_TIME : FALL_TIME)) {
                return false;
            }
            struck = true;
            return true;
        }

        boolean isPulled() {
            return pulled;
        }

        double x() {
            return x;
        }

        double feet() {
            return feet;
        }

        /** Dónde le llega el golpe: a la altura del pecho. */
        double chestY() {
            return feet - enemy.height + 14;
        }

        boolean isDone() {
            return time >= (pulled ? PULL_TIME : DROP_TIME);
        }

        void render(Graphics2D g) {
            if (!pulled) {
                BufferedImage frame = time < FALL_TIME ? enemy.standingFrame()
                        : enemy.downedFrame((time - FALL_TIME) / (DROP_TIME - FALL_TIME) * 0.45);
                Sprite.draw(g, frame, x, feet, facing, null);
                return;
            }
            double t = Math.clamp((time - GRAB_TIME) / (PULL_TIME - GRAB_TIME), 0, 1);
            double top = option.duct().box().getMaxY();
            Graphics2D clip = (Graphics2D) g.create();
            // Lo que pasa de la chapa ya está dentro: no se ve.
            clip.clipRect((int) x - 200, (int) top, 400, 600);
            // Sube de pie, forcejeando: de lado a lado mientras tiran.
            double at = x + (option.grate().x() - x) * Math.min(1, t * 2) + (t > 0 ? Math.round(Math.sin(time * 40)) * 2 : 0);
            double base = feet + (top - 2 - feet) * t * t;
            Sprite.draw(clip, enemy.standingFrame(), at, base, facing, null);
            clip.dispose();

            // El cable con el que lo tiene cogido: baja hasta él en lo que tarda en echarle mano.
            double reach = Math.min(1, time / GRAB_TIME);
            double fromX = option.grate().x();
            double fromY = option.grate().y();
            double neck = base - enemy.height + 14;
            if (neck > fromY) {
                g.setColor(CABLE);
                g.setStroke(new BasicStroke(2));
                g.drawLine((int) fromX, (int) fromY, (int) (fromX + (at - fromX) * reach), (int) (fromY + (neck - fromY) * reach));
                g.setStroke(new BasicStroke());
            }
        }
    }
}
