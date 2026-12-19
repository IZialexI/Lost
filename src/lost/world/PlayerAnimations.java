package lost.world;

import lost.sprite.Animation;

/**
 * Las animaciones del jugador y cuál toca según hacia dónde va la acción.
 * Qué está haciendo en cada momento lo decide {@link Player}.
 */
final class PlayerAnimations {

    static final Animation IDLE = load("quieto");
    static final Animation WALK = load("andar");
    static final Animation RUN = load("correr");
    /** Andar hacia atrás en guardia; se dibuja hacia delante y el camino la pasa al revés. */
    static final Animation BACKPEDAL = load("andar_atras");
    /** Darse la vuelta al acabar el retroceso, ya mirando al lado nuevo. */
    static final Animation TURN = load("girar");
    /** Voltereta hacia atrás: saltar mientras se retrocede. */
    static final Animation BACKFLIP = load("voltereta");
    static final Animation JUMP = load("saltar");
    static final Animation FALL = load("caer");
    static final Animation CROUCH = load("agacharse");
    static final Animation CROUCH_WALK = load("agachado_andar");
    static final Animation SLIDE = load("deslizar");
    static final Animation WALL = load("pared");
    static final Animation WALL_UP = load("pared_subir");
    static final Animation WALL_DOWN = load("pared_bajar");
    static final Animation CHARGE = load("cargar");
    static final Animation HEAL = load("curar");
    static final Animation THROW = load("lanzar");
    static final Animation HURT = load("golpeado");
    static final Animation DOWNED = load("abatido");
    /** Pirueta con dos tajos: atacar corriendo. */
    static final Animation RUN_ATTACK = load("ataque_carrera");
    /** Remates desde un conducto: tirar de alguien por la rejilla, caer con la katana por delante y clavarse abajo. */
    static final Animation DUCT_PULL = load("conducto_agarrar");
    static final Animation DUCT_FALL = load("conducto_caer");
    static final Animation DUCT_LAND = load("conducto_rematar");
    static final Animation HOOK_THROW = load("gancho_lanzar");
    static final Animation HOOK_PULL = load("gancho_tiron");
    static final Animation KICK = load("patada");

    private static final Animation DASH_SIDE = load("dash");
    private static final Animation DASH_DIAGONAL_UP = load("dash_diagonal_arriba");
    private static final Animation DASH_UP = load("dash_arriba");
    private static final Animation DASH_DIAGONAL_DOWN = load("dash_diagonal_abajo");
    private static final Animation DASH_DOWN = load("dash_abajo");
    private static final Animation DASH_IN_PLACE = load("dash_sitio");
    /** Pirueta: el dash hacia la espalda mientras se retrocede. */
    private static final Animation DASH_BACK = load("dash_atras");

    /** Un golpe distinto por cada paso del combo. */
    /** El combo, en dos versiones que se alternan: cambia el dibujo de los dos primeros golpes, no sus tiempos ni su daño. */
    private static final Animation[][] COMBOS = { { load("ataque1"), load("ataque2"), load("ataque3") },
            { load("ataque1b"), load("ataque2b"), load("ataque3") } };
    private static final Animation ATTACK_UP = load("ataque_arriba");
    private static final Animation ATTACK_DOWN = load("ataque_abajo");
    private static final Animation ATTACK_FROM_WALL = load("ataque_pared");

    // Estela del golpe, dibujada aparte del cuerpo porque sale en cualquier dirección.
    private static final Animation SLASH_SIDE = Animation.load("efectos/tajo_frente");
    private static final Animation SLASH_DIAGONAL_UP = Animation.load("efectos/tajo_diagonal_arriba");
    private static final Animation SLASH_UP = Animation.load("efectos/tajo_arriba");
    private static final Animation SLASH_DIAGONAL_DOWN = Animation.load("efectos/tajo_diagonal_abajo");
    private static final Animation SLASH_DOWN = Animation.load("efectos/tajo_abajo");

    private PlayerAnimations() {
    }

    /**
     * El dash hacia esa dirección; (0, 0) es en el sitio.
     *
     * @param backward va hacia la espalda sin girarse: pirueta hacia atrás.
     */
    static Animation dash(double dirX, double dirY, boolean backward) {
        if (backward) {
            return DASH_BACK;
        }
        if (dirX == 0 && dirY == 0) {
            return DASH_IN_PLACE;
        }
        return toward(dirX, dirY, DASH_SIDE, DASH_DIAGONAL_UP, DASH_UP, DASH_DIAGONAL_DOWN, DASH_DOWN);
    }

    /**
     * El golpe normal. Las diagonales usan los del combo, que ya barren de
     * arriba abajo; solo arriba y abajo rectos tienen el suyo.
     */
    static Animation attack(int variant, int comboStep, double dirX, double dirY, boolean fromWall, boolean onGround) {
        if (fromWall) {
            return ATTACK_FROM_WALL;
        }
        Animation combo = COMBOS[variant][comboStep];
        // El golpe hacia abajo se da encogido en el aire: de pie en el suelo no pega.
        return toward(dirX, dirY, combo, combo, ATTACK_UP, combo, onGround ? combo : ATTACK_DOWN);
    }

    /** La estela del golpe hacia esa dirección. */
    static Animation slash(double dirX, double dirY) {
        return toward(dirX, dirY, SLASH_SIDE, SLASH_DIAGONAL_UP, SLASH_UP, SLASH_DIAGONAL_DOWN, SLASH_DOWN);
    }

    /** Elige entre cinco direcciones; las otras tres son estas mismas en espejo. */
    private static Animation toward(double dirX, double dirY, Animation side, Animation diagonalUp, Animation up,
            Animation diagonalDown, Animation down) {
        boolean sideways = Math.abs(dirX) >= Player.DIAGONAL_THRESHOLD;
        if (dirY <= -Player.DIAGONAL_THRESHOLD) {
            return sideways ? diagonalUp : up;
        }
        if (dirY >= Player.DIAGONAL_THRESHOLD) {
            return sideways ? diagonalDown : down;
        }
        return side;
    }

    private static Animation load(String name) {
        return Animation.load("jugador/" + name);
    }
}
