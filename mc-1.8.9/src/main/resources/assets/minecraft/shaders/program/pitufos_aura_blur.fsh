#version 120

uniform sampler2D DiffuseSampler;
uniform vec2 Direction;

varying vec2 texCoord;
varying vec2 oneTexel;

const int REACH = 10;

// Gauss blur. The colour is weighted with its alpha, so the empty screen does not darken it.
void main() {
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = -REACH; i <= REACH; i++) {
        float weight = exp(-float(i * i) / 32.0);
        vec4 color = texture2D(DiffuseSampler, texCoord + oneTexel * Direction * float(i));
        sum += vec4(color.rgb * color.a, color.a) * weight;
        total += weight;
    }
    gl_FragColor = vec4(sum.a > 0.0 ? sum.rgb / sum.a : vec3(0.0), sum.a / total);
}
