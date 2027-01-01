package mira.engine;

import mira.engine.config.Configuration;
import mira.engine.config.Entry;
import mira.engine.image.ImagePairs;
import mira.pet.Brain;
import mira.pet.Cinema;
import mira.pet.Cookie;
import mira.pet.Focus;
import mira.pet.Home;
import mira.pet.Cfg;
import mira.pet.Menus;
import mira.pet.Ui;
import mira.pet.Reach;
import mira.pet.Skin;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import javax.imageio.ImageIO;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.UIManager;
import javax.xml.parsers.DocumentBuilderFactory;

/** The start of the program, its tray icon, and what the rest of it asks for. */
public class Main {
    private static final Logger log = Logger.getLogger(Main.class.getName());
    public static final String WHO = "Mira";
    static final String BEHAVIOR_GATHER = "ChaseMouse";
    private static final Main instance;
    private static final JFrame frame;

    private final Manager manager = new Manager();
    private final ConcurrentHashMap<String, Configuration> configurations = new ConcurrentHashMap<String, Configuration>();
    private final Properties properties = new Properties();
    private Platform platform;
    private ResourceBundle texts;
    private JDialog form;

    private static final Logger engine = Logger.getLogger("mira.engine");      // it tells of every step; only what goes wrong is kept

    static {
        engine.setLevel(Level.WARNING);
        Logger root = Logger.getLogger("");
        try {
            for (Handler h : root.getHandlers()) root.removeHandler(h);
            FileHandler file = new FileHandler(Home.file("mira.log").getPath().replace("%", "%%"), 2_000_000, 1, false);
            file.setEncoding("UTF-8");
            file.setFormatter(new SimpleFormatter());
            root.addHandler(file);
        } catch (IOException | SecurityException e) { e.printStackTrace(); }
        instance = new Main();
        frame = new JFrame(WHO);
        frame.setIconImages(Skin.icons());
        JOptionPane.getRootFrame().setIconImages(Skin.icons());      // what has no owner of its own takes it from here
    }

    public static Main getInstance() { return instance; }

    public static void showError(String message) { JOptionPane.showMessageDialog(frame, message, WHO, JOptionPane.ERROR_MESSAGE); }

    public static void main(String[] args) {
        try { getInstance().run(); }
        catch (Throwable t) {
            log.log(Level.SEVERE, "start", t);
            showError(t instanceof OutOfMemoryError ? "There is not enough free memory for Mira. Close a few programs and start her again."
                : "Mira could not start.\n" + t + "\nMore about it is in " + Home.file("mira.log").getAbsolutePath());
            System.exit(1);
        }
    }

    public void run() throws Exception {
        platform = "64".equals(System.getProperty("sun.arch.data.model")) ? Platform.x86_64 : Platform.x86;
        File kept = Home.file("settings.properties");
        if (kept.isFile()) try (FileInputStream in = new FileInputStream(kept)) { properties.load(in); }
        catch (IOException | IllegalArgumentException e) { log.log(Level.SEVERE, "settings", e); }
        Cfg.ensureDefaults();
        texts = texts("language");
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception e) { log.log(Level.WARNING, "look and feel", e); }
        Extras.reload();
        Extras.loadStartupAnchors();
        if (!load(WHO)) System.exit(1);
        tray();
        createMascot();
        Extras.startupFinished(manager);
        manager.start();
        Brain.start();
        mira.pet.Gate.open(this::come, this::exit);
        if (Cfg.on("AdvancedStart")) mira.pet.Advanced.start();
    }

    /** conf/name.properties. */
    public static ResourceBundle texts(String name) throws IOException {
        try (java.io.Reader r = Files.newBufferedReader(Paths.get("conf", name + ".properties"), StandardCharsets.UTF_8)) { return new PropertyResourceBundle(r); }
    }

    private boolean load(String who) {
        try {
            Configuration c = new Configuration();
            for (String f : new String[]{"actions.xml", "behaviors.xml"})
                c.load(new Entry(DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new File("img/" + who + "/conf/" + f)).getDocumentElement()), who);
            c.validate();
            configurations.put(who, c);
            return true;
        } catch (Exception e) {
            log.log(Level.SEVERE, "configuration", e);
            showError("Some of Mira's files are missing or damaged. Please install her again.\n" + e.getMessage());
            return false;
        }
    }

    private void tray() {
        try {
            File f = new File("ui/icon_" + SystemTray.getSystemTray().getTrayIconSize().width + ".png");
            final TrayIcon icon = new TrayIcon(ImageIO.read(f.exists() ? f : new File("ui/icon_16.png")), WHO);
            icon.setImageAutoSize(true);
            icon.addMouseListener(new MouseAdapter() {
                @Override public void mouseReleased(MouseEvent e) { if (e.isPopupTrigger() || e.getButton() == MouseEvent.BUTTON1) menu(e.getXOnScreen(), e.getYOnScreen()); }
            });
            SystemTray.getSystemTray().add(icon);
        } catch (Exception e) { log.log(Level.SEVERE, "tray icon", e); }       // her own menu is still there
    }

    /** Somebody wants to see her. */
    private void come() {
        if (Cinema.on()) Cinema.call(); else if (manager.getCount() == 0) createMascot(); else if (!Focus.on()) manager.setBehaviorAll(BEHAVIOR_GATHER);
    }

    private void menu(int x, int y) {
        if (form != null) form.dispose();
        final boolean there = manager.getCount() > 0;
        if (Focus.on()) form = Menus.trayForm(frame, new String[]{Menus.MAIN, "Come here", "Settings", "Goodbye"}, new Runnable[]{Focus::stopNow, null, null, this::exit});
        else form = Menus.trayForm(frame, new String[]{there ? "Come here" : "Come out", "Bring windows back", Cookie.CLEAR, mira.pet.Advanced.on() ? mira.pet.Advanced.STOP : mira.pet.Advanced.START, "Settings", manager.isPaused() ? "Resume" : "Pause", "Goodbye"},
            new Runnable[]{this::come, () -> Reach.restore(NativeFactory.getInstance().getEnvironment()), Cookie.littered() ? Cookie::away : null, mira.pet.Advanced::turn, Ui::showSettings, manager::togglePauseAll, this::exit});
        Rectangle s = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        form.setLocation(Math.max(s.x, Math.min(x - form.getWidth() / 2, s.x + s.width - form.getWidth())), Math.max(s.y, Math.min(y, s.y + s.height) - form.getHeight()));
        form.setVisible(true);
    }

    /** Makes her anew, after another size was chosen. */
    public void reloadMascots() {
        boolean exits = manager.isExitOnLastRemoved();
        manager.setExitOnLastRemoved(false);
        manager.disposeAll();
        ImagePairs.clear();
        configurations.clear();
        if (load(WHO)) createMascot();
        manager.setExitOnLastRemoved(exits);
    }

    public void createMascot() {
        Mascot m = new Mascot(WHO);
        Point was = Extras.takeStartupAnchor(WHO);
        m.setAnchor(was != null ? was : new Point(-4000, -4000));
        m.setLookRight(Math.random() < 0.5);
        try {
            m.setBehavior(getConfiguration(WHO).buildBehavior(null, m));
            manager.add(m);
        } catch (Exception e) {
            log.log(Level.SEVERE, "first action", e);
            showError(texts.getString("FailedInitialiseFirstActionErrorMessage") + "\n" + e.getMessage());
            m.dispose();
        }
    }

    public Configuration getConfiguration(String who) { return configurations.get(who); }
    public Manager getManager() { return manager; }
    public Platform getPlatform() { return platform; }
    public Properties getProperties() { return properties; }
    public ResourceBundle getLanguageBundle() { return texts; }

    public void exit() {
        Extras.savePositions(manager);
        Brain.shutdown();
        manager.disposeAll();
        manager.stop();
        System.exit(0);
    }
}
