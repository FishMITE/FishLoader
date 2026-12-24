#version 460
layout(set=2, binding=5) uniform sampler2D hdr;
layout(set=2, binding=6, r32f) readonly uniform image2D exposure;
#if defined(TEMPORAL) || defined(SCALED)
layout(set=2, binding=0) uniform sampler2D positions;
#endif
#ifdef TEMPORAL
layout(push_constant) uniform Frame { mat4 previous; vec4 eye; vec4 settings; vec4 jitter; } frame;
#else
layout(push_constant) uniform Frame { mat4 inverseClip; vec4 environment; vec4 settings; } frame;
#endif
#ifdef SCALED
// RESOLUTION
// UPSCALE
#else
ivec2 outputSize() { return textureSize(hdr, 0); }
vec4 nearbyHDR(ivec2 p) { return texelFetch(hdr, p, 0); }
#endif
#ifdef TEMPORAL
// TEMPORAL_SOURCE
#endif
layout(location=0) out vec4 color;

// FILMIC
// Filter only the vegetation side of a silhouette. Average in compressed
// luminance so a single solar highlight cannot flood a dark leaf.
vec3 softenEdge(ivec2 p, vec3 center) {
    const ivec2 offsets[4] = ivec2[4](ivec2(-1,0), ivec2(1,0), ivec2(0,-1), ivec2(0,1));
    ivec2 size = outputSize();
    const vec3 luma = vec3(.2126, .7152, .0722);
    float y = dot(center, luma);
    vec3 sum = vec3(0);
    float weight = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 q = clamp(p + offsets[i], ivec2(0), size - 1);
        vec4 tap;
#if defined(SCALED) && defined(TEMPORAL)
        if (lightingPhase() != 0 && frame.jitter.z > 5.0 && frame.eye.w > 0.0 && frame.settings.z == 0.0) {
            // Use the same four native neighbors across all receiver phases.
            tap = texelFetch(lastColor, q, 0);
            if (tap.a < 0.0 || tap.a == 65504.0) continue;
        } else
#endif
        {
            tap = nearbyHDR(q);
            if (tap.a < .999) continue;
        }
        float v = dot(tap.rgb, luma);
        float w = smoothstep(.08, .38, abs(v - y) / (.06 + max(y, v))) / (1.0 + v);
        sum += tap.rgb * w;
        weight += w;
    }
    return (center + .19 * sum) / (1.0 + .19 * weight);
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
#ifdef SCALED
    vec4 sampleHDR = upscale(p);
#else
    vec4 sampleHDR = nearbyHDR(p);
#endif
#ifndef TEMPORAL
    if ((int(frame.settings.w)&128)!=0) {
        color = vec4(sampleHDR.rgb,abs(sampleHDR.a));
        return;
    }
#endif
    bool soften = sampleHDR.a < 0.0;
#ifdef SCALED
    soften = soften && (lightingPhase() == 0 || directSample);
#endif
    vec3 rgb = soften ? softenEdge(p, sampleHDR.rgb) : sampleHDR.rgb;
#ifdef TEMPORAL
    rgb = resolveTemporal(p, rgb, sampleHDR.a);
#endif
    vec3 x = rgb * imageLoad(exposure, ivec2(0)).r;
    color = vec4(filmic(x, frame.settings.y > 0.0), abs(sampleHDR.a));
}
