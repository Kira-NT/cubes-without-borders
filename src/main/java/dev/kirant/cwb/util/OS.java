package dev.kirant.cwb.util;

import ca.weblite.objc.*;
import com.mojang.blaze3d.platform.*;
import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Pointer;
import com.sun.jna.*;
import org.lwjgl.system.*;
import org.lwjgl.system.macosx.ObjCRuntime;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.*;

public final class OS {
    public static boolean isWindows() {
        return File.separatorChar == '\\';
    }

    public static boolean isUnix() {
        return File.separatorChar == '/';
    }

    public static boolean isMacOS() {
        return OS.isUnix() && System.getProperty("os.name").contains("Mac");
    }

    public static boolean isArm64() {
        String arch = System.getProperty("os.arch");
        return arch.equalsIgnoreCase("aarch64") || arch.equalsIgnoreCase("arm64");
    }

    //~ if >=26.3 'glfw.GLFW.glfw' -> 'sdl.SDLVideo.SDL_', 'PollEvents(' -> 'SyncWindow(window.handle()', FocusWindow -> ShowWindow {
    public static void sync(Window window) {
        org.lwjgl.sdl.SDLVideo.SDL_SyncWindow(window.handle());
    }

    public static void restore(Window window) {
        org.lwjgl.sdl.SDLVideo.SDL_RestoreWindow(window.handle());
        OS.sync(window);
    }

    public static void focus(Window window) {
        org.lwjgl.sdl.SDLVideo.SDL_ShowWindow(window.handle());
    }
    //~}

    public static final class Windows {
        private static final String FAKE_CMD = "do.not.touch.this.process.please / net.minecraft.client.main.Main / ";

        private static String utf16Cmd;

        private static String asciiCmd;

        private static ByteBuffer utf16Buffer;

        private static ByteBuffer asciiBuffer;

        public static void concealCommandLine() {
            if (asciiBuffer != null) {
                // We've already concealed the original command line.
                return;
            }

            try (SharedLibrary kernel32 = APIUtil.apiCreateLibrary("kernel32")) {
                long utf16CmdPtr = JNI.callP(kernel32.getFunctionAddress("GetCommandLineW"));
                long asciiCmdPtr = JNI.callP(kernel32.getFunctionAddress("GetCommandLineA"));
                if (utf16CmdPtr == 0 || asciiCmdPtr == 0) {
                    // This should not be possible.
                    return;
                }

                utf16Cmd = MemoryUtil.memUTF16(utf16CmdPtr);
                asciiCmd = MemoryUtil.memASCII(asciiCmdPtr);
                if (!utf16Cmd.contains("java") || !asciiCmd.contains("java")) {
                    // Somebody has already modified the command line arguments.
                    return;
                }

                int utf16CmdLength = MemoryUtil.memLengthUTF16(utf16Cmd, true);
                int asciiCmdLength = MemoryUtil.memLengthASCII(asciiCmd, true);
                int utf16FakeCmdLength = MemoryUtil.memLengthUTF16(FAKE_CMD, true);
                int asciiFakeCmdLength = MemoryUtil.memLengthASCII(FAKE_CMD, true);
                if (utf16FakeCmdLength > utf16CmdLength || asciiFakeCmdLength > asciiCmdLength) {
                    // We don't want to write out of bounds.
                    return;
                }

                // Hide Minecraft from broken Nvidia drivers on Windows by
                // overwriting its command line arguments with some nonsense.
                utf16Buffer = MemoryUtil.memByteBuffer(utf16CmdPtr, utf16CmdLength);
                asciiBuffer = MemoryUtil.memByteBuffer(asciiCmdPtr, asciiCmdLength);
                MemoryUtil.memUTF16(FAKE_CMD, true, utf16Buffer);
                MemoryUtil.memASCII(FAKE_CMD, true, asciiBuffer);
            }
        }

        public static void restoreCommandLine() {
            if (utf16Cmd != null && utf16Buffer != null && FAKE_CMD.length() <= utf16Buffer.remaining() && FAKE_CMD.equals(MemoryUtil.memUTF16(utf16Buffer, FAKE_CMD.length()))) {
                MemoryUtil.memUTF16(utf16Cmd, true, utf16Buffer);
            }

            if (asciiCmd != null && asciiBuffer != null && FAKE_CMD.length() <= asciiBuffer.remaining() && FAKE_CMD.equals(MemoryUtil.memASCII(asciiBuffer, FAKE_CMD.length()))) {
                MemoryUtil.memASCII(asciiCmd, true, asciiBuffer);
            }

            utf16Cmd = asciiCmd = null;
            utf16Buffer = asciiBuffer = null;
        }

        private Windows() { }
    }

    public static final class MacOS {
        private static Callback WINDOW_WILL_RETURN_FIELD_EDITOR_CALLBACK;

        private static Proxy getNSWindow(Window window) {
            //? if >=26.3 {
            long nsWindow = org.lwjgl.sdl.SDLProperties.SDL_GetPointerProperty(org.lwjgl.sdl.SDLVideo.SDL_GetWindowProperties(window.handle()), "SDL.window.cocoa.window", 0);
            //?} else
            //long nsWindow = org.lwjgl.glfw.GLFWNativeCocoa.glfwGetCocoaWindow(window.handle());
            return new Proxy(new Pointer(nsWindow));
        }

        public static boolean hasNotch(Window window) {
            Proxy nsScreen = window == null ? Client.getInstance().sendProxy("NSScreen", "screens").sendProxy("objectAtIndex:", 0) : MacOS.getNSWindow(window).sendProxy("screen");
            if (nsScreen == null || Pointer.nativeValue(nsScreen.getPeer()) == 0 || !nsScreen.sendBoolean("respondsToSelector:", RuntimeUtils.sel("auxiliaryTopLeftArea"))) {
                return false;
            }

            NSRect auxiliaryTopLeftArea;
            if (OS.isArm64()) {
                auxiliaryTopLeftArea = ObjC.Arm64.INSTANCE.objc_msgSend(nsScreen.getPeer(), RuntimeUtils.sel("auxiliaryTopLeftArea"));
            } else {
                auxiliaryTopLeftArea = new NSRect();
                ObjC.X86.INSTANCE.objc_msgSend_stret(auxiliaryTopLeftArea.getPointer(), nsScreen.getPeer(), RuntimeUtils.sel("auxiliaryTopLeftArea"));
                auxiliaryTopLeftArea.read();
            }

            return auxiliaryTopLeftArea.width != 0 && auxiliaryTopLeftArea.height != 0;
        }

        public static void setHasDockAndMenuBar(Boolean hasDock, Boolean hasMenuBar) {
            final long autoHideDock = 1L;
            final long hideDock = 1L << 1;
            final long autoHideMenuBar = 1L << 2;
            final long hideMenuBar = 1L << 3;
            final long disableMenuBarTransparency = 1L << 9;

            long presentationOptions = (
                hasMenuBar == null ? (autoHideMenuBar | (hasDock == null ? autoHideDock : hideDock)) :
                !hasMenuBar ? (hideMenuBar | hideDock) :
                hasDock == null ? (autoHideDock | disableMenuBarTransparency) :
                !hasDock ? (hideDock | disableMenuBarTransparency) :
                0
            );
            Client.getInstance().sendProxy("NSApplication", "sharedApplication").send("setPresentationOptions:", presentationOptions);
        }

        public static void setHasShadow(Window window, boolean hasShadow) {
            MacOS.getNSWindow(window).send("setHasShadow:", hasShadow);
        }

        public static void setResizable(Window window, boolean resizable) {
            final long NSWindowStyleMaskResizable = 1L << 3;

            Proxy nsWindow = MacOS.getNSWindow(window);
            long styleMask = ((Number)nsWindow.send("styleMask")).longValue();
            long newStyleMask = (styleMask & ~NSWindowStyleMaskResizable) | (resizable ? NSWindowStyleMaskResizable : 0);
            nsWindow.send("setStyleMask:", newStyleMask);
        }

        //? if <26.3 {
        /*public static void setWantsBestResolutionOpenGLSurface(Window window, boolean wantsBestResolutionOpenGLSurface) {
            Proxy nsView = MacOS.getNSWindow(window).sendProxy("contentView");
            int api = org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(window.handle(), org.lwjgl.glfw.GLFW.GLFW_CLIENT_API);
            if (api == 0 || nsView == null || !nsView.sendBoolean("respondsToSelector:", RuntimeUtils.sel("setWantsBestResolutionOpenGLSurface:"))) {
                return;
            }

            nsView.send("setWantsBestResolutionOpenGLSurface:", wantsBestResolutionOpenGLSurface);
            long nsGlContext = org.lwjgl.glfw.GLFWNativeNSGL.glfwGetNSGLContext(window.handle());
            if (nsGlContext != 0) {
                new Proxy(new Pointer(nsGlContext)).send("update");
            }
        }
        *///?} else {
        public static void setFrame(Window window, int x, int y, int width, int height) {
            Monitor primaryMonitor = window.monitorManager.getMonitor(org.lwjgl.sdl.SDLVideo.SDL_GetPrimaryDisplay());
            int primaryMonitorHeight = primaryMonitor == null ? height : primaryMonitor.h();

            Proxy nsWindow = MacOS.getNSWindow(window);
            NSRect contentRect = new NSRect(x, primaryMonitorHeight - y - height, width, height);
            long styleMask = ((Number)nsWindow.send("styleMask")).longValue();

            NSRect frameRect;
            if (OS.isArm64()) {
                frameRect = ObjC.Arm64.INSTANCE.objc_msgSend(nsWindow.getPeer(), RuntimeUtils.sel("frameRectForContentRect:styleMask:"), contentRect, styleMask);
            } else {
                frameRect = new NSRect();
                ObjC.X86.INSTANCE.objc_msgSend_stret(frameRect.getPointer(), nsWindow.getPeer(), RuntimeUtils.sel("frameRectForContentRect:styleMask:"), contentRect, styleMask);
                frameRect.read();
            }

            nsWindow.send("setFrame:display:", frameRect.copy(), true);
        }
        //?}

        public static boolean registerWindowWillReturnFieldEditorStub(Window window) {
            // [NSWindowDelegate windowWillReturnFieldEditor:toObject:] is supposed to be an optional method,
            // like any other method on NSWindowDelegate, which is why GLFWWindowDelegate does not implement it.
            //
            // However, starting with macOS 26.3 (Tahoe), AppKit began unconditionally calling it
            // whenever the styleMask changes on undecorated windows. For some reason. And since
            // the method does not exist, the game just immediately crashes when that happens.
            //
            // Thankfully (or maybe not), Objective-C is basically JavaScript, so we can define
            // the missing method on the window's delegate at runtime. A simple `return nil` is
            // more than enough, as it preserves the default behavior. Which is what we wanted
            // in the first place, but got a funny and hard to debug crash instead.
            Proxy nsWindow = MacOS.getNSWindow(window);
            Proxy nsWindowDelegate = nsWindow.sendProxy("delegate");
            if (nsWindowDelegate == null || nsWindowDelegate.sendBoolean("respondsToSelector:", RuntimeUtils.sel("windowWillReturnFieldEditor:toObject:"))) {
                return false;
            }

            WINDOW_WILL_RETURN_FIELD_EDITOR_CALLBACK = WINDOW_WILL_RETURN_FIELD_EDITOR_CALLBACK != null ? WINDOW_WILL_RETURN_FIELD_EDITOR_CALLBACK : new Callback() {
                @SuppressWarnings("unused")
                public Pointer windowWillReturnFieldEditor(Pointer self, Pointer sel, Pointer sender, Pointer client) {
                    return null;
                }
            };
            return ObjCRuntime.class_addMethod(
                ObjCRuntime.object_getClass(Pointer.nativeValue(nsWindowDelegate.getPeer())),
                ObjCRuntime.sel_registerName("windowWillReturnFieldEditor:toObject:"),
                Pointer.nativeValue(CallbackReference.getFunctionPointer(WINDOW_WILL_RETURN_FIELD_EDITOR_CALLBACK)),
                "@@:@@"
            );
        }

        public static class NSRect extends Structure implements Structure.ByValue {
            public double x;
            public double y;
            public double width;
            public double height;

            public NSRect() {
                this.write();
            }

            public NSRect(double x, double y, double width, double height) {
                this.x = x;
                this.y = y;
                this.width = width;
                this.height = height;
                this.write();
            }

            public NSRect(Pointer pointer) {
                super(pointer);
                this.read();
            }

            public NSRect copy() {
                return new NSRect(this.x, this.y, this.width, this.height);
            }

            @Override
            protected List<String> getFieldOrder() {
                return Arrays.asList("x", "y", "width", "height");
            }
        }

        @SuppressWarnings("deprecation")
        private interface ObjC {
            interface Arm64 extends Library {
                Arm64 INSTANCE = Native.loadLibrary("objc.A", Arm64.class);

                NSRect objc_msgSend(Pointer receiver, Pointer selector);

                NSRect objc_msgSend(Pointer receiver, Pointer selector, NSRect rect, long number);
            }

            interface X86 extends Library {
                X86 INSTANCE = Native.loadLibrary("objc.A", X86.class);

                void objc_msgSend_stret(Pointer dst, Pointer receiver, Pointer selector);

                void objc_msgSend_stret(Pointer dst, Pointer receiver, Pointer selector, NSRect rect, long number);
            }
        }

        private MacOS() { }
    }

    private OS() { }
}
