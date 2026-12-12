package net.blockflight.video;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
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
		// Windows' BELOW_NORMAL_PRIORITY_CLASS.
		private static final int BELOW_NORMAL_PRIORITY_CLASS = 0x4000;

		// SetPriorityClass, bound here: the JNA that ships with Minecraft 1.20.1 doesn't have it in Kernel32.
		private interface PriorityApi extends StdCallLibrary {
			PriorityApi INSTANCE = Native.load("kernel32", PriorityApi.class, W32APIOptions.DEFAULT_OPTIONS);

			boolean SetPriorityClass(WinNT.HANDLE process, int priorityClass);
		}

		static void belowNormal(long pid) {
			WinNT.HANDLE h = Kernel32.INSTANCE.OpenProcess(WinNT.PROCESS_SET_INFORMATION, false, (int) pid);
			if (h == null) return;
			try {
				PriorityApi.INSTANCE.SetPriorityClass(h, BELOW_NORMAL_PRIORITY_CLASS);
			} finally {
				Kernel32.INSTANCE.CloseHandle(h);
			}
		}
	}
}
