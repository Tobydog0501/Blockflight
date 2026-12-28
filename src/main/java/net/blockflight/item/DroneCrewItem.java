package net.blockflight.item;

import net.blockflight.npc.CrewSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;

/** Creative only: puts an enemy drone crew down where it's used, as {@link CrewSpawner} does by itself in survival worlds. */
public class DroneCrewItem extends HintItem {
	public DroneCrewItem(Properties properties) {
		super(properties, "tooltip.blockflight.drone_crew");
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level) {
			BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
			if (CrewSpawner.spawn(level, pos, level.getRandom()) == 0) {
				return InteractionResult.FAIL;
			}
			level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.HOSTILE, 1F, 0.8F);
			//? if >=1.20.5 {
			context.getItemInHand().consume(1, context.getPlayer());
			//?} else {
			/*if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
			*///?}
		}
		return InteractionResult.SUCCESS;
	}
}
