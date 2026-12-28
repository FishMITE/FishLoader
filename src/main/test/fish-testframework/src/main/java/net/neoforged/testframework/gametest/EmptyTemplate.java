package net.neoforged.testframework.gametest;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface EmptyTemplate {
    String value() default "3x3x3";
    boolean floor() default false;
}
