package net.blockflight.server;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.blockflight.Blockflight;
import net.blockflight.config.ServerConfig;
import net.blockflight.network.ModPayloads.FreecamAnswerC2S;
import net.blockflight.network.ModPayloads.FreecamCheckS2C;
import net.blockflight.network.ModPayloads.ServerRulesS2C;
import net.blockflight.network.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Asks every player's game whether its Freecam is off. The server can't see one: it's a camera on the player's computer, not a drone in the world.
 * The question is a random number which the answer has to repeat ({@link FreecamWatch}).
 *
 * <p>Whoever has it on, or doesn't say, gets the scoreboard tag {@link #TAG} for maps and other mods to look at, also where Freecam is allowed. Where it isn't,
 * the server's rule {@link ServerConfig#freecamCheck} says what else happens to them.
 *
 * <p>The answer comes from the player's computer, so somebody who rewrites the mod can make it lie. This finds forgotten settings and old versions.
 */
public final class FreecamCheck {
	/** On players whose Freecam isn't off, as far as the server knows. */
	public static final String TAG = "blockflight.freecam";
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final Map<UUID, FreecamWatch> WATCHES = new HashMap<>();

	private FreecamCheck() {
	}

	/** What's known about this player, or null if they aren't being asked. */
	public static @Nullable FreecamWatch watch(ServerPlayer player) {
		return WATCHES.get(player.getUUID());
	}

	static void onJoin(ServerPlayer player) {
		player.removeTag(TAG); // saved with the player
		WATCHES.remove(player.getUUID());
	}

	static void onDisconnect(ServerPlayer player) {
		WATCHES.remove(player.getUUID());
	}

	static void clear() {
		WATCHES.clear();
	}

	/** The rules have changed: what the games said before doesn't count any more. One that was flying a Freecam gets the time to end it. */
	static void askAgain() {
		WATCHES.values().forEach(FreecamWatch::restart);
	}

	public static void onAnswer(ServerPlayer player, FreecamAnswerC2S p) {
		FreecamWatch watch = watch(player);
		if (watch != null) {
			watch.answer(p.question(), p.off());
		}
	}

	static void tick(MinecraftServer server) {
		ServerConfig cfg = ServerConfig.get();
		if (cfg.freecamCheck == ServerConfig.FreecamRule.OFF) {
			if (!WATCHES.isEmpty()) {
				WATCHES.clear();
				server.getPlayerList().getPlayers().forEach(p -> p.removeTag(TAG));
			}
			return;
		}
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) { // a copy: kicked ones leave the list
			FreecamWatch watch = WATCHES.computeIfAbsent(player.getUUID(), id -> new FreecamWatch(RANDOM::nextLong));
			if (watch.tick() && Net.canSend(player, FreecamCheckS2C.TYPE)) {
				Net.send(player, new FreecamCheckS2C(watch.question()));
			}
			// A game without the mod doesn't have its Freecam either.
			boolean fails = watch.state().fails() && Net.canSend(player, ServerRulesS2C.TYPE);
			boolean changed = fails ? player.addTag(TAG) : player.removeTag(TAG);
			if (changed && fails && !cfg.allowFreecam) {
				act(server, player, watch.state() == FreecamWatch.State.SILENT, cfg.freecamCheck);
			}
		}
	}

	/** Freecam isn't allowed here, and this player's isn't off. */
	private static void act(MinecraftServer server, ServerPlayer player, boolean silent, ServerConfig.FreecamRule rule) {
		// A game that's silent is probably too old to know these texts, so it gets the words themselves.
		Component toPlayer = silent
			? Component.literal("This server checks that Blockflight's Freecam is off, but your game doesn't answer. Please update Blockflight to 0.9.4 or newer.")
			: Component.translatable("message.blockflight.freecam_check.on");
		boolean kick = rule == ServerConfig.FreecamRule.KICK && !PilotSessions.isHost(player);
		Blockflight.LOGGER.info("Freecam check: {} {}{}", player.getScoreboardName(), silent ? "doesn't answer" : "has it on", kick ? ", kicked" : "");
		for (ServerPlayer other : server.getPlayerList().getPlayers()) {
			if (other != player && PilotSessions.canEditRules(other)) {
				other.sendSystemMessage(Component.translatable(silent ? "message.blockflight.freecam_check.silent_player" : "message.blockflight.freecam_check.on_player",
					player.getScoreboardName()).withStyle(ChatFormatting.YELLOW));
			}
		}
		if (kick) {
			player.connection.disconnect(toPlayer);
		} else {
			player.sendSystemMessage(toPlayer.copy().withStyle(ChatFormatting.RED));
		}
	}
}
