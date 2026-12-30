/*
 * Rebuilt from the engine's MascotEnvironment.class; only the marked lines are new.
 */
package mira.engine.environment;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.NativeFactory;
import java.awt.Point;

public class MascotEnvironment {
    private final Environment impl;
    private final Mascot mascot;
    private Area currentWorkArea;

    public MascotEnvironment(Mascot mascot) {
        this.mascot = mascot;
        this.impl = NativeFactory.getInstance().getEnvironment();
        this.impl.init();
    }



    /** the work area; in full screen down to the edge of the screen. */
    private Area ground() {
        if (mira.pet.Screens.mockAll != null) return mira.pet.Screens.mockAll;
        return mira.pet.Ledges.ground(this.impl.getWorkArea());
    }

    /** before the first mascot moves in a step of the engine. */
    public void step() {
        mira.pet.Ledges.step(this.impl.getWorkArea(), this.impl.getScreens());
    }

    public Area getWorkArea() {
        return this.getWorkArea(false);
    }

    public Area getWorkArea(Boolean ignoreSettings) {
        if (mira.pet.Screens.mockAll != null || mira.pet.Screens.fixed()) {    // they were told to stay on one screen
            this.currentWorkArea = this.ground();
            return this.currentWorkArea;
        }
        if (this.currentWorkArea != null) {
            if (ignoreSettings.booleanValue() || Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Multiscreen", "true"))) {
                if (this.currentWorkArea != this.ground() && this.currentWorkArea.toRectangle().contains(this.ground().toRectangle())
                        && this.ground().contains(this.mascot.getAnchor().x, this.mascot.getAnchor().y)) {
                    this.currentWorkArea = this.ground();
                    return this.currentWorkArea;
                }
                if (this.currentWorkArea.contains(this.mascot.getAnchor().x, this.mascot.getAnchor().y)) {
                    return this.currentWorkArea;
                }
            } else {
                return this.currentWorkArea;
            }
        }
        if (this.ground().contains(this.mascot.getAnchor().x, this.mascot.getAnchor().y)) {
            this.currentWorkArea = this.ground();
            return this.currentWorkArea;
        }
        for (Area area : this.impl.getScreens()) {
            if (area.contains(this.mascot.getAnchor().x, this.mascot.getAnchor().y)) {
                this.currentWorkArea = area;
                return this.currentWorkArea;
            }
        }
        this.currentWorkArea = this.ground();
        return this.currentWorkArea;
    }

    /** Test hook: the window they can stand on. */
    public static volatile Area mockWindow = null;

    public Area getActiveIE() {
        if (mockWindow != null) return mockWindow;
        // inside a window that fills the screen the things in it take the place of windows (see Ledges).
        if (mira.pet.Ledges.active()) {
            return mira.pet.Ledges.area(this.mascot, mira.engine.Extras.NO_WINDOW);
        }
        Area thing = mira.pet.Ledges.thing(this.mascot);    // on something inside a smaller window, or on its way there
        if (thing != null) return thing;
        Area activeIE = this.impl.getActiveIE();
        if (mira.pet.Screens.elsewhere(activeIE)) return mira.engine.Extras.NO_WINDOW;
        if (this.currentWorkArea != null && !Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Multiscreen", "true"))
                && !this.currentWorkArea.toRectangle().intersects(activeIE.toRectangle())) {
            return new Area();
        }
        // a window that reaches the top of the screen is no place to stand, the mascot would be outside the picture.
        // (The engine only leaves out windows that Windows calls maximised; many programs fill the screen without that.)
        if (mira.engine.Extras.topOutOfSight(activeIE, this.impl.getScreens())) {
            return mira.engine.Extras.NO_WINDOW;
        }
        return activeIE;
    }

    public String getActiveIETitle() {
        return this.impl.getActiveIETitle();
    }

    public Border getCeiling() {
        return this.getCeiling(false);
    }

    public Border getCeiling(boolean ignoreSeparator) {
        if (this.getActiveIE().getBottomBorder().isOn(this.mascot.getAnchor())) {
            return this.getActiveIE().getBottomBorder();
        }
        if (this.getWorkArea().getTopBorder().isOn(this.mascot.getAnchor()) && this.allowScreenBorder(ignoreSeparator, MonitorGeometry.Side.TOP)) {
            return this.getWorkArea().getTopBorder();
        }
        return NotOnBorder.INSTANCE;
    }

    public ComplexArea getComplexScreen() {
        return this.impl.getComplexScreen();
    }

    /** Test hook: where the pointer is. */
    public static volatile Location mockCursor = null;
    private static volatile Location lastCursor = new Location();

    /**
     * while the screen is locked Windows does not tell where the pointer is, and Java hands out any number at all, also as its speed.
     * A mascot thrown with a speed of millions kept the engine in one step for minutes. Then: the last real place, standing still.
     */
    public Location getCursor() {
        if (mockCursor != null) return mockCursor;
        Location c = this.impl.getCursor();
        Area s = this.impl.getScreen();
        if (c.getX() < s.getLeft() - 2 || c.getX() > s.getRight() + 2 || c.getY() < s.getTop() - 2 || c.getY() > s.getBottom() + 2) return lastCursor;
        if (lastCursor.getX() != c.getX() || lastCursor.getY() != c.getY()) {
            Location l = new Location();
            l.setX(c.getX());
            l.setY(c.getY());
            lastCursor = l;
        }
        return Math.abs(c.getDx()) > 3000 || Math.abs(c.getDy()) > 3000 ? lastCursor : c;
    }

    public Border getFloor() {
        return this.getFloor(false);
    }

    public Border getFloor(boolean ignoreSeparator) {
        if (this.getActiveIE().getTopBorder().isOn(this.mascot.getAnchor())) {
            return this.getActiveIE().getTopBorder();
        }
        if (this.getWorkArea().getBottomBorder().isOn(this.mascot.getAnchor()) && this.allowScreenBorder(ignoreSeparator, MonitorGeometry.Side.BOTTOM)) {
            return this.getWorkArea().getBottomBorder();
        }
        return NotOnBorder.INSTANCE;
    }

    public Area getScreen() {
        if (mira.pet.Screens.mockAll != null) return mira.pet.Screens.mockAll;
        return this.impl.getScreen();
    }

    public Border getWall() {
        return this.getWall(false);
    }

    public Border getWall(boolean ignoreSeparator) {
        if (this.mascot.isLookRight()) {
            if (this.getActiveIE().getLeftBorder().isOn(this.mascot.getAnchor())) {
                return this.getActiveIE().getLeftBorder();
            }
            if (this.getWorkArea().getRightBorder().isOn(this.mascot.getAnchor()) && this.allowScreenBorder(ignoreSeparator, MonitorGeometry.Side.RIGHT)) {
                return this.getWorkArea().getRightBorder();
            }
        } else {
            if (this.getActiveIE().getRightBorder().isOn(this.mascot.getAnchor())) {
                return this.getActiveIE().getRightBorder();
            }
            if (this.getWorkArea().getLeftBorder().isOn(this.mascot.getAnchor()) && this.allowScreenBorder(ignoreSeparator, MonitorGeometry.Side.LEFT)) {
                return this.getWorkArea().getLeftBorder();
            }
        }
        return NotOnBorder.INSTANCE;
    }

    public void moveActiveIE(Point point) {
        if (mira.pet.Ledges.active() || mira.pet.Ledges.thing(this.mascot) != null) return;    // never move the window that fills the screen, or the one she sits in
        mira.pet.Reach.move(this.impl, this.mascot, point);    // it stays within reach
    }

    public void restoreIE() {
        mira.pet.Reach.restore(this.impl);
    }

    public void refreshWorkArea() {
        this.getWorkArea(true);
    }

    private boolean allowScreenBorder(boolean ignoreSeparator, MonitorGeometry.Side side) {
        if (mira.pet.Screens.mockAll != null) return true;
        if (mira.pet.Screens.fixed()) return true;    // the edges of the screen they stay on are always edges
        if (!ignoreSeparator) return true;
        return side == MonitorGeometry.Side.TOP || side == MonitorGeometry.Side.BOTTOM
                ? this.isScreenTopBottom() : this.isScreenLeftRight();
    }

    private boolean isScreenTopBottom() {
        return this.impl.isScreenTopBottom(this.mascot.getAnchor());
    }

    private boolean isScreenLeftRight() {
        return this.impl.isScreenLeftRight(this.mascot.getAnchor());
    }
}
