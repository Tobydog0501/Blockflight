package net.blockflight.gametest;

import static net.blockflight.gametest.FpvClientGameTest.assertTrue;
import static net.blockflight.gametest.FpvClientGameTest.setBox;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.entity.DroneEntity;
import net.blockflight.item.RadioItem;
import net.blockflight.npc.DronePilots;
import net.blockflight.npc.VillagerPilots;
import net.blockflight.payload.Warhead;
import net.blockflight.payload.WarheadType;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModBlocks;
import net.blockflight.registry.ModComponents;
import net.blockflight.registry.ModItems;
import net.blockflight.server.DirectionFinder;
import net.blockflight.server.PilotSessions;
import net.blockflight.server.WarheadEffects;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
//? if >=26.1 {
import net.minecraft.world.entity.EntityTypes;
//?}
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A villager as the player's drone pilot: how he becomes one and gives everything back, what he takes and what not, scouting (hostile mobs glow, an enemy crew is reported,
 * the radar's friend, on and off), a drone sent to where the player points, when he refuses, what he drops, and that nothing is lost when his chunk is unloaded in mid-flight.
 */
final class VillagerPilotTest extends TestSite {
	private VillagerPilotTest(ClientGameTestContext ctx, TestSingleplayerContext world) {
		super(ctx, world, new BlockPos(3300, -60, 700));
	}

	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		new VillagerPilotTest(ctx, world).run();
	}

	@Override
	void test() {
		command("difficulty normal");
		command("gamerule spawn_mobs false");
		command("time set noon");
		command("gamemode survival @a");
		step("equip", this::equip);
		step("scouting", this::scouting);
		step("sending", this::sending);
		step("direct-hit", this::directHit);
		step("refusing", this::refusing);
		step("dying", this::dying);
		step("unloaded", this::unloaded);
		command("gamemode creative @a");
	}

	// ------------------------------------------------------------------ helpers

	private static ItemStack drone(Warhead warhead) {
		ItemStack drone = new ItemStack(ModItems.DRONE);
		ItemData.set(drone, ModComponents.BATTERY_CHARGE, 1F);
		if (warhead != null) ItemData.set(drone, ModComponents.WARHEAD, warhead);
		return drone;
	}

	private UUID villager(Vec3 at) {
		return server((level, player) -> {
			//? if >=26.1 {
			EntityType<Villager> type = EntityTypes.VILLAGER;
			//?} else {
			/*EntityType<Villager> type = EntityType.VILLAGER;
			*///?}
			Villager v = type.create(level, EntitySpawnReason.COMMAND);
			v.setPos(at);
			level.addFreshEntity(v);
			return v.getUUID();
		});
	}

	private UUID mob(EntityType<? extends Mob> type, Vec3 at) {
		return server((level, player) -> {
			Mob m = type.create(level, EntitySpawnReason.COMMAND);
			m.setPos(at);
			m.setPersistenceRequired();
			m.setNoAi(true);
			level.addFreshEntity(m);
			return m.getUUID();
		});
	}

	private <T> T on(UUID villager, Function<Villager, T> what) {
		return server((level, player) -> what.apply((Villager) level.getEntity(villager)));
	}

	/** Right-clicks him with this, or with an empty hand. Whether that did something other than trading. */
	private boolean click(UUID villager, ItemStack with, boolean sneaking) {
		return server((level, player) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, with);
			player.setShiftKeyDown(sneaking);
			InteractionResult r = VillagerPilots.interact((Villager) level.getEntity(villager), player, InteractionHand.MAIN_HAND);
			player.setShiftKeyDown(false);
			return r != null;
		});
	}

	private int has(Item item) {
		return server((level, player) -> {
			int n = 0;
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (player.getInventory().getItem(i).is(item)) n += player.getInventory().getItem(i).getCount();
			return n;
		});
	}

	private int bag(UUID villager) {
		return on(villager, v -> {
			int n = 0;
			for (int i = 0; i < v.getInventory().getContainerSize(); i++) if (v.getInventory().getItem(i).is(ModItems.DRONE)) n += v.getInventory().getItem(i).getCount();
			return n;
		});
	}

	/** One with goggles, a radio of the player's, and these drones. */
	private UUID pilot(Vec3 at, ItemStack... drones) {
		UUID v = villager(at);
		click(v, new ItemStack(ModItems.GOGGLES), false);
		click(v, new ItemStack(ModItems.RADIO), false);
		for (ItemStack d : drones) click(v, d, false);
		onServer((level, player) -> player.getInventory().clearContent());
		assertTrue(on(v, DronePilots::isPilot) && bag(v) == drones.length, "he's a pilot with " + bag(v) + " drones");
		return v;
	}

	private UUID flownBy(UUID villager) {
		return on(villager, v -> DronePilots.drone(v) != null ? DronePilots.drone(v).getUUID() : null);
	}

	private Vec3 where(UUID entity) {
		return server((level, player) -> level.getEntity(entity) != null ? level.getEntity(entity).position() : null);
	}

	private void stand(Vec3 at, float yaw, float pitch) {
		onServer((level, player) -> player.connection.teleport(at.x, at.y, at.z, yaw, pitch));
	}

	private void sweep() {
		command("kill @e[type=!player]");
		ctx.waitTicks(25);
		onServer((level, player) -> {
			for (DroneEntity d : level.getEntitiesOfClass(DroneEntity.class, player.getBoundingBox().inflate(150))) d.discard();
			for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(150))) i.discard();
			player.getInventory().clearContent();
			assertTrue(player.isAlive(), "the player is alive");
			player.setHealth(20);
			setBox(level, feet.offset(-24, 0, -32), feet.offset(24, 20, 8), Blocks.AIR);
			setBox(level, feet.offset(-24, -1, -32), feet.offset(24, -1, 8), Blocks.STONE);
		});
		stand(at(0, 0, 0), 180, 0);
		ctx.waitTicks(5);
	}

	/** What stands above the hotbar. */
	private String overlay() {
		return ctx.computeOnClient(mc -> {
			//? if >=26.1 {
			Object of = mc.gui.hud;
			//?} else {
			/*Object of = mc.gui;
			*///?}
			return read(of, "overlayMessageString") instanceof net.minecraft.network.chat.Component c ? c.getString() : "";
		});
	}

	private boolean inTheChat(String key) {
		return ctx.computeOnClient(mc -> {
			//? if >=26.1 {
			Object of = mc.gui.hud.getChat();
			//?} else {
			/*Object of = mc.gui.getChat();
			*///?}
			return String.valueOf(read(of, "allMessages")).contains(key); // (with the keys of their texts)
		});
	}

	private static Object read(Object of, String field) {
		for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) {
			try {
				java.lang.reflect.Field f = c.getDeclaredField(field);
				f.setAccessible(true);
				return f.get(of);
			} catch (NoSuchFieldException e) {
				// Then it's in the class above.
			} catch (IllegalAccessException e) {
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("no field " + field);
	}

	// ------------------------------------------------------------------ tests

	private void equip() {
		UUID v = villager(at(0, 0, -4));
		assertTrue(!click(v, ItemStack.EMPTY, false) && !click(v, new ItemStack(ModItems.RADIO), false), "without goggles he trades as ever");
		assertTrue(click(v, new ItemStack(ModItems.GOGGLES), false) && on(v, x -> x.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GOGGLES)), "he puts them on");
		assertTrue(!on(v, DronePilots::isPilot) && !click(v, ItemStack.EMPTY, false), "with only those he still trades");
		onServer((level, player) -> player.getInventory().clearContent());
		// (A villager who looks at a player shows his trades. When he stops, Minecraft empties his hand.)
		stand(at(0, 0, -1), 180, 0);
		waitUntil("he shows his trades", 400, () -> on(v, x -> x.getBrain().getRunningBehaviors().stream().anyMatch(b -> b instanceof net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer)));
		click(v, new ItemStack(ModItems.RADIO), false);
		ctx.waitTicks(3);
		assertTrue(on(v, DronePilots::isPilot) && has(ModItems.RADIO) == 0, "with a radio he's a pilot");
		assertTrue(server((level, player) -> player.getUUID().equals(VillagerPilots.owner((Villager) level.getEntity(v)))), "the player's");
		Vec3 post = where(v);
		ctx.waitTicks(60);
		assertTrue(where(v).distanceTo(post) < 0.1, "he stays where he is");
		// What he doesn't take.
		ItemStack flat = new ItemStack(ModItems.DRONE);
		ItemStack dropper = drone(null);
		ItemData.set(dropper, ModComponents.DROPPER, List.of(Warhead.of(WarheadType.HE, 1)));
		ItemStack fiber = drone(null);
		ItemData.set(fiber, ModComponents.VTX, "fiber");
		ItemStack small = new ItemStack(ModItems.DRONE_3IN);
		ItemData.set(small, ModComponents.BATTERY_CHARGE, 1F);
		ItemStack broken = drone(null);
		ItemData.set(broken, ModComponents.PROP_HEALTH, List.of(1F, 0.2F, 1F, 1F));
		for (ItemStack no : new ItemStack[] {flat, dropper, fiber, small, broken, new ItemStack(Items.EMERALD)}) {
			click(v, no, false);
			assertTrue(bag(v) == 0 && !server((level, player) -> player.getMainHandItem().isEmpty()), "he doesn't take " + no);
		}
		// Eight of them, and no more.
		for (int i = 0; i < 9; i++) click(v, drone(i % 2 == 0 ? null : Warhead.of(WarheadType.values()[i % 3], 2)), false);
		assertTrue(bag(v) == 8 && has(ModItems.DRONE) == 1, "eight fit into his bag: " + bag(v));
		ctx.waitTicks(3);
		tp(feet, 180, 8);
		ctx.waitTicks(5);
		ctx.takeScreenshot("98-villager-pilot");
		// And everything back: his drones first, then the radio, then the goggles.
		onServer((level, player) -> player.getInventory().clearContent());
		click(v, ItemStack.EMPTY, false); // (no scouting now)
		for (int i = 0; i < 12 && bag(v) > 0; i++) {
			click(v, ItemStack.EMPTY, true);
			onServer((level, player) -> {
				// Out of the hand again.
				ItemStack got = player.getMainHandItem().copy();
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				if (!got.isEmpty()) player.getInventory().setItem(9 + level.getRandom().nextInt(26), got);
			});
		}
		assertTrue(bag(v) == 0, "all drones are back");
		assertTrue(on(v, DronePilots::isPilot), "he's still a pilot");
		onServer((level, player) -> player.getInventory().clearContent());
		click(v, ItemStack.EMPTY, true);
		assertTrue(has(ModItems.RADIO) == 1 && !on(v, DronePilots::isPilot), "then the radio");
		ItemStack radio = server((level, player) -> player.getInventory().getItem(player.getInventory().findSlotMatchingItem(new ItemStack(ModItems.RADIO))).copy());
		assertTrue(!ItemData.has(radio, ModComponents.RADIO_OWNER) && !ItemData.has(radio, ModComponents.SCOUTING_OFF), "as good as new");
		onServer((level, player) -> player.getInventory().clearContent());
		click(v, ItemStack.EMPTY, true);
		assertTrue(has(ModItems.GOGGLES) == 1 && on(v, x -> x.getItemBySlot(EquipmentSlot.HEAD).isEmpty()), "then the goggles");
		assertTrue(!click(v, ItemStack.EMPTY, false), "and he's a villager like any other");
		sweep();
	}

	private void scouting() {
		onServer((level, player) -> {
			level.setBlock(feet.offset(8, 0, 2), ModBlocks.DRONE_RADAR.defaultBlockState(), 3);
			((RadarBlockEntity) level.getBlockEntity(feet.offset(8, 0, 2))).setOwner(player.getUUID());
			setBox(level, feet.offset(-16, 4, -22), feet.offset(-10, 4, -16), Blocks.OAK_PLANKS);
		});
		UUID v = pilot(at(0, 0, -4), drone(null));
		//? if >=26.1 {
		UUID open = mob(EntityTypes.HUSK, at(12, 0, -20));
		UUID hidden = mob(EntityTypes.HUSK, at(-13, 0, -19));
		UUID cow = mob(EntityTypes.COW, at(10, 0, -16));
		//?} else {
		/*UUID open = mob(EntityType.HUSK, at(12, 0, -20));
		UUID hidden = mob(EntityType.HUSK, at(-13, 0, -19));
		UUID cow = mob(EntityType.COW, at(10, 0, -16));
		*///?}
		onServer((level, player) -> setBox(level, feet.offset(-16, 0, -22), feet.offset(-10, 3, -22), Blocks.OAK_PLANKS));
		onServer((level, player) -> {
			setBox(level, feet.offset(-16, 0, -16), feet.offset(-10, 3, -16), Blocks.OAK_PLANKS);
			setBox(level, feet.offset(-16, 0, -22), feet.offset(-16, 3, -16), Blocks.OAK_PLANKS);
			setBox(level, feet.offset(-10, 0, -22), feet.offset(-10, 3, -16), Blocks.OAK_PLANKS);
		});
		// An enemy pilot without drones, further away than the player would notice.
		UUID enemy = server((level, player) -> {
			//? if >=26.1 {
			Pillager p = EntityTypes.PILLAGER.create(level, EntitySpawnReason.COMMAND);
			//?} else {
			/*Pillager p = EntityType.PILLAGER.create(level, EntitySpawnReason.COMMAND);
			*///?}
			p.setPos(at(0, 0, -45));
			p.setPersistenceRequired();
			p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.GOGGLES));
			p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.RADIO));
			level.addFreshEntity(p);
			return p.getUUID();
		});
		waitUntil("his scout sets off", 200, () -> flownBy(v) != null);
		waitUntil("the husk in the open glows", 500, () -> server((level, player) -> level.getEntity(open).isCurrentlyGlowing()));
		ctx.waitTicks(200);
		assertTrue(!server((level, player) -> level.getEntity(hidden).isCurrentlyGlowing()), "one under a roof doesn't");
		assertTrue(!server((level, player) -> level.getEntity(cow).isCurrentlyGlowing()), "nor does a cow");
		assertTrue(server((level, player) -> level.getEntity(enemy) != null), "the enemy is there");
		waitUntil("he reports the enemy crew", 400, () -> inTheChat("message.blockflight.pilot.crew"));
		// Around his post, on the radar as a friend, and a target for mobs.
		UUID drone = flownBy(v);
		assertTrue(server((level, player) -> player.getUUID().equals(((DroneEntity) level.getEntity(drone)).getOwner())), "it's the player's");
		assertTrue(server((level, player) -> {
			var contacts = ((RadarBlockEntity) level.getBlockEntity(feet.offset(8, 0, 2))).contacts();
			return contacts.size() == 1 && contacts.get(0).friend();
		}), "green on the player's radar");
		assertTrue(server((level, player) -> PilotSessions.anyoneFlying() && PilotSessions.flownDrones(level).size() == 1), "mobs shoot at it");
		assertTrue(server((level, player) -> DirectionFinder.loudest(level, at(-20, 1.6, 0), at(0, 1.2, -4).subtract(at(-20, 1.6, 0)), player)) == 0, "the player's own finder leaves him out");
		assertTrue(server((level, player) -> DirectionFinder.loudest(level, at(-20, 1.6, 0), at(0, 1.2, -4).subtract(at(-20, 1.6, 0)), null)) > 10, "an enemy's hears him");
		stand(at(6, 0, 6), 165, -8);
		ctx.waitTicks(5);
		ctx.takeScreenshot("98-villager-scouting");
		// Off: it comes home.
		click(v, ItemStack.EMPTY, false);
		waitUntil("the scout is back in his bag", 700, () -> bag(v) == 1);
		ctx.waitTicks(100);
		assertTrue(flownBy(v) == null, "and stays there");
		click(v, ItemStack.EMPTY, false);
		waitUntil("switched on again it's off again", 200, () -> flownBy(v) != null);
		sweep();
	}

	/** Looks at a place and holds the radio on it, as a player does. */
	private void pointAt(Vec3 place) {
		onServer((level, player) -> {
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.RADIO));
			Vec3 to = place.subtract(player.getEyePosition());
			player.connection.teleport(player.getX(), player.getY(), player.getZ(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)),
				(float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
		});
		ctx.waitTicks(45); // (the radio rests for two seconds after each time)
		ctx.getInput().holdKey(options -> options.keyUse);
		ctx.waitTicks(12);
		ctx.takeScreenshot("98-pointing");
		ctx.waitTicks(16);
		ctx.getInput().releaseKey(options -> options.keyUse);
		ctx.waitTicks(3);
	}

	private void sending() {
		onServer((level, player) -> setBox(level, feet.offset(-24, -1, -32), feet.offset(24, -1, 8), Blocks.DIRT));
		UUID v = pilot(at(5, 0, 2), drone(null), drone(Warhead.of(WarheadType.HE, 2)), drone(Warhead.of(WarheadType.THERMAL, 2)), drone(Warhead.of(WarheadType.AP, 3)));
		waitUntil("he scouts at first", 200, () -> flownBy(v) != null);
		UUID scout = flownBy(v);
		ctx.waitTicks(60);
		int left = 3;
		for (WarheadType type : new WarheadType[] {WarheadType.HE, WarheadType.THERMAL, WarheadType.AP}) {
			Vec3 place = at(-14 + 14 * (3 - left), 0, -26);
			//? if >=26.1 {
			UUID husk = mob(EntityTypes.HUSK, place);
			//?} else {
			/*UUID husk = mob(EntityType.HUSK, place);
			*///?}
			ctx.waitTicks(5);
			assertTrue(ctx.computeOnClient(mc -> RadioItem.pilotsDrones) == left, "the player's game knows what he has: " + ctx.computeOnClient(mc -> RadioItem.pilotsDrones));
			pointAt(place.add(0, 1, 0));
			waitUntil(type + ": he sends one", 60, () -> flownBy(v) != null && !flownBy(v).equals(scout));
			UUID drone = flownBy(v);
			assertTrue(server((level, player) -> ((DroneEntity) level.getEntity(drone)).warhead().type()) == type, "his first one: " + type);
			Vec3[] last = {where(drone)};
			waitUntil(type + ": it comes down", 300, () -> {
				Vec3 now = where(drone);
				if (now != null) last[0] = now;
				return now == null;
			});
			assertTrue(last[0].distanceTo(place) < 4, type + ": where the player pointed: " + last[0].subtract(place));
			ctx.waitTicks(25);
			// (In the open a small thermobaric one doesn't kill: its wave needs walls.)
			boolean hurt = server((level, player) -> !(level.getEntity(husk) instanceof Mob m) || m.getHealth() < m.getMaxHealth());
			assertTrue(hurt && (type == WarheadType.THERMAL || where(husk) == null), type + " gets what stood there");
			left--;
			if (type == WarheadType.HE) waitUntil("meanwhile the scout has come home by itself", 700, () -> bag(v) == 3);
			else ctx.waitTicks(100);
		}
		int kills = server((level, player) -> player.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.MOB_KILLS)));
		assertTrue(kills >= 2, "the kills are the player's: " + kills);
		sweep();
	}

	/** A shaped charge that goes off right at somebody: up to 0.10.1 its jet missed them, whoever flew the drone. */
	private void directHit() {
		for (boolean front : new boolean[] {true, false}) {
			Vec3 stands = at(0, 0, -10);
			//? if >=26.1 {
			UUID husk = mob(EntityTypes.HUSK, stands);
			//?} else {
			/*UUID husk = mob(EntityType.HUSK, stands);
			*///?}
			ctx.waitTicks(3);
			// 0.2 blocks before it, pointing at it or away from it.
			onServer((level, player) -> WarheadEffects.detonate(level, Warhead.of(WarheadType.AP, 3), player, player, stands.add(0, 1, 0.5), new Vec3(0, 0, front ? -1 : 1)));
			ctx.waitTicks(25);
			say("AP from the %s: health %s", front ? "front" : "back", server((level, player) -> level.getEntity(husk) instanceof Mob m ? m.getHealth() + " of " + m.getMaxHealth() + ", armour " + m.getArmorValue() : "dead"));
			assertTrue((where(husk) == null) == front, front ? "a direct hit kills" : "behind the charge it only gets the small blast");
			command("kill @e[type=husk]");
			ctx.waitTicks(25);
		}
		sweep();
	}

	private void refusing() {
		UUID v = pilot(at(5, 0, 2), drone(Warhead.of(WarheadType.HE, 1)));
		ctx.waitTicks(20);
		pointAt(at(-4, 0, -6));
		assertTrue(flownBy(v) == null && overlay().contains("close"), "not that close to the player: " + overlay());
		onServer((level, player) -> ((Villager) level.getEntity(v)).setPos(at(5, 0, 75)));
		pointAt(at(0, 0, -30));
		assertTrue(flownBy(v) == null && overlay().contains("far"), "not that far from him: " + overlay());
		onServer((level, player) -> ((Villager) level.getEntity(v)).setPos(at(5, 0, 2)));
		pointAt(at(0, 40, -30));
		assertTrue(flownBy(v) == null && overlay().contains("nothing"), "not into the sky: " + overlay());
		// A roof over him.
		onServer((level, player) -> setBox(level, feet.offset(-1, 4, -4), feet.offset(11, 4, 8), Blocks.STONE));
		pointAt(at(-10, 0, -30));
		assertTrue(flownBy(v) == null && overlay().contains("room"), "not from under a roof: " + overlay());
		onServer((level, player) -> setBox(level, feet.offset(-1, 4, -4), feet.offset(11, 4, 8), Blocks.AIR));
		pointAt(at(-10, 0, -30));
		UUID drone = flownBy(v);
		assertTrue(drone != null && overlay().contains("sends"), "but now he does: " + overlay());
		waitUntil("it's there", 300, () -> where(drone) == null);
		pointAt(at(-10, 0, -30));
		assertTrue(flownBy(v) == null && overlay().contains("left"), "that was his last: " + overlay());
		// Somebody else's pilot.
		OtherPilot[] other = new OtherPilot[1];
		onServer((level, player) -> other[0] = OtherPilot.join(level.getServer(), "Neighbour", at(6, 0, 4)));
		onServer((level, player) -> {
			other[0].player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			other[0].player.setShiftKeyDown(true);
			VillagerPilots.interact((Villager) level.getEntity(v), other[0].player, InteractionHand.MAIN_HAND);
		});
		assertTrue(on(v, DronePilots::isPilot), "nobody else can take his things");
		onServer((level, player) -> other[0].leave());
		sweep();
		ctx.waitTicks(15);
		assertTrue(ctx.computeOnClient(mc -> RadioItem.pilotsDrones) == -1, "without a pilot the radio does nothing new: " + ctx.computeOnClient(mc -> RadioItem.pilotsDrones));
	}

	private void dying() {
		UUID v = pilot(at(0, 0, -6), drone(null), drone(null), drone(Warhead.of(WarheadType.HE, 1)));
		waitUntil("his scout is up", 300, () -> flownBy(v) != null && where(flownBy(v)).y > feet.getY() + 15);
		UUID drone = flownBy(v);
		onServer((level, player) -> level.getEntity(v).hurtServer(level, level.damageSources().generic(), 100));
		ctx.waitTicks(30);
		int[] dropped = server((level, player) -> {
			int[] n = new int[3];
			for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, new AABB(feet.offset(0, 0, -6)).inflate(6))) {
				if (i.getItem().is(ModItems.DRONE)) n[0]++;
				if (i.getItem().is(ModItems.GOGGLES)) n[1]++;
				if (i.getItem().is(ModItems.RADIO)) n[2]++;
			}
			return n;
		});
		assertTrue(dropped[0] == 2 && dropped[1] == 1 && dropped[2] == 1, "he drops everything: " + java.util.Arrays.toString(dropped));
		waitUntil("his scout lands by itself", 900, () -> server((level, player) -> level.getEntity(drone) instanceof DroneEntity d && !d.isFlown() && d.isResting()));
		sweep();
	}

	private void unloaded() {
		UUID v = pilot(at(0, 0, -6), drone(null), drone(Warhead.of(WarheadType.AP, 3)));
		waitUntil("his scout is up", 300, () -> flownBy(v) != null && where(flownBy(v)).y > feet.getY() + 15);
		stand(new Vec3(feet.getX() + 2000.5, feet.getY(), feet.getZ() + 0.5), 180, 0);
		ctx.waitTicks(5);
		ctx.waitTicks(200);
		assertTrue(where(v) == null, "his chunk isn't loaded any more");
		stand(at(0, 0, 0), 180, 0);
		// After a long way Minecraft may take the chunk away again for a tick or two, and everybody in it: an ordinary villager comes and goes just the same.
		int[] there = {0};
		waitUntil("he's back for good", 200, () -> (there[0] = where(v) != null ? there[0] + 1 : 0) >= 20);
		int now = bag(v) + (flownBy(v) != null ? 1 : 0);
		assertTrue(on(v, DronePilots::isPilot) && now == 2, "with all he had: " + now);
		assertTrue(server((level, player) -> player.getUUID().equals(VillagerPilots.owner((Villager) level.getEntity(v)))), "and still the player's");
		sweep();
	}
}
