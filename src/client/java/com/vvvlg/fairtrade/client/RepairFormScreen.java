package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.paper.PaperSheet;
import com.vvvlg.fairtrade.client.paper.SignaturePad;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.network.RepairAnswerPayload;
import com.vvvlg.fairtrade.network.RepairFormPayload;
import com.vvvlg.fairtrade.network.Signature;
import com.vvvlg.fairtrade.order.OrderForm;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * A repair at a master as a form on paper, as the special order's: the master, the item with its picture and wear,
 * the price, the working hours and the terms, the customer's signature at the bottom. Opened at the master's price to
 * sign (Sign, Clear; Refuse at the top right): signing hands the item over. A ticket opens it to read, with the hours
 * left or "ready"; brought to the master in the works it has a Call off button, ready a Received line to sign. Collected
 * it wears a DONE stamp, called off a CANCELLED one.
 */
public class RepairFormScreen extends Screen {
	private static final int SHEET_W = 320;
	private static final int MARGIN = 14;
	private static final int BUTTON_W = 64;
	private static final int BUTTON_H = 16;
	/** The item's line: its picture and name beside it. */
	private static final int ITEM_H = 18;
	private static final int SIGNATURES = PaperSheet.LINE + Signature.HEIGHT + 4 + BUTTON_H;

	private final RepairFormPayload form;
	private final OrderForm.Stage stage;
	private final OrderForm.Mode mode;
	private final SignaturePad customer;
	private final SignaturePad received;
	private boolean sent;
	private @Nullable Button sign;

	public RepairFormScreen(RepairFormPayload form) {
		super(Component.translatable("fairtrade.repair.form.title"));
		this.form = form;
		this.stage = form.stage();
		this.mode = form.mode();
		this.customer = new SignaturePad(form.signature());
		this.received = new SignaturePad(form.received());
	}

	/** The line being signed now; null if the form is only to read. */
	private @Nullable SignaturePad signing() {
		if (this.sent || !OrderForm.signing(this.stage, this.mode)) {
			return null;
		}

		return this.mode == OrderForm.Mode.SIGN_RECEIPT ? this.received : this.customer;
	}

	// ---- What it says -----------------------------------------------------------------------------------------------

	private int textWidth() {
		return SHEET_W - MARGIN * 2;
	}

	/** The lines under the item's, each with its colour. */
	private List<Line> lines() {
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(Component.translatable("fairtrade.repair.form.price", this.form.price()), PaperSheet.INK, 2));
		lines.add(new Line(Component.translatable("fairtrade.repair.form.term", this.form.hours()), PaperSheet.INK, 6));
		lines.add(new Line(Component.translatable("fairtrade.order.form.terms"), PaperSheet.FADED, 1));
		for (String term : List.of("shop", "kept", "call_off")) {
			lines.add(new Line(Component.translatable("fairtrade.repair.form.terms." + term), PaperSheet.FADED, 1));
		}

		if (this.stage != OrderForm.Stage.DRAFT) {
			lines.add(new Line(this.status(), this.stage == OrderForm.Stage.GONE || this.stage == OrderForm.Stage.CANCELLED ? PaperSheet.STAMP
				: PaperSheet.INK, 0));
		}

		return lines;
	}

	private record Line(Component text, int color, int gap) {
	}

	private Component status() {
		return switch (this.stage) {
			case WAITING -> this.form.hoursLeft() < 0 ? Component.translatable("fairtrade.repair.form.status.far")
				: Component.translatable("fairtrade.repair.form.status.waiting", this.form.hoursLeft());
			case READY -> Component.translatable(this.mode == OrderForm.Mode.SIGN_RECEIPT ? "fairtrade.repair.form.status.sign_for"
				: "fairtrade.repair.form.status.ready");
			case DONE -> Component.translatable("fairtrade.repair.form.status.done");
			case GONE -> Component.translatable("fairtrade.repair.form.status.gone");
			case CANCELLED -> Component.translatable("fairtrade.repair.form.status.cancelled");
			case DRAFT -> Component.empty();
		};
	}

	private Component master() {
		return Component.translatable("fairtrade.order.form.master", this.form.master());
	}

	private Component item() {
		Component name = this.form.item().isEmpty() ? Component.literal("?") : this.form.item().getHoverName();
		return this.form.wear() > 0 ? Component.translatable("fairtrade.repair.form.item_worn", name, this.form.wear())
			: Component.translatable("fairtrade.repair.form.item", name);
	}

	private int headHeight() {
		return 10 + 12 + (this.form.id() != 0 ? PaperSheet.LINE : 0) + 6;
	}

	private int sheetHeight() {
		int height = this.headHeight() + PaperSheet.height(this.font, this.master(), this.textWidth()) + 4 + ITEM_H + 2;
		for (Line line : this.lines()) {
			height += PaperSheet.height(this.font, line.text(), this.textWidth()) + line.gap();
		}

		return height + 8 + SIGNATURES + 10;
	}

	private int left() {
		return (this.width - SHEET_W) / 2;
	}

	private int top() {
		return Math.max(4, (this.height - this.sheetHeight()) / 2);
	}

	/** The customer's signature line (top left), for tests too. */
	public int customerX() {
		return this.left() + MARGIN;
	}

	public int customerY() {
		return this.buttonsY() - 4 - Signature.HEIGHT;
	}

	/** The Received line, beside the customer's on the right, for tests too. */
	public int receivedX() {
		return this.left() + SHEET_W - MARGIN - Signature.WIDTH;
	}

	public int receivedY() {
		return this.customerY();
	}

	private int buttonsY() {
		return this.top() + this.sheetHeight() - 10 - BUTTON_H;
	}

	// ---- Buttons ------------------------------------------------------------------------------------------------------

	@Override
	protected void init() {
		this.customer.moveTo(this.customerX(), this.customerY());
		this.received.moveTo(this.receivedX(), this.receivedY());
		int right = this.left() + SHEET_W - MARGIN;
		int buttonsY = this.buttonsY();
		SignaturePad pad = this.signing();
		if (pad == null) {
			this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.bounds(right - BUTTON_W, buttonsY, BUTTON_W, BUTTON_H).build());
			if (this.form.cancellable() && !this.sent) {
				int width = Math.max(BUTTON_W, this.font.width(Component.translatable("fairtrade.repair.form.call_off")) + 12);
				this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.repair.form.call_off"), button -> this.callOff())
					.bounds(right - BUTTON_W - 4 - width, buttonsY, width, BUTTON_H).build());
			}

			return;
		}

		int end = pad.x() + Signature.WIDTH;
		this.sign = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.sign"), button -> this.submit())
			.bounds(end - BUTTON_W, buttonsY, BUTTON_W, BUTTON_H).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.clear"), button -> {
			pad.clear();
			this.updateSign();
		}).bounds(end - BUTTON_W * 2 - 4, buttonsY, BUTTON_W, BUTTON_H).build());
		if (OrderForm.refusable(this.stage, this.mode)) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.refuse"), button -> this.onClose())
				.bounds(this.left() + SHEET_W - 5 - BUTTON_W, this.top() + 5, BUTTON_W, BUTTON_H).build());
		}

		this.updateSign();
	}

	private void updateSign() {
		SignaturePad pad = this.signing();
		if (this.sign != null && pad != null) {
			this.sign.active = pad.valid();
		}
	}

	/** Signed: the item is handed over, or signed for (the master hands it back). */
	private void submit() {
		SignaturePad pad = this.signing();
		if (pad == null || !pad.valid()) {
			return;
		}

		int action = this.mode == OrderForm.Mode.SIGN_RECEIPT ? RepairAnswerPayload.RECEIVE : RepairAnswerPayload.HAND_OVER;
		this.send(new RepairAnswerPayload(this.form.villager(), this.form.id(), action, pad.points()));
	}

	public void callOff() {
		this.send(new RepairAnswerPayload(this.form.villager(), this.form.id(), RepairAnswerPayload.CALL_OFF, List.of()));
	}

	private void send(RepairAnswerPayload answer) {
		if (ClientPlatform.INSTANCE.canSend(RepairAnswerPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(answer);
		}

		this.sent = true;
		this.onClose();
	}

	// ---- Drawing the form -----------------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		PaperSheet.sheet(graphics, this.left(), this.top(), SHEET_W, this.sheetHeight());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int x = this.left();
		int y = this.top();
		int width = this.textWidth();
		graphics.centeredText(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), x + SHEET_W / 2, y + 10, PaperSheet.INK);
		int lineY = y + 22;
		if (this.form.id() != 0) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.order.form.number", OrderForm.number(this.form.id())), x + SHEET_W / 2, lineY,
				PaperSheet.FADED);
			lineY += PaperSheet.LINE;
		}

		lineY += 6;
		lineY = PaperSheet.paragraph(graphics, this.font, this.master(), x + MARGIN, lineY, width, PaperSheet.INK) + 4;
		if (!this.form.item().isEmpty()) {
			graphics.item(this.form.item(), x + MARGIN, lineY);
		}

		graphics.text(this.font, this.item(), x + MARGIN + 20, lineY + 4, PaperSheet.INK, false);
		lineY += ITEM_H + 2;
		for (Line line : this.lines()) {
			lineY = PaperSheet.paragraph(graphics, this.font, line.text(), x + MARGIN, lineY, width, line.color()) + line.gap();
		}

		PaperSheet.signature(graphics, this.font, Component.translatable("fairtrade.order.form.customer"), this.customerX(), this.customerY(),
			this.customer.points(), this.signing() == this.customer);
		if (OrderForm.showsReceipt(this.stage, this.mode)) {
			PaperSheet.signature(graphics, this.font, Component.translatable("fairtrade.order.form.received"), this.receivedX(), this.receivedY(),
				this.received.points(), this.signing() == this.received);
		}

		if (this.stage == OrderForm.Stage.DONE || this.stage == OrderForm.Stage.CANCELLED) {
			boolean done = this.stage == OrderForm.Stage.DONE;
			PaperSheet.stamp(graphics, this.font, Component.translatable(done ? "fairtrade.repair.form.stamp" : "fairtrade.repair.form.stamp_cancelled"),
				x + SHEET_W * 0.68F, y + this.headHeight() + 40.0F, done ? PaperSheet.STAMP_DONE : PaperSheet.STAMP);
		}
	}

	// ---- Signing --------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		SignaturePad pad = this.signing();
		if (pad != null && pad.press(event.x(), event.y(), event.button())) {
			this.updateSign();
			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		SignaturePad pad = this.signing();
		if (pad != null && pad.drag(event.x(), event.y())) {
			this.updateSign();
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		SignaturePad pad = this.signing();
		return pad != null && pad.release() || super.mouseReleased(event);
	}

	/** What the form is for, for tests. */
	public OrderForm.Mode mode() {
		return this.mode;
	}

	/** Whether it has the Call off button, for tests. */
	public boolean cancellable() {
		return this.form.cancellable();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
