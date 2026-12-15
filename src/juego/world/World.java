package juego.world;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Input;
import juego.ui.Glyphs;

/**
 * La escena de juego: el escenario, el jugador, los enemigos y las balas.
 * Mueve a todos y resuelve el combate entre ellos.
 * <p>
 * Por ahora es una arena de pruebas del tamaño de la pantalla: cuando se
 * acaba con todos los enemigos aparecen otra vez, y si el jugador muere, todo
 * vuelve a empezar.
 */
public final class World {

    static final double GRAVITY = 2200;
    static final double MAX_FALL_SPEED = 1100;

    /**
     * Velocidad del tiempo para enemigos y balas durante el contraataque. El
     * jugador sigue a velocidad normal: así tiene tiempo de elegir.
     */
    private static final double COUNTER_TIME_SCALE = 0.2;
    private static final double RESTART_DELAY = 1.5;
    private static final double RESPAWN_DELAY = 2;
    private static final double POPUP_TIME = 0.7;

    private static final Color BACKGROUND = new Color(20, 20, 30);
    private static final Color COUNTER_TINT = new Color(60, 120, 255, 45);
    private static final Color SOLID = new Color(70, 70, 90);
    private static final Color TEXT = new Color(235, 235, 235);
    private static final Color HEART = new Color(230, 60, 80);
    private static final Color HEART_EMPTY = new Color(80, 80, 90);

    /** Texto flotante que sube y se desvanece ("PARRY", "¡ROTO!"...). */
    private record Popup(String text, double x, double y, double createdAt) {
    }

    private final int width;
    private final int height;
    private final double floorY;
    private final List<Rectangle2D.Double> solids = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Bullet> bullets = new ArrayList<>();
    private final List<Popup> popups = new ArrayList<>();
    private Player player;

    /** Tiempo total de juego. Sirve para la vida de los textos flotantes. */
    private double clock;
    /** Cuenta atrás para reiniciar (jugador muerto) o para reaparecer enemigos. */
    private double resetTimer;

    public World(int width, int height) {
        this.width = width;
        this.height = height;
        this.floorY = height - 60;

        double wall = 40;
        solids.add(new Rectangle2D.Double(0, floorY, width, height - floorY)); // Suelo.
        solids.add(new Rectangle2D.Double(-wall, -height, wall, height * 2)); // Pared izquierda, fuera de pantalla.
        solids.add(new Rectangle2D.Double(width, -height, wall, height * 2)); // Pared derecha.
        solids.add(new Rectangle2D.Double(180, floorY - 170, 220, 20)); // Plataformas.
        solids.add(new Rectangle2D.Double(width - 400, floorY - 170, 220, 20));
        solids.add(new Rectangle2D.Double(width / 2.0 - 110, floorY - 330, 220, 20));

        restart();
    }

    public void update(Input input, double dt) {
        clock += dt;
        player.update(input, this, dt);

        // Enemigos y balas a cámara lenta durante el contraataque.
        double enemyDt = player.isInCounterWindow() ? dt * COUNTER_TIME_SCALE : dt;
        for (Enemy enemy : enemies) {
            enemy.update(this, enemyDt);
        }
        for (Bullet bullet : bullets) {
            bullet.update(this, enemyDt);
        }

        resolveEnemyAttacks();
        resolveBullets();
        resolvePlayerAttack();
        resolveThrownEnemies();
        pushPlayerOutOfEnemies();

        enemies.removeIf(enemy -> !enemy.isAlive());
        bullets.removeIf(bullet -> !bullet.isAlive());
        popups.removeIf(popup -> clock - popup.createdAt() > POPUP_TIME);
        updateResets(dt);
    }

    public void render(Graphics2D g, DeviceType device) {
        g.setColor(BACKGROUND);
        g.fillRect(0, 0, width, height);
        g.setColor(SOLID);
        for (Rectangle2D.Double solid : solids) {
            g.fillRect((int) solid.x, (int) solid.y, (int) solid.width, (int) solid.height);
        }

        // Cada uno dibuja sobre su propia copia del contexto: así el grosor
        // de línea o el color que deje uno no le llegan al siguiente.
        for (Enemy enemy : enemies) {
            Graphics2D copy = (Graphics2D) g.create();
            enemy.render(copy);
            copy.dispose();
        }
        for (Bullet bullet : bullets) {
            bullet.render(g);
        }
        Graphics2D copy = (Graphics2D) g.create();
        player.render(copy);
        copy.dispose();

        if (player.isInCounterWindow()) {
            g.setColor(COUNTER_TINT);
            g.fillRect(0, 0, width, height);
        }
        renderPopups(g);
        renderHud(g, device);
    }

    List<Rectangle2D.Double> getSolids() {
        return solids;
    }

    boolean collidesWithSolid(Rectangle2D.Double box) {
        for (Rectangle2D.Double solid : solids) {
            if (solid.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    /** ¿Está dentro de la pantalla? Lo que sale (una bala hacia arriba) ya no vuelve. */
    boolean isOnScreen(Rectangle2D.Double box) {
        return box.intersects(0, 0, width, height);
    }

    Player getPlayer() {
        return player;
    }

    void addBullet(Bullet bullet) {
        bullets.add(bullet);
    }

    /** Porrazos de los enemigos contra el jugador. */
    private void resolveEnemyAttacks() {
        for (Enemy enemy : enemies) {
            Rectangle2D.Double hitbox = enemy.attackHitbox();
            if (hitbox == null || !hitbox.intersects(player.bounds())) {
                continue;
            }
            Player.HitOutcome outcome = player.receiveAttack(enemy, enemy.centerX(), enemy.attackDamage());
            switch (outcome) {
                case PARRIED -> {
                    enemy.attackResolved();
                    parry(enemy);
                }
                case PERFECT_DODGE -> {
                    enemy.attackResolved();
                    popup("¡ESQUIVA PERFECTA!", player);
                }
                case HIT -> enemy.attackResolved();
                case AVOIDED -> {
                    // Se esquiva solo mientras dura el dash: si el golpe sigue
                    // activo cuando acaba, aún puede dar.
                }
            }
        }
    }

    private void resolveBullets() {
        for (Bullet bullet : bullets) {
            if (!bullet.isAlive()) {
                continue;
            }
            if (bullet.isReflected()) {
                for (Enemy enemy : enemies) {
                    if (enemy.isAlive() && bullet.bounds().intersects(enemy.bounds())) {
                        bullet.destroy();
                        enemy.takeHit(Bullet.DAMAGE, (int) Math.signum(enemy.centerX() - bullet.getX()));
                        parry(enemy);
                        break;
                    }
                }
            } else if (bullet.bounds().intersects(player.bounds())) {
                switch (player.receiveAttack(bullet.getShooter(), bullet.getX(), Bullet.DAMAGE)) {
                    case PARRIED -> {
                        bullet.reflect();
                        popup("PARRY", player);
                    }
                    case PERFECT_DODGE -> popup("¡ESQUIVA PERFECTA!", player);
                    case HIT -> bullet.destroy();
                    case AVOIDED -> {
                        // La bala sigue su camino.
                    }
                }
            }
        }
    }

    private void resolvePlayerAttack() {
        Rectangle2D.Double hitbox = player.attackHitbox();
        if (hitbox == null) {
            return;
        }
        for (Enemy enemy : enemies) {
            if (enemy.isAlive() && hitbox.intersects(enemy.bounds()) && player.registerHit(enemy)) {
                enemy.takeHit(Player.ATTACK_DAMAGE, player.facing);
            }
        }
    }

    /** Un enemigo lanzado que choca con otro les hace daño a los dos. */
    private void resolveThrownEnemies() {
        for (Enemy projectile : enemies) {
            if (!projectile.isThrown()) {
                continue;
            }
            for (Enemy other : enemies) {
                if (other != projectile && other.isAlive() && projectile.bounds().intersects(other.bounds())) {
                    other.hitByThrown(projectile);
                    break;
                }
            }
        }
    }

    /**
     * Los enemigos son sólidos para el jugador: si se solapan, se le aparta
     * hacia su lado. Durante el dash no, porque el dash los atraviesa.
     */
    private void pushPlayerOutOfEnemies() {
        if (player.isDashing() || !player.isAlive()) {
            return;
        }
        for (Enemy enemy : enemies) {
            if (enemy.isThrown() || !player.bounds().intersects(enemy.bounds())) {
                continue;
            }
            double oldX = player.x;
            player.x = player.centerX() < enemy.centerX() ? enemy.x - player.width : enemy.x + enemy.width;
            // Contra una pared no cabe por ese lado: se le deja donde estaba.
            if (collidesWithSolid(player.bounds())) {
                player.x = oldX;
            }
        }
    }

    /** Efecto común de cualquier parry: aturde al enemigo y le quita estamina. */
    private void parry(Enemy enemy) {
        enemy.parried();
        popup(enemy.isBroken() ? "¡ROTO!" : "PARRY", enemy);
    }

    private void updateResets(double dt) {
        boolean waiting = !player.isAlive() || enemies.isEmpty();
        if (!waiting) {
            return;
        }
        resetTimer += dt;
        if (!player.isAlive() && resetTimer >= RESTART_DELAY) {
            restart();
        } else if (player.isAlive() && resetTimer >= RESPAWN_DELAY) {
            spawnEnemies();
        }
    }

    private void restart() {
        player = new Player(120, floorY);
        bullets.clear();
        popups.clear();
        spawnEnemies();
    }

    private void spawnEnemies() {
        enemies.clear();
        enemies.add(new Brute(width - 420, floorY));
        enemies.add(new Gunner(width - 140, floorY));
        resetTimer = 0;
    }

    private void popup(String text, Entity where) {
        popups.add(new Popup(text, where.centerX(), where.y - 50, clock));
    }

    private void renderPopups(Graphics2D g) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 22f));
        for (Popup popup : popups) {
            double age = (clock - popup.createdAt()) / POPUP_TIME;
            int alpha = (int) (255 * (1 - age));
            g.setColor(new Color(255, 255, 255, Math.max(alpha, 0)));
            int textWidth = g.getFontMetrics().stringWidth(popup.text());
            g.drawString(popup.text(), (int) (popup.x() - textWidth / 2.0), (int) (popup.y() - age * 30));
        }
    }

    private void renderHud(Graphics2D g, DeviceType device) {
        // Vida en corazones (cuadrados, por ahora).
        for (int i = 0; i < player.getMaxHealth(); i++) {
            g.setColor(i < player.getHealth() ? HEART : HEART_EMPTY);
            g.fillRoundRect(24 + i * 34, 20, 26, 26, 8, 8);
        }

        // Controles abajo. En el contraataque, encima del jugador, solo los
        // que se pueden usar y con lo que hacen en ese momento.
        int size = 30;
        if (player.isCounterAvailable()) {
            int x = (int) Math.clamp(player.centerX() - 230, 10, width - 480);
            int y = (int) player.y - 100;
            x += Glyphs.drawPrompt(g, Action.ATTACK, "Golpear", device, x, y, size) + 24;
            x += Glyphs.drawPrompt(g, Action.JUMP, "Rebotar", device, x, y, size) + 24;
            Glyphs.drawPrompt(g, Action.THROW, "Lanzar", device, x, y, size);
        }

        int x = 24;
        int y = height - 46;
        for (Action action : new Action[] { Action.JUMP, Action.ATTACK, Action.DASH, Action.SLIDE, Action.EXIT }) {
            x += Glyphs.drawPrompt(g, action, action.getLabel(), device, x, y, size) + 28;
        }
        g.setColor(TEXT);
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 16f));
        g.drawString("Moverse: " + (device == DeviceType.KEYBOARD ? "WASD" : "stick o cruceta"), x, y + 20);
    }
}
