package net.blockflight.registry;

import java.util.UUID;
import net.blockflight.Blockflight;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModComponents {
	/** The drone a Radio item is linked to. */
	public static final DataComponentType<UUID> LINKED_DRONE = Registry.register(
		BuiltInRegistries.DATA_COMPONENT_TYPE,
		Blockflight.id("linked_drone"),
		DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build()
	);

	private ModComponents() {
	}

	public static void init() {
	}
}
