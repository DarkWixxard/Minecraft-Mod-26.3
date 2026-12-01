package com.darkwixxard.rubymod.gui;

import com.darkwixxard.rubymod.RubyMod;
import com.darkwixxard.rubymod.capability.IPlayerStats;
import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.network.ModNetworking;
import com.darkwixxard.rubymod.network.RequestLevelUpPacket;
import com.darkwixxard.rubymod.world.EventHandlers;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * Charakter-Fenster im Rubin-Design. Alles (Panel, Icons, Buttons, XP-Balken) kommt aus
 * {@code textures/gui/stats_screen.png} (512x256):
 * <ul>
 *   <li>(0,0) 236x232 – Panel</li>
 *   <li>(256 + i*12, 0) 12x12 – Skill-Icons in der Reihenfolge von {@link Skills#ALL}</li>
 *   <li>(256 / 270 / 284, 16) 13x13 – "+"-Button: normal / Maus drüber / deaktiviert</li>
 *   <li>(256,32) 176x7 – XP-Balken leer, (256,40) 176x5 – Füllung</li>
 *   <li>(256, 50 / 68 / 86) 100x16 – breiter Button: normal / Maus drüber / deaktiviert</li>
 * </ul>
 */
public class StatsScreen extends Screen {

    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(RubyMod.MODID, "textures/gui/stats_screen.png");
    private static final int TEX_W = 512;
    private static final int TEX_H = 256;

    private static final int PANEL_W = 236;
    private static final int PANEL_H = 232;

    private static final int ROW_TOP = 70;
    private static final int ROW_H = 17;

    private static final int PLUS_SIZE = 13;
    private static final int PLUS_X = PANEL_W - 27;

    private static final int BAR_X = 46;
    private static final int BAR_Y = 39;
    private static final int BAR_W = 176;

    private static final int DEMO_W = 100;
    private static final int DEMO_H = 16;
    private static final int DEMO_X = (PANEL_W - DEMO_W) / 2;
    private static final int DEMO_Y = 210;

    private static final String[] DISPLAY = {
            "Strength", "Dexterity", "Intelligence", "Endurance", "Speed", "Mining", "Luck", "Magic"
    };

    // Farben brauchen in 26.3 einen Alpha-Kanal (0xFF......), sonst wird Text nicht gezeichnet
    private static final int[] SKILL_COLORS = {
            0xFFFF5555, 0xFF55FFFF, 0xFFFFB347, 0xFFBBBBBB, 0xFF55FF55, 0xFFCC88FF, 0xFF6897BB, 0xFFFFC66A
    };
    private static final int COLOR_TITLE = 0xFFFFE066;
    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_EXP = 0xFFD8C9A0;
    private static final int COLOR_POINTS = 0xFFFFFF55;
    private static final int COLOR_NO_POINTS = 0xFF8A8470;
    private static final int COLOR_BONUS = 0xFF55FF55;

    private int left;
    private int top;

    public StatsScreen() {
        super(Component.literal("Charakter"));
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
    }

    private IPlayerStats stats() {
        if (this.minecraft == null || this.minecraft.player == null) {
            return null;
        }
        return this.minecraft.player.getCapability(PlayerStatsProvider.PLAYER_STATS).resolve().orElse(null);
    }

    private boolean canUseDemo() {
        return this.minecraft != null && this.minecraft.player != null
                && EventHandlers.canUseDemoXp(this.minecraft.player);
    }

    private boolean isOver(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= left + x && mouseX < left + x + w && mouseY >= top + y && mouseY < top + y + h;
    }

    private void sprite(GuiGraphicsExtractor graphics, int x, int y, int u, int v, int w, int h) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + x, top + y, u, v, w, h, TEX_W, TEX_H);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Der abgedunkelte Hintergrund kommt automatisch von Screen (extractBackground)
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        sprite(graphics, 0, 0, 0, 0, PANEL_W, PANEL_H);
        graphics.centeredText(this.font, this.title, left + PANEL_W / 2, top + 12, COLOR_TITLE);

        IPlayerStats cap = stats();
        if (cap == null) {
            return;
        }

        // --- Level-Rubin, Level, XP ---
        graphics.centeredText(this.font, String.valueOf(cap.getLevel()), left + 27, top + 40, COLOR_TEXT);
        graphics.text(this.font, "Level " + cap.getLevel(), left + BAR_X, top + 29, COLOR_TEXT);
        String exp = cap.getExp() + " / " + cap.getExpToNext() + " XP";
        graphics.text(this.font, exp, left + PANEL_W - 14 - this.font.width(exp), top + 29, COLOR_EXP);

        sprite(graphics, BAR_X, BAR_Y, 256, 32, BAR_W, 7);
        int need = cap.getExpToNext();
        float frac = need > 0 ? Math.max(0F, Math.min(1F, (float) cap.getExp() / need)) : 0F;
        int fillW = Math.round((BAR_W - 2) * frac);
        if (fillW > 0) {
            sprite(graphics, BAR_X + 1, BAR_Y + 1, 256, 40, fillW, 5);
        }

        boolean hasPoints = cap.getSkillPoints() > 0;
        graphics.text(this.font, "Skillpunkte: " + cap.getSkillPoints(), left + 50, top + 49,
                hasPoints ? COLOR_POINTS : COLOR_NO_POINTS);

        // --- Skill-Zeilen ---
        for (int i = 0; i < Skills.ALL.length; i++) {
            int y = ROW_TOP + i * ROW_H;
            String skill = Skills.ALL[i];
            int value = cap.getSkillLevel(skill);

            sprite(graphics, 15, y + 2, 256 + i * 12, 0, 12, 12);
            graphics.text(this.font, DISPLAY[i] + ": " + value, left + 32, top + y + 4, SKILL_COLORS[i]);

            String bonus = bonusText(skill, value);
            if (!bonus.isEmpty()) {
                graphics.text(this.font, bonus, left + PANEL_W - 30 - this.font.width(bonus), top + y + 4, COLOR_BONUS);
            }

            int state = !hasPoints ? 2 : (isOver(mouseX, mouseY, PLUS_X, y + 1, PLUS_SIZE, PLUS_SIZE) ? 1 : 0);
            sprite(graphics, PLUS_X, y + 1, 256 + state * 14, 16, PLUS_SIZE, PLUS_SIZE);
        }

        // --- Demo-Button (nur im Kreativmodus oder als OP) ---
        boolean demo = canUseDemo();
        int demoState = !demo ? 2 : (isOver(mouseX, mouseY, DEMO_X, DEMO_Y, DEMO_W, DEMO_H) ? 1 : 0);
        sprite(graphics, DEMO_X, DEMO_Y, 256, 50 + demoState * 18, DEMO_W, DEMO_H);
        graphics.centeredText(this.font, "+30 XP (Demo)", left + PANEL_W / 2, top + DEMO_Y + 4,
                demo ? COLOR_TEXT : COLOR_NO_POINTS);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Seit 26.3 (SDL3) ist die linke Maustaste 1, nicht mehr 0 -> Konstante verwenden
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            IPlayerStats cap = stats();
            if (cap != null && cap.getSkillPoints() > 0) {
                for (int i = 0; i < Skills.ALL.length; i++) {
                    if (isOver(event.x(), event.y(), PLUS_X, ROW_TOP + i * ROW_H + 1, PLUS_SIZE, PLUS_SIZE)) {
                        click(new RequestLevelUpPacket(Skills.ALL[i]));
                        return true;
                    }
                }
            }
            if (canUseDemo() && isOver(event.x(), event.y(), DEMO_X, DEMO_Y, DEMO_W, DEMO_H)) {
                click(new RequestLevelUpPacket(RequestLevelUpPacket.GIVE_XP_DEMO));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void click(RequestLevelUpPacket packet) {
        AbstractWidget.playButtonClickSound(this.minecraft.getSoundManager());
        ModNetworking.sendToServer(packet);
    }

    private static String bonusText(String skill, int value) {
        if (value <= 0) {
            return "";
        }
        return switch (skill) {
            case Skills.STRENGTH -> "+" + oneDecimal(value * EventHandlers.STRENGTH_PER_POINT) + " Schaden";
            case Skills.DEXTERITY -> "+" + Math.round(value * EventHandlers.DEXTERITY_PER_POINT * 100) + "% Tempo";
            case Skills.ENDURANCE -> "+" + (int) (value * EventHandlers.ENDURANCE_PER_POINT) + " Leben";
            case Skills.MINING -> "+" + Math.round(value * EventHandlers.MINING_PER_POINT * 100) + "% Abbau";
            case Skills.LUCK -> "+" + oneDecimal(value * EventHandlers.LUCK_PER_POINT) + " Glück";
            case Skills.MAGIC -> {
                int bonus = Math.min(value / EventHandlers.MAGIC_POINTS_PER_BONUS, EventHandlers.MAGIC_MAX_BONUS);
                yield bonus > 0 ? "+" + bonus + " Stärke" : "";
            }
            default -> "";
        };
    }

    private static String oneDecimal(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((int) value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
