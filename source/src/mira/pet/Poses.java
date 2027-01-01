package mira.pet;

import mira.engine.animation.Animation;
import mira.engine.animation.Pose;
import mira.engine.image.ImagePairLoader;
import mira.engine.image.ImagePairs;
import java.awt.Point;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** The clips she only needs in advanced mode (img/Mira/adv, _work/advclips.py draws them): read when she shows the first of them, gone when the mode ends. */
public final class Poses {
    private Poses() {}
    /** In the order of clips.tsv. */
    static final int TAP = 100, TYPE = 101, PULL = 102, HANG = 103, PUSH = 104, LUG = 105, POINT = 106, THINK = 107, LISTEN = 108;
    private static final String AT = "/Mira/adv/";
    private static List<Animation> all; private static double size;

    /** Null: not in this mode, or a file is missing. */
    public static synchronized Animation get(int clip) {
        if (!Advanced.on()) return null;
        if (all == null || size != Screens.scaling()) try {
            ImagePairs.drop(AT); size = Screens.scaling(); all = new ArrayList<Animation>();
            for (String l : Files.readAllLines(new File("./img" + AT + "clips.tsv").toPath())) {
                String[] c = l.split("\t"); Pose[] p = new Pose[Integer.parseInt(c[1])]; Point a = new Point(Integer.parseInt(c[2]), Integer.parseInt(c[3]));
                for (int i = 0; i < p.length; i++) { String n = AT + c[0] + String.format("_%02d.png", i); ImagePairLoader.load(n, null, a, size, ImagePairLoader.Filter.BICUBIC); p[i] = new Pose(n, "", 0, 0, Integer.parseInt(c[4])); }
                all.add(new Animation(null, p, new mira.engine.hotspot.Hotspot[0]));
            }
        } catch (Exception e) { Logger.getLogger(Poses.class.getName()).log(Level.WARNING, "poses", e); }
        return clip - TAP < all.size() ? all.get(clip - TAP) : null;
    }
    static synchronized void free() { all = null; ImagePairs.drop(AT); }
}
