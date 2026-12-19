package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.HandMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.network.TabletMapPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload.Known;
import com.vvvlg.fairtrade.network.UnionTabletPayload.Place;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionJournalRequestPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload.Resident;
import com.vvvlg.fairtrade.union.ChalkIcons;
import com.vvvlg.fairtrade.union.ChalkMath;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.union.TabletChart;
import com.vvvlg.fairtrade.union.TabletWords;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet: the board in the hand from near, a sheet of paper under its clip ({@link PaperBoard}), drawn in pencil
 * and ink. In the first person it is read on the item itself, held up before the eyes ({@link #inHand}): this screen then
 * draws nothing of its own, the hand's renderer asks it for the page, and the mouse is told where on the sheet it is.
 * Else the board slides up from below. Then the page is drawn
 * stroke by stroke and word by word, with a quiet scratch; a click or a key shows it all at once. "My affairs": a week
 * of what the village held against the player as a line, the levels it grumbles and rallies from as red dashes, the
 * causes as little pictures with hatched bars, and the short lines (mood, the rally, the petition, ignored rallies, a
 * boycott). "Villagers": a head with a nose for each, its profession, how tired as a hatched bar, red bars over one
 * locked up or kept in a boat, a red cross over one on sick leave. In survival only words (see {@link TabletWords}); in
 * creative the numbers on the axes, by the bars and the fatigue in percent. "Villages": every village that knows the
 * player, the step there and a bar to the next one. Time is real time, not ticks, so the pencil
 * moves as smoothly as the frames.
 *
 * <p>The button at the left turns to the next page: the sheet folds up over the clip. "More", in pencil under the page, grows
 * the board to nearly the whole screen (it doesn't slide in again) and draws
 * the detail page on it, the same way: the village's attitude over two weeks and the journal ({@link TabletDetail}).
 * "Back" shrinks it again.
 */
public class UnionTabletScreen extends Screen {
	private static final int BOARD_W = 300;
	private static final int BOARD_H = 210;
	/** The detail page's board: nearly the whole screen, up to this. */
	private static final int DETAIL_W = 560;
	private static final int DETAIL_H = 340;
	private static final int PAD = 10;
	private static final int LINE = 10;
	private static final int BUTTON_W = 80;
	private static final int BUTTON_H = 16;
	/** On the board: the title's line, where the page starts, where it ends (the buttons are under it). */
	private static final int TITLE_Y = 8;
	private static final int CONTENT_Y = 26;
	private static final int CONTENT_BOTTOM = BOARD_H - PAD - BUTTON_H - 4;
	/** "My affairs": the chart's column (the notes are right of it), the chart's height, a cause's bar. */
	private static final int CHART_COLUMN = 156;
	private static final int CHART_H = 52;
	private static final int CAUSE_LINE = 11;
	private static final int CAUSE_BAR = 64;
	/** A cause's sign, and a profession's by a villager's head: pixels across. */
	private static final int CAUSE_ICON = 9;
	private static final int PROFESSION_ICON = 12;
	/** "Villagers": two to a row (professions are long words), room for the scroll arrows on the right. */
	private static final int COLUMNS = 2;
	private static final int GRID_W = BOARD_W - 2 * PAD - 8;
	private static final int CELL_H = 30;
	private static final int FATIGUE_BAR = 64;
	/** "Villages": a village to a row of two lines; the step's column, then the bar to the next step. */
	private static final int VILLAGE_H = 25;
	private static final int STEP_W = 96;
	private static final int STEP_BAR = 56;
	/** The board grows to the detail page's size, or back, this long (milliseconds). */
	private static final double GROW_MS = 300.0;
	/** A bubble by a point is drawn this long. */
	private static final double BUBBLE_MS = 220.0;
	/** A page folds up and is gone in this time. */
	private static final double FOLD_MS = 340.0;
	/** The pencil is heard no more often than this: its sound is long. */
	private static final double PENCIL_MS = 420.0;
	private static final long SEED = 0x7AB1E7C4A1L;
	/** Without the village from above, the map draws a block this many pixels wide at most. */
	private static final double MAP_NEAREST = 4.0;
	/** A right click or the wheel brings the map this much nearer. */
	private static final int MAP_ZOOM = 2;
	private static final String[] BELL = {"    #    ", "  #####  ", "  #   #  ", "  #   #  ", " #     # ", "#########", "    #    "};
	private static final int FRAME = PaperBoard.FRAME;
	/**
	 * On the item its sheet, 11 by 8 of the model's pixels, is this many of the page's across and down, short or for the
	 * detail page, and the board's place on it: {x, y, width, height}. The clip lies over the left edge.
	 */
	private static final int[] SHEET = {316, 230};
	private static final int[] SHEET_BOARD = {20, 10, BOARD_W, BOARD_H};
	private static final int[] DETAIL_SHEET = {456, 332};
	private static final int[] DETAIL_SHEET_BOARD = {34, 2, 426, 328};

	private final UnionTabletPayload data;
	private final long opened = System.nanoTime();
	/** For tests: the time stands still at this many milliseconds after opening (negative: it runs). */
	private double frozen = -1.0;
	/** The board is in place for good: the drawing was skipped or a page changed (else it is where its slide has got). */
	private boolean placed;
	/** This page is drawn in full: skipped, or scrolled. */
	private boolean skipped;
	/** When this page's drawing started, in milliseconds after opening: the first once the board is in. */
	private double pageStart = ChalkSchedule.SLIDE_MS;
	/** When the pencil was last heard, in milliseconds into the page's drawing. */
	private double lastSound = -PENCIL_MS;
	/** The short page shown; the button under it turns to the next. */
	private Side side = Side.AFFAIRS;
	/** The detail page is shown, on the grown board. */
	private boolean detail;
	/** Read on the item in the hand: finds where on its sheet the mouse is. Null: the board is on the screen. */
	private @Nullable Finger finger;
	/** The page before, while it is turned over, and since when. */
	private List<ChalkSketch.Mark> turned = List.of();
	private double foldStart = -FOLD_MS;
	/** How many sheets thrown back over the clip are coming back over the first page; none while one is turned over. */
	private int unfold;
	/** When the board last started to grow or shrink, in milliseconds after opening. */
	private double growStart = -GROW_MS;
	private int scroll;
	private int journalScroll;
	private @Nullable UnionJournalPayload journal;
	private boolean journalAsked;
	private @Nullable TabletDetail page;
	/** The entry of the journal clicked (its point ringed, its bubble shown); -1: none. */
	private int highlighted = -1;
	/** For tests: the entry whose point counts as under the mouse; -1: the mouse decides. */
	private int pinned = -1;
	private int bubbleEntry = -1;
	private double bubbleStart;
	private TabletDetail.@Nullable Bubble bubble;
	private ChalkSchedule bubbleSchedule = new ChalkSchedule(List.of());
	private List<ChalkSketch.Mark> marks = List.of();
	private ChalkSchedule schedule = new ChalkSchedule(List.of());
	private List<ChalkSketch.Hint> hints = List.of();
	/** The buttons drawn in pencil. */
	private List<PencilButton> pencilButtons = List.of();
	/** The map page: its middle in blocks east and south of the bell, how near (1: the map as wide as the page). */
	private double mapX;
	private double mapZ;
	private int mapZoom = 1;
	/** The map as laid out; null on the other pages. */
	private @Nullable MapDrawn mapDrawn;
	/** While the map is dragged: where on the page the mouse took it, and its middle then. */
	private double @Nullable [] mapDrag;
	/** For tests: the shop whose house counts as under the mouse; -1: the mouse decides. */
	private int mapPinned = -1;
	private @Nullable Button toggle;
	private @Nullable Button done;
	private final PaperBoard paperBoard = new PaperBoard();

	/** Where on the sheet in the hand the mouse on the screen is: how far across and down, 0 to 1 on the sheet. */
	@FunctionalInterface
	public interface Finger {
		double[] at(double mouseX, double mouseY);
	}

	/** The map as drawn on a page: its picture (null without the village from above), the shops' signs {x, y, shop, size}. */
	record MapDrawn(TabletMapView.@Nullable View view, List<int[]> signs, List<List<Component>> about) {
		/** What the shop's sign says (who works there, how far), for the mouse on its house too; none for no shop. */
		List<Component> about(int shop) {
			return shop > 0 && shop <= this.about.size() ? this.about.get(shop - 1) : List.of();
		}

		/** The shop whose sign or house is under this point of the page: one more than its place's index, 0 none. */
		int shopAt(double x, double y) {
			for (int[] sign : this.signs) {
				if (x >= sign[0] && y >= sign[1] && x < sign[0] + sign[3] && y < sign[1] + sign[3]) {
					return sign[2];
				}
			}

			return this.view != null ? this.view.shopAt(x, y) : 0;
		}
	}

	/** "More", "Back" and, on the item, the others too: pencil in a pencil box. */
	private record PencilButton(int x, int y, int width, Runnable press) {
		boolean over(double mouseX, double mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + BUTTON_H;
		}
	}

	/** The short pages, in the order the button turns them. */
	private enum Side {
		AFFAIRS("fairtrade.tablet.affairs", "fairtrade.tablet.show_affairs"),
		VILLAGERS("fairtrade.tablet.villagers", "fairtrade.tablet.show_villagers"),
		VILLAGES("fairtrade.tablet.villages", "fairtrade.tablet.show_villages"),
		MAP("fairtrade.tablet.map", "fairtrade.tablet.show_map");

		final String title;
		final String button;

		Side(String title, String button) {
			this.title = title;
			this.button = button;
		}
	}

	public UnionTabletScreen(UnionTabletPayload data) {
		super(Component.translatable("fairtrade.tablet.title"));
		this.data = data;
	}

	// ---- Time ----------------------------------------------------------------------------------------------------------

	/** Milliseconds since the tablet opened. */
	private double now() {
		return this.frozen >= 0.0 ? this.frozen : (System.nanoTime() - this.opened) / 1.0E6;
	}

	/** Milliseconds into this page's drawing. */
	private double drawTime() {
		return this.skipped ? ChalkSchedule.DRAW_MS : Math.max(0.0, this.now() - this.pageStart);
	}

	/** How far below its place the board still is. */
	private int slide() {
		return this.placed ? 0 : ChalkSchedule.slideOffset(this.now(), this.height - this.rect(false)[1] + FRAME);
	}

	/** Whether the board is still sliding in or growing, or the pencil still drawing. */
	public boolean animating() {
		return !this.skipped && !ChalkSchedule.drawn(this.drawTime());
	}

	private boolean growing() {
		return this.now() - this.growStart < GROW_MS;
	}

	private boolean folding() {
		return this.now() - this.foldStart < FOLD_MS;
	}

	/** Reads it on the item in the hand, which comes up before the eyes first. */
	public UnionTabletScreen inHand(Finger finger) {
		this.finger = finger;
		this.placed = true;
		this.pageStart = HandMath.RAISING;
		return this;
	}

	public boolean inHand() {
		return this.finger != null;
	}

	/** On the item: how many of the page's pixels its sheet is across and down. */
	int[] sheet() {
		return this.detail ? DETAIL_SHEET : SHEET;
	}

	/** On the item: how near it is held, 0 for the short pages to 1 for the detail page. */
	double near() {
		double t = HandMath.smooth((this.now() - this.growStart) / GROW_MS);
		return this.detail ? t : 1.0 - t;
	}

	/** On the item: how far over the clip the page before has gone, 0 to 1; negative when none is being turned. */
	double turning() {
		return this.folding() && this.unfold == 0 ? (this.now() - this.foldStart) / FOLD_MS : -1.0;
	}

	/**
	 * On the item: how many sheets hang thrown back over the clip, one for each page before this one (one still being
	 * turned over isn't one yet; none while they all come back).
	 */
	public int thrownBack() {
		return this.folding() && this.unfold > 0 ? 0 : Math.max(0, this.depth(this.side) - (this.folding() ? 1 : 0));
	}

	/** On the item: how far back the sheets thrown over the clip have come, 0 to 1, on the way to the first page; else negative. */
	public double returning() {
		return this.folding() && this.unfold > 0 ? (this.now() - this.foldStart) / FOLD_MS : -1.0;
	}

	/** How many sheets come back over the first page. */
	int returningSheets() {
		return this.unfold;
	}

	/** How many pages come before this one: as many sheets are thrown back over the clip. */
	private int depth(Side page) {
		Side at = Side.AFFAIRS;
		for (int depth = 0; depth < Side.values().length; depth++) {
			if (at == page) {
				return depth;
			}

			at = this.next(at);
		}

		return 0;
	}

	/** Shows the page all at once, the board in place. */
	public void skipAnimation() {
		this.placed = true;
		this.skipped = true;
		this.growStart = Math.min(this.growStart, this.now() - GROW_MS);
		this.foldStart = Math.min(this.foldStart, this.now() - FOLD_MS);
	}

	/** For tests: stops the clock at this many milliseconds after opening, for a screenshot of the page half drawn. */
	public void freezeAt(double ms) {
		this.frozen = Math.max(0.0, ms);
	}

	/** Which page is shown, for tests. */
	public boolean showsVillagers() {
		return this.side == Side.VILLAGERS;
	}

	public boolean showsVillages() {
		return this.side == Side.VILLAGES;
	}

	public boolean showsMap() {
		return this.side == Side.MAP;
	}

	/** For tests: the shop (one more than its place's index) whose house is outlined as if the mouse were on it; -1: none pinned. */
	public void pinMapShop(int shop) {
		this.mapPinned = shop;
	}

	/** For tests: a right click on the map this far across and down it; how near it is then (1, or nearer). */
	public int clickMap(double across, double down) {
		TabletMapView.View view = this.mapDrawn != null ? this.mapDrawn.view() : null;
		if (view != null) {
			this.zoomMap(view, view.x + across * view.columns, view.y + down * view.rows, this.mapZoom == 1 ? MAP_ZOOM : 1);
		}

		return this.mapZoom;
	}

	public boolean showsDetail() {
		return this.detail;
	}

	/** What the board shows, for tests. */
	public UnionTabletPayload data() {
		return this.data;
	}

	/** For tests: the middle of a button drawn in pencil, left to right, on the item's sheet: 0 to 1 across and down. */
	public double[] button(int index) {
		PencilButton button = this.pencilButtons.get(index);
		return new double[] {(button.x() + button.width() / 2.0) / this.sheet()[0], (button.y() + BUTTON_H / 2.0) / this.sheet()[1]};
	}

	/** For tests: whether the journal has come, and how many entries it has. */
	public int journalSize() {
		return this.journal != null ? this.journal.entries().size() : -1;
	}

	/** For tests: the journal, once it has come. */
	public @Nullable UnionJournalPayload journal() {
		return this.journal;
	}

	/** For tests: the bubble of the entry is shown as if the mouse were on its point, drawn at once; -1: the mouse decides. */
	public void hover(int entry) {
		this.pinned = entry;
		this.bubbleEntry = -2;
		this.bubbleStart = this.now() - BUBBLE_MS;
	}

	// ---- Layout --------------------------------------------------------------------------------------------------------

	/** The board's place on the screen, short or for the detail page: {x, y, width, height}. */
	private int[] rect(boolean detail) {
		if (this.finger != null) {
			return detail ? DETAIL_SHEET_BOARD : SHEET_BOARD;
		}

		if (!detail) {
			return new int[] {(this.width - BOARD_W) / 2, Math.max(FRAME + 2, (this.height - BOARD_H) / 2), BOARD_W, BOARD_H};
		}

		int width = Math.max(BOARD_W, Math.min(DETAIL_W, this.width - 2 * FRAME - 8));
		int height = Math.max(BOARD_H, Math.min(DETAIL_H, this.height - 2 * FRAME - 8));
		return new int[] {(this.width - width) / 2, Math.max(FRAME + 2, (this.height - height) / 2), width, height};
	}

	/** Where the board is now: growing from one size to the other, easing out. */
	private int[] board() {
		int[] to = this.rect(this.detail);
		double t = (this.now() - this.growStart) / GROW_MS;
		if (t >= 1.0) {
			return to;
		}

		int[] from = this.rect(!this.detail);
		double eased = ChalkSchedule.easeOutCubic(t);
		int[] now = new int[4];
		for (int i = 0; i < 4; i++) {
			now[i] = from[i] + (int) Math.round((to[i] - from[i]) * eased);
		}

		return now;
	}

	private int left() {
		return this.rect(this.detail)[0];
	}

	private int top() {
		return this.rect(this.detail)[1];
	}

	@Override
	protected void init() {
		int[] board = this.rect(this.detail);
		// The page before lies where the window had it.
		this.foldStart = -FOLD_MS;
		int y = buttonY(board);
		if (this.finger != null) {
			// On the item the buttons are in pencil, all of them.
			this.scroll = Math.min(this.scroll, this.maxScroll());
			this.layOut();
			return;
		}

		if (!this.detail) {
			this.toggle = this.addRenderableWidget(Button.builder(this.toggleLabel(), button -> this.flip())
				.bounds(board[0] + PAD, y, BUTTON_W, BUTTON_H).build());
		} else {
			this.toggle = null;
		}

		this.done = this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(board[0] + board[2] - PAD - BUTTON_W, y, BUTTON_W, BUTTON_H).build());
		this.scroll = Math.min(this.scroll, this.maxScroll());
		this.layOut();
		this.showButtons();
	}

	private static int buttonY(int[] board) {
		return board[1] + board[3] - PAD - BUTTON_H + 2;
	}

	/** The button names the page it turns to. */
	private Component toggleLabel() {
		return Component.translatable(this.next().button);
	}

	/** The page after this one; "Villages" only with village trust on (the server sent some). */
	private Side next() {
		return this.next(this.side);
	}

	private Side next(Side page) {
		return switch (page) {
			case AFFAIRS -> Side.VILLAGERS;
			case VILLAGERS -> this.data.villages().isEmpty() ? this.afterVillages() : Side.VILLAGES;
			case VILLAGES -> this.afterVillages();
			case MAP -> Side.AFFAIRS;
		};
	}

	/** "Map" only with the map on the tablet (the server sent the places). */
	private Side afterVillages() {
		return this.data.places().isEmpty() ? Side.AFFAIRS : Side.MAP;
	}

	/** The buttons come with the board, once it is in and grown. */
	private void showButtons() {
		boolean in = (this.placed || ChalkSchedule.slidIn(this.now())) && !this.growing();
		if (this.toggle != null) {
			this.toggle.visible = in;
		}

		if (this.done != null) {
			this.done.visible = in;
		}
	}

	/** A page drawn anew, the board staying where it is. */
	private void newPage() {
		this.placed = true;
		this.skipped = false;
		this.pageStart = Math.max(this.now(), Math.max(this.growStart + GROW_MS, this.foldStart + FOLD_MS));
		this.lastSound = -PENCIL_MS;
	}

	/** Turns to the next short page; the one before folds up over the clip, the board stays. */
	public void flip() {
		Side before = this.side;
		this.side = this.next();
		this.scroll = 0;
		this.turned = this.marks;
		this.foldStart = this.now();
		// Back to the first page all the sheets thrown over the clip come back; any other page, one more goes over.
		this.unfold = this.side == Side.AFFAIRS ? this.depth(before) : 0;
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F, 0.6F));
		this.newPage();
		if (this.toggle != null) {
			this.toggle.setMessage(this.toggleLabel());
		}

		this.layOut();
	}

	/** "More": the board grows to nearly the whole screen and the detail page is drawn on it, once its journal has come. */
	public void showDetail() {
		if (this.detail) {
			return;
		}

		if (!this.journalAsked && ClientPlatform.INSTANCE.canSend(UnionJournalRequestPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new UnionJournalRequestPayload(this.data.bell()));
			this.journalAsked = true;
		}

		this.switchTo(true);
	}

	/** "Back": the board shrinks again and the short page is drawn anew. */
	public void back() {
		if (this.detail) {
			this.switchTo(false);
		}
	}

	private void switchTo(boolean detail) {
		this.detail = detail;
		this.growStart = this.now();
		this.foldStart = -FOLD_MS;
		this.highlighted = -1;
		this.journalScroll = 0;
		this.bubbleEntry = -1;
		this.newPage();
		this.rebuildWidgets();
	}

	/** The journal came from the server: the detail page is drawn with it. */
	public void receive(UnionJournalPayload journal) {
		this.journal = journal;
		if (this.detail) {
			if (!this.skipped) {
				this.newPage();
			}

			this.layOut();
		}
	}

	/** Lays the page's marks out, in drawing order. */
	private void layOut() {
		int[] board = this.rect(this.detail);
		ChalkSketch sketch = new ChalkSketch(this.detail ? 3L : this.side == Side.MAP ? 5L : this.side == Side.VILLAGES ? 4L : this.side == Side.VILLAGERS ? 2L : 1L);
		this.title(sketch, board);
		this.page = null;
		this.mapDrawn = null;
		if (this.detail) {
			if (this.journal != null) {
				this.page = TabletDetail.layOut(sketch, this.font, board, this.journal, this.journalScroll, board[1] + board[3] - PAD - BUTTON_H - 4);
				this.journalScroll = this.page.scroll();
			} else {
				sketch.text("...", board[0] + board[2] / 2 - 6, board[1] + board[3] / 2 - 4, PaperBoard.PENCIL);
			}
		} else {
			switch (this.side) {
				case AFFAIRS -> this.affairsPage(sketch);
				case VILLAGERS -> this.villagerPage(sketch);
				case VILLAGES -> this.villagesPage(sketch);
				case MAP -> this.mapPage(sketch);
			}
		}

		this.pencilButtons(sketch, board);
		this.marks = sketch.marks();
		this.hints = sketch.hints();
		this.schedule = new ChalkSchedule(sketch.weights());
		this.bubbleEntry = this.pinned >= 0 ? -2 : -1;
	}

	/**
	 * "More" in the middle under a short page, "Back" at the left under the detail page; on the item, the next page's
	 * button at the left and "Done" at the right too.
	 */
	private void pencilButtons(ChalkSketch sketch, int[] board) {
		List<PencilButton> buttons = new ArrayList<>();
		int left = board[0] + PAD;
		if (this.detail) {
			buttons.add(this.pencilButton(sketch, board, Component.translatable("fairtrade.tablet.back"), left, 0.0, this::back));
		} else {
			int toggleEnd = left + BUTTON_W;
			if (this.finger != null) {
				PencilButton toggle = this.pencilButton(sketch, board, this.toggleLabel(), left, 0.0, this::flip);
				buttons.add(toggle);
				toggleEnd = toggle.x() + toggle.width();
			}

			// The modules screen, just left of where Done is (drawn here, or a button of the window); "More" between.
			int done = this.finger != null ? this.width(CommonComponents.GUI_DONE.getString()) + 12 : BUTTON_W;
			PencilButton modules = this.pencilButton(sketch, board, Component.translatable("fairtrade.tablet.modules.button"),
				board[0] + board[2] - PAD - done - 6, 1.0, () -> TabletModulesScreen.open(this.minecraft));
			buttons.add(this.pencilButton(sketch, board, Component.translatable("fairtrade.tablet.more"), (toggleEnd + modules.x()) / 2, 0.5, this::showDetail));
			buttons.add(modules);
		}

		if (this.finger != null) {
			buttons.add(this.pencilButton(sketch, board, CommonComponents.GUI_DONE, board[0] + board[2] - PAD, 1.0, this::onClose));
		}

		this.pencilButtons = List.copyOf(buttons);
	}

	/** @param share  how much of the button is left of x: 0 none, 0.5 half, 1 all */
	private PencilButton pencilButton(ChalkSketch sketch, int[] board, Component text, int x, double share, Runnable press) {
		String label = text.getString();
		int width = this.width(label) + 12;
		int left = x - (int) Math.round(width * share);
		int y = buttonY(board);
		sketch.box(left, y, width, BUTTON_H, PaperBoard.PENCIL);
		sketch.text(label, left + 6, y + 4, PaperBoard.PENCIL);
		return new PencilButton(left, y, width, press);
	}

	/** The mouse on the page: where it is on the screen, or on the item's sheet. */
	private double[] onPage(double mouseX, double mouseY) {
		if (this.finger == null) {
			return new double[] {mouseX, mouseY};
		}

		double[] at = this.finger.at(mouseX, mouseY);
		return new double[] {at[0] * this.sheet()[0], at[1] * this.sheet()[1]};
	}

	private int width(String text) {
		return this.font.width(Component.literal(text));
	}

	private String fit(String text, int width) {
		return ChalkMath.fit(text, width, this::width);
	}

	private static Component word(String key) {
		return Component.translatable("fairtrade.tablet.word." + key);
	}

	/** The page's name on the left, the village on the right, a line under them. */
	private void title(ChalkSketch sketch, int[] board) {
		int x = board[0] + PAD;
		int y = board[1] + TITLE_Y;
		int width = board[2] - 2 * PAD;
		String key = this.detail ? "fairtrade.tablet.detail.title" : this.side.title;
		String page = Component.translatable(key).getString();
		sketch.text(page, x, y, PaperBoard.PENCIL);
		String village = this.fit(this.data.village().getString(), width - this.width(page) - 12);
		sketch.text(village, x + width - this.width(village), y, PaperBoard.PENCIL);
		sketch.stroke(x - 2, y + 11, x + width + 2, y + 11, PaperBoard.PENCIL);
	}

	// ---- My affairs ----------------------------------------------------------------------------------------------------

	private void affairsPage(ChalkSketch sketch) {
		int x = this.left() + PAD;
		int top = this.top() + CONTENT_Y;
		int bottom = this.top() + CONTENT_BOTTOM;
		int causesY = this.chart(sketch, x, top);
		this.causes(sketch, x, causesY);
		int column = x + CHART_COLUMN + 2;
		sketch.stroke(column, top, column, bottom - 2, PaperBoard.PENCIL);
		this.notes(sketch, column + 6, top, BOARD_W - 2 * PAD - CHART_COLUMN - 8, bottom);
	}

	/** The week as a line, the two levels as red dashes; returns the y under it. */
	private int chart(ChalkSketch sketch, int x, int top) {
		boolean exact = this.data.exact();
		List<Integer> days = this.data.history();
		int murmur = this.data.murmur();
		int rally = this.data.rally();
		int left = x + (exact ? 18 : 4);
		int right = x + CHART_COLUMN - 8;
		TabletChart chart = TabletChart.of(days, murmur, rally, left, top + 4, right - left, CHART_H);
		int bottom = chart.bottom();

		// The axes, with little arrows.
		sketch.stroke(left, bottom, left, top, PaperBoard.PENCIL);
		sketch.stroke(left - 2, top + 3, left, top, PaperBoard.PENCIL);
		sketch.stroke(left + 2, top + 3, left, top, PaperBoard.PENCIL);
		sketch.stroke(left, bottom, right + 4, bottom, PaperBoard.PENCIL);
		sketch.stroke(right + 1, bottom - 3, right + 4, bottom, PaperBoard.PENCIL);
		sketch.stroke(right + 1, bottom + 3, right + 4, bottom, PaperBoard.PENCIL);

		// The days: numbers in creative (-6 to 0), "a week ago" and "today" in survival.
		int count = days.size();
		for (int i = 0; i < count; i++) {
			int dayX = chart.x(i, count);
			sketch.stroke(dayX, bottom, dayX, bottom + 2, PaperBoard.PENCIL);
			if (exact) {
				String day = Integer.toString(i - (count - 1));
				sketch.text(day, dayX - this.width(day) / 2, bottom + 4, PaperBoard.PENCIL);
			}
		}

		if (!exact) {
			String weekAgo = Component.translatable("fairtrade.tablet.chart.week_ago").getString();
			String today = Component.translatable("fairtrade.tablet.chart.today").getString();
			sketch.text(weekAgo, left, bottom + 4, PaperBoard.PENCIL);
			sketch.text(today, right - this.width(today), bottom + 4, PaperBoard.PENCIL);
		} else {
			for (int value : chart.ticks(days, murmur, rally, LINE)) {
				String number = Integer.toString(value);
				int y = chart.y(value);
				sketch.stroke(left - 2, y, left, y, PaperBoard.PENCIL);
				sketch.text(number, left - 3 - this.width(number), y - 4, PaperBoard.PENCIL);
			}
		}

		// The levels: grumbling, then the rally, in red; the grumbling's word under its line if the rally's is near.
		int rallyY = chart.y(rally);
		if (murmur < rally) {
			int murmurY = chart.y(murmur);
			sketch.dashed(left + 1, murmurY, right + 2, murmurY, PaperBoard.RED);
			int labelY = murmurY - 9 > rallyY + 1 ? murmurY - 9 : murmurY + 2;
			sketch.text(Component.translatable("fairtrade.tablet.chart.murmur").getString(), left + 3, labelY, PaperBoard.RED);
		}

		sketch.dashed(left + 1, rallyY, right + 2, rallyY, PaperBoard.RED);
		sketch.text(Component.translatable("fairtrade.tablet.chart.rally").getString(), left + 3, Math.max(top, rallyY - 9), PaperBoard.RED);

		// The week, and today as a dot.
		List<int[]> points = chart.points(days);
		for (int i = 1; i < points.size(); i++) {
			sketch.stroke(points.get(i - 1)[0], points.get(i - 1)[1], points.get(i)[0], points.get(i)[1], PaperBoard.PENCIL);
		}

		if (!points.isEmpty()) {
			int[] today = points.getLast();
			sketch.picture(ChalkPictures.DOT, today[0] - 1, today[1] - 1, PaperBoard.PENCIL);
		}

		return bottom + 4 + LINE + 4;
	}

	/** What the points are for: a picture and a hatched bar each, a word or a number by it, the name on hover. */
	private void causes(ChalkSketch sketch, int x, int y) {
		boolean exact = this.data.exact();
		List<Integer> causes = this.data.causes();
		int scale = Math.max(1, this.data.rally());
		boolean any = false;
		for (int points : causes) {
			scale = Math.max(scale, points);
			any |= points > 0;
		}

		if (!any) {
			return;
		}

		sketch.text(Component.translatable("fairtrade.tablet.chart.causes").getString(), x, y, PaperBoard.PENCIL);
		int rowY = y + LINE + 1;
		UnionState.Cause[] kinds = UnionState.Cause.values();
		for (int i = 0; i < causes.size() && i < ChalkIcons.CAUSES.size(); i++) {
			int points = causes.get(i);
			if (points <= 0) {
				continue;
			}

			double share = points / (double) scale;
			int barX = x + 11;
			sketch.icon(ChalkIcons.CAUSES.get(i), x, rowY - 1, CAUSE_ICON, PaperBoard.PENCIL);
			sketch.hatch(barX, rowY + 1, CAUSE_BAR, 6, share, PaperBoard.PENCIL);
			Component amount = exact ? Component.literal(Integer.toString(points)) : word(TabletWords.amount(points, this.data.rally()).key());
			sketch.text(amount.getString(), barX + (int) Math.round(share * CAUSE_BAR) + 4, rowY, PaperBoard.PENCIL);
			Component name = Component.translatable("fairtrade.tablet.cause." + (i < kinds.length ? kinds[i].key() : "earlier"));
			sketch.hint(x, rowY - 1, CHART_COLUMN - 4, CAUSE_LINE, List.of(exact ? Component.translatable("fairtrade.tablet.cause_exact", name, points)
				: Component.translatable("fairtrade.tablet.cause", name, amount)));
			rowY += CAUSE_LINE;
		}
	}

	/** The short lines, wrapped to the column; in red what is red (a rally on, a boycott). */
	private void notes(ChalkSketch sketch, int x, int top, int width, int bottom) {
		record Line(String text, int rgb, boolean first) {
		}

		List<Line> lines = new ArrayList<>();
		for (Component note : this.data.notes()) {
			int rgb = red(note) ? PaperBoard.RED : PaperBoard.PENCIL;
			boolean first = true;
			for (String line : ChalkMath.wrap(note.getString(), width - 5, this::width)) {
				lines.add(new Line(line, rgb, first));
				first = false;
			}
		}

		boolean cut = false;
		int y = top;
		for (int i = 0; i < lines.size(); i++) {
			Line line = lines.get(i);
			if (line.first() && i > 0) {
				y += 2;
			}

			// No room for the line after this one: this one says there is more.
			if (i + 1 < lines.size() && y + 2 * LINE + 2 > bottom) {
				sketch.text("...", x + 5, y, PaperBoard.PENCIL);
				cut = true;
				break;
			}

			if (line.first()) {
				sketch.picture(ChalkPictures.BULLET, x, y + 3, line.rgb());
			}

			sketch.text(line.text(), x + 5, y, line.rgb());
			y += LINE;
		}

		if (cut) {
			sketch.hint(x, top, width, bottom - top, this.data.notes());
		}
	}

	private static boolean red(Component note) {
		TextColor color = note.getStyle().getColor();
		return color != null && (color.getValue() == 0xFF5555 || color.getValue() == 0xAA0000);
	}

	// ---- Villagers -----------------------------------------------------------------------------------------------------

	/** How many rows of the page fit on the board: of villagers, or of villages. */
	private int rows() {
		return (CONTENT_BOTTOM - CONTENT_Y) / (this.side == Side.VILLAGES ? VILLAGE_H : CELL_H);
	}

	private int maxScroll() {
		if (this.side == Side.MAP) {
			return 0;
		}

		int rows = this.side == Side.VILLAGES ? this.data.villages().size() : (this.data.villagers().size() + COLUMNS - 1) / COLUMNS;
		return Math.max(0, rows - this.rows());
	}

	private void villagerPage(ChalkSketch sketch) {
		int x = this.left() + PAD;
		int top = this.top() + CONTENT_Y;
		List<Resident> residents = this.data.villagers();
		if (residents.isEmpty()) {
			sketch.text(Component.translatable("fairtrade.tablet.no_villagers").getString(), x, top + 4, PaperBoard.PENCIL);
			return;
		}

		int cellW = GRID_W / COLUMNS;
		int first = this.scroll * COLUMNS;
		int last = Math.min(residents.size(), first + this.rows() * COLUMNS);
		for (int i = first; i < last; i++) {
			int cell = i - first;
			this.resident(sketch, residents.get(i), x + cell % COLUMNS * cellW, top + cell / COLUMNS * CELL_H, cellW);
		}

		this.arrows(sketch, x, top, this.rows() * CELL_H);
	}

	/** The arrows at the right of a page with more rows above or below. */
	private void arrows(ChalkSketch sketch, int x, int top, int height) {
		int arrowX = x + GRID_W + 3;
		if (this.scroll > 0) {
			sketch.picture(ChalkPictures.UP, arrowX, top + 1, PaperBoard.PENCIL);
		}

		if (this.scroll < this.maxScroll()) {
			sketch.picture(ChalkPictures.DOWN, arrowX, top + height - 6, PaperBoard.PENCIL);
		}
	}

	// ---- Villages ------------------------------------------------------------------------------------------------------

	private void villagesPage(ChalkSketch sketch) {
		int x = this.left() + PAD;
		int top = this.top() + CONTENT_Y;
		List<Known> villages = this.data.villages();
		int last = Math.min(villages.size(), this.scroll + this.rows());
		for (int i = this.scroll; i < last; i++) {
			this.village(sketch, villages.get(i), x, top + (i - this.scroll) * VILLAGE_H);
		}

		this.arrows(sketch, x, top, this.rows() * VILLAGE_H);
	}

	/**
	 * A village that knows the player: which and how far off, then the step there, a hatched bar to the next one and its
	 * name; in creative the numbers instead of the name.
	 */
	private void village(ChalkSketch sketch, Known village, int x, int y) {
		boolean exact = this.data.exact();
		TrustMath.Step step = TrustMath.Step.byKey(village.step());
		boolean top = step == TrustMath.Step.KEEPER;
		int rgb = step == TrustMath.Step.OUTCAST ? PaperBoard.RED : top ? PaperBoard.GREEN : PaperBoard.PENCIL;
		Component away = village.here() ? Component.translatable("fairtrade.tablet.villages.here")
			: village.distance() == Known.ELSEWHERE ? Component.translatable("fairtrade.tablet.villages.elsewhere")
			: Component.translatable("fairtrade.tablet.villages.blocks", village.distance());
		String distance = away.getString();
		sketch.text(this.fit(village.where().getString(), GRID_W - this.width(distance) - 8), x, y, PaperBoard.PENCIL);
		sketch.text(distance, x + GRID_W - this.width(distance), y, PaperBoard.PENCIL);
		Component name = Component.translatable("fairtrade.trust.step." + village.step());
		sketch.text(this.fit(name.getString(), STEP_W - 9), x + 5, y + 11, rgb);
		sketch.hatch(x + STEP_W, y + 12, STEP_BAR, 6, village.progress() / 100.0, rgb);
		sketch.stroke(x + STEP_W, y + 18, x + STEP_W + STEP_BAR, y + 18, PaperBoard.PENCIL);
		Component next = top ? Component.translatable("fairtrade.tablet.villages.top")
			: Component.translatable("fairtrade.tablet.villages.next", Component.translatable("fairtrade.trust.step." + step.next().key()));
		int nextX = x + STEP_W + STEP_BAR + 6;
		String after = exact && !top ? village.trust() + " / " + village.nextAt() : next.getString();
		sketch.text(this.fit(after, x + GRID_W - nextX), nextX, y + 11, PaperBoard.PENCIL);
		List<Component> hint = new ArrayList<>(List.of(village.where(), name, next));
		if (!village.namedBy().isEmpty()) {
			hint.add(1, Component.translatable("fairtrade.tablet.villages.named_by", village.namedBy()));
		}

		if (exact && !top) {
			hint.add(Component.translatable("fairtrade.tablet.villages.trust", village.trust(), village.nextAt()));
		}

		sketch.hint(x, y, GRID_W, VILLAGE_H - 2, hint);
	}

	// ---- The map -------------------------------------------------------------------------------------------------------

	/**
	 * The village from above, north up, the whole page: the map dragged about with the mouse, a right click or the wheel
	 * brings it nearer; a shop's house is outlined while the mouse is on it or on its sign.
	 */
	private void mapPage(ChalkSketch sketch) {
		double[] middle = {this.mapX, this.mapZ};
		this.mapDrawn = drawMap(sketch, this.font, this.data.bell(), this.data.places(), this.minecraft.player, this.left() + PAD,
			this.top() + CONTENT_Y, GRID_W, CONTENT_BOTTOM - CONTENT_Y - 2, middle, this.mapZoom, PROFESSION_ICON);
		this.mapX = middle[0];
		this.mapZ = middle[1];
	}

	/**
	 * The village from above, north up, in a box: the map as a vanilla map draws it if the village came from above
	 * ({@link TabletMapView}), as wide as the box times zoom, the block {@code middle} (east and south of the bell's;
	 * moved back onto the map if the view would leave it) in the box's middle. Over it the bell, every shop by its
	 * trade's sign ({@code sign} pixels across) and the player a red cross (at the box's edge when outside). Without the
	 * map, the bell in the middle and the shops all in the box. For the map page, and for the tablet put down on it
	 * ({@link TabletInHand}).
	 */
	static MapDrawn drawMap(ChalkSketch sketch, Font font, BlockPos bell, List<Place> places, @Nullable Player player, int x, int top,
		int width, int height, double[] middle, double zoom, int sign) {
		int half = sign / 2;
		double[] you = {0.0, 0.0};
		if (player != null) {
			you[0] = player.getX() - bell.getX() - 0.5;
			you[1] = player.getZ() - bell.getZ() - 0.5;
		}

		TabletMapPayload map = TabletMapView.of(bell);
		TabletMapView.View view = null;
		double scale = MAP_NEAREST;
		if (map != null) {
			int columns = width - 2;
			int rows = height - 2;
			scale = columns / (double) map.size() * zoom;
			double edge = map.radius() + 0.5;
			double across = columns / 2.0 / scale;
			double down = rows / 2.0 / scale;
			middle[0] = Math.clamp(middle[0], Math.min(0.0, across - edge), Math.max(0.0, edge - across));
			middle[1] = Math.clamp(middle[1], Math.min(0.0, down - edge), Math.max(0.0, edge - down));
			view = new TabletMapView.View(map, x + 1, top + 1, columns, rows, middle[0], middle[1], scale);
			sketch.image(view::shown, columns, rows, x + 1, top + 1);
		} else {
			// All the shops fit on it; the player too, or at its edge.
			middle[0] = 0.0;
			middle[1] = 0.0;
			for (Place place : places) {
				scale = Math.min(scale, Math.min((width / 2.0 - half - 3) / Math.max(1, Math.abs(place.x())), (height / 2.0 - half - 3) / Math.max(1, Math.abs(place.z()))));
			}
		}

		sketch.box(x, top, width, height, PaperBoard.PENCIL);
		String north = Component.translatable("fairtrade.tablet.map.north").getString();
		sketch.text(north, x + width - font.width(Component.literal(north)) - 4, top + 3, PaperBoard.PENCIL);
		int middleX = x + width / 2 - (int) Math.round(middle[0] * scale);
		int middleY = top + height / 2 - (int) Math.round(middle[1] * scale);
		if (inBox(middleX, middleY, 5, x, top, width, height)) {
			sketch.picture(BELL, middleX - 4, middleY - 4, PaperBoard.GREEN);
			sketch.hint(middleX - 5, middleY - 5, 11, 11, List.of(Component.translatable("fairtrade.tablet.map.bell")));
		}

		List<int[]> signs = new ArrayList<>();
		List<List<Component>> about = new ArrayList<>();
		for (Place place : places) {
			about.add(place.profession().isEmpty() ? List.of() : List.of(
				Component.translatable("entity.minecraft.villager." + place.profession().substring(place.profession().indexOf(':') + 1)),
				Component.translatable("fairtrade.tablet.villages.blocks", (int) Math.round(Math.hypot(place.x() - you[0], place.z() - you[1])))));
		}

		List<int[]> taken = new ArrayList<>(List.of(new int[] {middleX, middleY}));
		for (int index = 0; index < places.size(); index++) {
			Place place = places.get(index);
			if (place.profession().isEmpty()) {
				continue;
			}

			int placeX = middleX + (int) Math.round(place.x() * scale);
			int placeY = middleY + (int) Math.round(place.z() * scale);
			if (!inBox(placeX, placeY, half + 1, x, top, width, height)) {
				continue;
			}
			// Neighbours stand side by side rather than one on another.
			for (int tries = 0; tries < 8; tries++) {
				int atX = placeX;
				int atY = placeY;
				if (taken.stream().noneMatch(other -> Math.abs(other[0] - atX) < sign && Math.abs(other[1] - atY) < sign)) {
					break;
				}

				placeX += placeX + sign + half < x + width ? sign + 1 : -sign * 3;
			}

			taken.add(new int[] {placeX, placeY});
			sketch.icon(ChalkIcons.profession(place.profession()), placeX - half, placeY - half, sign, PaperBoard.PENCIL);
			sketch.hint(placeX - half, placeY - half, sign, sign, about.get(index));
			signs.add(new int[] {placeX - half, placeY - half, index + 1, sign});
		}

		int playerX = (int) Math.clamp(middleX + Math.round(you[0] * scale), x + 5, x + width - 6);
		int playerY = (int) Math.clamp(middleY + Math.round(you[1] * scale), top + 5, top + height - 6);
		sketch.line(playerX - 3, playerY - 3, playerX + 3, playerY + 3, PaperBoard.RED);
		sketch.line(playerX + 3, playerY - 3, playerX - 3, playerY + 3, PaperBoard.RED);
		sketch.hint(playerX - 4, playerY - 4, 9, 9, List.of(Component.translatable("fairtrade.tablet.map.you")));
		return new MapDrawn(view, List.copyOf(signs), List.copyOf(about));
	}

	/** Whether a point is at least margin pixels inside the box. */
	private static boolean inBox(int pointX, int pointY, int margin, int x, int top, int width, int height) {
		return pointX >= x + margin && pointY >= top + margin && pointX <= x + width - margin && pointY <= top + height - margin;
	}

	/** Brings the map nearer or back as far as it was, the block under the mouse staying under it. */
	private void zoomMap(TabletMapView.View view, double pageX, double pageY, int zoom) {
		if (zoom == this.mapZoom) {
			return;
		}

		double scale = view.scale * zoom / this.mapZoom;
		this.mapX = view.blockX(pageX) - (pageX - view.x - view.columns / 2.0) / scale;
		this.mapZ = view.blockZ(pageY) - (pageY - view.y - view.rows / 2.0) / scale;
		this.mapZoom = zoom;
		this.skipAnimation();
		this.layOut();
	}

	/** A villager: its head, who it is, how tired; bars if locked up or in a boat, a red cross if on sick leave. */
	private void resident(ChalkSketch sketch, Resident resident, int x, int y, int width) {
		boolean exact = this.data.exact();
		boolean baby = resident.is(Resident.BABY);
		boolean sick = resident.is(Resident.SICK);
		boolean locked = resident.is(Resident.LOCKED_UP);
		boolean boat = resident.is(Resident.IN_BOAT);
		sketch.picture(baby ? ChalkPictures.CHILD_HEAD : ChalkPictures.HEAD, x + (baby ? 3 : 2), y + (baby ? 5 : 2), PaperBoard.PENCIL);
		if (boat) {
			sketch.stroke(x, y + 15, x + 3, y + 18, PaperBoard.PENCIL);
			sketch.stroke(x + 3, y + 18, x + 12, y + 18, PaperBoard.PENCIL);
			sketch.stroke(x + 12, y + 18, x + 15, y + 15, PaperBoard.PENCIL);
		}

		if (locked || boat) {
			sketch.stroke(x + 1, y, x + 14, y, PaperBoard.RED);
			for (int bar = 0; bar < 4; bar++) {
				int barX = x + 2 + bar * 11 / 3;
				sketch.stroke(barX, y, barX, y + 14, PaperBoard.RED);
			}

			sketch.stroke(x + 1, y + 14, x + 14, y + 14, PaperBoard.RED);
		}

		if (sick) {
			sketch.stroke(x + 10, y + 3, x + 16, y + 3, PaperBoard.RED);
			sketch.stroke(x + 13, y, x + 13, y + 6, PaperBoard.RED);
		}

		// The sign of its work by its head; a child has none yet.
		if (!baby) {
			sketch.icon(ChalkIcons.profession(resident.profession()), x + 17, y + 1, PROFESSION_ICON, PaperBoard.PENCIL);
		}

		int textX = x + 32;
		int textW = width - 34;
		sketch.text(this.fit(resident.who().getString(), textW), textX, y + 1, PaperBoard.PENCIL);
		List<Component> hint = new ArrayList<>();
		hint.add(resident.who());
		if (resident.tires()) {
			Component tiredness = word(resident.tiredness().key());
			String state = exact ? resident.fatigue() + "%" : tiredness.getString();
			sketch.text(this.fit(state, textW), textX, y + 11, sick ? PaperBoard.RED : PaperBoard.PENCIL);
			sketch.hatch(textX, y + 21, FATIGUE_BAR, 5, resident.fatigue() / 100.0, PaperBoard.PENCIL);
			sketch.stroke(textX, y + 27, textX + FATIGUE_BAR, y + 27, PaperBoard.PENCIL);
			hint.add(exact ? Component.translatable("fairtrade.tablet.fatigue_exact", resident.fatigue()) : tiredness);
			if (exact && sick) {
				hint.add(tiredness);
			}
		}

		if (boat) {
			hint.add(Component.translatable("fairtrade.tablet.in_boat"));
		} else if (locked) {
			hint.add(Component.translatable("fairtrade.tablet.locked_up"));
		}

		sketch.hint(x, y, width - 2, CELL_H - 1, hint);
	}

	// ---- Input ---------------------------------------------------------------------------------------------------------

	/** Clicks the entry of the journal: its point ringed and its bubble shown, its line in sight; again: off. */
	public void highlight(int entry) {
		this.highlighted = this.highlighted == entry ? -1 : entry;
		if (this.page != null && this.highlighted >= 0) {
			int scroll = this.page.scrollTo(entry);
			if (scroll != this.journalScroll) {
				this.journalScroll = scroll;
				this.skipped = true;
				this.layOut();
			}
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.animating()) {
			this.skipAnimation();
			return true;
		}

		double[] at = this.onPage(event.x(), event.y());
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			for (PencilButton button : this.pencilButtons) {
				if (button.over(at[0], at[1])) {
					button.press().run();
					return true;
				}
			}
		}

		TabletMapView.View view = this.mapDrawn != null ? this.mapDrawn.view() : null;
		if (view != null && view.contains(at[0], at[1])) {
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				this.mapDrag = new double[] {at[0], at[1], this.mapX, this.mapZ};
				return true;
			}

			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				this.zoomMap(view, at[0], at[1], this.mapZoom == 1 ? MAP_ZOOM : 1);
				return true;
			}
		}

		if (this.page != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int entry = this.page.lineAt(at[0], at[1]);
			if (entry < 0) {
				entry = this.page.pointAt(at[0], at[1]);
			}

			if (entry >= 0) {
				this.highlight(entry);
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		double[] drag = this.mapDrag;
		TabletMapView.View view = this.mapDrawn != null ? this.mapDrawn.view() : null;
		if (drag == null || view == null) {
			return super.mouseDragged(event, dx, dy);
		}

		double[] at = this.onPage(event.x(), event.y());
		double x = drag[2] - (at[0] - drag[0]) / view.scale;
		double z = drag[3] - (at[1] - drag[1]) / view.scale;
		if (Math.abs(x - this.mapX) * view.scale >= 0.5 || Math.abs(z - this.mapZ) * view.scale >= 0.5) {
			this.mapX = x;
			this.mapZ = z;
			this.skipAnimation();
			this.layOut();
		}

		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.mapDrag != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			this.mapDrag = null;
			return true;
		}

		return super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.animating() && event.key() != InputConstants.KEY_ESCAPE) {
			this.skipAnimation();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY == 0.0) {
			return super.mouseScrolled(x, y, scrollX, scrollY);
		}

		if (this.detail) {
			if (this.page != null) {
				int next = Math.clamp(this.journalScroll - (int) Math.signum(scrollY), 0, this.page.maxScroll());
				if (next != this.journalScroll) {
					// The lines scrolled in are there at once.
					this.journalScroll = next;
					this.skipAnimation();
					this.layOut();
				}
			}

			return true;
		}

		TabletMapView.View view = this.mapDrawn != null ? this.mapDrawn.view() : null;
		if (view != null) {
			double[] at = this.onPage(x, y);
			this.zoomMap(view, at[0], at[1], scrollY > 0.0 ? MAP_ZOOM : 1);
			return true;
		}

		if (this.side == Side.AFFAIRS) {
			return super.mouseScrolled(x, y, scrollX, scrollY);
		}

		int next = Math.clamp(this.scroll - (int) Math.signum(scrollY), 0, this.maxScroll());
		if (next != this.scroll) {
			this.scroll = next;
			this.skipAnimation();
			this.layOut();
		}

		return true;
	}

	// ---- Drawing -------------------------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		if (this.finger != null) {
			// The world stays as it is round the item.
			return;
		}

		super.extractBackground(graphics, mouseX, mouseY, a);
		int[] board = this.board();
		int x = board[0];
		int y = board[1] + this.slide();
		int w = board[2];
		int h = board[3];
		this.paperBoard.draw(graphics, x, y, w, h);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.showButtons();
		super.extractRenderState(graphics, mouseX, mouseY, a);
		if (this.finger == null) {
			PaperCanvas canvas = PaperCanvas.of(graphics);
			this.drawPage(canvas, canvas);
			if (this.folding()) {
				int[] board = this.board();
				double t = HandMath.smooth((this.now() - this.foldStart) / FOLD_MS);
				this.paperBoard.fold(graphics, board[0], board[1], board[2], board[3], t, () -> this.drawTurned(canvas));
			}

			this.drawOver(canvas, mouseX, mouseY);
			// As dark as it is where the player stands, but for the tablet's own lamp.
			int shade = (int) Math.round(TabletLight.darkness() * 255.0);
			if (shade > 0) {
				int[] board = this.board();
				int y = board[1] + this.slide();
				graphics.fill(board[0] - FRAME, y - FRAME, board[0] + board[2] + FRAME, y + board[3] + FRAME, shade << 24);
			}
		}

		this.scratch(this.drawTime());
		if (this.animating() || this.growing() || TabletLight.unreadable()) {
			return;
		}

		double[] at = this.onPage(mouseX, mouseY);
		for (ChalkSketch.Hint hint : this.hints) {
			if (hint.over(at[0], at[1])) {
				graphics.setComponentTooltipForNextFrame(this.font, hint.lines(), mouseX, mouseY);
				return;
			}
		}

		// The mouse on a shop's house on the map: who works there, as its sign says.
		MapDrawn map = this.mapDrawn;
		List<Component> about = map != null && this.mapDrag == null ? map.about(this.mapPinned >= 0 ? this.mapPinned : map.shopAt(at[0], at[1])) : List.of();
		if (!about.isEmpty()) {
			graphics.setComponentTooltipForNextFrame(this.font, about, mouseX, mouseY);
		}
	}

	/**
	 * The page, as far as its drawing has got; the pictures that the rest is drawn over (the map) on a canvas of their
	 * own, on the item the layer under the page's (so that neither flickers through the other).
	 */
	void drawPage(PaperCanvas under, PaperCanvas canvas) {
		double drawMs = this.drawTime();
		Chalk chalk = Chalk.pencil(canvas, this.font);
		Chalk below = under == canvas ? chalk : Chalk.pencil(under, this.font);
		if (!this.growing()) {
			for (int i = 0; i < this.marks.size(); i++) {
				double progress = this.schedule.progress(i, drawMs);
				if (progress <= 0.0) {
					// The marks come one after another: none after this one has started.
					break;
				}

				ChalkSketch.Mark mark = this.marks.get(i);
				mark.draw().draw(mark.under() ? below : chalk, progress);
			}
		}

	}

	/** The page before, whole, while it is turned over. */
	void drawTurned(PaperCanvas canvas) {
		Chalk chalk = Chalk.pencil(canvas, this.font);
		this.turned.forEach(mark -> mark.draw().draw(chalk, 1.0));
	}

	/** What the mouse brings up, once the page is drawn: a line under a button, a bubble; x and y on the page. */
	void drawOver(PaperCanvas canvas, double mouseX, double mouseY) {
		if (this.animating() || this.growing()) {
			return;
		}

		for (PencilButton button : this.pencilButtons) {
			if (button.over(mouseX, mouseY)) {
				canvas.fill(button.x() + 3, button.y() + BUTTON_H - 3, button.x() + button.width() - 3, button.y() + BUTTON_H - 2,
					ChalkMath.argb(PaperBoard.PENCIL, 0x90));
			}
		}

		// The house of the shop under the mouse, outlined on the map itself (not over it: its sign stays on top).
		MapDrawn map = this.mapDrawn;
		if (map != null && map.view() != null) {
			map.view().outline(this.mapPinned >= 0 ? this.mapPinned : this.mapDrag != null ? 0 : map.shopAt(mouseX, mouseY));
		}

		if (this.page != null) {
			this.drawDetail(canvas, Chalk.pencil(canvas, this.font), mouseX, mouseY);
		}
	}

	/** Over the detail page: the entry clicked ringed, and a bubble by the point under the mouse (or the one clicked). */
	private void drawDetail(PaperCanvas canvas, Chalk chalk, double mouseX, double mouseY) {
		TabletDetail page = this.page;
		if (page == null) {
			return;
		}

		if (this.highlighted >= 0 && this.highlighted < page.entries()) {
			for (ChalkSketch.Mark mark : page.highlight(this.highlighted).marks()) {
				mark.draw().draw(chalk, 1.0);
			}
		}

		int hovered = this.pinned >= 0 ? this.pinned : page.pointAt(mouseX, mouseY);
		int entry = hovered >= 0 ? hovered : this.highlighted;
		if (entry < 0 || entry >= page.entries()) {
			this.bubbleEntry = -1;
			return;
		}

		if (entry != this.bubbleEntry) {
			if (this.bubbleEntry != -2) {
				this.bubbleStart = this.now();
			}

			this.bubbleEntry = entry;
			this.bubble = page.bubble(entry);
			this.bubbleSchedule = new ChalkSchedule(this.bubble != null ? this.bubble.sketch().weights() : List.of());
		}

		TabletDetail.Bubble bubble = this.bubble;
		if (bubble == null) {
			return;
		}

		// Clean paper under the bubble, then the bubble drawn quickly.
		int[] box = bubble.box();
		canvas.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], PaperBoard.PAPER);
		double drawn = (this.now() - this.bubbleStart) / BUBBLE_MS * ChalkSchedule.DRAW_MS;
		List<ChalkSketch.Mark> marks = bubble.sketch().marks();
		for (int i = 0; i < marks.size(); i++) {
			double progress = this.bubbleSchedule.progress(i, drawn);
			if (progress <= 0.0) {
				break;
			}

			marks.get(i).draw().draw(chalk, progress);
		}
	}

	/** The pencil on the paper while it draws, a little higher or lower each time. */
	private void scratch(double drawMs) {
		if (this.frozen >= 0.0 || this.skipped || this.growing() || drawMs - this.lastSound < PENCIL_MS || !ChalkSchedule.soundDue(this.lastSound, drawMs)) {
			return;
		}

		this.lastSound = drawMs;
		float pitch = 1.3F + (float) (ChalkMath.noise(SEED, (long) drawMs) * 0.2);
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, pitch, 0.2F));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		// Put down on the map, the tablet in the hand keeps showing it.
		TabletInHand.putDown(this.side == Side.MAP && !this.detail ? this.data : null);
		super.removed();
	}

}
