package net.blockflight.legacy;

//? if <1.20.5 {
/*import net.minecraft.resources.Identifier;

// Before 1.20.5: stands in for Minecraft's CustomPacketPayload (stonecutter.gradle.kts points the import here). Net
// sends these over a Forge SimpleChannel.
public interface CustomPacketPayload {
	Type<? extends CustomPacketPayload> type();

	record Type<T extends CustomPacketPayload>(Identifier id) {
	}
}
*///?}
