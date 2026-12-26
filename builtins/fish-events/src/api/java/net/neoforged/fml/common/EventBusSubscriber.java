package net.neoforged.fml.common;

import java.lang.annotation.*;
import net.fabricmc.api.EnvType;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface EventBusSubscriber {
    String modid() default "";
    EnvType[] value() default {EnvType.CLIENT, EnvType.SERVER};
}
