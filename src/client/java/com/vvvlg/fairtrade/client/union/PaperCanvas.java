package com.vvvlg.fairtrade.client.union;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * What the pages are drawn on, pixel by pixel and letter by letter: a screen, or the sheet of the tablet in the hand.
 * x goes right, y down, colors are 0xAARRGGBB.
 */
interface PaperCanvas {
	void fill(int x0, int y0, int x1, int y1, int argb);

	void letter(Font font, Component letter, int x, int y, int argb);

	/** A screen. */
	static PaperCanvas of(GuiGraphicsExtractor graphics) {
		return new PaperCanvas() {
			@Override
			public void fill(int x0, int y0, int x1, int y1, int argb) {
				graphics.fill(x0, y0, x1, y1, argb);
			}

			@Override
			public void letter(Font font, Component letter, int x, int y, int argb) {
				graphics.text(font, letter, x, y, argb, false);
			}
		};
	}
}
