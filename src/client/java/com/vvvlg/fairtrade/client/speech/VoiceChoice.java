package com.vvvlg.fairtrade.client.speech;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.network.VoicePayload;
import com.vvvlg.fairtrade.speech.SpeechVoice;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

/**
 * How villagers speak to this player (client.voice): told to every server with the mod when joining, and asked once
 * with {@link VoiceScreen} (client.ask_voice) on the first world joined after the mod is installed or updated to 0.5.1.
 */
public final class VoiceChoice {
	/** Off for the game tests and the smoke test, which open the window themselves if at all. */
	private static final boolean ASK = !"false".equals(System.getProperty("fairtrade.askVoice"));

	/** This connection's server was told the choice. */
	private static boolean sent;
	/** The window was shown on this connection. */
	private static boolean asked;

	private VoiceChoice() {
	}

	/** Every client tick: once the server takes the choice, tell it, or ask the player first. */
	public static void tick(Minecraft minecraft) {
		if (minecraft.player == null || minecraft.level == null || !ClientPlatform.INSTANCE.canSend(VoicePayload.TYPE)) {
			return;
		}

		FairTradeConfig.Client client = ConfigManager.get().client;
		if (!client.askVoice) {
			if (!sent) {
				send(client.voice);
			}
		} else if (ASK && !asked && minecraft.gui.screen() == null) {
			asked = true;
			minecraft.gui.setScreen(new VoiceScreen());
		}
	}

	/** Tells the server how villagers speak to this player. */
	public static void send(SpeechVoice voice) {
		if (ClientPlatform.INSTANCE.canSend(VoicePayload.TYPE)) {
			ClientPlatform.INSTANCE.send(VoicePayload.of(voice));
			sent = true;
		}
	}

	/** The player chose in the window: kept in the settings (not asked again) and told to the server. */
	public static void choose(Minecraft minecraft, SpeechVoice voice) {
		FairTradeConfig edited = ConfigManager.copy();
		edited.client.voice = voice;
		edited.client.askVoice = false;
		// In a single player world the server thread reads the settings: change them there.
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			server.execute(() -> ConfigManager.apply(edited));
		} else {
			ConfigManager.apply(edited);
		}

		send(voice);
	}

	/** The settings screen saved: the server hears the choice, if it was made. */
	public static void settingsSaved(FairTradeConfig config) {
		if (!config.client.askVoice) {
			send(config.client.voice);
		}
	}

	/** The player left the world or the server. */
	public static void disconnected() {
		sent = false;
		asked = false;
	}
}
