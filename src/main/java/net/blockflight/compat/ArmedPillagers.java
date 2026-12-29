package net.blockflight.compat;

//? if !fabric {
/*import net.blockflight.npc.DronePilots;
import net.blockflight.platform.Platform;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.illager.Pillager;

/^*
 * Armed Pillagers, an add-on for TaCZ (NeoForge 1.21.1, Forge 1.20.1), puts a gun into the hand of every pillager that comes into a world, unless it's marked as one that has had
 * its turn. A drone pilot gets that mark before the add-on sees him: with a gun instead of his radio he wouldn't be a pilot any more. A crew's guards do get their guns.
 ^/
public final class ArmedPillagers {
	private static final boolean LOADED = Platform.isModLoaded("pillagerguns");
	/^* What the add-on writes into a pillager's own data once it has looked at it. ^/
	private static final String HAD_ITS_TURN = "pillagerguns_processed";

	private ArmedPillagers() {
	}

	/^* Somebody is about to come into a world. To be called before any other mod hears of it. ^/
	public static void joins(Entity entity) {
		if (LOADED && entity instanceof Pillager pillager && !pillager.level().isClientSide() && DronePilots.isPilot(pillager)) {
			pillager.getPersistentData().putBoolean(HAD_ITS_TURN, true);
		}
	}
}
*///?}
