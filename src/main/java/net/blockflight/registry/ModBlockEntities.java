package net.blockflight.registry;

import net.blockflight.Blockflight;
import net.blockflight.block.entity.AlarmBlockEntity;
import net.blockflight.block.entity.InterceptorBlockEntity;
import net.blockflight.block.entity.RadarBlockEntity;
import net.blockflight.block.entity.RadarScreenBlockEntity;
//? if fabric {
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class ModBlockEntities {
	public static final BlockEntityType<RadarBlockEntity> RADAR = register("drone_radar", RadarBlockEntity::new, ModBlocks.DRONE_RADAR);
	public static final BlockEntityType<RadarScreenBlockEntity> RADAR_SCREEN = register("radar_screen", RadarScreenBlockEntity::new, ModBlocks.RADAR_SCREEN);
	public static final BlockEntityType<AlarmBlockEntity> ALARM = register("drone_alarm", AlarmBlockEntity::new, ModBlocks.DRONE_ALARM);
	public static final BlockEntityType<InterceptorBlockEntity> INTERCEPTOR = register("drone_interceptor", InterceptorBlockEntity::new, ModBlocks.DRONE_INTERCEPTOR);

	private ModBlockEntities() {
	}

	private interface Factory<T extends BlockEntity> {
		T create(BlockPos pos, BlockState state);
	}

	private static <T extends BlockEntity> BlockEntityType<T> register(String name, Factory<T> factory, Block block) {
		//? if fabric {
		BlockEntityType<T> type = FabricBlockEntityTypeBuilder.<T>create(factory::create, block).build();
		//?} elif >=1.21.11 {
		/*BlockEntityType<T> type = new BlockEntityType<>(factory::create, block);
		*///?} else {
		/*BlockEntityType<T> type = BlockEntityType.Builder.<T>of(factory::create, block).build(null);
		*///?}
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Blockflight.id(name), type);
	}

	/** Registers the block entity types (by loading this class). */
	public static void init() {
	}
}
