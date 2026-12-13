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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The ledger opens in the hand before its screen and closes after it, turning a page now and then; the tablet comes
 * up before the eyes, where its screen's board takes its place, and its papers flip, when one is turned over too. The
 * frames are models (tools/ImportModels.java makes them), picked in items/ledger.json and items/union_tablet.json by this property; the time is the client's own (see {@link HandMath}). Only in the player's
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
		/** When a sheet was turned over in the hand. */
		private long turned = Long.MIN_VALUE / 2;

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
				Screen opened = screen.get();
				minecraft.gui.setScreen(opened instanceof UnionTabletScreen tablet ? tablet.raised() : opened);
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

	// ---- The tablet before the eyes ----------------------------------------------------------------------------------

	/** The board's middle in its model, from the middle of the block; its height is 14 of 16. */
	private static final Vector3f BOARD = new Vector3f(7.0F / 16.0F - 0.5F, 0.75F / 16.0F - 0.5F, 5.0F / 16.0F - 0.5F);
	private static final float BOARD_HEIGHT = 14.0F / 16.0F;
	/** The board upright and facing the player: its model lies flat, the clip towards +x. */
	private static final Quaternionf UPRIGHT = new Quaternionf().setFromNormalized(new Matrix3f(0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F));
	/** Where the game holds an item before the eyes, and half the height it sees a block away from there. */
	private static final Vector3f HAND = new Vector3f(0.56F, -0.52F, -0.72F);
	private static final float HALF_VIEW = (float) Math.tan(Math.toRadians(35.0));
	/** How the model is held (its firstperson_righthand and firstperson_lefthand display, as the game applies them). */
	private static final Held RIGHT = new Held(new Vector3f(6.25F / 16.0F, 6.25F / 16.0F, 0.0F), 2.57F, 69.71F, 59.1F);
	private static final Held LEFT = new Held(new Vector3f(-0.25F / 16.0F, 3.25F / 16.0F, -1.25F / 16.0F), -178.29F, 69.65F, -100.0F);

	private record Held(Vector3f at, Quaternionf turned) {
		Held(Vector3f at, float x, float y, float z) {
			this(at, new Quaternionf().rotationXYZ((float) Math.toRadians(x), (float) Math.toRadians(y), (float) Math.toRadians(z)));
		}
	}

	/**
	 * The tablet in this arm's hand while it is taken up to be read: what to move it by from where the hand holds it, all the
	 * way to where its screen's board comes, as large as that. Null for anything else.
	 */
	public static @Nullable Matrix4f lift(HumanoidArm arm) {
		Minecraft minecraft = Minecraft.getInstance();
		float share = (float) HandMath.smooth(TABLET.opened());
		if (share <= 0.0F || minecraft.player == null || !ConfigManager.get().client.handAnimations) {
			return null;
		}

		boolean main = FairTradeContent.isUnionTablet(minecraft.player.getMainHandItem());
		boolean right = arm == HumanoidArm.RIGHT;
		if (main != (arm == minecraft.player.getMainArm()) || !main && !FairTradeContent.isUnionTablet(minecraft.player.getOffhandItem())) {
			return null;
		}

		Held held = right ? RIGHT : LEFT;
		Vector3f from = held.turned().transform(new Vector3f(BOARD)).add(held.at());
		float away = BOARD_HEIGHT / (2.0F * HALF_VIEW * (float) UnionTabletScreen.raisedShare(minecraft.getWindow().getGuiScaledHeight()));
		Vector3f to = new Vector3f(right ? -HAND.x : HAND.x, -HAND.y, -away - HAND.z);
		Quaternionf turn = new Quaternionf().slerp(new Quaternionf(UPRIGHT).mul(new Quaternionf(held.turned()).invert()), share);
		return new Matrix4f().translate(new Vector3f(from).lerp(to, share)).rotate(turn).translate(-from.x, -from.y, -from.z);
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
			case TABLET_FLIP -> HandMath.tabletFlip(TABLET.reading, TABLET.reading ? TABLET.age() : now() - TABLET.turned);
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
