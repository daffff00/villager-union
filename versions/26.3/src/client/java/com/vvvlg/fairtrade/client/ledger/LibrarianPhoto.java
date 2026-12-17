package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.platform.NativeImage;
import com.vvvlg.fairtrade.client.union.SheetInk;

import java.io.IOException;
import java.io.InputStream;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** A stationary, hand-tinted print. Sample the client's own villager layers once per spread. */
final class LibrarianPhoto {
	private static final int PAPER = 0xFFFFF8E2;
	private static final int LEATHER = 0xFF74442D;
	private final int[][] skin = new int[64][64];

	private void expose(String name) throws IOException {
		Identifier id = Identifier.withDefaultNamespace("textures/entity/villager/" + name + ".png");
		try (InputStream stream = Minecraft.getInstance().getResourceManager().open(id);
			NativeImage image = NativeImage.read(stream)) {
			for (int v = 0; v < 64; v++) {
				for (int u = 0; u < 64; u++) {
					int rgb = image.getPixel(u * image.getWidth() / 64, v * image.getHeight() / 64);
					if (rgb >>> 24 >= 128) {
						skin[v][u] = rgb;
					}
				}
			}
		}
	}

	static void print(SheetInk ink, int x, int y) {
		LibrarianPhoto photo = new LibrarianPhoto();
		ink.fill(x + 2, y + 2, x + 66, y + 79, 0xFFA8885B);
		ink.fill(x, y, x + 64, y + 77, PAPER);
		// Bookshelves out of focus behind the sitter.
		ink.fill(x + 3, y + 3, x + 61, y + 72, 0xFF79553A);
		int[] spines = {0xFFAB7651, 0xFF95704A, 0xFFC79663, 0xFF89805D, 0xFFC2915E};
		for (int row = 0; row < 4; row++) {
			for (int i = 0; i < 10; i++) {
				int left = x + 3 + i * 6;
				int bottom = y + 18 + row * 17;
				int top = bottom - 14 + (i * 3 + row) % 4;
				int color = spines[(i + 2 * row) % spines.length];
				ink.fill(left, top, Math.min(left + 5, x + 61), bottom, color);
				ink.fill(left, top + 2, Math.min(left + 4, x + 61), top + 3, 0xFFE0B77C);
			}
			ink.fill(x + 3, y + 18 + row * 17, x + 61, y + 19 + row * 17, 0xFFD1A774);
		}
		try {
			photo.expose("villager");
			photo.expose("type/plains");
			photo.expose("profession/librarian");
			photo.portrait(ink, x, y);
		} catch (IOException missing) {
			// A resource pack can omit an optional layer.
			if (photo.skin[12][12] != 0) {
				photo.portrait(ink, x, y);
			}
		}
		for (int i = 0; i < 10; i++) {
			ink.fill(x - 1, y + i, x + 10 - i, y + i + 1, LEATHER);
			ink.fill(x + 54 + i, y + 76 - i, x + 65, y + 77 - i, LEATHER);
		}
	}

	private void portrait(SheetInk ink, int x, int y) {
		// The camera sees the front of the head and a narrow strip of its side.
		patch(ink, x + 6, y + 47, 52, 25, 48, 26, 4, 6, 0.78F);
		patch(ink, x + 18, y + 45, 32, 27, 22, 26, 8, 7, 0.96F);
		patch(ink, x + 18, y + 45, 32, 27, 6, 44, 8, 7, 0.96F);
		patch(ink, x + 6, y + 58, 52, 14, 44, 42, 8, 4, 0.81F);
		patch(ink, x + 10, y + 10, 11, 40, 0, 8, 8, 10, 0.71F);
		patch(ink, x + 21, y + 10, 32, 40, 8, 8, 8, 10, 1.05F);
		patch(ink, x + 8, y + 8, 12, 44, 32, 8, 8, 10, 0.76F);
		patch(ink, x + 20, y + 8, 35, 44, 40, 8, 8, 10, 1.06F);
		// Fine brass spectacles. A glint on each lens keeps the eyes distinct in the print.
		for (int left : new int[] {x + 23, x + 40}) {
			ink.fill(left, y + 33, left + 11, y + 34, 0xFF653D23);
			ink.fill(left, y + 34, left + 1, y + 41, 0xFF70412A);
			ink.fill(left + 10, y + 34, left + 11, y + 41, 0xFF70412A);
			ink.fill(left + 1, y + 41, left + 10, y + 42, 0xFF945E34);
			ink.fill(left + 1, y + 34, left + 4, y + 35, 0xFFFFEDB8);
		}
		ink.fill(x + 34, y + 35, x + 40, y + 36, 0xFF9A683C);
		patch(ink, x + 33, y + 38, 4, 16, 24, 2, 2, 4, 0.69F);
		patch(ink, x + 37, y + 38, 8, 16, 26, 2, 2, 4, 1.09F);
	}

	private void patch(SheetInk ink, int x, int y, int width, int height, int u, int v, int cols, int rows, float light) {
		for (int j = 0; j < rows; j++) {
			for (int i = 0; i < cols; i++) {
				int color = skin[v + j][u + i];
				if (color != 0) {
					ink.fill(x + i * width / cols, y + j * height / rows, x + (i + 1) * width / cols, y + (j + 1) * height / rows,
						toned(color, light));
				}
			}
		}
	}

	private static int toned(int color, float light) {
		int r = color >> 16 & 255;
		int g = color >> 8 & 255;
		int b = color & 255;
		float silver = (r * 0.30F + g * 0.59F + b * 0.11F) * 0.34F;
		int red = Math.min(255, 31 + Math.round((r * 0.60F + silver) * light));
		int green = Math.min(255, 18 + Math.round((g * 0.59F + silver * 0.93F) * light));
		int blue = Math.min(255, 10 + Math.round((b * 0.52F + silver * 0.79F) * light));
		return 0xFF000000 | red << 16 | green << 8 | blue;
	}
}
