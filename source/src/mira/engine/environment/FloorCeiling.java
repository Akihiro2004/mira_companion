package mira.engine.environment;

import java.awt.*;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public class FloorCeiling implements Border {

    private Area area;

    private boolean bottom;

    public FloorCeiling(final Area area, final boolean bottom) {
        this.area = area;
        this.bottom = bottom;
    }

    public Area getArea() {
        return area;
    }

    public boolean isBottom() {
        return bottom;
    }

    public int getY() {
        return isBottom() ? getArea().getBottom() : getArea().getTop();
    }

    public int getLeft() {
        return getArea().getLeft();
    }

    public int getRight() {
        return getArea().getRight();
    }

    public int getDY() {
        return isBottom() ? getArea().getDbottom() : getArea().getDtop();
    }

    public int getDLeft() {
        return getArea().getDleft();
    }

    public int getDRight() {
        return getArea().getDright();
    }

    public int getWidth() {
        return getArea().getWidth();
    }

    @Override
    public boolean isOn(final Point location) {
        return getArea().isVisible() && getY() == location.y && getLeft() <= location.x
                && location.x <= getRight();
    }

    @Override
    public Point move(final Point location) {
        if (!getArea().isVisible()) {
            return location;
        }

        // moved: along with it, however fast; made wider or narrower: she stays where she is
        return new Point(location.x + (getDLeft() == getDRight() ? getDLeft() : 0), location.y + getDY());
    }
}
