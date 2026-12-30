package mira.engine.win;

import mira.engine.image.NativeImage;
import mira.engine.win.jna.BITMAPINFOHEADER;
import mira.engine.win.jna.Gdi32;
import com.sun.jna.Pointer;
import java.awt.image.BufferedImage;

/** The pixels of a picture (colours mixed with their cover already) without the empty space round it. The bitmap of Windows is only made when somebody draws the original way. */
public class WindowsNativeImage implements NativeImage {
    /** What there is to see: its corner in the whole picture, and its size. */
    public final int x, y, w, h;
    public final int[] px;
    private final int width, height;
    private Pointer handle;

    public WindowsNativeImage(BufferedImage i) {
        width = i.getWidth(); height = i.getHeight(); int[] p = i.getRGB(0, 0, width, height, null, 0, width);
        int l = width, t = height, r = -1, b = -1;
        for (int q = 0, k = 0; q < height; q++) for (int c = 0; c < width; c++, k++) if (p[k] >>> 24 == 0) p[k] = 0; else { if (c < l) l = c; if (c > r) r = c; if (q < t) t = q; b = q; }
        if (r < 0) { l = t = r = b = 0; }
        x = l; y = t; w = r - l + 1; h = b - t + 1; px = new int[w * h];
        for (int q = 0; q < h; q++) System.arraycopy(p, (y + q) * width + x, px, q * w, w);
    }

    synchronized Pointer getHandle() {
        if (handle == null) {
            BITMAPINFOHEADER d = new BITMAPINFOHEADER(); d.biSize = 40; d.biWidth = width; d.biHeight = height; d.biPlanes = 1; d.biBitCount = 32;
            handle = Gdi32.INSTANCE.CreateDIBSection(Pointer.NULL, d, Gdi32.DIB_RGB_COLORS, Pointer.NULL, Pointer.NULL, 0);
            mira.engine.win.jna.BITMAP m = new mira.engine.win.jna.BITMAP(); Gdi32.INSTANCE.GetObjectW(handle, mira.engine.Main.getInstance().getPlatform().getBitmapSize() + com.sun.jna.Native.POINTER_SIZE, m);
            m.bmBits.clear((long) width * height * 4);
            for (int q = 0; q < h; q++) m.bmBits.write(((long) (height - 1 - y - q) * width + x) * 4, px, q * w, w);
        }
        return handle;
    }
    @Override protected void finalize() throws Throwable { super.finalize(); if (handle != null) Gdi32.INSTANCE.DeleteObject(handle); }
}
