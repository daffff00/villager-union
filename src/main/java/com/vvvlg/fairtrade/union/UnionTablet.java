package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletFitting;
import com.vvvlg.fairtrade.content.TabletModule;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.network.TabletMapPayload;
import com.vvvlg.fairtrade.network.UnionGlancePayload;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionJournalRequestPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.village.Villages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet (fairtrade:union_tablet): a cartographer of level 2 sells it, and a right-click shows the player the
 * village at the nearest bell. "My affairs": what the village holds against them by cause, how far it is from
 * grumbling openly and from a rally, the petition, rallies ignored and a boycott. "Villagers": each villager of the
 * village, its profession, how tired it is, locked up or in a boat, on sick leave. "Villages": every village that knows
 * the player, the step there and how far the next one is. In survival in words ({@link TabletWords}), in creative in
 * numbers.
 */
public final class UnionTablet {
	/** When each player last asked for the journal (game time); not saved. */
	private static final Map<UUID, Long> JOURNAL_ASKED = new HashMap<>();
	/** The tablet opens twice a second at most: each opening looks over the village. */
	private static final PlayerCooldown OPENED = new PlayerCooldown(10L);
	private static final long JOURNAL_COOLDOWN = 20L;

	/** Who holds a tablet, and what its sheet was last told to say. */
	private static final Map<ServerPlayer, Glance> GLANCES = new WeakHashMap<>();
	/** Whether a player has taken a tablet up is looked at every so many ticks. */
	private static final int GLANCE_CHECK = 4;

	private record Glance(UnionGlancePayload sent, long next) {
	}

	/** Forgets who asked when: the server stopped. */
	static void clear() {
		GLANCES.clear();
		HEARD.clear();
		JOURNAL_ASKED.clear();
	}

	/** The level a cartographer sells the tablet from. */
	private static final int SELLER_LEVEL = 2;
	/** As a level-2 trade of vanilla's: twelve times before a restock, a little experience, a little dearer with demand. */
	private static final int USES = 12;
	private static final int XP = 5;
	private static final float PRICE_MULTIPLIER = 0.05F;
	/** The tablet is about the bell this close to the player. */
	private static final int BELL_RADIUS = 64;

	private UnionTablet() {
	}

	/** The tablet is there: registered (register_content), the union and the tablet on. */
	public static boolean enabled() {
		return FairTradeContent.unionTablet() != null && Union.enabled() && ConfigManager.get().rallies.tablet;
	}

	private static boolean isOffer(MerchantOffer offer) {
		return FairTradeContent.isUnionTablet(offer.getResult());
	}

	/**
	 * At the start of a trade: a cartographer of level 2 or more sells the tablet, as one of its own trades (saved with
	 * them, restocked by vanilla). Gone again when the tablet is off; the price follows the config.
	 */
	public static void offer(Villager villager) {
		Item tablet = FairTradeContent.unionTablet();
		if (tablet == null) {
			return;
		}

		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		MerchantOffers offers = villager.getOffers();
		boolean sells = enabled() && villager.getVillagerData().profession().is(VillagerProfession.CARTOGRAPHER)
			&& villager.getVillagerData().level() >= SELLER_LEVEL;
		if (!sells) {
			offers.removeIf(UnionTablet::isOffer);
			return;
		}

		for (MerchantOffer offer : offers) {
			if (isOffer(offer) && offer.getBaseCostA().getCount() == config.tabletPrice) {
				return;
			}
		}

		offers.removeIf(UnionTablet::isOffer);
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, config.tabletPrice), new ItemStack(tablet), USES, XP, PRICE_MULTIPLIER));
	}

	/** A right-click with the tablet in hand opens it. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!FairTradeContent.isUnionTablet(stack) || player.isSpectator()) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			open(serverPlayer, serverLevel);
		}

		return InteractionResult.SUCCESS;
	}

	/** Shows the player the tablet for the nearest bell: its screen with the mod on the client, else lines in the chat. */
	public static void open(ServerPlayer player, ServerLevel level) {
		if (OPENED.busy(player)) {
			return;
		}

		if (!enabled()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.tablet.off").withStyle(ChatFormatting.GRAY));
			return;
		}

		ItemStack tablet = TabletFitting.held(player);
		Optional<BlockPos> found = Optional.ofNullable(bellFor(level, player, tablet));
		UnionState state = found.map(bell -> Union.at(level, bell)).orElse(null);
		if (found.isEmpty() || state == null) {
			BlockPos known = holdsWith(player, TabletModule.COMPASS) ? nearestKnown(level, player) : null;
			if (known != null) {
				int way = Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(known.getX() + 0.5 - player.getX(), player.getZ() - known.getZ() - 0.5)) / 45.0F), 8);
				player.sendOverlayMessage(ServerText.tr("fairtrade.tablet.compass.way", Villages.called(level, known), (int) Math.round(distance(player, known)),
					ServerText.tr("fairtrade.tablet.compass." + WAYS.get(way))).withStyle(ChatFormatting.GOLD));
				return;
			}

			player.sendOverlayMessage(ServerText.tr(TabletModules.has(tablet, TabletModule.LINK) ? "fairtrade.tablet.link.none" : "fairtrade.tablet.no_bell",
				BELL_RADIUS).withStyle(ChatFormatting.GRAY));
			return;
		}

		BlockPos bell = found.get();
		if (!bell.closerThan(player.blockPosition(), BELL_RADIUS)) {
			// Heard over the antenna: from afar the tablet knows the village's affairs, not who stands where.
			player.sendOverlayMessage(ServerText.tr("fairtrade.tablet.link.far", Villages.called(level, bell), (int) Math.round(distance(player, bell)))
				.withStyle(ChatFormatting.AQUA));
		}

		boolean exact = player.isCreative();
		Component village = Villages.called(level, bell);
		if (Platform.INSTANCE.canSend(player, UnionTabletPayload.TYPE)) {
			UnionTabletPayload payload = payload(level, bell, state, player, village, exact);
			// The map's page: the village from above, sent first so that the page has it when it opens.
			if (!payload.places().isEmpty() && Platform.INSTANCE.canSend(player, TabletMapPayload.TYPE)) {
				Platform.INSTANCE.send(player, TabletMap.of(level, bell, sites(level, bell)));
			}

			Platform.INSTANCE.send(player, payload);
			return;
		}

		// Without the mod on the client: the same in the chat.
		player.sendSystemMessage(village.copy().withStyle(ChatFormatting.GOLD));
		standing(level, bell, player, exact).forEach(player::sendSystemMessage);
		affairs(state, player, exact, true).forEach(player::sendSystemMessage);
		villagers(level, bell, exact).forEach(player::sendSystemMessage);
		villageLines(villages(level, bell, player, exact)).forEach(player::sendSystemMessage);
	}

	/** The ways of the compass, from north round by the east. */
	private static final List<String> WAYS = List.of("n", "ne", "e", "se", "s", "sw", "w", "nw");

	/** The bell of the nearest village in this world that knows the player, or null. */
	private static @Nullable BlockPos nearestKnown(ServerLevel level, ServerPlayer player) {
		return VillageTrust.known(player).stream().filter(known -> known.level() == level).map(VillageTrust.Known::bell)
			.min(Comparator.comparingDouble(bell -> distance(player, bell))).orElse(null);
	}

	// ---- The modules -------------------------------------------------------------------------------------------------

	/** The villages' moods as the bells on the tablets last heard them. */
	private static final Map<ServerPlayer, Heard> HEARD = new WeakHashMap<>();
	private static final int RING_CHECK = 20;

	private record Heard(BlockPos bell, int mood) {
	}

	private static void modulesTick(MinecraftServer server) {
		int tick = server.getTickCount();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (tick % (TabletModules.BURN_SECONDS * 20) == 0) {
				TabletModules.burn(player);
			}

			if (tick % RING_CHECK == 0) {
				ring(player);
			}
		}
	}

	/** The bell on a tablet in the inventory rings when the village the player is in has got worse: grumbling, a rally, a boycott. */
	private static void ring(ServerPlayer player) {
		ItemStack ringing = TabletModules.find(player.getInventory(), TabletModule.BELL);
		BlockPos bell = player.isSpectator() || ringing.isEmpty() ? null : bellFor(player.level(), player, ringing);
		UnionState state = bell != null ? Union.heard(player.level(), bell) : null;
		if (state == null) {
			HEARD.remove(player);
			return;
		}

		TabletWords.Mood mood = mood(state, player);
		Heard heard = HEARD.put(player, new Heard(bell, mood.ordinal()));
		if (heard != null && heard.bell().equals(bell) && mood.ordinal() > heard.mood()) {
			player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.5F, 1.8F);
			player.sendOverlayMessage(ServerText.tr("fairtrade.tablet.bell", ServerText.tr("fairtrade.tablet.glance." + mood.key())).withStyle(ChatFormatting.GOLD));
		}
	}

	private static TabletWords.Mood mood(UnionState state, ServerPlayer player) {
		UnionState.Grievance g = state.grievance(player.getUUID());
		Optional<UnionState.Rally> rally = state.rally().filter(r -> r.culprit().equals(player.getUUID()));
		return TabletWords.mood(g.points(), ConfigManager.get().rallies.threshold, rally.isPresent(), rally.filter(UnionState.Rally::active).isPresent(),
			g.boycotted(state.day()));
	}

	/**
	 * The bell a tablet reads: the nearest one (an antenna on the tablet remembers its village), or away from every
	 * bell the one its antenna remembers, within {@code rallies.tablet_link_range} blocks (0: anywhere in this world).
	 */
	private static @Nullable BlockPos bellFor(ServerLevel level, ServerPlayer player, ItemStack tablet) {
		BlockPos near = nearestBell(level, player);
		if (near != null) {
			if (!tablet.isEmpty() && Union.at(level, near) != null) {
				TabletModules.link(tablet, level, near);
			}

			return near;
		}

		BlockPos linked = tablet.isEmpty() ? null : TabletModules.linked(tablet, level);
		int range = ConfigManager.get().rallies.tabletLinkRange;
		// A far village is not loaded to look whether its bell still stands: the antenna hears what the level keeps of it.
		return linked != null && (range <= 0 || linked.closerThan(player.blockPosition(), range))
			&& (!level.isLoaded(linked) || Union.at(level, linked) != null) ? linked : null;
	}

	/** For tests: the bell the tablet in the player's hand reads now. */
	public static @Nullable BlockPos readsBell(ServerPlayer player) {
		return bellFor(player.level(), player, TabletFitting.held(player));
	}

	private static @Nullable BlockPos nearestBell(ServerLevel level, ServerPlayer player) {
		return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), player.blockPosition(), BELL_RADIUS, PoiManager.Occupancy.ANY).orElse(null);
	}

	/** A map on top of a tablet in a hand: the player is sent what is on it, as for a map in the hand. */
	private static void showMap(ServerPlayer player) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack tablet = player.getItemInHand(hand);
			ItemStack top = FairTradeContent.isUnionTablet(tablet) ? TabletSheets.top(tablet) : ItemStack.EMPTY;
			MapId id = top.get(DataComponents.MAP_ID);
			MapItemSavedData map = id != null ? MapItem.getSavedData(id, player.level()) : null;
			if (map != null) {
				map.getHoldingPlayer(player);
				Packet<?> packet = map.getUpdatePacket(id, player);
				if (packet != null) {
					player.connection.send(packet);
				}
			}
		}
	}

	// ---- At a glance, in the hand ------------------------------------------------------------------------------------

	/** Tells those who hold a tablet what its sheet says, when they take it up and whenever that has changed. */
	public static void serverTick(MinecraftServer server) {
		if (enabled()) {
			modulesTick(server);
		}

		int seconds = ConfigManager.get().rallies.tabletLiveSeconds;
		if (server.getTickCount() % GLANCE_CHECK != 0 || seconds <= 0 || !enabled()) {
			return;
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			showMap(player);
			if (!reads(player) || !Platform.INSTANCE.canSend(player, UnionGlancePayload.TYPE)) {
				GLANCES.remove(player);
				continue;
			}

			Glance last = GLANCES.get(player);
			long now = server.getTickCount();
			if (last != null && now < last.next()) {
				continue;
			}

			UnionGlancePayload glance = glance(player.level(), player);
			if (last == null || !glance.equals(last.sent())) {
				Platform.INSTANCE.send(player, glance);
			}

			GLANCES.put(player, new Glance(glance, now + seconds * 20L));
		}
	}

	/** Whether the player holds a tablet with the union's own sheet on top, or one with a compass: its needle shows under any. */
	private static boolean reads(ServerPlayer player) {
		if (player.isSpectator()) {
			return false;
		}

		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack stack = player.getItemInHand(hand);
			if (FairTradeContent.isUnionTablet(stack) && (TabletSheets.top(stack).isEmpty() || TabletModules.has(stack, TabletModule.COMPASS))) {
				return true;
			}
		}

		return false;
	}

	/** The week, the player's step, the mood and the rally of the nearest bell's village; blank with no bell near. */
	static UnionGlancePayload glance(ServerLevel level, ServerPlayer player) {
		BlockPos bell = bellFor(level, player, TabletFitting.held(player));
		UnionState state = bell != null ? Union.heard(level, bell) : null;
		Optional<BlockPos> compass = !holdsWith(player, TabletModule.COMPASS) ? Optional.empty()
			: Optional.ofNullable(state != null ? bell : nearestKnown(level, player));
		if (state == null) {
			return UnionGlancePayload.BLANK.pointing(compass, compass.map(known -> Villages.called(level, known)).orElse(Component.empty()));
		}

		int threshold = ConfigManager.get().rallies.threshold;
		UnionState.Grievance g = state.grievance(player.getUUID());
		Optional<UnionState.Rally> rally = state.rally().filter(r -> r.culprit().equals(player.getUUID()));
		boolean active = rally.filter(UnionState.Rally::active).isPresent();
		long today = state.day();
		VillageTrust.View trust = VillageTrust.heard(level, bell, player);
		return new UnionGlancePayload(state.historyOf(player.getUUID()).week(today, g.points()), TabletWords.murmurAt(threshold), threshold,
			trust != null ? trust.step().key() : "", mood(state, player).key(),
			TabletWords.when(rally.isPresent(), active, today, rallyDay(rally, today)).key(), compass, Villages.called(level, bell));
	}

	/** The day the rally comes: its own, or a signed petition's deadline. */
	private static long rallyDay(Optional<UnionState.Rally> rally, long today) {
		return rally.map(r -> r.signed() ? r.petition().orElseThrow().deadline() : r.day()).orElse(today);
	}

	/**
	 * The board's figures: the week's points (the end of each of the six days before, then now), the grumbling and
	 * rally levels, the points by cause, the short lines, and the villagers.
	 */
	static UnionTabletPayload payload(ServerLevel level, BlockPos bell, UnionState state, ServerPlayer player, Component village, boolean exact) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		UnionState.Grievance g = state.grievance(player.getUUID());
		List<Integer> history = state.historyOf(player.getUUID()).week(state.day(), g.points());
		Map<UnionState.Cause, Integer> shares = UnionMath.causePoints(g);
		List<Integer> causes = new ArrayList<>();
		int counted = 0;
		for (UnionState.Cause cause : UnionState.Cause.values()) {
			int points = shares.getOrDefault(cause, 0);
			causes.add(points);
			counted += points;
		}

		causes.add(Math.max(0, g.points() - counted));
		List<Component> notes = new ArrayList<>(standing(level, bell, player, exact));
		notes.addAll(affairs(state, player, exact, false));
		return new UnionTabletPayload(bell, village, exact, history, List.of(TabletWords.murmurAt(config.threshold), config.threshold), causes,
			notes, residents(level, bell), villages(level, bell, player, exact), places(level, bell, player));
	}

	/** The shops of the village's villagers, for the map on the tablet in the player's hand; none without it. */
	private static List<UnionTabletPayload.Place> places(ServerLevel level, BlockPos bell, ServerPlayer player) {
		if (!holdsWith(player, TabletModule.MAP)) {
			return List.of();
		}

		List<UnionTabletPayload.Place> places = new ArrayList<>();
		for (Villager villager : Union.villagersOf(level, bell)) {
			workstation(villager).filter(site -> site.dimension() == level.dimension())
				.ifPresent(site -> places.add(new UnionTabletPayload.Place(site.pos().getX() - bell.getX(), site.pos().getZ() - bell.getZ(), Union.who(villager))));
		}

		// The map is there without shops too: the bell and the player.
		return places.isEmpty() ? List.of(new UnionTabletPayload.Place(0, 0, "")) : places;
	}

	/** The workstations of the village's villagers, in the order of {@link #places}: their houses are outlined on the map. */
	private static List<BlockPos> sites(ServerLevel level, BlockPos bell) {
		List<BlockPos> sites = new ArrayList<>();
		for (Villager villager : Union.villagersOf(level, bell)) {
			workstation(villager).filter(site -> site.dimension() == level.dimension()).ifPresent(site -> sites.add(site.pos()));
		}

		return sites;
	}

	/**
	 * Where a villager works: its workstation, or for one with a trade and none the workstation of its trade it is on its
	 * way to take. One kept in a boat never gets there: without this its shop was missing from the map.
	 */
	private static Optional<GlobalPos> workstation(Villager villager) {
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (site.isPresent() || villager.isBaby() || villager.getVillagerData().profession().is(VillagerProfession.NONE)
			|| villager.getVillagerData().profession().is(VillagerProfession.NITWIT)) {
			return site;
		}

		return villager.getBrain().getMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
	}

	/** Whether the player has a tablet with this module in a hand. */
	private static boolean holdsWith(ServerPlayer player, TabletModule module) {
		return TabletModules.has(player.getMainHandItem(), module) || TabletModules.has(player.getOffhandItem(), module);
	}

	/**
	 * "Villages": the village of this bell first (counted afresh, a stranger there too), then every other village that
	 * knows the player, nearest first, those in other worlds last. Empty with village trust off.
	 */
	static List<UnionTabletPayload.Known> villages(ServerLevel level, BlockPos bell, ServerPlayer player, boolean exact) {
		VillageTrust.View here = VillageTrust.view(level, bell, player);
		if (here == null) {
			return List.of();
		}

		TrustMath math = ConfigManager.get().trust.math();
		List<UnionTabletPayload.Known> villages = new ArrayList<>();
		villages.add(known(math, here, level, bell, 0, exact));
		List<VillageTrust.Known> others = new ArrayList<>(VillageTrust.known(player));
		others.removeIf(other -> other.level() == level && other.bell().equals(bell));
		others.sort(Comparator.comparingDouble(other -> other.level() == player.level() ? distance(player, other.bell()) : Double.MAX_VALUE));
		for (VillageTrust.Known other : others) {
			if (villages.size() >= UnionTabletPayload.MAX_LINES) {
				break;
			}

			int distance = other.level() == player.level() ? Math.max(1, (int) Math.round(distance(player, other.bell()))) : UnionTabletPayload.Known.ELSEWHERE;
			villages.add(known(math, other.view(), other.level(), other.bell(), distance, exact));
		}

		return villages;
	}

	private static UnionTabletPayload.Known known(TrustMath math, VillageTrust.View view, ServerLevel level, BlockPos bell, int distance, boolean exact) {
		boolean top = view.step() == TrustMath.Step.KEEPER;
		return new UnionTabletPayload.Known(Villages.called(level, bell), view.step().key(),
			(int) Math.round(view.progress() * 100.0), exact ? (int) Math.floor(view.trust()) : 0,
			exact && !top ? (int) Math.ceil(math.threshold(view.step().next())) : 0, distance, Villages.namedBy(level, bell));
	}

	/** Blocks from the player to the bell, across the ground. */
	private static double distance(ServerPlayer player, BlockPos bell) {
		double dx = bell.getX() + 0.5 - player.getX();
		double dz = bell.getZ() + 0.5 - player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** "Villages" as lines in the chat, for a client without the mod. */
	static List<Component> villageLines(List<UnionTabletPayload.Known> villages) {
		if (villages.isEmpty()) {
			return List.of();
		}

		List<Component> lines = new ArrayList<>();
		lines.add(ServerText.tr("fairtrade.tablet.villages.chat").withStyle(ChatFormatting.GOLD));
		for (UnionTabletPayload.Known village : villages) {
			Component where = village.here() ? ServerText.tr("fairtrade.tablet.villages.here")
				: village.distance() == UnionTabletPayload.Known.ELSEWHERE ? ServerText.tr("fairtrade.tablet.villages.elsewhere")
				: ServerText.tr("fairtrade.tablet.villages.blocks", village.distance());
			MutableComponent line = ServerText.tr("fairtrade.tablet.villages.line", village.where(), where,
				ServerText.tr("fairtrade.trust.step." + village.step()));
			TrustMath.Step step = TrustMath.Step.byKey(village.step());
			if (step != TrustMath.Step.KEEPER) {
				line.append(ServerText.tr("fairtrade.tablet.standing.next", ServerText.tr("fairtrade.trust.step." + step.next().key()), village.progress() + "%"));
			}

			lines.add(line.withStyle(step == TrustMath.Step.OUTCAST ? ChatFormatting.RED : ChatFormatting.WHITE));
		}

		return lines;
	}

	/**
	 * The player pressed "More" on the tablet: the journal of the bell's village with them, for its detail page. Only
	 * for a bell about as near as the tablet looks for one.
	 */
	public static void sendJournal(ServerPlayer player, UnionJournalRequestPayload request) {
		ServerLevel level = player.level();
		BlockPos bell = request.bell();
		boolean heard = bell.closerThan(player.blockPosition(), BELL_RADIUS * 2.0) || bell.equals(TabletModules.linked(TabletFitting.held(player), level));
		if (!enabled() || !heard || !Platform.INSTANCE.canSend(player, UnionJournalPayload.TYPE)) {
			return;
		}

		// A client asking again and again gets its answer once a second at most.
		long now = level.getGameTime();
		Long asked = JOURNAL_ASKED.get(player.getUUID());
		if (asked != null && now >= asked && now - asked < JOURNAL_COOLDOWN) {
			return;
		}

		JOURNAL_ASKED.put(player.getUUID(), now);
		UnionState state = Union.atLoaded(level, bell);
		if (state != null) {
			Platform.INSTANCE.send(player, journal(state, player.getUUID(), player.isCreative(), Union.tick(level)));
			FairTradeAdvancements.award(player, FairTradeAdvancements.FINE_PRINT);
		}
	}

	/** The journal for the detail page: the figures, and each entry's line written. */
	static UnionJournalPayload journal(UnionState state, UUID player, boolean exact, int tick) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		List<UnionJournalPayload.Line> lines = new ArrayList<>();
		for (UnionJournal.Entry entry : state.journalOf(player).since(state.day()).entries()) {
			lines.add(UnionJournalPayload.Line.of(entry, line(entry)));
		}

		return new UnionJournalPayload(exact, state.day(), tick, state.grievance(player).points(),
			List.of(TabletWords.murmurAt(config.threshold), config.threshold), lines);
	}

	/** What happened, the villager named as the line needs it ({@link JournalWords}). */
	static Component line(UnionJournal.Entry entry) {
		JournalWords.Form form = JournalWords.form(entry.kind());
		String key = JournalWords.key(entry.kind());
		if (form == JournalWords.Form.NONE) {
			return ServerText.tr(key);
		}

		String whoKey = JournalWords.whoKey(entry.who(), form);
		Component who = whoKey != null ? ServerText.tr(whoKey)
			: ServerText.tr(JournalWords.otherKey(form), Component.translatable(JournalWords.professionKey(entry.who())));
		return ServerText.tr(key, who);
	}

	/** The villagers for the board: who, how tired, locked up, in a boat, sick. */
	static List<UnionTabletPayload.Resident> residents(ServerLevel level, BlockPos bell) {
		FairTradeConfig config = ConfigManager.get();
		List<Villager> villagers = new ArrayList<>(Union.villagersOf(level, bell));
		villagers.sort(Comparator.comparingDouble(villager -> villager.blockPosition().distSqr(bell)));
		List<UnionTabletPayload.Resident> residents = new ArrayList<>();
		for (Villager villager : villagers) {
			if (residents.size() >= UnionTabletPayload.MAX_LINES) {
				break;
			}

			FatigueState fatigue = Laws.fatigue(villager);
			boolean tires = !villager.isBaby() && Laws.fatigueApplies(villager);
			TabletWords.Tiredness tiredness = TabletWords.tiredness(fatigue.value(), config.laws.tiredAt, config.laws.exhaustedAt, fatigue.collapsed());
			boolean boat = villager.isPassenger();
			boolean locked = !boat && (Union.isPrisoner(villager, config) || Union.isLockedUpChild(villager, config));
			residents.add(UnionTabletPayload.Resident.of(who(villager), Union.who(villager),
				tires ? TabletWords.fatiguePercent(fatigue.value(), config.laws.exhaustedAt) : -1,
				tires ? tiredness : TabletWords.Tiredness.FRESH, villager.isBaby(), locked, boat, tires && fatigue.collapsed()));
		}

		return residents;
	}

	/** A villager's name, or its profession ("Child" for a child). */
	private static MutableComponent who(Villager villager) {
		MutableComponent who = villager.isBaby() ? ServerText.tr("fairtrade.tablet.child")
			: villager.getVillagerData().profession().value().name().copy();
		return villager.hasCustomName() ? ServerText.tr("fairtrade.tablet.named", villager.getDisplayName(), who) : who;
	}

	/**
	 * The first line of "My affairs": the player's standing with the village, the step in words and how far the next one
	 * is; the number too in creative mode. Nothing if village trust is off.
	 */
	static List<Component> standing(ServerLevel level, BlockPos bell, ServerPlayer player, boolean exact) {
		VillageTrust.View view = VillageTrust.view(level, bell, player);
		if (view == null) {
			return List.of();
		}

		Component step = ServerText.tr("fairtrade.trust.step." + view.step().key());
		MutableComponent line = exact ? ServerText.tr("fairtrade.tablet.standing.exact", step, (int) Math.floor(view.trust())) : ServerText.tr("fairtrade.tablet.standing", step);
		if (view.step() != TrustMath.Step.KEEPER) {
			line.append(ServerText.tr("fairtrade.tablet.standing.next", ServerText.tr("fairtrade.trust.step." + view.step().next().key()),
				(int) Math.round(view.progress() * 100.0) + "%"));
		}

		return List.of(line.withStyle(view.step() == TrustMath.Step.OUTCAST ? ChatFormatting.RED : ChatFormatting.AQUA));
	}

	/** "My affairs": what the village holds against the player and what is coming. */
	static List<Component> affairs(UnionState state, ServerPlayer player, boolean exact, boolean withCauses) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		UnionState.Grievance g = state.grievance(player.getUUID());
		Optional<UnionState.Rally> rally = state.rally().filter(r -> r.culprit().equals(player.getUUID()));
		long today = state.day();
		boolean boycott = g.boycotted(today);
		boolean active = rally.filter(UnionState.Rally::active).isPresent();
		List<Component> lines = new ArrayList<>();
		if (g.isEmpty() && rally.isEmpty()) {
			lines.add(ServerText.tr("fairtrade.tablet.clean").withStyle(ChatFormatting.GREEN));
			return lines;
		}

		TabletWords.Mood mood = TabletWords.mood(g.points(), config.threshold, rally.isPresent(), active, boycott);
		lines.add(exact ? ServerText.tr("fairtrade.tablet.points", g.points(), config.threshold)
			: ServerText.tr("fairtrade.tablet.mood", word(mood.key())).withStyle(mood == TabletWords.Mood.CALM ? ChatFormatting.GREEN : ChatFormatting.GOLD));

		// By cause; what was given before causes were counted, as "earlier". The board draws them as bars instead.
		Map<UnionState.Cause, Integer> causes = withCauses ? UnionMath.causePoints(g) : Map.of();
		int counted = withCauses ? 0 : g.points();
		for (UnionState.Cause cause : UnionState.Cause.values()) {
			int points = causes.getOrDefault(cause, 0);
			counted += points;
			if (points > 0) {
				lines.add(cause(ServerText.tr("fairtrade.tablet.cause." + cause.key()), points, config.threshold, exact));
			}
		}

		if (g.points() - counted > 0) {
			lines.add(cause(ServerText.tr("fairtrade.tablet.cause.earlier"), g.points() - counted, config.threshold, exact));
		}

		if (rally.isEmpty() && !boycott) {
			lines.add(exact ? ServerText.tr("fairtrade.tablet.left_exact", Math.max(0, config.threshold - g.points()),
				TabletWords.offencesLeft(g.points(), config.threshold, config.prisonerPoints))
				: ServerText.tr("fairtrade.tablet.left", word(TabletWords.left(g.points(), config.threshold, config.prisonerPoints).key())));
		}

		long day = rallyDay(rally, today);
		TabletWords.When when = TabletWords.when(rally.isPresent(), active, today, day);
		if (when != TabletWords.When.NOT_PLANNED || !boycott) {
			lines.add(exact && rally.isPresent() && !active ? ServerText.tr("fairtrade.tablet.rally_exact", Math.max(0L, day - today))
				: ServerText.tr("fairtrade.tablet.rally", word(when.key())).withStyle(active ? ChatFormatting.RED : ChatFormatting.WHITE));
		}

		rally.flatMap(UnionState.Rally::petition).ifPresent(petition -> lines.add(exact
			? ServerText.tr("fairtrade.tablet.petition." + petition.status().key() + "_exact", Math.max(0L, petition.deadline() - today))
			: ServerText.tr("fairtrade.tablet.petition." + petition.status().key())));

		if (g.ignored() > 0 && !boycott) {
			lines.add(exact ? ServerText.tr("fairtrade.tablet.ignored_exact", g.ignored(), config.boycottAfter)
				: ServerText.tr(config.boycottAfter - g.ignored() <= 1 ? "fairtrade.tablet.ignored_last" : "fairtrade.tablet.ignored"));
		}

		if (boycott) {
			long left = UnionMath.boycottDaysLeft(state, player.getUUID(), today);
			lines.add((exact ? ServerText.tr("fairtrade.tablet.boycott_exact", left)
				: ServerText.tr("fairtrade.tablet.boycott", word(TabletWords.days(left).key()))).withStyle(ChatFormatting.DARK_RED));
		}

		return lines;
	}

	/** A cause with its weight: points in creative, a word in survival (a lot from half the threshold). */
	private static Component cause(Component name, int points, int threshold, boolean exact) {
		return exact ? ServerText.tr("fairtrade.tablet.cause_exact", name, points)
			: ServerText.tr("fairtrade.tablet.cause", name, word(TabletWords.amount(points, threshold).key()));
	}

	/** "Villagers": the villagers of the village, nearest the bell first. */
	static List<Component> villagers(ServerLevel level, BlockPos bell, boolean exact) {
		FairTradeConfig config = ConfigManager.get();
		List<Villager> villagers = new ArrayList<>(Union.villagersOf(level, bell));
		villagers.sort(Comparator.comparingDouble(villager -> villager.blockPosition().distSqr(bell)));
		List<Component> lines = new ArrayList<>();
		for (Villager villager : villagers) {
			if (lines.size() >= UnionTabletPayload.MAX_LINES) {
				break;
			}

			MutableComponent who = who(villager);

			List<Component> facts = new ArrayList<>();
			FatigueState fatigue = Laws.fatigue(villager);
			if (!villager.isBaby() && Laws.fatigueApplies(villager)) {
				TabletWords.Tiredness tiredness = TabletWords.tiredness(fatigue.value(), config.laws.tiredAt, config.laws.exhaustedAt, fatigue.collapsed());
				facts.add(exact && !fatigue.collapsed() ? ServerText.tr("fairtrade.tablet.fatigue_exact",
					TabletWords.fatiguePercent(fatigue.value(), config.laws.exhaustedAt)) : word(tiredness.key()));
			}

			if (villager.isPassenger()) {
				facts.add(ServerText.tr("fairtrade.tablet.in_boat").withStyle(ChatFormatting.RED));
			} else if (Union.isPrisoner(villager, config) || Union.isLockedUpChild(villager, config)) {
				facts.add(ServerText.tr("fairtrade.tablet.locked_up").withStyle(ChatFormatting.RED));
			}

			if (exact) {
				facts.add(ServerText.tr("fairtrade.tablet.level", villager.getVillagerData().level()));
			}

			MutableComponent line = Component.empty().append(who.withStyle(ChatFormatting.WHITE));
			for (Component fact : facts) {
				line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY)).append(fact);
			}

			lines.add(line);
		}

		if (lines.isEmpty()) {
			lines.add(ServerText.tr("fairtrade.tablet.no_villagers").withStyle(ChatFormatting.GRAY));
		}

		return lines;
	}

	private static MutableComponent word(String key) {
		return ServerText.tr("fairtrade.tablet.word." + key);
	}
}
