import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import java.nio.FloatBuffer;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Numerical GPU regression of the shipped shaders; no Minecraft install or user settings touched. */
public class MotionBlurShaderCheck {
    static final Path SHADERS = Path.of("src/main/resources/assets/meteor-client/shaders");
    static int world, hand, motion, tile, accumulate, fbo, vao, vbo, ubo, source, depth, velocity, tiles, output, checks;
    static int width = 64, height = 64;
    static final float[] data = new float[44];

    public static void main(String[] args) throws Exception {
        GLFWErrorCallback errors = GLFWErrorCallback.createPrint(System.err);
        errors.set();
        if (!glfwInit()) throw new AssertionError("GLFW");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(64, 64, "Motion regression", 0, 0);
        try {
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println("GPU: " + glGetString(GL_RENDERER));
            world = program("passthrough", "motion_world");
            hand = program("passthrough", "motion_hand");
            tile = program("passthrough", "motion_tiles");
            motion = program("motion_velocity", "motion_velocity");
            accumulate = program("passthrough", "motion_accumulate");
            vao = glGenVertexArrays(); vbo = glGenBuffers(); fbo = glGenFramebuffers(); ubo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBufferBase(GL_UNIFORM_BUFFER, 0, ubo);
            source = texture(); depth = texture(); velocity = texture(); tiles = texture(); output = texture();
            defaults();
            worldTests();
            handTests();
            accumulationTests();
            require("no GL error", glGetError() == GL_NO_ERROR);
            System.out.println("PASS: " + checks + " Motion Blur GPU assertions.");
        } finally {
            for (int p : new int[]{world, hand, tile, motion, accumulate}) glDeleteProgram(p);
            for (int t : new int[]{source, depth, velocity, tiles, output}) glDeleteTextures(t);
            glDeleteBuffers(ubo); glDeleteBuffers(vbo); glDeleteVertexArrays(vao); glDeleteFramebuffers(fbo);
            glfwDestroyWindow(window); glfwTerminate(); errors.free();
        }
    }

    static void accumulationTests() {
        width = height = 64;
        defaults();
        float[] current = new float[width * height * 4], history = new float[current.length];
        for (int i = 0; i < current.length; i += 4) { current[i + 2] = 1; current[i + 3] = 1; history[i] = 1; history[i + 3] = 1; }
        upload(source, width, height, current); upload(velocity, width, height, history);
        data[42] = 0.75f;
        drawAccumulation(velocity, output);
        near("Classic retains previous image", pixel(32,32)[0], 0.75f, 0.00001f);
        near("Classic includes current image", pixel(32,32)[2], 0.25f, 0.00001f);
        near("Classic world opacity preserved", pixel(32,32)[3], 1, 0.00001f);
        data[42] = 0;
        drawAccumulation(velocity, output);
        near("Classic reset drops old frame", pixel(32,32)[0], 0, 0.00001f);
        near("Classic reset retains current frame", pixel(32,32)[2], 1, 0.00001f);
        Arrays.fill(current, 0); upload(source, width, height, current);
        float[] persistence = new float[2];
        int test = 0;
        for (int frames : new int[]{6,24}) {
            upload(velocity, width, height, history);
            data[42] = (float)Math.pow(0.5, (0.1 / frames) / 0.039);
            int from = velocity, to = output;
            for (int frame = 0; frame < frames; frame++) {
                drawAccumulation(from, to);
                int swap = from; from = to; to = swap;
            }
            persistence[test++] = pixel(32,32)[0];
            near("premultiplied transparent trail opacity", pixel(32,32)[3], pixel(32,32)[0], 0.00001f);
        }
        near("Classic 60fps and 240fps decay match over 100ms", persistence[0], persistence[1], 0.00001f);
        near("Classic follows elapsed-time half-life", persistence[0], (float)Math.pow(0.5, 0.1/0.039), 0.00001f);
    }

    static void drawAccumulation(int from, int to) {
        uniforms(); fullscreen(); attach(to,width,height);
        glUseProgram(accumulate); bind(0,source); bind(1,from); glDrawArrays(GL_TRIANGLE_FAN,0,4);
    }

    static void defaults() {
        Arrays.fill(data, 0);
        new Matrix4f().get(data, 0);
        new Matrix4f().get(data, 16);
        data[35] = 1; data[36] = width; data[37] = height; data[38] = 8; data[39] = 12;
        data[40] = 1; data[41] = 8;
        upload(output, width, height, new float[width * height * 4]);
    }

    static void worldTests() {
        float[] image = new float[width * height * 4], z = new float[width * height * 4];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = (x + y * width) * 4;
            image[i] = x / 64f; image[i + 1] = y / 64f; image[i + 3] = 0.37f;
            z[i] = 0.5f;
        }
        upload(source, width, height, image); upload(depth, width, height, z);
        drawWorld();
        near("stationary camera red", pixel(32, 32)[0], 0.5f, 0.0001f);
        near("world alpha preserved", pixel(32, 32)[3], 0.37f, 0.0001f);
        new Matrix4f().translate(-0.25f, 0, 0).get(data, 16);
        drawWorld();
        near("8px horizontal velocity gives 4px exposure centroid", pixel(32, 32)[0], 0.5625f, 0.009f);
        near("horizontal motion preserves vertical coordinate", pixel(32, 32)[1], 0.5f, 0.0001f);
        float[] moving = pixel(32, 32);
        data[40] = 0;
        drawWorld();
        near("both clip depth conventions", pixel(32, 32)[0], moving[0], 0.0001f);
        data[35] = 0;
        drawWorld();
        near("history reset / zero exposure is exact identity", pixel(32, 32)[0], 0.5f, 0.0001f);
        data[35] = 1; data[38] = 2;
        drawWorld();
        require("radius caps displacement", pixel(32, 32)[0] < 0.53f);
        data[38] = 8;
        for (int y = 0; y < height; y++) for (int x = 33; x < width; x++) z[(x + y * width) * 4] = 0.9f;
        upload(depth, width, height, z);
        drawWorld();
        require("foreground depth edge rejects bleeding", pixel(32, 32)[0] < 0.511f);
        // With an infinite sky, translation must disappear from homogeneous reprojection.
        Arrays.fill(z, 0); upload(depth, width, height, z);
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 1, 1000, 0.05f, true);
        new Matrix4f(projection).invert().get(data, 0);
        projection.get(data, 16);
        data[32] = 10; data[40] = 1;
        drawWorld();
        near("sky ignores camera translation", pixel(32, 32)[0], 0.5f, 0.0001f);
        new Matrix4f(projection).rotateY(0.1f).get(data, 16);
        drawWorld();
        require("sky responds to rotation", Math.abs(pixel(32, 32)[0] - 0.5f) > 0.01f);
        defaults();
    }

    static void handTests() {
        float[] white = new float[width * height * 4];
        Arrays.fill(white, 1);
        upload(source, width, height, white);
        upload(velocity, width, height, new float[width * height * 4]);
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        attach(velocity, width, height);
        // A hand rectangle moved eight pixels right. Coordinates are actual homogeneous clip positions.
        float[] vertices = new float[4 * 12];
        float[][] corners = {{0,-0.25f},{0.5f,-0.25f},{0.5f,0.25f},{0,0.25f}};
        for (int i = 0; i < 4; i++) {
            int p = i * 12;
            vertices[p] = corners[i][0]; vertices[p+1] = corners[i][1]; vertices[p+2] = 0.5f; vertices[p+3] = 1;
            vertices[p+4] = corners[i][0] - 0.25f; vertices[p+5] = corners[i][1]; vertices[p+6] = 0.5f; vertices[p+7] = 1;
            vertices[p+8] = 0.5f; vertices[p+9] = 0.5f; vertices[p+10] = 1;
        }
        glBindBuffer(GL_ARRAY_BUFFER, vbo); glBufferData(GL_ARRAY_BUFFER, vertices, GL_STREAM_DRAW);
        for (int i = 0; i < 4; i++) glEnableVertexAttribArray(i);
        glVertexAttribPointer(0, 4, GL_FLOAT, false, 48, 0);
        glVertexAttribPointer(1, 4, GL_FLOAT, false, 48, 16);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, 48, 32);
        glVertexAttribPointer(3, 2, GL_FLOAT, false, 48, 40);
        uniforms(); glUseProgram(motion); bind(0, source); glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        near("real geometry produces 8px motion", pixel(40, 32)[0], 0.125f, 0.0001f);
        near("geometry mask rasterized", pixel(40, 32)[2], 1, 0.0001f);
        near("outside silhouette has no velocity", pixel(28, 32)[2], 0, 0.0001f);
        upload(tiles, 8, 8, new float[8 * 8 * 4]);
        fullscreen(); attach(tiles, 8, 8); glUseProgram(tile); bind(0, velocity); glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        near("tile reduction retains velocity", pixel(5, 4)[0], 0.125f, 0.0001f);
        float[] colors = new float[width * height * 4];
        for (int y = 24; y < 40; y++) for (int x = 32; x < 48; x++) {
            colors[(x+y*width)*4] = 1; colors[(x+y*width)*4+3] = 1;
        }
        upload(source, width, height, colors);
        drawHand();
        float[] tail = pixel(28, 32);
        require("hand trail extends outside current silhouette", tail[3] > 0.2f && tail[3] < 0.8f);
        near("premultiplied red edge has no black halo", tail[0], tail[3], 0.0001f);
        near("no reverse-side ghost", pixel(52, 32)[3], 0, 0.0001f);
        near("far background stays transparent", pixel(5, 5)[3], 0, 0.0001f);
        data[35] = 0; drawHand();
        near("reset removes previous pose trail", pixel(28, 32)[3], 0, 0.0001f);
        near("reset retains sharp current hand", pixel(40, 32)[3], 1, 0.0001f);
        data[35] = 1;
        upload(velocity, width, height, new float[width * height * 4]);
        drawHand();
        near("unmatched geometry is preserved", pixel(40, 32)[3], 1, 0.0001f);
        // Resize also exercises partial edge tiles.
        width = 73; height = 51; defaults();
        upload(source, width, height, new float[width * height * 4]);
        upload(velocity, width, height, new float[width * height * 4]);
        drawHand();
        near("resized empty hand stays empty", pixel(72, 50)[3], 0, 0.0001f);
    }

    static void drawWorld() {
        uniforms(); fullscreen(); attach(output, width, height);
        glUseProgram(world); bind(0, source); bind(1, depth); glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
    }
    static void drawHand() {
        uniforms(); fullscreen(); attach(output, width, height);
        glUseProgram(hand); bind(0, source); bind(1, velocity); bind(2, tiles); glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
    }
    static void uniforms() { glBindBuffer(GL_UNIFORM_BUFFER, ubo); glBufferData(GL_UNIFORM_BUFFER, data, GL_STREAM_DRAW); }
    static void fullscreen() {
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, new float[]{-1,-1, 1,-1, 1,1, -1,1}, GL_STREAM_DRAW);
        glEnableVertexAttribArray(0); glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0);
        for (int i = 1; i < 4; i++) glDisableVertexAttribArray(i);
    }
    static void attach(int target, int w, int h) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
        require("complete framebuffer", glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE);
        glViewport(0, 0, w, h);
    }
    static void bind(int unit, int texture) { glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_2D, texture); }
    static int texture() { return glGenTextures(); }
    static void upload(int texture, int w, int h, float[] pixels) {
        bind(0, texture); glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, w, h, 0, GL_RGBA, GL_FLOAT, pixels);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }
    static float[] pixel(int x, int y) { float[] p = new float[4]; glReadPixels(x,y,1,1,GL_RGBA,GL_FLOAT,p); return p; }
    static int program(String vertex, String fragment) throws Exception {
        int vs = compile(GL_VERTEX_SHADER, Files.readString(SHADERS.resolve(vertex + ".vsh")));
        int fs = compile(GL_FRAGMENT_SHADER, Files.readString(SHADERS.resolve(fragment + ".fsh")));
        int p = glCreateProgram(); glAttachShader(p,vs); glAttachShader(p,fs); glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new AssertionError(glGetProgramInfoLog(p));
        glDeleteShader(vs); glDeleteShader(fs);
        int block = glGetUniformBlockIndex(p, "MotionData");
        require(fragment + " uniform layout", glGetActiveUniformBlocki(p, block, GL_UNIFORM_BLOCK_DATA_SIZE) == 176);
        glUniformBlockBinding(p, block, 0); glUseProgram(p);
        glUniform1i(glGetUniformLocation(p,"u_Texture"),0);
        glUniform1i(glGetUniformLocation(p,"u_Depth"),1);
        glUniform1i(glGetUniformLocation(p,"u_Velocity"),1);
        glUniform1i(glGetUniformLocation(p,"u_Tiles"),2);
        glUniform1i(glGetUniformLocation(p,"u_History"),1);
        return p;
    }
    static int compile(int type, String text) {
        int s = glCreateShader(type); glShaderSource(s,text); glCompileShader(s);
        if (glGetShaderi(s,GL_COMPILE_STATUS)==0) throw new AssertionError(glGetShaderInfoLog(s));
        return s;
    }
    static void near(String text,float actual,float expected,float tolerance) {
        require(text + ": " + actual + " expected " + expected, Math.abs(actual-expected)<=tolerance);
    }
    static void require(String text,boolean condition) { if (!condition) throw new AssertionError(text); checks++; }
}
