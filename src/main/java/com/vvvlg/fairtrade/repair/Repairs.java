package com.vvvlg.fairtrade.repair;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.RepairMath;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.RepairAnswerPayload;
import com.vvvlg.fairtrade.network.RepairFormPayload;
import com.vvvlg.fairtrade.network.Signature;
import com.vvvlg.fairtrade.order.OrderForm;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.trust.Outcasts;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import org.jspecify.annotations.Nullable;

/**
 * Repair at masters: an armorer, a toolsmith or a weaponsmith from {@code repair.min_level} takes a worn item of its
 * trade (the item tags {@code fairtrade:repair/<profession>}), with the emeralds, and gives a ticket. It works on it
 * while it works at its shop, at most {@code repair.max_hours} working hours; the ticket brings the item back, its
 * wear gone, its enchantments and name kept. Netherite is refused. One item at a time per master, none while it has a
 * special order.
 *
 * <p>Sneak and use the master with the item: it names the price and the time. With the mod on the client a form opens
 * (as a special order's), signed to hand the item over; without it, the same again within {@code repair.confirm_seconds}
 * does. Use the master with the ticket: a ready repair's form to sign for it (without the mod it is handed over at once),
 * else how long, with a Call off button on the form; sneak to call it off at once. Called off, the item and the emeralds
 * come back. The ticket stays, stamped DONE or CANCELLED, and its form can be read in the air. Everything is also said
 * in lines over the hotbar, so a player without the mod can do it too.
 */
public final class Repairs {
	public static final Attachment<RepairState> STATE = Platform.INSTANCE.attachment(FairTrade.id("repair"), RepairState.CODEC);
	private static final String MARK = "fairtrade_repair";
	/** How close the player must be to the master to sign its form (as for a special order). */
	private static final double REACH = 8.0;
	/** The price a master named to a player, waiting for the second click or the signature. Not saved. */
	private static final Map<UUID, Quote> QUOTES = new HashMap<>();

	private Repairs() {
	}

	private record Quote(UUID villager, ItemStack item, int price, int ticks, long until) {
	}

	/** What a repair ticket says: its number, the master, what it holds. */
	public record Ticket(int id, UUID villager, String master, String item, String itemId, int price, int hours, int wear, OrderForm.Stage stage,
		int[] signature, int[] received) {
		/** Stamped DONE or CANCELLED: only paper to read now. */
		public boolean closed() {
			return this.stage == OrderForm.Stage.DONE || this.stage == OrderForm.Stage.CANCELLED;
		}

		Ticket at(OrderForm.Stage stage, int[] received) {
			return new Ticket(this.id, this.villager, this.master, this.item, this.itemId, this.price, this.hours, this.wear, stage, this.signature, received);
		}
	}

	private static FairTradeConfig.Repair config() {
		return ConfigManager.get().repair;
	}

	public static boolean enabled() {
		return ConfigManager.get().enabled && config().enabled;
	}

	/** Loads the class, so its saved data is known while the game starts (NeoForge takes none later). */
	public static void init() {
	}

	public static void clear() {
		QUOTES.clear();
	}

	/** The items this villager's trade repairs, or null if it repairs nothing. */
	public static @Nullable TagKey<Item> trade(Villager villager) {
		var profession = villager.getVillagerData().profession();
		String name = profession.is(VillagerProfession.ARMORER) ? "armorer" : profession.is(VillagerProfession.TOOLSMITH) ? "toolsmith"
			: profession.is(VillagerProfession.WEAPONSMITH) ? "weaponsmith" : null;
		return name != null ? TagKey.create(Registries.ITEM, FairTrade.id("repair/" + name)) : null;
	}

	// ---- Handing an item over ----------------------------------------------------------------------------------------

	public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		if (!enabled() || hand != InteractionHand.MAIN_HAND || player.isSpectator() || !(entity instanceof Villager villager) || villager.isBaby()
			|| !villager.isAlive()) {
			return InteractionResult.PASS;
		}

		ItemStack held = player.getItemInHand(hand);
		Ticket ticket = ticket(held);
		if (ticket != null) {
			// A stamped ticket is only paper: the trade opens as with anything else in the hand.
			if (ticket.closed()) {
				return InteractionResult.PASS;
			}

			if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
				collect(serverPlayer, serverLevel, villager, ticket);
			}

			return InteractionResult.SUCCESS;
		}

		TagKey<Item> trade = trade(villager);
		if (trade == null || !player.isShiftKeyDown() || !held.isDamageableItem()) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			offer(serverPlayer, serverLevel, villager, held, trade);
		}

		return InteractionResult.SUCCESS;
	}

	/** Whether the player has the mod on the client, to fill in the forms. */
	private static boolean forms(ServerPlayer player) {
		return Platform.INSTANCE.canSend(player, RepairFormPayload.TYPE);
	}

	private static void offer(ServerPlayer player, ServerLevel level, Villager villager, ItemStack held, TagKey<Item> trade) {
		FairTradeConfig.Repair config = config();
		RepairMath.Material material = RepairMath.material(BuiltInRegistries.ITEM.getKey(held.getItem()).getPath());
		if (material == RepairMath.Material.NETHERITE) {
			refuse(player, villager, SpeechLines.REPAIR_NETHERITE);
			return;
		}

		if (!held.is(trade)) {
			refuse(player, villager, SpeechLines.REPAIR_NOT_MINE);
			return;
		}

		if (!held.isDamaged()) {
			refuse(player, villager, SpeechLines.REPAIR_NOT_WORN);
			return;
		}

		if (villager.getVillagerData().level() < config.minLevel) {
			refuse(player, villager, SpeechLines.REPAIR_TOO_GREEN, ServerText.tr("merchant.level." + config.minLevel));
			return;
		}

		if (Outcasts.outcast(villager, level, player)) {
			Outcasts.turnAway(villager, level);
			player.sendOverlayMessage(ServerText.tr("fairtrade.outcast.refused").withStyle(ChatFormatting.RED));
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		VillageTrust.View view = bell != null ? VillageTrust.view(level, bell, player) : null;
		if (view != null && view.step().ordinal() < config.minStep.ordinal()) {
			refuse(player, villager, SpeechLines.REPAIR_STEP, ServerText.tr("fairtrade.trust.step." + config.minStep.key()));
			return;
		}

		TraderFacts facts = TraderInspector.inspect(villager, level, ConfigManager.get(), false).facts();
		if (!facts.hasShop() || facts.confined() || facts.inVehicle()) {
			refuse(player, villager, SpeechLines.REPAIR_NO_SHOP);
			return;
		}

		if (STATE.has(villager) || Orders.STATE.has(villager)) {
			refuse(player, villager, SpeechLines.REPAIR_BUSY);
			return;
		}

		double wear = RepairMath.wear(held.getDamageValue(), held.getMaxDamage());
		int full = switch (material) {
			case CHEAP -> config.priceCheap;
			case DIAMOND -> config.priceDiamond;
			default -> config.priceIron;
		};
		double multiplier = Affinity.priceMultiplier(villager, level, player, null) * Outcasts.priceMultiplier(villager, level, player);
		int price = RepairMath.price(wear, full, multiplier);
		int ticks = RepairMath.ticks(wear, config.maxHours);
		long now = level.getGameTime();
		Quote quote = QUOTES.get(player.getUUID());
		villager.getLookControl().setLookAt(player);
		boolean forms = forms(player);
		// Without the mod the second click hands it over; with it only the signature does.
		if (!forms && quote != null && quote.villager().equals(villager.getUUID()) && ItemStack.matches(quote.item(), held) && now <= quote.until()
			&& now >= quote.until() - config.confirmSeconds * 20L) {
			take(player, level, villager, held, quote, new int[0]);
			return;
		}

		QUOTES.put(player.getUUID(), new Quote(villager.getUUID(), held.copy(), price, ticks, now + config.confirmSeconds * 20L));
		villager.makeSound(SoundEvents.VILLAGER_AMBIENT);
		say(player, villager, SpeechLines.REPAIR_QUOTE, ChatFormatting.GOLD,
			forms ? Component.empty() : ServerText.tr("fairtrade.repair.quote_how").withStyle(ChatFormatting.GRAY), price, RepairMath.hoursLeft(ticks));
		if (forms) {
			int hours = RepairMath.hoursLeft(ticks);
			Platform.INSTANCE.send(player, RepairFormPayload.of(villager.getId(), 0, villager.getDisplayName(), held.copy(), OrderForm.Stage.DRAFT,
				OrderForm.Mode.SIGN_ORDER, price, hours, hours, percent(wear), false, List.of(), List.of()));
			pageTurn(player);
		}
	}

	/** The player signed the master's price on its form: the item goes to it, if nothing has changed since. */
	public static void handOver(ServerPlayer player, Villager villager, List<Integer> signature) {
		if (!enabled() || !Signature.valid(signature) || !near(player, villager)) {
			return;
		}

		ServerLevel level = (ServerLevel) villager.level();
		Quote quote = QUOTES.get(player.getUUID());
		ItemStack held = player.getMainHandItem();
		if (quote == null || !quote.villager().equals(villager.getUUID()) || !ItemStack.matches(quote.item(), held)) {
			return;
		}

		if (STATE.has(villager) || Orders.STATE.has(villager)) {
			refuse(player, villager, SpeechLines.REPAIR_BUSY);
			return;
		}

		take(player, level, villager, held, quote, Signature.stored(signature));
	}

	private static void take(ServerPlayer player, ServerLevel level, Villager villager, ItemStack held, Quote quote, int[] signature) {
		QUOTES.remove(player.getUUID());
		if (Orders.emeralds(player.getInventory()) < quote.price()) {
			refuse(player, villager, SpeechLines.REPAIR_NO_EMERALDS, quote.price());
			return;
		}

		Orders.takeEmeralds(player.getInventory(), quote.price());
		int id = 1 + villager.getRandom().nextInt(9999);
		ItemStack item = held.copy();
		STATE.set(villager, new RepairState(id, player.getUUID(), item, quote.price(), 0, quote.ticks()));
		player.setItemInHand(InteractionHand.MAIN_HAND, ticket(new Ticket(id, villager.getUUID(), villager.getDisplayName().getString(),
			item.getHoverName().getString(), BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), quote.price(), RepairMath.hoursLeft(quote.ticks()),
			percent(RepairMath.wear(item.getDamageValue(), item.getMaxDamage())), OrderForm.Stage.WAITING, signature, new int[0])));
		villager.makeSound(SoundEvents.VILLAGER_YES);
		say(player, villager, SpeechLines.REPAIR_TAKEN, ChatFormatting.GREEN, ServerText.tr("fairtrade.repair.taken_how").withStyle(ChatFormatting.GRAY),
			item.getHoverName(), RepairMath.hoursLeft(quote.ticks()));
	}

	private static void refuse(ServerPlayer player, Villager villager, SpeechLines.Family family, Object... args) {
		QUOTES.remove(player.getUUID());
		villager.makeSound(SoundEvents.VILLAGER_NO);
		say(player, villager, family, ChatFormatting.GRAY, Component.empty(), args);
	}

	/** The master says it to the player: its words for a player who hears them, else a neutral line over the hotbar (Speech). */
	private static void say(ServerPlayer player, Villager villager, SpeechLines.Family family, ChatFormatting tone, Component note, Object... args) {
		Speech.sayTo(player, Speech.line(villager, Speech.pick(family, villager.getRandom(), args)).overlay().tone(tone).note(note));
	}

	private static int percent(double wear) {
		return (int) Math.round(wear * 100.0);
	}

	private static void pageTurn(ServerPlayer player) {
		player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** The player is by this master, alive, in the same world: close enough to sign its forms. */
	private static boolean near(ServerPlayer player, Villager villager) {
		return villager.isAlive() && villager.level() == player.level() && villager.level() instanceof ServerLevel && player.distanceTo(villager) <= REACH;
	}

	// ---- Collecting --------------------------------------------------------------------------------------------------

	/** The ticket brought to a master: its form (to sign for a ready repair, or to call one off), or the old way without the mod. */
	private static void collect(ServerPlayer player, ServerLevel level, Villager villager, Ticket ticket) {
		RepairState state = STATE.get(villager);
		if (state == null || state.id() != ticket.id() || !villager.getUUID().equals(ticket.villager())) {
			say(player, villager, SpeechLines.REPAIR_NOT_HERE, ChatFormatting.GRAY, Component.empty(), ticket.master());
			return;
		}

		if (!state.ready() && player.isShiftKeyDown()) {
			callOff(player, level, villager, state, ticket);
			return;
		}

		boolean forms = forms(player);
		if (!state.ready()) {
			say(player, villager, SpeechLines.REPAIR_NOT_READY, ChatFormatting.GRAY, ServerText.tr("fairtrade.repair.not_ready_how").withStyle(ChatFormatting.DARK_GRAY),
				RepairMath.hoursLeft(state.ticksLeft()));
			if (forms) {
				Platform.INSTANCE.send(player, form(player, ticket, OrderForm.Mode.READ, true));
				pageTurn(player);
			}

			return;
		}

		if (forms) {
			Platform.INSTANCE.send(player, form(player, ticket, OrderForm.Mode.SIGN_RECEIPT, false));
			pageTurn(player);
		} else {
			handBack(player, level, villager, state, ticket, new int[0]);
		}
	}

	/** What the player did on a repair's form. Everything is checked again here: a client may send anything. */
	public static void answer(ServerPlayer player, RepairAnswerPayload payload) {
		if (!(player.level().getEntity(payload.villager()) instanceof Villager villager)) {
			return;
		}

		switch (payload.action()) {
			case RepairAnswerPayload.HAND_OVER -> handOver(player, villager, payload.signature());
			case RepairAnswerPayload.RECEIVE -> receive(player, villager, payload.id(), payload.signature());
			case RepairAnswerPayload.CALL_OFF -> callOff(player, villager, payload.id());
			default -> {
			}
		}
	}

	/** The player signed for the repaired item: the master hands it back, if it is ready and the ticket is on them. */
	public static void receive(ServerPlayer player, Villager villager, int id, List<Integer> signature) {
		if (!enabled() || !Signature.valid(signature) || !near(player, villager)) {
			return;
		}

		Ticket ticket = ticket(findTicket(player.getInventory(), id, villager.getUUID()));
		RepairState state = STATE.get(villager);
		if (ticket != null && state != null && state.id() == id && state.ready()) {
			handBack(player, (ServerLevel) villager.level(), villager, state, ticket, Signature.stored(signature));
		}
	}

	/** The Call off button on the form: as sneaking with the ticket. */
	public static void callOff(ServerPlayer player, Villager villager, int id) {
		if (!enabled() || !near(player, villager)) {
			return;
		}

		Ticket ticket = ticket(findTicket(player.getInventory(), id, villager.getUUID()));
		RepairState state = STATE.get(villager);
		if (ticket != null && state != null && state.id() == id && !state.ready()) {
			callOff(player, (ServerLevel) villager.level(), villager, state, ticket);
		}
	}

	/** Called off: the item as it was, and the emeralds; the ticket is stamped CANCELLED. */
	private static void callOff(ServerPlayer player, ServerLevel level, Villager villager, RepairState state, Ticket ticket) {
		STATE.remove(villager);
		stamp(player.getInventory(), ticket, OrderForm.Stage.CANCELLED, ticket.received());
		Orders.give(player, level, state.item().copy());
		Orders.give(player, level, new ItemStack(Items.EMERALD, state.paid()));
		villager.makeSound(SoundEvents.VILLAGER_NO);
		say(player, villager, SpeechLines.REPAIR_CALLED_OFF, ChatFormatting.GRAY, Component.empty());
	}

	/** The repaired item back to the player; the ticket is stamped DONE, with the Received signature if there is one. */
	private static void handBack(ServerPlayer player, ServerLevel level, Villager villager, RepairState state, Ticket ticket, int[] received) {
		STATE.remove(villager);
		stamp(player.getInventory(), ticket, OrderForm.Stage.DONE, received);
		ItemStack item = state.item().copy();
		item.setDamageValue(0);
		Orders.give(player, level, item);
		villager.makeSound(SoundEvents.VILLAGER_YES);
		level.playSound(null, villager.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.NEUTRAL, 0.8F, 1.0F);
		level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, false, false, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 8, 0.4, 0.3,
			0.4, 0.0);
		say(player, villager, SpeechLines.REPAIR_DONE, ChatFormatting.GREEN, Component.empty(), item.getHoverName());
	}

	/** A ticket used in the air: its form to read, or, without the mod, where the item is and when it is ready. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		Ticket ticket = player.isSpectator() ? null : ticket(player.getItemInHand(hand));
		if (ticket == null) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			if (forms(serverPlayer)) {
				Platform.INSTANCE.send(serverPlayer, form(serverPlayer, ticket, OrderForm.Mode.READ, false));
				pageTurn(serverPlayer);
				return InteractionResult.SUCCESS;
			}

			RepairState state = null;
			Villager master = ticket.closed() ? null : findMaster(serverPlayer.level().getServer(), ticket.villager());
			if (master != null) {
				state = STATE.get(master);
			}

			Component line = ticket.stage() == OrderForm.Stage.DONE ? ServerText.tr("fairtrade.repair.ticket.collected", ticket.item(), ticket.master())
				: ticket.stage() == OrderForm.Stage.CANCELLED ? ServerText.tr("fairtrade.repair.ticket.cancelled_line", ticket.item(), ticket.master())
				: state == null || state.id() != ticket.id() ? ServerText.tr("fairtrade.repair.ticket.unknown", ticket.item(), ticket.master())
				: state.ready() ? ServerText.tr("fairtrade.repair.ticket.ready", ticket.item(), ticket.master())
				: ServerText.tr("fairtrade.repair.ticket.waiting", ticket.item(), ticket.master(), RepairMath.hoursLeft(state.ticksLeft()));
			serverPlayer.sendOverlayMessage(line.copy().withStyle(ChatFormatting.GOLD));
		}

		return InteractionResult.SUCCESS;
	}

	/**
	 * The ticket's form as things stand: asked of its master if it is about (in any dimension, loaded); else the master
	 * is far away and the hours left are not known (-1).
	 *
	 * @param cancellable  opened at the master, the repair not ready: the form has a Call off button
	 */
	private static RepairFormPayload form(ServerPlayer player, Ticket ticket, OrderForm.Mode mode, boolean cancellable) {
		Villager master = ticket.closed() ? null : findMaster(player.level().getServer(), ticket.villager());
		RepairState state = master != null ? STATE.get(master) : null;
		boolean exists = state != null && state.id() == ticket.id();
		OrderForm.Stage stage;
		int hoursLeft = 0;
		if (ticket.closed()) {
			stage = ticket.stage();
		} else if (master == null) {
			stage = OrderForm.Stage.WAITING;
			hoursLeft = -1;
		} else if (!exists) {
			stage = OrderForm.Stage.GONE;
		} else if (state.ready()) {
			stage = OrderForm.Stage.READY;
		} else {
			stage = OrderForm.Stage.WAITING;
			hoursLeft = RepairMath.hoursLeft(state.ticksLeft());
		}

		ItemStack item = exists ? state.item().copy() : ticketItem(ticket);
		return RepairFormPayload.of(master != null ? master.getId() : -1, ticket.id(), Component.literal(ticket.master()), item, stage, mode,
			ticket.price(), ticket.hours(), hoursLeft, ticket.wear(), cancellable && stage == OrderForm.Stage.WAITING,
			Signature.read(ticket.signature()), Signature.read(ticket.received()));
	}

	/** The item a ticket names, for its picture on the form; EMPTY if the ticket doesn't say (one from before the forms). */
	private static ItemStack ticketItem(Ticket ticket) {
		Identifier id = Identifier.tryParse(ticket.itemId());
		Optional<Item> item = id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
		ItemStack stack = item.map(ItemStack::new).orElse(ItemStack.EMPTY);
		if (!stack.isEmpty() && !ticket.item().isEmpty()) {
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(ticket.item()));
		}

		return stack;
	}

	/** The villager with this id, if it is about in any dimension. */
	private static @Nullable Villager findMaster(MinecraftServer server, UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(id) instanceof Villager villager && villager.isAlive()) {
				return villager;
			}
		}

		return null;
	}

	// ---- The work ----------------------------------------------------------------------------------------------------

	/** Once a second for a villager with an item to repair: work on it while it works at its shop. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % 20 != 0) {
			return;
		}

		RepairState state = STATE.get(villager);
		if (state == null || state.ready() || !Crafting.working(villager, level)) {
			return;
		}

		state = state.worked(20);
		STATE.set(villager, state);
		if (state.progress() % 100 == 0) {
			level.playSound(null, villager.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.NEUTRAL, 0.3F, 1.0F);
		}

		if (state.ready()) {
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 6, 0.3, 0.2, 0.3, 0.0);
			ServerPlayer owner = level.getServer().getPlayerList().getPlayer(state.owner());
			if (owner != null) {
				owner.sendSystemMessage(ServerText.tr("fairtrade.repair.ready", villager.getDisplayName(), state.item().getHoverName())
					.withStyle(ChatFormatting.GREEN));
			}
		}
	}

	/** A master with an item dies (or turns into something else): the item and the emeralds fall where it was. */
	public static void gone(Entity entity) {
		if (entity instanceof Villager villager && entity.level() instanceof ServerLevel level) {
			RepairState state = STATE.get(villager);
			if (state != null) {
				STATE.remove(villager);
				villager.spawnAtLocation(level, state.item().copy());
				villager.spawnAtLocation(level, new ItemStack(Items.EMERALD, state.paid()));
			}
		}
	}

	// ---- The ticket --------------------------------------------------------------------------------------------------

	public static ItemStack ticket(Ticket ticket) {
		CompoundTag repair = new CompoundTag();
		repair.putInt("id", ticket.id());
		repair.putString("villager", ticket.villager().toString());
		repair.putString("master", ticket.master());
		repair.putString("item", ticket.item());
		repair.putString("item_id", ticket.itemId());
		repair.putInt("price", ticket.price());
		repair.putInt("hours", ticket.hours());
		repair.putInt("wear", ticket.wear());
		repair.putString("stage", ticket.stage().key());
		repair.putIntArray("signature", ticket.signature());
		repair.putIntArray("received", ticket.received());
		CompoundTag tag = new CompoundTag();
		tag.put(MARK, repair);

		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		boolean cancelled = ticket.stage() == OrderForm.Stage.CANCELLED;
		boolean done = ticket.closed();
		stack.set(DataComponents.ITEM_NAME, ServerText.tr(cancelled ? "fairtrade.repair.ticket.cancelled" : done ? "fairtrade.repair.ticket.done"
			: "fairtrade.repair.ticket").withStyle(cancelled ? ChatFormatting.RED : done ? ChatFormatting.GREEN : ChatFormatting.GOLD));
		if (!done) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}

		if (FairTradeContent.isRegistered()) {
			VersionBridge.itemModel(stack, done ? Orders.DONE_MODEL : Orders.MODEL);
		}

		stack.set(DataComponents.LORE, new ItemLore(List.of(
			ServerText.tr("fairtrade.repair.ticket.what", ticket.item(), ticket.master()).withStyle(ChatFormatting.GRAY),
			ServerText.tr(done ? "fairtrade.repair.ticket.how_done" : "fairtrade.repair.ticket.how").withStyle(ChatFormatting.DARK_GRAY))));
		return stack;
	}

	public static @Nullable Ticket ticket(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || !stack.is(Items.PAPER)) {
			return null;
		}

		Optional<CompoundTag> found = data.copyTag().getCompound(MARK);
		if (found.isEmpty()) {
			return null;
		}

		// A ticket from before the forms has only the number, the master and the item's name: the rest reads as nothing known.
		CompoundTag repair = found.get();
		try {
			String stage = repair.getStringOr("stage", "");
			return new Ticket(repair.getIntOr("id", 0), UUID.fromString(repair.getStringOr("villager", "")), repair.getStringOr("master", ""),
				repair.getStringOr("item", ""), repair.getStringOr("item_id", ""), repair.getIntOr("price", 0), repair.getIntOr("hours", 0),
				repair.getIntOr("wear", 0), stage.isEmpty() ? OrderForm.Stage.WAITING : OrderForm.Stage.byKey(stage),
				Signature.stored(Signature.read(repair.getIntArray("signature").orElse(new int[0]))),
				Signature.stored(Signature.read(repair.getIntArray("received").orElse(new int[0]))));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** The ticket for this repair in the inventory, not yet stamped; EMPTY if it isn't there. */
	private static ItemStack findTicket(Inventory inventory, int id, UUID villager) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			Ticket ticket = ticket(stack);
			if (ticket != null && ticket.id() == id && ticket.villager().equals(villager) && !ticket.closed()) {
				return stack;
			}
		}

		return ItemStack.EMPTY;
	}

	/** The repair's ticket in the inventory stamped DONE or CANCELLED (it stays with the player, as paper). */
	private static void stamp(Inventory inventory, Ticket ticket, OrderForm.Stage stage, int[] received) {
		ItemStack old = findTicket(inventory, ticket.id(), ticket.villager());
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (!old.isEmpty() && inventory.getItem(slot) == old) {
				inventory.setItem(slot, ticket(ticket.at(stage, received)));
				return;
			}
		}
	}
}
