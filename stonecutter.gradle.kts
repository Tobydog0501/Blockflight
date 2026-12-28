// The Minecraft version src/ is currently set up for. Switch with the "Set active project to ..." Gradle tasks
// (stonecutter group); switch back to the vcsVersion (26.3) before committing.
stonecutter active "26.3"

// Applies to every version, on every loader.
stonecutter.parameters {
	// "//? if fabric {" / "//? if neoforge {" / "//? if forge {" in src/ for the loader differences.
	val loader = when {
		current.project.endsWith("-neoforge") -> "neoforge"
		current.project.endsWith("-forge") -> "forge"
		else -> "fabric"
	}
	constants.match(loader, "fabric", "neoforge", "forge")

	// Pure renames between Minecraft versions, applied to src/ (written for the newest version) for older ones.
	replacements {
		string(current.parsed < "26.1") {
			// The list of all entity types moved out of the class of one. (Replacements work both ways: only whole names are safe.)
			replace("net.minecraft.world.entity.EntityTypes.PILLAGER", "net.minecraft.world.entity.EntityType.PILLAGER")
		}
		string(current.parsed < "1.21.11") {
			replace("Identifier", "ResourceLocation")
			// Classes 1.21.11 moved into subpackages.
			replace("monster.skeleton.AbstractSkeleton", "monster.AbstractSkeleton")
			replace("minecraft.world.entity.monster.illager.Pillager", "minecraft.world.entity.monster.Pillager")
			replace("minecraft.world.entity.npc.villager.Villager", "minecraft.world.entity.npc.Villager")
			replace("projectile.arrow.AbstractArrow", "projectile.AbstractArrow")
			replace("projectile.arrow.ThrownTrident", "projectile.ThrownTrident")
			replace("projectile.hurtingprojectile.LargeFireball", "projectile.LargeFireball")
			replace("projectile.hurtingprojectile.SmallFireball", "projectile.SmallFireball")
			replace("projectile.hurtingprojectile.windcharge.BreezeWindCharge", "projectile.windcharge.BreezeWindCharge")
			replace("projectile.throwableitemprojectile.ThrowableItemProjectile", "projectile.ThrowableItemProjectile")
			replace("net.minecraft.util.Util", "net.minecraft.Util")
			// Renamed methods.
			replace(".getMinY()", ".getMinBuildHeight()")
			replace("SoundEvents.ITEM_BREAK.value()", "SoundEvents.ITEM_BREAK")
		}
		// Models took the tint as four floats before 1.21.
		string(current.parsed < "1.21") {
			replace("OverlayTexture.NO_OVERLAY, -1)", "OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F)")
		}
		string(current.parsed < "1.20.2") {
			// What's drawn at once used to be called a chunk, not a section.
			replace("SectionRenderDispatcher", "ChunkRenderDispatcher")
			replace("RenderSection", "RenderChunk")
			// Mouse wheel events got a horizontal delta.
			replace("mouseScrolled(double x, double y, double scrollX, double scrollY)", "mouseScrolled(double x, double y, double scrollY)")
			replace("super.mouseScrolled(x, y, scrollX, scrollY)", "super.mouseScrolled(x, y, scrollY)")
		}
		// 1.20.1 has no StreamCodec / CustomPacketPayload (1.20.5): stand-ins in net.blockflight.legacy.
		string(current.parsed < "1.20.5") {
			replace("net.minecraft.network.codec.StreamCodec", "net.blockflight.legacy.StreamCodec")
			replace("net.minecraft.network.protocol.common.custom.CustomPacketPayload", "net.blockflight.legacy.CustomPacketPayload")
			replace("RegistryFriendlyByteBuf", "FriendlyByteBuf")
			// Item.appendHoverText took the level instead of a TooltipContext (the mod never reads it).
			replace("TooltipContext context", "net.minecraft.world.level.Level context")
			// The armor sounds became holders in 1.20.5.
			replace("SoundEvents.ARMOR_EQUIP_GENERIC.value()", "SoundEvents.ARMOR_EQUIP_GENERIC")
			replace("SoundEvents.ARMOR_EQUIP_IRON.value()", "SoundEvents.ARMOR_EQUIP_IRON")
			replace("SoundEvents.ARMOR_EQUIP_LEATHER.value()", "SoundEvents.ARMOR_EQUIP_LEATHER")
			replace("SoundEvents.ARMOR_EQUIP_CHAIN.value()", "SoundEvents.ARMOR_EQUIP_CHAIN")
			replace("SoundEvents.GENERIC_EXPLODE.value()", "SoundEvents.GENERIC_EXPLODE")
		}
	}
}
