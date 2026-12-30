package mira.engine.action;

import mira.engine.Mascot;
import mira.engine.exception.LostGroundException;
import mira.engine.exception.VariableException;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public interface Action {

    /**
     * @param mascot
     */
    void init(Mascot mascot) throws VariableException;

    /**
     * @return
     */
    boolean hasNext() throws VariableException;

    /**
     * @throws LostGroundException
     */
    void next() throws LostGroundException, VariableException;

}
