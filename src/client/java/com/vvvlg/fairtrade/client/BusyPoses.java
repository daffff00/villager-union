package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.client.union.TabletModulesScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.client.winter.FirScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.BusyPlayers;
import com.vvvlg.fairtrade.content.BusyPlayers.Busy;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.network.BusyPayload;
import com.vvvlg.fairtrade.network.PlayerBusyPayload;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

/**
 * Other players see what one is busy with ({@link BusyPlayers}): the union tablet held up before the face in both hands,
 * the ledger open in them a little lower, a hand reaching up to a fir being dressed, now and again. The player's own
 * client says what it is busy with as its screens open and close; the server tells the others. The player sees itself so
 * in the third person too. Drawn on the player's model by {@code BusyPoseMixin}; off with the hand animations.
 */
public final class BusyPoses {
	/** What another player was last told to be busy with is forgotten after this long without word (it is told again). */
	private static final long FORGET_MS = BusyPlayers.RETELL_TICKS * 50L * 5 / 2;
	/** The arms: held up before the face for the tablet, lower for the ledger (radians, forward), and this much inwards. */
	private static final float TABLET_UP = -1.25F;
	private static final float TABLET_IN = 0.45F;
	/** The tablet turned about its length in the hand, so its face and not its edge is to the eyes (degrees). */
	private static final float TABLET_TURN = -90.0F;
	private static final float LEDGER_UP = -0.85F;
	private static final float LEDGER_IN = 0.32F;
	/** At the fir: the hand reaches up this far, and up and down this much, this fast (radians, a tick). */
	private static final float FIR_REACH = -2.1F;
	private static final float FIR_WAVE = 0.25F;
	private static final float FIR_PACE = 0.18F;

	private record Seen(Busy busy, long at) {
	}

	private static final Map<Integer, Seen> OTHERS = new HashMap<>();
	private static Busy own = Busy.NONE;
	/** What the server was last told, and of which fir. */
	private static Busy told = Busy.NONE;
	private static BlockPos toldFir = BlockPos.ZERO;
	/** For tests: what the player is busy with, whatever its screen. */
	private static @Nullable Busy pinned;

	private BusyPoses() {
	}

	/** Every client tick: what the player is busy with, from its screen; the server is told when it changes. */
	public static void tick(Minecraft minecraft) {
		Player player = minecraft.player;
		Screen screen = minecraft.gui.screen();
		BlockPos fir = BlockPos.ZERO;
		Busy busy = Busy.NONE;
		if (player != null) {
			if ((screen instanceof UnionTabletScreen || screen instanceof TabletModulesScreen) && holds(player, FairTradeContent::isUnionTablet)) {
				busy = Busy.TABLET;
			} else if (screen instanceof LedgerBookScreen && holds(player, FairTradeContent::isLedger)) {
				busy = Busy.LEDGER;
			} else if (screen instanceof FirScreen dressed) {
				busy = Busy.FIR;
				fir = dressed.foot();
			}
		}

		if (pinned != null) {
			busy = pinned;
		}

		own = busy;
		if ((busy != told || !fir.equals(toldFir)) && player != null && ClientPlatform.INSTANCE.canSend(BusyPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new BusyPayload(busy.ordinal(), fir));
			told = busy;
			toldFir = fir;
		}
	}

	private static boolean holds(Player player, Predicate<ItemStack> item) {
		return item.test(player.getMainHandItem()) || item.test(player.getOffhandItem());
	}

	/** From the server: what another player is busy with. */
	public static void receive(PlayerBusyPayload payload) {
		Busy busy = Busy.of(payload.busy());
		if (busy == Busy.NONE) {
			OTHERS.remove(payload.player());
		} else {
			OTHERS.put(payload.player(), new Seen(busy, System.currentTimeMillis()));
		}
	}

	/** What the player with this entity id is busy with, as this client knows it. */
	public static Busy of(int id) {
		Player player = Minecraft.getInstance().player;
		if (player != null && player.getId() == id) {
			return own;
		}

		Seen seen = OTHERS.get(id);
		return seen != null && System.currentTimeMillis() - seen.at() < FORGET_MS ? seen.busy() : Busy.NONE;
	}

	/**
	 * Poses the arms of a player's model for what it is busy with (after the game has posed them); false if it isn't.
	 * Not the player's own arm drawn before the eyes in the first person.
	 */
	public static boolean pose(HumanoidModel<?> model, int id, HumanoidArm main, float age) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!ConfigManager.get().client.handAnimations || minecraft.player != null && minecraft.player.getId() == id
			&& minecraft.options.getCameraType().isFirstPerson()) {
			return false;
		}

		switch (of(id)) {
			case TABLET -> both(model, TABLET_UP, TABLET_IN);
			case LEDGER -> both(model, LEDGER_UP, LEDGER_IN);
			case FIR -> {
				boolean right = main == HumanoidArm.RIGHT;
				ModelPart reach = right ? model.rightArm : model.leftArm;
				ModelPart other = right ? model.leftArm : model.rightArm;
				reach.xRot = FIR_REACH + FIR_WAVE * Mth.sin(age * FIR_PACE);
				reach.yRot = right ? -0.2F : 0.2F;
				reach.zRot = 0.0F;
				other.xRot = -0.35F;
				other.yRot = 0.0F;
				other.zRot = right ? -0.08F : 0.08F;
			}
			case NONE -> {
				return false;
			}
		}

		return true;
	}

	/** How far the tablet in this hand of the player turns about its length (its face to the eyes while read); 0 if not. */
	public static float tabletTurn(int id, ItemStack stack, HumanoidArm arm) {
		if (!ConfigManager.get().client.handAnimations || !FairTradeContent.isUnionTablet(stack) || of(id) != Busy.TABLET) {
			return 0.0F;
		}

		return arm == HumanoidArm.RIGHT ? TABLET_TURN : -TABLET_TURN;
	}

	/** Both arms forward, this far up, turned in towards each other. */
	private static void both(HumanoidModel<?> model, float up, float in) {
		model.rightArm.xRot = up;
		model.rightArm.yRot = -in;
		model.rightArm.zRot = 0.0F;
		model.leftArm.xRot = up;
		model.leftArm.yRot = in;
		model.leftArm.zRot = 0.0F;
	}

	/** For tests: holds the player busy so, whatever its screen, or lets it go (null). */
	public static void pin(@Nullable Busy busy) {
		pinned = busy;
	}

	public static void clear() {
		pinned = null;
		OTHERS.clear();
		own = Busy.NONE;
		told = Busy.NONE;
		toldFir = BlockPos.ZERO;
	}
}
