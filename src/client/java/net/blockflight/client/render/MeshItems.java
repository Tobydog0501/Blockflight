package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
//? if >=1.21.11 {
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Consumer;
//?}
import net.blockflight.Blockflight;
import net.blockflight.item.DroneItem;
import net.blockflight.item.DummyPayloadItem;
import net.blockflight.item.WarheadItem;
import net.blockflight.model.ObjModel;
import net.blockflight.payload.DummyPayload;
import net.blockflight.payload.Warhead;
//? if <1.21.11 {
/*import net.blockflight.registry.ModItems;
*///?}
//? if >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.registries.BuiltInRegistries;
*///?}
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.11 {
import org.joml.Vector3f;
import org.joml.Vector3fc;
//?}
import org.jspecify.annotations.Nullable;

/**
 * Draws items as their 3D models in the hand, on the ground, in item frames and on a head. In a slot they're a picture of it, as small things would flicker there.
 * Which model an item has, and how it's held, is in its item model files (tools/gen_data.py).
 */
public final class MeshItems {
	/** The "type" of these models in the item model files (1.21.4 and newer). */
	public static final Identifier ID = Blockflight.id("mesh");
	/** The part drawn unless the item model file says another, and what shines on it. */
	private static final String ITEM = "item";
	private static final String GLOW = "glow";
	/** Goggles on a head: this part is made around the head's middle. */
	private static final String WORN = "worn";

	private MeshItems() {
	}

	/** What the model needs to know about the item: a {@link DroneLook}, or for warheads which one and its size; null for everything else. */
	private static @Nullable Object look(ItemStack stack) {
		if (stack.getItem() instanceof DroneItem) return DroneLook.of(stack);
		int sand = DummyPayloadItem.sand(stack);
		if (sand > 0) return new WarheadLook(DroneLook.DUMMY, DroneLook.payloadScale(DummyPayload.grams(sand)));
		Warhead w = WarheadItem.of(stack);
		return w == null ? null : new WarheadLook(DroneLook.part(w.type(), w.isCreative()), DroneLook.payloadScale(w.grams()));
	}

	private record WarheadLook(String part, float scale) {
	}

	/** Draws the item into the block from 0 to 1 that item models live in. */
	private static void draw(String mesh, String part, @Nullable Object look, PoseStack pose, Mesh.Sink sink, int light, int overlay) {
		pose.pushPose();
		pose.translate(0.5F, 0.5F, 0.5F);
		if (look instanceof DroneLook drone) {
			DroneMesh m = DroneMesh.of(drone.frame, false);
			float k = 1 / m.width();
			pose.scale(k, k, k);
			m.draw(drone, pose, sink, light, overlay);
		} else {
			Mesh m = Mesh.get(mesh);
			String name = look instanceof WarheadLook w ? w.part : part;
			ObjModel.Part shape = m.model.part(name);
			float k = (look instanceof WarheadLook w ? w.scale : 1) / m.model.size;
			pose.scale(k, k, k);
			if (!name.equals(WORN)) pose.translate(-shape.middle(0), -shape.middle(1), -shape.middle(2));
			sink.draw(pose, Mesh.solid(m.texture), (p, out) -> {
				Mesh.At at = Mesh.At.of(p);
				Mesh.draw(shape, at, out, light, overlay, 0);
				if (name.equals(ITEM)) Mesh.draw(m.model.part(GLOW), at, out, Mesh.FULL_BRIGHT, overlay, 0);
			});
		}
		pose.popPose();
	}

	//? if >=1.21.11 {
	/** {"type": "blockflight:mesh", "mesh": "radio"} in an item model file, with a "part" if it isn't the usual one. */
	//? if >=26.1 {
	public record Unbaked(String mesh, String part) implements SpecialModelRenderer.Unbaked<Object> {
	//?} else {
	/*public record Unbaked(String mesh, String part) implements SpecialModelRenderer.Unbaked {
	*///?}
		public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("mesh").forGetter(Unbaked::mesh),
			Codec.STRING.optionalFieldOf("part", ITEM).forGetter(Unbaked::part)
		).apply(i, Unbaked::new));

		@Override
		public SpecialModelRenderer<Object> bake(SpecialModelRenderer.BakingContext context) {
			return new Renderer(mesh, part);
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}

	private record Renderer(String mesh, String part) implements SpecialModelRenderer<Object> {
		@Override
		public @Nullable Object extractArgument(ItemStack stack) {
			return look(stack);
		}

		@Override
		//? if >=26.1 {
		public void submit(@Nullable Object look, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
		//?} else {
		/*public void submit(@Nullable Object look, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector collector, int light, int overlay,
			boolean foil, int outline) {
		*///?}
			draw(mesh, part, look, pose, Mesh.sink(collector), light, overlay);
		}

		/** The corners of the box around it: an item on the ground lies on its lowest point. */
		@Override
		public void getExtents(Consumer<Vector3fc> output) {
			ObjModel m = Mesh.get(mesh).model;
			float[] b;
			if (m.parts().containsKey("frame")) {
				// A drone, which stands on its legs. The props reach furthest out.
				b = new float[] {-m.size / 2, m.part("feet").bounds()[1], -m.size / 2, m.size / 2, m.part("frame").bounds()[4], m.size / 2};
			} else {
				ObjModel.Part shape = m.part(part.equals(ITEM) && m.part(ITEM).faces() == 0 ? "he" : part);
				b = shape.bounds();
				for (int a = 0; a < 6 && !part.equals(WORN); a++) b[a] -= shape.middle(a % 3);
			}
			for (int c = 0; c < 8; c++) {
				output.accept(new Vector3f(b[(c & 1) * 3], b[1 + (c >> 1 & 1) * 3], b[2 + (c >> 2) * 3]).div(m.size).add(0.5F, 0.5F, 0.5F));
			}
		}
	}
	//?} else {
	/*// Before 1.21.4: one renderer for all of them, which Minecraft asks when an item's model is "builtin/entity". The model has the item's name, or the
	// one that names() gives.
	public static final class Renderer extends BlockEntityWithoutLevelRenderer {
		public Renderer() {
			super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
		}

		@Override
		public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
			String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			String part = item.equals("payload_dropper") ? "dropper" : item.equals("scout_component") ? "scout" : context == ItemDisplayContext.HEAD && item.equals("goggles") ? WORN : ITEM;
			draw(mesh(item), part, look(stack), pose, Mesh.sink(buffers), light, overlay);
		}
	}

	// Lets the Handheld Jammer's model file ask whether it's being used, as it's aimed then (the build scripts write what it does with that).
	public static void registerProperties() {
		ItemProperties.register(ModItems.HANDHELD_JAMMER, Blockflight.id("using"),
			(stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1 : 0);
	}

	// The model of an item, where it isn't called the same (tools/gen_data.py has the same list for the newer versions).
	private static String mesh(String item) {
		if (item.startsWith("lipo_battery")) return item.equals("lipo_battery") ? "lipo_5in" : item.replace("lipo_battery", "lipo");
		if (item.endsWith("_warhead") || item.equals("payload_dropper") || item.equals("dummy_payload") || item.equals("scout_component")) return "payloads";
		return item; // drones bring their own
	}
	*///?}
}
