package mira.engine.action;

import mira.engine.Mascot;
import mira.engine.animation.Animation;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;
import mira.pet.Cinema;
import mira.engine.script.VariableMap;
import java.util.List;
import java.util.ResourceBundle;

/** Out of the way of a film, and back again: Cinema says what she does and where she is. */
public class Slip extends ActionBase {
    private boolean over;
    private int pose, from;
    public Slip(ResourceBundle schema, List<Animation> animations, VariableMap context) { super(schema, animations, context); }
    @Override public void init(Mascot mascot) throws VariableException { super.init(mascot); over = false; pose = -1; }
    @Override protected void tick() throws LostGroundException, VariableException {
        if (pose != Cinema.pose()) { pose = Cinema.pose(); from = this.getTime(); }
        Animation a = this.getAnimation(); if (a != null) a.next(this.getMascot(), this.getTime() - from);
        over = !Cinema.step(this.getMascot());
    }
    @Override public boolean hasNext() throws VariableException { return !over && super.hasNext(); }
}
