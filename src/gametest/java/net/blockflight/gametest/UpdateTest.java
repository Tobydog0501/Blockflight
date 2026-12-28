package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;

import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import net.blockflight.client.UpdateNotice;
import net.blockflight.client.config.ClientConfig;
import net.blockflight.config.Json;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.screen.FpvMenuScreen;
import net.blockflight.client.screen.UpdateScreen;
import net.blockflight.platform.Platform;
import net.blockflight.update.Release;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/**
 * The notice that a newer version is out: when it comes and when it doesn't, what its buttons do, and its switch in the Blockflight menu. The answers from GitHub
 * are made up here; how it's asked is in the unit test ReleaseTest.
 */
final class UpdateTest {
	private static final String DOWNLOAD = "screen.blockflight.update.download", LATER = "screen.blockflight.update.later", SKIP = "screen.blockflight.update.skip";

	private final ClientGameTestContext ctx;

	private UpdateTest(ClientGameTestContext ctx) {
		this.ctx = ctx;
	}

	/** Starts and ends at the title screen, with the notice switched off. */
	static void run(ClientGameTestContext ctx) {
		new UpdateTest(ctx).all();
	}

	// ------------------------------------------------------------------ helpers

	private static URI link(String version) {
		return URI.create("https://github.com/Tobydog0501/Blockflight/releases/download/v" + version + "/blockflight-" + version + "%2B26.3.jar");
	}

	/** Like a start of the game while this version is the newest. */
	private void start(String newest) {
		ctx.setScreen(TitleScreen::new);
		ctx.runOnClient(mc -> UpdateNotice.tell(new Release(newest, link(newest))));
	}

	private void expectNotice(String version) {
		ctx.waitForScreen(UpdateScreen.class);
		String title = ctx.computeOnClient(mc -> Gfx.screen().getTitle().getString());
		assertTrue(title.equals("Blockflight " + version + " is out"), "the notice should name the new version: " + title);
	}

	private void expectTitleScreen(String why) {
		ctx.waitTicks(5);
		Class<?> screen = ctx.computeOnClient(mc -> Gfx.screen().getClass());
		assertTrue(screen == TitleScreen.class, why + ", but the screen is " + screen.getSimpleName());
	}

	/** A real click with the mouse on the middle of a button, whether it works yet or not. */
	private void click(String text) {
		Screens.click(ctx, ctx.computeOnClient(mc -> Component.translatable(text).getString()));
	}

	private static ClientConfig saved() {
		return Json.read(Json.dir().resolve("client.json"), ClientConfig.class);
	}

	private void step(String what) {
		System.out.println("[blockflight-test] update notice: " + what);
	}

	// ------------------------------------------------------------------ the test

	private void all() {
		ctx.runOnClient(mc -> {
			ClientConfig.get().updateNotice = true;
			ClientConfig.get().skippedUpdate = "";
		});

		step("comes before the title screen, once per start");
		start("99.1.0");
		expectNotice("99.1.0");
		click(SKIP);
		click(DOWNLOAD);
		assertTrue(ctx.computeOnClient(mc -> Gfx.screen() instanceof UpdateScreen) && ctx.computeOnClient(mc -> ClientConfig.get().skippedUpdate).isEmpty(),
			"a click right at the start, meant for the title screen, shouldn't do anything");
		ctx.waitTicks(10);
		ctx.takeScreenshot("80-update-notice");
		fitsOnSmallScreens();
		click(LATER);
		expectTitleScreen("Later goes on to the title screen");
		ctx.setScreen(() -> new FpvMenuScreen(new TitleScreen()));
		ctx.waitTicks(3);
		ctx.takeScreenshot("81-update-switch");
		ctx.setScreen(TitleScreen::new);
		expectTitleScreen("told once is enough until the next start");

		step("Download asks about the link, and comes back");
		start("99.1.0");
		expectNotice("99.1.0");
		ctx.waitTicks(12);
		click(DOWNLOAD);
		ctx.waitForScreen(ConfirmLinkScreen.class);
		ctx.waitTicks(3);
		ctx.takeScreenshot("82-update-link");
		ctx.clickScreenButton("chat.copy");
		String copied = ctx.computeOnClient(mc -> mc.keyboardHandler.getClipboard());
		assertTrue(copied.equals(link("99.1.0").toString()), "it should be the link to the jar: " + copied);
		expectNotice("99.1.0");
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		expectTitleScreen("Esc is the same as Later");
		assertTrue(ctx.computeOnClient(mc -> ClientConfig.get().skippedUpdate).isEmpty(), "and doesn't silence it");

		step("quiet about a version until the next one");
		start("99.1.0");
		expectNotice("99.1.0");
		ctx.waitTicks(12);
		click(SKIP);
		expectTitleScreen("on to the title screen");
		assertTrue(saved().skippedUpdate.equals("99.1.0"), "it should be saved: " + saved().skippedUpdate);
		start("99.1.0");
		expectTitleScreen("not again until the next version");
		start("99.0.9");
		expectTitleScreen("an older one isn't the next version");
		start("99.1.1");
		expectNotice("99.1.1");

		step("the switch in the menu");
		ctx.setScreen(() -> new FpvMenuScreen(new TitleScreen()));
		ctx.waitTicks(3);
		click("Update notice");
		assertTrue(!saved().updateNotice && saved().skippedUpdate.equals("99.1.0"), "off, and saved");
		start("99.2.0");
		expectTitleScreen("no notice when it's off");
		ctx.setScreen(() -> new FpvMenuScreen(new TitleScreen()));
		ctx.waitTicks(3);
		click("Update notice");
		assertTrue(saved().updateNotice && saved().skippedUpdate.isEmpty(), "on again, and the silenced version is back");
		start("99.1.0");
		expectNotice("99.1.0");

		ctx.runOnClient(mc -> ClientConfig.get().updateNotice = false);
		ctx.setScreen(TitleScreen::new);
		expectTitleScreen("done");
		step("OK");
	}

	/** Everything has to be readable down to 320 x 240, the smallest that Minecraft's screens are made for. */
	private void fitsOnSmallScreens() {
		ctx.runOnClient(mc -> {
			int[][] sizes = {{320, 240}, {427, 240}, {1920, 1080}};
			Screens.fit(mc, sizes);
			Screen screen = Gfx.screen();
			assertTrue(Screens.buttons(screen).size() == 3, "three buttons: " + Screens.buttons(screen).size());
			for (int[] size : sizes) assertTrue(2 * mc.font.width(screen.getTitle()) <= size[0], "the headline is too long");
			String running = Platform.modVersion();
			assertTrue(running.matches("[0-9.]+\\+(26\\.3|1\\.21\\.11)"), "the running version with its build: " + running);
		});
	}
}
