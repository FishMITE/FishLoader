package net.minecraft.util;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

public final class ARGB {
    private ARGB() {}

    public static int opaque(int color) {
        return color | 0xFF000000;
    }

    public static int transparent(int color) {
        return color & 16777215;
    }

    public static int color(int alpha, int red, int green, int blue) {
        return (alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | blue & 0xFF;
    }

    public static int colorFromFloat(float alpha, float red, float green, float blue) {
        return color(as8BitChannel(alpha), as8BitChannel(red), as8BitChannel(green), as8BitChannel(blue));
    }

    public static int as8BitChannel(float value) {
        return (int)Math.floor(value * 255.0F);
    }

    public static int alpha(int color) {
        return color >>> 24;
    }

    public static int color(int alpha, int rgb) {
        return alpha << 24 | rgb & 16777215;
    }

    public static int toABGR(int color) {
        return color & -16711936 | (color & 0xFF0000) >> 16 | (color & 0xFF) << 16;
    }

    public static int fromABGR(int color) {
        return toABGR(color);
    }

    public static int red(int color) {
        return color >> 16 & 0xFF;
    }

    public static int green(int color) {
        return color >> 8 & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    public static Vector3fc multiply(Vector3fc lhs, Vector3fc rhs) {
        if (lhs.x() == 1.0F && lhs.y() == 1.0F && lhs.z() == 1.0F) {
            return rhs;
        } else {
            return rhs.x() == 1.0F && rhs.y() == 1.0F && rhs.z() == 1.0F ? lhs : lhs.mul(rhs, new Vector3f());
        }
    }

    public static Vector4fc multiply(Vector4fc lhs, Vector4fc rhs) {
        if (lhs.x() == 1.0F && lhs.y() == 1.0F && lhs.z() == 1.0F && lhs.w() == 1.0F) {
            return rhs;
        } else {
            return rhs.x() == 1.0F && rhs.y() == 1.0F && rhs.z() == 1.0F && rhs.w() == 1.0F ? lhs : lhs.mul(rhs, new Vector4f());
        }
    }

    public static Vector3fc addRgb(Vector3fc lhs, Vector3fc rhs) {
        return new Vector3f(Math.min(lhs.x() + rhs.x(), 1.0F), Math.min(lhs.y() + rhs.y(), 1.0F), Math.min(lhs.z() + rhs.z(), 1.0F));
    }

    public static Vector4fc addRgb(Vector4fc lhs, Vector3fc rhs) {
        return new Vector4f(Math.min(lhs.x() + rhs.x(), 1.0F), Math.min(lhs.y() + rhs.y(), 1.0F), Math.min(lhs.z() + rhs.z(), 1.0F), lhs.w());
    }

    public static Vector3fc subtractRgb(Vector3fc lhs, Vector3fc rhs) {
        return new Vector3f(Math.max(lhs.x() - rhs.x(), 0.0F), Math.max(lhs.y() - rhs.y(), 0.0F), Math.max(lhs.z() - rhs.z(), 0.0F));
    }

    public static Vector4fc subtractRgb(Vector4fc lhs, Vector3fc rhs) {
        return new Vector4f(Math.max(lhs.x() - rhs.x(), 0.0F), Math.max(lhs.y() - rhs.y(), 0.0F), Math.max(lhs.z() - rhs.z(), 0.0F), lhs.w());
    }

    public static Vector3fc scaleRGB(Vector3fc color, float scale) {
        return scaleRGB(color, scale, scale, scale);
    }

    public static Vector4fc scaleRGB(Vector4fc color, float scale) {
        return scaleRGB(color, scale, scale, scale);
    }

    public static Vector3fc scaleRGB(Vector3fc color, float scaleR, float scaleG, float scaleB) {
        return new Vector3f(Math.clamp(color.x() * scaleR, 0.0F, 1.0F), Math.clamp(color.y() * scaleG, 0.0F, 1.0F), Math.clamp(color.z() * scaleB, 0.0F, 1.0F));
    }

    public static Vector4fc scaleRGB(Vector4fc color, float scaleR, float scaleG, float scaleB) {
        return new Vector4f(
            Math.clamp(color.x() * scaleR, 0.0F, 1.0F), Math.clamp(color.y() * scaleG, 0.0F, 1.0F), Math.clamp(color.z() * scaleB, 0.0F, 1.0F), color.w()
        );
    }

    public static Vector3fc greyscale(Vector3fc color) {
        float greyscale = color.x() * 0.3F + color.y() * 0.59F + color.z() * 0.11F;
        return new Vector3f(greyscale, greyscale, greyscale);
    }

    public static Vector4fc greyscale(Vector4fc color) {
        float greyscale = color.x() * 0.3F + color.y() * 0.59F + color.z() * 0.11F;
        return new Vector4f(greyscale, greyscale, greyscale, color.w());
    }

    public static Vector3fc alphaBlend(Vector3fc destination, Vector4fc source) {
        float sourceAlpha = source.w();
        if (sourceAlpha == 0.0F) {
            return destination;
        }

        Vector3f sourceRgb = new Vector3f().set(source);
        return destination.lerp(sourceRgb, sourceAlpha, sourceRgb);
    }

    public static Vector4fc alphaBlend(Vector4fc destination, Vector4fc source) {
        float destinationAlpha = destination.w();
        float sourceAlpha = source.w();
        if (sourceAlpha == 1.0F) {
            return source;
        }

        if (sourceAlpha == 0.0F) {
            return destination;
        }

        float alpha = sourceAlpha + destinationAlpha * (1.0F - sourceAlpha);
        return new Vector4f(
            alphaBlendChannel(alpha, sourceAlpha, destination.x(), source.x()),
            alphaBlendChannel(alpha, sourceAlpha, destination.y(), source.y()),
            alphaBlendChannel(alpha, sourceAlpha, destination.z(), source.z()),
            alpha
        );
    }

    public static int srgbLerp(float alpha, int p0, int p1) {
        int a = lerpInt(alpha, alpha(p0), alpha(p1));
        int red = lerpInt(alpha, red(p0), red(p1));
        int green = lerpInt(alpha, green(p0), green(p1));
        int blue = lerpInt(alpha, blue(p0), blue(p1));
        return color(a, red, green, blue);
    }

    public static Vector3fc srgbLerp(float alpha, Vector3fc p0, Vector3fc p1) {
        return p0.lerp(p1, alpha, new Vector3f());
    }

    public static Vector4fc srgbLerp(float alpha, Vector4fc p0, Vector4fc p1) {
        return p0.lerp(p1, alpha, new Vector4f());
    }

    public static int color(float alpha, int rgb) {
        return as8BitChannel(alpha) << 24 | rgb & 16777215;
    }

    public static int colorFromVector3f(Vector3fc color) {
        return color(255, as8BitChannel(color.x()), as8BitChannel(color.y()), as8BitChannel(color.z()));
    }

    public static int colorFromVector4f(Vector4fc color) {
        return color(as8BitChannel(color.w()), as8BitChannel(color.x()), as8BitChannel(color.y()), as8BitChannel(color.z()));
    }

    public static Vector3f vector3fFromRGB24(int color) {
        return new Vector3f(redFloat(color), greenFloat(color), blueFloat(color));
    }

    public static Vector4f vector4fFromARGB32(int color) {
        return new Vector4f(redFloat(color), greenFloat(color), blueFloat(color), alphaFloat(color));
    }

    public static Vector4f setVector4fFromARGB32(Vector4f dest, int color) {
        return dest.set(redFloat(color), greenFloat(color), blueFloat(color), alphaFloat(color));
    }

    public static float alphaFloat(int color) {
        return from8BitChannel(alpha(color));
    }

    public static float redFloat(int color) {
        return from8BitChannel(red(color));
    }

    public static float greenFloat(int color) {
        return from8BitChannel(green(color));
    }

    public static float blueFloat(int color) {
        return from8BitChannel(blue(color));
    }

    private static int lerpInt(float alpha, int from, int to) {
        return from + (int)Math.floor(alpha * (to - from));
    }

    private static float alphaBlendChannel(float resultAlpha, float sourceAlpha, float destination, float source) {
        return (source * sourceAlpha + destination * (resultAlpha - sourceAlpha)) / resultAlpha;
    }

    private static float from8BitChannel(int value) {
        return value / 255.0F;
    }
}
