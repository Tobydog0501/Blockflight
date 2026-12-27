package net.blockflight.client.screen;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/** One row in a settings list. */
public sealed interface Setting {
	String label();

	record Header(String label) implements Setting {
	}

	record Number(String label, DoubleSupplier get, DoubleConsumer set, double min, double max, double step, String format, String tooltip)
		implements Setting {
		public Number(String label, DoubleSupplier get, DoubleConsumer set, double min, double max, double step, String format) {
			this(label, get, set, min, max, step, format, "");
		}
	}

	record Toggle(String label, BooleanSupplier get, Consumer<Boolean> set, String tooltip) implements Setting {
		public Toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
			this(label, get, set, "");
		}
	}

	/** A line of text to type in, with {@code hint} in it while it's empty. */
	record Text(String label, Supplier<String> get, Consumer<String> set, String hint, String tooltip) implements Setting {
	}

	/** A read-only row: label on the left, value on the right. */
	record Info(String label, String value) implements Setting {
	}

	/** A plain button (e.g. "Edit layout..."). */
	record Button(String label, Runnable onPress) implements Setting {
	}

	record Choice<T>(String label, List<T> values, Supplier<T> get, Consumer<T> set, Function<T, String> name, boolean rebuild,
		String tooltip) implements Setting {
		public Choice(String label, List<T> values, Supplier<T> get, Consumer<T> set, Function<T, String> name, boolean rebuild) {
			this(label, values, get, set, name, rebuild, "");
		}
	}
}
