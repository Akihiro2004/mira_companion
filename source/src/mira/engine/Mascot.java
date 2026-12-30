/*
 * Decompiled with CFR 0.152.
 */
package mira.engine;

import mira.engine.Main;
import mira.engine.Manager;
import mira.engine.NativeFactory;
import mira.engine.behavior.Behavior;
import mira.engine.config.Configuration;
import mira.engine.environment.Area;
import mira.engine.environment.MascotEnvironment;
import mira.engine.exception.CantBeAliveException;
import mira.engine.hotspot.Hotspot;
import mira.engine.image.MascotImage;
import mira.engine.image.TranslucentWindow;
import mira.pet.Smooth;
import mira.engine.sound.Sounds;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.Clip;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

public class Mascot
implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final Logger log = Logger.getLogger(Mascot.class.getName());
    private static AtomicInteger lastId = new AtomicInteger();
    private final int id;
    private String imageSet;
    private final TranslucentWindow window = NativeFactory.getInstance().newTransparentWindow();
    private Manager manager = null;
    private Point anchor = new Point(0, 0);
    private MascotImage image = null;
    private boolean lookRight = false;
    private Behavior behavior = null;
    private int time = 0;
    private boolean animating = true;
    private boolean paused = false;
    private boolean dragging = false;
    private MascotEnvironment environment = new MascotEnvironment(this);
    private String sound = null;
    private ArrayList<Hotspot> hotspots = new ArrayList(5);
    private Point cursor = null;

    public Mascot(String imageSet) {
        this.id = lastId.incrementAndGet();
        this.imageSet = imageSet;
        log.log(Level.INFO, "Created a mascot ({0})", this);
        this.getWindow().setAlwaysOnTop(true);
        this.getWindow().asComponent().addMouseListener(new MouseAdapter(){

            @Override
            public void mousePressed(MouseEvent e) {
                Mascot.this.mousePressed(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                Mascot.this.mouseReleased(e);
            }
        });
        this.getWindow().asComponent().addMouseMotionListener(new MouseMotionListener(){

            @Override
            public void mouseMoved(MouseEvent e) {
                e = Smooth.inPicture(Mascot.this, e);
                if (Mascot.this.paused) {
                    Mascot.this.refreshCursor(false);
                } else if (Mascot.this.isHotspotClicked()) {
                    Mascot.this.setCursorPosition(e.getPoint());
                } else {
                    Mascot.this.refreshCursor(e.getPoint());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                e = Smooth.inPicture(Mascot.this, e);
                if (Mascot.this.paused) {
                    Mascot.this.refreshCursor(false);
                } else if (Mascot.this.isHotspotClicked()) {
                    Mascot.this.setCursorPosition(e.getPoint());
                } else {
                    Mascot.this.refreshCursor(e.getPoint());
                }
            }
        });
    }

    public String toString() {
        return "mascot" + this.id;
    }

    private void mousePressed(MouseEvent event) {
        if (javax.swing.SwingUtilities.isLeftMouseButton(event) && mira.pet.Hide.click(this)) return;      // found
        if (javax.swing.SwingUtilities.isLeftMouseButton(event)) mira.pet.Brain.beforeMousePressed(this);
        if (!this.isPaused() && this.getBehavior() != null) {
            try {
                synchronized (this.engineLock()) {
                    this.getBehavior().mousePressed(Smooth.inPicture(this, event));
                }
            }
            catch (CantBeAliveException e) {
                log.log(Level.SEVERE, "Fatal Error", e);
                Main.showError(Main.getInstance().getLanguageBundle().getString("SevereErrorMessage") + "\n" + e.getMessage() + "\n" + Main.getInstance().getLanguageBundle().getString("SeeLogForDetails"));
                this.dispose();
            }
        }
        if (javax.swing.SwingUtilities.isLeftMouseButton(event)) mira.pet.Brain.onMousePressed(this);
    }

    private void mouseReleased(MouseEvent event) {
        boolean ownClick = javax.swing.SwingUtilities.isLeftMouseButton(event) && !event.isPopupTrigger() && mira.pet.Brain.onMouseReleased(this);
        if (event.isPopupTrigger() && !mira.pet.Cookie.inHand()) {
            SwingUtilities.invokeLater(() -> this.showPopup(event.getX(), event.getY()));
        } else if (!this.isPaused() && this.getBehavior() != null) {
            try {
                synchronized (this.engineLock()) {
                    this.getBehavior().mouseReleased(Smooth.inPicture(this, event));
                }
            }
            catch (CantBeAliveException e) {
                log.log(Level.SEVERE, "Fatal Error", e);
                Main.showError(Main.getInstance().getLanguageBundle().getString("SevereErrorMessage") + "\n" + e.getMessage() + "\n" + Main.getInstance().getLanguageBundle().getString("SeeLogForDetails"));
                this.dispose();
            }
        }
        if (ownClick) mira.pet.Brain.afterClick(this);
    }

    private void showPopup(int x, int y) {
        JPopupMenu popup = this.ownPopup();
        this.getWindow().asComponent().requestFocus();
        popup.show(this.getWindow().asComponent(), x, y);
    }
    private JPopupMenu ownPopup() {
        JPopupMenu popup = new JPopupMenu();
        popup.setLightWeightPopupEnabled(false);
        popup.addPopupMenuListener(new PopupMenuListener() {
            @Override public void popupMenuCanceled(PopupMenuEvent e) { }
            @Override public void popupMenuWillBecomeInvisible(PopupMenuEvent e) { Mascot.this.setAnimating(true); }
            @Override public void popupMenuWillBecomeVisible(PopupMenuEvent e) { Mascot.this.setAnimating(false); }
        });
        java.util.List<JMenuItem> acts = new ArrayList<JMenuItem>();
        final Configuration config = Main.getInstance().getConfiguration(this.imageSet);
        for (final String name : config.getBehaviorNames()) {
            try {
                if (config.buildBehavior(name).isHidden()) continue;
                java.util.ResourceBundle texts = Main.getInstance().getLanguageBundle();
                String why = Extras.menuBlockReason(this, config, name);
                JMenuItem item = item(texts.containsKey(name) ? texts.getString(name) : name.replaceAll("([a-z])([A-Z])", "$1 $2"), () -> {
                    try { this.setBehavior(config.buildBehavior(name)); } catch (Exception e) { log.log(Level.WARNING, name, e); }
                });
                item.setEnabled(why == null);
                item.setToolTipText(why);
                acts.add(item);
            } catch (Exception e) { log.log(Level.FINE, name, e); }
        }
        mira.pet.Ui.panel(popup, this, acts,
            item("Come here", () -> this.getManager().setBehaviorAll(Main.BEHAVIOR_GATHER)),
            item("Bring windows back", () -> mira.pet.Reach.restore(NativeFactory.getInstance().getEnvironment())),
            item(this.isPaused() ? "Resume" : "Pause", () -> this.setPaused(!this.isPaused())),
            item("Goodbye", () -> Main.getInstance().exit()));
        return popup;
    }
    private static JMenuItem item(String text, Runnable act) { JMenuItem i = new JMenuItem(text); i.addActionListener(e -> act.run()); return i; }

    private int ownTroubles = 0;
    /** something went wrong with this one. Without this the thread that moves everybody ended, and all of them stood still for good (a clone that went away in the middle of a hug). */
    private void ownTrouble(RuntimeException e) {
        if (this.manager == null || !this.isAnimating()) return;                    // it is gone already
        if (this.ownTroubles++ < 20) log.log(Level.WARNING, "Trouble with " + this + " in " + this.getBehavior(), e);
        try { this.setBehavior(Main.getInstance().getConfiguration(this.getImageSet()).buildBehavior("Fall")); } catch (Throwable t) { log.log(Level.FINE, "Fall", t); }
    }

    void tick() {
        this.environment.step();    // the places inside a full-screen window follow the page
        if (this.isAnimating()) {
            if (this.getBehavior() != null) {
                try {
                    this.getBehavior().next();
                }
                catch (CantBeAliveException e) {
                    log.log(Level.SEVERE, "Fatal Error.", e);
                    Main.showError(Main.getInstance().getLanguageBundle().getString("CouldNotGetNextBehaviourErrorMessage") + "\n" + e.getMessage() + "\n" + Main.getInstance().getLanguageBundle().getString("SeeLogForDetails"));
                    this.dispose();
                }
                catch (RuntimeException e) { this.ownTrouble(e); }
                this.setTime(this.getTime() + 1);
            }
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    public void apply() {
        mira.pet.Ledges.stepDone();
        try { this.ownApply(); } catch (RuntimeException e) { this.ownTrouble(e); }
    }
    private void ownApply() {
        if (this.isAnimating()) {
            if (this.getImage() != null && Smooth.show(this, this.getWindow())) {
            } else if (this.getImage() != null) {
                this.getWindow().asComponent().setBounds(this.getBounds());
                this.getWindow().setImage(this.getImage().getImage());
                if (!this.getWindow().asComponent().isVisible()) {
                    this.getWindow().asComponent().setVisible(true);
                }
                this.getWindow().updateImage();
            } else if (this.getWindow().asComponent().isVisible()) {
                Smooth.hidden(this);
                this.getWindow().asComponent().setVisible(false);
            }
            if (!Sounds.isMuted() && this.sound != null && Sounds.contains(this.sound)) {
                Logger logger = log;
                synchronized (logger) {
                    Clip clip = Sounds.getSound(this.sound);
                    if (!clip.isRunning()) {
                        clip.stop();
                        clip.setMicrosecondPosition(0L);
                        clip.start();
                    }
                }
            }
        }
    }

    public void dispose() {
        log.log(Level.INFO, "destroy mascot ({0})", this);
        this.animating = false;
        mira.pet.Brain.disposed(this);
        Smooth.gone(this);
        final TranslucentWindow old = this.getWindow();
        // Closing a window waits for the event thread, and that one may be waiting for the engine (a click): the engine must not wait here
        if (SwingUtilities.isEventDispatchThread()) old.dispose(); else SwingUtilities.invokeLater(old::dispose);
        if (this.getManager() != null) {
            this.getManager().remove(this);
        }
    }

    private void refreshCursor(Point position) {
        boolean useHand = mira.pet.Petting.onHead(this, position) || this.hotspots.stream().anyMatch(hotspot -> hotspot.contains(this, position));
        this.refreshCursor(useHand);
    }

    private void refreshCursor(Boolean useHand) {
        this.getWindow().asComponent().setCursor(Cursor.getPredefinedCursor(useHand != false ? 12 : 0));
    }

    public Manager getManager() {
        return this.manager;
    }

    public void setManager(Manager manager) {
        this.manager = manager;
    }

    public Point getAnchor() {
        return this.anchor;
    }

    public void setAnchor(Point anchor) {
        this.anchor = anchor;
    }

    public MascotImage getImage() {
        return this.image;
    }

    public void setImage(MascotImage image) {
        this.image = image;
    }

    public boolean isLookRight() {
        return this.lookRight;
    }

    public void setLookRight(boolean lookRight) {
        this.lookRight = lookRight;
    }

    public Rectangle getBounds() {
        if (this.getImage() != null) {
            int top = this.getAnchor().y - this.getImage().getCenter().y;
            int left = this.getAnchor().x - this.getImage().getCenter().x;
            return new Rectangle(left, top, this.getImage().getSize().width, this.getImage().getSize().height);
        }
        return this.getWindow().asComponent().getBounds();
    }

    public int getTime() {
        return this.time;
    }

    private void setTime(int time) {
        this.time = time;
    }

    public Behavior getBehavior() {
        return this.behavior;
    }

    public void setBehavior(Behavior behavior) throws CantBeAliveException {
        synchronized (this.engineLock()) {
            this.behavior = behavior;
            this.behavior.init(this);
        }
    }

    /**
     * The engine locks its list of mascots, then the behaviour it moves. A click or a command that changes a behaviour from another thread has to
     * take them in the same order: starting a behaviour can ask for the list (how many are there?), and both would wait for each other forever.
     */
    public Object engineLock() {
        Runnable look = mira.pet.Brain.locking;
        if (look != null) look.run();
        Object list = mira.pet.Brain.engineList(this.manager);
        return list != null ? list : this.hotspots;
    }

    public int getCount() {
        return mira.pet.Brain.engineCount(this.manager, this.imageSet);
    }

    /** For the action "Quiet" (focus mode). */
    public int getQuietX() { return mira.pet.Focus.goal(); }
    public boolean isQuietHurry() { return mira.pet.Focus.hurry(); }
    /** For the action Slip: which pictures. */
    public int getSlip() { return mira.pet.Cinema.pose(); }
    public boolean isQuietShy() { return mira.pet.Focus.shy(); }

    public int getTotalCount() {
        return mira.pet.Brain.engineCount(this.manager, null);
    }

    public boolean isAnimating() {
        return this.animating && !this.paused && !mira.pet.Hush.asleep();
    }

    /** False while its menu is open or it is paused. */
    public boolean ownAnimating() {
        return this.isAnimating();
    }

    /** Fades the mascot's window; 255 = normal. */
    public void ownAlpha(int alpha) {
        try { mira.engine.win.WindowAlpha.set(this.getWindow(), alpha); } catch (Throwable t) { }
    }

    private void setAnimating(boolean animating) {
        this.animating = animating;
    }

    public TranslucentWindow getWindow() {
        return this.window;
    }

    public MascotEnvironment getEnvironment() {
        return this.environment;
    }


    public ArrayList<Hotspot> getHotspots() {
        return this.hotspots;
    }

    public void setImageSet(String set) {
        this.imageSet = set;
    }

    public String getImageSet() {
        return this.imageSet;
    }

    public String getSound() {
        return this.sound;
    }

    public void setSound(String name) {
        this.sound = name;
    }

    public boolean isPaused() {
        return this.paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isDragging() {
        return this.dragging;
    }

    public void setDragging(boolean isDragging) {
        this.dragging = isDragging;
    }

    public boolean isHotspotClicked() {
        return this.cursor != null;
    }

    public Point getCursorPosition() {
        return this.cursor;
    }

    public void setCursorPosition(Point point) {
        this.cursor = point;
        if (point == null) {
            this.refreshCursor(false);
        } else {
            this.refreshCursor(point);
        }
    }
}

