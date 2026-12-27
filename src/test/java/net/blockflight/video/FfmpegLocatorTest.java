package net.blockflight.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The path to ffmpeg that players can type in K > Recording. */
class FfmpegLocatorTest {
	@Test
	void theTypedPathComesFirst(@TempDir Path dir) throws java.io.IOException {
		Path program = Files.createFile(dir.resolve("my ffmpeg"));
		assertEquals(program.toString(), FfmpegLocator.candidates(" " + program + " ").get(0));
		assertEquals(program.toString(), FfmpegLocator.candidates("\"" + program + "\"").get(0), "as Windows copies it");
		List<String> inFolder = FfmpegLocator.candidates(dir.toString());
		assertTrue(inFolder.get(0).startsWith(dir.toString()) && inFolder.get(0).contains("ffmpeg"), inFolder.get(0));
		assertTrue(inFolder.get(1).contains("bin"), inFolder.get(1));
	}

	@Test
	void anImpossiblePathIsJustNotFound() {
		// (On Windows quotes, * and ? are enough. On Linux only this one is.)
		assertEquals("ffmpeg", FfmpegLocator.candidates("C:\\ffm\0peg").get(0));
		assertEquals("ffmpeg", FfmpegLocator.candidates("").get(0));
		assertEquals("ffmpeg", FfmpegLocator.candidates(null).get(0));
	}
}
