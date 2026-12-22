#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Size;   // Of the curved part.
uniform float Wall;  // Height of the straight part.

// Where this point is, in blocks from the middle of the floor.
out vec3 spot;

void main() {
    spot = vec3(Position.x * Size.x, Position.y < 0.0 ? -24.0 : Wall + Position.y * Size.y, Position.z * Size.z);
    gl_Position = ProjMat * ModelViewMat * vec4(spot, 1.0);
}
