package com.vvvlg.fairtrade.client.speech;

import com.vvvlg.fairtrade.speech.SpeechStyle;
import com.vvvlg.fairtrade.speech.SpeechVoice;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * How should villagers speak to you? Two pictures side by side, the game's own villager drawn in each (nothing of the
 * game's art is in the mod's files): one says a line in a bubble over its head, the other nods, with a short line over
 * a hotbar. A button under each picks it ({@link VoiceChoice#choose}).
 */
public class VoiceScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFA0A0A0;
	private static final int PANEL = 0xC0101418;
	private static final int EDGE = 0xFF5A5A5A;
	private static final int PICTURE_H = 130;
	private static final int BUTTON_H = 20;
	private static final int SLOT = 12;
	private static final int SLOTS = 9;
	/** Entity ids the pictures' villagers draw with: far from any real entity's. */
	private static final int PICTURE_ID = -2_000_000;
	/** The silent villager nods this long in each cycle of this many milliseconds. As far down as this. */
	private static final long NOD_MS = 700;
	private static final float NOD_DEGREES = 30.0F;
	private static final long CYCLE_MS = 2200;

	private @Nullable Villager speaking;
	private @Nullable Villager silent;

	public VoiceScreen() {
		super(Component.translatable("fairtrade.voice.title"));
	}

	private int panelWidth() {
		return Math.min(180, (this.width - 30) / 2);
	}

	private int top() {
		return Math.max(6, this.height / 2 - 112);
	}

	private int left(boolean words) {
		return words ? this.width / 2 - this.panelWidth() - 6 : this.width / 2 + 6;
	}

	@Override
	protected void init() {
		this.speaking = this.villager(0);
		this.silent = this.villager(1);
		int top = this.top() + 18 + PICTURE_H + 6;
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.voice.words"), button -> this.choose(SpeechVoice.NORMAL))
			.bounds(this.left(true), top, this.panelWidth(), BUTTON_H).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.voice.silent"), button -> this.choose(SpeechVoice.IMMERSIVE))
			.bounds(this.left(false), top, this.panelWidth(), BUTTON_H).build());
	}

	private void choose(SpeechVoice voice) {
		VoiceChoice.choose(this.minecraft, voice);
		this.onClose();
	}

	/** A weaponsmith only for the picture: never added to the world. None without a world to make it in. */
	private @Nullable Villager villager(int index) {
		if (this.minecraft.level == null) {
			return null;
		}

		Villager villager = EntityTypes.VILLAGER.create(this.minecraft.level, EntitySpawnReason.LOAD);
		if (villager != null) {
			villager.setId(PICTURE_ID - index);
			villager.setVillagerData(villager.getVillagerData().withProfession(this.minecraft.level.registryAccess(), VillagerProfession.WEAPONSMITH));
		}

		return villager;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int top = this.top();
		graphics.centeredText(this.font, this.title, this.width / 2, top, WHITE);
		int y = top + 18;
		int width = this.panelWidth();
		this.speaking(graphics, this.left(true), y, width, mouseX, mouseY);
		this.silent(graphics, this.left(false), y, width);

		int about = y + PICTURE_H + 6 + BUTTON_H + 6;
		this.wrapped(graphics, Component.translatable("fairtrade.voice.words.about"), this.left(true), about, width, GRAY);
		this.wrapped(graphics, Component.translatable("fairtrade.voice.silent.about"), this.left(false), about, width, GRAY);
		graphics.centeredText(this.font, Component.translatable("fairtrade.voice.later"), this.width / 2, about + 30, GRAY);
	}

	/** The picture of words: the villager looks at the mouse, a bubble over its head. */
	private void speaking(GuiGraphicsExtractor graphics, int x, int y, int width, int mouseX, int mouseY) {
		this.panel(graphics, x, y, width);
		List<FormattedCharSequence> lines = this.font.split(Component.translatable("fairtrade.voice.sample.words"), width - 24);
		int widest = 0;
		for (FormattedCharSequence line : lines) {
			widest = Math.max(widest, this.font.width(line));
		}

		int center = x + width / 2;
		int bubbleTop = y + 6;
		int bubbleBottom = bubbleTop + lines.size() * 10 + 3;
		int background = SpeechStyle.withAlpha(SpeechStyle.Look.SAY.background(), 0.9);
		graphics.fill(center - widest / 2 - 4, bubbleTop, center + widest / 2 + 4, bubbleBottom, background);
		// The tail, a little step down towards the head.
		graphics.fill(center - 3, bubbleBottom, center + 3, bubbleBottom + 2, background);
		graphics.fill(center - 1, bubbleBottom + 2, center + 1, bubbleBottom + 4, background);
		int text = SpeechStyle.withAlpha(SpeechStyle.Look.SAY.text(), 1.0);
		for (int i = 0; i < lines.size(); i++) {
			FormattedCharSequence line = lines.get(i);
			graphics.text(this.font, line, center - this.font.width(line) / 2, bubbleTop + 2 + i * 10, text, false);
		}

		this.drawVillager(graphics, this.speaking, center, bubbleBottom + 6, y + PICTURE_H - 4, mouseX, mouseY);
	}

	/** The picture without words: the villager nods now and then, a neutral line over a hotbar under it. */
	private void silent(GuiGraphicsExtractor graphics, int x, int y, int width) {
		this.panel(graphics, x, y, width);
		int center = x + width / 2;
		int hotbarTop = y + PICTURE_H - SLOT - 4;
		List<FormattedCharSequence> lines = this.font.split(Component.translatable("fairtrade.voice.sample.silent"), width - 8);
		int lineTop = hotbarTop - 4 - lines.size() * 10;
		for (int i = 0; i < lines.size(); i++) {
			FormattedCharSequence line = lines.get(i);
			graphics.text(this.font, line, center - this.font.width(line) / 2, lineTop + i * 10, 0xFFD0D0D0, true);
		}

		int hotbarLeft = center - SLOTS * SLOT / 2;
		for (int i = 0; i < SLOTS; i++) {
			int slot = hotbarLeft + i * SLOT;
			graphics.fill(slot, hotbarTop, slot + SLOT, hotbarTop + SLOT, 0x90000000);
			graphics.outline(slot, hotbarTop, SLOT, SLOT, 0xFF8B8B8B);
		}

		// Eyes ahead, then the head alone dips once, smoothly, and comes up again.
		long into = System.currentTimeMillis() % CYCLE_MS;
		float pitch = into < NOD_MS ? NOD_DEGREES * (float) Math.sin(Math.PI * into / NOD_MS) : 0.0F;
		int villagerTop = y + 8;
		int villagerBottom = lineTop - 4;
		if (this.silent != null && villagerBottom - villagerTop >= 20) {
			PictureEntity.draw(graphics, center - 30, villagerTop, center + 30, villagerBottom, Math.clamp((villagerBottom - villagerTop) / 2 - 4, 10, 40),
				this.silent, 0.0F, pitch);
		}
	}

	private void panel(GuiGraphicsExtractor graphics, int x, int y, int width) {
		graphics.fill(x, y, x + width, y + PICTURE_H, PANEL);
		graphics.outline(x, y, width, PICTURE_H, EDGE);
	}

	private void drawVillager(GuiGraphicsExtractor graphics, @Nullable Villager villager, int center, int top, int bottom, int lookX, int lookY) {
		int half = 30;
		// A window shrunk to nothing leaves no room: a picture of no size would crash the renderer.
		if (villager == null || bottom - top < 20) {
			return;
		}

		int size = Math.clamp((bottom - top) / 2 - 4, 10, 40);
		// The head follows the point as the inventory's player follows the mouse; the body stays still.
		float yaw = (float) Math.atan((center - lookX) / 40.0) * 40.0F;
		float pitch = -(float) Math.atan(((top + bottom) / 2.0 - lookY) / 40.0) * 20.0F;
		PictureEntity.draw(graphics, center - half, top, center + half, bottom, size, villager, yaw, pitch);
	}

	private void wrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
		List<FormattedCharSequence> lines = this.font.split(text, width);
		for (int i = 0; i < lines.size(); i++) {
			graphics.text(this.font, lines.get(i), x + (width - this.font.width(lines.get(i))) / 2, y + i * 10, color, false);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
