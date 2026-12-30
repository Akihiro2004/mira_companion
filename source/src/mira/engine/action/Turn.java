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
public class Turn extends BorderedAction {
    private static final Logger log = Logger.getLogger(Turn.class.getName());

    public static final String PARAMETER_LOOKRIGHT = "LookRight";

    private boolean turning = false;

    public Turn(ResourceBundle schema, final List<Animation> animations, final VariableMap context) {
        super(schema, animations, context);
    }

    @Override
    protected void tick() throws LostGroundException, VariableException {
        getMascot().setLookRight(isLookRight());

        super.tick();

        if (getBorder() != null && !getBorder().isOn(getMascot().getAnchor())) {
            throw new LostGroundException();
        }

        getAnimation().next(getMascot(), getTime());
    }

    @Override
    public boolean hasNext() throws VariableException {
        turning = turning || isLookRight() != getMascot().isLookRight();
        final boolean intime = getTime() < getAnimation().getDuration();

        return super.hasNext() && intime && turning;
    }

    private Boolean isLookRight() throws VariableException {
        return eval(getSchema().getString(PARAMETER_LOOKRIGHT), Boolean.class, !getMascot().isLookRight());
    }
}