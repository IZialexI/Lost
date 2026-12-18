package juego.level;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Los datos de una pantalla, tal como vienen de su fichero en
 * {@code res/niveles/}: solo datos, sin lógica de juego. Quien juega con
 * ellos es {@link juego.world.World}; quien los lee, {@link LevelParser}.
 * <p>
 * Coordenadas en píxeles de pantalla, con la Y hacia abajo y el (0, 0) en la
 * esquina de arriba a la izquierda del nivel. Las posiciones de personajes y
 * decorados son las de sus <b>pies</b> (centro abajo), que es lo cómodo al
 * colocarlos.
 *
 * @param name     nombre que se enseña en el HUD.
 * @param width    ancho del nivel: la cámara no pasa de aquí.
 * @param height   alto del nivel.
 * @param next     fichero de la pantalla siguiente, o {@code null} si es la última hecha (fin de la demo).
 * @param far      tema del fondo lejano (la ciudad).
 * @param start    pies del jugador al empezar.
 * @param blocks   todo lo sólido, con su material y si se puede agarrar.
 * @param cameras  zonas de cámara fija.
 * @param sections tramos en orden; cada uno con su punto de control.
 * @param rooms    habitaciones: el aviso de un enemigo que entra en combate no pasa de una a otra.
 * @param enemies  enemigos y dónde aparecen.
 * @param elevator el ascensor que termina la pantalla, o {@code null}.
 * @param backdrops tramos del fondo medio, cada uno con su tema.
 * @param decor    decorado sin colisión de la capa de juego.
 */
public record Level(String name, double width, double height, String next, String far, Point2D.Double start,
        List<Block> blocks, List<CameraZone> cameras, List<Section> sections, List<Room> rooms,
        List<EnemySpawn> enemies, Elevator elevator, List<Backdrop> backdrops, List<Decor> decor) {

    /** Cómo se ve un sólido. Las paredes y los suelos se distinguen por la textura; lo invisible no se pinta. */
    public enum Material { FLOOR, WALL, PLATFORM, CEILING, INVISIBLE }

    /** Tipos de enemigo que puede tener un nivel (en el fichero: ligero, pesado, ninja). */
    public enum EnemyType { LIGHT_GUARD, HEAVY_GUARD, NINJA }

    /** Un sólido. {@code grabbable}: sus bordes se pueden agarrar con el gancho. */
    public record Block(Rectangle2D.Double box, Material material, boolean grabbable) {
    }

    /** Mientras el jugador está en {@code area}, la cámara se centra en {@code center}. */
    public record CameraZone(Rectangle2D.Double area, Point2D.Double center) {
    }

    /**
     * Un tramo del nivel. Al entrar en {@code checkpoint} se guarda como punto
     * de control: reintentando se vuelve a {@code respawn} y solo vuelven los
     * enemigos de este tramo y los siguientes.
     */
    public record Section(String name, Rectangle2D.Double checkpoint, Point2D.Double respawn) {
    }

    /** Una habitación: su área y el tramo al que pertenece. */
    public record Room(Rectangle2D.Double area, int section) {
    }

    /**
     * Un enemigo del nivel.
     *
     * @param section tramo al que pertenece (-1 si el nivel no tiene tramos).
     * @param room    habitación, índice en {@link Level#rooms()}, o -1 si no es de ninguna.
     * @param facing  hacia dónde mira al aparecer (1 derecha, -1 izquierda).
     * @param patrolLeft  sin activar, patrulla entre estas dos x (centro de los pies); {@code NaN} si se queda quieto.
     */
    public record EnemySpawn(EnemyType type, double x, double feetY, int section, int room, int facing,
            double patrolLeft, double patrolRight) {

        public boolean patrols() {
            return !Double.isNaN(patrolLeft);
        }
    }

    /** El ascensor: se abre al limpiar de enemigos su tramo ({@code section}). */
    public record Elevator(Rectangle2D.Double area, int section) {
    }

    /**
     * Un tramo horizontal del fondo medio, entre {@code fromX} y {@code toX}
     * del nivel. {@code floorY}: el suelo del tramo; las plantas del fondo se
     * alinean con él para que no parezcan flotar.
     */
    public record Backdrop(double fromX, double toX, String theme, double floorY) {
    }

    /** Decorado sin colisión: {@code type} es el dibujo; (x, feetY), sus pies. */
    public record Decor(String type, double x, double feetY) {
    }
}
