package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.PageCurl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What a page draws, put on the sheet of the tablet's model ({@link TabletInHand}): its pixels as little quads, its
 * letters as the game's text, lit by the world. The pose is the model's, in its pixels: it lies flat, the clip towards +x.
 */
public final class SheetInk implements PaperCanvas {
	/** The model's sheet: how high its face is, its end under the clip, how long it is, its side, how wide it is. */
	static final float TOP = 0.85F;
	static final float CLIP_END = 13.0F;
	static final float LENGTH = 11.0F;
	static final float SIDE = 1.0F;
	static final float WIDTH = 8.0F;
	/** One thing lies over another by this much. */
	static final float ABOVE = 0.012F;

	private static final Identifier WHITE = FairTrade.id("textures/misc/white.png");
	/** The game's text leaves out what is fainter. */
	private static final int FAINTEST = 0x1A;
	/** A sheet being turned over is made of strips this wide, its shadow of five of these. */
	private static final float STRIP = 0.2F;
	private static final float SHADOW = 0.3F;
	private static final int SQUARES = 8;
	private static final int PARCHMENT = 0xFFFFF1D4;
	private static final int FIBRE = 0xFFF4E4C5;

	private final double shown;
	private final List<int[]> fills = new ArrayList<>();
	private final List<Letter> letters = new ArrayList<>();

	/** The light at a place on the board, as the game packs it. */
	@FunctionalInterface
	public interface Light {
		int at(float x, float z);
	}

	private record Letter(FormattedCharSequence text, float width, int x, int y, int argb) {
	}

	/** @param shown  all of it is only this much there, 0 to 1 */
	public SheetInk(double shown) {
		this.shown = Math.clamp(shown, 0.0, 1.0);
	}

	private int faded(int argb) {
		return (int) Math.round((argb >>> 24) * this.shown) << 24 | argb & 0xFFFFFF;
	}

	@Override
	public void fill(int x0, int y0, int x1, int y1, int argb) {
		int color = this.faded(argb);
		if (color >>> 24 >= FAINTEST) {
			this.fills.add(new int[] {x0, y0, x1, y1, color});
		}
	}

	@Override
	public void letter(Font font, Component letter, int x, int y, int argb) {
		this.letter(font, letter.getVisualOrderText(), x, y, argb);
	}

	/** A line as the font split it, its styles kept. */
	public void letter(Font font, FormattedCharSequence letter, int x, int y, int argb) {
		int color = this.faded(argb);
		if (color >>> 24 >= FAINTEST) {
			this.letters.add(new Letter(letter, font.width(letter), x, y, color));
		}
	}

	/** A clean sheet of this many pixels, with its fibres. */
	public static SheetInk blank(int width, int height) {
		return new SheetInk(1.0).paper(width, height, 0);
	}

	/** A clean sheet of this many pixels, with its fibres, drawn on this from y = top. */
	public SheetInk paper(int width, int height, int top) {
		// In squares: a lamp lights the near ones better.
		for (int i = 0; i < SQUARES; i++) {
			for (int j = 0; j < SQUARES; j++) {
				this.fill(width * i / SQUARES, top + height * j / SQUARES, width * (i + 1) / SQUARES, top + height * (j + 1) / SQUARES, PARCHMENT);
			}
		}

		for (int[] fibre : PaperBoard.fibres(width, height)) {
			this.fill(fibre[0], top + fibre[1], fibre[0] + fibre[2], top + fibre[1] + 1, FIBRE);
		}

		return this;
	}

	/** Bake opaque pixel art once into disjoint rectangles. Coplanar overdraw flickers at oblique angles. */
	SheetInk flattened(int width, int height) {
		return this.flattened(width, height, false);
	}

	/**
	 * The same, the letters left out; blended, a see-through fill is mixed into what lies under it on the sheet, as the
	 * screen would show it, where else it takes its place.
	 */
	public SheetInk flattened(int width, int height, boolean blended) {
		int[][] pixels = new int[height][width];
		for (int[] fill : fills) {
			int x0 = Math.clamp(fill[0], 0, width);
			int x1 = Math.clamp(fill[2], 0, width);
			for (int y = Math.max(0, fill[1]); y < Math.min(height, fill[3]); y++) {
				if (!blended || fill[4] >>> 24 == 0xFF) {
					Arrays.fill(pixels[y], x0, x1, fill[4]);
					continue;
				}

				for (int x = x0; x < x1; x++) {
					pixels[y][x] = over(fill[4], pixels[y][x]);
				}
			}
		}
		SheetInk result = new SheetInk(1);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int color = pixels[y][x];
				if (color == 0) {
					continue;
				}
				int end = x + 1;
				while (end < width && pixels[y][end] == color) {
					end++;
				}
				int bottom = y + 1;
				while (bottom < height && Arrays.equals(pixels[y], x, end, pixels[bottom], x, end)) {
					Arrays.fill(pixels[bottom], x, end, 0);
					bottom++;
				}
				result.fill(x, y, end, bottom, color);
				x = end - 1;
			}
		}
		return result;
	}

	/** One color over another, as the screen mixes them. */
	private static int over(int top, int under) {
		double a = (top >>> 24) / 255.0;
		double b = (under >>> 24) / 255.0 * (1.0 - a);
		double out = a + b;
		if (out <= 0.0) {
			return 0;
		}

		int red = (int) Math.round(((top >> 16 & 0xFF) * a + (under >> 16 & 0xFF) * b) / out);
		int green = (int) Math.round(((top >> 8 & 0xFF) * a + (under >> 8 & 0xFF) * b) / out);
		int blue = (int) Math.round(((top & 0xFF) * a + (under & 0xFF) * b) / out);
		return (int) Math.round(out * 255.0) << 24 | red << 16 | green << 8 | blue;
	}

	/** Only its letters, to go over its pixels flattened. */
	public SheetInk letters() {
		SheetInk result = new SheetInk(1);
		result.letters.addAll(this.letters);
		return result;
	}

	/** Hands it to the renderer: this many layers over the model's sheet the pixels, the letters a layer over them. */
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, Surface surface, int layer, Light light) {
		if (!this.fills.isEmpty()) {
			collector.order(layer).submitCustomGeometry(poseStack, RenderTypes.text(WHITE), (pose, buffer) -> {
				Quads quads = new Quads(pose, buffer, light);
				for (int[] fill : this.fills) {
					quads.add(surface, fill[0], fill[1], fill[2], fill[3], layer * ABOVE, fill[4], false);
				}
			});
		}

		OrderedSubmitNodeCollector texts = collector.order(layer + 1);
		Matrix4f frame = new Matrix4f();
		for (Letter letter : this.letters) {
			float middle = letter.width() / 2.0F;
			surface.frame(letter.x() + middle, letter.y(), frame);
			poseStack.pushPose();
			poseStack.mulPose(frame);
			poseStack.translate(0.0F, 0.0F, (layer + 1) * ABOVE / up(frame));
			texts.submitText(poseStack, -middle, 0.0F, letter.text(), false, Font.DisplayMode.NORMAL, light.at(frame.m30(), frame.m32()), letter.argb(), 0, 0);
			poseStack.popPose();
		}
	}

	/** A sheet being turned over, from this layer on: its shadow on the next one, then its back and its face, strip by strip. */
	static void turned(PoseStack poseStack, SubmitNodeCollector collector, PageCurl curl, int layer, Light light, boolean shadow) {
		Surface flat = new OnItsSide(1.0F, 1.0F);
		Surface bent = new Curled(1.0F, 1.0F, curl);
		if (shadow) {
			collector.order(layer).submitCustomGeometry(poseStack, RenderTypes.text(WHITE), (pose, buffer) -> {
				Quads quads = new Quads(pose, buffer, light);
				for (int i = 0; i < 5; i++) {
					float from = Math.min(LENGTH, (float) curl.flat() + i * SHADOW);
					quads.add(flat, from, 0.0F, Math.min(LENGTH, from + SHADOW), WIDTH, layer * ABOVE, 0x48 - i * 12 << 24, false);
				}
			});
		}
		collector.order(layer + 1).submitCustomGeometry(poseStack, RenderTypes.text(WHITE), (pose, buffer) -> {
			Quads quads = new Quads(pose, buffer, light);
			for (int i = 0; i < Math.round(LENGTH / STRIP); i++) {
				float from = i * STRIP;
				// Darker where it bends away from the light.
				double shade = 1.0 - 0.3 * Math.abs(Math.sin(curl.at(from + STRIP / 2.0)[2]));
				quads.add(bent, from, 0.0F, from + STRIP, WIDTH, (layer + 0.5F) * ABOVE, shaded(PaperBoard.PAPER_BACK, shade), true);
				quads.add(bent, from, 0.0F, from + STRIP, WIDTH, (layer + 1.0F) * ABOVE, shaded(PARCHMENT, shade), false);
			}
		});
	}

	/** A compass needle over the model, red where it points: its middle and the way it points, along the board. */
	static void needle(PoseStack poseStack, SubmitNodeCollector collector, float x, float y, float z, float wayX, float wayZ, float length, int light) {
		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.text(WHITE), (pose, buffer) -> {
			for (int half = -1; half <= 1; half += 2) {
				int argb = half > 0 ? 0xFFFF4331 : 0xFFE9E0C8;
				float[][] corners = {{0.0F, 0.11F}, {length * half, 0.018F}, {length * half, -0.018F}, {0.0F, -0.11F}};
				// Both ways round: it is seen from above however the tablet is turned.
				for (int i = 0; i < 8; i++) {
					float[] corner = corners[i < 4 ? i : 7 - i];
					buffer.addVertex(pose, x + wayX * corner[0] - wayZ * corner[1], y, z + wayZ * corner[0] + wayX * corner[1]).setColor(argb)
						.setUv(0.5F, 0.5F).setLight(light);
				}
			}
		});
	}

	private static int shaded(int argb, double shade) {
		int red = (int) ((argb >> 16 & 0xFF) * shade);
		int green = (int) ((argb >> 8 & 0xFF) * shade);
		int blue = (int) ((argb & 0xFF) * shade);
		return argb & 0xFF000000 | red << 16 | green << 8 | blue;
	}

	// ---- Where a page's pixels are on the model --------------------------------------------------------------------------

	/** A page on the model: frame is the place of x, y with a pixel to the right, one down and one up from the paper. */
	public interface Surface {
		void frame(float x, float y, Matrix4f into);
	}

	private static float up(Matrix4f frame) {
		return (float) Math.sqrt(frame.m20() * frame.m20() + frame.m21() * frame.m21() + frame.m22() * frame.m22());
	}

	/** The sheet as the tablet is held, the clip at the top; a page's pixel is this many of the model's. */
	record Upright(float pixel) implements Surface {
		@Override
		public void frame(float x, float y, Matrix4f into) {
			float p = this.pixel;
			into.set(0.0F, 0.0F, p, 0.0F, -p, 0.0F, 0.0F, 0.0F, 0.0F, p, 0.0F, 0.0F, CLIP_END - y * p, TOP, SIDE + x * p, 1.0F);
		}
	}

	/** The sheet with the tablet on its side, the clip at the left. */
	record OnItsSide(float across, float down) implements Surface {
		@Override
		public void frame(float x, float y, Matrix4f into) {
			into.set(-this.across, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -this.down, 0.0F, 0.0F, this.across, 0.0F, 0.0F,
				CLIP_END - x * this.across, TOP, SIDE + WIDTH - y * this.down, 1.0F);
		}
	}

	/** The same sheet while it is turned over. */
	record Curled(float across, float down, PageCurl curl) implements Surface {
		@Override
		public void frame(float x, float y, Matrix4f into) {
			double[] at = this.curl.at(x * this.across);
			float cos = (float) Math.cos(at[2]) * this.across;
			float sin = (float) Math.sin(at[2]) * this.across;
			into.set(-cos, sin, 0.0F, 0.0F, 0.0F, 0.0F, -this.down, 0.0F, sin, cos, 0.0F, 0.0F,
				CLIP_END - (float) at[0], TOP + (float) at[1], SIDE + WIDTH - y * this.down, 1.0F);
		}
	}

	/** Puts quads on a surface, lifted off the paper by so much of the model's pixels. */
	private static final class Quads {
		private final PoseStack.Pose pose;
		private final VertexConsumer buffer;
		private final Light light;
		private final Matrix4f frame = new Matrix4f();
		private final Vector3f at = new Vector3f();

		Quads(PoseStack.Pose pose, VertexConsumer buffer, Light light) {
			this.pose = pose;
			this.buffer = buffer;
			this.light = light;
		}

		/** @param back  seen from behind the paper */
		void add(Surface surface, float x0, float y0, float x1, float y1, float above, int argb, boolean back) {
			float left = back ? x1 : x0;
			float right = back ? x0 : x1;
			this.corner(surface, left, y0, above, argb, 0.0F, 0.0F);
			this.corner(surface, left, y1, above, argb, 0.0F, 1.0F);
			this.corner(surface, right, y1, above, argb, 1.0F, 1.0F);
			this.corner(surface, right, y0, above, argb, 1.0F, 0.0F);
		}

		private void corner(Surface surface, float x, float y, float above, int argb, float u, float v) {
			surface.frame(x, y, this.frame);
			this.frame.transformPosition(this.at.set(0.0F, 0.0F, above / up(this.frame)));
			this.buffer.addVertex(this.pose, this.at.x, this.at.y, this.at.z).setColor(argb).setUv(u, v).setLight(this.light.at(this.at.x, this.at.z));
		}
	}
}
