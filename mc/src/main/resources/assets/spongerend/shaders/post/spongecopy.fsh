#version 330

uniform sampler2D InSampler;
uniform sampler2D GuardSampler;

layout(std140) uniform CopyConfig {
    float GuardWeight;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 color = texture(InSampler, texCoord);
    // Zero-weight sample used only to order this pass after the pass that
    // writes GuardSampler. The uniform keeps the compiler from removing it.
    vec4 guard = texture(GuardSampler, texCoord);
    fragColor = color + guard * GuardWeight;
}
