package com.vvvlg.fairtrade.client.ledger;

import com.vvvlg.fairtrade.core.HandMath;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * What the ledger's screen draws for the book come up from the hand ({@link LedgerInHand#raised}): the world round it
 * dimmed, not blurred, its paper coming in over the model, and a page going over when one is turned. 26.x only: on
 * 1.21.1 a file of its own draws none of it.
 */
final class LedgerBookLift {
	/** The paper of each page on the texture, as tools/LedgerBookTexture.java draws it. */
	private static final int PAPER_TOP = 7;
	private static final int PAPER_BOTTOM = 193;
	private static final int PAPER_LEFT = 8;
	private static final int SPINE_X = 194;
	private static final int SPINE_W = 8;
	private static final int PAPER_W = SPINE_X - PAPER_LEFT;
	/** How long the paper takes to come in over the book, and a page to go over, in ms. */
	static final long FADE = 120L;
	static final long TURN = 260L;
	/** The going-over page is drawn in strips, its free edge rising towards the eyes by up to this much. */
	private static final int LEAF_STRIPS = 14;
	private static final int LEAF_LIFT = 9;

	private LedgerBookLift() {
	}

	/** Whether the ledger came up from the hand for the screen, or is coming. */
	static boolean raised() {
		return LedgerInHand.raised() > 0.0;
	}

	/** The world stays sharp round the book, only dimmed, more so towards the bottom; shown is how far in, 0 to 1. */
	static void dim(GuiGraphicsExtractor graphics, int width, int height, float shown) {
		graphics.fillGradient(0, 0, width, height, Math.round(0x50 * shown) << 24, Math.round(0x90 * shown) << 24);
		Minecraft.getInstance().gui.hud.extractDeferredSubtitles();
	}

	/** The spread's paper coming in over the model, so far in. */
	static void paper(GuiGraphicsExtractor graphics, float shown) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, 0, 0, 0.0F, 0.0F, LedgerBookScreen.SPREAD_W,
			LedgerBookScreen.SPREAD_H + LedgerBookScreen.RIBBON_H, LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H,
			Math.round(shown * 255.0F) << 24 | 0xFFFFFF);
	}

	/**
	 * A page going over, this long after it was turned (back: from left to right): a blank leaf standing up from the
	 * spine and lying down on the other side, drawn in strips that grow taller towards its free edge, nearer the eyes,
	 * and shaded as it stands. In the spread's own pixels.
	 */
	static void leaf(GuiGraphicsExtractor graphics, long since, boolean back) {
		if (since < 0 || since >= TURN) {
			return;
		}

		graphics.nextStratum();
		double angle = Math.PI * HandMath.smooth(since / (double) TURN);
		double reach = Math.cos(angle);
		boolean right = back ? reach < 0.0 : reach > 0.0;
		float width = (float) Math.abs(reach) * PAPER_W;
		float standing = (float) Math.sin(angle);
		int rightPaper = SPINE_X + SPINE_W;
		// Paper from the right page's middle, clear of the ribbon and the corner.
		float paperFrom = rightPaper + 12.0F;
		float paperW = PAPER_W - 36.0F;
		for (int strip = 0; strip < LEAF_STRIPS; strip++) {
			float from = strip / (float) LEAF_STRIPS;
			float to = (strip + 1) / (float) LEAF_STRIPS;
			int x0 = right ? rightPaper + Math.round(from * width) : SPINE_X - Math.round(to * width);
			int x1 = right ? rightPaper + Math.round(to * width) : SPINE_X - Math.round(from * width);
			if (x1 <= x0) {
				continue;
			}

			int rise = Math.round(LEAF_LIFT * standing * to);
			int y0 = PAPER_TOP - rise;
			int y1 = PAPER_BOTTOM + rise;
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, x0, y0, paperFrom + from * paperW, PAPER_TOP, x1 - x0,
				y1 - y0, Math.max(1, Math.round(paperW / LEAF_STRIPS)), PAPER_BOTTOM - PAPER_TOP, LedgerBookScreen.TEXTURE_W,
				LedgerBookScreen.TEXTURE_H);
			int shade = Math.round(0x70 * standing * (1.0F - 0.7F * to));
			graphics.fill(x0, y0, x1, y1, shade << 24 | 0x3B2A10);
		}

		// Its free edge, and its shadow on the page it is coming over.
		int edge = right ? rightPaper + Math.round(width) : SPINE_X - Math.round(width);
		int rise = Math.round(LEAF_LIFT * standing);
		graphics.fill(edge - 1, PAPER_TOP - rise, edge, PAPER_BOTTOM + rise, 0x50000000);
		int shadow = Math.round(18 * standing);
		int shadowColor = Math.round(0x40 * standing) << 24;
		if (right) {
			graphics.fill(edge, PAPER_TOP, Math.min(rightPaper + PAPER_W, edge + shadow), PAPER_BOTTOM, shadowColor);
		} else {
			graphics.fill(Math.max(PAPER_LEFT, edge - shadow), PAPER_TOP, edge, PAPER_BOTTOM, shadowColor);
		}
	}
}
