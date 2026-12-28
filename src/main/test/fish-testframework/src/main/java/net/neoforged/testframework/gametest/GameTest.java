package net.neoforged.testframework.gametest;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
    int timeoutTicks() default 100;
    int setupTicks() default 0;
    int rotationSteps() default 0;
    int attempts() default 1;
    int requiredSuccesses() default 1;
    boolean required() default true;
    boolean manualOnly() default false;
    String batch() default "";
}
