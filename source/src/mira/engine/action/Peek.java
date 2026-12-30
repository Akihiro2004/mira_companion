package mira.engine.action;

import mira.engine.Mascot;
import mira.engine.animation.Animation;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;
import mira.pet.Hide;
import mira.engine.script.VariableMap;
import java.util.List;
import java.util.ResourceBundle;

/** Hide and seek: she stands (and blinks) where Hide puts her. */
public class Peek extends ActionBase {
    private boolean over;
    public Peek(ResourceBundle schema, List<Animation> animations, VariableMap context) { super(schema, animations, context); }
    @Override public void init(Mascot mascot) throws VariableException { super.init(mascot); over = false; }
    @Override protected void tick() throws LostGroundException, VariableException {
        Mascot m = this.getMascot(); if (!Hide.step(m)) { over = true; return; }
        Animation a = this.getAnimation(); if (a != null) a.next(m, this.getTime());
    }
    @Override public boolean hasNext() throws VariableException { return !over && super.hasNext(); }
}
