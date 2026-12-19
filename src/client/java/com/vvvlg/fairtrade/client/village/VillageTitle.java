package com.vvvlg.fairtrade.client.village;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.VillageTitlePayload;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * The village the player has come to, at the top of the screen for a few seconds: what it is in small letters, its name in
 * big ones, a line that opens under them. It comes up and goes by itself, over the game and under any screen. Each player
 * turns it off for themselves (client.village_titles).
 */
public final class VillageTitle {
	private static final int FADE_IN = 12;
	private static final int STAY = 64;
	private static final int FADE_OUT = 24;
	private static final int LIFE = FADE_IN + STAY + FADE_OUT;
	/** Under the bars of two bosses. */
	private static final int LEAST_TOP = 44;
	private static final float SCALE = 2.0F;
	/** Kept free at each side of the screen: a longer name is drawn smaller. */
	private static final int EDGE = 12;
	private static final int RANK_RGB = 0xE8C76A;
	private static final int NAME_RGB = 0xFFFFFF;
	/** 1.21.1 draws a text of less alpha than this as a solid one. */
	private static final int LEAST_ALPHA = 8;

	private static @Nullable VillageTitlePayload shown;
	private static int age;

	private VillageTitle() {
	}

	public static void receive(VillageTitlePayload payload) {
		if (ConfigManager.get().client.villageTitles) {
			shown = payload;
			age = 0;
		}
	}

	public static void tick(Minecraft minecraft) {
		if (shown != null && !minecraft.isPaused() && ++age >= LIFE) {
			shown = null;
		}
	}

	public static void clear() {
		shown = null;
	}

	/** The title on the screen, or null; for tests. */
	public static @Nullable VillageTitlePayload shown() {
		return shown;
	}

	public static void draw(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		VillageTitlePayload title = shown;
		if (title == null) {
			return;
		}

		float time = age + delta.getGameTimeDeltaPartialTick(false);
		float in = smooth(time / FADE_IN);
		float out = smooth((LIFE - time) / FADE_OUT);
		int alpha = Math.round(255.0F * Math.min(in, out));
		if (alpha < LEAST_ALPHA) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		int middle = graphics.guiWidth() / 2;
		int top = Math.max(LEAST_TOP, graphics.guiHeight() / 6);
		String rank = title.rank().getString();
		if (!rank.isEmpty()) {
			graphics.text(font, title.rank(), middle - font.width(title.rank()) / 2, top, alpha << 24 | RANK_RGB, true);
		}

		Component name = title.name();
		int width = Math.max(1, font.width(name));
		float scale = Math.min(SCALE, (graphics.guiWidth() - 2.0F * EDGE) / width);
		graphics.pose().pushMatrix();
		graphics.pose().translate(middle, top + 12.0F);
		graphics.pose().scale(scale, scale);
		graphics.text(font, name, -width / 2, 0, alpha << 24 | NAME_RGB, true);
		graphics.pose().popMatrix();

		// The line opens from the middle as the name comes up.
		int half = Math.round((width * scale / 2.0F + 10.0F) * in);
		int y = top + 14 + Math.round(9.0F * scale);
		graphics.fill(middle - half, y, middle + half, y + 1, alpha << 24 | RANK_RGB);
		graphics.fill(middle - half, y + 1, middle + half, y + 2, alpha / 3 << 24);
	}

	private static float smooth(float share) {
		float x = Math.clamp(share, 0.0F, 1.0F);
		return x * x * (3.0F - 2.0F * x);
	}
}
