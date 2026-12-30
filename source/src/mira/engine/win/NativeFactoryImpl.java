package mira.engine.win;

import mira.engine.NativeFactory;
import mira.engine.environment.Environment;
import mira.engine.image.NativeImage;
import mira.engine.image.TranslucentWindow;

import java.awt.image.BufferedImage;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public class NativeFactoryImpl extends NativeFactory {
    private Environment environment = new WindowsEnvironment();

    @Override
    public Environment getEnvironment() {
        return environment;
    }

    @Override
    public NativeImage newNativeImage(final BufferedImage src) {
        return new WindowsNativeImage(src);
    }

    @Override
    public TranslucentWindow newTransparentWindow() {
        return new WindowsTranslucentWindow();
    }
}
