// The Minecraft version src/ is currently set up for. Switch with the "Set active project to ..." Gradle tasks
// (stonecutter group); switch back to the vcsVersion (26.3) before committing.
stonecutter active "26.3"

// Applies to every version, Fabric and NeoForge alike.
stonecutter.parameters {
	// "//? if fabric {" / "//? if neoforge {" in src/ for the loader differences.
	val loader = if (current.project.endsWith("-neoforge")) "neoforge" else "fabric"
	constants.match(loader, "fabric", "neoforge")

	// Pure renames between Minecraft versions, applied to src/ (written for the newest version) for older ones.
	replacements {
		string(current.parsed < "1.21.11") {
			replace("Identifier", "ResourceLocation")
			// Classes 1.21.11 moved into subpackages.
			replace("monster.skeleton.AbstractSkeleton", "monster.AbstractSkeleton")
			replace("projectile.arrow.AbstractArrow", "projectile.AbstractArrow")
			replace("projectile.arrow.ThrownTrident", "projectile.ThrownTrident")
			replace("projectile.hurtingprojectile.LargeFireball", "projectile.LargeFireball")
			replace("projectile.hurtingprojectile.SmallFireball", "projectile.SmallFireball")
			replace("projectile.hurtingprojectile.windcharge.BreezeWindCharge", "projectile.windcharge.BreezeWindCharge")
			replace("net.minecraft.util.Util", "net.minecraft.Util")
			// Renamed methods.
			replace(".getMinY()", ".getMinBuildHeight()")
			replace("SoundEvents.ITEM_BREAK.value()", "SoundEvents.ITEM_BREAK")
		}
	}
}
