package com.vvvlg.fairtrade.holiday;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.HolidayMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.HolidayPayload;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The holiday that is on, by the server's real date (config {@code holidays}): every villager sells and buys a little
 * cheaper, greets everyone but an outcast with the holiday's words, and at noon the village bells ring and fireworks
 * go up over them, once a day a bell. A player joining the world on a holiday reads about it in chat.
 */
public final class Holidays {
	/** The last day the bell rang for the holiday. */
	private static final Attachment<Rung> RUNG = Platform.INSTANCE.attachment(FairTrade.id("holiday_noon"), Rung.CODEC);
	private static final int UPDATE_INTERVAL = 20;
	/** Players this close to the bell hear it and read the news; with nobody near, the bell waits for them. */
	static final double NEWS_RADIUS = 48.0;
	private static final int ROCKETS = 4;
	private static final long SECOND = 1000L;

	/** The date given at start (-Dfairtrade.holidayDate=06-15, so game tests never meet a real holiday), or null. */
	private static final @Nullable MonthDay START_DATE = HolidayMath.parse(System.getProperty("fairtrade.holidayDate", ""));
	/** The date the debug command set, or null for the real one; not saved. */
	private static @Nullable MonthDay testDate = START_DATE;
	/** The hat every player was last told of; null before the first time. */
	private static @Nullable String sentHat;
	/** The real date, read once a second. */
	private static @Nullable MonthDay realDate;
	private static long realDateAt;

	public record Rung(long day) {
		public static final Codec<Rung> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.fieldOf("day").forGetter(Rung::day)
		).apply(i, (format, day) -> new Rung(day)));
	}

	private Holidays() {
	}

	/** Registers the attachment: before any registry closes, or NeoForge refuses it. */
	public static void init() {
	}

	public static void clear() {
		sentHat = null;
		testDate = START_DATE;
		realDate = null;
	}

	/** The datapacks were (re)loaded. */
	static void reloaded() {
		realDate = null;
	}

	// ---- The date ------------------------------------------------------------------------------------------------------

	/** Today's date for holidays: the server's own, or the one the debug command set. */
	public static MonthDay today() {
		if (testDate != null) {
			return testDate;
		}

		long now = System.currentTimeMillis();
		if (realDate == null || now - realDateAt >= SECOND || now < realDateAt) {
			realDate = MonthDay.now();
			realDateAt = now;
		}

		return realDate;
	}

	/** The date the debug command set, or null for the real one. */
	public static @Nullable MonthDay testDate() {
		return testDate;
	}

	/** Sets the date for holidays (the debug command); null goes back to the real one (or the one given at start). */
	public static void setTestDate(@Nullable MonthDay day) {
		testDate = day != null ? day : START_DATE;
	}

	// ---- The holiday ---------------------------------------------------------------------------------------------------

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.holidays.enabled;
	}

	/** The holiday that is on, with the id of its file; null if none is (or holidays are off). */
	public static HolidayManager.@Nullable Entry activeEntry() {
		if (!enabled()) {
			return null;
		}

		List<HolidayManager.Entry> all = HolidayManager.INSTANCE.all();
		List<HolidayMath.Window> windows = new ArrayList<>(all.size());
		for (HolidayManager.Entry entry : all) {
			windows.add(entry.holiday().window());
		}

		int index = HolidayMath.active(windows, today(), ConfigManager.get().holidays.always);
		return index >= 0 ? all.get(index) : null;
	}

	/** The holiday that is on; null if none is. */
	public static @Nullable Holiday active() {
		HolidayManager.Entry entry = activeEntry();
		return entry != null ? entry.holiday() : null;
	}

	/** What the holiday does to every villager's prices: 0.9 for 10% off, 1 without one. */
	public static double priceMultiplier() {
		Holiday holiday = active();
		return holiday != null ? holiday.priceMultiplier() : 1.0;
	}

	/** A holiday is on and makes prices lower. */
	public static boolean discounting() {
		return priceMultiplier() < 1.0;
	}

	// ---- The player joins ------------------------------------------------------------------------------------------------

	/** A player joined the world: what villagers wear, and on a holiday a line in chat about it. */
	public static void joined(ServerPlayer player) {
		sendHat(player, hat());
		Holiday holiday = active();
		if (holiday == null || !ConfigManager.get().holidays.announce) {
			return;
		}

		player.sendSystemMessage(holiday.discount() > 0.0
			? ServerText.tr("fairtrade.holiday.joined", ServerText.tr(holiday.name()), PriceMath.percentText(holiday.priceMultiplier())).withStyle(ChatFormatting.GOLD)
			: ServerText.tr("fairtrade.holiday.joined_no_discount", ServerText.tr(holiday.name())).withStyle(ChatFormatting.GOLD));
		if (HolidayGifts.waiting(player)) {
			player.sendSystemMessage(ServerText.tr("fairtrade.holiday.gift.waiting").withStyle(ChatFormatting.GOLD));
		}
	}

	// ---- The hat ---------------------------------------------------------------------------------------------------------

	/** What villagers wear on their heads now: the holiday's hat, as an item id; "" for nothing. */
	public static String hat() {
		Holiday holiday = active();
		return holiday != null ? holiday.hat() : "";
	}

	/** Once a second: when the hat changes (a holiday began or ended, the datapacks were reloaded), every player is told. */
	public static void serverTick(MinecraftServer server) {
		if (server.getTickCount() % UPDATE_INTERVAL != 0) {
			return;
		}

		String hat = hat();
		if (hat.equals(sentHat)) {
			return;
		}

		sentHat = hat;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sendHat(player, hat);
		}
	}

	private static void sendHat(ServerPlayer player, String hat) {
		if (Platform.INSTANCE.canSend(player, HolidayPayload.TYPE)) {
			Platform.INSTANCE.send(player, new HolidayPayload(hat));
		}
	}

	// ---- Noon --------------------------------------------------------------------------------------------------------

	/** Every tick of a villager: once a second, at noon on a holiday or on the day of its town's fair, rings its village's bell if it hasn't today. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0 || !HolidayMath.noonHour(level.getOverworldClockTime())) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity) || nobodyNear(level, bell)) {
			return;
		}

		long today = Days.today(level);
		Rung last = RUNG.get(entity);
		if (last != null && last.day() == today) {
			return;
		}

		Holiday holiday = active();
		boolean feast = holiday != null && holiday.fireworks() && ConfigManager.get().holidays.fireworks;
		Fair fair = feast ? null : TownFairs.today(level, bell);
		if (!feast && (fair == null || !fair.fireworks() || !ConfigManager.get().ranks.fireworks)) {
			return;
		}

		RUNG.set(entity, new Rung(today));
		entity.setChanged();
		if (feast) {
			celebrate(level, bell, holiday);
		} else {
			celebrate(level, bell, ServerText.tr("fairtrade.fair.noon", ServerText.tr(fair.name())), fair.colors());
		}
	}

	static boolean nobodyNear(ServerLevel level, BlockPos bell) {
		Vec3 center = Vec3.atCenterOf(bell);
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.position().closerThan(center, NEWS_RADIUS)) {
				return false;
			}
		}

		return true;
	}

	/**
	 * The bell rings (only its sound: a real ring would send the villagers hiding as from a raid), fireworks go up where
	 * the sky is open over the bell, and players near read what is celebrated.
	 *
	 * @return how many rockets went up
	 */
	public static int celebrate(ServerLevel level, BlockPos bell, Holiday holiday) {
		return celebrate(level, bell, ServerText.tr("fairtrade.holiday.noon", ServerText.tr(holiday.name())), holiday.colors());
	}

	/** As {@link #celebrate(ServerLevel, BlockPos, Holiday)}, with this line for the players and fireworks of these colors. */
	public static int celebrate(ServerLevel level, BlockPos bell, MutableComponent line, List<Integer> colors) {
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F);
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.2F);
		Vec3 center = Vec3.atCenterOf(bell);
		for (ServerPlayer player : level.players()) {
			if (player.position().closerThan(center, NEWS_RADIUS)) {
				player.sendOverlayMessage(line.copy().withStyle(ChatFormatting.GOLD));
			}
		}

		return Rockets.launch(level, bell, colors, ROCKETS);
	}
}
