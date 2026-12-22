package lost.world;

/**
 * Coordina la sensación táctil de cada contacto: parada al impacto ({@link HitStop}),
 * chispas direccionales ({@link Effects}) y reacción visual del golpeado ({@link HitReaction}).
 * <p>
 * {@link World} solo deja llamadas de una línea en los puntos donde ocurre un golpe,
 * un parry o una bala: cuando se integre el nuevo resolutor de colisiones por cápsulas,
 * bastará mover estas llamadas allí con el punto exacto y la dirección del contacto.
 */
final class HitFeedback {

    private final HitStop hitStop;
    private final Effects effects;

    HitFeedback(HitStop hitStop, Effects effects) {
        this.hitStop = hitStop;
        this.effects = effects;
    }

    /** Golpe sobre un enemigo (espada, dash especial, bala devuelta, derribo, patada...). */
    void onEnemyHit(Enemy enemy, double x, double y, double dirX, double dirY, Entity.Impact impact, boolean guarded) {
        if (impact == Entity.Impact.NONE) {
            return;
        }
        boolean heavy = impact == Entity.Impact.HEAVY || impact == Entity.Impact.FATAL;
        double recoil = heavy ? HitReaction.HEAVY_RECOIL : HitReaction.LIGHT_RECOIL;
        enemy.hitReaction.trigger(dirX, dirY, recoil, true);

        int sparks = switch (impact) {
            case LIGHT -> guarded ? 8 : 5;
            case HEAVY -> 12;
            case FATAL -> 16;
            case NONE -> 0;
        };
        effects.hitSparks(x, y, dirX, dirY, sparks, heavy);

        HitStop.Kind stop = switch (impact) {
            case LIGHT -> HitStop.Kind.LIGHT;
            case HEAVY -> HitStop.Kind.HEAVY;
            case FATAL -> HitStop.Kind.KILL;
            case NONE -> null;
        };
        hitStop.trigger(stop);
    }

    /** Golpe sobre un jugador (arma enemiga o bala). */
    void onPlayerHit(Player player, double x, double y, double dirX, double dirY, Entity.Impact impact) {
        if (impact == Entity.Impact.NONE || impact == Entity.Impact.LIGHT) {
            return;
        }
        player.hitReaction.trigger(dirX, dirY, HitReaction.HEAVY_RECOIL, false);
        effects.hitSparks(x, y, dirX, dirY, impact == Entity.Impact.FATAL ? 14 : 9, true);
        // Si es mortal ya actúa el frenado dramático del mundo (DEATH_TIME / DOWNED_TIME).
        if (impact != Entity.Impact.FATAL) {
            hitStop.trigger(HitStop.Kind.PLAYER_HIT);
        }
    }

    /** Parry de la espada contra arma enemiga o bala (o desvío con el dash especial). */
    void onParry(double x, double y, double dirX, double dirY, boolean bullet) {
        effects.deflect(x, y, dirX, dirY, bullet);
        hitStop.trigger(HitStop.Kind.PARRY);
    }

    /** Caída sobre un enemigo desde una rejilla de conducto (remate sigiloso: chispas sin alargar la caída). */
    void onDuctDropImpact(double x, double y) {
        effects.hitSparks(x, y, 0, 1, 10, true);
    }
}
