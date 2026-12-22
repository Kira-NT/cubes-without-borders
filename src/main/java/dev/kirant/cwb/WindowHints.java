package dev.kirant.cwb;

import com.mojang.blaze3d.platform.*;
import dev.kirant.cwb.util.*;

import java.util.function.Consumer;

public final class WindowHints {
    public static final WindowHint RESIZABLE;

    public static final WindowHint DECORATED;

    public static final WindowHint AUTO_ICONIFY;

    //? if >=26.3 {
    static {
        RESIZABLE = (w, v) -> org.lwjgl.sdl.SDLVideo.SDL_SetWindowResizable(w.handle(), v);
        DECORATED = (w, v) -> org.lwjgl.sdl.SDLVideo.SDL_SetWindowBordered(w.handle(), v);
        AUTO_ICONIFY = (w, v) -> org.lwjgl.sdl.SDLHints.SDL_SetHint("SDL_VIDEO_MINIMIZE_ON_FOCUS_LOSS", v ? "auto" : "0");
    }
    //?} else {
    /*static {
        RESIZABLE = new GlfwWindowAttrib(org.lwjgl.glfw.GLFW.GLFW_RESIZABLE);
        DECORATED = new GlfwWindowAttrib(org.lwjgl.glfw.GLFW.GLFW_DECORATED);
        AUTO_ICONIFY = new GlfwWindowAttrib(org.lwjgl.glfw.GLFW.GLFW_AUTO_ICONIFY);
    }

    private static final class GlfwWindowAttrib implements WindowHint {
        private final int attrib;

        public GlfwWindowAttrib(int attrib) {
            this.attrib = attrib;
        }

        @Override
        public void set(Window window, boolean value) {
            org.lwjgl.glfw.GLFW.glfwSetWindowAttrib(window.handle(), this.attrib, value ? 1 : 0);
        }
    }
    *///?}

    public static final class MacOS {
        public static final WindowHint HAS_DOCK_AND_MENU_BAR;

        public static final WindowHint HAS_DOCK;

        public static final WindowHint MOVABLE;

        public static final WindowHint RESIZABLE;

        public static final WindowHint HAS_SHADOW;

        static {
            Consumer<Window> enableDockAndMenuBar = w -> OS.MacOS.setHasDockAndMenuBar(true, true);
            Consumer<Window> disableDockAndMenuBar = w -> OS.MacOS.setHasDockAndMenuBar(CWB.CONFIG.getAutoHideDock() ? null : false, CWB.CONFIG.getAutoHideMenuBar() ? null : false);
            Consumer<Window> disableDock = w -> OS.MacOS.setHasDockAndMenuBar(CWB.CONFIG.getAutoHideDock() ? null : false, true);

            HAS_DOCK_AND_MENU_BAR = WindowHint.of(enableDockAndMenuBar, disableDockAndMenuBar);
            HAS_DOCK = WindowHint.of(enableDockAndMenuBar, disableDock);
            MOVABLE = OS.MacOS::setMovable;
            RESIZABLE = OS.MacOS::setResizable;
            HAS_SHADOW = OS.MacOS::setHasShadow;
        }

        private MacOS() { }
    }

    private WindowHints() { }
}
