#version 150

uniform sampler2D Sampler0;
// GUI 坐标（左上为原点，单位与屏幕上的 GUI 像素一致）
uniform vec2 RegionOrigin;
uniform vec2 RegionSize;
uniform vec2 Circle;
uniform vec2 BlurStep;
uniform float Radius;
uniform float Opacity;

in vec2 texCoord0;

out vec4 fragColor;

vec3 texAt(vec2 uv) {
    return texture(Sampler0, clamp(uv, 0.0, 1.0)).rgb;
}

void main() {
    // texCoord：u 从左到右，v 从下到上；换回 GUI 坐标判断圆形范围
    vec2 gui = RegionOrigin + vec2(texCoord0.x * RegionSize.x, (1.0 - texCoord0.y) * RegionSize.y);
    float d = distance(gui, Circle);
    float mask = 1.0 - smoothstep(Radius - 1.4, Radius, d);
    if (mask <= 0.001) {
        discard;
    }

    vec2 s = BlurStep;
    vec3 c = texAt(texCoord0) * 0.20;
    c += (texAt(texCoord0 + vec2(s.x, 0.0)) + texAt(texCoord0 - vec2(s.x, 0.0))
        + texAt(texCoord0 + vec2(0.0, s.y)) + texAt(texCoord0 - vec2(0.0, s.y))) * 0.12;
    c += (texAt(texCoord0 + s * vec2(0.7, 0.7)) + texAt(texCoord0 + s * vec2(-0.7, 0.7))
        + texAt(texCoord0 + s * vec2(0.7, -0.7)) + texAt(texCoord0 + s * vec2(-0.7, -0.7))) * 0.06;
    c += (texAt(texCoord0 + s * vec2(2.0, 0.0)) + texAt(texCoord0 - s * vec2(2.0, 0.0))
        + texAt(texCoord0 + s * vec2(0.0, 2.0)) + texAt(texCoord0 - s * vec2(0.0, 2.0))) * 0.02;

    // 极淡的冷白磨砂罩：保留真实画面颜色，只让玻璃有一点点奶白感
    c = mix(c, vec3(0.93, 0.97, 1.0), 0.05);
    fragColor = vec4(c, mask * Opacity);
}
