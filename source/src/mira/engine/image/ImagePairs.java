package mira.engine.image;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public class ImagePairs {
    private static ConcurrentHashMap<String, ImagePair> imagePairs = new ConcurrentHashMap<>();

    public static void load(final String filename, final ImagePair imagepair) {
        if (!imagePairs.containsKey(filename)) {
            imagePairs.put(filename, imagepair);
        }
    }

    public static ImagePair getImagePair(String filename) {
        if (!imagePairs.containsKey(filename)) {
            return null;
        }
        return imagePairs.get(filename);
    }

    public static boolean contains(String filename) {
        return imagePairs.containsKey(filename);
    }

    public static void drop(String start) { imagePairs.keySet().removeIf(k -> k.startsWith(start)); }

    public static void clear() {
        imagePairs.clear();
    }

    public static void removeAll(String searchTerm) {
        if (imagePairs.isEmpty()) {
            return;
        }

        // TODO Confirm that these two function identically
        // for (Enumeration<String> key = imagePairs.keys(); key.hasMoreElements(); ) {
        //     String filename = key.nextElement();
        //     if (searchTerm.equals(filename.split("/")[1])) {
        //         imagePairs.remove(filename);
        //     }
        // }
        imagePairs.keySet().removeIf(key -> searchTerm.equals(key.split("/")[1]));
    }

    public static MascotImage getImage(String filename, boolean isLookRight) {
        if (!imagePairs.containsKey(filename)) {
            return null;
        }
        return imagePairs.get(filename).getImage(isLookRight);
    }

    private static final java.util.concurrent.ThreadPoolExecutor reader = new java.util.concurrent.ThreadPoolExecutor(1, 1, 5, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<Runnable>(400),
        r -> { Thread t = new Thread(r, "Mira-Pictures"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY + 1); return t; }, new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
    static { reader.allowCoreThreadTimeOut(true); }
    /** It will be needed in a moment: read it now, so that nothing has to wait for the disk then. */
    public static void soon(final ImagePair p, final boolean right) { if (p != null && p.loaded(right) == null) reader.execute(() -> { if (p.loaded(right) == null) p.getImage(right); }); }
}
