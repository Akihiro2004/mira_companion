package mira.engine.action;

import mira.engine.animation.Animation;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;
import mira.engine.script.VariableMap;

import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Logger;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public class Animate extends BorderedAction {

    private static final Logger log = Logger.getLogger(Animate.class.getName());

    public Animate(ResourceBundle schema, final List<Animation> animations, final VariableMap context) {
        super(schema, animations, context);
    }

    @Override
    protected void tick() throws LostGroundException, VariableException {

        super.tick();

        if (getBorder() != null && !getBorder().isOn(getMascot().getAnchor())) {
            throw new LostGroundException();
        }

        getAnimation().next(getMascot(), getTime());

    }

    @Override
    public boolean hasNext() throws VariableException {

        final boolean intime = getTime() < getAnimation().getDuration();

        return super.hasNext() && intime;
    }

}
