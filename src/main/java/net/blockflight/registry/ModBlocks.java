package net.blockflight.registry;

import java.util.function.Function;
import net.blockflight.Blockflight;
import net.blockflight.block.AlarmBlock;
import net.blockflight.block.AntennaMastBlock;
import net.blockflight.block.DroneNetBlock;
import net.blockflight.block.InterceptorBlock;
import net.blockflight.block.JammerBlock;
import net.blockflight.block.RadarBlock;
import net.blockflight.block.RadarScreenBlock;
//? if fabric && >=26.1 {
import java.util.Set;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
//?} elif fabric {
/*import net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper;
*///?} else {
/*import java.util.Set;
*///?}
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class ModBlocks {
	public static final Block DRONE_JAMMER = register("drone_jammer", JammerBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.METAL)
		.strength(3.0F, 6.0F)
		.requiresCorrectToolForDrops()
		.sound(SoundType.METAL)
		.lightLevel(state -> state.getValue(JammerBlock.POWERED) ? 7 : 0));

	/** Tracks the drones flying above it. */
	public static final Block DRONE_RADAR = register("drone_radar", RadarBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.METAL)
		.strength(3.0F, 6.0F)
		.requiresCorrectToolForDrops()
		.sound(SoundType.METAL)
		.noOcclusion());
	/** Shows a radar's scope on its front. */
	public static final Block RADAR_SCREEN = register("radar_screen", RadarScreenBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.METAL)
		.strength(3.0F, 6.0F)
		.requiresCorrectToolForDrops()
		.sound(SoundType.METAL)
		.lightLevel(state -> 5));
	/** A siren set off by redstone or by a radar. */
	public static final Block DRONE_ALARM = register("drone_alarm", AlarmBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_RED)
		.strength(2.0F, 6.0F)
		.requiresCorrectToolForDrops()
		.sound(SoundType.METAL)
		.noOcclusion()
		.lightLevel(state -> state.getValue(AlarmBlock.POWERED) ? 12 : 0));
	/** Shoots down the drones a radar tracks. */
	public static final Block DRONE_INTERCEPTOR = register("drone_interceptor", InterceptorBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_GREEN)
		.strength(3.0F, 6.0F)
		.requiresCorrectToolForDrops()
		.sound(SoundType.METAL)
		.noOcclusion());

	/** The goggles' second antenna. */
	public static final Block ANTENNA_MAST = register("antenna_mast", AntennaMastBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.METAL)
		.strength(2.0F, 6.0F)
		.requiresCorrectToolForDrops()
		.sound(SoundType.METAL)
		.noOcclusion());

	/** Catches drones, and nothing else. (Solid as far as water goes, which would wash it away otherwise.) */
	public static final Block DRONE_NET = register("drone_net", DroneNetBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_GREEN)
		.strength(0.5F, 0.8F)
		.sound(SoundType.WOOL)
		.forceSolidOn()
		.noOcclusion());

	/** Jammers are points of interest, so the server can find the ones near a drone without scanning blocks. */
	public static final ResourceKey<PoiType> JAMMER_POI = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, Blockflight.id("drone_jammer"));

	private ModBlocks() {
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Blockflight.id(name));
		//? if >=1.21.11 {
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
		//?} else {
		/*return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props));
		*///?}
	}

	/** Registers the blocks (by loading this class). */
	public static void init() {
	}

	public static void registerPoi() {
		//? if fabric && >=26.1 {
		PoiTypes.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE, JAMMER_POI, Set.copyOf(DRONE_JAMMER.getStateDefinition().getPossibleStates()), 0, 1);
		//?} elif fabric {
		/*PointOfInterestHelper.register(JAMMER_POI.identifier(), 0, 1, DRONE_JAMMER);
		*///?} else {
		/*// NeoForge maps the block states to the POI type itself when it is registered.
		Registry.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE, JAMMER_POI,
			new PoiType(Set.copyOf(DRONE_JAMMER.getStateDefinition().getPossibleStates()), 0, 1));
		*///?}
	}
}
