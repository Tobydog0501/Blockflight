package net.blockflight.client.record;

//? if >=26.1 {
import net.minecraft.client.Camera;
//?}

/** The level renderer, whose list of visible chunk sections has to be another one while an extra picture is drawn ({@code LevelRendererMixin}). */
public interface SectionLists {
	/** Puts the screen's list aside. */
	//? if >=26.1 {
	void blockflight$beginExtra(Camera camera);
	//?} else {
	/*void blockflight$beginExtra();
	*///?}

	/** Puts it back. */
	void blockflight$endExtra();
}
