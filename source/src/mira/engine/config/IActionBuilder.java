package mira.engine.config;

import mira.engine.action.Action;
import mira.engine.exception.ActionInstantiationException;
import mira.engine.exception.ConfigurationException;

import java.util.Map;

/**
 * Original Author: Yuki Yamada of <a href="http://www.group-finity.com/Shimeji/">Group Finity</a>
 * <p>
 * Currently developed by Shimeji-ee Group.
 */
public interface IActionBuilder {

    void validate() throws ConfigurationException;

    Action buildAction(final Map<String, String> params) throws ActionInstantiationException;

}
