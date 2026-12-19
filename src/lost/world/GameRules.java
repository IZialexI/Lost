package lost.world;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;

import lost.input.DeviceType;
import lost.level.Level;

/**
 * Lo que cambia de un modo de juego a otro dentro de la partida: qué
 * enemigos salen y cuándo, cuándo revive un abatido, qué dice el HUD y cuándo
 * se acaba la pantalla. {@link World} hace lo común (mover, combatir,
 * dibujar) y le pregunta a estas reglas lo demás.
 */
interface GameRules {

    /** Al crear el mundo, con el jugador 1 ya dentro: pone los primeros enemigos. */
    void start(World world);

    /** Cada paso, después del combate y de quitar a los muertos. */
    void update(World world, double dt);

    /** Dónde aparece el jugador {@code index} (0 o 1) al entrar; pies. */
    Point2D.Double spawnPoint(World world, int index);

    /** Texto del HUD arriba a la derecha («Ronda 3», el nombre de la zona...). */
    String hudText();

    /**
     * Avisos extra del HUD que pinta el modo (en Entrenamiento, el botón que
     * abre su menú), después del texto del modo. La mayoría de los modos no
     * pinta nada.
     */
    default void renderHud(Graphics2D g, DeviceType device, int width) {
    }

    /** Lo que estas reglas pintan en el mundo (el ascensor), ya con la cámara aplicada. */
    default void renderScene(Graphics2D g, double clock) {
    }

    /** Las luces que dan estas reglas en este fotograma (el ascensor). */
    default void collectLights(Lighting lighting, double clock) {
    }

    /**
     * La cinemática en marcha, o {@code null}. Mientras dure, manda ella: los
     * jugadores siguen su guion, nadie hiere a nadie y no hay HUD.
     */
    default EscapeCutscene cutscene() {
        return null;
    }

    /** Ronda alcanzada; 0 en los modos sin rondas. */
    default int round() {
        return 0;
    }

    /** ¿Se ha terminado la pantalla (no por morir)? */
    default boolean isComplete() {
        return false;
    }

    /** Tramo del último punto de control alcanzado: desde ahí se reintenta. */
    default int checkpoint() {
        return 0;
    }

    /** Ha muerto de un golpe ruidoso uno que no estaba en combate: a los cercanos les llega el aviso. */
    default void loudKill(World world, Enemy victim) {
    }

    /**
     * Un jugador se mete en un escondite o en un conducto (aún no está dentro: se le puede ver). Los enemigos que lo
     * ven esperan junto a las {@code exits} (puntos del suelo); si nadie lo ve, pierden su rastro.
     */
    default void playerHid(World world, Player player, List<Point2D.Double> exits) {
    }

    /** ¿Nadie puede verla ahora aunque esté a la vista? (recién reaparecida en un punto de control). */
    default boolean isConcealed(Player player) {
        return false;
    }

    /** Enemigos pedidos desde fuera; solo el modo Entrenamiento los encola, el resto lo ignora. */
    default void request(Map<Level.EnemyType, Integer> counts) {
    }
}
