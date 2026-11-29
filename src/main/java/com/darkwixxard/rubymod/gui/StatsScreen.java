package com.darkwixxard.rubymod.gui;

import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.network.ModNetworking;
import com.darkwixxard.rubymod.network.RequestLevelUpPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public class StatsScreen extends Screen {

    private static final int PANEL_WIDTH = 210;
    private static final int PANEL_HEIGHT = 206;

    private static final int SKILLS_TOP = 66;
    private static final int ROW_H = 18;

    private static final String[] DISPLAY = {
            "Strength",
            "Dexterity",
            "Intelligence",
            "Endurance",
            "Speed",
            "Mining",
            "Luck",
            "Magic"
    };

    private static final int[] SKILL_COLORS = {
            0xFF5555,
            0x55FFFF,
            0xFFB347,
            0xBBBBBB,
            0x55FF55,
            0xCC88FF,
            0x6897BB,
            0xFFC66A
    };

    private static final int COLOR_PANEL = 0xD0101020;
    private static final int COLOR_BORDER = 0xFF8888AA;
    private static final int COLOR_TITLE = 0xFFE066;
    private static final int COLOR_TEXT = 0xFFFFFF;
    private static final int COLOR_POINTS = 0xFFFF00;
    private static final int COLOR_BONUS = 0x55FF55;

    private static final int COLOR_BAR_FRAME = 0xFF555555;
    private static final int COLOR_BAR_BG = 0xFF161616;
    private static final int COLOR_BAR_FILL = 0xFF44DD44;

    public StatsScreen() {
        super(Component.literal("Stats"));
    }

    @Override
    protected void init() {
        super.init();

        int left = (this.width - PANEL_WIDTH) / 2;
        int top = (this.height - PANEL_HEIGHT) / 2;

        // + Button für jeden Skill
        for (int i = 0; i < Skills.ALL.length; i++) {

            final String skillId = Skills.ALL[i];

            int y = top + SKILLS_TOP + i * ROW_H - 4;

            this.addRenderableWidget(
                    Button.builder(
                                    Component.literal("+"),
                                    button -> ModNetworking.CHANNEL.sendToServer(
                                            new RequestLevelUpPacket(skillId)
                                    )
                            )
                            .bounds(left + PANEL_WIDTH - 28, y, 20, 16)
                            .build()
            );
        }

        // Demo-XP-Button
        this.addRenderableWidget(
                Button.builder(
                                Component.literal("Gain +30 XP (demo)"),
                                button -> ModNetworking.CHANNEL.sendToServer(
                                        new RequestLevelUpPacket("give_xp_30")
                                )
                        )
                        .bounds(
                                left + 30,
                                top + SKILLS_TOP + Skills.ALL.length * ROW_H + 2,
                                150,
                                20
                        )
                        .build()
        );
    }

    @Override
    public void render(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {

        this.renderBackground(graphics);

        int left = (this.width - PANEL_WIDTH) / 2;
        int top = (this.height - PANEL_HEIGHT) / 2;

        // Panel
        graphics.fill(
                left,
                top,
                left + PANEL_WIDTH,
                top + PANEL_HEIGHT,
                COLOR_PANEL
        );

        // Rahmen
        graphics.fill(
                left,
                top,
                left + PANEL_WIDTH,
                top + 1,
                COLOR_BORDER
        );

        graphics.fill(
                left,
                top + PANEL_HEIGHT - 1,
                left + PANEL_WIDTH,
                top + PANEL_HEIGHT,
                COLOR_BORDER
        );

        graphics.fill(
                left,
                top,
                left + 1,
                top + PANEL_HEIGHT,
                COLOR_BORDER
        );

        graphics.fill(
                left + PANEL_WIDTH - 1,
                top,
                left + PANEL_WIDTH,
                top + PANEL_HEIGHT,
                COLOR_BORDER
        );

        /*
         * Widgets zeichnen
         */
        super.render(graphics, mouseX, mouseY, partialTick);

        // Überschrift
        Component title = Component.literal("Charakter");

        int titleX =
                left + (PANEL_WIDTH - this.font.width(title)) / 2;

        graphics.drawString(
                this.font,
                title,
                titleX,
                top + 8,
                COLOR_TITLE
        );

        if (Minecraft.getInstance().player == null) {
            return;
        }

        Minecraft.getInstance()
                .player
                .getCapability(PlayerStatsProvider.PLAYER_STATS)
                .ifPresent(cap -> {

                    int x = left + 12;

                    graphics.drawString(
                            this.font,
                            Component.literal("Level: " + cap.getLevel()),
                            x,
                            top + 22,
                            COLOR_TEXT
                    );

                    graphics.drawString(
                            this.font,
                            Component.literal(
                                    "EXP: " +
                                            cap.getExp() +
                                            " / " +
                                            cap.getExpToNext()
                            ),
                            x,
                            top + 32,
                            COLOR_TEXT
                    );

                    drawExpBar(
                            graphics,
                            x,
                            top + 42,
                            PANEL_WIDTH - 24,
                            6,
                            cap.getExp(),
                            cap.getExpToNext()
                    );

                    graphics.drawString(
                            this.font,
                            Component.literal(
                                    "Skillpunkte: " +
                                            cap.getSkillPoints()
                            ),
                            x,
                            top + 52,
                            COLOR_POINTS
                    );

                    for (int i = 0; i < Skills.ALL.length; i++) {

                        int value =
                                cap.getSkillLevel(Skills.ALL[i]);

                        int y =
                                top +
                                        SKILLS_TOP +
                                        i * ROW_H;

                        drawAttribute(
                                graphics,
                                DISPLAY[i] + ": " + value,
                                SKILL_COLORS[i],
                                bonusText(Skills.ALL[i], value),
                                x,
                                y
                        );
                    }
                });
    }

    private static String bonusText(String skill, int value) {

        switch (skill) {

            case Skills.STRENGTH:
                return "(+" +
                        oneDecimal(
                                value * EventHandlers.STRENGTH_PER_POINT
                        ) +
                        " Schaden)";

            case Skills.DEXTERITY:
                return "(+" +
                        (int) Math.round(
                                value *
                                        EventHandlers.DEXTERITY_PER_POINT *
                                        100
                        ) +
                        "% Tempo)";

            case Skills.ENDURANCE:
                return "(+" +
                        (int) (
                                value *
                                        EventHandlers.ENDURANCE_PER_POINT
                        ) +
                        " Leben)";

            case Skills.MINING:
                return "(+" +
                        (int) Math.round(
                                value *
                                        EventHandlers.MINING_PER_POINT *
                                        100
                        ) +
                        "% Abbau)";

            case Skills.LUCK:
                return "(+" +
                        oneDecimal(
                                value * EventHandlers.LUCK_PER_POINT
                        ) +
                        " Glück)";

            case Skills.MAGIC:
                return "(+" +
                        Math.min(
                                value / EventHandlers.MAGIC_POINTS_PER_BONUS,
                                EventHandlers.MAGIC_MAX_BONUS
                        ) +
                        " Stärke)";

            default:
                return "";
        }
    }

    private void drawExpBar(
            GuiGraphics graphics,
            int x,
            int y,
            int w,
            int h,
            int exp,
            int need
    ) {

        float frac =
                need > 0
                        ? (float) exp / (float) need
                        : 0f;

        frac = Math.max(0f, Math.min(1f, frac));

        graphics.fill(
                x,
                y,
                x + w,
                y + h,
                COLOR_BAR_FRAME
        );

        graphics.fill(
                x + 1,
                y + 1,
                x + w - 1,
                y + h - 1,
                COLOR_BAR_BG
        );

        int fillW =
                Math.round((w - 2) * frac);

        if (fillW > 0) {

            graphics.fill(
                    x + 1,
                    y + 1,
                    x + 1 + fillW,
                    y + h - 1,
                    COLOR_BAR_FILL
            );
        }
    }

    private void drawAttribute(
            GuiGraphics graphics,
            String label,
            int labelColor,
            String bonus,
            int x,
            int y
    ) {

        String labelWithGap = label + "  ";

        graphics.drawString(
                this.font,
                Component.literal(labelWithGap),
                x,
                y,
                labelColor
        );

        graphics.drawString(
                this.font,
                Component.literal(bonus),
                x + this.font.width(labelWithGap),
                y,
                COLOR_BONUS
        );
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