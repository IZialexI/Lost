package lost.world;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.sprite.Animation;
import lost.sprite.Sprite;

/**
 * El cuerpo de un enemigo muerto: ya no está en combate (no estorba, no se le golpea ni cuenta), pero cae con
 * física según cómo ha muerto y se queda un rato en el suelo.
 * <p>
 * Usa las tiras {@code abatido_frente}, {@code abatido_espalda} y {@code abatido_aire} del personaje si existen;
 * mientras no, se apaña con {@code derribado}, {@code lanzado} y {@code quieto}.
 */
final class Fallen extends Entity {

    /** Cómo ha muerto: decide hacia dónde y cómo cae. */
    enum DeathKind { FRONT, BACK, AIR }

    /** Lo que se queda en el suelo, y el final de ese tiempo en que parpadea antes de irse (sin transparencias). */
    static final double LINGER = 6;
    private static final double BLINK_TIME = 1.2;
    /** Alto de la caja de un cuerpo que cae o está tendido. */
    static final double BODY_HEIGHT = 24;
    /** Lo que tarda en desplomarse o caer de espaldas, y la parte de ese tiempo que va de bruces aún de pie. */
    private static final double FALL_TIME = 0.3;
    private static final double PITCH_TIME = 0.18;
    private static final int PITCH_LEAN = 16;
    private static final int PITCH_SQUASH = 12;
    /** Parte de {@code derribado} en la que ya está tendido (ver la tira: cae y luego se levanta). */
    private static final double LYING = 0.3;
    private static final double GROUND_FRICTION = 900;
    private static final double LAND_DUST_SPEED = 200;
    /** A partir de esta velocidad de caída rebota una vez, con un golpe seco. */
    private static final double BOUNCE_SPEED = 450;
    private static final double BOUNCE = 0.25;

    private final DeathKind kind;
    /** Hacia dónde miraba al morir, y hacia dónde le empujó el golpe. */
    private final int look;
    private final int push;
    private final double standHeight;
    private final Animation special;
    private final Animation knocked;
    private final Animation thrown;
    private final Animation standing;
    private double time;
    private boolean landed;
    private boolean bounced;

    Fallen(DeathKind kind, double centerX, double feetY, double width, double standHeight, int look, int push,
            double speedX, double speedY, String sprites, SoundPlayer sounds) {
        super(centerX - width / 2, feetY, width, BODY_HEIGHT, sounds);
        this.kind = kind;
        this.look = look;
        this.push = push;
        this.standHeight = standHeight;
        this.vx = speedX;
        this.vy = speedY;
        this.special = Animation.loadOptional(sprites + "/abatido_" + switch (kind) {
            case FRONT -> "frente";
            case BACK -> "espalda";
            case AIR -> "aire";
        });
        this.knocked = Animation.load(sprites + "/derribado");
        this.thrown = Animation.load(sprites + "/lanzado");
        this.standing = Animation.load(sprites + "/quieto");
    }

    void update(World world, double dt) {
        time += dt;
        applyGravity(dt);
        double fallSpeed = vy;
        double speedX = vx;
        boolean wasOnGround = onGround;
        move(world, dt);
        if (kind == DeathKind.AIR && vx == 0 && speedX != 0 && !onGround) {
            vx = -speedX * BOUNCE; // Se estrella contra la pared y sale despedido un poco.
        }
        if (onGround) {
            if (!wasOnGround && fallSpeed > LAND_DUST_SPEED) {
                hitFloor(world, fallSpeed);
            }
            if (onGround) {
                landed = true;
                vx = approach(vx, 0, GROUND_FRICTION * dt);
            }
        }
    }

    private void hitFloor(World world, double speed) {
        world.effects().dust(centerX(), y + height, 0, 4 + (int) Math.min(6, speed / 150));
        if (kind != DeathKind.AIR) {
            return;
        }
        if (!landed) {
            sounds.play(Sound.HIT); // El golpe seco contra el suelo.
        }
        if (!bounced && speed > BOUNCE_SPEED) {
            bounced = true;
            vy = -speed * BOUNCE;
            onGround = false;
            landed = true;
        }
    }

    DeathKind kind() {
        return kind;
    }

    boolean hasLanded() {
        return landed;
    }

    boolean isGone() {
        return time >= LINGER;
    }

    void render(Graphics2D g) {
        if (time > LINGER - BLINK_TIME && (int) (time * 12) % 2 == 0) {
            return;
        }
        double feet = y + height;
        if (special != null) {
            Sprite.draw(g, special.during(time / FALL_TIME), centerX(), feet, look, null);
            return;
        }
        switch (kind) {
            case FRONT -> Sprite.draw(g, knocked.during(Math.min(1, time / FALL_TIME) * LYING), centerX(), feet,
                    look, null);
            case BACK -> renderForward(g, feet);
            case AIR -> {
                BufferedImage frame = landed ? knocked.during(LYING) : thrown.loop(time, 14);
                // Tendido, la cabeza queda hacia donde iba.
                Sprite.draw(g, frame, centerX(), feet, landed ? -push : look, null);
            }
        }
    }

    /** De bruces: primero se dobla hacia delante sin girarse; ya en el suelo, el tendido en espejo (cabeza delante). */
    private void renderForward(Graphics2D g, double feet) {
        if (time < PITCH_TIME) {
            double t = time / PITCH_TIME;
            HitStagger.drawBent(g, standing.during(0), centerX(), feet, look, null, standHeight,
                    look * (int) Math.round(PITCH_LEAN * t), (int) Math.round(PITCH_SQUASH * t * t));
        } else {
            Sprite.draw(g, knocked.during(LYING), centerX(), feet, -look, null);
        }
    }
}
