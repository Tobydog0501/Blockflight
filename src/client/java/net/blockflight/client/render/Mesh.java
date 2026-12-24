package net.blockflight.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.blockflight.Blockflight;
import net.blockflight.model.ObjModel;
//? if >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix3fc;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** A model from assets/blockflight/meshes ({@link ObjModel}) with its texture, and how to draw its parts on every version. */
public final class Mesh {
	public static final int FULL_BRIGHT = 0xF000F0;
	private static final Map<String, Mesh> LOADED = new ConcurrentHashMap<>();

	public final ObjModel model;
	public final Identifier texture;

	private Mesh(ObjModel model) {
		this.model = model;
		this.texture = texture(model.texture);
	}

	/** The model with this name, read the first time it's asked for. */
	public static Mesh get(String name) {
		return LOADED.computeIfAbsent(name, n -> new Mesh(ObjModel.load(n)));
	}

	/** Reads all models in the background while the game starts. Else it would stand still for a moment when the first drone comes into sight. */
	public static void preload() {
		Thread reader = new Thread(() -> ObjModel.all().forEach(Mesh::get), "Blockflight models");
		reader.setDaemon(true);
		reader.start();
	}

	public static Identifier texture(String name) {
		return Blockflight.id("textures/entity/" + name + ".png");
	}

	// ------------------------------------------------------------------ where to

	/** Draws something into Minecraft's buffer for a kind of surface, now or later in the frame. */
	public interface Sink {
		void draw(PoseStack pose, RenderType type, Painter painter);
	}

	public interface Painter {
		void paint(PoseStack.Pose pose, VertexConsumer out);
	}

	//? if >=1.21.11 {
	public static Sink sink(SubmitNodeCollector collector) {
		return (pose, type, painter) -> collector.submitCustomGeometry(pose, type, painter::paint);
	}
	//?} else {
	/*public static Sink sink(MultiBufferSource buffers) {
		return (pose, type, painter) -> painter.paint(pose.last(), buffers.getBuffer(type));
	}
	*///?}

	public static RenderType solid(Identifier texture) {
		//? if >=1.21.11 {
		return RenderTypes.entitySolid(texture);
		//?} else {
		/*return RenderType.entitySolid(texture);
		*///?}
	}

	/** See-through, seen from both sides, and without hiding what's behind it. */
	public static RenderType seeThrough(Identifier texture) {
		//? if >=26.1 {
		return RenderTypes.entityTranslucent(texture, false);
		//?} elif >=1.21.11 {
		/*return RenderTypes.entityNoOutline(texture);
		*///?} else {
		/*return RenderType.entityNoOutline(texture);
		*///?}
	}

	// ------------------------------------------------------------------ drawing

	/** Where a part is and how it's turned. The methods return new ones. */
	public record At(Matrix4f pose, Matrix3f normal, boolean mirrored) {
		public static At of(PoseStack.Pose pose) {
			return new At(new Matrix4f(pose.pose()), new Matrix3f(pose.normal()), false);
		}

		public At move(float x, float y, float z) {
			return new At(new Matrix4f(pose).translate(x, y, z), normal, mirrored);
		}

		public At move(float[] to) {
			return move(to[0], to[1], to[2]);
		}

		public At turnX(float radians) {
			return new At(new Matrix4f(pose).rotateX(radians), new Matrix3f(normal).rotateX(radians), mirrored);
		}

		public At turnY(float radians) {
			return new At(new Matrix4f(pose).rotateY(radians), new Matrix3f(normal).rotateY(radians), mirrored);
		}

		public At scale(float k) {
			return new At(new Matrix4f(pose).scale(k), normal, mirrored);
		}

		/** Longer upwards and downwards by this factor. */
		public At stretch(float k) {
			return new At(new Matrix4f(pose).scale(1, k, 1), new Matrix3f(normal).scale(1, 1 / k, 1), mirrored);
		}

		/** Left and right swapped. */
		public At mirror() {
			return new At(new Matrix4f(pose).scale(-1, 1, 1), new Matrix3f(normal).scale(-1, 1, 1), !mirrored);
		}
	}

	/** Draws a part. {@code color}: for all of it instead of its own shades, 0 for those. */
	public static void draw(ObjModel.Part part, At at, VertexConsumer out, int light, int overlay, int color) {
		Matrix4fc m = at.pose;
		Matrix3fc n = at.normal;
		float[] c = part.corners;
		float[] ns = part.normals;
		for (int f = 0; f < part.faces(); f++) {
			float nx = ns[3 * f];
			float ny = ns[3 * f + 1];
			float nz = ns[3 * f + 2];
			float x1 = n.m00() * nx + n.m10() * ny + n.m20() * nz;
			float y1 = n.m01() * nx + n.m11() * ny + n.m21() * nz;
			float z1 = n.m02() * nx + n.m12() * ny + n.m22() * nz;
			float k1 = 1 / Math.max(1e-6F, (float) Math.sqrt(x1 * x1 + y1 * y1 + z1 * z1));
			for (int k = 0; k < 4; k++) {
				int i = (4 * f + (at.mirrored ? 3 - k : k)) * ObjModel.STRIDE;
				float x = c[i];
				float y = c[i + 1];
				float z = c[i + 2];
				int shade = (int) (c[i + 5] * 255);
				corner(out, m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
					m.m02() * x + m.m12() * y + m.m22() * z + m.m32(), color != 0 ? color : 0xFF000000 | shade << 16 | shade << 8 | shade, c[i + 3], c[i + 4],
					overlay, light, x1 * k1, y1 * k1, z1 * k1);
			}
		}
	}

	/** One corner, already where it belongs. */
	static void corner(VertexConsumer out, float x, float y, float z, int argb, float u, float v, int overlay, int light, float nx, float ny, float nz) {
		//? if >=1.21 {
		out.addVertex(x, y, z, argb, u, v, overlay, light, nx, ny, nz);
		//?} else {
		/*out.vertex(x, y, z, (argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, (argb >>> 24) / 255F, u, v, overlay, light, nx, ny, nz);
		*///?}
	}
}
