package dev.kirant.cwb;

import com.mojang.blaze3d.platform.*;

import java.util.function.Consumer;

@FunctionalInterface
public interface WindowHint {
    void set(Window window, boolean value);

    static WindowHint of(Consumer<Window> enable, Consumer<Window> disable) {
        return (window, value) -> (value ? enable : disable).accept(window);
    }
}
