package com.vvvlg.fairtrade.client.ledger;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * What the ledger's spread is drawn on, in the spread's own pixels (x right, y down, colors 0xAARRGGBB): the screen
 * ({@link OnScreen}), or the pages of the book raised in the hand ({@link LedgerInk}). The pieces of the book (slots,
 * arrows, tabs, the photo's frame) are asked for by name, so that each draws them in its own look.
 */
interface LedgerCanvas {
	void fill(int x0, int y0, int x1, int y1, int argb);

	void text(Font font, FormattedCharSequence text, int x, int y, int argb);

	default void text(Font font, Component text, int x, int y, int argb) {
		this.text(font, text.getVisualOrderText(), x, y, argb);
	}

	default void text(Font font, String text, int x, int y, int argb) {
		this.text(font, Component.literal(text), x, y, argb);
	}

	/** An item, size pixels square: 16 as in inventories. */
	void item(ItemStack stack, int x, int y, int size);

	default void item(ItemStack stack, int x, int y) {
		this.item(stack, x, y, 16);
	}

	/** Its count and its wear, over an item drawn at x, y. */
	void decorations(Font font, ItemStack stack, int x, int y);

	/** The sunken square an item sits in, 18 pixels. */
	void slot(int x, int y);

	/** An arrow to turn something, pointing right or left. */
	void arrow(int x, int y, boolean right, boolean hovered);

	/** A tab of the book standing over its top edge, with its icon. */
	void tab(LedgerBookScreen.Tab tab, int x, int y, boolean selected, boolean hovered);

	/** The frame of a villager's photo, PHOTO_W by PHOTO_H. */
	void photoFrame(int x, int y);

	/** These lines by the mouse. */
	void tooltip(Font font, List<Component> lines);

	/** The screen, drawn as the book's texture shows it. */
	final class OnScreen implements LedgerCanvas {
		private final LedgerBookScreen screen;
		private final GuiGraphicsExtractor graphics;
		private final int mouseX;
		private final int mouseY;

		/** @param mouseX  the mouse, in the spread's pixels, for the tooltips */
		OnScreen(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
			this.screen = screen;
			this.graphics = graphics;
			this.mouseX = mouseX;
			this.mouseY = mouseY;
		}

		@Override
		public void fill(int x0, int y0, int x1, int y1, int argb) {
			this.graphics.fill(x0, y0, x1, y1, argb);
		}

		@Override
		public void text(Font font, FormattedCharSequence text, int x, int y, int argb) {
			this.graphics.text(font, text, x, y, argb, false);
		}

		@Override
		public void item(ItemStack stack, int x, int y, int size) {
			if (size == 16) {
				this.graphics.item(stack, x, y);
				return;
			}

			this.graphics.pose().pushMatrix();
			this.graphics.pose().translate(x, y);
			this.graphics.pose().scale(size / 16.0F, size / 16.0F);
			this.graphics.item(stack, 0, 0);
			this.graphics.pose().popMatrix();
		}

		@Override
		public void decorations(Font font, ItemStack stack, int x, int y) {
			this.graphics.itemDecorations(font, stack, x, y);
		}

		@Override
		public void slot(int x, int y) {
			this.blit(x, y, LedgerBookScreen.SLOT_U, LedgerBookScreen.SLOT_V, 18, 18);
		}

		@Override
		public void arrow(int x, int y, boolean right, boolean hovered) {
			this.blit(x, y, LedgerBookScreen.ARROW_U + (right ? 22 : 0), LedgerBookScreen.ARROW_V + (hovered ? 14 : 0), LedgerBookScreen.ARROW_W,
				LedgerBookScreen.ARROW_H);
		}

		@Override
		public void tab(LedgerBookScreen.Tab tab, int x, int y, boolean selected, boolean hovered) {
			this.blit(x, y, LedgerBookScreen.TAB_U, selected ? 24 : 0, LedgerBookScreen.TAB_W, selected ? LedgerBookScreen.TAB_SELECTED_H
				: LedgerBookScreen.TAB_H);
			this.graphics.item(tab.icon, x + 5, y + (selected ? 3 : 2));
		}

		@Override
		public void photoFrame(int x, int y) {
			this.blit(x, y, LedgerBookScreen.PHOTO_U, LedgerBookScreen.PHOTO_V, LedgerBookScreen.PHOTO_W, LedgerBookScreen.PHOTO_H);
		}

		@Override
		public void tooltip(Font font, List<Component> lines) {
			this.graphics.setComponentTooltipForNextFrame(font, lines, this.screen.screenX(this.mouseX), this.screen.screenY(this.mouseY));
		}

		private void blit(int x, int y, int u, int v, int width, int height) {
			this.graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, x, y, u, v, width, height, LedgerBookScreen.TEXTURE_W,
				LedgerBookScreen.TEXTURE_H);
		}
	}
}
