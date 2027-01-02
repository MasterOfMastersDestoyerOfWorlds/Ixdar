#version 300 es
precision highp float;

const float PI = 3.14159265;

// What a material is at one point of the surface. Base colour is linear; the normal is in the
// model's own space inside a surface function and in view space once it is lit.
struct Surface {
    vec3 baseColor;
    float metallic;
    float roughness;
    vec3 normal;
};

// ShaderBranchInjector inserts a call here for the selected statement's value.
#ifdef SHOWS_VALUE
// The value as a colour, its alpha 1 once the statement has run at this pixel; the last run stays.
vec4 shownValue = vec4(0.0);

// Black 0 to white 1; below 0 turns blue and above 1 orange, so neither passes for an end.
void showValue(float value) {
    vec3 grey = mix(vec3(clamp(value, 0.0, 1.0)), vec3(0.1, 0.3, 1.0), clamp(-value, 0.0, 1.0));
    shownValue = vec4(mix(grey, vec3(1.0, 0.45, 0.0), clamp(value - 1.0, 0.0, 1.0)), 1.0);
}

void showValue(bool value) {
    showValue(value ? 1.0 : 0.0);
}

// A linear colour, as the base-colour look shows one.
void showValue(vec3 value) {
    shownValue = vec4(pow(clamp(value, 0.0, 1.0), vec3(1.0 / 2.2)), 1.0);
}

void showValue(vec2 value) {
    shownValue = vec4(clamp(value, 0.0, 1.0), 0.0, 1.0);
}

// A relief by its height w: -1 black, 0 mid grey, 1 white.
void showValue(vec4 value) {
    shownValue = vec4(vec3(clamp(0.5 + 0.5 * value.w, 0.0, 1.0)), 1.0);
}

// Whole numbers get a shade each, neighbours far apart.
void showValue(ivec4 value) {
    shownValue = vec4(fract(vec3(value.xyz) * 0.618034 + 0.2), 1.0);
}

void showValue(int value) {
    showValue(ivec4(value));
}

void showValue(uint value) {
    showValue(ivec4(int(value)));
}

void showValue(ivec2 value) {
    showValue(ivec4(value, 0, 0));
}

void showValue(ivec3 value) {
    showValue(ivec4(value, 0));
}

void showNormal(vec3 value) {
    shownValue = vec4(value * 0.5 + 0.5, 1.0);
}
#endif

// The optional studioLighting function receives shadowed intensities and model-space geometry.
struct StudioLight {
    float key;
    float sky;
    vec3 position;
    vec3 normal;
    vec2 pixel;
    vec3 background;
};
vec2 shadowVisibility(float keyFalloff, float skyFalloff);

// SurfaceSource replaces the next line with a material's own surface function and the files it
// includes. They sit above every input so that a function can read none of them.
// SURFACE_FUNCTION

in vec3 Normal;
in vec2 TexCoords;
in vec3 ViewPosition;
in vec3 ModelPosition;
in vec3 ModelNormal;
in float vScalar;
out vec4 FragColor;

uniform sampler2D albedoTex;
uniform vec4 solidColor;
uniform bool useTexture;
uniform vec3 lightDir;
uniform vec3 emissiveColor;
uniform float emissiveStrength;
uniform float rimStrength;
uniform mat4 model;
uniform mat4 view;
uniform mat4 projection;

// SurfaceLook.Colour ordinal: 0 surface, 1 texture, 2 clay, 3 curvature, 4 field, 5 metallic,
// 6 roughness, 7 normal.
uniform int colourSource;
// SurfaceLook.Light ordinal: 0 view, 1 clay, 2 soft clay, 3 studio, 4 highlights, 5 unlit.
uniform int lighting;
uniform vec3 clayColor;
// The clay lights key straight from the camera instead of from its upper left.
uniform bool headlight;
// Bounding radius of the mesh, so curvature reads the same at any model scale.
uniform float meshRadius;
// A field look's range: values outside it clamp to the ramp's ends.
uniform float scalarMin;
uniform float scalarMax;

// The material of the faces being drawn (MeshMaterials.bind); solidColor is its base colour.
uniform float metallicFactor;
uniform float roughnessFactor;
uniform bool hasBaseColorMap;
uniform bool hasMetallicRoughnessMap;
uniform bool hasNormalMap;
uniform sampler2D metallicRoughnessTex;
uniform sampler2D normalTex;
// World size of one repeat of the maps, box-projected; 0 samples them at the mesh's own UVs.
uniform float projectionSize;
// The label a surface function is told the faces carry, as its LABEL_ constants number them.
uniform int surfaceLabel;

// The worn Palette's scalar ramp, low to high, at evenly spaced stops.
const int RAMP_STOPS = 4;
uniform vec4 rampColors[RAMP_STOPS];

const float DISPLAY_GAMMA = 2.2;

// View-space light directions: they follow the camera, so no view is lit from behind.
const vec3 KEY_LIGHT = vec3(-0.45, 0.55, 0.70);
const vec3 FILL_LIGHT = vec3(0.55, -0.25, 0.80);
const vec3 CAVITY_COLOR = vec3(0.16, 0.18, 0.28);
const vec3 RIDGE_COLOR = vec3(1.0, 0.97, 0.90);
// Mean curvature times the mesh radius at which the cavity/ridge ramp is half saturated.
const float CURVATURE_HALF_SATURATION = 6.0;

// The studio, in linear radiance: a white matte surface facing only the key reflects KEY_RADIANCE.
const vec3 KEY_RADIANCE = vec3(1.50, 1.45, 1.36);
const vec3 FILL_RADIANCE = vec3(0.26, 0.30, 0.38);
const vec3 STUDIO_ZENITH = vec3(1.15, 1.30, 1.50);
const vec3 STUDIO_HORIZON = vec3(2.40, 2.45, 2.50);
const vec3 STUDIO_FLOOR = vec3(0.30, 0.28, 0.26);
// Share of the room's light that reaches a matte surface, beside the key and fill.
const float ROOM_FILL = 0.18;
// Below this a highlight is narrower than a pixel and only flickers.
const float SMOOTHEST = 0.06;
const float DIELECTRIC_REFLECTANCE = 0.04;

float clayLight(vec3 viewNormal) {
    vec3 key = headlight ? vec3(0.0, 0.0, 1.0) : normalize(KEY_LIGHT);
    float keyTerm = max(dot(viewNormal, key), 0.0);
    float fillTerm = max(dot(viewNormal, normalize(FILL_LIGHT)), 0.0);
    float sky = 0.5 + 0.5 * viewNormal.y;
    return 0.12 + 0.68 * keyTerm + 0.18 * fillTerm + 0.12 * sky;
}

// Mean curvature from screen-space derivatives: the normal's change along each pixel step,
// projected on the position's change, over that step's squared length. Positive is convex.
float meanCurvature(vec3 viewNormal) {
    vec3 stepX = dFdx(ViewPosition);
    vec3 stepY = dFdy(ViewPosition);
    float alongX = dot(dFdx(viewNormal), stepX) / max(dot(stepX, stepX), 1e-12);
    float alongY = dot(dFdy(viewNormal), stepY) / max(dot(stepY, stepY), 1e-12);
    return 0.5 * (alongX + alongY);
}

vec3 rampColor(float v) {
    float position = clamp(v, 0.0, 1.0) * float(RAMP_STOPS - 1);
    int low = min(int(position), RAMP_STOPS - 2);
    return mix(rampColors[low].rgb, rampColors[low + 1].rgb, position - float(low));
}

vec3 toLinear(vec3 display) {
    return pow(max(display, vec3(0.0)), vec3(DISPLAY_GAMMA));
}

vec3 toDisplay(vec3 radiance) {
    return pow(max(radiance, vec3(0.0)), vec3(1.0 / DISPLAY_GAMMA));
}

// Where the material's maps are sampled: each face on the plane across its dominant axis, as
// CornerUvField.boxProjection writes them into an exported file, else the mesh's UVs.
vec2 materialUv() {
    vec3 across = abs(cross(dFdx(ModelPosition), dFdy(ModelPosition)));
    vec2 plane = across.x >= across.y && across.x >= across.z ? ModelPosition.yz
            : across.y >= across.z ? ModelPosition.zx : ModelPosition.xy;
    return projectionSize > 0.0 ? plane / projectionSize : TexCoords;
}

// A normal-map sample turned into view space, the tangent frame solved from how position and UV
// change across the pixel, so meshes need no stored tangents.
vec3 mappedNormal(vec3 viewNormal, vec2 uv) {
    vec2 uvX = dFdx(uv);
    vec2 uvY = dFdy(uv);
    vec3 acrossY = cross(dFdy(ViewPosition), viewNormal);
    vec3 acrossX = cross(viewNormal, dFdx(ViewPosition));
    vec3 tangent = acrossY * uvX.x + acrossX * uvY.x;
    vec3 bitangent = acrossY * uvX.y + acrossX * uvY.y;
    float longest = max(dot(tangent, tangent), dot(bitangent, bitangent));
    vec3 relief = texture(normalTex, uv).xyz * 2.0 - 1.0;
    if (longest <= 0.0) {
        return viewNormal;
    }
    float scale = inversesqrt(longest);
    return normalize(tangent * scale * relief.x + bitangent * scale * relief.y
            + viewNormal * relief.z);
}

// The room a surface mirrors: a bright horizon fading to a dim ceiling over a dark floor, its
// edge blurred as the surface roughens. It turns with the camera, as the lights do.
vec3 studio(vec3 direction, float roughness) {
    float blur = mix(0.06, 1.0, roughness);
    float height = clamp(direction.y, 0.0, 1.0);
    vec3 above = mix(STUDIO_HORIZON, STUDIO_ZENITH, smoothstep(0.0, mix(0.6, 1.4, roughness), height));
    return mix(STUDIO_FLOOR, above, smoothstep(-blur, blur, direction.y));
}

// Cook-Torrance highlight of one light: GGX distribution and height-correlated Smith visibility
// (Walter et al. 2007; Heitz 2014) with Schlick's Fresnel.
vec3 highlight(vec3 n, vec3 toEye, vec3 toLight, vec3 reflectance, float roughness) {
    float facing = dot(n, toLight);
    if (facing <= 0.0) {
        return vec3(0.0);
    }
    vec3 halfway = normalize(toEye + toLight);
    float alpha = roughness * roughness;
    float alphaSquared = alpha * alpha;
    float nh = max(dot(n, halfway), 0.0);
    float nv = max(dot(n, toEye), 1e-3);
    float spread = nh * nh * (alphaSquared - 1.0) + 1.0;
    float distribution = alphaSquared / (PI * spread * spread);
    float visibility = 0.5 / (facing * sqrt(nv * nv * (1.0 - alphaSquared) + alphaSquared)
            + nv * sqrt(facing * facing * (1.0 - alphaSquared) + alphaSquared));
    vec3 fresnel = reflectance
            + (1.0 - reflectance) * pow(1.0 - max(dot(toEye, halfway), 0.0), 5.0);
    return distribution * visibility * fresnel * facing * PI;
}

// Share of the mirrored room a surface returns: Karis's 2014 fit of the split-sum table, ported
// from https://github.com/mrdoob/three.js (MIT), DFGApprox.
vec3 roomReflectance(vec3 reflectance, float roughness, float nv) {
    const vec4 c0 = vec4(-1.0, -0.0275, -0.572, 0.022);
    const vec4 c1 = vec4(1.0, 0.0425, 1.04, -0.04);
    vec4 r = roughness * c0 + c1;
    float a004 = min(r.x * r.x, exp2(-9.28 * nv)) * r.x + r.y;
    vec2 fit = vec2(-1.04, 1.04) * a004 + r.zw;
    return reflectance * fit.x + fit.y;
}

// Keeps base colours as authored and rolls only highlights off to white: PBR Neutral, ported from
// https://github.com/KhronosGroup/ToneMapping (Apache-2.0).
vec3 toneMapped(vec3 color) {
    const float startCompression = 0.8 - 0.04;
    const float desaturation = 0.15;
    float lowest = min(color.r, min(color.g, color.b));
    color -= lowest < 0.08 ? lowest - 6.25 * lowest * lowest : 0.04;
    float peak = max(color.r, max(color.g, color.b));
    if (peak < startCompression) {
        return color;
    }
    float room = 1.0 - startCompression;
    float newPeak = 1.0 - room * room / (peak + room - startCompression);
    color *= newPeak / peak;
    float wash = 1.0 - 1.0 / (desaturation * (peak - newPeak) + 1.0);
    return mix(color, vec3(newPeak), wash);
}

// The material here, its normal in view space: the number inputs, then whatever the material's
// surface function or its maps make of them.
Surface shadedSurface(vec3 viewNormal) {
    Surface s = Surface(toLinear(solidColor.rgb), metallicFactor, roughnessFactor, viewNormal);
#ifdef SURFACE_FUNCTION
    s.normal = normalize(ModelNormal);
    s = surface(ModelPosition, s.normal, surfaceLabel, s);
    s.baseColor = clamp(s.baseColor, 0.0, 1.0);
    s.metallic = clamp(s.metallic, 0.0, 1.0);
    s.roughness = clamp(s.roughness, 0.0, 1.0);
    s.normal = normalize(mat3(view) * transpose(inverse(mat3(model))) * s.normal);
#else
    vec2 uv = materialUv();
    if (hasBaseColorMap) {
        s.baseColor *= toLinear(texture(albedoTex, uv).rgb);
    }
    if (hasMetallicRoughnessMap) {
        vec2 roughMetal = texture(metallicRoughnessTex, uv).gb;
        s.roughness *= roughMetal.x;
        s.metallic *= roughMetal.y;
    }
    if (hasNormalMap) {
        s.normal = mappedNormal(viewNormal, uv);
    }
#endif
    return s;
}

#ifdef HAS_STUDIO_LIGHTING
uniform highp sampler2D shadowDepth;
uniform mat4 shadowKey;
uniform mat4 shadowSky;
uniform vec3 lightingBackground;

vec2 sampleLight(mat4 light, bool sky, float falloff) {
    vec3 p = (light * vec4(ModelPosition, 1.0)).xyz;
    vec3 n = normalize(mat3(light) * ModelNormal);
    if (n.z <= 0.0) return vec2(0.0);
    int side = textureSize(shadowDepth, 0).x;
    vec2 centre = p.xy * float(side);
    vec2 slope = -n.xy / max(n.z, 0.08);
    float visible = 0.0;
    float weight = 0.0;
    // Compare at the receiving plane's depth at each tap. This keeps sloped tiles clear.
    for (int y = -2; y <= 2; ++y) {
        for (int x = -2; x <= 2; ++x) {
            ivec2 cell = clamp(ivec2(centre) + ivec2(x, y), ivec2(0), ivec2(side - 1));
            vec2 delta = vec2(cell) + 0.5 - centre;
            vec4 packedDepth = texelFetch(shadowDepth, cell, 0);
            float depth = dot(sky ? packedDepth.ba : packedDepth.rg, vec2(256.0, 1.0)) / 257.0;
            float gap = (depth - p.z) * float(side) - dot(delta, slope);
            float w = max(0.0, 1.0 - dot(delta, delta) * 0.16);
            float occlusion = smoothstep(0.18, 0.85, gap);
            occlusion *= exp(-max(gap, 0.0) * falloff / float(side));
            visible += w * (1.0 - occlusion);
            weight += w;
        }
    }
    return vec2(n.z * visible / weight, visible / weight);
}

vec2 shadowVisibility(float keyFalloff, float skyFalloff) {
    return vec2(sampleLight(shadowKey, false, keyFalloff).y, sampleLight(shadowSky, true, skyFalloff).y);
}
#endif

// The looks that read the whole material: the lit studio, its highlights alone, and each channel.
vec4 materialColor(vec3 viewNormal) {
    Surface s = shadedSurface(viewNormal);
    vec3 baseColor = s.baseColor;
    vec3 surfaceNormal = s.normal;
    if (colourSource == 5) {
        return vec4(vec3(s.metallic), 1.0);
    }
    if (colourSource == 6) {
        return vec4(vec3(s.roughness), 1.0);
    }
    if (colourSource == 7) {
        return vec4(surfaceNormal * 0.5 + 0.5, 1.0);
    }
    if (lighting == 5) {
        return vec4(toDisplay(baseColor), solidColor.a);
    }
#ifdef HAS_STUDIO_LIGHTING
    if (lighting == 3) {
        StudioLight studio = StudioLight(sampleLight(shadowKey, false, 0.0).x, sampleLight(shadowSky, true, 0.0).x,
                ModelPosition, ModelNormal, gl_FragCoord.xy, lightingBackground);
        return vec4(studioLighting(s, studio), solidColor.a);
    }
#endif
    float roughness = max(s.roughness, SMOOTHEST);
    float metallic = s.metallic;
    vec3 toEye = projection[3][3] == 1.0 ? vec3(0.0, 0.0, 1.0) : normalize(-ViewPosition);
    vec3 key = headlight ? vec3(0.0, 0.0, 1.0) : normalize(KEY_LIGHT);
    vec3 fill = normalize(FILL_LIGHT);
    vec3 reflectance = mix(vec3(DIELECTRIC_REFLECTANCE), baseColor, metallic);
    vec3 color = KEY_RADIANCE * highlight(surfaceNormal, toEye, key, reflectance, roughness)
            + FILL_RADIANCE * highlight(surfaceNormal, toEye, fill, reflectance, roughness)
            + studio(reflect(-toEye, surfaceNormal), roughness)
                    * roomReflectance(reflectance, roughness, max(dot(surfaceNormal, toEye), 0.0));
    if (lighting == 3) {
        color += baseColor * (1.0 - metallic)
                * (KEY_RADIANCE * max(dot(surfaceNormal, key), 0.0)
                        + FILL_RADIANCE * max(dot(surfaceNormal, fill), 0.0)
                        + ROOM_FILL * studio(surfaceNormal, 1.0));
    }
    return vec4(toDisplay(toneMapped(color)), solidColor.a);
}

void main() {
    vec3 n = normalize(Normal);
    vec3 viewNormal = normalize(mat3(view) * n);
#ifdef SHOWS_VALUE
    shadedSurface(viewNormal);
    // Hatched where the statement never ran.
    float stripe = step(6.0, mod(gl_FragCoord.x + gl_FragCoord.y, 12.0));
    FragColor = shownValue.a > 0.0 ? shownValue : vec4(vec3(0.16 + 0.1 * stripe), 1.0);
    return;
#endif
    // Derivatives are taken before any branch, where every fragment of the quad still runs.
    float curvature = meanCurvature(viewNormal) * meshRadius;
    if (lighting >= 3) {
        FragColor = materialColor(viewNormal);
        return;
    }
    vec4 base;
    if (colourSource == 2) {
        base = vec4(clayColor, 1.0);
    } else if (colourSource == 3) {
        float ridge = 0.5 + 0.5 * curvature / (abs(curvature) + CURVATURE_HALF_SATURATION);
        base = vec4(mix(CAVITY_COLOR, RIDGE_COLOR, ridge), 1.0);
    } else if (colourSource == 4) {
        base = vec4(rampColor((vScalar - scalarMin) / max(scalarMax - scalarMin, 1e-6)), 1.0);
    } else {
        // A texture look leaves useTexture off on faces whose material has no base-colour map.
        base = useTexture ? texture(albedoTex, TexCoords) : solidColor;
    }
    if (lighting == 1) {
        FragColor = vec4(base.rgb * clayLight(viewNormal), base.a);
        return;
    }
    if (lighting == 2) {
        FragColor = vec4(base.rgb * (0.45 + 0.55 * clayLight(viewNormal)), base.a);
        return;
    }
    float diffuse = max(dot(n, normalize(-lightDir)), 0.2);
    float rim = pow(max(1.0 - viewNormal.z, 0.0), 2.0);
    vec3 emissive = emissiveColor * (emissiveStrength + rim * rimStrength);
    FragColor = vec4(base.rgb * diffuse + emissive, base.a);
}
