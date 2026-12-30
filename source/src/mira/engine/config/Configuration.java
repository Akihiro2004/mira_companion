/*
 * Decompiled with CFR 0.152.
 */
package mira.engine.config;

import mira.engine.Main;
import mira.engine.Mascot;
import mira.engine.action.Action;
import mira.engine.behavior.Behavior;
import mira.engine.config.ActionBuilder;
import mira.engine.config.BehaviorBuilder;
import mira.engine.config.Entry;
import mira.engine.exception.ActionInstantiationException;
import mira.engine.exception.BehaviorInstantiationException;
import mira.engine.exception.ConfigurationException;
import mira.engine.exception.VariableException;
import mira.engine.script.VariableMap;
import java.awt.Point;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public class Configuration {
    private static final Logger log = Logger.getLogger(Configuration.class.getName());
    private final Map<String, String> constants = new LinkedHashMap<String, String>(2);
    private final Map<String, ActionBuilder> actionBuilders = new LinkedHashMap<String, ActionBuilder>();
    private final Map<String, BehaviorBuilder> behaviorBuilders = new LinkedHashMap<String, BehaviorBuilder>();
    private ResourceBundle schema;

    public void load(Entry configurationNode, String imageSet) throws IOException, ConfigurationException {
        this.schema = Main.texts("schema");
        for (Entry constant : configurationNode.selectChildren(this.schema.getString("Constant"))) {
            this.getConstants().put(constant.getAttribute(this.schema.getString("Name")), constant.getAttribute(this.schema.getString("Value")));
        }
        for (Entry list : configurationNode.selectChildren(this.schema.getString("ActionList"))) {
            log.log(Level.INFO, "Action List...");
            for (Entry node : list.selectChildren(this.schema.getString("Action"))) {
                ActionBuilder action = new ActionBuilder(this, node, imageSet);
                if (this.getActionBuilders().containsKey(action.getName())) {
                    throw new ConfigurationException(Main.getInstance().getLanguageBundle().getString("DuplicateActionErrorMessage") + ": " + action.getName());
                }
                this.getActionBuilders().put(action.getName(), action);
            }
        }
        for (Entry list : configurationNode.selectChildren(this.schema.getString("BehaviourList"))) {
            log.log(Level.INFO, "Behavior List...");
            this.loadBehaviors(list, new ArrayList<String>());
        }
        log.log(Level.INFO, "Configuration loaded successfully");
    }

    private void loadBehaviors(Entry list, List<String> conditions) {
        for (Entry node : list.getChildren()) {
            if (node.getName().equals(this.schema.getString("Condition"))) {
                ArrayList<String> newConditions = new ArrayList<String>(conditions);
                newConditions.add(node.getAttribute(this.schema.getString("Condition")));
                this.loadBehaviors(node, newConditions);
                continue;
            }
            if (!node.getName().equals(this.schema.getString("Behaviour"))) continue;
            BehaviorBuilder behavior = new BehaviorBuilder(this, node, conditions);
            this.getBehaviorBuilders().put(behavior.getName(), behavior);
        }
    }

    public Action buildAction(String name, Map<String, String> params) throws ActionInstantiationException {
        ActionBuilder factory = this.actionBuilders.get(name);
        if (factory == null) {
            throw new ActionInstantiationException(Main.getInstance().getLanguageBundle().getString("NoCorrespondingActionFoundErrorMessage") + ": " + name);
        }
        return factory.buildAction(params);
    }

    public void validate() throws ConfigurationException {
        for (ActionBuilder actionBuilder : this.getActionBuilders().values()) {
            actionBuilder.validate();
        }
        for (BehaviorBuilder behaviorBuilder : this.getBehaviorBuilders().values()) {
            behaviorBuilder.validate();
        }
    }

    public Behavior buildBehavior(String previousName, Mascot mascot) throws BehaviorInstantiationException {
        VariableMap context = new VariableMap();
        context.putAll(this.getConstants());
        context.put("mascot", (Object)mascot);
        ArrayList<BehaviorBuilder> candidates = new ArrayList<BehaviorBuilder>();
        ArrayList<Double> weights = new ArrayList<Double>();
        double totalFrequency = 0.0;
        BehaviorBuilder prev = previousName == null ? null : this.getBehaviorBuilders().get(previousName);
        if (prev == null || prev.isNextAdditive()) {
            for (BehaviorBuilder behaviorFactory : this.getBehaviorBuilders().values()) {
                try {
                    if (!behaviorFactory.isEffective(context)) continue;
                    double w = mira.engine.Extras.weight(behaviorFactory.getName(), behaviorFactory.getFrequency(), previousName, mascot);
                    candidates.add(behaviorFactory);
                    weights.add(w);
                    totalFrequency += w;
                }
                catch (VariableException e) {
                    log.log(Level.WARNING, "An error occurred calculating the frequency of the action", e);
                }
            }
        }
        if (prev != null) {
            for (BehaviorBuilder behaviorFactory : prev.getNextBehaviorBuilders()) {
                try {
                    if (!behaviorFactory.isEffective(context)) continue;
                    double w = mira.engine.Extras.weight(behaviorFactory.getName(), behaviorFactory.getFrequency(), previousName, mascot);
                    candidates.add(behaviorFactory);
                    weights.add(w);
                    totalFrequency += w;
                }
                catch (VariableException e) {
                    log.log(Level.WARNING, "An error occurred calculating the frequency of the behavior", e);
                }
            }
        }
        if (totalFrequency <= 0.0) {
            if (!mira.pet.Screens.fixed() && Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Multiscreen", "true"))) {
                mascot.setAnchor(new Point((int)(Math.random() * (double)(mascot.getEnvironment().getScreen().getRight() - mascot.getEnvironment().getScreen().getLeft())) + mascot.getEnvironment().getScreen().getLeft(), mascot.getEnvironment().getScreen().getTop() - 256));
            } else {
                mascot.setAnchor(new Point((int)(Math.random() * (double)(mascot.getEnvironment().getWorkArea().getRight() - mascot.getEnvironment().getWorkArea().getLeft())) + mascot.getEnvironment().getWorkArea().getLeft(), mascot.getEnvironment().getWorkArea().getTop() - 256));
            }
            return this.buildBehavior(this.schema.getString("Fall"));
        }
        double random = Math.random() * totalFrequency;
        BehaviorBuilder last = null;
        for (int i = 0; i < candidates.size(); i++) {
            if (weights.get(i) <= 0.0) continue;
            last = candidates.get(i);
            if (!((random -= weights.get(i)) < 0.0)) continue;
            return last.buildBehavior();
        }
        return last.buildBehavior();
    }

    /** first Condition of a behavior (including enclosing Condition blocks) that is false for this mascot, or null. Fails open. */
    public String failedCondition(String name, Mascot mascot) {
        try {
            BehaviorBuilder b = this.getBehaviorBuilders().get(name);
            if (b == null) return null;
            VariableMap context = new VariableMap();
            context.putAll(this.getConstants());
            context.put("mascot", (Object)mascot);
            java.lang.reflect.Method gm = BehaviorBuilder.class.getDeclaredMethod("getConditions");
            gm.setAccessible(true);
            for (Object o : (List<?>)gm.invoke(b)) {
                String c = (String)o;
                if (c == null || c.trim().isEmpty()) continue;
                Object v = mira.engine.script.Variable.parse(c).get(context);
                if (v instanceof Boolean && !((Boolean)v).booleanValue()) return c;
            }
        } catch (Throwable t) {
            return null;
        }
        return null;
    }

    public Behavior buildBehavior(String name) throws BehaviorInstantiationException {
        if (this.behaviorBuilders.containsKey(name)) {
            return this.getBehaviorBuilders().get(name).buildBehavior();
        }
        throw new BehaviorInstantiationException(Main.getInstance().getLanguageBundle().getString("NoBehaviourFoundErrorMessage") + " (" + name + ")");
    }

    private Map<String, String> getConstants() {
        return this.constants;
    }

    Map<String, ActionBuilder> getActionBuilders() {
        return this.actionBuilders;
    }

    private Map<String, BehaviorBuilder> getBehaviorBuilders() {
        return this.behaviorBuilders;
    }

    public Set<String> getBehaviorNames() {
        return this.behaviorBuilders.keySet();
    }

    public ResourceBundle getSchema() {
        return this.schema;
    }
}

