package com.vvvlg.fairtrade.client;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.HandMath;

import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import org.jspecify.annotations.Nullable;

/**
 * The ledger opens in the hand before its screen and closes after it, turning a page now and then; the tablet's papers
 * flip, when one is turned over too. The frames are models (tools/ImportModels.java makes them), picked in items/ledger.json and
 * items/union_tablet.json by this property; the time is the client's own (see {@link HandMath}). Only in the player's
 * own hands: other players' items stay closed. 26.x only: 1.21.1 has no such properties and shows the still models.
 */
public final class HandAnimations {
	public static final Identifier PROPERTY = FairTrade.id("hand_animation");

	private static final Reading LEDGER = new Reading();
	private static final Reading TABLET = new Reading();
	private static @Nullable Supplier<Screen> waiting;
	private static @Nullable Reading waitingFor;
	private static long waitingSince;
	/** What was on the tablet in the hand a tick ago; null with no tablet in a hand. */
	private static @Nullable ItemContainerContents sheets;

	private HandAnimations() {
	}

	/** Whether an item is being read, since when, and how far open it was then. */
	private static final class Reading {
		private boolean reading;
		private long since = Long.MIN_VALUE / 2;
		private double before;

		void set(boolean now) {
			if (now != this.reading) {
				this.before = this.opened();
				this.reading = now;
				this.since = now();
			}
		}

		/** A sheet goes over once, with nothing open. */
		void flip() {
			if (!this.reading) {
				this.since = now();
			}
		}

		long age() {
			return now() - this.since;
		}

		double opened() {
			return HandMath.opened(this.before, this.reading, this.age());
		}
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	public static void showLedger(Supplier<Screen> screen) {
		show(LEDGER, FairTradeContent.LEDGER_ITEM, screen);
	}

	public static void showTablet(Supplier<Screen> screen) {
		show(TABLET, FairTradeContent.UNION_TABLET_ITEM, screen);
	}

	/** Opens the screen once the item in the hand has opened; right away when it isn't held or another screen is open. */
	private static void show(Reading reading, ResourceKey<Item> item, Supplier<Screen> screen) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!ConfigManager.get().client.handAnimations || minecraft.gui.screen() != null || !holds(minecraft, item)) {
			waiting = null;
			waitingFor = null;
			minecraft.gui.setScreen(screen.get());
			return;
		}

		if (waiting == null) {
			waitingSince = now();
		}

		waiting = screen;
		waitingFor = reading;
		reading.set(true);
	}

	private static boolean holds(Minecraft minecraft, ResourceKey<Item> item) {
		return minecraft.player != null && (is(minecraft.player.getMainHandItem(), item) || is(minecraft.player.getOffhandItem(), item));
	}

	private static boolean is(ItemStack stack, ResourceKey<Item> item) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item.identifier());
	}

	public static void tick(Minecraft minecraft) {
		if (waiting != null) {
			if (minecraft.player == null || minecraft.gui.screen() != null) {
				// Another screen came first: it stays.
				waiting = null;
				waitingFor = null;
			} else if (now() - waitingSince >= HandMath.OPENING) {
				Supplier<Screen> screen = waiting;
				waiting = null;
				waitingFor = null;
				minecraft.gui.setScreen(screen.get());
			}
		}

		Screen open = minecraft.gui.screen();
		LEDGER.set(open instanceof LedgerBookScreen || waitingFor == LEDGER);
		TABLET.set(open instanceof UnionTabletScreen || waitingFor == TABLET);
		ItemContainerContents now = sheets(minecraft);
		if (sheets != null && now != null && !now.equals(sheets)) {
			TABLET.flip();
		}

		sheets = now;
	}

	private static @Nullable ItemContainerContents sheets(Minecraft minecraft) {
		if (minecraft.player == null) {
			return null;
		}

		ItemStack main = minecraft.player.getMainHandItem();
		ItemStack held = FairTradeContent.isUnionTablet(main) ? main : minecraft.player.getOffhandItem();
		return FairTradeContent.isUnionTablet(held) ? held.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY) : null;
	}

	public static void clear() {
		waiting = null;
		waitingFor = null;
		sheets = null;
		LEDGER.set(false);
		TABLET.set(false);
	}

	/** The frame a track of the animation is at now, as the item models are given it; for tests too. */
	public static int frame(Track track) {
		return switch (track) {
			case LEDGER -> HandMath.ledgerFrame(LEDGER.opened(), LEDGER.reading, LEDGER.age());
			case TABLET_PAPER -> HandMath.tabletPaper(TABLET.reading, TABLET.age());
			case TABLET_FLIP -> HandMath.tabletFlip(TABLET.reading, TABLET.age());
		};
	}

	public enum Track {
		LEDGER, TABLET_PAPER, TABLET_FLIP;

		static final Codec<Track> CODEC = Codec.STRING.xmap(name -> valueOf(name.toUpperCase(java.util.Locale.ROOT)),
			track -> track.name().toLowerCase(java.util.Locale.ROOT));
	}

	/** {@code "property": "fairtrade:hand_animation", "track": "ledger"} in an item's range_dispatch model. */
	public record Property(Track track) implements RangeSelectItemModelProperty {
		public static final MapCodec<Property> CODEC = Track.CODEC.fieldOf("track").xmap(Property::new, Property::track);

		@Override
		public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
			boolean own = owner != null && owner.asLivingEntity() != null && owner.asLivingEntity() == Minecraft.getInstance().player;
			if (!own || !ConfigManager.get().client.handAnimations) {
				return this.track == Track.TABLET_PAPER ? HandMath.FIRST_PAPER : 0.0F;
			}

			return frame(this.track);
		}

		@Override
		public MapCodec<Property> type() {
			return CODEC;
		}
	}
}
