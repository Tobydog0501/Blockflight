package net.blockflight.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.blockflight.physics.Frame;

/**
 * A 3D model made by tools/gen_models.py, read from its .obj file (assets/blockflight/meshes). It has parts by name, so that some can turn or be left out.
 * Lengths are in centimetres: x to the right, y up, and a drone's nose points to -z.
 *
 * <p>Only what the generator writes is understood: every corner has a position with a shade (as a grey colour), a texture position and its face's normal.
 */
public final class ObjModel {
	/** Numbers per corner in {@link Part#corners}: x, y, z, u, v (from the top) and the shade (1 = not in a corner's shadow). */
	public static final int STRIDE = 6;

	/** Faces that are drawn together, four corners each; a triangle has its last corner twice. */
	public static final class Part {
		public static final Part EMPTY = new Part(new float[0], new float[0]);
		public final float[] corners;
		/** x, y, z per face. */
		public final float[] normals;
		/** The box around it: x, y, z from and to. */
		private final float[] bounds;

		private Part(float[] corners, float[] normals) {
			this.corners = corners;
			this.normals = normals;
			this.bounds = corners.length == 0 ? new float[6] : boundsOf(corners);
		}

		public int faces() {
			return normals.length / 3;
		}

		/** The box around it: x, y, z from and to. */
		public float[] bounds() {
			return bounds.clone();
		}

		/** The middle of that box along x (0), y (1) or z (2). */
		public float middle(int axis) {
			return (bounds[axis] + bounds[axis + 3]) / 2;
		}

		private static float[] boundsOf(float[] corners) {
			float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
			for (int i = 0; i < corners.length; i += STRIDE) {
				for (int a = 0; a < 3; a++) {
					b[a] = Math.min(b[a], corners[i + a]);
					b[a + 3] = Math.max(b[a + 3], corners[i + a]);
				}
			}
			return b;
		}
	}

	private final Map<String, Part> parts;
	private final Map<String, float[]> pivots;
	/** Its texture: textures/entity/&lt;this&gt;.png. */
	public final String texture;
	/** How many centimetres become one block for an item. */
	public final float size;

	private ObjModel(Map<String, Part> parts, Map<String, float[]> pivots, String texture, float size) {
		this.parts = parts;
		this.pivots = pivots;
		this.texture = texture;
		this.size = size;
	}

	/** The part with this name, or an empty one. */
	public Part part(String name) {
		return parts.getOrDefault(name, Part.EMPTY);
	}

	public Map<String, Part> parts() {
		return parts;
	}

	/** The point a part turns around or is put at (x, y, z). */
	public float[] pivot(String name) {
		float[] p = pivots.get(name);
		if (p == null) throw new IllegalArgumentException("no pivot " + name);
		return p;
	}

	/** The names of all models there are. */
	public static List<String> all() {
		List<String> names = new ArrayList<>();
		for (Frame f : Frame.values()) names.addAll(List.of("drone_" + f.id, "drone_" + f.id + "_far", "lipo_" + f.id));
		names.addAll(List.of("payloads", "payloads_far", "radio", "goggles", "handheld_jammer", "vtx_1w", "vtx_1g3", "fiber_spool", "spare_props", "radar_map", "handheld_radar",
			"radar_antenna", "alarm_light", "interceptor_missile", "direction_finder", "drone_crew"));
		return names;
	}

	/** Reads assets/blockflight/meshes/&lt;name&gt;.obj from the mod's own files. */
	public static ObjModel load(String name) {
		String path = "/assets/blockflight/meshes/" + name + ".obj";
		try (InputStream in = ObjModel.class.getResourceAsStream(path)) {
			if (in == null) throw new IllegalArgumentException("missing model " + path);
			return read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
		} catch (IOException e) {
			throw new UncheckedIOException(path, e);
		}
	}

	static ObjModel read(BufferedReader in) throws IOException {
		List<float[]> positions = new ArrayList<>();
		List<float[]> uvs = new ArrayList<>();
		List<float[]> normals = new ArrayList<>();
		Map<String, List<int[][]>> faces = new LinkedHashMap<>();
		Map<String, float[]> pivots = new LinkedHashMap<>();
		List<int[][]> group = new ArrayList<>();
		String texture = "";
		float size = 100;
		for (String line; (line = in.readLine()) != null; ) {
			String[] w = line.trim().split(" +");
			switch (w[0]) {
				case "v" -> positions.add(numbers(w, 1));
				case "vt" -> uvs.add(numbers(w, 1));
				case "vn" -> normals.add(numbers(w, 1));
				case "g" -> group = faces.computeIfAbsent(w[1], k -> new ArrayList<>());
				case "usemtl" -> texture = w[1];
				case "f" -> {
					int[][] corners = new int[w.length - 1][];
					for (int i = 1; i < w.length; i++) corners[i - 1] = Arrays.stream(w[i].split("/")).mapToInt(s -> Integer.parseInt(s) - 1).toArray();
					group.add(corners);
				}
				case "#" -> {
					if (w.length == 6 && w[1].equals("pivot")) pivots.put(w[2], numbers(w, 3));
					if (w.length == 3 && w[1].equals("size")) size = Float.parseFloat(w[2]);
				}
				default -> {
				}
			}
		}
		Map<String, Part> parts = new LinkedHashMap<>();
		for (Map.Entry<String, List<int[][]>> e : faces.entrySet()) {
			List<int[][]> list = e.getValue();
			float[] corners = new float[list.size() * 4 * STRIDE];
			float[] ns = new float[list.size() * 3];
			for (int f = 0; f < list.size(); f++) {
				int[][] face = list.get(f);
				System.arraycopy(normals.get(face[0][2]), 0, ns, 3 * f, 3);
				for (int k = 0; k < 4; k++) {
					int[] c = face[Math.min(k, face.length - 1)];
					float[] p = positions.get(c[0]);
					float[] uv = uvs.get(c[1]);
					int at = (4 * f + k) * STRIDE;
					System.arraycopy(p, 0, corners, at, 3);
					corners[at + 3] = uv[0];
					corners[at + 4] = 1 - uv[1];
					corners[at + 5] = p.length > 3 ? p[3] : 1;
				}
			}
			parts.put(e.getKey(), new Part(corners, ns));
		}
		return new ObjModel(parts, pivots, texture, size);
	}

	private static float[] numbers(String[] words, int from) {
		float[] out = new float[words.length - from];
		for (int i = 0; i < out.length; i++) out[i] = Float.parseFloat(words[from + i]);
		return out;
	}
}
