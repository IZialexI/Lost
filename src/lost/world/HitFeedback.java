package lost.world;

import lost.input.Rumble;

/**
 * Coordina la sensación táctil de cada contacto: parada al impacto ({@link HitStop}),
 * chispas direccionales ({@link Effects}), reacción visual del golpeado ({@link HitReaction})
 * y vibración del mando ({@link Rumble}).
 * <p>
 * {@link World} solo deja llamadas de una línea en los puntos donde ocurre un golpe,
 * un parry o una bala: cuando se integre el nuevo resolutor de colisiones por cápsulas,
 * bastará mover estas llamadas allí con el punto exacto y la dirección del contacto.
 */
final class HitFeedback {

    private final HitStop hitStop;
    private final Effects effects;
    private Rumble rumble = Rumble.NONE;

    HitFeedback(HitStop hitStop, Effects effects) {
        this.hitStop = hitStop;
        this.effects = effects;
    }

    void setRumble(Rumble rumble) {
        this.rumble = rumble == null ? Rumble.NONE : rumble;
    }

    /** Golpe sobre un enemigo (espada, dash especial, bala devuelta, derribo, patada...). */
    void onEnemyHit(Enemy enemy, double x, double y, double dirX, double dirY, Entity.Impact impact, boolean guarded,
            int playerIndex) {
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

        Rumble.Pulse pulse = switch (impact) {
            case LIGHT -> Rumble.Pulse.HIT;
            case HEAVY -> Rumble.Pulse.HEAVY_HIT;
            case FATAL -> Rumble.Pulse.KILL;
            case NONE -> null;
        };
        pulse(playerIndex, pulse);
    }

    /** Golpe sobre un jugador (arma enemiga o bala). */
    void onPlayerHit(Player player, double x, double y, double dirX, double dirY, Entity.Impact impact, int playerIndex) {
        if (impact == Entity.Impact.NONE || impact == Entity.Impact.LIGHT) {
            return;
        }
        player.hitReaction.trigger(dirX, dirY, HitReaction.HEAVY_RECOIL, false);
        effects.hitSparks(x, y, dirX, dirY, impact == Entity.Impact.FATAL ? 14 : 9, true);
        // Si es mortal ya actúa el frenado dramático del mundo (DEATH_TIME / DOWNED_TIME).
        if (impact != Entity.Impact.FATAL) {
            hitStop.trigger(HitStop.Kind.PLAYER_HIT);
        }
        pulse(playerIndex, Rumble.Pulse.PLAYER_HIT);
    }

    /** Parry de la espada contra arma enemiga o bala (o desvío con el dash especial). */
    void onParry(double x, double y, double dirX, double dirY, boolean bullet, int playerIndex) {
        effects.deflect(x, y, dirX, dirY, bullet);
        hitStop.trigger(HitStop.Kind.PARRY);
        pulse(playerIndex, Rumble.Pulse.PARRY);
    }

    /** Disparo cerca de un jugador (guardia ligero o dron). */
    void onNearbyShot(int playerIndex) {
        pulse(playerIndex, Rumble.Pulse.NEARBY_SHOT);
    }

    /** Bala que impacta en un personaje (distinto del agujero en la pared y del desvío por espada). */
    void onBulletHitCharacter(double x, double y, double dirX, double dirY) {
        effects.hitSparks(x, y, dirX, dirY, 7, false);
    }

    /** Onda expansiva al golpear el suelo. */
    void onShockwave(int playerIndex) {
        pulse(playerIndex, Rumble.Pulse.HEAVY_HIT);
    }

    /** Explosión de un dron: se nota en todos los mandos. */
    void onExplosion() {
        pulse(-1, Rumble.Pulse.KILL);
    }

    /** Caída sobre un enemigo desde una rejilla de conducto (remate sigiloso: chispas sin alargar la caída). */
    void onDuctDropImpact(double x, double y) {
        effects.hitSparks(x, y, 0, 1, 10, true);
        pulse(-1, Rumble.Pulse.HEAVY_HIT);
    }

    /** Rotura de un panel de cristal: destello cian y pulso breve en el mando. */
    void onGlassBreak(double x, double y, double dirX, double dirY, int playerIndex) {
        effects.deflect(x, y, dirX, dirY, true);
        pulse(playerIndex, Rumble.Pulse.HIT);
    }

    /** Detonación de un nodo de combate (energía o pulso): parada ligera, chispas y vibración fuerte. */
    void onPropBlast(double x, double y, boolean emp, int playerIndex) {
        if (emp) {
            effects.deflect(x, y, 0, -1, true);
        } else {
            effects.hitSparks(x, y, 0, -1, 14, true);
        }
        hitStop.trigger(HitStop.Kind.LIGHT);
        pulse(playerIndex, Rumble.Pulse.HEAVY_HIT);
    }

    /** Contacto de un jugador con un peligro ambiental activo (láser o suelo electrificado). */
    void onHazardHit(double x, double y, double dirX, double dirY, int playerIndex) {
        effects.hitSparks(x, y, dirX, dirY, 10, true);
        pulse(playerIndex, Rumble.Pulse.PLAYER_HIT);
    }

    private void pulse(int playerIndex, Rumble.Pulse pulse) {
        if (pulse != null && GameOptions.vibration()) {
            rumble.play(playerIndex, pulse);
        }
    }
}
