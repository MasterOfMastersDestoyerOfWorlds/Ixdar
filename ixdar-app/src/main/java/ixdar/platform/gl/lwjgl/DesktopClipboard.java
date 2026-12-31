package ixdar.platform.gl.lwjgl;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.lwjgl.system.Platform;

import ixdar.graphics.image.PixelImage;
import ixdar.platform.Platforms;

/**
 * The picture clipboard of the desktop JVM, one backend per operating system as the solvers have:
 * Windows through user32 ({@link Win32Clipboard}), macOS through {@code osascript} as PNG data,
 * Linux through {@code wl-copy} under Wayland or {@code xclip} under X11.
 */
public final class DesktopClipboard {

    public static final long TOOL_SECONDS = 5;

    public static final String PNG_MIME = "image/png";

    private DesktopClipboard() {
    }

    /**
     * Replace the clipboard's contents with a picture through this operating system's backend.
     * The Linux tools stay behind serving the selection, so their output is discarded, not read.
     *
     * @param image the picture, rows from the top
     * @param png   the same picture encoded as a PNG file
     * @return why the picture is not on the clipboard, or empty when it is
     */
    public static String copy(PixelImage image, byte[] png) {
        Platform system = Platform.get();
        if (system == Platform.WINDOWS) {
            return Win32Clipboard.copy(image, png);
        }
        try {
            Path staged = system == Platform.MACOSX ? Platforms.files().local().createTempFile("ixdar-view", ".png") : null;
            List<String> command;
            if (staged != null) {
                Platforms.files().local().deleteOnExit(staged);
                Platforms.files().local().write(staged, png);
                command = List.of("osascript", "-e", "set the clipboard to (read (POSIX file \""
                        + staged + "\") as «class PNGf»)");
            } else if (System.getenv("WAYLAND_DISPLAY") != null) {
                command = List.of("wl-copy", "--type", PNG_MIME);
            } else {
                command = List.of("xclip", "-selection", "clipboard", "-t", PNG_MIME, "-i");
            }
            Process tool = new ProcessBuilder(command).redirectOutput(Redirect.DISCARD)
                    .redirectError(Redirect.DISCARD).start();
            try (OutputStream input = tool.getOutputStream()) {
                if (staged == null) {
                    input.write(png);
                }
            }
            if (!tool.waitFor(TOOL_SECONDS, TimeUnit.SECONDS)) {
                tool.destroyForcibly();
                return command.get(0) + " did not finish in " + TOOL_SECONDS + " s";
            }
            if (staged != null) {
                Platforms.files().local().deleteIfExists(staged);
            }
            return tool.exitValue() == 0 ? "" : command.get(0) + " exited with " + tool.exitValue();
        } catch (IOException failure) {
            return "no clipboard tool on " + system.getName() + ": " + failure.getMessage();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "interrupted while the clipboard tool ran";
        }
    }
}
