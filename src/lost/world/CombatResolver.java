package lost.world;

import java.awt.geom.Point2D;
import java.util.List;

import lost.sprite.SegmentTrack.Segment;

/**
 * Resolutor único de impactos del combate: parrys (arma contra arma y arma
 * contra bala), golpes enemigos contra el cuerpo del jugador, balas contra
 * cuerpos y ataques del jugador contra enemigos.
 * <p>
 * Todo golpe que acierta pasa por aquí con su {@link HitGeometry.Contact}
 * (punto exacto de contacto y dirección unitaria), de modo que efectos futuros
 * (p. ej., chispas direccionales, parada al impacto o vibración) tengan un
 * único punto de enganche.
 */
final class CombatResolver {

    /**
     * Último contacto resuelto en este paso (útil para pruebas e inspección).
     * Los consumidores de sensación pueden engancharse en los métodos
     * {@code apply*} de esta clase.
     */
    private HitGeometry.Contact lastContact;

    /** Punto y dirección del último contacto resuelto por esta instancia, o {@code null}. */
    HitGeometry.Contact lastContact() {
        return lastContact;
    }

    /**
     * Parry: el barrido de la katana, mientras corta, toca un arma enemiga
     * peligrosa o una bala. Resuelve el ataque enemigo / refleja la bala antes
     * de que lleguen a herir al jugador.
     */
    void resolveParries(World world, List<Player> players, List<Enemy> enemies, List<Bullet> bullets) {
        for (Player player : players) {
            HitGeometry.Sweep katana = player.weaponSweep();
            if (katana.isEmpty()) {
                continue;
            }
            Point2D.Double strike = player.strikeDirection();
            for (Enemy enemy : enemies) {
                HitGeometry.Sweep weapon = enemy.weaponSweep();
                if (weapon.isEmpty()) {
                    continue;
                }
                HitGeometry.Contact contact = HitGeometry.sweepHitsSweep(katana, weapon, strike.x, strike.y);
                if (contact == null) {
                    continue;
                }
                applyWeaponParry(world, player, enemy, contact);
            }
            for (Bullet bullet : bullets) {
                if (!bullet.isAlive() || bullet.isReflected()) {
                    continue;
                }
                HitGeometry.Contact contact = HitGeometry.sweepHitsSegment(katana, bullet.parrySegment(), strike.x, strike.y);
                if (contact == null || bulletHitsBodyFirst(bullet, player, contact)) {
                    continue;
                }
                applyBulletParry(world, player, bullet, contact);
            }
        }
    }

    /** Golpes cuerpo a cuerpo (y dash del ninja) de los enemigos contra el cuerpo de cada jugador. */
    void resolveEnemyAttacks(World world, List<Player> players, List<Enemy> enemies) {
        for (Enemy enemy : enemies) {
            HitGeometry.Sweep weapon = enemy.weaponSweep();
            if (weapon.isEmpty()) {
                continue;
            }
            for (Player player : players) {
                if (player.isOutOfReach()) {
                    continue;
                }
                HitGeometry.Contact contact = HitGeometry.sweepHitsBody(weapon, player.bodySegments(), enemy.facing, 0);
                if (contact == null) {
                    continue;
                }
                applyEnemyHitPlayer(world, enemy, player, contact);
            }
        }
    }

    /** Balas (barridas desde su posición del paso anterior) contra las cápsulas de cuerpo. */
    void resolveBullets(World world, List<Player> players, List<Enemy> enemies, List<Bullet> bullets) {
        for (Bullet bullet : bullets) {
            if (!bullet.isAlive()) {
                continue;
            }
            Segment path = bullet.bodySegment();
            double speed = Math.hypot(bullet.speedX(), bullet.speedY());
            double dirX = speed > 0 ? bullet.speedX() / speed : 1;
            double dirY = speed > 0 ? bullet.speedY() / speed : 0;
            if (bullet.isReflected()) {
                for (Enemy enemy : enemies) {
                    if (!enemy.isAlive()) {
                        continue;
                    }
                    HitGeometry.Contact contact = HitGeometry.segmentHitsBody(path, enemy.bodySegments(), dirX, dirY);
                    if (contact != null) {
                        applyBulletHitEnemy(world, bullet, enemy, contact);
                        break;
                    }
                }
            } else {
                // Una bala solo puede alcanzar a un jugador: al primero que toca su cuerpo.
                for (Player player : players) {
                    if (!player.isAlive() || player.isOutOfReach()) {
                        continue;
                    }
                    HitGeometry.Contact contact = HitGeometry.segmentHitsBody(path, player.bodySegments(), dirX, dirY);
                    if (contact == null) {
                        continue;
                    }
                    applyBulletHitPlayer(world, bullet, player, contact);
                    break;
                }
            }
        }
    }

    /** Ataques del jugador (barrido de `.arma`) contra las cápsulas de cuerpo de cada enemigo. */
    void resolvePlayerAttacks(World world, List<Player> players, List<Enemy> enemies) {
        for (Player player : players) {
            HitGeometry.Sweep katana = player.weaponSweep();
            if (katana.isEmpty()) {
                continue;
            }
            Point2D.Double strike = player.strikeDirection();
            for (Enemy enemy : enemies) {
                if (!enemy.isAlive()) {
                    continue;
                }
                HitGeometry.Contact contact = HitGeometry.sweepHitsBody(katana, enemy.bodySegments(), strike.x, strike.y);
                if (contact == null) {
                    continue;
                }
                // Un golpe que ya le ha dado no se puede parryar a mitad: el barrido dura varios pasos.
                if (!player.hasHit(enemy) && enemy.blocksPlayerAttack(player)) {
                    applyEnemyBlockedPlayer(world, player, enemy, contact);
                    break;
                }
                if (player.registerHit(enemy)) {
                    applyPlayerHitEnemy(world, player, enemy, contact);
                }
            }
        }
    }

    /**
     * ¿La bala toca el cuerpo del jugador antes de llegar al punto de parry a lo largo
     * de su trayectoria en este paso? Evita parar por la espalda una bala que ya atravesó
     * el tronco antes de rozar la katana por delante.
     */
    private static boolean bulletHitsBodyFirst(Bullet bullet, Player player, HitGeometry.Contact parryContact) {
        if (!player.isAlive() || player.isOutOfReach()) {
            return false;
        }
        Segment path = bullet.bodySegment();
        double speed = Math.hypot(bullet.speedX(), bullet.speedY());
        double dirX = speed > 0 ? bullet.speedX() / speed : 1;
        double dirY = speed > 0 ? bullet.speedY() / speed : 0;
        HitGeometry.Contact bodyHit = HitGeometry.segmentHitsBody(path, player.bodySegments(), dirX, dirY);
        if (bodyHit == null) {
            return false;
        }
        double bodyAlong = (bodyHit.x() - path.x0()) * dirX + (bodyHit.y() - path.y0()) * dirY;
        double parryAlong = (parryContact.x() - path.x0()) * dirX + (parryContact.y() - path.y0()) * dirY;
        return bodyAlong < parryAlong - 1e-3;
    }

    // ---- Puntos únicos de aplicación de impacto (con punto de contacto y dirección) ----

    private void applyWeaponParry(World world, Player player, Enemy enemy, HitGeometry.Contact contact) {
        lastContact = contact;
        player.parryWith(enemy);
        enemy.attackResolved();
        world.parryEnemy(enemy);
        world.clashAt(contact.x(), contact.y(), contact.dirX(), contact.dirY(), false, world.indexOf(player));
    }

    private void applyBulletParry(World world, Player player, Bullet bullet, HitGeometry.Contact contact) {
        lastContact = contact;
        bullet.reflect();
        player.parryWith(bullet.getShooter());
        world.popup("PARRY", player);
        world.clashAt(contact.x(), contact.y(), bullet.speedX(), bullet.speedY(), true, world.indexOf(player));
    }

    private void applyEnemyHitPlayer(World world, Enemy enemy, Player player, HitGeometry.Contact contact) {
        lastContact = contact;
        Player.HitOutcome outcome = player.receiveAttack(enemy, enemy.centerX(), enemy.attackDamageScaled(),
                enemy.attackPush());
        switch (outcome) {
            case PERFECT_DODGE -> {
                enemy.attackResolved();
                world.popup("¡ESQUIVA PERFECTA!", player);
                enemy.dashedThrough(player, true);
            }
            case HIT -> {
                player.setHitDirection(contact.dirX(), contact.dirY());
                enemy.attackLanded();
            }
            case AVOIDED -> {
                // Se esquiva solo mientras dura el dash: si el golpe sigue activo al acabar, aún puede dar.
                enemy.dashedThrough(player, false);
            }
        }
    }

    private void applyBulletHitPlayer(World world, Bullet bullet, Player player, HitGeometry.Contact contact) {
        lastContact = contact;
        switch (player.receiveAttack(bullet.getShooter(), bullet.getX(), bullet.getDamage(), 1)) {
            case PERFECT_DODGE -> world.popup("¡ESQUIVA PERFECTA!", player);
            case HIT -> {
                player.setHitDirection(bullet.speedX(), bullet.speedY());
                world.bulletHitCharacter(contact.x(), contact.y(), bullet.speedX(), bullet.speedY());
                bullet.destroy();
            }
            case AVOIDED -> {
                // La bala sigue su camino.
            }
        }
    }

    private void applyBulletHitEnemy(World world, Bullet bullet, Enemy enemy, HitGeometry.Contact contact) {
        lastContact = contact;
        bullet.destroy();
        enemy.takeBullet(bullet.speedX(), bullet.speedY());
        enemy.setHitDirection(bullet.speedX(), bullet.speedY());
        world.bulletHitCharacter(contact.x(), contact.y(), bullet.speedX(), bullet.speedY());
        world.parryEnemy(enemy);
    }

    private void applyEnemyBlockedPlayer(World world, Player player, Enemy enemy, HitGeometry.Contact contact) {
        lastContact = contact;
        player.attackParried();
        world.popup("PARRY", enemy);
    }

    private void applyPlayerHitEnemy(World world, Player player, Enemy enemy, HitGeometry.Contact contact) {
        lastContact = contact;
        Point2D.Double strike = player.strikeDirection();
        enemy.setLastAttacker(world.indexOf(player));
        if (enemy.strikeAway(strike.x, strike.y)) {
            enemy.setHitDirection(strike.x, strike.y);
            return; // Cae de un golpe hacia donde iba (el dron): sin vida ni estamina.
        }
        boolean wasBroken = enemy.isBroken();
        int direction = enemy.centerX() >= player.centerX() ? 1 : -1;
        if (player.isFinisher()) {
            enemy.takeFinisher(player.attackDamage(), player.attackStaminaLoss(), direction, player.attackKnockback());
        } else {
            enemy.takeHit(player.attackDamage(), player.attackStaminaLoss(), direction, player.attackKnockback());
        }
        enemy.setHitDirection(strike.x, strike.y);
        world.announceBreak(enemy, wasBroken);
    }
}
