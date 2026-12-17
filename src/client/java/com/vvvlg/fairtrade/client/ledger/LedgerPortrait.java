package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.platform.NativeImage;
import com.vvvlg.fairtrade.FairTrade;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * A villager's photo printed in the ledger raised in the hand: its head turned a little, nose, robe and crossed arms,
 * painted from the client's own skin layers (the villager, its biome's clothes, its profession's; a resource pack's or
 * another mod's as well) and toned like an old print. A layer that is missing is left out. Each skin is read once.
 */
final class LedgerPortrait {
	private static final String SKINS = "textures/entity/villager/";
	/** Skins put together, by type and profession. */
	private final Map<String, int[][]> skins = new HashMap<>();

	/** The sitter in a photo whose frame is at x, y (PHOTO_W by PHOTO_H). */
	void print(LedgerCanvas page, Villager villager, int x, int y) {
		int[][] skin = this.skin(villager);
		// The camera sees the front of the head and a narrow strip of its side.
		patch(page, skin, x + 6, y + 47, 52, 25, 48, 26, 4, 6, 0.78F);
		patch(page, skin, x + 18, y + 45, 32, 27, 22, 26, 8, 7, 0.96F);
		patch(page, skin, x + 18, y + 45, 32, 27, 6, 44, 8, 7, 0.96F);
		patch(page, skin, x + 6, y + 58, 52, 14, 44, 42, 8, 4, 0.81F);
		patch(page, skin, x + 10, y + 10, 11, 40, 0, 8, 8, 10, 0.71F);
		patch(page, skin, x + 21, y + 10, 32, 40, 8, 8, 8, 10, 1.05F);
		patch(page, skin, x + 8, y + 8, 12, 44, 32, 8, 8, 10, 0.76F);
		patch(page, skin, x + 20, y + 8, 35, 44, 40, 8, 8, 10, 1.06F);
		patch(page, skin, x + 33, y + 38, 4, 16, 24, 2, 2, 4, 0.69F);
		patch(page, skin, x + 37, y + 38, 8, 16, 26, 2, 2, 4, 1.09F);
	}

	private int[][] skin(Villager villager) {
		Identifier type = villager.getVillagerData().type().unwrapKey().map(ResourceKey::identifier).orElse(null);
		Identifier profession = villager.getVillagerData().profession().unwrapKey().map(ResourceKey::identifier).orElse(null);
		return this.skins.computeIfAbsent(type + "/" + profession, key -> {
			int[][] skin = new int[64][64];
			expose(skin, Identifier.withDefaultNamespace(SKINS + "villager.png"));
			if (type != null) {
				expose(skin, type.withPath(SKINS + "type/" + type.getPath() + ".png"));
			}

			if (profession != null) {
				expose(skin, profession.withPath(SKINS + "profession/" + profession.getPath() + ".png"));
			}

			return skin;
		});
	}

	/** A layer of the skin over what is there, at 64 by 64 whatever its size. */
	private static void expose(int[][] skin, Identifier id) {
		try (InputStream stream = Minecraft.getInstance().getResourceManager().open(id);
			NativeImage image = NativeImage.read(stream)) {
			for (int v = 0; v < 64; v++) {
				for (int u = 0; u < 64; u++) {
					int argb = image.getPixel(u * image.getWidth() / 64, v * image.getHeight() / 64);
					if (argb >>> 24 >= 128) {
						skin[v][u] = argb;
					}
				}
			}
		} catch (IOException | RuntimeException missing) {
			// No such layer (a profession without clothes of its own): the photo goes without it.
			FairTrade.debug("Ledger photo without {}: {}", id, missing.toString());
		}
	}

	/** 1.21.1 reads a pixel as ABGR. */
	static int fromAbgr(int abgr) {
		return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF;
	}

	private static void patch(LedgerCanvas page, int[][] skin, int x, int y, int width, int height, int u, int v, int cols, int rows, float light) {
		for (int j = 0; j < rows; j++) {
			for (int i = 0; i < cols; i++) {
				int color = skin[v + j][u + i];
				if (color != 0) {
					page.fill(x + i * width / cols, y + j * height / rows, x + (i + 1) * width / cols, y + (j + 1) * height / rows, toned(color, light));
				}
			}
		}
	}

	/** Old print colors: a little silver mixed in, warm, lit from the left. */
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
