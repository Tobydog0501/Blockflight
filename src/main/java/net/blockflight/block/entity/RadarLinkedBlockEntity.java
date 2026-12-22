package net.blockflight.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
//? if >=1.20.5 && <1.21.11 {
/*import net.minecraft.core.HolderLookup;
*///?}
//? if <1.21.11 {
/*import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
*///?}
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.11 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}
import org.jspecify.annotations.Nullable;

/** A block that listens to a Drone Radar: the link its item was given, kept for the block. */
public abstract class RadarLinkedBlockEntity extends BlockEntity {
	private @Nullable GlobalPos link;

	protected RadarLinkedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	/** Every tick on the server. */
	public abstract void serverTick(ServerLevel level, BlockPos pos, BlockState state);

	public @Nullable GlobalPos link() {
		return link;
	}

	public void setLink(@Nullable GlobalPos link) {
		this.link = link;
		setChanged();
	}

	//? if >=1.21.11 {
	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("radar", GlobalPos.CODEC, link);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		link = input.read("radar", GlobalPos.CODEC).orElse(null);
	}
	//?} else {
	/*private void saveLink(CompoundTag tag) {
		if (link != null) {
			GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, link).result().ifPresent(t -> tag.put("radar", t));
		}
	}

	private void loadLink(CompoundTag tag) {
		link = tag.contains("radar") ? GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag.get("radar")).result().orElse(null) : null;
	}
	*///?}

	//? if >=1.20.5 && <1.21.11 {
	/*@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		saveLink(tag);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		loadLink(tag);
	}
	*///?}

	//? if <1.20.5 {
	/*@Override
	protected void saveAdditional(CompoundTag tag) {
		super.saveAdditional(tag);
		saveLink(tag);
	}

	@Override
	public void load(CompoundTag tag) {
		super.load(tag);
		loadLink(tag);
	}
	*///?}
}
