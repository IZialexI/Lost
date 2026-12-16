package juego.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import juego.audio.SoundPlayer;

/**
 * Enemigo cuerpo a cuerpo con una porra. Va a por el jugador y, cuando lo
 * tiene cerca, levanta la porra y golpea: si el jugador sigue cerca, encadena
 * un segundo porrazo, más fuerte, que lo manda lejos; luego se queda expuesto
 * un rato.
 * <p>
 * Ese momento de levantar la porra es el <em>aviso</em>: el jugador tiene
 * tiempo de verlo venir y elegir entre parry, dash o apartarse. El parry
 * corta el combo entero.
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
    /**
     * El aviso del segundo porrazo es más largo: es lento pero fuerte. Con el
     * golpe anterior pasa de los 0,8 s de invulnerabilidad del jugador, así
     * que haber recibido el primero no protege del segundo.
     */
    private static final double COMBO_WINDUP_TIME = 0.7;
    private static final double SWING_TIME = 0.12;
    private static final double RECOVER_TIME = 0.55;
    /** Porrazos del combo: tras el último viene la recuperación larga. */
    private static final int COMBO_HITS = 2;
    private static final double CLUB_REACH = 80;
    private static final int DAMAGE = 2;
    private static final int LAST_HIT_DAMAGE = 3;
    /** El último porrazo empuja al jugador tantas veces el empujón normal. */
    private static final double LAST_HIT_PUSH = 2.5;

    private static final Color BODY = new Color(170, 60, 55);
    private static final Color WINDUP = new Color(255, 150, 40);
    private static final Color CLUB = new Color(120, 85, 50);

    private enum Phase { CHASE, WINDUP, SWING, RECOVER }

    private Phase phase = Phase.CHASE;
    private double phaseTime;
    /** Cada porrazo solo puede dar una vez, aunque la zona de golpe dure varios pasos. */
    private boolean swingResolved;
    /** Porrazos ya dados en el combo en curso. */
    private int comboHits;

    Brute(double x, double feetY, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, Size.LARGE, MAX_HEALTH, STAMINA_WEAKNESS, sounds);
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        // Va a por el jugador vivo más cercano; si todos caen, se para.
        Player player = world.nearestLivingPlayer(this);
        if (player == null) {
            walkSpeed = 0;
            return;
        }

        switch (phase) {
            case CHASE -> {
                double dx = player.centerX() - centerX();
                facing = dx >= 0 ? 1 : -1;
                double gap = Math.abs(dx) - (width + player.width) / 2;
                boolean sameHeight = Math.abs(player.centerY() - centerY()) < ATTACK_HEIGHT_TOLERANCE;

                if (gap <= ATTACK_DISTANCE && sameHeight) {
                    walkSpeed = 0;
                    comboHits = 0;
                    setPhase(Phase.WINDUP);
                } else {
                    walkSpeed = facing * SPEED;
                }
            }
            case WINDUP -> {
                // El segundo porrazo se prepara con más calma que el primero.
                double windup = comboHits == 0 ? WINDUP_TIME : COMBO_WINDUP_TIME;
                if (phaseTime >= windup) {
                    swingResolved = false;
                    setPhase(Phase.SWING);
                }
            }
            case SWING -> {
                if (phaseTime >= SWING_TIME) {
                    comboHits++;
                    // Si aún tiene al jugador al lado, sigue el combo; si no, a recuperarse.
                    double dx = player.centerX() - centerX();
                    double gap = Math.abs(dx) - (width + player.width) / 2;
                    boolean sameHeight = Math.abs(player.centerY() - centerY()) < ATTACK_HEIGHT_TOLERANCE;
                    boolean keepGoing = comboHits < COMBO_HITS && gap <= ATTACK_DISTANCE && sameHeight;
                    setPhase(keepGoing ? Phase.WINDUP : Phase.RECOVER);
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
        // Un parry (o un aturdimiento) corta el combo entero.
        comboHits = 0;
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
        return isLastHit() ? LAST_HIT_DAMAGE : DAMAGE;
    }

    @Override
    double attackPush() {
        return isLastHit() ? LAST_HIT_PUSH : 1;
    }

    /** ¿El porrazo en curso es el que cierra el combo? */
    private boolean isLastHit() {
        return comboHits == COMBO_HITS - 1;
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
