package net.blockflight.legacy;

//? if <1.20.5 {
/*import java.util.function.BiConsumer;
import java.util.function.Function;

// Before 1.20.5: stands in for Minecraft's StreamCodec (stonecutter.gradle.kts points the import here), with the two
// factories ModPayloads uses.
public interface StreamCodec<B, V> {
	V decode(B buf);

	void encode(B buf, V value);

	static <B, V> StreamCodec<B, V> of(BiConsumer<B, V> encoder, Function<B, V> decoder) {
		return new StreamCodec<>() {
			@Override
			public V decode(B buf) {
				return decoder.apply(buf);
			}

			@Override
			public void encode(B buf, V value) {
				encoder.accept(buf, value);
			}
		};
	}

	static <B, V> StreamCodec<B, V> unit(V value) {
		return of((buf, v) -> {
		}, buf -> value);
	}
}
*///?}
