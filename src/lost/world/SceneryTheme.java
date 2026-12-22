package lost.world;

import java.awt.Color;

import lost.level.Level;

/**
 * Identidad visual por zona del nivel: qué familia de texturas usa cada tramo
 * para sus suelos, paredes y plataformas, cómo se rematan los bordes y qué
 * luminaria de techo corresponde al entorno.
 * <p>
 * Se deduce del tema de fondo ({@link Level.Backdrop#theme()}) y del nombre
 * del nivel, sin tocar los ficheros {@code .nivel}.
 */
final class SceneryTheme {

    /** Estilo de luminaria de techo para {@link Lighting#renderFixtures}. */
    enum FixtureStyle { CORPORATE, INDUSTRIAL, LAB, EXECUTIVE, HAZARD }

    private final String textureFamily;
    private final Color bracketColor;
    private final Color bracketHighlight;
    private final Color undersideColor;
    private final FixtureStyle fixtureStyle;

    private SceneryTheme(String textureFamily, Color bracketColor, Color bracketHighlight,
            Color undersideColor, FixtureStyle fixtureStyle) {
        this.textureFamily = textureFamily;
        this.bracketColor = bracketColor;
        this.bracketHighlight = bracketHighlight;
        this.undersideColor = undersideColor;
        this.fixtureStyle = fixtureStyle;
    }

    private static final SceneryTheme CORP = new SceneryTheme("base",
            new Color(40, 52, 74), new Color(102, 126, 158), new Color(16, 22, 34), FixtureStyle.CORPORATE);
    private static final SceneryTheme IND = new SceneryTheme("ind",
            new Color(44, 52, 62), new Color(108, 118, 128), new Color(18, 22, 28), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme OFI = new SceneryTheme("ofi",
            new Color(38, 48, 68), new Color(96, 116, 146), new Color(15, 20, 30), FixtureStyle.CORPORATE);
    private static final SceneryTheme SRV = new SceneryTheme("srv",
            new Color(34, 46, 66), new Color(86, 114, 148), new Color(14, 20, 32), FixtureStyle.LAB);
    private static final SceneryTheme ALM = new SceneryTheme("alm",
            new Color(48, 50, 58), new Color(114, 112, 118), new Color(18, 20, 26), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme GAL = new SceneryTheme("ofi",
            new Color(44, 42, 60), new Color(106, 102, 132), new Color(18, 16, 26), FixtureStyle.HAZARD);
    private static final SceneryTheme FIN = new SceneryTheme("fin",
            new Color(40, 48, 72), new Color(104, 118, 158), new Color(16, 19, 32), FixtureStyle.CORPORATE);
    private static final SceneryTheme LAB = new SceneryTheme("lab",
            new Color(36, 58, 58), new Color(94, 142, 134), new Color(14, 26, 28), FixtureStyle.LAB);
    private static final SceneryTheme PAT = new SceneryTheme("pat",
            new Color(40, 56, 56), new Color(98, 132, 124), new Color(16, 24, 26), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme EJE = new SceneryTheme("eje",
            new Color(58, 44, 38), new Color(168, 134, 86), new Color(24, 17, 16), FixtureStyle.EXECUTIVE);
    private static final SceneryTheme EXT = new SceneryTheme("ext",
            new Color(42, 50, 66), new Color(104, 118, 142), new Color(16, 20, 30), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme ARN = new SceneryTheme("arn",
            new Color(44, 50, 70), new Color(106, 118, 150), new Color(16, 20, 32), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme ENT = new SceneryTheme("ent",
            new Color(38, 56, 70), new Color(96, 136, 160), new Color(15, 24, 32), FixtureStyle.LAB);

    /**
     * Tema efectivo de un tramo: Entrenamiento tiene su propio estilo aunque su
     * {@code .nivel} pida {@code arena}, para distinguirse de Supervivencia.
     */
    static String resolveTheme(Level level, String backdropTheme) {
        if ("arena".equals(backdropTheme) && "Entrenamiento".equals(level.name())) {
            return "entrenamiento";
        }
        return backdropTheme;
    }

    /** Tema visual correspondiente a un nombre de fondo efectivo. */
    static SceneryTheme of(String effectiveTheme) {
        return switch (effectiveTheme) {
            case "vestibulo", "atrio" -> CORP;
            case "mantenimiento", "hueco" -> IND;
            case "oficinas" -> OFI;
            case "servidores" -> SRV;
            case "almacen" -> ALM;
            case "galeria", "pasillo" -> GAL;
            case "sala_final" -> FIN;
            case "laboratorio" -> LAB;
            case "patio" -> PAT;
            case "ejecutiva", "atico" -> EJE;
            case "fachada", "azotea" -> EXT;
            case "entrenamiento" -> ENT;
            case "arena" -> ARN;
            default -> CORP;
        };
    }

    /** Tema visual en una coordenada X del nivel (para sólidos y lámparas). */
    static SceneryTheme at(Level level, double worldX) {
        for (Level.Backdrop b : level.backdrops()) {
            if (worldX >= b.fromX() && worldX < b.toX()) {
                return of(resolveTheme(level, b.theme()));
            }
        }
        if (!level.backdrops().isEmpty()) {
            Level.Backdrop last = worldX < level.backdrops().get(0).fromX()
                    ? level.backdrops().get(0) : level.backdrops().get(level.backdrops().size() - 1);
            return of(resolveTheme(level, last.theme()));
        }
        return CORP;
    }

    String textureFamily() {
        return textureFamily;
    }

    Color bracketColor() {
        return bracketColor;
    }

    Color bracketHighlight() {
        return bracketHighlight;
    }

    Color undersideColor() {
        return undersideColor;
    }

    FixtureStyle fixtureStyle() {
        return fixtureStyle;
    }
}
