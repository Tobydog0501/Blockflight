package net.blockflight.client.session;

import net.blockflight.block.AntennaMastBlock;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.item.RadioItem;
import net.blockflight.registry.ItemData;
import net.blockflight.registry.ModComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The {@link AntennaMastBlock Antenna Mast} the pilot's radio is linked to: the goggles' second antenna. */
public final class LinkedMast {
	private LinkedMast() {
	}

	private static @Nullable ItemStack radio(Minecraft mc) {
		return mc.player == null || mc.level == null || ReplayModCompat.inReplay() ? null : RadioItem.activeRadio(mc.player);
	}

	/** Its antennas, or null: none linked, too far from the pilot, or gone. */
	static @Nullable Vec3 antenna(Minecraft mc, Vec3 pilotEye) {
		ItemStack radio = radio(mc);
		return radio != null ? AntennaMastBlock.linked(mc.level, radio, pilotEye) : null;
	}

	/** What the menu says about it, or null if none is linked. */
	public static @Nullable Component describe(Minecraft mc) {
		ItemStack radio = radio(mc);
		GlobalPos mast = radio != null ? ItemData.get(radio, ModComponents.LINKED_ANTENNA) : null;
		if (mast == null) return null;
		if (!mast.dimension().equals(mc.level.dimension())) return Component.translatable("gui.blockflight.mast.elsewhere");
		Vec3 eye = FpvSession.get().pilotEye(1F);
		long away = Math.round(AntennaMastBlock.antenna(mast.pos()).distanceTo(eye));
		return away > AntennaMastBlock.REACH ? Component.translatable("gui.blockflight.mast.far", away, AntennaMastBlock.REACH)
			: antenna(mc, eye) == null ? Component.translatable("gui.blockflight.mast.gone")
			: Component.translatable("gui.blockflight.mast.near", away, AntennaMastBlock.REACH);
	}
}
