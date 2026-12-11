package net.blockflight.compat;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Supplier;
import net.blockflight.Blockflight;
import net.blockflight.platform.Platform;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Talks to TaCZ (Timeless and Classics Zero, guns; NeoForge) by reflection, so the mod has no build dependency on it
 * and a changed TaCZ API only turns this off. Lets a mob holding a TaCZ gun (e.g. a pillager armed by an add-on) fire it
 * at a drone: TaCZ gives every {@code LivingEntity} its {@code IGunOperator} API.
 */
public final class TaczCompat {
	private static final boolean LOADED = Platform.isModLoaded("tacz");
	private static boolean failed;
	private static boolean resolved;

	private static @Nullable Method getIGunOrNull;
	private static @Nullable Method getGunId;
	private static @Nullable Method getCommonGunIndex;
	private static @Nullable Method getBulletData;
	private static @Nullable Method getSpeed;
	private static @Nullable Method getGravity;
	private static @Nullable Method getFriction;
	private static @Nullable Method fromLivingEntity;
	private static @Nullable Method draw;
	private static @Nullable Method shoot;
	private static @Nullable Method reload;
	private static @Nullable Method bolt;
	private static @Nullable Method getCacheProperty;
	private static @Nullable Method getCache;

	/** How a gun's bullets fly: speed (blocks/tick), gravity (blocks/tick²), friction (fraction of speed lost per tick). */
	public record Bullet(double speed, double gravity, double friction) {
	}

	private TaczCompat() {
	}

	/** Whether TaCZ is installed and its API could be found. */
	public static boolean available() {
		return LOADED && resolve();
	}

	/** Whether this is a TaCZ gun. */
	public static boolean isGun(ItemStack stack) {
		if (!available() || stack.isEmpty()) {
			return false;
		}
		try {
			return getIGunOrNull.invoke(null, stack) != null;
		} catch (Throwable t) {
			fail(t);
			return false;
		}
	}

	/** How the bullets of the gun in the mob's main hand fly, or null if that can't be told. */
	public static @Nullable Bullet bullet(LivingEntity mob) {
		ItemStack stack = mob.getMainHandItem();
		if (!available()) {
			return null;
		}
		try {
			Object gun = getIGunOrNull.invoke(null, stack);
			if (gun == null) {
				return null;
			}
			Object id = getGunId.invoke(gun, stack);
			Optional<?> index = (Optional<?>) getCommonGunIndex.invoke(null, id);
			if (index.isEmpty()) {
				return null;
			}
			Object data = getBulletData.invoke(index.get());
			double gravity = ((Number) getGravity.invoke(data)).doubleValue();
			double friction = ((Number) getFriction.invoke(data)).doubleValue();
			// The speed a shot really has is the gun's (attachment-modified) "ammo_speed" in blocks per second; the
			// bullet data's own speed is the fallback.
			double perSecond = ((Number) getSpeed.invoke(data)).doubleValue();
			Object cache = getCacheProperty.invoke(fromLivingEntity.invoke(null, mob));
			if (cache != null && getCache.invoke(cache, "ammo_speed") instanceof Number n && n.doubleValue() > 0) {
				perSecond = n.doubleValue();
			}
			return new Bullet(perSecond / 20.0, gravity, friction);
		} catch (Throwable t) {
			fail(t);
			return null;
		}
	}

	/** Takes the gun in the main hand out (TaCZ won't shoot one that hasn't been drawn). */
	public static void draw(LivingEntity mob) {
		call(draw, mob, (Supplier<ItemStack>) mob::getMainHandItem);
	}

	public static void reload(LivingEntity mob) {
		call(reload, mob);
	}

	/** Works the bolt of a bolt-action gun. */
	public static void bolt(LivingEntity mob) {
		call(bolt, mob);
	}

	/**
	 * Fires the gun in the main hand at this pitch and yaw (degrees, as the entity's xRot and yRot). Returns TaCZ's
	 * result ({@code SUCCESS}, {@code COOL_DOWN}, {@code NO_AMMO}, {@code NOT_DRAW}, {@code NEED_BOLT}...), or
	 * {@code UNAVAILABLE}.
	 */
	public static String shoot(LivingEntity mob, float pitch, float yaw) {
		if (!available()) {
			return "UNAVAILABLE";
		}
		try {
			Object operator = fromLivingEntity.invoke(null, mob);
			Supplier<Float> p = () -> pitch;
			Supplier<Float> y = () -> yaw;
			Object result = shoot.invoke(operator, p, y);
			return result instanceof Enum<?> e ? e.name() : String.valueOf(result);
		} catch (Throwable t) {
			fail(t);
			return "UNAVAILABLE";
		}
	}

	private static void call(@Nullable Method method, LivingEntity mob, Object... args) {
		if (!available()) {
			return;
		}
		try {
			method.invoke(fromLivingEntity.invoke(null, mob), args);
		} catch (Throwable t) {
			fail(t);
		}
	}

	private static synchronized boolean resolve() {
		if (resolved) {
			return !failed;
		}
		resolved = true;
		try {
			ClassLoader loader = TaczCompat.class.getClassLoader();
			Class<?> iGun = Class.forName("com.tacz.guns.api.item.IGun", false, loader);
			getIGunOrNull = iGun.getMethod("getIGunOrNull", ItemStack.class);
			getGunId = iGun.getMethod("getGunId", ItemStack.class);
			Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI", false, loader);
			getCommonGunIndex = single(api, "getCommonGunIndex", 1);
			Class<?> index = Class.forName("com.tacz.guns.resource.index.CommonGunIndex", false, loader);
			getBulletData = index.getMethod("getBulletData");
			Class<?> bulletData = getBulletData.getReturnType();
			getSpeed = bulletData.getMethod("getSpeed");
			getGravity = bulletData.getMethod("getGravity");
			getFriction = bulletData.getMethod("getFriction");
			Class<?> operator = Class.forName("com.tacz.guns.api.entity.IGunOperator", false, loader);
			fromLivingEntity = operator.getMethod("fromLivingEntity", LivingEntity.class);
			draw = operator.getMethod("draw", Supplier.class);
			shoot = operator.getMethod("shoot", Supplier.class, Supplier.class);
			reload = operator.getMethod("reload");
			bolt = operator.getMethod("bolt");
			getCacheProperty = operator.getMethod("getCacheProperty");
			getCache = getCacheProperty.getReturnType().getMethod("getCache", String.class);
			Blockflight.LOGGER.info("TaCZ found: mobs holding TaCZ guns shoot at drones too");
		} catch (Throwable t) {
			fail(t);
		}
		return !failed;
	}

	/** The public static method of this name with this many parameters. */
	private static Method single(Class<?> owner, String name, int params) throws NoSuchMethodException {
		for (Method m : owner.getMethods()) {
			if (m.getName().equals(name) && m.getParameterCount() == params) {
				return m;
			}
		}
		throw new NoSuchMethodException(owner.getName() + "." + name);
	}

	private static void fail(Throwable t) {
		if (!failed) {
			failed = true;
			Blockflight.LOGGER.warn("TaCZ support turned off: its API didn't work as expected", t);
		}
	}
}
