package net.blockflight.legacy;

//? if <1.20.5 {
/*import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

// Before 1.20.5 (no data components): one of the mod's item values (ModComponents), kept in the item's NBT under
// its component id (e.g. "blockflight:payload"), written with the same codec. The recipe rewrite in
// build.forge.gradle.kts uses the same keys.
public record ItemComponent<T>(String key, Codec<T> codec) {
	public @Nullable T get(ItemStack stack) {
		CompoundTag tag = stack.getTag();
		Tag value = tag != null ? tag.get(key) : null;
		return value == null ? null : codec.parse(NbtOps.INSTANCE, value).result().orElse(null);
	}

	public void set(ItemStack stack, T value) {
		codec.encodeStart(NbtOps.INSTANCE, value).result().ifPresent(tag -> stack.getOrCreateTag().put(key, tag));
	}

	public void remove(ItemStack stack) {
		stack.removeTagKey(key);
	}

	public boolean has(ItemStack stack) {
		CompoundTag tag = stack.getTag();
		return tag != null && tag.contains(key);
	}
}
*///?}
