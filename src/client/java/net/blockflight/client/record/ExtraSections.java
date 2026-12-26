package net.blockflight.client.record;

import java.util.ArrayList;
import java.util.List;
//? if <26.1 {
/*import net.blockflight.client.mixin.ViewAreaAccessor;
*///?}
import net.blockflight.platform.Platform;
import net.blockflight.video.SectionWalk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Which chunk sections the camera of an extra picture sees. Minecraft's own list is for the screen's camera, see {@link SectionWalk}. */
public final class ExtraSections implements SectionWalk.World<SectionRenderDispatcher.RenderSection> {
	/** Sodium and its forks draw the ground instead of Minecraft, and work out what's visible for every picture by themselves. */
	public static final boolean OTHER_RENDERER = Platform.isModLoaded("sodium") || Platform.isModLoaded("embeddium") || Platform.isModLoaded("rubidium");
	private static final Direction[] SIDES = Direction.values();

	private final SectionWalk<SectionRenderDispatcher.RenderSection> walk = new SectionWalk<>();
	private final List<SectionRenderDispatcher.RenderSection> found = new ArrayList<>();
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private @Nullable ViewArea area;
	private @Nullable Frustum frustum;
	private int cameraX;
	private int cameraZ;
	private int radius;

	/**
	 * The sections with anything in them in the picture of this camera, the nearest first. The ones that Minecraft hasn't got ready yet too: it only sees to those on
	 * the list. Valid until the next call.
	 */
	public List<SectionRenderDispatcher.RenderSection> find(ViewArea area, Vec3 camera, Frustum frustum) {
		Minecraft mc = Minecraft.getInstance();
		this.area = area;
		this.frustum = frustum;
		cameraX = SectionPos.posToSectionCoord(camera.x);
		cameraZ = SectionPos.posToSectionCoord(camera.z);
		radius = mc.options.getEffectiveRenderDistance();
		//? if >=1.21.11 {
		int minY = mc.level.getMinSectionY();
		int maxY = mc.level.getMaxSectionY();
		//?} else {
		/*int minY = mc.level.getMinSection();
		int maxY = mc.level.getMaxSection() - 1;
		*///?}
		found.clear();
		walk.find(this, cameraX, SectionPos.posToSectionCoord(camera.y), cameraZ, radius, minY, maxY, found);
		// Minecraft may still have the blocks that were there: when the last one in a section goes, it just takes the section off its list.
		found.removeIf(ExtraSections::empty);
		this.area = null;
		this.frustum = null;
		return found;
	}

	@Override
	public SectionRenderDispatcher.@Nullable RenderSection section(int x, int y, int z) {
		pos.set(SectionPos.sectionToBlockCoord(x), SectionPos.sectionToBlockCoord(y), SectionPos.sectionToBlockCoord(z));
		//? if >=26.1 {
		SectionRenderDispatcher.RenderSection section = area.getRenderSectionAt(pos);
		//?} else {
		/*SectionRenderDispatcher.RenderSection section = ((ViewAreaAccessor) area).blockflight$sectionAt(pos);
		*///?}
		// (Outside of the loaded area it's another one's place.)
		return section != null && origin(section).equals(pos) ? section : null;
	}

	//? if <1.20.5 {
	/*// Minecraft 1.20.1 lists them wrapped in a class that only the level renderer can see.
	private static java.lang.reflect.@Nullable Constructor<?> wrapper;

	public static Object wrapped(SectionRenderDispatcher.RenderSection section) {
		try {
			if (wrapper == null) {
				wrapper = Class.forName("net.minecraft.client.renderer.LevelRenderer$RenderChunkInfo")
					.getDeclaredConstructor(SectionRenderDispatcher.RenderSection.class, Direction.class, int.class);
				wrapper.setAccessible(true);
			}
			return wrapper.newInstance(section, null, 0);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("could not list a chunk section", e);
		}
	}

	*///?}
	private static BlockPos origin(SectionRenderDispatcher.RenderSection section) {
		//? if >=1.21.11 {
		return section.getRenderOrigin();
		//?} else {
		/*return section.getOrigin();
		*///?}
	}

	/** Whether there's no block (any more) in this section of the world. */
	private static boolean empty(SectionRenderDispatcher.RenderSection section) {
		BlockPos o = origin(section);
		LevelChunk chunk = Minecraft.getInstance().level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(o.getX()), SectionPos.blockToSectionCoord(o.getZ()));
		return chunk != null && chunk.getSection(chunk.getSectionIndex(o.getY())).hasOnlyAir();
	}

	@Override
	public boolean seeThrough(SectionRenderDispatcher.RenderSection section, int from, int to) {
		//? if >=1.21.11 {
		return section.getSectionMesh().facesCanSeeEachother(SIDES[from], SIDES[to]) || empty(section);
		//?} elif >=1.20.5 {
		/*return section.getCompiled().facesCanSeeEachother(SIDES[from], SIDES[to]) || empty(section);
		*///?} else {
		/*return section.getCompiledChunk().facesCanSeeEachother(SIDES[from], SIDES[to]) || empty(section);
		*///?}
	}

	@Override
	public boolean inPicture(SectionRenderDispatcher.RenderSection section) {
		BlockPos o = origin(section);
		// No farther than the fog.
		int dx = Math.max(0, Math.abs(SectionPos.blockToSectionCoord(o.getX()) - cameraX) - 1);
		int dz = Math.max(0, Math.abs(SectionPos.blockToSectionCoord(o.getZ()) - cameraZ) - 1);
		return dx * dx + dz * dz < radius * radius && frustum.isVisible(section.getBoundingBox());
	}
}
