package com.org408.keyboard.tauri;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Capacitor's annotation, kept so that upstream's classes stay as they are */
@Retention(RetentionPolicy.SOURCE)
public @interface CapacitorPlugin {
    String name() default "";
}
