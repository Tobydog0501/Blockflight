package net.blockflight.video;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.blockflight.Blockflight;

/**
 * Lowers the CPU priority of a helper process (the ffmpeg encoder) so it yields to the game. Best effort:
 * failures are logged at debug level and ignored. Uses JNA, which ships with Minecraft, on Windows and
 * {@code renice} elsewhere.
 */
final class ProcessPriority {
	private ProcessPriority() {
	}

	static void lower(Process process) {
		try {
			if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
				Windows.belowNormal(process.pid());
			} else {
				Process p = new ProcessBuilder("renice", "-n", "10", "-p", Long.toString(process.pid()))
					.redirectErrorStream(true)
					.redirectOutput(ProcessBuilder.Redirect.DISCARD)
					.start();
				if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly();
			}
		} catch (Throwable t) {
			Blockflight.LOGGER.debug("FPV recorder: could not lower the encoder's priority", t);
		}
	}

	/** Separate class so a missing JNA only fails here (caught above), not when loading {@link ProcessPriority}. */
	private static final class Windows {
		static void belowNormal(long pid) {
			WinNT.HANDLE h = Kernel32.INSTANCE.OpenProcess(WinNT.PROCESS_SET_INFORMATION, false, (int) pid);
			if (h == null) return;
			try {
				Kernel32.INSTANCE.SetPriorityClass(h, Kernel32.BELOW_NORMAL_PRIORITY_CLASS);
			} finally {
				Kernel32.INSTANCE.CloseHandle(h);
			}
		}
	}
}
