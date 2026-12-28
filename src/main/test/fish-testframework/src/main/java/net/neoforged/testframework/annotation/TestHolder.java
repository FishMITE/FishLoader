package net.neoforged.testframework.annotation;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface TestHolder {
    String value() default "";
    String[] groups() default {};
    boolean server() default true;
}
