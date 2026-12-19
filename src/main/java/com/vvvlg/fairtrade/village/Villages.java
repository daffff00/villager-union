package com.vvvlg.fairtrade.village;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.RankMath;
import com.vvvlg.fairtrade.core.VillageNameMath;
import com.vvvlg.fairtrade.core.VillageNameMath.Name;
import com.vvvlg.fairtrade.core.VillageNameMath.Village;
import com.vvvlg.fairtrade.core.WordFilter;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * What a village is called. A village (a bell with villagers) gets a made-up name of its type's list, one no neighbour
 * has; the owner and the council of its bell rename it with a signed name tag (sneak and right-click the bell).
 *
 * <p>As trust and the union, the name is kept in the level by the bell's position, not on the bell, and its villagers take
 * it to their next bell ({@link #carry}). It is kept apart from both: with either of them off, names stay. A cracked
 * bell's item remembers the name too ({@link com.vvvlg.fairtrade.laws.BellMemory}).
 */
public final class Villages {
	/** Ticks between two looks of one villager at whether its village has a name; the same beat as BellLink's. */
	private static final int CHECK_TICKS = 100;
	/** Players this close to the bell read the village's new name. */
	private static final double NEWS_RADIUS = 48.0;
	/** Villagers this close to the bell turn to it, for so many ticks. */
	private static final double TURN_RADIUS = 16.0;
	private static final long TURN_TICKS = 60L;

	/** On each level: what is kept of the villages of its bells, by the bell's position. */
	private static final Attachment<Map<String, Village>> VILLAGES = Platform.INSTANCE.attachment(FairTrade.id("villages"),
		Codec.unboundedMap(Codec.STRING, Village.CODEC));

	private Villages() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.villages.enabled;
	}

	// ---- The name ----------------------------------------------------------------------------------------------------

	/**
	 * The name of the village at this bell; a village without one gets it now, if its villagers are about (their type
	 * decides the list). Null with names off, no bell there, or nobody about yet.
	 */
	public static @Nullable Component name(ServerLevel level, BlockPos bell) {
		Village village = enabled() ? village(level, bell) : null;
		return village != null ? text(village.name(), bell) : null;
	}

	/**
	 * The village at this bell, for a line that names it, wherever the player is: what is kept of it answers while its bell
	 * isn't loaded (nothing loads it for this). "The bell at X, Z" for one without a name.
	 */
	public static Component called(ServerLevel level, BlockPos bell) {
		Village village = !enabled() ? null : level.isLoaded(bell) ? village(level, bell) : kept(level, bell);
		return village != null ? text(village.name(), bell) : ServerText.tr("fairtrade.village.unnamed", bell.getX(), bell.getZ());
	}

	/** "Town of Old Alderbrook": {@link #called} with the village's rank, where it has one. */
	public static Component title(ServerLevel level, BlockPos bell) {
		return Ranks.titled(level, bell, called(level, bell));
	}

	/**
	 * Whose village, for a line about it: "the villagers of Old Alderbrook", "the villagers at the bell" for one without a
	 * name. {@link #at} says where, beside it. Never loads the bell's chunk.
	 *
	 * @param level  the bell's level, null if it is gone
	 */
	public static Component whose(@Nullable ServerLevel level, BlockPos bell) {
		Village village = level == null || !enabled() ? null : level.isLoaded(bell) ? village(level, bell) : kept(level, bell);
		return village != null ? ServerText.tr("fairtrade.village.of", text(village.name(), bell)) : ServerText.tr("fairtrade.village.at_bell");
	}

	/** "120, -340": where the bell is. */
	public static Component at(BlockPos bell) {
		return Component.literal(bell.getX() + ", " + bell.getZ());
	}

	/** The player who gave the village the name it shows; "" for a made-up one. */
	public static String namedBy(ServerLevel level, BlockPos bell) {
		Village village = enabled() ? kept(level, bell) : null;
		return village != null && showsGiven(village.name()) ? village.namedBy() : "";
	}

	/**
	 * Whether players read the words a player gave. Not while one of them is on the server's list of banned words: the
	 * made-up name shows instead, and the words are back once the server takes theirs off the list.
	 */
	public static boolean showsGiven(Name name) {
		return name.given() && !banned(name.text());
	}

	private static boolean banned(String words) {
		return WordFilter.banned(words, ConfigManager.get().villages.bannedWords);
	}

	/** A name as every player reads it: theirs in their own language; "the bell at X, Z" where a list has no such number (any more). */
	public static Component text(Name name, BlockPos bell) {
		if (showsGiven(name)) {
			return Component.literal(name.text());
		}

		String fallback = ServerText.fallback(name.key());
		return Component.translatableWithFallback(name.key(), fallback != null ? fallback
			: ServerText.tr("fairtrade.village.unnamed", bell.getX(), bell.getZ()).getString());
	}

	/** Now and then, for each villager that thinks: its village has a name, and its bell is not gone. After BellLink in the same tick. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((level.getGameTime() + villager.getId()) % CHECK_TICKS != 0L || !enabled()) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell != null) {
			village(level, bell);
		}
	}

	/** The village at this loaded bell, named if it wasn't yet; null without a bell or with nobody about to name it after. */
	static @Nullable Village village(ServerLevel level, BlockPos bell) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity)) {
			return null;
		}

		Village kept = kept(level, bell);
		if (kept != null) {
			if (kept.goneDay() >= 0L) {
				// A bell stands here again.
				kept = kept.goneSince(-1L);
				store(level, bell, kept);
			}

			return kept;
		}

		Name name = made(level, bell);
		if (name == null) {
			return null;
		}

		Village village = Village.made(level.getRandom().nextLong(), name);
		store(level, bell, village);
		FairTrade.debug("The village at {} is called {}", bell, name.key());
		return village;
	}

	/** A made-up name for the village at this bell; null with none of its villagers about. */
	private static @Nullable Name made(ServerLevel level, BlockPos bell) {
		Map<String, Integer> counts = VillageNameManager.INSTANCE.counts();
		if (counts.isEmpty()) {
			return null;
		}

		List<String> types = Union.villagersOf(level, bell).stream()
			.map(villager -> villager.getVillagerData().type().unwrapKey().map(key -> key.identifier().getPath()).orElse("")).toList();
		String type = VillageNameMath.type(types, counts.keySet());
		if (type.isEmpty()) {
			return null;
		}

		double radius = ConfigManager.get().villages.uniqueRadius;
		Set<Integer> taken = new HashSet<>();
		VILLAGES.getOrElse(level, Map.of()).forEach((key, village) -> {
			BlockPos other = BlockPos.of(Long.parseLong(key));
			if (village.name().type().equals(type) && !other.equals(bell) && other.closerThan(bell, radius)) {
				taken.add(village.name().index());
			}
		});
		return Name.made(type, VillageNameMath.pick(counts.get(type), taken, level.getRandom().nextInt(Integer.MAX_VALUE)));
	}

	// ---- Renaming ----------------------------------------------------------------------------------------------------

	/** Sneak and right-click a bell with a signed name tag: the village is renamed, and the tag is gone. */
	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || !(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
			|| player.isSpectator() || !player.isSecondaryUseActive() || !enabled()) {
			return InteractionResult.PASS;
		}

		ItemStack tag = player.getItemInHand(hand);
		Component words = tag.is(Items.NAME_TAG) ? tag.get(DataComponents.CUSTOM_NAME) : null;
		BlockPos bell = hit.getBlockPos();
		if (words == null || !(serverLevel.getBlockEntity(bell) instanceof BellBlockEntity)) {
			return InteractionResult.PASS;
		}

		String name = VillageNameMath.clean(words.getString());
		Component refusal = refusal(serverPlayer, serverLevel, bell, name);
		if (refusal != null) {
			serverPlayer.sendOverlayMessage(refusal.copy().withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}

		rename(serverLevel, bell, name, serverPlayer.getScoreboardName(), Days.today(serverLevel));
		FairTradeAdvancements.award(serverPlayer, FairTradeAdvancements.NAME_ON_THE_MAP);
		tag.consume(1, player);
		return InteractionResult.SUCCESS;
	}

	/** Why the player may not give the village this name; null if they may. */
	private static @Nullable Component refusal(ServerPlayer player, ServerLevel level, BlockPos bell, String name) {
		FairTradeConfig.Villages config = ConfigManager.get().villages;
		if (config.rename == VillageNameMath.RenameRight.NOBODY) {
			return ServerText.tr("fairtrade.village.rename.nobody");
		}

		VillageLaws laws = Ownership.current(level, bell);
		boolean owned = laws != null && laws.isOwned();
		boolean operator = Ownership.isOperator(player);
		if (!owned && !(operator && config.rename == VillageNameMath.RenameRight.OPERATORS)) {
			return ServerText.tr("fairtrade.village.rename.free");
		}

		if (!config.rename.allows(owned && laws.isOwner(player.getUUID()), owned && laws.isCouncil(player.getUUID()), operator)) {
			return config.rename == VillageNameMath.RenameRight.OPERATORS ? ServerText.tr("fairtrade.village.rename.operators")
				: ServerText.tr("fairtrade.village.rename.not_yours", laws.ownerName());
		}

		Component wrong = wrong(name);
		if (wrong != null) {
			return wrong;
		}

		Village village = village(level, bell);
		if (village != null && village.name().text().equals(name)) {
			return ServerText.tr("fairtrade.village.rename.same", name);
		}

		// A name the server banned since may be replaced at once.
		long left = village != null && (!village.name().given() || showsGiven(village.name())) ? VillageNameMath.daysLeft(village.namedDay(), Days.today(level), config.renameDays) : 0L;
		return left > 0L ? ServerText.tr("fairtrade.village.rename.too_soon", left) : null;
	}

	/** What is wrong with these words as a name, for anybody who gives them; null if nothing. */
	public static @Nullable Component wrong(String name) {
		int most = ConfigManager.get().villages.nameLength;
		if (name.isEmpty()) {
			return ServerText.tr("fairtrade.village.rename.empty");
		}

		if (name.codePointCount(0, name.length()) > most) {
			return ServerText.tr("fairtrade.village.rename.too_long", most);
		}

		return banned(name) ? ServerText.tr("fairtrade.village.rename.banned") : null;
	}

	/**
	 * Gives the village a player's name: the bell rings, the villagers by it turn to it, players near read it.
	 *
	 * @param day  the day it may not be renamed for a while after, -1 for no wait (a command)
	 */
	public static void rename(ServerLevel level, BlockPos bell, String name, String by, long day) {
		Village village = village(level, bell);
		if (village == null) {
			village = Village.made(level.getRandom().nextLong(), new Name("", 0, ""));
		}

		renamed(level, bell, village.name(), village.named(village.name().withText(name), by, day), by);
	}

	/** Takes a player's name away: the made-up one is back. False if there is none to go back to (nobody about). */
	public static boolean reset(ServerLevel level, BlockPos bell, String by) {
		Village village = village(level, bell);
		Name name = village == null ? null : village.name().hasNumber() ? village.name().withText("") : made(level, bell);
		if (name == null) {
			return false;
		}

		renamed(level, bell, village.name(), village.named(name, "", -1L), by);
		return true;
	}

	private static void renamed(ServerLevel level, BlockPos bell, Name before, Village village, String by) {
		store(level, bell, village);
		Component name = text(village.name(), bell);
		FairTrade.LOGGER.info("{} renamed the village at {} in {}: {} -> {}", by, bell.toShortString(), level.dimension().identifier(),
			before.given() || before.hasNumber() ? text(before, bell).getString() : "-", name.getString());
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F);
		for (Villager villager : Union.villagersOf(level, bell)) {
			if (!villager.isSleeping() && villager.blockPosition().closerThan(bell, TURN_RADIUS)) {
				villager.getBrain().setMemoryWithExpiry(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(bell), TURN_TICKS);
			}
		}

		for (ServerPlayer player : level.players()) {
			if (player.position().closerThan(Vec3.atCenterOf(bell), NEWS_RADIUS)) {
				player.sendOverlayMessage(ServerText.tr("fairtrade.village.renamed", name).withStyle(ChatFormatting.GOLD));
			}
		}
	}

	// ---- Keeping it --------------------------------------------------------------------------------------------------

	/** What is kept of the village of this spot, whether its bell still stands there or not; null if nothing. */
	public static @Nullable Village kept(ServerLevel level, BlockPos bell) {
		return VILLAGES.getOrElse(level, Map.of()).get(key(bell));
	}

	static void store(ServerLevel level, BlockPos bell, @Nullable Village village) {
		Map<String, Village> villages = new HashMap<>(VILLAGES.getOrElse(level, Map.of()));
		if (village == null) {
			if (villages.remove(key(bell)) == null) {
				return;
			}
		} else {
			villages.put(key(bell), village);
		}

		VILLAGES.set(level, villages.isEmpty() ? null : villages);
	}

	private static String key(BlockPos bell) {
		return Long.toString(bell.asLong());
	}

	/**
	 * A villager whose bell is gone took another (see {@link com.vvvlg.fairtrade.laws.BellLink}): the village's name goes
	 * along ({@link VillageNameMath#merge}). Called before trust goes, which counts both villages. True once done, or
	 * nothing to do; false while the old spot isn't loaded, to try again later.
	 */
	public static boolean carry(ServerLevel level, GlobalPos from, BlockPos to) {
		ServerLevel fromLevel = level.getServer().getLevel(from.dimension());
		if (fromLevel == null) {
			return true;
		}

		if (!fromLevel.isLoaded(from.pos())) {
			return false;
		}

		Village left = kept(fromLevel, from.pos());
		if (left == null || fromLevel.getBlockEntity(from.pos()) instanceof BellBlockEntity || !(level.getBlockEntity(to) instanceof BellBlockEntity)) {
			return true;
		}

		Village merged = VillageNameMath.merge(kept(level, to), left, VillageTrust.adultsAt(level, to), VillageTrust.adultsAt(fromLevel, from.pos()));
		Village there = kept(level, to);
		store(fromLevel, from.pos(), null);
		store(level, to, there == null ? merged : merged.ranked(RankMath.merge(RankManager.INSTANCE.ladder().ids(), there.rank(), left.rank())));
		return true;
	}

	/**
	 * A cracked bell that remembers this village was put down: its name moves here from the empty spot it was taken from.
	 * Not if the village has a bell again (its villagers took the name to another one meanwhile).
	 */
	public static void placed(ServerLevel level, BlockPos bell, Village remembered) {
		Village village = remembered.goneSince(-1L);
		for (ServerLevel other : level.getServer().getAllLevels()) {
			for (Map.Entry<String, Village> entry : Map.copyOf(VILLAGES.getOrElse(other, Map.of())).entrySet()) {
				BlockPos spot = BlockPos.of(Long.parseLong(entry.getKey()));
				if (entry.getValue().id() != village.id() || other == level && spot.equals(bell)) {
					continue;
				}

				boolean stands = other.isLoaded(spot) ? other.getBlockEntity(spot) instanceof BellBlockEntity : entry.getValue().goneDay() < 0L;
				if (stands) {
					return;
				}

				store(other, spot, null);
			}
		}

		store(level, bell, village);
	}

	/** Once in a while: names kept where a bell is no longer (its spot loaded) are dropped after lost_bell_days, as trust is. */
	public static void forgetLostBells(MinecraftServer server) {
		int days = ConfigManager.get().rallies.lostBellDays;
		for (ServerLevel level : server.getAllLevels()) {
			long today = Days.today(level);
			for (Map.Entry<String, Village> entry : Map.copyOf(VILLAGES.getOrElse(level, Map.of())).entrySet()) {
				BlockPos bell = BlockPos.of(Long.parseLong(entry.getKey()));
				if (!level.isLoaded(bell) || level.getBlockEntity(bell) instanceof BellBlockEntity) {
					continue;
				}

				long gone = entry.getValue().goneDay();
				if (gone >= 0L && today - gone > days) {
					store(level, bell, null);
				} else if (gone < 0L || gone > today) {
					store(level, bell, entry.getValue().goneSince(today));
				}
			}
		}
	}
}
