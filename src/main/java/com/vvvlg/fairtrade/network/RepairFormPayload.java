package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.order.OrderForm;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * Server to client: a repair's form, to show. The master's price to sign (the item handed over), a ticket to read, a
 * ready repair to sign for, or one in the works brought to the master, which may be called off. Its stages and modes
 * are the special order's ({@link OrderForm}).
 *
 * @param villager   the master's entity id; -1 if it isn't about
 * @param id         the repair's number; 0 for one not taken yet
 * @param master     who repairs it
 * @param item       the item, as it was brought
 * @param numbers    the {@link OrderForm.Stage} and {@link OrderForm.Mode} ordinals, the price, the working hours it
 *                   takes, the hours left, the wear in percent, and 1 if it may be called off here
 * @param signature  the customer's signature, see {@link Signature}; empty if not signed
 * @param received   the Received signature; empty if not signed for
 */
public record RepairFormPayload(int villager, int id, Component master, ItemStack item, List<Integer> numbers, List<Integer> signature,
	List<Integer> received) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RepairFormPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("repair_form"));
	private static final int NUMBERS = 7;

	public static final StreamCodec<RegistryFriendlyByteBuf, RepairFormPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, RepairFormPayload::villager,
		ByteBufCodecs.VAR_INT, RepairFormPayload::id,
		ComponentSerialization.TRUSTED_STREAM_CODEC, RepairFormPayload::master,
		ItemStack.OPTIONAL_STREAM_CODEC, RepairFormPayload::item,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(NUMBERS)), RepairFormPayload::numbers,
		Signature.CODEC, RepairFormPayload::signature,
		Signature.CODEC, RepairFormPayload::received,
		RepairFormPayload::new
	);

	public static RepairFormPayload of(int villager, int id, Component master, ItemStack item, OrderForm.Stage stage, OrderForm.Mode mode, int price,
		int hours, int hoursLeft, int wear, boolean cancellable, List<Integer> signature, List<Integer> received) {
		return new RepairFormPayload(villager, id, master, item, List.of(stage.ordinal(), mode.ordinal(), price, hours, hoursLeft, wear, cancellable ? 1 : 0),
			signature, received);
	}

	private int number(int index) {
		return index < this.numbers.size() ? this.numbers.get(index) : 0;
	}

	public OrderForm.Stage stage() {
		OrderForm.Stage[] stages = OrderForm.Stage.values();
		int stage = this.number(0);
		return stage >= 0 && stage < stages.length ? stages[stage] : OrderForm.Stage.GONE;
	}

	public OrderForm.Mode mode() {
		OrderForm.Mode[] modes = OrderForm.Mode.values();
		int mode = this.number(1);
		return mode >= 0 && mode < modes.length ? modes[mode] : OrderForm.Mode.READ;
	}

	public int price() {
		return this.number(2);
	}

	public int hours() {
		return this.number(3);
	}

	public int hoursLeft() {
		return this.number(4);
	}

	public int wear() {
		return this.number(5);
	}

	public boolean cancellable() {
		return this.number(6) == 1;
	}

	@Override
	public CustomPacketPayload.Type<RepairFormPayload> type() {
		return TYPE;
	}
}
