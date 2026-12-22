package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Shape;
import java.util.List;

import lost.input.Action;
import lost.input.DeviceType;
import lost.ui.Fonts;
import lost.ui.Glyphs;
import lost.ui.MenuPainter;

/**
 * Interfaz en partida (HUD) y tarjetas sobre la acción: bloques de estado de
 * cada jugador (vida en celdas en chaflán, barra de poder, barra de
 * lanzamiento, iconos de recarga estilo Cyberpunk 2077 y etiqueta coop),
 * placa del modo/ronda arriba a la derecha, avisos contextuales en mundo,
 * franja inferior compacta de controles y tarjetas de ronda, avisos y caído.
 * <p>
 * Vive aparte de {@link World} para mantener separada la presentación del
 * estado de juego y con un coste de pintado mínimo (formas vectoriales ligeras
 * y colores preasignados).
 */
final class Hud {

    private static final Color PLATE_BG = new Color(0x06, 0x09, 0x14, 196);
    private static final Color PLATE_BG_DOWN = new Color(0x14, 0x07, 0x0C, 200);
    private static final Color P1_ACCENT = MenuPainter.VIOLET;
    private static final Color P2_ACCENT = new Color(0xFF, 0x96, 0x32);
    private static final Color P1_BORDER = new Color(0xA8, 0x55, 0xFF, 125);
    private static final Color P2_BORDER = new Color(0xFF, 0x96, 0x32, 130);
    private static final Color CRIT_BORDER = new Color(0xF0, 0x46, 0x5A, 200);

    private static final Color HEART_FULL = new Color(230, 60, 80);
    private static final Color HEART_HIGHLIGHT = new Color(0xFF, 0x92, 0xA2, 165);
    private static final Color HEART_EMPTY = new Color(40, 32, 46, 220);
    private static final Color HEART_BORDER = new Color(0xF0, 0x46, 0x5A, 110);

    private static final Color POWER_FULL = new Color(0xA8, 0x55, 0xFF);
    private static final Color POWER_READY = new Color(0x40, 0xE8, 0xFF);
    private static final Color POWER_EMPTY = new Color(32, 28, 54, 225);

    private static final Color THROW_FULL = new Color(0x3C, 0xD8, 0xC8);
    private static final Color THROW_DIM = new Color(0x2A, 0x86, 0x84);
    private static final Color THROW_EMPTY = new Color(22, 44, 50, 225);

    private static final Color NOTCH_CUT = new Color(0x06, 0x09, 0x14);
    private static final Color COOLDOWN_FILL = new Color(0x40, 0xF0, 0xFF, 115);
    private static final Color COOLDOWN_BORDER = new Color(0x40, 0xF0, 0xFF, 175);
    private static final Color PROMPT_BG = new Color(0x06, 0x0A, 0x16, 222);
    private static final Color BOTTOM_BAR_BG = new Color(0x05, 0x08, 0x12, 198);
    private static final Color BOTTOM_BAR_LINE = new Color(0x40, 0xF0, 0xFF, 85);

    private static final Action[] BOTTOM_ACTIONS = {
        Action.JUMP, Action.ATTACK, Action.DASH, Action.CROUCH,
        Action.SPECIAL, Action.HEAL, Action.HOOK, Action.EXIT
    };

    private final int width;
    private final int height;

    Hud(int width, int height) {
        this.width = width;
        this.height = height;
    }

    /** Pinta todo el HUD de partida: placas de jugador, modo, avisos contextuales y franja inferior. */
    void render(Graphics2D g, DeviceType device, World world, List<Player> players,
            GameRules rules, Camera camera, List<Hideout> hideouts) {
        renderModeBadge(g, rules.hudText());
        rules.renderHud(g, device, width);

        boolean coop = players.size() > 1;
        int stride = 122;
        for (int i = 0; i < players.size(); i++) {
            renderPlayerPlate(g, players.get(i), i, coop, device, camera, 14 + i * stride);
        }

        renderHideoutPrompts(g, device, world, players, camera, hideouts);
        renderDuctPrompts(g, device, world, players, camera);
        renderBottomBar(g, device);
    }

    /** Placa superior derecha con la ronda o el nombre de la zona actual. */
    private void renderModeBadge(Graphics2D g, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        g.setFont(Fonts.text(24f));
        int textW = g.getFontMetrics().stringWidth(text);
        int badgeW = Math.max(150, textW + 38);
        int badgeH = 38;
        int x = width - badgeW - 18;
        int y = 14;
        MenuPainter.chamferPanel(g, x, y, badgeW, badgeH, 8, PLATE_BG, MenuPainter.BORDER_CYAN);
        g.setColor(MenuPainter.CYAN);
        g.fillRect(x + badgeW - 6, y + 7, 4, badgeH - 14);
        g.setColor(MenuPainter.TEXT);
        g.drawString(text, x + 16, y + 26);
    }

    /**
     * Bloque de estado de un jugador: encabezado con nombre y cifra de vida,
     * 6 celdas de vida en chaflán, barra de poder, barra de lanzamiento e
     * iconos de recarga (solo mientras recargan).
     */
    private void renderPlayerPlate(Graphics2D g, Player player, int index, boolean coop,
            DeviceType device, Camera camera, int top) {
        int x = 18;
        int plateW = 288;
        int plateH = 86;
        boolean alive = player.isAlive();
        boolean lowHealth = alive && player.getHealth() <= 2.0;
        Color accent = index == 0 ? P1_ACCENT : P2_ACCENT;
        Color border = !alive || lowHealth ? CRIT_BORDER : (index == 0 ? P1_BORDER : P2_BORDER);

        MenuPainter.chamferPanel(g, x, top, plateW, plateH, 10, alive ? PLATE_BG : PLATE_BG_DOWN, border);
        g.setColor(alive ? accent : MenuPainter.CRIMSON);
        g.fillRect(x + 2, top + 8, 4, plateH - 16);

        // Encabezado compacto: nombre del personaje y estado/vida.
        g.setFont(Fonts.text(19f));
        String tag = coop ? (index == 0 ? "P1 · ECLIPSE" : "P2 · JUGADOR 2") : "ECLIPSE";
        g.setColor(alive ? accent : MenuPainter.CRIMSON);
        g.drawString(tag, x + 14, top + 18);

        String hpText = alive ? formatHealth(player.getHealth()) : "ABATIDO";
        g.setColor(alive ? (lowHealth ? MenuPainter.CRIMSON : MenuPainter.IDLE) : MenuPainter.CRIMSON);
        int hpW = g.getFontMetrics().stringWidth(hpText);
        g.drawString(hpText, x + plateW - hpW - 14, top + 18);

        // Celdas de vida inclinadas (6 segmentos, soportan fracciones por curación).
        int cellX = x + 16;
        int cellY = top + 25;
        int cellW = 37;
        int cellH = 18;
        int cellGap = 6;
        int skew = 5;
        for (int i = 0; i < (int) Player.MAX_HEALTH; i++) {
            int cx = cellX + i * (cellW + cellGap);
            double fill = Math.clamp(player.getHealth() - i, 0, 1);
            drawHealthCell(g, cx, cellY, cellW, cellH, skew, fill);
        }

        // Barra de poder (especial / cura) y barra de lanzamiento.
        int labelX = x + 14;
        int barX = x + 48;
        int barW = plateW - 62;
        g.setFont(Fonts.text(16f));
        boolean specialReady = player.getPower() >= Player.SPECIAL_COST;
        g.setColor(specialReady ? POWER_READY : MenuPainter.DIM);
        g.drawString("ESP", labelX, top + 61);
        drawSegmentedBar(g, barX, top + 50, barW, 12, player.getPower(), Player.MAX_POWER, Player.SPECIAL_COST,
                specialReady ? POWER_READY : POWER_FULL, POWER_EMPTY);

        boolean throwReady = player.canThrow();
        g.setColor(throwReady ? THROW_FULL : MenuPainter.DIM);
        g.drawString("LAN", labelX, top + 77);
        drawSegmentedBar(g, barX, top + 67, barW, 9, player.getThrowPower(), Player.MAX_THROW_POWER, Player.THROW_COST,
                throwReady ? THROW_FULL : THROW_DIM, THROW_EMPTY);

        // Iconos de recarga debajo de la placa: solo se muestran mientras recargan.
        renderCooldownIcons(g, player, x, top + plateH + 6);

        // Avisos de contraataque tras esquiva perfecta, encima del personaje.
        if (player.isCounterAvailable()) {
            renderCounterPrompts(g, player, device, camera);
        }
    }

    /** Una celda de vida en paralelogramo, con relleno parcial limpio y brillo superior. */
    private static void drawHealthCell(Graphics2D g, int x, int y, int w, int h, int skew, double fill) {
        Polygon slot = new Polygon(
                new int[] { x + skew, x + w + skew, x + w, x },
                new int[] { y, y, y + h, y + h }, 4);
        g.setColor(HEART_EMPTY);
        g.fillPolygon(slot);
        if (fill > 0) {
            Shape oldClip = g.getClip();
            g.clip(slot);
            int fillW = (int) Math.round((w + skew) * fill);
            g.setColor(HEART_FULL);
            g.fillRect(x, y, fillW, h);
            g.setColor(HEART_HIGHLIGHT);
            g.fillRect(x, y, fillW, 3);
            g.setClip(oldClip);
        }
        g.setColor(HEART_BORDER);
        g.drawPolygon(slot);
    }

    /** Barra horizontal con marco sutil y muescas cada {@code cost}. */
    private static void drawSegmentedBar(Graphics2D g, int x, int y, int w, int h,
            double value, double max, double cost, Color fill, Color empty) {
        g.setColor(empty);
        g.fillRect(x, y, w, h);
        int fillW = (int) Math.round(w * Math.clamp(value / max, 0, 1));
        if (fillW > 0) {
            g.setColor(fill);
            g.fillRect(x, y, fillW, h);
            g.setColor(new Color(255, 255, 255, 85));
            g.fillRect(x, y, fillW, 2);
        }
        g.setColor(NOTCH_CUT);
        for (double mark = cost; mark < max; mark += cost) {
            int mx = x + (int) Math.round(w * mark / max) - 1;
            g.fillRect(mx, y, 2, h);
        }
        g.setColor(new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 110));
        g.drawRect(x, y, w, h);
    }

    /** Iconos de recarga estilo Cyberpunk 2077: solo visibles mientras recargan. */
    private void renderCooldownIcons(Graphics2D g, Player player, int left, int y) {
        int x = left;
        if (player.getShockwaveCooldown() > 0) {
            x = drawCooldownTile(g, x, y, "ONDA", player.getShockwaveCooldown(), Player.SHOCKWAVE_COOLDOWN, true);
        }
        if (player.getHealCooldown() > 0) {
            drawCooldownTile(g, x, y, "CURA", player.getHealCooldown(), Player.HEAL_COOLDOWN, false);
        }
    }

    private static int drawCooldownTile(Graphics2D g, int x, int y, String label,
            double remaining, double total, boolean shockwave) {
        int tileW = 96;
        int tileH = 28;
        double ready = Math.clamp(1 - remaining / total, 0, 1);
        Polygon shape = MenuPainter.chamferRect(x, y, tileW, tileH, 5);
        g.setColor(PLATE_BG);
        g.fillPolygon(shape);

        // Progreso horizontal suave de izquierda a derecha dentro de la pastilla.
        Shape prev = g.getClip();
        g.clip(shape);
        g.setColor(COOLDOWN_FILL);
        g.fillRect(x, y, (int) Math.round(tileW * ready), tileH);
        g.setClip(prev);

        g.setColor(COOLDOWN_BORDER);
        g.drawPolygon(shape);

        // Icono vectorial mínimo a la izquierda.
        g.setColor(MenuPainter.CYAN);
        if (shockwave) {
            g.drawArc(x + 8, y + 7, 12, 12, 0, 180);
            g.drawArc(x + 11, y + 10, 6, 6, 0, 180);
        } else {
            g.fillRect(x + 12, y + 8, 3, 11);
            g.fillRect(x + 8, y + 12, 11, 3);
        }

        g.setFont(Fonts.text(18f));
        g.setColor(MenuPainter.TEXT);
        g.drawString(String.format("%.1fs", remaining), x + 26, y + 19);
        g.setFont(Fonts.text(15f));
        g.setColor(MenuPainter.IDLE);
        g.drawString(label, x + 59, y + 19);
        return x + tileW + 8;
    }

    /** Avisos de contraataque tras esquiva perfecta, enmarcados en pastilla legible. */
    private void renderCounterPrompts(Graphics2D g, Player player, DeviceType device, Camera camera) {
        int size = 28;
        int pillW = player.canThrow() ? 420 : 290;
        int pillH = 42;
        int px = (int) Math.clamp(player.centerX() - camera.viewX() - pillW / 2.0, 14, width - pillW - 14);
        int py = (int) Math.max(110, player.y - camera.viewY() - 96);
        MenuPainter.chamferPanel(g, px, py, pillW, pillH, 8, PROMPT_BG, MenuPainter.BORDER_CYAN);
        int x = px + 14;
        int gy = py + (pillH - size) / 2;
        x += Glyphs.drawPrompt(g, Action.ATTACK, "Golpear", device, x, gy, size) + 20;
        x += Glyphs.drawPrompt(g, Action.JUMP, "Rebotar", device, x, gy, size) + 20;
        if (player.canThrow()) {
            Glyphs.drawPrompt(g, Action.THROW, "Lanzar", device, x, gy, size);
        }
    }

    /** Avisos de «Esconderse» y «Salir» sobre los escondites, con fondo oscuro legible. */
    private void renderHideoutPrompts(Graphics2D g, DeviceType device, World world,
            List<Player> players, Camera camera, List<Hideout> hideouts) {
        if (world.isCutscene()) {
            return;
        }
        for (Player player : players) {
            if (!player.isAlive()) {
                continue;
            }
            for (Hideout hideout : hideouts) {
                boolean mine = hideout.occupant() == player;
                if (mine || hideout.isFree() && !player.isHidden() && hideout.isInFront(player)) {
                    String label = mine ? "Salir" : "Esconderse";
                    int pillW = mine ? 112 : 162;
                    int pillH = 38;
                    int px = (int) Math.clamp(hideout.x() - camera.viewX() - pillW / 2.0, 12, width - pillW - 12);
                    int py = (int) hideout.feetY() - camera.viewY() - 124;
                    MenuPainter.chamferPanel(g, px, py, pillW, pillH, 7, PROMPT_BG, MenuPainter.BORDER_VIOLET);
                    Glyphs.drawPrompt(g, Action.MOVE_UP, label, device, px + 12, py + 6, 26);
                }
            }
        }
    }

    /** Glifos de los remates desde conducto, en pastilla oscura para destacar sobre el escenario. */
    private void renderDuctPrompts(Graphics2D g, DeviceType device, World world,
            List<Player> players, Camera camera) {
        if (world.isCutscene()) {
            return;
        }
        for (Player player : players) {
            DuctTakedown.Option option = !player.isAlive() ? null : DuctTakedown.find(world, player);
            if (option == null) {
                continue;
            }
            int pillW = option.canPull() ? 316 : 196;
            int pillH = 38;
            int px = (int) Math.clamp(option.grate().x() - camera.viewX() - pillW / 2.0, 12, width - pillW - 12);
            int py = (int) option.duct().box().y - camera.viewY() - 40;
            MenuPainter.chamferPanel(g, px, py, pillW, pillH, 7, PROMPT_BG, MenuPainter.BORDER_CYAN);
            int x = px + 12;
            int gy = py + 6;
            if (option.canPull()) {
                x += Glyphs.drawPrompt(g, Action.ATTACK, "Subirlo", device, x, gy, 26) + 18;
            }
            x += Glyphs.draw(g, Action.MOVE_DOWN, device, x, gy, 26) + 4;
            Glyphs.drawPrompt(g, Action.ATTACK, "Caer encima", device, x, gy, 26);
        }
    }

    /**
     * Franja inferior compacta pegada al borde del suelo: mantiene todos los
     * glifos visibles y legibles sin invadir ni tapar la zona de acción.
     */
    private void renderBottomBar(Graphics2D g, DeviceType device) {
        int barH = 38;
        int top = height - barH;
        g.setColor(BOTTOM_BAR_BG);
        g.fillRect(0, top, width, barH);
        g.setColor(BOTTOM_BAR_LINE);
        g.fillRect(0, top, width, 1);

        int size = 24;
        int y = top + (barH - size) / 2;
        int x = 22;
        for (Action action : BOTTOM_ACTIONS) {
            String label = action == Action.EXIT ? "Pausa" : action.getLabel();
            x += Glyphs.drawPrompt(g, action, label, device, x, y, size) + 20;
        }
    }

    /** Tarjeta de jugador abatido en coop («Eclipse ha caído»), en el tercio superior. */
    void renderDowned(Graphics2D g, String text, double elapsed, double holdTime, double fadeTime) {
        double opacity = Math.min(1, 1 - (elapsed - holdTime) / fadeTime);
        if (text == null || opacity <= 0) {
            return;
        }
        int alpha = (int) Math.round(255 * Math.clamp(opacity, 0, 1));
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setFont(Fonts.text(44f));
            int textW = copy.getFontMetrics().stringWidth(text);
            int cardW = Math.max(400, textW + 84);
            int cardH = 66;
            int cardX = (width - cardW) / 2;
            int cardY = 176;
            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 11,
                    new Color(0x16, 0x06, 0x0C, (int) (220 * opacity)),
                    new Color(0xF0, 0x46, 0x5A, (int) (210 * opacity)));
            copy.setColor(new Color(0xF0, 0x46, 0x5A, alpha));
            copy.fillRect(cardX + 3, cardY + 10, 4, cardH - 20);
            copy.fillRect(cardX + cardW - 7, cardY + 10, 4, cardH - 20);
            copy.setColor(new Color(0, 0, 0, alpha));
            copy.drawString(text, cardX + (cardW - textW) / 2 + 2, cardY + 46 + 2);
            copy.setColor(new Color(0xFF, 0x70, 0x82, alpha));
            copy.drawString(text, cardX + (cardW - textW) / 2, cardY + 46);
        } finally {
            copy.dispose();
        }
    }

    /**
     * Tarjeta de aviso del modo («RONDA 2», «ASCENSOR ACTIVO», «REFUERZOS»,
     * «HELIPUERTO DESPEJADO») en la franja superior central, sin tapar la acción.
     */
    void renderAnnouncement(Graphics2D g, String text, double elapsed, double holdTime, double fadeTime) {
        if (text == null) {
            return;
        }
        double fadeOut = Math.min(1, 1 - (elapsed - holdTime) / fadeTime);
        if (fadeOut <= 0) {
            return;
        }
        double fadeIn = Math.min(1, elapsed / 0.18);
        double opacity = Math.clamp(Math.min(fadeIn, fadeOut), 0, 1);
        int alpha = (int) Math.round(255 * opacity);
        int slideY = (int) Math.round(-12 * (1 - fadeIn));
        boolean roundCard = text.startsWith("RONDA ");

        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setFont(Fonts.title(roundCard ? 30f : 26f));
            FontMetrics fm = copy.getFontMetrics();
            int textW = fm.stringWidth(text);
            int cardW = Math.max(360, textW + 96);
            int cardH = roundCard ? 84 : 66;
            int cardX = (width - cardW) / 2;
            int cardY = 86 + slideY;
            Color accent = roundCard ? MenuPainter.CYAN : new Color(0x3C, 0xFF, 0xAA);

            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 12,
                    new Color(0x06, 0x0A, 0x16, (int) (215 * opacity)),
                    new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), (int) (185 * opacity)));
            copy.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), alpha));
            copy.fillRect(cardX + 18, cardY + 2, cardW - 36, 2);

            if (roundCard) {
                copy.setFont(Fonts.text(20f));
                copy.setColor(new Color(0xA8, 0x55, 0xFF, alpha));
                String eyebrow = "SUPERVIVENCIA";
                int ew = copy.getFontMetrics().stringWidth(eyebrow);
                copy.drawString(eyebrow, cardX + (cardW - ew) / 2, cardY + 24);
                copy.setFont(Fonts.title(30f));
            }
            int tx = cardX + (cardW - textW) / 2;
            int baseline = roundCard ? cardY + 64 : cardY + 45;
            copy.setColor(new Color(0xFF, 0x40, 0xC0, (int) (200 * opacity)));
            copy.drawString(text, tx + 3, baseline + 3);
            copy.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), alpha));
            copy.drawString(text, tx, baseline);
        } finally {
            copy.dispose();
        }
    }

    /** Formatea la vida sin decimales si es entera («6 / 6») y con un decimal si hay fracción («4.5 / 6»). */
    private static String formatHealth(double health) {
        int max = (int) Player.MAX_HEALTH;
        double clamped = Math.max(0, health);
        if (Math.abs(clamped - Math.rint(clamped)) < 0.05) {
            return Math.round(clamped) + " / " + max;
        }
        return String.format("%.1f / %d", clamped, max);
    }
}
