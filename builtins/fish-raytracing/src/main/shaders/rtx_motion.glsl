// Native debug and SDK reconstruction share the same receiver validation.
// The native denoiser uses these two descriptors for its own color history instead.
layout(set=3,binding=4,rgba32ui) readonly uniform uimage2D lastGuide;
layout(set=3,binding=5,rgba32ui) writeonly uniform uimage2D nextGuide;
const int motionBit = 524288, priorBit = 1048576, lensBit = 2097152;
vec2 motionUV = vec2(0);
float confidence = 1.0;
bool transparentHit = false;

void traceMotion(ivec2 pixel, vec2 jitter, vec3 pos, vec3 ray, Hit hit) {
    if ((camera.options & motionBit)==0) return;
    transparentHit = hit.medium != 0;
    vec3 prev = hit.model >= 0 ? hit.previous : pos;
    if (hit.medium == 1 && abs(hit.normal.y) > .999) {
        // Advect the two strongest wave phases back to their previous location.
        // The 800-tick clock wraps. Limit the shift at a time jump or pause.
        float dt = grid.palette[15].w - uintBitsToFloat(actor[10]);
        dt -= round(dt);
        if (abs(dt) < .005)
            prev.xz += inverse(mat2(43,-83,65,36)) * vec2(9,-13) * (256.0*dt);
    }
    mat4 prevClip = mat4(clipColumn(132u),clipColumn(136u),clipColumn(140u),clipColumn(144u));
    vec4 old = prevClip*vec4(prev,1);
    vec2 size = vec2(imageSize(average));
    vec2 uv = (vec2(pixel)+jitter)/size;
    vec2 prevUV = old.w > .0001 ? .5+vec2(.5,-.5)*old.xy/old.w : vec2(-1);
    motionUV = (camera.options & priorBit)!=0 && hit.matched && old.w>.0001 ? prevUV-uv : vec2(0);
    float z = -hit.distance*dot(ray,grid.inverseView[2].xyz);
    uint kind = hit.model >= 0 ? (hit.firstPerson ? 4u : 3u) : uint(hit.medium);
    uint key = packSnorm4x8(vec4(hit.normal,0)) | (kind<<24);
    imageStore(nextGuide,pixel,uvec4(floatBitsToUint(z),key,packUnorm4x8(vec4(hit.albedo,1)),1u));
    confidence = 0.0;
    if ((camera.options & priorBit)==0 || !hit.matched || old.w<=.0001 ||
        any(lessThan(prevUV,vec2(0))) || any(greaterThanEqual(prevUV,vec2(1)))) return;
    ivec3 block = ivec3(floor((pos-hit.normal*.002)/16.0));
    if (all(greaterThanEqual(block,ivec3(-4))) && all(lessThan(block,ivec3(4)))) {
        ivec3 s = (block+grid.section.xyz)&7;
        if (grid.rejectHistory[s.x+8*(s.z+8*s.y)] != 0u) return;
    }
    uvec4 priorGuide = imageLoad(lastGuide,ivec2(prevUV*size));
    if (priorGuide.w == 0u || (priorGuide.y>>24)!=kind ||
            abs(uintBitsToFloat(priorGuide.x)-old.w) > .025+.009*old.w ||
            dot(unpackSnorm4x8(priorGuide.y).xyz,hit.normal)<.87 ||
            distance(unpackUnorm4x8(priorGuide.z).rgb,hit.albedo)>.28) return;
    confidence = hit.medium == 1 ? .38 : hit.medium == 2 ? .52 : hit.model >= 0 ? .8 : 1.0;
}

void thinLens(inout vec3 eye, inout vec3 ray, inout uint state) {
    vec2 lens = unpackHalf2x16(actor[11]);
    vec3 target = ray*(lens.y/max(.001,dot(ray,-grid.inverseView[2].xyz)));
    float phase = 2.0*pi*variate(state);
    vec2 aperture = lens.x*sqrt(variate(state))*vec2(cos(phase),sin(phase));
    vec3 shift = mat3(grid.inverseView)*vec3(aperture,0);
    eye += shift;
    ray = normalize(target-shift);
}
