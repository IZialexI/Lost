package juego.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * Enemigo cuerpo a cuerpo con una porra. Va a por el jugador y, cuando lo
 * tiene cerca, levanta la porra, golpea y se queda un momento expuesto.
 * <p>
 * Ese momento de levantar la porra es el <em>aviso</em>: el jugador tiene
 * tiempo de verlo venir y elegir entre parry, dash o apartarse.
 */
final class Brute extends Enemy {

    private static final double WIDTH = 56;
    private static final double HEIGHT = 80;
    private static final double MAX_HEALTH = 12;
    /** Grande y aguantador: pierde la estamina más despacio que el resto. */
    private static final double STAMINA_WEAKNESS = 0.65;
    private static final double SPEED = 150;

    /** Distancia (entre los bordes de los cuerpos) a la que empieza a atacar. */
    private static final double ATTACK_DISTANCE = 60;
    /** No ataca si el jugador está mucho más arriba o abajo, por ejemplo en una plataforma. */
    private static final double ATTACK_HEIGHT_TOLERANCE = 90;

    private static final double WINDUP_TIME = 0.5;
    private static final double SWING_TIME = 0.12;
    private static final double RECOVER_TIME = 0.55;
    private static final double CLUB_REACH = 80;
    private static final int DAMAGE = 2;

    private static final Color BODY = new Color(170, 60, 55);
    private static final Color WINDUP = new Color(255, 150, 40);
    private static final Color CLUB = new Color(120, 85, 50);

    private enum Phase { CHASE, WINDUP, SWING, RECOVER }

    private Phase phase = Phase.CHASE;
    private double phaseTime;
    /** Cada porrazo solo puede dar una vez, aunque la zona de golpe dure varios pasos. */
    private boolean swingResolved;

    Brute(double x, double feetY) {
        super(x, feetY, WIDTH, HEIGHT, MAX_HEALTH, STAMINA_WEAKNESS);
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        Player player = world.getPlayer();

        switch (phase) {
            case CHASE -> {
                double dx = player.centerX() - centerX();
                facing = dx >= 0 ? 1 : -1;
                double gap = Math.abs(dx) - (width + player.width) / 2;
                boolean sameHeight = Math.abs(player.centerY() - centerY()) < ATTACK_HEIGHT_TOLERANCE;

                if (!player.isAlive()) {
                    walkSpeed = 0;
                } else if (gap <= ATTACK_DISTANCE && sameHeight) {
                    walkSpeed = 0;
                    setPhase(Phase.WINDUP);
                } else {
                    walkSpeed = facing * SPEED;
                }
            }
            case WINDUP -> {
                if (phaseTime >= WINDUP_TIME) {
                    swingResolved = false;
                    setPhase(Phase.SWING);
                }
            }
            case SWING -> {
                if (phaseTime >= SWING_TIME) {
                    setPhase(Phase.RECOVER);
                }
            }
            case RECOVER -> {
                if (phaseTime >= RECOVER_TIME) {
                    setPhase(Phase.CHASE);
                }
            }
        }
    }

    @Override
    protected void cancelAttack() {
        setPhase(Phase.RECOVER);
    }

    @Override
    protected boolean isAttacking() {
        return phase == Phase.WINDUP || phase == Phase.SWING;
    }

    @Override
    Rectangle2D.Double attackHitbox() {
        if (phase != Phase.SWING || swingResolved) {
            return null;
        }
        double left = facing > 0 ? x + width : x - CLUB_REACH;
        return new Rectangle2D.Double(left, y + 10, CLUB_REACH, height - 20);
    }

    @Override
    int attackDamage() {
        return DAMAGE;
    }

    @Override
    void attackResolved() {
        swingResolved = true;
    }

    @Override
    protected void renderBody(Graphics2D g, Color tint) {
        // Durante el aviso parpadea en naranja para que se vea venir.
        boolean blink = phase == Phase.WINDUP && (int) (phaseTime * 12) % 2 == 0;
        g.setColor(tint != null ? tint : blink ? WINDUP : BODY);
        g.fillRect((int) x, (int) y, (int) width, (int) height);

        // Ojo en el lado al que mira.
        g.setColor(Color.BLACK);
        int eyeX = (int) (facing > 0 ? x + width - 16 : x + 8);
        g.fillRect(eyeX, (int) y + 14, 8, 8);

        // Porra: arriba al preparar, extendida al golpear, caída al recuperarse.
        int handX = (int) (facing > 0 ? x + width - 6 : x + 6);
        int handY = (int) (y + height * 0.45);
        double angle = switch (phase) {
            case WINDUP -> -Math.PI / 2 - facing * 0.5;
            case SWING -> 0;
            default -> Math.PI / 3;
        };
        int length = (int) (CLUB_REACH * 0.8);
        int tipX = handX + (int) (Math.cos(angle) * length * (phase == Phase.WINDUP ? 1 : facing));
        int tipY = handY + (int) (Math.sin(angle) * length);
        g.setColor(CLUB);
        g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(handX, handY, tipX, tipY);
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0;
    }
}
