package com.vvvlg.fairtrade.client;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerInHand;
import com.vvvlg.fairtrade.client.union.TabletInHand;
import com.vvvlg.fairtrade.client.union.TabletModulesScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.BusyPlayers;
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
 * The ledger opens in the hand before its screen and closes after it, turning a page now and then. The tablet comes up
 * before the eyes and is read there ({@link TabletInHand}); a paper flips when it is turned over. The
 * frames are models (tools/ImportModels.java makes them), picked in items/ledger.json and items/union_tablet.json by this property; the time is the client's own (see {@link HandMath}). Only in the player's
 * own hands: other players' items stay closed. 26.x only: 1.21.1 has no such properties and shows the still models.
 */
public final class HandAnimations {
	public static final Identifier PROPERTY = FairTrade.id("hand_animation");

	private static final Reading LEDGER = new Reading(HandMath.OPENING);
	private static final Reading TABLET = new Reading(HandMath.RAISING);
	private static @Nullable Supplier<Screen> waiting;
	private static @Nullable Reading waitingFor;
	private static long waitingSince;
	/** What was on the tablet in the hand a tick ago; null with no tablet in a hand. */
	private static @Nullable ItemContainerContents sheets;
	/** How far up before the eyes the ledger still is when it starts to shut, going back down. */
	private static final double SHUT_BELOW = 0.3;
	/** The ledger lies open in the hand for a blueprint's plan. */
	private static boolean plan;

	private HandAnimations() {
	}

	/** Whether an item is being read, since when, and how far open it was then. */
	private static final class Reading {
		/** It opens or closes in this many milliseconds. */
		private final long length;
		private boolean reading;
		private long since = Long.MIN_VALUE / 2;
		private double before;
		/** When a sheet was turned over in the hand. */
		private long turned = Long.MIN_VALUE / 2;

		Reading(long length) {
			this.length = length;
		}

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
				this.turned = now();
			}
		}

		long age() {
			return now() - this.since;
		}

		double opened() {
			return HandMath.opened(this.before, this.reading, this.age(), this.length);
		}
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	public static void showLedger(Supplier<Screen> screen) {
		show(LEDGER, FairTradeContent.LEDGER_ITEM, screen);
	}

	/** The tablet: on the item itself, if the player has it before the eyes in a hand, else on a screen of its own. */
	public static void showTablet(UnionTabletScreen screen) {
		Minecraft minecraft = Minecraft.getInstance();
		boolean seen = minecraft.gui.screen() == null && holds(minecraft, FairTradeContent.UNION_TABLET_ITEM) && seesHand(minecraft);
		minecraft.gui.setScreen(seen && ConfigManager.get().client.handAnimations ? TabletInHand.read(screen) : screen);
	}

	/** The tablet and the ledger come up or open in the hand when used: no swing of the arm and no dip of the item first. */
	public static boolean quietUse(ItemStack stack) {
		return FairTradeContent.isUnionTablet(stack) || FairTradeContent.isLedger(stack);
	}

	/** Whether the game draws the player's hand: in the first person, with the HUD on. */
	public static boolean seesHand(Minecraft minecraft) {
		return minecraft.options.getCameraType().isFirstPerson() && !minecraft.gui.hud.isHidden() && minecraft.player != null
			&& !minecraft.player.isSleeping() && !minecraft.player.isScoping();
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
		BusyPoses.tick(minecraft);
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

		if (readsTablet() && !(minecraft.gui.screen() instanceof TabletModulesScreen) && (minecraft.player == null
			|| !holds(minecraft, FairTradeContent.UNION_TABLET_ITEM) || !seesHand(minecraft) || minecraft.player.hurtTime > 0)) {
			// The tablet is gone from the hand, or the player is hurt and has to see by what. The modules screen closes
			// itself without the tablet, and draws a picture of it where the hand isn't seen.
			minecraft.gui.setScreen(null);
		}

		Screen open = minecraft.gui.screen();
		boolean book = open instanceof LedgerBookScreen || waitingFor == LEDGER;
		// Open for a blueprint's plan, without the book's screen and without its turning of pages now and then.
		plan = !book && LedgerInHand.wanted(minecraft);
		// Come up before the eyes for the screen, it shuts only once mostly back down in the hand.
		LEDGER.set(book || plan || LedgerInHand.raised() > SHUT_BELOW);
		LedgerInHand.tick(minecraft);
		TABLET.set(readsTablet());
		TabletInHand.tick(minecraft);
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

	/** How far open the ledger in the hand is, 0 shut to 1. */
	public static double ledgerOpened() {
		return LEDGER.opened();
	}

	/** Whether the ledger is being opened for its screen, or read on it: it comes up before the eyes (see LedgerInHand). */
	public static boolean ledgerBook() {
		return Minecraft.getInstance().gui.screen() instanceof LedgerBookScreen || waitingFor == LEDGER;
	}

	/** Whether the ledger in the hand lies open for a blueprint's plan (see LedgerInHand). */
	public static boolean ledgerPlan() {
		return plan;
	}

	/** How far up before the eyes the tablet is, 0 in the hand to 1. */
	public static double tabletRaised() {
		return TABLET.opened();
	}

	/** Whether the tablet is being read in the hand: the HUD would lie over it. */
	public static boolean readsTablet() {
		Screen open = Minecraft.getInstance().gui.screen();
		return open instanceof UnionTabletScreen tablet && tablet.inHand() || open instanceof TabletModulesScreen && seesHand(Minecraft.getInstance());
	}

	public static void clear() {
		BusyPoses.clear();
		waiting = null;
		waitingFor = null;
		sheets = null;
		plan = false;
		LedgerInHand.clear();
		LEDGER.set(false);
		TABLET.set(false);
		TabletInHand.clear();
	}

	/** The frame a track of the animation is at now, as the item models are given it; for tests too. */
	public static int frame(Track track) {
		return switch (track) {
			case LEDGER -> {
				// Up before the eyes, under the screen's own pages, its pages don't go over by themselves.
				int frame = HandMath.ledgerFrame(LEDGER.opened(), LEDGER.reading && !plan && LedgerInHand.raised() <= 0.0, LEDGER.age());
				if (!plan || frame != HandMath.LEDGER_OPEN) {
					yield frame;
				}

				// The curved leaf for a plan is drawn continuously on the open book by LedgerInHand.
				yield LedgerInHand.shutFrame();
			}
			case TABLET_PAPER -> HandMath.FIRST_PAPER;
			case TABLET_FLIP -> HandMath.tabletFlip(now() - TABLET.turned);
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
			if (!own && this.track == Track.LEDGER && owner != null && owner.asLivingEntity() != null && ConfigManager.get().client.handAnimations
				&& BusyPoses.of(owner.asLivingEntity().getId()) == BusyPlayers.Busy.LEDGER) {
				// Another player reading the ledger: it lies open in the hands.
				return HandMath.LEDGER_OPEN;
			}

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
