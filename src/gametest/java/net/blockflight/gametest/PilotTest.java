package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.clickBlock;
import static net.blockflight.gametest.FpvClientGameTest.setBox;
import static net.blockflight.gametest.FpvClientGameTest.spawnDrone;

import net.blockflight.client.config.ClientConfig;
import net.blockflight.client.config.OsdStore;
import net.blockflight.client.screen.SettingsScreens;
import net.blockflight.client.session.Conditions;
import net.blockflight.client.session.FpvSession;
import net.blockflight.client.session.HitWarning;
import net.blockflight.client.session.LinkedMast;
import net.blockflight.config.ServerConfig;
import net.blockflight.item.RadioItem;
import net.blockflight.physics.Frame;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModItems;
import net.blockflight.server.PilotSessions;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** What's new for the pilot in 0.10.0: fair play (the same signal, static, wind and darkness for everyone's drones), the hit warning, and the Antenna Mast. */
final class PilotTest extends TestSite {
	private PilotTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(1500, 0, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new PilotTest(ctx, world).run();
	}

	@Override
	void test() {
		fairPlay();
		hitWarning();
		mast();
	}

	private void drone() {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.getInventory().add(new ItemStack(ModItems.RADIO));
		});
		ctx.waitTicks(3);
		Vec3 where = at(0, 0, -3);
		world.getServer().computeOnServer(srv -> spawnDrone(srv, where, Frame.FIVE, true, null, null));
		ctx.waitTicks(10);
	}

	private void rule(boolean fair, int wind) {
		world.getServer().runOnServer(srv -> {
			ServerConfig.get().fairPlay = fair;
			ServerConfig.get().windPercent = wind;
			PilotSessions.rulesChanged(srv);
		});
		ctx.waitTicks(3);
	}

	private double signal() {
		return ctx.computeOnClient(mc -> FpvSession.get().signal().signal());
	}

	private double wind() {
		return ctx.computeOnClient(mc -> FpvSession.get().input().wind.length());
	}

	private boolean fullBright() {
		return ctx.computeOnClient(mc -> FpvSession.get().fullBright());
	}

	/** An iron box from corner to corner, empty inside. */
	private void ironBox(BlockPos a, BlockPos b) {
		onServer((level, player) -> {
			setBox(level, a, b, Blocks.IRON_BLOCK);
			setBox(level, a.offset(1, 1, 1), b.offset(-1, -1, -1), Blocks.AIR);
		});
	}

	private void fairPlay() {
		// A pilot who has made it easy for themselves.
		ctx.runOnClient(mc -> {
			ClientConfig c = ClientConfig.get();
			c.signalLoss = 0;
			c.signalObstruction = false;
			c.wind.enabled = false;
			c.vision = ClientConfig.Vision.FULL_BRIGHT;
			OsdStore.get().staticStrength = 0;
		});
		BlockPos cage = feet.offset(6, 2, -14);
		ironBox(cage.offset(-2, -2, -2), cage.offset(2, 2, 2));
		Vec3 inside = Vec3.atCenterOf(cage);
		Vec3 open = at(0, 12, -14);

		rule(true, 100);
		drone();
		gogglesOn();
		takeOff(open);
		hang(open, 30);
		double clear = signal();
		double breeze = wind();
		assertTrue(clear > 0.95, "nothing's in the way out here: " + clear);
		assertTrue(breeze > 0.3, "with fair play the wind blows, though the pilot has it off: " + breeze);
		assertTrue(!fullBright(), "with fair play there's no Full bright");
		assertTrue(ctx.computeOnClient(mc -> Conditions.staticStrength(FpvSession.Kind.ENTITY)) == 1, "with fair play the static is there");
		rule(true, 200);
		hang(open, 2);
		double storm = wind();
		assertTrue(storm > 1.6 * breeze && storm < 2.4 * breeze, "200 % is twice the wind: " + breeze + " -> " + storm);
		rule(true, 0);
		hang(open, 2);
		assertTrue(wind() == 0, "0 % is calm");
		hang(inside, 40);
		double caged = signal();
		assertTrue(caged < 0.1, "with fair play iron walls take the signal, though the pilot has that off: " + caged);
		ctx.setScreen(() -> SettingsScreens.video(null));
		ctx.waitTicks(3);
		ctx.takeScreenshot("91-fair-play-in-the-menu");
		ctx.setScreen(() -> null);

		rule(false, 100);
		hang(inside, 40);
		assertTrue(signal() > 0.99, "without the rule the pilot's settings count: " + signal());
		assertTrue(wind() == 0 && fullBright(), "without the rule: no wind, Full bright");
		assertTrue(ctx.computeOnClient(mc -> Conditions.staticStrength(FpvSession.Kind.ENTITY)) == 0, "without the rule: no static");
		gogglesOff();

		// A Freecam always goes by the pilot's settings.
		rule(true, 100);
		ctx.runOnClient(mc -> ClientConfig.get().droneType = ClientConfig.DroneType.FREECAM);
		gogglesOn();
		assertTrue(ctx.computeOnClient(mc -> FpvSession.get().kind()) == FpvSession.Kind.FREECAM, "this should be a Freecam");
		takeOff(open);
		hang(open, 5);
		assertTrue(wind() == 0 && fullBright() && signal() > 0.99, "a Freecam doesn't care about fair play: wind " + wind() + ", signal " + signal());
		ctx.runOnClient(mc -> ClientConfig.get().wind.enabled = true);
		hang(open, 3);
		assertTrue(wind() > 0.3, "it has the pilot's own wind: " + wind());
		gogglesOff();
		rule(false, 100);
		ctx.runOnClient(mc -> {
			ClientConfig c = ClientConfig.get();
			c.droneType = ClientConfig.DroneType.ENTITY;
			c.signalLoss = 1;
			c.signalObstruction = true;
			c.wind.enabled = false;
			c.vision = ClientConfig.Vision.NORMAL;
			OsdStore.get().staticStrength = 1;
		});
		say("fair play: wind %.1f m/s, %.1f at 200 %%, signal in an iron box %.2f; without it calm and 1.00", breeze, storm, caged);
		clean();
	}

	/** Hurts the player's body. Returns how red the edge is two ticks later. */
	private double hurt(float damage) {
		ctx.waitTicks(21); // (after a hit nothing hurts for a second)
		onServer((level, player) -> {
			player.setHealth(20);
			player.hurtServer(level, level.damageSources().generic(), damage);
		});
		ctx.waitTicks(2);
		return ctx.computeOnClient(mc -> HitWarning.strength());
	}

	private void hitWarning() {
		drone();
		gogglesOn();
		command("gamemode survival @a");
		ctx.waitTicks(20);
		assertTrue(ctx.computeOnClient(mc -> HitWarning.strength()) == 0, "nothing has happened yet");
		double weak = hurt(1);
		ctx.takeScreenshot("91-hit-weak");
		waitUntil("it's over soon", 40, () -> ctx.computeOnClient(mc -> HitWarning.strength()) == 0);
		double strong = hurt(9);
		ctx.takeScreenshot("91-hit-strong");
		assertTrue(weak > 0.2 && weak < 0.55 && strong > 0.6, "a scratch is a little red, a bad hit very: " + weak + ", " + strong);
		waitUntil("it's over soon", 40, () -> ctx.computeOnClient(mc -> HitWarning.strength()) == 0);
		ctx.runOnClient(mc -> ClientConfig.get().hitWarning = false);
		assertTrue(hurt(9) == 0, "it can be switched off");
		ctx.runOnClient(mc -> ClientConfig.get().hitWarning = true);
		gogglesOff();
		assertTrue(hurt(9) == 0, "without the goggles the hearts show it");
		onServer((level, player) -> player.setHealth(20));
		command("gamemode creative @a");
		say("hit warning: half a heart %.2f, four and a half %.2f", weak, strong);
		clean();
	}

	private void link(BlockPos mast) {
		onServer((level, player) -> {
			ItemStack radio = RadioItem.activeRadio(player).copy();
			player.getInventory().clearContent();
			clickBlock(player, radio, mast);
		});
		ctx.waitTicks(3);
	}

	private boolean overMast() {
		return ctx.computeOnClient(mc -> FpvSession.get().signal().overMast());
	}

	private String mastText() {
		return ctx.computeOnClient(mc -> LinkedMast.describe(mc) == null ? "" : LinkedMast.describe(mc).getString());
	}

	/** The pilot sits in an iron hut; a mast on its roof sees what they don't. */
	private void mast() {
		ironBox(feet.offset(-2, -1, -2), feet.offset(2, 3, 2));
		BlockPos roof = feet.offset(0, 4, 0);
		BlockPos far = feet.offset(24, 0, -31);
		Vec3 hover = at(0, 6, -14);
		put(roof, ModBlocks.ANTENNA_MAST);
		put(far, ModBlocks.ANTENNA_MAST);
		drone();
		assertTrue(mastText().isEmpty(), "no mast is linked yet: " + mastText());
		gogglesOn();
		takeOff(hover);
		hang(hover, 40);
		double alone = signal();
		assertTrue(alone < 0.1 && !overMast(), "from inside an iron hut there's no signal: " + alone);

		link(far);
		hang(hover, 20);
		assertTrue(signal() < 0.1 && !overMast(), "a mast more than 32 blocks away doesn't help: " + signal());
		assertTrue(mastText().contains("too far"), mastText());

		link(roof);
		hang(hover, 20);
		double with = signal();
		assertTrue(with > 0.95 && overMast(), "the mast on the roof should see the drone: " + with);
		assertTrue(mastText().contains("in reach"), mastText());
		ctx.takeScreenshot("91-antenna-mast");
		put(roof, Blocks.AIR);
		hang(hover, 40);
		assertTrue(signal() < 0.1 && !overMast(), "a broken mast doesn't help: " + signal());
		assertTrue(mastText().contains("isn't there"), mastText());
		put(roof, ModBlocks.ANTENNA_MAST);
		hang(hover, 20);
		assertTrue(overMast(), "one in the same place works again");
		onServer((level, player) -> setBox(level, feet.offset(-2, 0, -2), feet.offset(2, 3, 2), Blocks.AIR));
		hang(hover, 30);
		assertTrue(signal() > 0.95 && !overMast(), "in the open the goggles' own antenna is good enough: " + signal());
		gogglesOff();
		put(feet.offset(0, 1, -2), ModBlocks.ANTENNA_MAST);
		onServer((level, player) -> player.getInventory().clearContent());
		tp(feet, 180, 4);
		ctx.waitTicks(5);
		ctx.takeScreenshot("91-mast-block");
		say("antenna mast: signal from an iron hut %.2f, with a mast on its roof %.2f", alone, with);
		clean();
	}
}
