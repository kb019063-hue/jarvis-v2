package org.robolectric.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Config {

    String NONE = "--none--";

    int sdk() default -1;

    String manifest() default "";

    /** Device qualifiers, e.g. "xhdpi". The harness models xhdpi through its DisplayMetrics stub. */
    String[] qualifiers() default {};
}
