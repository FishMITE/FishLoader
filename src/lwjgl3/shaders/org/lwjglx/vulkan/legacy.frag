#version 460
layout(location = 0) in vec4 tint;
layout(location = 1) in vec3 texCoord;
layout(location = 2) in vec2 lightCoord;
layout(location = 3) in vec4 fog;
layout(location = 4) in float distanceToEye;
layout(location = 5) flat in vec4 fogParams;
layout(location = 6) flat in vec4 flatTint;
layout(location = 7) flat in float flatShading;
layout(location = 0) out vec4 fragment;
layout(set = 0, binding = 0) uniform sampler2D baseTexture;
layout(set = 1, binding = 0) uniform sampler2D lightmap;
layout(push_constant) uniform Draw { mat4 mvp; vec4 modulation; float alpha; uint index; vec2 pixel;
#ifdef HDR_WATER
    vec4 environment;
    vec4 settings;
#endif
} draw;
#ifdef GBUFFER
layout(location = 1) out vec4 surface;
layout(location = 2) out vec4 skyEnergy;
layout(location = 3) out vec4 localEnergy;
#endif
#ifdef VOXEL_GRID
#define VOXEL_FRAGMENT
// VOXEL_SOURCE
// SHADOW_SOURCE
#ifdef HDR_WATER
layout(set=4, binding=6, r32f) readonly uniform image2D exposure;
// WATER_ATMOSPHERE
// FILMIC
// WATER_OPTICS
#endif
// WATER_SOURCE
layout(location = 8) in vec3 gridPosition;
#if defined(CINEMATIC) && defined(GBUFFER)
layout(location = 9) in float blade;
#endif
// RECEIVER
#endif
#ifdef WATER_POSITION
void main() {
    vec3 origin, direction;
    float distance;
    if (!waterRay(gridPosition, texCoord.xy / texCoord.z, origin, direction, distance)) discard;
    fragment = vec4(origin, 1);
}
#else
void main() {
#ifdef GBUFFER
    surface = skyEnergy = localEnergy = vec4(0);
#endif
    vec3 sampleCoord = texCoord;
#if defined(CINEMATIC) && defined(GBUFFER)
    if (grid.palette[35].y > 0.0) {
        vec2 uv = texCoord.xy / texCoord.z;
        for (int i = 0; i < 4; i++) {
            vec4 rect = grid.leaves[i];
            if (!insideSprite(uv, rect)) continue;
            vec2 local = (uv - rect.xy) / (rect.zw - rect.xy);
            sampleCoord.xy = mix(rect.xy, rect.zw, flutter(local, gridPosition)) * texCoord.z;
            break;
        }
    }
#endif
    vec4 base = (flatShading > 0 ? flatTint : tint) * textureProj(baseTexture, sampleCoord);
    vec4 light = texture(lightmap, lightCoord);
#if defined(VOXEL_GRID) && !defined(WATER) && !defined(CINEMATIC)
    vec3 blockLight = texture(lightmap, vec2(lightCoord.x, 0.5 / 16.0)).rgb;
#ifdef DETAILED
    vec3 skyLight = texture(lightmap, vec2(0.5 / 16.0, lightCoord.y)).rgb;
#else
    vec3 skyLight = light.rgb;
#endif
    light.rgb = terrainLight(light.rgb, blockLight, skyLight, gridPosition);
#endif
    fragment = base * light;
#ifdef WATER
#ifdef HDR_WATER
    // Only suppress still water already resolved in RTX. Keep ice, flowing
    // sprites and the separate fancy-graphics depth prepass intact.
    vec2 waterUV = texCoord.xy / texCoord.z;
    vec4 still = grid.palette[0];
    if ((int(draw.settings.x) & 8) != 0 && all(greaterThan(still.zw, still.xy))
            && all(greaterThanEqual(waterUV, still.xy)) && all(lessThanEqual(waterUV, still.zw))) discard;
#endif
    fragment.rgb = reflectWater(fragment.rgb, light.rgb, gridPosition, texCoord.xy / texCoord.z);
#endif
#if defined(CINEMATIC) && defined(GBUFFER)
    // Evaluate derivatives before alpha testing, including at the edges of cutout leaves.
    vec3 geometric = cross(dFdx(gridPosition), dFdy(gridPosition));
#endif
    if (fragment.a <= draw.alpha) discard;
#ifdef GBUFFER
    skyEnergy.rgb *= base.rgb * fragment.a;
    localEnergy.rgb *= base.rgb * fragment.a;
#endif
    float visibility = 1.0;
    if (fogParams.w != 0) {
        float d = distanceToEye * fogParams.z;
        visibility = fogParams.w == 9729 ? (fogParams.y - distanceToEye) / max(fogParams.y - fogParams.x, 0.0001)
                         : exp(fogParams.w == 2049 ? -d*d : -d);
#ifdef GBUFFER
        skyEnergy.rgb *= clamp(visibility, 0, 1);
        localEnergy.rgb *= clamp(visibility, 0, 1);
#endif
#ifdef HDR_WATER
        vec3 ray = normalize(gridPosition - grid.offset.xyz - grid.inverseView[3].xyz);
        vec3 air = scatteredSky(ray, celestial(draw.environment.x), draw.environment.y, draw.environment.z);
        vec3 haze = filmic(air * imageLoad(exposure, ivec2(0)).r, draw.settings.y > 0.0);
        fragment.rgb = mix(haze, fragment.rgb, clamp(visibility, 0, 1));
#else
        fragment.rgb = mix(fog.rgb, fragment.rgb, clamp(visibility, 0, 1));
#endif
    }
#if defined(CINEMATIC) && defined(GBUFFER)
    recordReceiver(geometric, base.rgb, clamp(visibility, 0, 1));
#elif defined(GBUFFER)
    if (surface.w >= 2048.0) {
        // RGB565 in the two unused energy alpha channels. Apply fog and transparency once.
        vec3 diffuse = clamp(base.rgb * fragment.a * clamp(visibility, 0, 1), 0.0, 1.0);
        uvec3 c = uvec3(round(diffuse * vec3(31, 63, 31)));
        uint rgb = c.x | (c.y << 5) | (c.z << 11);
        skyEnergy.a = float(rgb & 255u) / 255.0;
        localEnergy.a = float(rgb >> 8) / 255.0;
    }
#endif
}
#endif
