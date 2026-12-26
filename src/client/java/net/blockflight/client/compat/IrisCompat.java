package net.blockflight.client.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import net.blockflight.Blockflight;
import net.blockflight.platform.Platform;
import org.jspecify.annotations.Nullable;

/**
 * Shader packs (Iris) and the extra pictures of a recording. Most packs blend each picture with the ones before it, to smooth edges or to let the eyes adapt to
 * the light, so pictures of two cameras in turn would smear into each other, on the screen as well.
 *
 * <p>Iris has a "pipeline", the loaded pack with all its buffers, for each dimension. While an extra picture is drawn, that view's own one takes the place of
 * the dimension's, and the screen's is kept in Iris's list under another name. So Iris loads a view's pipeline when it's needed for the first time, and
 * throws all of them away when the pack changes. By reflection, like {@link ReplayModCompat}: a changed Iris only turns this off.
 */
public final class IrisCompat {
	/** In the versions for Minecraft 1.20.1 the ground's shaders belong to one pipeline for good: the views have to share it there. */
	//? if >=1.20.5 {
	private static final boolean LOADED = Platform.isModLoaded("iris");
	//?} else {
	/*private static final boolean LOADED = false;
	*///?}
	private static final String NAMESPACE = "blockflight";
	private static boolean failed;
	private static boolean resolved;

	private static @Nullable Method getPipelineManager;
	private static @Nullable Method getCurrentDimension;
	private static @Nullable Method isPackInUse;
	private static @Nullable Method preparePipeline;
	private static @Nullable Field pipelinesPerDimension;
	private static @Nullable Constructor<?> name;

	/** What {@link #begin} has swapped, for {@link #end}. */
	private record Swapped(Object manager, Map<Object, Object> pipelines, Object dimension, Object screens, Object views) {
	}

	private static @Nullable Swapped swapped;

	private IrisCompat() {
	}

	/** Whether this view's pipeline has yet to be loaded for a shader pack that's in use, which takes seconds. */
	public static boolean hasToLoad(String view) {
		if (!LOADED || failed) {
			return false;
		}
		try {
			resolve();
			Map<Object, Object> pipelines = pipelines(getPipelineManager.invoke(null));
			Object dimension = getCurrentDimension.invoke(null);
			return (boolean) isPackInUse.invoke(null) && pipelines.containsKey(dimension) && !pipelines.containsKey(name(view, dimension));
		} catch (Throwable t) {
			fail(t);
			return false;
		}
	}

	/** An extra picture of this view is about to be drawn. */
	public static void begin(String view) {
		if (!LOADED || failed || swapped != null) {
			return;
		}
		try {
			resolve();
			if (!(boolean) isPackInUse.invoke(null)) {
				return;
			}
			Object manager = getPipelineManager.invoke(null);
			Map<Object, Object> pipelines = pipelines(manager);
			Object dimension = getCurrentDimension.invoke(null);
			if (!pipelines.containsKey(dimension)) {
				return; // the screen has none yet: nothing to keep apart
			}
			Swapped s = new Swapped(manager, pipelines, dimension, name("screen", dimension), name(view, dimension));
			swapped = s;
			pipelines.put(s.screens, pipelines.remove(dimension));
			Object own = pipelines.remove(s.views);
			if (own != null) pipelines.put(dimension, own);
		} catch (Throwable t) {
			fail(t);
		}
	}

	/** It has been drawn: back to the screen's pipeline. */
	public static void end() {
		Swapped s = swapped;
		if (s == null) {
			return;
		}
		swapped = null;
		try {
			Object own = s.pipelines.remove(s.dimension);
			if (own != null) s.pipelines.put(s.views, own);
			Object screens = s.pipelines.remove(s.screens);
			if (screens != null) {
				s.pipelines.put(s.dimension, screens);
				preparePipeline.invoke(s.manager, s.dimension);
			}
		} catch (Throwable t) {
			fail(t);
		}
	}

	/**
	 * Other views than before have to be filmed with a pipeline of their own, because the screen shows another one now, for example. The pipelines that aren't needed
	 * any more go to them, so that nothing has to be loaded while the drone is in the air.
	 *
	 * @param left the view that the screen showed until now, if any
	 * @param needed the views that need a pipeline of their own now
	 * @param spare the other ones
	 */
	public static void shareOut(@Nullable String left, List<String> needed, List<String> spare) {
		if (!LOADED || failed || swapped != null) {
			return;
		}
		try {
			resolve();
			Object manager = getPipelineManager.invoke(null);
			Map<Object, Object> pipelines = pipelines(manager);
			Object dimension = getCurrentDimension.invoke(null);
			if (!pipelines.containsKey(dimension)) {
				return;
			}
			for (String view : needed) {
				Object own = name(view, dimension);
				if (pipelines.containsKey(own)) continue;
				Object other = null;
				for (int i = 0; other == null && i < spare.size(); i++) other = pipelines.remove(name(spare.get(i), dimension));
				if (other == null) {
					return;
				}
				if (view.equals(left)) {
					// This view keeps the one it has had on the screen, with the pictures in it, and the screen gets the other one.
					pipelines.put(own, pipelines.remove(dimension));
					pipelines.put(dimension, other);
					preparePipeline.invoke(manager, dimension);
				} else {
					pipelines.put(own, other);
				}
			}
		} catch (Throwable t) {
			fail(t);
		}
	}

	private static Object name(String view, Object dimension) throws ReflectiveOperationException {
		return name.newInstance(NAMESPACE, view + "/" + dimension);
	}

	@SuppressWarnings("unchecked")
	private static Map<Object, Object> pipelines(Object manager) throws ReflectiveOperationException {
		return (Map<Object, Object>) pipelinesPerDimension.get(manager);
	}

	private static void resolve() throws ReflectiveOperationException {
		if (resolved) {
			return;
		}
		ClassLoader cl = IrisCompat.class.getClassLoader();
		Class<?> iris = Class.forName("net.irisshaders.iris.Iris", false, cl);
		Class<?> manager = Class.forName("net.irisshaders.iris.pipeline.PipelineManager", false, cl);
		Class<?> id = Class.forName("net.irisshaders.iris.shaderpack.materialmap.NamespacedId", false, cl);
		getPipelineManager = iris.getMethod("getPipelineManager");
		getCurrentDimension = iris.getMethod("getCurrentDimension");
		isPackInUse = iris.getMethod("isPackInUseQuick");
		preparePipeline = manager.getMethod("preparePipeline", id);
		pipelinesPerDimension = manager.getDeclaredField("pipelinesPerDimension");
		pipelinesPerDimension.setAccessible(true);
		name = id.getConstructor(String.class, String.class);
		resolved = true;
	}

	private static void fail(Throwable t) {
		failed = true;
		Blockflight.LOGGER.warn("Iris isn't what Blockflight expected: with a shader pack, the views of a recording may smear into each other",
			t instanceof InvocationTargetException ? t.getCause() : t);
	}
}
