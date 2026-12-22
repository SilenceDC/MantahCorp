#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Size;

// Where this point is, in blocks from the middle of the floor.
out vec3 spot;

void main() {
    spot = Position * Size;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
