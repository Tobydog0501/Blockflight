package net.blockflight.registry;

import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
//? if >=1.20.5 {
import net.minecraft.core.component.DataComponentType;
//?} else {
/*import net.blockflight.legacy.ItemComponent;
*///?}

/**
 * Reads and writes the mod's item data ({@link ModComponents}). Data components from 1.20.5 on; before that, the same
 * values in the item's NBT, under the component ids.
 */
public final class ItemData {
	private ItemData() {
	}

	//? if >=1.20.5 {
	public static <T> @Nullable T get(ItemStack stack, DataComponentType<T> type) {
		return stack.get(type);
	}

	public static <T> T getOrDefault(ItemStack stack, DataComponentType<T> type, T fallback) {
		return stack.getOrDefault(type, fallback);
	}

	public static <T> void set(ItemStack stack, DataComponentType<T> type, T value) {
		stack.set(type, value);
	}

	public static void remove(ItemStack stack, DataComponentType<?> type) {
		stack.remove(type);
	}

	public static boolean has(ItemStack stack, DataComponentType<?> type) {
		return stack.has(type);
	}
	//?} else {
	/*public static <T> @Nullable T get(ItemStack stack, ItemComponent<T> type) {
		return type.get(stack);
	}

	public static <T> T getOrDefault(ItemStack stack, ItemComponent<T> type, T fallback) {
		T value = type.get(stack);
		return value != null ? value : fallback;
	}

	public static <T> void set(ItemStack stack, ItemComponent<T> type, T value) {
		type.set(stack, value);
	}

	public static void remove(ItemStack stack, ItemComponent<?> type) {
		type.remove(stack);
	}

	public static boolean has(ItemStack stack, ItemComponent<?> type) {
		return type.has(stack);
	}
	*///?}
}
