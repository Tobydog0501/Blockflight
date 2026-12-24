package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import net.blockflight.client.binding.Action;
import net.blockflight.client.binding.Bindings;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.session.FpvSession;
import net.blockflight.config.ServerConfig;
import net.blockflight.network.ModPayloads.FreecamAnswerC2S;
import net.blockflight.server.FreecamCheck;
import net.blockflight.server.FreecamWatch;
import net.blockflight.server.PilotSessions;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.level.ServerPlayer;

/**
 * The server's check that Freecam is off: the tag that maps can look at follows "Fly as", a Freecam in the air ends when it's no longer allowed, only the right
 * number counts, and what happens to a game that fails: a warning or a kick, but no kick for the host. (When the server asks, and how long it waits, is in the
 * unit test FreecamWatchTest.)
 */
final class FreecamCheckTest {
	private final ClientGameTestContext ctx;
	private final TestServerContext server;

	private FreecamCheckTest(ClientGameTestContext ctx, TestServerContext server) {
		this.ctx = ctx;
		this.server = server;
	}

	static void inSingleplayer(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new FreecamCheckTest(ctx, world.getServer()).host();
	}

	static void onServer(ClientGameTestContext ctx) {
		try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
			server.connect(); // never closed: the test ends with a kick
			ctx.waitFor(mc -> mc.level != null && mc.player != null && Gfx.screen() == null, 400);
			new FreecamCheckTest(ctx, server).guest();
		}
	}

	// ------------------------------------------------------------------ helpers

	private void rules(boolean allow, ServerConfig.FreecamRule check) {
		server.runOnServer(s -> {
			ServerConfig.get().allowFreecam = allow;
			ServerConfig.get().freecamCheck = check;
			PilotSessions.rulesChanged(s);
		});
	}

	private void flyAs(ClientConfig.DroneType type) {
		ctx.runOnClient(mc -> ClientConfig.get().droneType = type);
	}

	private <T> T player(java.util.function.Function<ServerPlayer, T> what) {
		return server.computeOnServer(s -> what.apply(s.getPlayerList().getPlayers().get(0)));
	}

	private boolean tagged() {
		//? if >=26.1 {
		return player(p -> p.entityTags().contains(FreecamCheck.TAG));
		//?} else {
		/*return player(p -> p.getTags().contains(FreecamCheck.TAG));
		*///?}
	}

	/** What the server makes of the player's game, or null if it doesn't ask. */
	private FreecamWatch.State state() {
		return player(p -> FreecamCheck.watch(p) != null ? FreecamCheck.watch(p).state() : null);
	}

	/** An answer that the real client doesn't give: {@code off} to the server's last number, or to another one. */
	private void answer(long beside, boolean off) {
		player(p -> {
			FreecamCheck.onAnswer(p, new FreecamAnswerC2S(FreecamCheck.watch(p).question() + beside, off));
			return null;
		});
	}

	/** The chat's messages, as they are inside (with the keys of their texts). */
	private String chat() {
		return ctx.computeOnClient(mc -> {
			try {
				Field f = ChatComponent.class.getDeclaredField("allMessages");
				f.setAccessible(true);
				return String.valueOf(f.get(chatOf(mc)));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	private static ChatComponent chatOf(Minecraft mc) {
		//? if >=26.1 {
		return mc.gui.hud.getChat();
		//?} else {
		/*return mc.gui.getChat();
		*///?}
	}

	/**
	 * Before 26.1 the test tool counts the packets that are on their way and waits for them, but a kick throws the last ones away: after 10 seconds the tool
	 * gives up with an error. So its count starts again a moment after the kick, as it does when a world is closed.
	 */
	private static void forgetLostPackets() {
		//? if <26.1 {
		/*Thread later = new Thread(() -> {
			try {
				Thread.sleep(2000);
			} catch (InterruptedException e) {
				return;
			}
			net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer.CLIENTBOUND.reset();
			net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer.SERVERBOUND.reset();
		});
		later.setDaemon(true);
		later.start();
		*///?}
	}

	private void expect(String when, FreecamWatch.State state, boolean tag) {
		assertTrue(state() == state && tagged() == tag, when + ": expected " + state + (tag ? " with" : " without") + " the tag, got " + state() + (tagged() ? " with it" : " without"));
	}

	// ------------------------------------------------------------------ the checks

	private void host() {
		flyAs(ClientConfig.DroneType.ENTITY);
		rules(false, ServerConfig.FreecamRule.KICK);
		ctx.waitTicks(5);
		expect("the host's game answers too", FreecamWatch.State.OFF, false);
		answer(0, false);
		ctx.waitTicks(10);
		expect("the host's game says it's on", FreecamWatch.State.ON, true);
		assertTrue(ctx.computeOnClient(mc -> mc.level != null), "the host isn't kicked from their own world");
		assertTrue(chat().contains("freecam_check.on"), "the host should be told instead: " + chat());
		rules(true, ServerConfig.FreecamRule.WARN);
		ctx.waitTicks(5);
		expect("asked again after the rules have changed", FreecamWatch.State.OFF, false);
	}

	private void guest() {
		flyAs(ClientConfig.DroneType.ENTITY);
		rules(true, ServerConfig.FreecamRule.WARN);
		ctx.waitTicks(5);
		expect("Fly as: Drone entity", FreecamWatch.State.OFF, false);
		flyAs(ClientConfig.DroneType.FREECAM);
		ctx.waitTicks(5);
		expect("Fly as: Freecam", FreecamWatch.State.ON, true);
		ctx.getInput().pressKey(Bindings.key(Action.TOGGLE_GOGGLES));
		ctx.waitFor(mc -> FpvSession.get().active() && FpvSession.get().kind() == FpvSession.Kind.FREECAM, 40);
		flyAs(ClientConfig.DroneType.ENTITY);
		ctx.waitTicks(5);
		expect("back to Drone entity, but the Freecam is still in the air", FreecamWatch.State.ON, true);
		assertTrue(!chat().contains("freecam_check"), "where Freecam is allowed, nobody is told off: " + chat());

		rules(false, ServerConfig.FreecamRule.WARN);
		ctx.waitTicks(10);
		assertTrue(!ctx.computeOnClient(mc -> FpvSession.get().active()), "a Freecam in the air ends when it's no longer allowed");
		expect("it has ended", FreecamWatch.State.OFF, false);
		flyAs(ClientConfig.DroneType.FREECAM);
		ctx.waitTicks(5);
		expect("chosen, but none can be started here", FreecamWatch.State.OFF, false);

		answer(1, false);
		ctx.waitTicks(3);
		expect("a wrong number doesn't count", FreecamWatch.State.OFF, false);
		assertTrue(!chat().contains("freecam_check"), "nothing was wrong so far: " + chat());
		answer(0, false);
		ctx.waitTicks(3);
		expect("the game says it's on", FreecamWatch.State.ON, true);
		assertTrue(chat().contains("freecam_check.on"), "the player should be told: " + chat());
		ctx.waitTicks(FreecamWatch.ASK_TICKS + 5);
		expect("asked again, the real answer counts", FreecamWatch.State.OFF, false);

		rules(true, ServerConfig.FreecamRule.OFF);
		ctx.waitTicks(5);
		expect("nobody is asked", null, false);

		rules(false, ServerConfig.FreecamRule.KICK);
		ctx.waitTicks(5);
		expect("asked again", FreecamWatch.State.OFF, false);
		forgetLostPackets();
		answer(0, false);
		ctx.waitFor(mc -> mc.level == null && Gfx.screen() != null, 100);
		ctx.waitTicks(5);
		List<String> shown = ctx.computeOnClient(mc -> Gfx.screen().children().stream().filter(AbstractWidget.class::isInstance).map(w -> ((AbstractWidget) w).getMessage().getString()).toList());
		ctx.takeScreenshot("66-freecam-kick");
		assertTrue(shown.stream().anyMatch(t -> t.contains("doesn't allow Freecam")), "the screen should say why: " + shown);

		ServerConfig.get().allowFreecam = true;
		ServerConfig.get().freecamCheck = ServerConfig.FreecamRule.WARN;
		flyAs(ClientConfig.DroneType.ENTITY);
		ctx.setScreen(TitleScreen::new);
	}
}
