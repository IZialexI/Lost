package lost.level;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Los datos de una pantalla, tal como vienen de su fichero en
 * {@code res/niveles/}: solo datos, sin lógica de juego. Quien juega con
 * ellos es {@link lost.world.World}; quien los lee, {@link LevelParser}.
 * <p>
 * Coordenadas en píxeles de pantalla, con la Y hacia abajo y el (0, 0) en la
 * esquina de arriba a la izquierda del nivel. Las posiciones de personajes y
 * decorados son las de sus <b>pies</b> (centro abajo), que es lo cómodo al
 * colocarlos.
 *
 * @param name     nombre que se enseña en el HUD.
 * @param subtitle texto pequeño del rótulo de entrada a la pantalla (puede estar vacío).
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
 * @param ambients oscuridad ambiente por tramo horizontal (vacío: el nivel no se oscurece).
 * @param lights   fuentes de luz fijas.
 * @param exit     salida que lanza la cinemática final, o {@code null}.
 * @param music    pista de {@code res/musica/} que suena en la pantalla, o {@code null}.
 * @param rains    tramos horizontales a la intemperie, donde llueve.
 * @param hideouts escondites donde Eclipse puede meterse (contenedor, armario, taquilla).
 * @param ducts    conductos de ventilación, con sus rejillas.
 * @param covers   coberturas bajas tácticas (bloquean balas y vista al agacharse detrás).
 * @param glasses  paneles de cristal rompibles (bloquean paso y balas hasta romperse).
 * @param nodes    objetos de combate (nodos de energía o pulso que detonan al golpearlos o dispararles).
 * @param lasers   haces láser que alternan encendido, apagado y aviso.
 * @param electricFloors tramos de suelo electrificado cíclicos.
 * @param steamJets chorros de vapor intermitentes (empujan y tapan visión).
 */
public record Level(String name, String subtitle, double width, double height, String next, String far, Point2D.Double start,
        List<Block> blocks, List<CameraZone> cameras, List<Section> sections, List<Room> rooms,
        List<EnemySpawn> enemies, Elevator elevator, List<Backdrop> backdrops, List<Decor> decor,
        List<Ambient> ambients, List<Light> lights, Exit exit, List<Rain> rains, String music, List<Hideout> hideouts,
        List<Duct> ducts, List<Cover> covers, List<Glass> glasses, List<CombatNode> nodes, List<Laser> lasers,
        List<ElectricFloor> electricFloors, List<SteamJet> steamJets) {

    /** Cómo se ve un sólido. Las paredes y los suelos se distinguen por la textura; lo invisible no se pinta. */
    public enum Material { FLOOR, WALL, PLATFORM, CEILING, INVISIBLE }

    /** Tipos de enemigo que puede tener un nivel (en el fichero: ligero, pesado, ninja, dron). */
    public enum EnemyType { LIGHT_GUARD, HEAVY_GUARD, NINJA, DRONE }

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
     * Un enemigo del nivel. {@code feetY} es la y de los pies; en el dron, que vuela, es la altura de su centro.
     *
     * @param section tramo al que pertenece (-1 si el nivel no tiene tramos).
     * @param room    habitación, índice en {@link Level#rooms()}, o -1 si no es de ninguna.
     * @param facing  hacia dónde mira al aparecer (1 derecha, -1 izquierda).
     * @param wave   oleada dentro de su tramo: la 1 está desde el principio; las demás llegan, ya en combate, al caer la anterior.
     * @param patrolLeft  sin activar, patrulla entre estas dos x (centro de los pies); {@code NaN} si no tiene ronda escrita
     *                    (en Historia recibe una automática, salvo si es {@code still}).
     * @param still       {@code quieto} en el nivel: se queda parado, sin ronda automática.
     */
    public record EnemySpawn(EnemyType type, double x, double feetY, int section, int room, int facing,
            double patrolLeft, double patrolRight, int wave, boolean still) {

        public boolean patrols() {
            return !Double.isNaN(patrolLeft);
        }
    }

    /** El ascensor: se abre al limpiar de enemigos su tramo ({@code section}). */
    public record Elevator(Rectangle2D.Double area, int section) {
    }

    /** La salida al aire libre: limpio su tramo ({@code section}), entrar en ella lanza la cinemática final. */
    public record Exit(Rectangle2D.Double area, int section) {
    }

    /** Un escondite de este {@code type} (contenedor, armario o taquilla) con los pies de quien se esconde en ({@code x}, {@code feetY}). */
    public record Hideout(HideoutType type, double x, double feetY) {
    }

    /** Qué escondites hay: el contenedor es bajo y ancho; el armario y la taquilla, altos. */
    public enum HideoutType {
        CONTAINER("contenedor"), CABINET("armario"), LOCKER("taquilla");

        private final String word;

        HideoutType(String word) {
            this.word = word;
        }

        /** Como se escribe en el nivel y en el nombre del dibujo ({@code escondite_<word>.png}). */
        public String word() {
            return word;
        }
    }

    /**
     * Un conducto de ventilación: el tubo de chapa que ocupa {@code box}, colgado de un techo o de una losa. La
     * boca de cada lado va abierta salvo que se cierre (si da a una pared).
     */
    public record Duct(Rectangle2D.Double box, boolean closedLeft, boolean closedRight, List<Grate> grates) {
    }

    /** Una rejilla en el suelo de un conducto: centrada en {@code x}, con su cara de arriba en {@code y}. */
    public record Grate(double x, double y) {
    }

    /** Entre estas dos x llueve. */
    public record Rain(double fromX, double toX) {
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

    /**
     * Oscuridad ambiente de un tramo horizontal: {@code darkness} de 0 (a plena
     * luz) a 1 (negro) y su {@code rgb}, el tono de esa oscuridad.
     */
    public record Ambient(double fromX, double toX, double darkness, int rgb) {
    }

    /** Cómo es una luz: radial (un foco redondo) o de techo (un cono hacia abajo). */
    public enum LightType { RADIAL, CEILING }

    /** Parpadeo de una luz: ninguno, neón que titila o avería que se va del todo a ratos. */
    public enum Flicker { NONE, NEON, FAILURE }

    /**
     * Una luz fija. {@code radius} es el alcance (en el cono, su largo);
     * {@code intensity}, de 0 a 1.
     */
    public record Light(LightType type, double x, double y, double radius, int rgb, double intensity, Flicker flicker) {
    }

    /** Cobertura baja táctica: bloquea balas y vista al agacharse detrás; se puede saltar encima. */
    public record Cover(Rectangle2D.Double box) {
    }

    /** Panel de cristal rompible: bloquea paso y balas mientras está entero; deja ver a través. */
    public record Glass(Rectangle2D.Double box) {
    }

    /** Tipo de objeto de combate: energía (descarga dañina + aturdimiento) o pulso (PEM rompe-estamina). */
    public enum NodeType {
        ENERGY("energia"), PULSE("pulso");

        private final String word;

        NodeType(String word) {
            this.word = word;
        }

        public String word() {
            return word;
        }
    }

    /** Objeto de combate apoyado en el suelo en ({@code x}, {@code feetY}) (centro de la base). */
    public record CombatNode(NodeType type, double x, double feetY) {
    }

    /**
     * Haz láser entre ({@code x1}, {@code y1}) y ({@code x2}, {@code y2}).
     * {@code offTime == 0} significa fijo; si es positivo, los últimos 0,50 s son aviso visible.
     */
    public record Laser(double x1, double y1, double x2, double y2, double onTime, double offTime, double phase) {
    }

    /**
     * Tramo de suelo electrificado en la cara superior ({@code x}, {@code y}) de ancho {@code width}.
     * {@code offTime == 0} significa fijo; si es positivo, los últimos 0,55 s son aviso visible.
     */
    public record ElectricFloor(double x, double y, double width, double onTime, double offTime, double phase) {
    }

    /** Dirección cardinal de un chorro de vapor. */
    public enum Direction {
        UP("arriba", 0, -1), DOWN("abajo", 0, 1), LEFT("izq", -1, 0), RIGHT("der", 1, 0);

        private final String word;
        private final int dx;
        private final int dy;

        Direction(String word, int dx, int dy) {
            this.word = word;
            this.dx = dx;
            this.dy = dy;
        }

        public String word() {
            return word;
        }

        public int dx() {
            return dx;
        }

        public int dy() {
            return dy;
        }
    }

    /**
     * Chorro de vapor desde la boquilla ({@code x}, {@code y}) en {@code direction} con alcance {@code length}.
     * {@code offTime == 0} significa fijo; si es positivo, los últimos 0,50 s son aviso visible.
     */
    public record SteamJet(double x, double y, Direction direction, double length, double onTime, double offTime, double phase) {
    }
}
