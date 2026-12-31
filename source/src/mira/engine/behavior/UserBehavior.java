/*
 * Decompiled with CFR 0.152.
 */
package mira.engine.behavior;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.action.Action;
import mira.engine.action.ActionBase;
import mira.engine.behavior.Behavior;
import mira.engine.config.Configuration;
import mira.engine.environment.MascotEnvironment;
import mira.engine.exception.BehaviorInstantiationException;
import mira.engine.exception.CantBeAliveException;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;
import mira.engine.hotspot.Hotspot;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;

public class UserBehavior
implements Behavior {
    private static final Logger log = Logger.getLogger(UserBehavior.class.getName());
    public static final String BEHAVIOURNAME_FALL = "Fall";
    public static final String BEHAVIOURNAME_DRAGGED = "Dragged";
    public static final String BEHAVIOURNAME_THROWN = "Thrown";
    private final String name;
    private final Configuration configuration;
    private final Action action;
    private Mascot mascot;
    private boolean hidden;

    public UserBehavior(String name, Action action, Configuration configuration, boolean hidden) {
        this.name = name;
        this.configuration = configuration;
        this.action = action;
        this.hidden = hidden;
    }

    public String toString() {
        return "Behavior(" + this.getName() + ")";
    }

    @Override
    public synchronized void init(Mascot mascot) throws CantBeAliveException {
        block4: {
            this.setMascot(mascot);
            log.log(Level.INFO, "Default Behavior({0},{1})", new Object[]{this.getMascot(), this});
            mira.pet.Errand.begins(mascot, this.getName());
            try {
                this.getAction().init(mascot);
                if (this.getAction().hasNext()) break block4;
                try {
                    mascot.setBehavior(this.getConfiguration().buildBehavior(this.getName(), mascot));
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingBehaviourErrorMessage"), e);
                }
            }
            catch (VariableException e) {
                throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("VariableEvaluationErrorMessage"), e);
            }
        }
    }

    private Configuration getConfiguration() {
        return this.configuration;
    }

    private Action getAction() {
        return this.action;
    }

    private String getName() {
        return this.name;
    }

    @Override
    public synchronized void mousePressed(MouseEvent event) throws CantBeAliveException {
        if (SwingUtilities.isLeftMouseButton(event)) {
            if (mira.pet.Cookie.snatch(this.getMascot(), event.getPoint()) || mira.pet.Toys.snatch(this.getMascot())) return;      // the cookie or the snack she holds
            if (mira.pet.Petting.press(this.getMascot(), event.getPoint())) {
                return;    // on the head, in whatever pose, is petting
            }
            boolean handled = false;
            if (!this.mascot.getHotspots().isEmpty()) {
                for (Hotspot hotspot : this.mascot.getHotspots()) {
                    if (!hotspot.contains(this.mascot, event.getPoint())) continue;
                    handled = true;
                    try {
                        this.getMascot().setCursorPosition(event.getPoint());
                        if (hotspot.getBehaviour() == null) break;
                        this.getMascot().setBehavior(this.configuration.buildBehavior(hotspot.getBehaviour()));
                        break;
                    }
                    catch (BehaviorInstantiationException e) {
                        throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingBehaviourErrorMessage") + " " + hotspot.getBehaviour(), e);
                    }
                }
            }
            if (!handled && this.action != null && this.action instanceof ActionBase) {
                try {
                    handled = ((ActionBase)this.action).isDraggable() == false;
                }
                catch (VariableException ex) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedDragActionInitialiseErrorMessage"), ex);
                }
            }
            if (!handled) {
                try {
                    this.getMascot().setBehavior(this.configuration.buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_DRAGGED)));
                    this.getMascot().setDragging(true);    // at once; a click shorter than one step of the engine left it hanging on the pointer
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedDragActionInitialiseErrorMessage"), e);
                }
            }
        }
    }

    @Override
    public synchronized void mouseReleased(MouseEvent event) throws CantBeAliveException {
        if (SwingUtilities.isLeftMouseButton(event)) {
            mira.pet.Petting.release(this.getMascot());
            if (this.getMascot().isHotspotClicked()) {
                this.getMascot().setCursorPosition(null);
            }
            if (this.getMascot().isDragging()) {
                try {
                    this.getMascot().setDragging(false);
                    mira.engine.Extras.markUserThrow(this.getMascot());
                    this.getMascot().setBehavior(this.configuration.buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_THROWN)));
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedDropActionInitialiseErrorMessage"), e);
                }
            }
        }
    }

    @Override
    public synchronized void next() throws CantBeAliveException {
        // the engine thread can be waiting for this lock while a click or the brain replaces the behaviour.
        // An outdated behaviour must not move the mascot any more (it pulled a clicked mascot back to the pointer).
        if (this.getMascot().getBehavior() != this) {
            return;
        }
        block19: {
            try {
                if (this.getAction().hasNext()) {
                    this.getAction().next();
                }
                // the action may have handed the mascot a new behaviour during this tick. Then this behaviour is over and must not pick a "next" one on top of it.
                if (this.getMascot().getBehavior() != this) {
                    return;
                }
                if (mira.pet.PutDown.step(this.getMascot(), this.getName())) {
                    return;    // put down gently
                }
                if (mira.pet.Petting.touched(this.getMascot()) && mira.pet.Petting.hold(this.getMascot(), !this.getAction().hasNext(),
                        !(this.action instanceof ActionBase) || ((ActionBase)this.action).isDraggable())) {
                    return;    // a hand is on its head
                }
                if (mira.pet.Errand.goesOn(this.getMascot(), this.getName(), this.getAction(), !this.getAction().hasNext())) {
                    return;    // it got up after a fall and goes on with what it was doing
                }
                HotspotResult hotspotIsActive = HotspotResult.INACTIVE;
                if (this.getMascot().isHotspotClicked()) {
                    if (!this.mascot.getHotspots().isEmpty()) {
                        for (Hotspot hotspot : this.mascot.getHotspots()) {
                            if (!hotspot.contains(this.mascot, this.mascot.getCursorPosition())) continue;
                            hotspotIsActive = HotspotResult.ACTIVE_NULL;
                            try {
                                if (hotspot.getBehaviour() == null) break;
                                hotspotIsActive = HotspotResult.ACTIVE;
                                this.getMascot().setBehavior(this.configuration.buildBehavior(hotspot.getBehaviour()));
                                break;
                            }
                            catch (BehaviorInstantiationException e) {
                                throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingBehaviourErrorMessage") + " " + hotspot.getBehaviour(), e);
                            }
                        }
                    }
                    if (hotspotIsActive == HotspotResult.INACTIVE) {
                        this.getMascot().setCursorPosition(null);
                    }
                }
                if (hotspotIsActive == HotspotResult.ACTIVE) break block19;
                if (this.getAction().hasNext()) {
                    if (mira.pet.Cinema.on()) break block19;    // she is outside on purpose
                    if (!(this.getMascot().getBounds().getX() + this.getMascot().getBounds().getWidth() <= (double)this.getEnvironment().getScreen().getLeft()) && !((double)this.getEnvironment().getScreen().getRight() <= this.getMascot().getBounds().getX()) && !((double)this.getEnvironment().getScreen().getBottom() <= this.getMascot().getBounds().getY())) break block19;
                    log.log(Level.INFO, "Out of the screen bounds({0},{1})", new Object[]{this.getMascot(), this});
                    if (!mira.pet.Screens.fixed() && Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Multiscreen", "true"))) {
                        this.getMascot().setAnchor(new Point((int)(Math.random() * (double)(this.getEnvironment().getScreen().getRight() - this.getEnvironment().getScreen().getLeft())) + this.getEnvironment().getScreen().getLeft(), this.getEnvironment().getScreen().getTop() - 256));
                    } else {
                        this.getMascot().setAnchor(new Point((int)(Math.random() * (double)(this.getEnvironment().getWorkArea().getRight() - this.getEnvironment().getWorkArea().getLeft())) + this.getEnvironment().getWorkArea().getLeft(), this.getEnvironment().getWorkArea().getTop() - 256));
                    }
                    try {
                        this.getMascot().setBehavior(this.getConfiguration().buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_FALL)));
                        break block19;
                    }
                    catch (BehaviorInstantiationException e) {
                        throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedFallingActionInitialiseErrorMessage"), e);
                    }
                }
                log.log(Level.INFO, "Completed Behavior ({0},{1})", new Object[]{this.getMascot(), this});
                try {
                    this.getMascot().setBehavior(this.getConfiguration().buildBehavior(this.getName(), this.getMascot()));
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingActionsErrorMessage"), e);
                }
            }
            catch (LostGroundException e) {
                if (this.getMascot().getBehavior() != this) {
                    return;    // replaced meanwhile, so don't make the new behaviour fall
                }
                log.log(Level.INFO, "Lost Ground ({0},{1})", new Object[]{this.getMascot(), this});
                try {
                    this.getMascot().setCursorPosition(null);
                    this.getMascot().setDragging(false);
                    mira.pet.Errand.fell(this.getMascot(), this.getName());
                    this.getMascot().setBehavior(this.configuration.buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_FALL)));
                }
                catch (BehaviorInstantiationException ex) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedFallingActionInitialiseErrorMessage"), e);
                }
            }
            catch (VariableException e) {
                throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("VariableEvaluationErrorMessage"), e);
            }
        }
    }

    private void setMascot(Mascot mascot) {
        this.mascot = mascot;
    }

    private Mascot getMascot() {
        return this.mascot;
    }

    protected MascotEnvironment getEnvironment() {
        return this.getMascot().getEnvironment();
    }

    @Override
    public boolean isHidden() {
        return this.hidden;
    }

    private static enum HotspotResult {
        INACTIVE,
        ACTIVE_NULL,
        ACTIVE;

    }
}

