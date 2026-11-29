package games.cubi.raycastedantiesp.core.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a config option whose value is fixed until the next startup. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.RECORD_COMPONENT)
public @interface RestartRequired {
    /** The enclosing config record types where this requirement applies. An empty list covers every use. */
    Class<?>[] onlyIn() default {};
}
