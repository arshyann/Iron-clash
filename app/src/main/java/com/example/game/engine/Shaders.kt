package com.example.game.engine

import android.opengl.GLES30
import android.util.Log

object Shaders {

    const val PBR_VERTEX = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uMvp;
uniform mat4 uModel;
uniform vec2 uUvScale;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;
out vec4 vClipPos;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv * uUvScale;
    vClipPos = uMvp * vec4(aPos, 1.0);
    gl_Position = vClipPos;
}
"""

    // PBR-inspired shader with metallic clearcoat, dusk hemisphere ambient,
    // procedural horizon sky reflection, planar/ray-marched wet-asphalt reflection,
    // dynamic explosion point lights, headlight beams, fog, and ACES filmic tone mapping.
    const val PBR_FRAGMENT = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
in vec4 vClipPos;

uniform sampler2D uTex;
uniform sampler2D uReflTex;
uniform int uUseTex;
uniform int uIsFloor;
uniform int uRayTrace;
uniform vec3 uColor;
uniform vec3 uEmissive;
uniform float uMetallic;
uniform float uRoughness;
uniform float uAlpha;
uniform float uTime;

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uFogColor;
uniform float uFogDensity;

// Up to 4 dynamic explosion / muzzle point lights
uniform vec4 uPointPos[4];    // xyz = pos, w = intensity
uniform vec3 uPointColor[4];

// Player & opponent headlights
uniform vec3 uHeadPos[2];
uniform vec3 uHeadDir[2];

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 sampleSkyEnv(vec3 dir) {
    float h = clamp(dir.y, 0.0, 1.0);
    vec3 horizon = vec3(0.88, 0.42, 0.16);
    vec3 mid = vec3(0.20, 0.22, 0.30);
    vec3 zenith = vec3(0.06, 0.09, 0.16);
    vec3 sky = mix(horizon, mid, smoothstep(0.0, 0.22, h));
    sky = mix(sky, zenith, smoothstep(0.18, 0.85, h));
    float sunAmt = max(dot(dir, normalize(uSunDir)), 0.0);
    sky += uSunColor * pow(sunAmt, 42.0) * 1.4;
    sky += uSunColor * pow(sunAmt, 6.0) * 0.25;
    // Industrial floodlight glow bands on horizon
    float glow = exp(-abs(dir.y) * 12.0) * 0.18;
    sky += vec3(1.0, 0.55, 0.22) * glow;
    return sky;
}

vec3 acesTone(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    vec3 baseCol = uColor;
    float localRough = uRoughness;

    if (uUseTex == 1) {
        vec4 texSample = texture(uTex, vUv);
        baseCol *= texSample.rgb;
        // Micro roughness variation driven by texture luminance (wet cracks & dark oil sheen)
        float lum = dot(texSample.rgb, vec3(0.299, 0.587, 0.114));
        if (uIsFloor == 1) {
            float puddle = smoothstep(0.32, 0.68, noise2(vWorldPos.xz * 0.045));
            localRough = mix(0.16, 0.72, puddle * 0.55 + lum * 0.45);
            // Darken wet areas slightly like real damp asphalt
            float wetness = 1.0 - localRough;
            baseCol *= mix(1.0, 0.68, wetness * 0.65);
        } else {
            localRough = clamp(uRoughness + (lum - 0.5) * 0.22, 0.08, 0.96);
        }
    }

    // Subtle crisp road surface markings painted procedurally onto the arena floor
    if (uIsFloor == 1) {
        float ax = abs(vWorldPos.x);
        float az = abs(vWorldPos.z);
        // Central crosshair concrete apron border & yellow hazard center lines
        float centerXLine = smoothstep(0.22, 0.12, abs(ax - 0.45)) * smoothstep(98.0, 95.0, az);
        float centerZLine = smoothstep(0.22, 0.12, abs(az - 0.45)) * smoothstep(98.0, 95.0, ax);
        float dashX = step(0.38, fract(vWorldPos.z * 0.16));
        float dashZ = step(0.38, fract(vWorldPos.x * 0.16));
        float roadEdgeX = smoothstep(0.30, 0.15, abs(ax - 13.0));
        float roadEdgeZ = smoothstep(0.30, 0.15, abs(az - 13.0));
        float yellowMask = max(centerXLine * dashX, centerZLine * dashZ);
        float whiteMask = max(roadEdgeX, roadEdgeZ);
        // Painted combat circle in center
        float r = length(vWorldPos.xz);
        float ring = smoothstep(0.55, 0.22, abs(r - 22.0)) * 0.6;
        vec3 paintYellow = vec3(0.86, 0.62, 0.12);
        vec3 paintWhite = vec3(0.75, 0.77, 0.79);
        baseCol = mix(baseCol, paintYellow, clamp(yellowMask * 0.75 + ring * 0.45, 0.0, 0.75));
        baseCol = mix(baseCol, paintWhite, whiteMask * 0.42);
    }

    float NdotL = max(dot(N, L), 0.0);
    float NdotV = max(dot(N, V), 0.0);

    // Pseudo-soft shadow darkening under floor near arena props / distant sun angle
    vec3 H = normalize(L + V);
    float NdotH = max(dot(N, H), 0.0);
    float shininess = mix(180.0, 10.0, localRough * localRough);
    float spec = pow(NdotH, shininess) * mix(0.25, 1.35, uMetallic);

    // Fresnel Schlick approximation
    vec3 F0 = mix(vec3(0.04), baseCol, uMetallic);
    vec3 F = F0 + (1.0 - F0) * pow(1.0 - NdotV, 5.0);

    // Hemisphere ambient lighting (cool steel sky + warm industrial bounce)
    vec3 hemi = mix(vec3(0.16, 0.13, 0.11), vec3(0.22, 0.28, 0.38), N.y * 0.5 + 0.5);
    vec3 diffuse = baseCol * (1.0 - uMetallic * 0.65) * (hemi * 0.95 + uSunColor * NdotL * 1.15);
    vec3 specular = uSunColor * spec * F * 1.65;

    // Ray-traced / Environment Reflection
    vec3 R = reflect(-V, N);
    vec3 envColor = sampleSkyEnv(R);

    if (uIsFloor == 1 && uRayTrace == 1) {
        // Real-time planar ray-traced reflection sampling with micro-roughness distortion
        vec2 ndc = (vClipPos.xy / max(vClipPos.w, 0.001)) * 0.5 + 0.5;
        vec2 distort = vec2(
            noise2(vWorldPos.xz * 0.6 + uTime * 0.05) - 0.5,
            noise2(vWorldPos.xz * 0.6 - uTime * 0.04) - 0.5
        ) * localRough * 0.025;
        vec2 reflUv = clamp(vec2(ndc.x, 1.0 - ndc.y) + distort, vec2(0.002), vec2(0.998));
        vec3 planarRefl = texture(uReflTex, reflUv).rgb;
        // Blend planar reflected scene with sky dome environment based on puddle roughness
        float reflStrength = clamp((1.0 - localRough) * 0.72, 0.08, 0.68) * (0.35 + 0.65 * pow(1.0 - NdotV, 2.5));
        // Add subtle ray-march bounce highlight from distance
        envColor = mix(envColor, planarRefl, 0.88);
        diffuse = mix(diffuse, envColor * 1.08, reflStrength * 0.78);
        specular += envColor * F * reflStrength * 0.45;
    } else if (uMetallic > 0.2 || localRough < 0.45) {
        float envFactor = mix(0.18, 0.82, uMetallic) * (1.0 - localRough * 0.7);
        // Clearcoat rim reflection for cars & glass
        float clearcoat = pow(1.0 - NdotV, 3.2) * (uRayTrace == 1 ? 0.92 : 0.48);
        specular += envColor * (F * envFactor + vec3(clearcoat * 0.26));
    }

    // Dynamic explosion & muzzle point lights
    vec3 dynLight = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float intensity = uPointPos[i].w;
        if (intensity > 0.01) {
            vec3 toLight = uPointPos[i].xyz - vWorldPos;
            float distSq = dot(toLight, toLight) + 2.0;
            float att = intensity / (1.0 + distSq * 0.045);
            vec3 Pl = normalize(toLight);
            float pDiff = max(dot(N, Pl), 0.0);
            vec3 Ph = normalize(Pl + V);
            float pSpec = pow(max(dot(N, Ph), 0.0), mix(64.0, 8.0, localRough)) * (1.0 - localRough * 0.5);
            dynLight += uPointColor[i] * att * (baseCol * pDiff * 0.9 + pSpec * 0.75);
        }
    }

    // Real vehicle headlight illumination cones on asphalt and obstacles
    for (int h = 0; h < 2; h++) {
        vec3 toFrag = vWorldPos - uHeadPos[h];
        float d = length(toFrag);
        if (d < 46.0 && d > 0.5) {
            vec3 dirToFrag = toFrag / d;
            float cone = dot(dirToFrag, normalize(uHeadDir[h]));
            float spot = smoothstep(0.76, 0.94, cone);
            float att = (1.0 - d / 46.0);
            att = att * att;
            float ndl = max(dot(N, -dirToFrag), 0.15);
            dynLight += vec3(1.0, 0.92, 0.76) * spot * att * ndl * (uIsFloor == 1 ? 1.55 : 0.95);
        }
    }

    vec3 color = diffuse + specular + dynLight + uEmissive;

    // Industrial dusk atmospheric fog
    float camDist = length(uCamPos - vWorldPos);
    float fogFactor = 1.0 - exp(-camDist * uFogDensity);
    // Warm sunset haze toward the sun direction
    float sunHaze = pow(max(dot(-V, L), 0.0), 5.0) * 0.35;
    vec3 fogCol = mix(uFogColor, vec3(0.95, 0.50, 0.22), sunHaze);
    color = mix(color, fogCol, clamp(fogFactor, 0.0, 0.88));

    // Tone mapping & gamma correction
    color = acesTone(color * 1.15);
    color = pow(color, vec3(1.0 / 2.2));

    fragColor = vec4(color, uAlpha);
}
"""

    const val SKY_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProj;
out vec3 vDir;
void main() {
    vDir = aPos;
    vec4 pos = uViewProj * vec4(aPos * 400.0, 1.0);
    gl_Position = pos.xyww;
}
"""

    const val SKY_FRAGMENT = """#version 300 es
precision highp float;
in vec3 vDir;
uniform vec3 uSunDir;
uniform float uTime;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
        mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}
float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p *= 2.05;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 dir = normalize(vDir);
    float h = clamp(dir.y, -0.05, 1.0);

    vec3 horizon = vec3(0.76, 0.34, 0.14);
    vec3 mid = vec3(0.16, 0.19, 0.28);
    vec3 zenith = vec3(0.04, 0.07, 0.13);
    vec3 col = mix(horizon, mid, smoothstep(0.0, 0.24, h));
    col = mix(col, zenith, smoothstep(0.20, 0.80, h));

    // Drifting moody dusk industrial clouds
    if (dir.y > 0.01) {
        vec2 uv = dir.xz / (dir.y + 0.18) * 1.4 + vec2(uTime * 0.008, -uTime * 0.004);
        float c = fbm(uv);
        float cloudMask = smoothstep(0.42, 0.78, c) * smoothstep(0.01, 0.18, dir.y);
        vec3 cloudCol = mix(vec3(0.14, 0.15, 0.20), vec3(0.96, 0.52, 0.24),
            pow(max(dot(dir, normalize(uSunDir)), 0.0), 3.0) * 0.7 + 0.15);
        col = mix(col, cloudCol, cloudMask * 0.65);
    }

    // Glowing low sunset sun disc
    vec3 sun = normalize(uSunDir);
    float sunDot = max(dot(dir, sun), 0.0);
    col += vec3(1.0, 0.78, 0.48) * pow(sunDot, 220.0) * 3.5;
    col += vec3(1.0, 0.48, 0.16) * pow(sunDot, 16.0) * 0.65;

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    const val PARTICLE_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aCenter;
layout(location = 1) in vec2 aCorner;
layout(location = 2) in float aSize;
layout(location = 3) in vec4 aColor;
layout(location = 4) in float aAngle;

uniform mat4 uViewProj;
uniform vec3 uCamRight;
uniform vec3 uCamUp;

out vec2 vUv;
out vec4 vColor;

void main() {
    float c = cos(aAngle);
    float s = sin(aAngle);
    vec2 rot = vec2(aCorner.x * c - aCorner.y * s, aCorner.x * s + aCorner.y * c);
    vec3 world = aCenter + (uCamRight * rot.x + uCamUp * rot.y) * aSize;
    gl_Position = uViewProj * vec4(world, 1.0);
    vUv = aCorner * 0.5 + 0.5;
    vColor = aColor;
}
"""

    const val PARTICLE_FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
in vec4 vColor;
uniform sampler2D uTex;
out vec4 fragColor;
void main() {
    vec4 t = texture(uTex, vUv);
    fragColor = t * vColor;
    if (fragColor.a < 0.01) discard;
}
"""

    const val DECAL_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in float aAlpha;
uniform mat4 uViewProj;
out vec2 vUv;
out float vAlpha;
void main() {
    gl_Position = uViewProj * vec4(aPos, 1.0);
    vUv = aUv;
    vAlpha = aAlpha;
}
"""

    const val DECAL_FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
in float vAlpha;
uniform sampler2D uTex;
out vec4 fragColor;
void main() {
    vec4 t = texture(uTex, vUv);
    fragColor = vec4(t.rgb * 0.06, t.a * vAlpha);
    if (fragColor.a < 0.01) discard;
}
"""

    fun compileProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e("IronClashShaders", "Program link failed: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("IronClashShaders", "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}
