package org.lwjglx.openal;

import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.ALUtil;
import org.lwjgl.openal.SOFTReopenDevice;
import org.lwjgl.system.MemoryStack;
import org.lwjglx.LWJGLException;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.openal.ALC10.ALC_FALSE;
import static org.lwjgl.openal.ALC10.ALC_FREQUENCY;
import static org.lwjgl.openal.ALC10.ALC_REFRESH;
import static org.lwjgl.openal.ALC10.ALC_SYNC;
import static org.lwjgl.openal.ALC10.ALC_TRUE;
import static org.lwjglx.openal.ALC10.*;

/** Paulscode creates a single process-wide context and uses it from its sound threads. */
public final class AL {
    private static ALCdevice device;
    private static ALCcontext context;
    private static boolean initialized;
    private static String preferredDevice;

    private AL() {}

    public static synchronized boolean isCreated() { return initialized && (context == null || context.isValid()); }
    public static synchronized ALCdevice getDevice() { return device; }
    public static synchronized ALCcontext getContext() { return context; }

    public static synchronized String getPreferredDevice() { return preferredDevice; }

    public static synchronized void setPreferredDevice(String name) {
        preferredDevice = (name == null || name.isEmpty()) ? null : name;
    }

    public static synchronized List<String> listOutputDevices() {
        List<String> out = new ArrayList<>();
        try {
            List<String> found = ALUtil.getStringList(0L, ALC11.ALC_ALL_DEVICES_SPECIFIER);
            if (found != null) {
                for (String name : found) {
                    if (name != null && !name.isEmpty() && !out.contains(name)) {
                        out.add(name);
                    }
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    public static synchronized String getActiveDeviceName() {
        if (device == null || !device.isValid()) return "";
        try {
            String name = ALC10.alcGetString(device, ALC11.ALC_ALL_DEVICES_SPECIFIER);
            return name != null ? name : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static synchronized boolean switchOutputDevice(String name) {
        String target = (name == null || name.isEmpty()) ? null : name;
        preferredDevice = target;
        if (device == null || !device.isValid()) return true;
        try {
            if (ALC10.alcIsExtensionPresent(device, "ALC_SOFT_reopen_device")) {
                return SOFTReopenDevice.alcReopenDeviceSOFT(device.address, target, (IntBuffer) null);
            }
        } catch (Throwable ignored) { }
        return false;
    }

    public static void create() throws LWJGLException { create(null, -1, 0, false); }

    public static void create(String name, int frequency, int refresh, boolean sync) throws LWJGLException {
        create(name, frequency, refresh, sync, true);
    }

    public static synchronized void create(String name, int frequency, int refresh, boolean sync, boolean openDevice)
            throws LWJGLException {
        if (isCreated()) return;
        if (context != null) destroy();
        if (!openDevice) {
            org.lwjgl.openal.ALC.getFunctionProvider();
            initialized = true;
            return;
        }
        String requested = (name != null && !name.isEmpty()) ? name : preferredDevice;
        device = ALC10.alcOpenDevice(requested);
        if (device == null && requested != null) {
            // Fall back to system default if the saved output device was unplugged.
            device = ALC10.alcOpenDevice(null);
        }
        if (device == null) throw new LWJGLException("Could not open OpenAL device: " + requested);
        try (var stack = MemoryStack.stackPush()) {
            var attributes = frequency == -1 ? null : stack.ints(ALC_FREQUENCY, frequency,
                    ALC_REFRESH, refresh, ALC_SYNC, sync ? ALC_TRUE : ALC_FALSE, 0);
            context = alcCreateContext(device, attributes);
            if (context == null || alcMakeContextCurrent(context) == 0)
                throw new LWJGLException("Could not activate OpenAL context");
            initialized = true;
        } catch (Throwable failure) {
            destroy();
            throw failure;
        }
    }

    public static synchronized void destroy() {
        if (context != null) alcDestroyContext(context);
        context = null;
        if (device != null && device.isValid() && !alcCloseDevice(device))
            throw new IllegalStateException("OpenAL device still in use");
        device = null;
        initialized = false;
    }
}
