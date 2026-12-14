package unit;

import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

import ixdar.numeric.sparse.chol.CholeskyBackend;
import ixdar.platform.Platforms;
import ixdar.platform.gl.headless.HeadlessPlatform;
import ixdar.platform.gl.lwjgl.LwjglGL;

/**
 * Before the first test class loads, installs the headless desktop platform, without an automation
 * server, and starts the native solver loading in the background as the window does.
 */
public final class SuitePlatform implements LauncherSessionListener {

    /**
     * Install the headless platform as the test run opens.
     *
     * @param session the launcher session being opened
     */
    @Override
    public void launcherSessionOpened(LauncherSession session) {
        Platforms.init(new HeadlessPlatform(), new LwjglGL());
        CholeskyBackend.preloadAsync();
    }
}
