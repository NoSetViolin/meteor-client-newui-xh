import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/**
 * Real GPU checks using the shipped shader, plus optional copy + effect GPU timing.
 * Synthetic inputs deliberately isolate depth/color behavior; these are not in-game FPS results.
 */
public class NightModeShaderCheck {
    private static int effect, copy, vao, vbo, fbo, ubo, source, depth, snapshot, output, width, height, checks;
    private static final float[] data = new float[32];
    private static final Matrix4f projection = new Matrix4f();
    private static final Path SHADERS = Path.of("src/main/resources/assets/meteor-client/shaders");

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        GLFWErrorCallback errors = GLFWErrorCallback.createPrint(System.err);
        errors.set();
        if (!glfwInit()) throw new AssertionError("GLFW initialization failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(256, 256, "NightMode regression", 0, 0);
        if (window == 0) throw new AssertionError("Cannot create a hidden OpenGL context");
        try {
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println("GPU: " + glGetString(GL_RENDERER));
            System.out.println("OpenGL: " + glGetString(GL_VERSION));
            effect = program("night_mode.fsh");
            copy = program("passthrough.fsh");
            int block = glGetUniformBlockIndex(effect, "NightData");
            require("std140 block is 128 bytes", glGetActiveUniformBlocki(effect, block, GL_UNIFORM_BLOCK_DATA_SIZE) == 128);
            glUniformBlockBinding(effect, block, 0);
            glUseProgram(effect);
            glUniform1i(glGetUniformLocation(effect, "u_Texture"), 0);
            glUniform1i(glGetUniformLocation(effect, "u_Depth"), 1);
            glUseProgram(copy);
            glUniform1i(glGetUniformLocation(copy, "u_Texture"), 0);
            vao = glGenVertexArrays();
            vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, new float[]{-1, -1, 1, -1, 1, 1, -1, 1}, GL_STATIC_DRAW);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 2, GL_FLOAT, false, 8, 0);
            fbo = glGenFramebuffers();
            ubo = glGenBuffers();
            glBindBufferBase(GL_UNIFORM_BUFFER, 0, ubo);
            resize(256, 256);
            regressions();
            require("no OpenGL errors", glGetError() == GL_NO_ERROR);
            System.out.println("PASS: " + checks + " NightMode GPU assertions.");
            int seconds = args.length == 0 ? 0 : Integer.parseInt(args[0]);
            if (seconds > 0) benchmark(seconds);
        } finally {
            glDeleteTextures(source);
            glDeleteTextures(depth);
            glDeleteTextures(snapshot);
            glDeleteTextures(output);
            glDeleteBuffers(ubo);
            glDeleteBuffers(vbo);
            glDeleteVertexArrays(vao);
            glDeleteFramebuffers(fbo);
            glDeleteProgram(effect);
            glDeleteProgram(copy);
            glfwDestroyWindow(window);
            glfwTerminate();
            errors.free();
        }
    }

    private static void regressions() {
        defaults(false);
        input(0.6f, 0.6f, 0.6f, 0.37f, 128);
        data[20] = 0;
        draw(true);
        float[] off = pixel(128, 128);
        near("zero strength preserves red", off[0], 0.6f, 0.0001f);
        near("alpha preserved", off[3], 0.37f, 0.0001f);

        data[20] = 0.65f;
        data[25] = 0;
        draw(true);
        float[] graded = pixel(128, 128);
        require("exposure darkens midtones", graded[0] < off[0] * 0.8f && graded[0] > 0.1f);
        require("default tint is blue dominant", graded[2] > graded[1] && graded[1] > graded[0]);
        float blueGreen = graded[0] - graded[1];
        data[23] = 1;
        draw(true);
        float[] purple = pixel(128, 128);
        require("violet setting increases red relative to green", purple[0] - purple[1] > blueGreen);

        defaults(false);
        data[25] = 0;
        input(1, 0.65f, 0.12f, 1, 128);
        draw(true);
        float[] warm = pixel(128, 128);
        require("warm highlights retain brightness and hue", warm[0] > 0.85f && warm[0] > warm[1] && warm[1] > warm[2]);
        input(0, 0, 0, 1, 16);
        draw(true);
        near("black is not lifted by a screen tint", pixel(128, 128)[2], 0, 0.0001f);

        defaults(false);
        input(0.6f, 0.6f, 0.6f, 1, 16);
        draw(true);
        float[] nearFog = pixel(128, 128);
        data[25] = 0;
        draw(true);
        compare("near field stays fog free", nearFog, pixel(128, 128), 0.0001f);

        data[25] = 1;
        data[28] = 0;
        input(0.6f, 0.6f, 0.6f, 1, 190);
        draw(true);
        float[] farFog = pixel(128, 128);
        data[25] = 0;
        draw(true);
        float[] farClear = pixel(128, 128);
        require("distant white fog is clearly brighter than graded terrain", farFog[0] > farClear[0] + 0.1f);
        require("distant silhouettes are not erased", farFog[0] < 0.81f);
        require("fog stays near neutral white", Math.abs(farFog[2] - farFog[0]) < 0.12f);

        defaults(true);
        data[28] = 0;
        input(0.6f, 0.6f, 0.6f, 1, 190);
        draw(true);
        compare("zero-to-one reversed depth matches negative-one-to-one", farFog, pixel(128, 128), 0.0003f);

        // Disable depth (Iris fallback) and confirm even a distant surface receives only grading.
        data[19] = 0;
        draw(true);
        compare("missing/unsupported depth falls back to grading", farClear, pixel(128, 128), 0.0003f);

        defaults(false);
        data[28] = 1;
        input(0.6f, 0.6f, 0.6f, 1, 190);
        draw(true);
        float[] noisy = readImage();
        draw(true);
        require("static camera and time produce stable fog", Arrays.equals(noisy, readImage()));
        data[28] = 0;
        draw(true);
        float[] uniform = readImage();
        float minDifference = Float.POSITIVE_INFINITY, maxDifference = Float.NEGATIVE_INFINITY;
        for (int y = 80; y < 176; y += 8) for (int x = 80; x < 176; x += 8) {
            int index = (y * width + x) * 4;
            float delta = noisy[index] - uniform[index];
            minDifference = Math.min(minDifference, delta);
            maxDifference = Math.max(maxDifference, delta);
        }
        require("noise creates broad non-uniform thickness", maxDifference - minDifference > 0.005f);

        data[28] = 1;
        data[16] = 16384 - 0.001f;
        draw(true);
        float[] beforeWrap = pixel(128, 128);
        data[16] = 0.001f;
        draw(true);
        compare("noise coordinate wrap has no seam", beforeWrap, pixel(128, 128), 0.001f);

        // The same world point seen after a lateral camera translation must keep its fog density.
        defaults(false);
        input(0.6f, 0.6f, 0.6f, 1, 160);
        draw(true);
        float[] originalPoint = pixel(128, 128);
        float shift = 2f / width * 160f / projection.m00();
        data[16] = shift;
        draw(true);
        compare("fog is world anchored across camera movement", originalPoint, pixel(127, 128), 0.0005f);

        // Test a clear-depth sky and the near-horizon direction without dividing by zero.
        defaults(false);
        input(0.4f, 0.65f, 0.9f, 1, Float.POSITIVE_INFINITY);
        draw(true);
        float[] sky = pixel(128, 128);
        require("sky grading remains finite and dark", Float.isFinite(sky[0]) && sky[2] < 0.9f && sky[0] > 0);
        data[28] = 0;
        draw(true);
        compare("sky never receives world-position noise", sky, pixel(128, 128), 0.0001f);
        float[] broadHaze = pixel(128, 180);
        data[30] = 1;
        draw(true);
        require("Aurora haze leaves the forward upper sky visible", broadHaze[0] > pixel(128, 180)[0] + .05f);
        compare("Aurora keeps white haze at the horizon", sky, pixel(128, 128), .01f);
        input(.6f,.6f,.6f,1,190);
        draw(true);
        float[] auroraTerrain = pixel(128,128);
        data[30] = 0;
        draw(true);
        compare("Narrower sky haze preserves terrain fog", auroraTerrain, pixel(128,128), .0001f);

        // Full-frame UV orientation and alpha survive the actual copy + effect sequence.
        data[20] = 0;
        float[] pattern = new float[width * height * 4];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = (y * width + x) * 4;
            pattern[i] = y < height / 2 ? 0.2f : 0.8f;
            pattern[i + 1] = x < width / 2 ? 0.3f : 0.7f;
            pattern[i + 3] = 0.4f;
        }
        upload(source, GL_RGBA32F, GL_RGBA, pattern);
        draw(true);
        near("copy keeps bottom orientation", pixel(16, 16)[0], 0.2f, 0.0001f);
        near("copy keeps top orientation", pixel(16, height - 16)[0], 0.8f, 0.0001f);
        near("copy keeps horizontal orientation", pixel(width - 16, 16)[1], 0.7f, 0.0001f);
        near("copy does not alpha blend scene twice", pixel(16, 16)[3], 0.4f, 0.0001f);
        resize(320, 180);
        defaults(false);
        input(0.6f, 0.6f, 0.6f, 1, 190);
        draw(true);
        require("resized targets render", Float.isFinite(pixel(160, 90)[0]));
    }

    private static void benchmark(int seconds) throws Exception {
        List<String> report = new ArrayList<>();
        report.add("# NightMode synthetic GPU benchmark");
        report.add("GPU: " + glGetString(GL_RENDERER));
        report.add("Two passes (scene copy + effect), RGBA8 targets, D32F depth, full-screen distant plane.");
        report.add("White-fog defaults: density 1.6, start 24 blocks, strong range 136 blocks. " + seconds + " seconds per mode.");
        report.add("Includes GPU draw work only; not Minecraft frame time, CPU overhead, or an in-game compatibility test.");
        report.add("| Resolution | Mode | Samples | GPU median ms | GPU P95 ms |");
        report.add("|---|---|---:|---:|---:|");
        int query = glGenQueries();
        for (int[] resolution : new int[][]{{1920, 1080}, {2560, 1440}}) {
            resize(resolution[0], resolution[1]);
            // Match the runtime's usual color format rather than the float regression targets.
            for (int texture : new int[]{source, snapshot, output}) upload(texture, GL_RGBA8, GL_RGBA, null);
            defaults(false);
            data[26] = 24;
            data[27] = 136;
            input(0.6f, 0.6f, 0.6f, 1, 190, GL_RGBA8);
            for (String mode : new String[]{"disabled", "grading", "grading + fog"}) {
                data[25] = mode.equals("grading + fog") ? 1.6f : 0;
                boolean enabled = !mode.equals("disabled");
                for (int i = 0; i < 100; i++) draw(enabled);
                glFinish();
                List<Double> samples = new ArrayList<>();
                long until = System.nanoTime() + seconds * 1_000_000_000L;
                do {
                    glBeginQuery(GL_TIME_ELAPSED, query);
                    draw(enabled);
                    glEndQuery(GL_TIME_ELAPSED);
                    samples.add(glGetQueryObjectui64(query, GL_QUERY_RESULT) * 1e-6);
                } while (System.nanoTime() < until);
                samples.sort(Double::compare);
                String row = String.format("| %dx%d | %s | %d | %.4f | %.4f |",
                    width, height, mode, samples.size(), samples.get(samples.size() / 2),
                    samples.get(Math.min(samples.size() - 1, (int) (samples.size() * 0.95))));
                report.add(row);
                System.out.println(row);
            }
        }
        glDeleteQueries(query);
        Path result = Path.of("build/reports/night-mode-gpu.md");
        Files.createDirectories(result.getParent());
        Files.write(result, report);
        System.out.println("Report: " + result.toAbsolutePath());
    }

    private static void defaults(boolean zeroToOne) {
        Arrays.fill(data, 0);
        projection.setPerspective((float) Math.toRadians(70), (float) width / height, 1024, 0.05f, zeroToOne);
        new Matrix4f(projection).invert().get(data);
        data[19] = 1;
        data[20] = 0.65f;
        data[21] = -1.15f;
        data[22] = 0.45f;
        data[23] = 0.3f;
        data[24] = 0.35f;
        data[25] = 1;
        data[26] = 64;
        data[27] = 256 * 0.85f;
        data[28] = 0.65f;
        data[29] = zeroToOne ? 1 : 0;
    }

    private static void input(float r, float g, float b, float a, float distance) {
        input(r, g, b, a, distance, GL_RGBA32F);
    }

    private static void input(float r, float g, float b, float a, float distance, int format) {
        float z = 0;
        if (Float.isFinite(distance)) {
            Vector4f point = new Vector4f(0, 0, -distance, 1).mul(projection);
            z = point.z / point.w;
            if (data[29] == 0) z = z * 0.5f + 0.5f;
        }
        float[] rgba = new float[width * height * 4];
        float[] distances = new float[width * height];
        for (int i = 0; i < distances.length; i++) {
            rgba[i * 4] = r; rgba[i * 4 + 1] = g; rgba[i * 4 + 2] = b; rgba[i * 4 + 3] = a;
            distances[i] = z;
        }
        upload(source, format, GL_RGBA, rgba);
        upload(depth, GL_DEPTH_COMPONENT32F, GL_DEPTH_COMPONENT, distances);
    }

    private static void draw(boolean enabled) {
        if (!enabled) return;
        glBindBuffer(GL_UNIFORM_BUFFER, ubo);
        glBufferData(GL_UNIFORM_BUFFER, data, GL_STREAM_DRAW);
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, width, height);
        glDisable(GL_BLEND);
        glDisable(GL_DEPTH_TEST);
        pass(copy, source, snapshot);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, depth);
        pass(effect, snapshot, output);
    }

    private static void pass(int program, int from, int to) {
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, to, 0);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, from);
        glUseProgram(program);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
    }

    private static void resize(int w, int h) {
        glDeleteTextures(source); glDeleteTextures(depth); glDeleteTextures(snapshot); glDeleteTextures(output);
        width = w; height = h;
        source = glGenTextures(); depth = glGenTextures(); snapshot = glGenTextures(); output = glGenTextures();
        for (int texture : new int[]{source, snapshot, output}) upload(texture, GL_RGBA32F, GL_RGBA, null);
        upload(depth, GL_DEPTH_COMPONENT32F, GL_DEPTH_COMPONENT, null);
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, output, 0);
        require("complete framebuffer", glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE);
    }

    private static void upload(int texture, int internalFormat, int format, float[] pixels) {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        if (pixels == null) glTexImage2D(GL_TEXTURE_2D, 0, internalFormat, width, height, 0, format, GL_FLOAT, (FloatBuffer) null);
        else glTexImage2D(GL_TEXTURE_2D, 0, internalFormat, width, height, 0, format, GL_FLOAT, pixels);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);
    }

    private static float[] pixel(int x, int y) {
        float[] rgba = new float[4];
        glReadPixels(x, y, 1, 1, GL_RGBA, GL_FLOAT, rgba);
        return rgba;
    }

    private static float[] readImage() {
        float[] result = new float[width * height * 4];
        glReadPixels(0, 0, width, height, GL_RGBA, GL_FLOAT, result);
        return result;
    }

    private static int program(String fragment) throws Exception {
        int vertex = compile(GL_VERTEX_SHADER, Files.readString(SHADERS.resolve("passthrough.vsh")));
        int pixel = compile(GL_FRAGMENT_SHADER, Files.readString(SHADERS.resolve(fragment)));
        int program = glCreateProgram();
        glAttachShader(program, vertex); glAttachShader(program, pixel);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new AssertionError(glGetProgramInfoLog(program));
        glDeleteShader(vertex); glDeleteShader(pixel);
        return program;
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new AssertionError(glGetShaderInfoLog(shader));
        return shader;
    }

    private static void compare(String label, float[] expected, float[] actual, float tolerance) {
        for (int i = 0; i < 4; i++) near(label + " channel " + i, actual[i], expected[i], tolerance);
    }

    private static void near(String label, float actual, float expected, float tolerance) {
        require(label + ": " + actual + " vs " + expected, Math.abs(actual - expected) <= tolerance);
    }

    private static void require(String label, boolean condition) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
