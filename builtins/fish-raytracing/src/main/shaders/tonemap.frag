#version 460
layout(set=2, binding=5) uniform sampler2D hdr;
layout(set=2, binding=6, r32f) readonly uniform image2D exposure;
layout(push_constant) uniform Frame { mat4 inverseClip; vec4 environment; vec4 settings; } frame;
layout(location=0) out vec4 color;

// FILMIC
void main() {
    vec4 sampleHDR = texelFetch(hdr, ivec2(gl_FragCoord.xy), 0);
    vec3 x = sampleHDR.rgb * imageLoad(exposure, ivec2(0)).r;
    color = vec4(filmic(x, frame.settings.y > 0.0), sampleHDR.a);
}
