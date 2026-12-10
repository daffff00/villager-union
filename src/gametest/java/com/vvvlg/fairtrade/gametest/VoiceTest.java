package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.client.speech.SpeechBubbles;
import com.vvvlg.fairtrade.client.speech.VoiceScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechMode;
import com.vvvlg.fairtrade.speech.SpeechStyle;
import com.vvvlg.fairtrade.speech.SpeechVoice;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * How villagers speak, each player for themselves: the window with both ways (screenshot), "In words" makes a
 * weaponsmith refusing netherite say it in a bubble for this player, though the server's way is without words; a server
 * that doesn't let players choose keeps its own way; "Without words" brings the neutral line back, and no bubble.
 */
public class VoiceTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 7900);
	private static final BlockPos GRINDSTONE = CENTER.offset(2, 0, 2);
	private static final int WAIT = 60;

	private UUID smith;

	@Override
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig config = ConfigManager.get();
		SpeechMode speech = config.client.speech;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a " + (CENTER.getX() + 0.5) + " 200 " + (CENTER.getZ() + 0.5) + " 0 20");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 6, true);
				level.setBlockAndUpdate(GRINDSTONE, Blocks.GRINDSTONE.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> this.smith = Arena.spawnVillager(s.overworld(), GRINDSTONE.getX() + 0.5, GRINDSTONE.getY(), GRINDSTONE.getZ() - 1.5,
				VillagerProfession.WEAPONSMITH, GRINDSTONE, PoiTypes.WEAPONSMITH, true).getUUID());
			// Facing the weaponsmith, a few blocks off: its bubble in the screenshot.
			server.runCommand("tp @a " + (CENTER.getX() - 1.5) + " 200 " + (CENTER.getZ() + 1.0) + " -90 5");
			ConfigManager.get().client.speech = SpeechMode.BUBBLES;
			server.runOnServer(s -> require(ConfigManager.get().messages.speechStyle == SpeechVoice.IMMERSIVE && Speech.immersive(player(s)),
				"the server's way isn't without words"));

			context.runOnClient(mc -> mc.gui.setScreen(new VoiceScreen()));
			context.waitTicks(30);
			context.takeScreenshot("fairtrade_voice_choice");
			// The silent villager at the bottom of its nod (VoiceScreen: a 700 ms dip every 2200 ms): the head down, the body still.
			for (int waited = 0; waited < 100 && !context.computeOnClient(mc -> System.currentTimeMillis() % 2200 >= 250 && System.currentTimeMillis() % 2200 < 400); waited++) {
				context.waitTicks(1);
			}

			context.takeScreenshot("fairtrade_voice_nod");
			Arena.press(context, "fairtrade.voice.words");
			this.awaitImmersive(context, server, false);
			require(ConfigManager.get().client.voice == SpeechVoice.NORMAL && !ConfigManager.get().client.askVoice,
				"the choice wasn't kept in the settings");
			require(this.refusalBubble(context, server), "a player who chose words got no bubble from the master");
			context.waitTicks(5);
			context.takeScreenshot("fairtrade_voice_words_bubble");

			// A server that doesn't let players choose: its own way for everyone.
			ConfigManager.get().messages.playersChooseVoice = false;
			try {
				server.runOnServer(s -> require(Speech.immersive(player(s)), "the server's way was ignored"));
			} finally {
				ConfigManager.get().messages.playersChooseVoice = true;
			}

			context.runOnClient(mc -> mc.gui.setScreen(new VoiceScreen()));
			context.waitTicks(5);
			Arena.press(context, "fairtrade.voice.silent");
			this.awaitImmersive(context, server, true);
			require(!this.refusalBubble(context, server), "a player who chose no words got a bubble");
		} finally {
			// The settings file outlives the test: as a player who has not chosen yet, as the other tests expect.
			FairTradeConfig restored = ConfigManager.copy();
			restored.client.voice = SpeechVoice.IMMERSIVE;
			restored.client.askVoice = true;
			restored.client.speech = speech;
			ConfigManager.apply(restored);
		}
	}

	private void awaitImmersive(ClientGameTestContext context, TestServerContext server, boolean immersive) {
		for (int waited = 0; server.computeOnServer(s -> Speech.immersive(player(s))) != immersive; waited += 2) {
			require(waited < WAIT, "the server didn't hear the choice: immersive should be " + immersive);
			context.waitTicks(2);
		}
	}

	/** Sneaks and uses the weaponsmith with a worn netherite sword: whether a bubble shows the refusal. */
	private boolean refusalBubble(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> SpeechBubbles.clear());
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = Arena.villager(s, this.smith);
			ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
			sword.setDamageValue(100);
			player.setItemInHand(InteractionHand.MAIN_HAND, sword);
			player.setShiftKeyDown(true);
			try {
				GameEvents.useEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null);
			} finally {
				player.setShiftKeyDown(false);
			}

			require(player.getMainHandItem().is(Items.NETHERITE_SWORD), "the master took netherite");
		});
		for (int waited = 0; waited < 20; waited += 2) {
			if (context.computeOnClient(mc -> SpeechBubbles.showing().contains(SpeechStyle.Look.SAY))) {
				return true;
			}

			context.waitTicks(2);
		}

		return false;
	}
}
