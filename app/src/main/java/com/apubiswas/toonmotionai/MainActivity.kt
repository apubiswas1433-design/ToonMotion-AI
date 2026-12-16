
package com.apubiswas.toonmotionai

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.content.ContentValues
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var videoView: VideoView
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var exportButton: Button

    private var inputFile: File? = null
    private var videoDuration = 0.0

    private val pickVideo =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri?.let { importVideo(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(15, 17, 27)
        window.navigationBarColor = Color.rgb(15, 17, 27)

        createEditor()
    }

    private fun createEditor() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            setBackgroundColor(Color.rgb(15, 17, 27))
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun heading(text: String) {
            content.addView(TextView(this).apply {
                this.text = text
                textSize = 21f
                setTextColor(Color.WHITE)
                setPadding(0, 18, 0, 12)
            })
        }

        fun makeButton(text: String, action: () -> Unit): Button {
            return Button(this).apply {
                this.text = text
                setOnClickListener { action() }
            }
        }

        heading("🎬 ToonMotion AI")
        heading("Professional Video Editor")

        content.addView(
            makeButton("📁 Import Video") {
                pickVideo.launch(arrayOf("video/*"))
            }
        )

        videoView = VideoView(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        content.addView(videoView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 420
            )
        )

        content.addView(makeButton("▶ Play") {
            videoView.start()
        })

        content.addView(makeButton("⏸ Pause") {
            videoView.pause()
        })

        heading("🌈 Color Studio")

        val colorOptions = arrayOf(
            "Original", "Vibrant", "Cinematic",
            "Warm", "Cool", "Vintage", "Black & White"
        )

        val colorSpinner = Spinner(this)
        colorSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            colorOptions
        )
        content.addView(colorSpinner)

        heading("✂️ Editing")

        val startInput = EditText(this).apply {
            hint = "Trim start (seconds)"
            inputType = 8194
            setText("0")
            setTextColor(Color.WHITE)
        }

        val endInput = EditText(this).apply {
            hint = "Trim end (seconds)"
            inputType = 8194
            setText("0")
            setTextColor(Color.WHITE)
        }

        content.addView(startInput)
        content.addView(endInput)

        heading("🎞️ Export Settings")

        val resolution = Spinner(this)
        resolution.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            arrayOf("720p", "1080p")
        )
        content.addView(resolution)

        progress = ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
        }

        content.addView(progress)

        status = TextView(this).apply {
            text = "Ready. Import a video to begin."
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(0, 12, 0, 12)
        }

        content.addView(status)

        exportButton = makeButton("🚀 Export MP4") {
            val start = startInput.text.toString().toDoubleOrNull() ?: 0.0
            val end = endInput.text.toString().toDoubleOrNull() ?: videoDuration

            val height = if (resolution.selectedItemPosition == 0) 720 else 1080
            val selectedColor = colorSpinner.selectedItem.toString()

            exportVideo(start, end, height, selectedColor)
        }

        content.addView(exportButton)

        heading("🎵 More Studios")
        content.addView(TextView(this).apply {
            text = "Voice Studio • Music Studio • Watermark Studio\nPremiere Pro Timeline • Effects • Text"
            setTextColor(Color.LTGRAY)
            textSize = 15f
        })

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun importVideo(uri: Uri) {
        try {
            val file = File(cacheDir, "source_video.mp4")

            contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Cannot open selected video" }
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }

            inputFile = file
            videoView.setVideoURI(uri)

            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)

            val duration = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )

            videoDuration = (duration?.toDoubleOrNull() ?: 0.0) / 1000.0
            retriever.release()

            status.text = "Video loaded: %.1f seconds".format(videoDuration)

        } catch (e: Exception) {
            status.text = "Import error: ${e.message}"
        }
    }

    private fun exportVideo(
        start: Double,
        end: Double,
        height: Int,
        color: String
    ) {
        val input = inputFile

        if (input == null || !input.exists()) {
            status.text = "Please import a video first."
            return
        }

        if (start < 0 || end <= start || end > videoDuration) {
            status.text = "Invalid trim range."
            return
        }

        val output = File(
            getExternalFilesDir("Movies"),
            "ToonMotion_Export.mp4"
        )

        val filter = when (color) {
            "Vibrant" -> "eq=saturation=1.6:contrast=1.15"
            "Cinematic" -> "eq=saturation=0.85:contrast=1.25"
            "Warm" -> "colorbalance=rs=0.08:gs=0.02"
            "Cool" -> "colorbalance=bs=0.08:rs=-0.03"
            "Vintage" -> "eq=saturation=0.7:contrast=0.9"
            "Black & White" -> "hue=s=0"
            else -> "null"
        }

        val duration = end - start

        val command =
            "-y -ss $start -i \"${input.absolutePath}\" " +
            "-t $duration " +
            "-vf \"$filter,scale=-2:$height\" " +
            "-c:v mpeg4 -q:v 5 -c:a aac -b:a 128k " +
            "\"${output.absolutePath}\""

        exportButton.isEnabled = false
        progress.isIndeterminate = true
        status.text = "Rendering started..."

        FFmpegKit.executeAsync(command) { session ->

            runOnUiThread {
                progress.isIndeterminate = false
                exportButton.isEnabled = true

                if (ReturnCode.isSuccess(session.returnCode)) {
                    progress.progress = 100
                    status.text =
                        "Export successful!\nSaved: ${output.absolutePath}"
                } else {
                    status.text =
                        "Export failed.\n${session.failStackTrace ?: session.allLogsAsString}"
                }
            }
        }
    }
}
