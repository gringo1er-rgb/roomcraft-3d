package com.roomcraft.scanner.viewer3d

import android.opengl.GLES30

/**
 * OpenGL ES 3.0 shader program with warm architectural lighting,
 * subtle floor/ceiling ambient occlusion, and optional 2D tiling textures.
 */
class LitShaderProgram {

    var programId: Int = 0
        private set

    var aPos = 0
    var aNormal = 0
    var aUv = 0
    var aColor = 0

    var uMvp = 0
    var uModel = 0
    var uUseTexture = 0
    var uTexture = 0
    var uAlpha = 0
    var uLightDir = 0

    fun create() {
        val vs = """
            #version 300 es
            uniform mat4 uMvp;
            uniform mat4 uModel;
            in vec3 aPos;
            in vec3 aNormal;
            in vec2 aUv;
            in vec3 aColor;

            out vec3 vNormal;
            out vec2 vUv;
            out vec3 vColor;
            out vec3 vWorldPos;

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = mat3(uModel) * aNormal;
                vUv = aUv;
                vColor = aColor;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision mediump float;
            uniform int uUseTexture;
            uniform sampler2D uTexture;
            uniform float uAlpha;
            uniform vec3 uLightDir;

            in vec3 vNormal;
            in vec2 vUv;
            in vec3 vColor;
            in vec3 vWorldPos;

            out vec4 fragColor;

            void main() {
                vec3 n = normalize(vNormal);
                vec3 l1 = normalize(uLightDir);
                vec3 l2 = normalize(vec3(-0.6, 0.75, -0.5));

                float diff1 = max(dot(n, l1), 0.0);
                float diff2 = max(dot(n, l2), 0.0) * 0.35;
                float hemi = (n.y * 0.5 + 0.5) * 0.25 + 0.36;

                // Subtle contact darkening near floor (y ~ 0) for architectural depth
                float floorAo = mix(0.84, 1.0, smoothstep(0.0, 0.38, vWorldPos.y));

                vec3 baseColor = vColor;
                if (uUseTexture == 1) {
                    vec3 tex = texture(uTexture, vUv).rgb;
                    baseColor = tex;
                }

                vec3 lit = baseColor * (hemi + diff1 * 0.52 + diff2) * floorAo;
                fragColor = vec4(clamp(lit, 0.0, 1.0), uAlpha);
            }
        """.trimIndent()

        val vsId = compile(GLES30.GL_VERTEX_SHADER, vs)
        val fsId = compile(GLES30.GL_FRAGMENT_SHADER, fs)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vsId)
        GLES30.glAttachShader(programId, fsId)
        GLES30.glLinkProgram(programId)
        GLES30.glDeleteShader(vsId)
        GLES30.glDeleteShader(fsId)

        aPos = GLES30.glGetAttribLocation(programId, "aPos")
        aNormal = GLES30.glGetAttribLocation(programId, "aNormal")
        aUv = GLES30.glGetAttribLocation(programId, "aUv")
        aColor = GLES30.glGetAttribLocation(programId, "aColor")

        uMvp = GLES30.glGetUniformLocation(programId, "uMvp")
        uModel = GLES30.glGetUniformLocation(programId, "uModel")
        uUseTexture = GLES30.glGetUniformLocation(programId, "uUseTexture")
        uTexture = GLES30.glGetUniformLocation(programId, "uTexture")
        uAlpha = GLES30.glGetUniformLocation(programId, "uAlpha")
        uLightDir = GLES30.glGetUniformLocation(programId, "uLightDir")
    }

    private fun compile(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        return id
    }
}
