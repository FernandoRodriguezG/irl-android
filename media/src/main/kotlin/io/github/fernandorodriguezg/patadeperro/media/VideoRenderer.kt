package io.github.fernandorodriguezg.patadeperro.media

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.FutureTask

/**
 * Draws every camera frame with OpenGL, on the preview and on the encoder. Widgets and effects will be drawn
 * here too.
 *
 * OpenGL ties its state to one thread, so all the work happens in a thread of its own. The public functions
 * can be called from any thread.
 */
class VideoRenderer : AutoCloseable {
    private val thread = HandlerThread("VideoRenderer").apply { start() }
    private val handler = Handler(thread.looper)

    private lateinit var egl: Egl
    private lateinit var texture: SurfaceTexture
    private var program = 0
    private val textureMatrix = FloatArray(16)
    private var inputSize = VideoSize(16, 9)
    private var displayRotation = 0
    private var deviceRotation: Int? = null
    private var preview: Output? = null
    private var encoder: Output? = null
    private var lastEncodedTime = 0L
    private var isClosed = false
    private var hasFrame = false

    /** Where the camera has to write its frames. */
    val input: Surface

    init {
        input = runAndWait {
            egl = Egl()
            egl.makeCurrent(egl.offscreen)
            program = createProgram()
            texture = SurfaceTexture(createTexture())
            texture.setOnFrameAvailableListener({ onFrame() }, handler)
            Surface(texture)
        }
    }

    /** Whether the picture for the encoder is taller than wide, as the user holds the device now. */
    val isPortrait: Boolean
        get() = runAndWait { uprightSize(pictureSize(), encoderRotation()).let { it.height > it.width } }

    /** The size of the frames, as the camera delivers them. */
    fun setInputSize(size: VideoSize) = update {
        inputSize = size
        hasFrame = false
        texture.setDefaultBufferSize(size.width, size.height)
    }

    /** How far the screen has turned from its natural orientation: 0, 90, 180 or 270 degrees. */
    fun setDisplayRotation(degrees: Int) {
        handler.post {
            displayRotation = degrees
            drawPreview()
        }
    }

    /**
     * How the user holds the device, see [deviceRotation]. Viewers must see an upright picture even if the
     * screen does not turn. Until this is known, the encoder follows the screen.
     */
    fun setDeviceRotation(degrees: Int) = update { deviceRotation = degrees }

    /** Draws to [surface] from now on, or nowhere if null. Afterwards the old surface is no longer in use. */
    fun setPreview(surface: Surface?, size: VideoSize) = update {
        preview = replace(preview, surface, size)
        drawPreview()
    }

    /** Like [setPreview], for the input surface of an encoder. It gets each camera frame once. */
    fun setEncoder(surface: Surface?, size: VideoSize) = update {
        encoder = replace(encoder, surface, size)
        lastEncodedTime = 0
    }

    override fun close() {
        update {
            isClosed = true
            preview = replace(preview, null, inputSize)
            encoder = replace(encoder, null, inputSize)
            input.release()
            texture.release()
            egl.close()
        }
        thread.quitSafely()
    }

    private fun replace(current: Output?, surface: Surface?, size: VideoSize): Output? {
        if (current != null && current.surface == surface) {
            return current.copy(size = size)
        }
        egl.makeCurrent(egl.offscreen)
        current?.let { egl.destroySurface(it.eglSurface) }
        return surface?.let { Output(it, egl.createWindowSurface(it), size) }
    }

    private fun onFrame() {
        if (isClosed) {
            return
        }
        // Without this the camera would run out of buffers, so it also happens without an output.
        texture.updateTexImage()
        texture.getTransformMatrix(textureMatrix)
        hasFrame = true
        drawForEncoder()
        drawPreview()
    }

    private fun drawForEncoder() {
        val output = encoder ?: return
        val time = toMonotonicTime(texture.timestamp, System.nanoTime(), SystemClock.elapsedRealtimeNanos())
        // Encoders fail if time goes back, which can happen when the user switches cameras.
        if (time > lastEncodedTime) {
            lastEncodedTime = time
            draw(output, encoderRotation(), time)
        }
    }

    private fun drawPreview() {
        preview?.let { draw(it, displayRotation, time = null) }
    }

    private fun draw(output: Output, rotation: Int, time: Long?) {
        egl.makeCurrent(output.eglSurface)
        GLES20.glViewport(0, 0, output.size.width, output.size.height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (hasFrame) {
            drawFrame(output.size, rotation)
        }
        time?.let { egl.setTime(output.eglSurface, it) }
        if (!egl.swapBuffers(output.eglSurface)) {
            // The surface can disappear just before Android tells us so.
            Log.w("VideoRenderer", "Could not show the frame")
        }
    }

    private fun drawFrame(outputSize: VideoSize, rotation: Int) {
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "matrix"), 1, false, textureMatrix, 0)
        setAttribute("position", quadPositions(pictureSize(), rotation, outputSize))
        setAttribute("corner", TEXTURE_CORNERS)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun encoderRotation() = deviceRotation ?: displayRotation

    private fun pictureSize() = if (isSideways(textureMatrix)) inputSize.rotated() else inputSize

    private fun setAttribute(name: String, values: FloatArray) {
        val location = GLES20.glGetAttribLocation(program, name)
        GLES20.glEnableVertexAttribArray(location)
        GLES20.glVertexAttribPointer(location, 2, GLES20.GL_FLOAT, false, 0, values.toBuffer())
    }

    private fun <T> runAndWait(block: () -> T): T {
        val task = FutureTask(block)
        check(handler.post(task)) { "The renderer is closed" }
        return task.get()
    }

    /** Does nothing if the renderer is closed, because a camera or encoder may stop a moment later. */
    private fun update(block: () -> Unit) {
        val task = FutureTask { if (!isClosed) block() }
        if (handler.post(task)) {
            task.get()
        }
    }

    private data class Output(val surface: Surface, val eglSurface: EGLSurface, val size: VideoSize)

    private companion object {
        val TEXTURE_CORNERS = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
    }
}

/** EGL connects OpenGL with Android surfaces. */
private class Egl : AutoCloseable {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext

    /** OpenGL always needs a current surface, also when there is no preview. */
    val offscreen: EGLSurface

    init {
        check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)) { "EGL is not available" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val configAttributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE,
        )
        EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, IntArray(1), 0)
        config = checkNotNull(configs[0]) { "No EGL configuration" }
        val contextAttributes = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttributes, 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "No OpenGL context" }
        val size = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        offscreen = EGL14.eglCreatePbufferSurface(display, config, size, 0)
    }

    fun createWindowSurface(surface: Surface): EGLSurface {
        val result = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(result != null && result != EGL14.EGL_NO_SURFACE) { "Could not draw to the surface" }
        return result
    }

    fun destroySurface(surface: EGLSurface) {
        EGL14.eglDestroySurface(display, surface)
    }

    fun makeCurrent(surface: EGLSurface) {
        EGL14.eglMakeCurrent(display, surface, surface, context)
    }

    /** The encoder copies this time to the encoded frame. */
    fun setTime(surface: EGLSurface, nanoseconds: Long) {
        EGLExt.eglPresentationTimeANDROID(display, surface, nanoseconds)
    }

    fun swapBuffers(surface: EGLSurface): Boolean = EGL14.eglSwapBuffers(display, surface)

    override fun close() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        destroySurface(offscreen)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }

    private companion object {
        /** Asks for a pixel format that video encoders accept. Android documents it but has no constant. */
        const val EGL_RECORDABLE_ANDROID = 0x3142
    }
}

private const val VERTEX_SHADER = """
attribute vec2 position;
attribute vec2 corner;
uniform mat4 matrix;
varying vec2 point;
void main() {
    gl_Position = vec4(position, 0.0, 1.0);
    point = (matrix * vec4(corner, 0.0, 1.0)).xy;
}
"""

private const val FRAGMENT_SHADER = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 point;
uniform samplerExternalOES frame;
void main() {
    gl_FragColor = texture2D(frame, point);
}
"""

private fun createProgram(): Int {
    val program = GLES20.glCreateProgram()
    for ((type, source) in listOf(
        GLES20.GL_VERTEX_SHADER to VERTEX_SHADER,
        GLES20.GL_FRAGMENT_SHADER to FRAGMENT_SHADER,
    )) {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        GLES20.glAttachShader(program, shader)
    }
    GLES20.glLinkProgram(program)
    val status = IntArray(1)
    GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
    check(status[0] == GLES20.GL_TRUE) { "Shader error: ${GLES20.glGetProgramInfoLog(program)}" }
    return program
}

private fun createTexture(): Int {
    val ids = IntArray(1)
    GLES20.glGenTextures(1, ids, 0)
    val target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
    GLES20.glBindTexture(target, ids[0])
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    return ids[0]
}

private fun FloatArray.toBuffer(): FloatBuffer =
    ByteBuffer.allocateDirect(size * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .also {
            it.put(this)
            it.position(0)
        }
