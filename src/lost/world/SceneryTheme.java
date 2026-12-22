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
            new Color(44, 48, 76), new Color(110, 118, 162), new Color(18, 20, 36), FixtureStyle.CORPORATE);
    private static final SceneryTheme IND = new SceneryTheme("ind",
            new Color(52, 50, 62), new Color(118, 108, 118), new Color(20, 19, 26), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme OFI = new SceneryTheme("ofi",
            new Color(42, 46, 68), new Color(104, 110, 146), new Color(16, 18, 30), FixtureStyle.CORPORATE);
    private static final SceneryTheme SRV = new SceneryTheme("srv",
            new Color(34, 42, 62), new Color(88, 110, 144), new Color(14, 18, 30), FixtureStyle.LAB);
    private static final SceneryTheme ALM = new SceneryTheme("alm",
            new Color(54, 48, 56), new Color(120, 108, 112), new Color(22, 19, 24), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme GAL = new SceneryTheme("ofi",
            new Color(46, 38, 56), new Color(112, 96, 126), new Color(18, 14, 24), FixtureStyle.HAZARD);
    private static final SceneryTheme FIN = new SceneryTheme("fin",
            new Color(44, 42, 72), new Color(112, 108, 158), new Color(16, 15, 30), FixtureStyle.CORPORATE);
    private static final SceneryTheme LAB = new SceneryTheme("lab",
            new Color(48, 58, 74), new Color(122, 140, 164), new Color(20, 26, 36), FixtureStyle.LAB);
    private static final SceneryTheme PAT = new SceneryTheme("pat",
            new Color(48, 52, 64), new Color(112, 118, 136), new Color(18, 20, 28), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme EJE = new SceneryTheme("eje",
            new Color(56, 44, 52), new Color(156, 128, 92), new Color(22, 16, 22), FixtureStyle.EXECUTIVE);
    private static final SceneryTheme EXT = new SceneryTheme("ext",
            new Color(46, 48, 64), new Color(112, 116, 140), new Color(18, 20, 30), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme ARN = new SceneryTheme("arn",
            new Color(46, 48, 72), new Color(112, 116, 152), new Color(18, 19, 32), FixtureStyle.INDUSTRIAL);
    private static final SceneryTheme ENT = new SceneryTheme("ent",
            new Color(42, 54, 72), new Color(102, 134, 164), new Color(16, 22, 32), FixtureStyle.LAB);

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
