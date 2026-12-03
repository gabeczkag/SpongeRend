#version 330

uniform sampler2D CurrentSampler;
uniform sampler2D PreviousSampler;

layout(std140) uniform BlendConfig {
    float Alpha;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 current = texture(CurrentSampler, texCoord);
    vec4 previous = texture(PreviousSampler, texCoord);
    vec2 texel = 1.0 / vec2(textureSize(PreviousSampler, 0));

    // Slight 5-tap blur on the previous frame: the "TV motion" softness.
    vec4 blurred = previous * 2.0;
    blurred += texture(PreviousSampler, texCoord + vec2(texel.x, 0.0));
    blurred += texture(PreviousSampler, texCoord - vec2(texel.x, 0.0));
    blurred += texture(PreviousSampler, texCoord + vec2(0.0, texel.y));
    blurred += texture(PreviousSampler, texCoord - vec2(0.0, texel.y));
    blurred /= 6.0;

    // Only blend where the image actually changed. A static scene stays sharp;
    // moving edges get the soft "in-between" look instead of a global smear.
    float diff = dot(abs(current.rgb - previous.rgb), vec3(0.299, 0.587, 0.114));
    // Band-pass: blend normal camera motion, but skip teleports/cuts where the
    // whole frame changes at once (they would leave a full-screen double image).
    float motion = smoothstep(0.01, 0.08, diff) * (1.0 - smoothstep(0.30, 0.55, diff));

    // First frame after a clear has alpha 0: do not darken it.
    float weight = Alpha * motion * smoothstep(0.0, 0.1, previous.a);
    fragColor = mix(current, blurred, weight);
}
