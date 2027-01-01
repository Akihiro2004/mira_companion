package mira.engine.action;

import mira.engine.Mascot;
import mira.engine.animation.Animation;
import mira.engine.environment.MascotEnvironment;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;
import mira.engine.script.VariableMap;
import mira.pet.Acts;
import java.util.List;
import java.util.ResourceBundle;

/** She does what Acts says: focus mode, the toys and the games move her themselves. Every Animation is one clip, in the order of the numbers in Acts. */
public class Act extends ActionBase {
    private final List<Animation> clips;
    private boolean over;
    private int shown, from;

    public Act(ResourceBundle schema, List<Animation> animations, VariableMap context) { super(schema, animations, context); clips = animations; }

    @Override public void init(Mascot mascot) throws VariableException { super.init(mascot); over = false; shown = -1; }

    @Override protected void tick() throws LostGroundException, VariableException {
        Mascot m = this.getMascot(); Acts.Part p = Acts.step(m);
        if (p == null) { over = true; return; }
        if (p.clip != shown) { shown = p.clip; from = this.getTime(); clip().ahead(m); }
        clip().next(m, p.frame >= 0 ? p.frame : this.getTime() - from);
    }

    private Animation clip() { Animation a = shown < clips.size() ? clips.get(shown) : mira.pet.Poses.get(shown); return a == null ? clips.get(0) : a; }

    @Override public boolean hasNext() throws VariableException { return !over && super.hasNext(); }
}
