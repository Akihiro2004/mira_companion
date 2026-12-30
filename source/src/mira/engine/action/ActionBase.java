/*
 * Decompiled with CFR 0.152.
 */
package mira.engine.action;

import mira.engine.Mascot;
import mira.engine.action.Action;
import mira.engine.animation.Animation;
import mira.engine.environment.MascotEnvironment;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;
import mira.engine.hotspot.Hotspot;
import mira.engine.script.Variable;
import mira.engine.script.VariableMap;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Logger;

public abstract class ActionBase
implements Action {
    private static final Logger log = Logger.getLogger(ActionBase.class.getName());
    public static final String PARAMETER_DURATION = "Duration";
    private static final int DEFAULT_DURATION = Integer.MAX_VALUE;
    public static final String PARAMETER_CONDITION = "Condition";
    private static final boolean DEFAULT_CONDITION = true;
    public static final String PARAMETER_DRAGGABLE = "Draggable";
    private static final boolean DEFAULT_DRAGGABLE = true;
    private Mascot mascot;
    private int startTime;
    private List<Animation> animations;
    private VariableMap variables;
    private ResourceBundle schema;
    private String ownName;                                   // the list of pictures can change while the motion goes on (see Frames)
    private String ownWhich;
    private java.util.Map<String, List<Animation>> ownLists;

    public ActionBase(ResourceBundle schema, List<Animation> animations, VariableMap context) {
        this.schema = schema;
        this.animations = animations;
        this.variables = context;
    }

    public String toString() {
        try {
            return "Action (" + this.getClass().getSimpleName() + "," + this.getName() + ")";
        }
        catch (VariableException e) {
            return "Action (" + this.getClass().getSimpleName() + "," + null + ")";
        }
    }

    @Override
    public void init(Mascot mascot) throws VariableException {
        this.setMascot(mascot);
        this.setTime(0);
        this.getVariables().put("mascot", (Object)mascot);
        this.getVariables().put("action", (Object)this);
        this.getVariables().init();
        for (Animation animation : this.animations) {
            animation.init();
        }
        if (this.ownLists != null) {
            for (List<Animation> l : this.ownLists.values()) if (l != null) for (Animation animation : l) animation.init();
        }
    }

    @Override
    public void next() throws LostGroundException, VariableException {
        this.initFrame();
        this.refreshHotspots();
        this.tick();
    }

    private void initFrame() {
        this.getVariables().initFrame();
        for (Animation animation : this.getAnimations()) {
            animation.initFrame();
        }
    }

    protected List<Animation> getAnimations() {
        List<Animation> l = this.animations;
        if (this.ownName == null) {
            try { this.ownName = this.getName(); } catch (VariableException e) { }
            if (this.ownName == null) this.ownName = "";
        }
        String which = this.ownName.isEmpty() ? null : mira.pet.Frames.which(this.mascot, this.ownName, l);
        if (which != null) {
            if (this.ownLists == null) this.ownLists = new java.util.HashMap<String, List<Animation>>();
            List<Animation> other = this.ownLists.get(which);
            if (other == null && !this.ownLists.containsKey(which)) {
                other = mira.pet.Frames.build(this.mascot, which, this.ownName);
                if (other != null) for (Animation animation : other) animation.init();
                this.ownLists.put(which, other);
            }
            if (other != null) l = other;
        }
        if (which == null ? this.ownWhich != null : !which.equals(this.ownWhich)) {
            this.ownWhich = which;
            for (Animation animation : l) animation.initFrame();
        }
        return l;
    }

    /** The pictures an action was made with (for Frames). */
    public static List<Animation> ownAnimations(Action a) {
        return a instanceof ActionBase ? ((ActionBase) a).animations : null;
    }

    protected abstract void tick() throws LostGroundException, VariableException;

    @Override
    public boolean hasNext() throws VariableException {
        boolean effective = this.isEffective();
        boolean inTime = this.getTime() < this.getDuration();
        return effective && inTime;
    }

    protected void refreshHotspots() {
        this.getMascot().getHotspots().clear();
        try {
            if (this.getAnimation() != null) {
                for (Hotspot hotspot : this.getAnimation().getHotspots()) {
                    this.getMascot().getHotspots().add(hotspot);
                }
            }
        }
        catch (VariableException ex) {
            this.getMascot().getHotspots().clear();
        }
    }

    public Boolean isDraggable() throws VariableException {
        return this.eval(this.schema.getString(PARAMETER_DRAGGABLE), Boolean.class, true);
    }

    private Boolean isEffective() throws VariableException {
        return this.eval(this.schema.getString(PARAMETER_CONDITION), Boolean.class, true);
    }

    private int getDuration() throws VariableException {
        int d = ((Number)this.eval(this.schema.getString(PARAMETER_DURATION), Number.class, Integer.MAX_VALUE)).intValue();
        return this instanceof Stay ? mira.engine.Extras.scaleStay(d) : d;
    }

    private void setMascot(Mascot mascot) {
        this.mascot = mascot;
    }

    protected Mascot getMascot() {
        return this.mascot;
    }

    protected int getTime() {
        return this.getMascot().getTime() - this.startTime;
    }

    protected void setTime(int time) {
        this.startTime = this.getMascot().getTime() - time;
    }

    private String getName() throws VariableException {
        return this.eval(this.schema.getString("Name"), String.class, null);
    }

    protected Animation getAnimation() throws VariableException {
        for (Animation animation : this.getAnimations()) {
            if (!animation.isEffective(this.getVariables())) continue;
            return animation;
        }
        return null;
    }

    protected VariableMap getVariables() {
        return this.variables;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    protected void putVariable(String key, Object value) {
        VariableMap variableMap = this.getVariables();
        synchronized (variableMap) {
            this.getVariables().put(key, value);
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    protected <T> T eval(String name, Class<T> type, T defaultValue) throws VariableException {
        VariableMap variableMap = this.getVariables();
        synchronized (variableMap) {
            Variable variable = this.getVariables().getRawMap().get(name);
            if (variable != null) {
                return type.cast(variable.get(this.getVariables()));
            }
        }
        return defaultValue;
    }

    protected MascotEnvironment getEnvironment() {
        return this.getMascot().getEnvironment();
    }

    protected ResourceBundle getSchema() {
        return this.schema;
    }
}

