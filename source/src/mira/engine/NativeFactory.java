package mira.engine;

import mira.engine.environment.Environment;
import mira.engine.image.NativeImage;
import mira.engine.image.TranslucentWindow;

import java.awt.image.BufferedImage;

public abstract class NativeFactory {
    private static NativeFactory instance;

    static {
        resetInstance();
    }

    public static NativeFactory getInstance() {
        return instance;
    }

    public static void resetInstance() { instance = new mira.engine.win.NativeFactoryImpl(); }

    public abstract Environment getEnvironment();

    public abstract NativeImage newNativeImage(BufferedImage src);

    public abstract TranslucentWindow newTransparentWindow();
}
