#version 330
#extension GL_ARB_separate_shader_objects : require

// DVR: converts the game picture to one plane of NV12 (BT.709, limited range), flipped to top-down rows so the
// read-back bytes can go to the encoder as they are. Minecraft 26.x flavor; dvr_nv12_legacy.fsh is the same for 1.21.x.
// Without CHROMA: the Y plane (target W x H). With CHROMA: the interleaved UV plane (target W x H/2, U at even
// columns, V at odd ones); each U/V pair covers a 2x2 block, which one bilinear tap at its center averages.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const vec3 Y_COEF = vec3(0.2126, 0.7152, 0.0722) * (219.0 / 255.0);
const vec3 U_COEF = vec3(-0.114572, -0.385428, 0.5) * (224.0 / 255.0);
const vec3 V_COEF = vec3(0.5, -0.454153, -0.045847) * (224.0 / 255.0);

void main() {
#ifdef CHROMA
    // One target column is 1/W of the picture; the pair's center is at the odd column boundary.
    float column = dFdx(texCoord.x);
    float centerX = (floor(gl_FragCoord.x * 0.5) * 2.0 + 1.0) * column;
    vec3 rgb = texture(InSampler, vec2(centerX, 1.0 - texCoord.y)).rgb;
    bool isV = fract(floor(gl_FragCoord.x) * 0.5) > 0.25;
    float value = 128.0 / 255.0 + dot(rgb, isV ? V_COEF : U_COEF);
#else
    vec3 rgb = texture(InSampler, vec2(texCoord.x, 1.0 - texCoord.y)).rgb;
    float value = 16.0 / 255.0 + dot(rgb, Y_COEF);
#endif
    fragColor = vec4(value, 0.0, 0.0, 1.0);
}
