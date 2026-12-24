#version 460
#extension GL_EXT_samplerless_texture_functions : require
layout(set=0,binding=0) uniform texture2D scene;
layout(location=0) out vec4 color;
void main() {
    vec3 c = max(texelFetch(scene,ivec2(gl_FragCoord.xy),0).rgb,0);
    vec3 linear = mix(c/12.92,pow((c+.055)/1.055,vec3(2.4)),greaterThan(c,vec3(.04045)));
    const mat3 to2020 = mat3(.627404,.069097,.016391, .329283,.919540,.088013, .043313,.011363,.895596);
    vec3 l = clamp(to2020*linear*(203.0/10000.0),0,.1);
    vec3 p = pow(l,vec3(2610.0/16384.0));
    color = vec4(pow((.8359375+18.8515625*p)/(1.0+18.6875*p),vec3(2523.0/32.0)),1);
}
