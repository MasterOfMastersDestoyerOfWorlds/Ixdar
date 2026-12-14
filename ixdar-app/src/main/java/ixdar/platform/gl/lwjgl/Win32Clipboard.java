package ixdar.platform.gl.lwjgl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;

import ixdar.graphics.image.PixelImage;

/**
 * Puts a picture on the Windows clipboard, as a device-independent bitmap every program pastes and
 * as the PNG bytes browsers and chat programs prefer, calling user32 and kernel32 through LWJGL.
 */
public final class Win32Clipboard {

    public static final int DEVICE_INDEPENDENT_BITMAP_FORMAT = 8;

    public static final int MOVEABLE_GLOBAL_MEMORY = 2;

    public static final int BITMAP_HEADER_BYTES = 40;

    public static final short BITS_PER_PIXEL = 32;

    public static final int BYTES_PER_PIXEL = 4;

    public static final int OPAQUE_ALPHA = 0xFF000000;

    public static final String PNG_FORMAT_NAME = "PNG";

    public static final String LWJGL_MODULE = "org.lwjgl";

    private Win32Clipboard() {
    }

    /**
     * Replace the clipboard's contents with a picture, owned by the window whose GL context is
     * current on this thread; Windows only, chosen by {@link DesktopClipboard}.
     *
     * @param image the picture, rows from the top
     * @param png   the same picture encoded as a PNG file
     * @return why the picture is not on the clipboard, or empty when it is
     */
    public static String copy(PixelImage image, byte[] png) {
        long window = GLFWNativeWin32.glfwGetWin32Window(GLFW.glfwGetCurrentContext());
        ByteBuffer bitmap = ByteBuffer.allocate(BITMAP_HEADER_BYTES
                + image.width * image.height * BYTES_PER_PIXEL).order(ByteOrder.LITTLE_ENDIAN);
        bitmap.putInt(BITMAP_HEADER_BYTES).putInt(image.width).putInt(image.height)
                .putShort((short) 1).putShort(BITS_PER_PIXEL).putInt(0)
                .putInt(image.width * image.height * BYTES_PER_PIXEL).putInt(0).putInt(0).putInt(0)
                .putInt(0);
        for (int y = image.height - 1; y >= 0; y--) {
            for (int x = 0; x < image.width; x++) {
                bitmap.putInt(image.get(x, y) | OPAQUE_ALPHA);
            }
        }
        try (SharedLibrary user32 = Library.loadNative(Win32Clipboard.class, LWJGL_MODULE, "user32");
                SharedLibrary kernel32 = Library.loadNative(Win32Clipboard.class, LWJGL_MODULE, "kernel32");
                MemoryStack stack = MemoryStack.stackPush()) {
            int pngFormat = JNI.invokePI(MemoryUtil.memAddress(stack.UTF16(PNG_FORMAT_NAME)),
                    user32.getFunctionAddress("RegisterClipboardFormatW"));
            if (JNI.invokePI(window, user32.getFunctionAddress("OpenClipboard")) == 0) {
                return "another program holds the clipboard";
            }
            try {
                JNI.invokeI(user32.getFunctionAddress("EmptyClipboard"));
                int[] formats = { DEVICE_INDEPENDENT_BITMAP_FORMAT, pngFormat };
                byte[][] payloads = { bitmap.array(), png };
                for (int slot = 0; slot < formats.length; slot++) {
                    byte[] payload = payloads[slot];
                    long memory = JNI.invokePP(MOVEABLE_GLOBAL_MEMORY, (long) payload.length,
                            kernel32.getFunctionAddress("GlobalAlloc"));
                    long pointer = memory == 0 ? 0
                            : JNI.invokePP(memory, kernel32.getFunctionAddress("GlobalLock"));
                    if (pointer == 0) {
                        return "Windows gave no memory for " + payload.length + " clipboard bytes";
                    }
                    MemoryUtil.memByteBuffer(pointer, payload.length).put(payload);
                    JNI.invokePI(memory, kernel32.getFunctionAddress("GlobalUnlock"));
                    if (JNI.invokePP(formats[slot], memory, user32.getFunctionAddress("SetClipboardData")) == 0) {
                        JNI.invokePP(memory, kernel32.getFunctionAddress("GlobalFree"));
                        return "Windows refused clipboard format " + formats[slot];
                    }
                }
                return "";
            } finally {
                JNI.invokeI(user32.getFunctionAddress("CloseClipboard"));
            }
        }
    }
}
