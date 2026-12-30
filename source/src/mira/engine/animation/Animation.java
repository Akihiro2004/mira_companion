package mira.engine.animation;

import mira.engine.Mascot;
import mira.engine.exception.VariableException;
import mira.engine.hotspot.Hotspot;
import mira.engine.script.Variable;
import mira.engine.script.VariableMap;

import java.util.Arrays;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public class Animation {
    private Variable condition;
    private final Pose[] poses;
    private int duration = -1;
    private final Hotspot[] hotspots;

    public Animation(final Variable condition, final Pose[] poses, final Hotspot[] hotspots) {
        if (poses.length == 0) {
            throw new IllegalArgumentException("poses.length==0");
        }

        this.condition = condition;
        this.poses = poses;
        this.hotspots = hotspots;
    }

    public boolean isEffective(final VariableMap variables) throws VariableException {
        return (Boolean) getCondition().get(variables);
    }

    public void init() {
        getCondition().init();
    }

    public void initFrame() {
        getCondition().initFrame();
    }

    /** Its pictures are needed in a moment. */
    public void ahead(final Mascot mascot) { for (final Pose p : poses) mira.engine.image.ImagePairs.soon(p.getImage(), mascot.isLookRight()); }

    public void next(final Mascot mascot, final int time) {
        if (time % getDuration() == 0) ahead(mascot);
        getPoseAt(time).next(mascot);
    }

    public Pose getPoseAt(int time) {
        time %= getDuration();

        for (final Pose pose : getPoses()) {
            time -= pose.getDuration();
            if (time < 0) {
                return pose;
            }
        }

        return null;
    }

    public int getDuration() {
        if (duration < 0) { int d = 0; for (final Pose p : poses) d += p.getDuration(); duration = d; }
        return duration;
    }

    private Variable getCondition() {
        return condition;
    }

    private Pose[] getPoses() {
        return poses;
    }

    public Hotspot[] getHotspots() {
        return hotspots;
    }
}
