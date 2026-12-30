package mira.engine.action;

import mira.engine.script.VariableMap;

import java.util.ResourceBundle;
import java.util.logging.Logger;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public class Select extends ComplexAction {
    private static final Logger log = Logger.getLogger(Select.class.getName());

    public Select(ResourceBundle schema, final VariableMap context, final Action... actions) {
        super(schema, context, actions);
    }
}
