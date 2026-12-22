package lost.level;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lee una pantalla de {@code res/niveles/<nombre>.nivel}: texto simple, una
 * orden por línea, para poder hacer pantallas sin tocar código. El formato
 * está documentado en {@code docs/DISENO.md} («Formato de los niveles»).
 * <p>
 * Las órdenes {@code sala}, {@code oleada}, {@code enemigo}, {@code ascensor} y {@code salida} se refieren al
 * último {@code seccion} (y los enemigos, a la última {@code sala}), así el
 * fichero se lee de arriba abajo como se juega. Un error dice la línea.
 */
public final class LevelParser {

    /** Carpeta de los niveles dentro de los recursos. */
    private static final String FOLDER = "/niveles/";

    private String name = "";
    private String subtitle = "";
    private double width;
    private double height;
    private String next;
    private String far = "ciudad";
    private String music;
    private Point2D.Double start;
    private final List<Level.Block> blocks = new ArrayList<>();
    private final List<Level.CameraZone> cameras = new ArrayList<>();
    private final List<Level.Section> sections = new ArrayList<>();
    private final List<Level.Room> rooms = new ArrayList<>();
    private final List<Level.EnemySpawn> enemies = new ArrayList<>();
    private Level.Elevator elevator;
    private final List<Level.Backdrop> backdrops = new ArrayList<>();
    private final List<Level.Decor> decor = new ArrayList<>();
    private final List<Level.Ambient> ambients = new ArrayList<>();
    private final List<Level.Light> lights = new ArrayList<>();
    private Level.Exit exit;
    private final List<Level.Rain> rains = new ArrayList<>();
    private final List<Level.Hideout> hideouts = new ArrayList<>();
    private final List<Level.Duct> ducts = new ArrayList<>();
    private final List<Level.Cover> covers = new ArrayList<>();
    private final List<Level.Glass> glasses = new ArrayList<>();
    private final List<Level.CombatNode> nodes = new ArrayList<>();
    private final List<Level.Laser> lasers = new ArrayList<>();
    private final List<Level.ElectricFloor> electricFloors = new ArrayList<>();
    private final List<Level.SteamJet> steamJets = new ArrayList<>();
    /** Oleada en curso: los enemigos que vengan son de ella. Vuelve a 1 al empezar otra sección. */
    private int wave = 1;
    /** Sala en curso: los enemigos que vengan son de ella. Se cierra al empezar otra sección. */
    private int room = -1;

    private LevelParser() {
    }

    /** ¿Existe el fichero de ese nivel? El encadenado lo mira antes de cargar la pantalla siguiente. */
    public static boolean exists(String file) {
        return LevelParser.class.getResource(FOLDER + file + ".nivel") != null;
    }

    /** Carga el nivel {@code res/niveles/<file>.nivel}. */
    public static Level load(String file) {
        String path = FOLDER + file + ".nivel";
        try (InputStream in = LevelParser.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No existe el nivel " + path);
            }
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Lee un nivel a partir de su texto; {@code source} solo sirve para los mensajes de error. */
    public static Level parse(String text, String source) {
        LevelParser parser = new LevelParser();
        String[] lines = text.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            int comment = lines[i].indexOf('#');
            String clean = (comment >= 0 ? lines[i].substring(0, comment) : lines[i]).trim();
            if (clean.isEmpty()) {
                continue;
            }
            try {
                parser.command(clean.split("\\s+"));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(source + ":" + (i + 1) + ": " + e.getMessage(), e);
            }
        }
        return parser.build(source);
    }

    private void command(String[] words) {
        switch (words[0].toLowerCase(Locale.ROOT)) {
            case "nombre" -> name = String.join(" ", List.of(words).subList(1, words.length));
            case "subtitulo", "subtítulo" -> subtitle = String.join(" ", List.of(words).subList(1, words.length));
            case "tamano", "tamaño" -> {
                width = number(words, 1);
                height = number(words, 2);
            }
            case "siguiente" -> next = words[1].equals("fin") ? null : words[1];
            case "lejano" -> far = words[1];
            case "musica", "música" -> music = words[1];
            case "jugador" -> start = new Point2D.Double(number(words, 1), number(words, 2));
            case "solido", "sólido" -> blocks.add(block(words));
            case "camara", "cámara" -> cameras.add(new Level.CameraZone(rect(words, 1),
                    new Point2D.Double(number(words, 5), number(words, 6))));
            case "seccion", "sección" -> {
                // El punto de control llega con «control»; hasta entonces, el de la sección anterior.
                sections.add(new Level.Section(words[1], null, null));
                room = -1;
                wave = 1;
            }
            case "control" -> {
                Level.Section last = currentSection(words[0]);
                Rectangle2D.Double area = rect(words, 1);
                sections.set(sections.size() - 1, new Level.Section(last.name(), area,
                        new Point2D.Double(area.getCenterX(), area.getMaxY())));
            }
            case "sala" -> {
                currentSection(words[0]);
                rooms.add(new Level.Room(rect(words, 1), sections.size() - 1));
                room = rooms.size() - 1;
            }
            case "enemigo" -> enemies.add(enemy(words));
            case "ascensor" -> {
                currentSection(words[0]);
                elevator = new Level.Elevator(rect(words, 1), sections.size() - 1);
            }
            case "oleada" -> {
                currentSection(words[0]);
                wave = (int) number(words, 1);
            }
            case "salida" -> {
                currentSection(words[0]);
                exit = new Level.Exit(rect(words, 1), sections.size() - 1);
            }
            case "lluvia" -> rains.add(new Level.Rain(number(words, 1), number(words, 2)));
            case "fondo" -> backdrops.add(new Level.Backdrop(number(words, 1), number(words, 2), words[3],
                    words.length > 4 ? number(words, 4) : Double.NaN));
            case "ambiente" -> ambients.add(new Level.Ambient(number(words, 1), number(words, 2), number(words, 3),
                    words.length > 4 ? color(words[4]) : 0x080a18));
            case "luz" -> lights.add(light(words));
            case "escondite" -> hideouts.add(new Level.Hideout(hideoutType(words[1]), number(words, 2), number(words, 3)));
            case "conducto" -> ducts.add(duct(words));
            case "rejilla" -> grate(number(words, 1), number(words, 2));
            case "cobertura" -> covers.add(cover(words));
            case "cristal" -> glasses.add(glass(words));
            case "nodo" -> nodes.add(combatNode(words));
            case "laser", "láser" -> lasers.add(laser(words));
            case "suelo_elec" -> electricFloors.add(electricFloor(words));
            case "vapor" -> steamJets.add(steamJet(words));
            case "decorado" -> decor.add(new Level.Decor(words[1], number(words, 2), number(words, 3)));
            default -> throw new IllegalArgumentException("orden desconocida «" + words[0] + "»");
        }
    }

    /** Grosor de la chapa de un conducto, hueco de una rejilla y lo mínimo de chapa entre ella y el extremo. */
    public static final double DUCT_PLATE = 12;
    public static final double GRATE_WIDTH = 64;
    private static final double GRATE_MARGIN = 40;
    /** El interior de un conducto: cabe Eclipse agachada (34), no de pie (64). */
    private static final double DUCT_MIN_INSIDE = 46;
    private static final double DUCT_MAX_INSIDE = 50;

    /** Tiempo mínimo de apagado (para que quepa la fase de aviso visible ≥ 0,45 s). */
    public static final double LASER_WARN_TIME = 0.50;
    public static final double ELECTRIC_WARN_TIME = 0.55;
    public static final double STEAM_WARN_TIME = 0.50;

    /** {@code cobertura x y ancho alto}: parapeto bajo (alto de 20 a 56 px, ancho ≥ 16). */
    private static Level.Cover cover(String[] words) {
        Rectangle2D.Double box = rect(words, 1);
        if (box.width < 16 || box.height < 20 || box.height > 56) {
            throw new IllegalArgumentException("cobertura: ancho ≥ 16 y alto entre 20 y 56");
        }
        return new Level.Cover(box);
    }

    /** {@code cristal x y ancho alto}: panel rompible (ancho ≥ 8, alto ≥ 16). */
    private static Level.Glass glass(String[] words) {
        Rectangle2D.Double box = rect(words, 1);
        if (box.width < 8 || box.height < 16) {
            throw new IllegalArgumentException("cristal: ancho ≥ 8 y alto ≥ 16");
        }
        return new Level.Glass(box);
    }

    /** {@code nodo x pies [energia|pulso]}: objeto de combate apoyado en el suelo. */
    private static Level.CombatNode combatNode(String[] words) {
        double x = number(words, 1);
        double feetY = number(words, 2);
        Level.NodeType type = Level.NodeType.ENERGY;
        if (words.length > 3) {
            type = switch (words[3].toLowerCase(Locale.ROOT)) {
                case "energia", "energía" -> Level.NodeType.ENERGY;
                case "pulso" -> Level.NodeType.PULSE;
                default -> throw new IllegalArgumentException("tipo de nodo desconocido «" + words[3] + "» (energia o pulso)");
            };
        }
        return new Level.CombatNode(type, x, feetY);
    }

    /** {@code laser x1 y1 x2 y2 encendido apagado [fase]}. */
    private static Level.Laser laser(String[] words) {
        double x1 = number(words, 1);
        double y1 = number(words, 2);
        double x2 = number(words, 3);
        double y2 = number(words, 4);
        if (Math.hypot(x2 - x1, y2 - y1) < 16) {
            throw new IllegalArgumentException("laser: largo mínimo de 16 px");
        }
        double on = number(words, 5);
        double off = number(words, 6);
        double phase = words.length > 7 ? number(words, 7) : 0;
        validateCycle("laser", on, off, LASER_WARN_TIME);
        return new Level.Laser(x1, y1, x2, y2, on, off, phase);
    }

    /** {@code suelo_elec x y ancho encendido apagado [fase]}. */
    private static Level.ElectricFloor electricFloor(String[] words) {
        double x = number(words, 1);
        double y = number(words, 2);
        double w = number(words, 3);
        if (w < 24) {
            throw new IllegalArgumentException("suelo_elec: ancho mínimo de 24 px");
        }
        double on = number(words, 4);
        double off = number(words, 5);
        double phase = words.length > 6 ? number(words, 6) : 0;
        validateCycle("suelo_elec", on, off, ELECTRIC_WARN_TIME);
        return new Level.ElectricFloor(x, y, w, on, off, phase);
    }

    /** {@code vapor x y arriba|abajo|izq|der largo encendido apagado [fase]}. */
    private static Level.SteamJet steamJet(String[] words) {
        double x = number(words, 1);
        double y = number(words, 2);
        if (words.length <= 3) {
            throw new IllegalArgumentException("falta la dirección en «vapor»");
        }
        Level.Direction dir = switch (words[3].toLowerCase(Locale.ROOT)) {
            case "arriba" -> Level.Direction.UP;
            case "abajo" -> Level.Direction.DOWN;
            case "izq", "izquierda" -> Level.Direction.LEFT;
            case "der", "derecha" -> Level.Direction.RIGHT;
            default -> throw new IllegalArgumentException("dirección de vapor desconocida «" + words[3] + "» (arriba, abajo, izq o der)");
        };
        double length = number(words, 4);
        if (length < 40) {
            throw new IllegalArgumentException("vapor: largo mínimo de 40 px");
        }
        double on = number(words, 5);
        double off = number(words, 6);
        double phase = words.length > 7 ? number(words, 7) : 0;
        validateCycle("vapor", on, off, STEAM_WARN_TIME);
        return new Level.SteamJet(x, y, dir, length, on, off, phase);
    }

    private static void validateCycle(String name, double on, double off, double minWarn) {
        if (on <= 0) {
            throw new IllegalArgumentException(name + ": el tiempo encendido debe ser > 0");
        }
        if (off < 0 || (off > 0 && off < minWarn)) {
            throw new IllegalArgumentException(name + ": el tiempo apagado debe ser 0 (fijo) o ≥ " + minWarn + " s para el aviso");
        }
    }

    /** {@code conducto x y ancho alto [cerrado_izq] [cerrado_der]}. */
    private static Level.Duct duct(String[] words) {
        Rectangle2D.Double box = rect(words, 1);
        double inside = box.height - 2 * DUCT_PLATE;
        if (inside < DUCT_MIN_INSIDE || inside > DUCT_MAX_INSIDE) {
            throw new IllegalArgumentException("el alto de un conducto va de 70 a 74");
        }
        boolean left = false;
        boolean right = false;
        for (int i = 5; i < words.length; i++) {
            switch (words[i]) {
                case "cerrado_izq" -> left = true;
                case "cerrado_der" -> right = true;
                default -> throw new IllegalArgumentException("se esperaba cerrado_izq o cerrado_der, no «" + words[i] + "»");
            }
        }
        return new Level.Duct(box, left, right, new ArrayList<>());
    }

    /** {@code rejilla x y}: en el suelo del conducto (ya escrito) que pasa por ahí. */
    private void grate(double x, double y) {
        for (Level.Duct duct : ducts) {
            Rectangle2D.Double box = duct.box();
            if (Math.abs(box.getMaxY() - DUCT_PLATE - y) < 1 && x - GRATE_WIDTH / 2 >= box.x + GRATE_MARGIN
                    && x + GRATE_WIDTH / 2 <= box.getMaxX() - GRATE_MARGIN) {
                duct.grates().add(new Level.Grate(x, y));
                return;
            }
        }
        throw new IllegalArgumentException("la rejilla no cae en el suelo de ningún conducto (a 40 px de sus extremos)");
    }

    /** {@code solido x y ancho alto [material] [noagarre]}; sin material, sale de la forma. */
    private Level.Block block(String[] words) {
        Rectangle2D.Double box = rect(words, 1);
        Level.Material material = null;
        boolean grabbable = true;
        for (int i = 5; i < words.length; i++) {
            switch (words[i]) {
                case "suelo" -> material = Level.Material.FLOOR;
                case "pared" -> material = Level.Material.WALL;
                case "plataforma" -> material = Level.Material.PLATFORM;
                case "techo" -> material = Level.Material.CEILING;
                case "invisible" -> material = Level.Material.INVISIBLE;
                case "noagarre" -> grabbable = false;
                default -> throw new IllegalArgumentException("material desconocido «" + words[i] + "»");
            }
        }
        if (material == null) {
            // Lo alto es pared, lo fino plataforma y el resto un bloque de suelo.
            material = box.height >= 120 ? Level.Material.WALL
                    : box.height <= 24 ? Level.Material.PLATFORM : Level.Material.FLOOR;
        }
        return new Level.Block(box, material, grabbable);
    }

    /**
     * {@code enemigo <tipo> <x> <pies> [mira] [patrulla <x1> <x2> | quieto]}. Sin {@code patrulla} los de Historia reciben
     * una ronda automática por su superficie; {@code quieto} es para quien debe quedarse parado.
     * En el {@code dron}, que vuela, {@code <pies>} es la altura de su centro.
     */
    private Level.EnemySpawn enemy(String[] words) {
        int facing = -1;
        double left = Double.NaN;
        double right = Double.NaN;
        boolean still = false;
        int i = 4;
        if (i < words.length && !words[i].equals("patrulla") && !words[i].equals("quieto")) {
            facing = (int) Math.signum(number(words, i));
            i++;
        }
        if (i < words.length) {
            if (words[i].equals("quieto")) {
                still = true;
            } else if (words[i].equals("patrulla")) {
                left = Math.min(number(words, i + 1), number(words, i + 2));
                right = Math.max(number(words, i + 1), number(words, i + 2));
            } else {
                throw new IllegalArgumentException("se esperaba «patrulla» o «quieto» y no «" + words[i] + "»");
            }
        }
        return new Level.EnemySpawn(enemyType(words[1]), number(words, 2), number(words, 3), sections.size() - 1, room,
                facing, left, right, wave, still);
    }

    /** {@code luz radial|techo x y radio rrggbb intensidad [neon|averia]}. */
    private static Level.Light light(String[] words) {
        Level.LightType type = switch (words[1]) {
            case "radial" -> Level.LightType.RADIAL;
            case "techo" -> Level.LightType.CEILING;
            default -> throw new IllegalArgumentException("tipo de luz desconocido «" + words[1] + "»");
        };
        double intensity = number(words, 6);
        if (intensity < 0 || intensity > 1) {
            throw new IllegalArgumentException("la intensidad va de 0 a 1");
        }
        Level.Flicker flicker = Level.Flicker.NONE;
        if (words.length > 7) {
            flicker = switch (words[7]) {
                case "neon", "neón" -> Level.Flicker.NEON;
                case "averia", "avería" -> Level.Flicker.FAILURE;
                default -> throw new IllegalArgumentException("parpadeo desconocido «" + words[7] + "»");
            };
        }
        return new Level.Light(type, number(words, 2), number(words, 3), number(words, 4), color(words[5]), intensity, flicker);
    }

    /** Un color como {@code rrggbb} (sin «#»: en el fichero eso empieza un comentario). */
    private static int color(String word) {
        if (!word.matches("[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("color «" + word + "»: se espera rrggbb, p. ej. ffc080");
        }
        return Integer.parseInt(word, 16);
    }

    private static Level.HideoutType hideoutType(String word) {
        for (Level.HideoutType type : Level.HideoutType.values()) {
            if (type.word().equals(word)) {
                return type;
            }
        }
        throw new IllegalArgumentException("escondite desconocido «" + word + "» (contenedor, armario o taquilla)");
    }

    private static Level.EnemyType enemyType(String word) {
        return switch (word) {
            case "ligero" -> Level.EnemyType.LIGHT_GUARD;
            case "pesado" -> Level.EnemyType.HEAVY_GUARD;
            case "ninja" -> Level.EnemyType.NINJA;
            case "dron" -> Level.EnemyType.DRONE;
            default -> throw new IllegalArgumentException("enemigo desconocido «" + word + "»");
        };
    }

    private Level.Section currentSection(String command) {
        if (sections.isEmpty()) {
            throw new IllegalArgumentException("«" + command + "» antes de la primera «seccion»");
        }
        return sections.getLast();
    }

    private static Rectangle2D.Double rect(String[] words, int from) {
        return new Rectangle2D.Double(number(words, from), number(words, from + 1),
                number(words, from + 2), number(words, from + 3));
    }

    private static double number(String[] words, int index) {
        if (index >= words.length) {
            throw new IllegalArgumentException("faltan números en «" + words[0] + "»");
        }
        return Double.parseDouble(words[index]);
    }

    private Level build(String source) {
        if (width <= 0 || height <= 0 || start == null) {
            throw new IllegalArgumentException(source + ": faltan «tamano» o «jugador»");
        }
        for (Level.Section section : sections) {
            if (section.checkpoint() == null) {
                throw new IllegalArgumentException(source + ": la sección «" + section.name() + "» no tiene «control»");
            }
        }
        // Un fondo sin suelo dicho se alinea con el de la salida del jugador.
        backdrops.replaceAll(b -> Double.isNaN(b.floorY()) ? new Level.Backdrop(b.fromX(), b.toX(), b.theme(), start.y) : b);
        return new Level(name, subtitle, width, height, next, far, start, List.copyOf(blocks), List.copyOf(cameras),
                List.copyOf(sections), List.copyOf(rooms), List.copyOf(enemies), elevator,
                List.copyOf(backdrops), List.copyOf(decor), List.copyOf(ambients), List.copyOf(lights), exit, List.copyOf(rains), music, List.copyOf(hideouts),
                ducts.stream().map(d -> new Level.Duct(d.box(), d.closedLeft(), d.closedRight(), List.copyOf(d.grates()))).toList(),
                List.copyOf(covers), List.copyOf(glasses), List.copyOf(nodes), List.copyOf(lasers),
                List.copyOf(electricFloors), List.copyOf(steamJets));
    }
}
