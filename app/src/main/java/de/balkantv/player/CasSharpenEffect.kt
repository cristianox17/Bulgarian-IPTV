package de.balkantv.player

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Lightweight Contrast Adaptive Sharpening (CAS-inspired) OpenGL ES 2.0 video effect
 * for Media3 ExoPlayer. Enhances perceived sharpness and edge clarity on SD/576p/720p
 * IPTV streams viewed on a 4K TV while clamping contrast to avoid ringing/halos.
 */
@UnstableApi
class CasSharpenEffect(
    private val sharpness: Float = 0.45f
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return CasSharpenShaderProgram(useHdr, sharpness.coerceIn(0f, 1f))
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return sharpness <= 0.01f
    }
}

@UnstableApi
private class CasSharpenShaderProgram(
    useHdr: Boolean,
    private val sharpness: Float
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private val glProgram: GlProgram
    private var texelWidth = 1f / 1280f
    private var texelHeight = 1f / 720f

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelWidth = if (inputWidth > 0) 1f / inputWidth.toFloat() else 1f / 1280f
        texelHeight = if (inputHeight > 0) 1f / inputHeight.toFloat() else 1f / 720f
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
            glProgram.setFloatsUniform("uTexelSize", floatArrayOf(texelWidth, texelHeight))
            glProgram.setFloatUniform("uSharpness", sharpness)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        // 5-tap Contrast Adaptive Sharpening (CAS-inspired) tuned for live IPTV streams
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uSharpness;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 cSample = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 c = cSample.rgb;
                vec3 n = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, -uTexelSize.y)).rgb;
                vec3 s = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0,  uTexelSize.y)).rgb;
                vec3 w = texture2D(uTexSampler, vTexSamplingCoord + vec2(-uTexelSize.x, 0.0)).rgb;
                vec3 e = texture2D(uTexSampler, vTexSamplingCoord + vec2( uTexelSize.x, 0.0)).rgb;

                vec3 minRGB = min(c, min(min(n, s), min(w, e)));
                vec3 maxRGB = max(c, max(max(n, s), max(w, e)));

                // Contrast-adaptive weight: stronger on soft details, gentler on high-contrast edges
                vec3 amp = clamp(min(minRGB, 1.0 - maxRGB) / max(maxRGB, vec3(0.001)), 0.0, 1.0);
                amp = sqrt(amp);

                float peak = -1.0 / mix(8.0, 5.0, uSharpness);
                vec3 weight = amp * peak;

                vec3 sharpened = (c + (n + s + w + e) * weight) / (1.0 + 4.0 * weight);
                gl_FragColor = vec4(clamp(sharpened, 0.0, 1.0), cSample.a);
            }
        """
    }
}
