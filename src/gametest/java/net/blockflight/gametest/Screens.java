package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.blockflight.client.render.Gfx;
import net.blockflight.client.screen.BindingsScreen;
import net.blockflight.client.screen.ProfilesScreen;
import net.blockflight.client.screen.SettingsScreens;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/** What the tests do with the mod's screens. */
final class Screens {
	private Screens() {
	}

	static List<AbstractWidget> buttons(Screen screen) {
		return screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
	}

	/** The button with this in its text. */
	static AbstractWidget button(Screen screen, String text) {
		return buttons(screen).stream().filter(w -> w.getMessage().getString().contains(text)).findFirst()
			.orElseThrow(() -> new AssertionError("no button \"" + text + "\""));
	}

	/** A real click with the mouse on the middle of a button, whether it works or not. */
	static void click(ClientGameTestContext ctx, String text) {
		double[] at = ctx.computeOnClient(mc -> {
			AbstractWidget w = button(Gfx.screen(), text);
			double scale = mc.getWindow().getGuiScale();
			return new double[] {(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
		});
		ctx.getInput().setCursorPos(at[0], at[1]);
		ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTick();
	}

	/** A mouse wheel sends 1 for a notch, a touchpad many small parts of that: both move a list by whole rows. */
	static void scrolling(ClientGameTestContext ctx) {
		for (java.util.function.Supplier<Screen> list : List.<java.util.function.Supplier<Screen>>of(() -> new ProfilesScreen(null), () -> new BindingsScreen(null))) {
			ctx.setScreen(list);
			ctx.waitTicks(2);
			String rows = ctx.computeOnClient(mc -> {
				Screen screen = Gfx.screen();
				StringBuilder at = new StringBuilder();
				for (double step : new double[] {-0.25, -0.25, -0.25, -0.25, -1, 0.5, 0.5, 1, -0.5, 0.5, -0.5}) {
					screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, 0, step);
					at.append(TestSite.read(screen, "scroll")).append(' ');
				}
				return at.toString().trim();
			});
			String name = ctx.computeOnClient(mc -> Gfx.screen().getClass().getSimpleName());
			assertTrue(rows.equals("0 0 0 1 2 2 1 0 0 0 0"), name + " scrolls to rows " + rows);
		}
		// The settings scroll by pixels, 24 to a notch.
		ctx.setScreen(() -> SettingsScreens.physics(null));
		ctx.waitTicks(2);
		String pixels = ctx.computeOnClient(mc -> {
			Screen screen = Gfx.screen();
			for (int i = 0; i < 50; i++) screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, 0, -0.03);
			return String.valueOf(TestSite.read(screen, "scroll"));
		});
		assertTrue(pixels.equals("36") || pixels.equals("35"), "50 times 3 % of a notch in the settings are " + pixels + " pixels");
		ctx.setScreen(() -> null);
	}

	/** At each of these sizes, every button of the open screen has to be on it, clear of the others, and long enough for its text. */
	static void fit(Minecraft mc, int[]... sizes) {
		Screen screen = Gfx.screen();
		int width = screen.width;
		int height = screen.height;
		for (int[] size : sizes) {
			screen.init(size[0], size[1]);
			List<AbstractWidget> buttons = buttons(screen);
			for (AbstractWidget b : buttons) {
				String text = b.getMessage().getString();
				String where = " at " + size[0] + " x " + size[1];
				assertTrue(b.getX() >= 0 && b.getY() >= 0 && b.getX() + b.getWidth() <= size[0] && b.getY() + b.getHeight() <= size[1], text + " is off the screen" + where);
				assertTrue(mc.font.width(text) <= b.getWidth() - 4, text + " is too long for its button");
				for (AbstractWidget o : buttons) {
					assertTrue(o == b || b.getX() + b.getWidth() <= o.getX() || o.getX() + o.getWidth() <= b.getX() || b.getY() + b.getHeight() <= o.getY()
						|| o.getY() + o.getHeight() <= b.getY(), text + " covers " + o.getMessage().getString() + where);
				}
			}
		}
		screen.init(width, height);
	}
}
