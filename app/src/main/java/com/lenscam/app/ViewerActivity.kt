package com.lenscam.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import kotlin.math.abs

class ViewerActivity : ComponentActivity() {
    private var items = listOf<Pair<Uri, Boolean>>()
    private var index = 0
    private lateinit var image: ImageView
    private lateinit var video: VideoView
    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); fitsSystemWindows = true }
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        video = VideoView(this)
        info = label("", 12f)
        root.addView(image, FrameLayout.LayoutParams(-1, -1))
        root.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(info, FrameLayout.LayoutParams(-1, dp(48), Gravity.TOP))

        val bar = LinearLayout(this)
        fun button(text: String, action: () -> Unit) {
            val b = label(text, 15f, ACCENT)
            b.pressable(action)
            bar.addView(b, LinearLayout.LayoutParams(0, dp(64), 1f))
        }
        button("Geri") { finish() }
        button("Paylaş") { share() }
        button("Sil") { confirmDelete() }
        root.addView(bar, FrameLayout.LayoutParams(-1, dp(64), Gravity.BOTTOM))
        setContentView(root)

        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) > abs(vy)) show(index + if (vx < 0) 1 else -1)
                return true
            }
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (items.getOrNull(index)?.second == true) {
                    if (video.isPlaying) video.pause() else video.start()
                }
                return true
            }
            override fun onLongPress(e: MotionEvent) { playMotion() }
        })
        val listener = View.OnTouchListener { _, e -> gestures.onTouchEvent(e) }
        image.setOnTouchListener(listener)
        video.setOnTouchListener(listener)
    }

    override fun onResume() {
        super.onResume()
        items = Media.list(this)
        show(index)
    }

    private fun show(target: Int) {
        if (items.isEmpty()) { finish(); return }
        index = target.coerceIn(0, items.size - 1)
        val (uri, isVideo) = items[index]
        video.stopPlayback()
        video.visibility = if (isVideo) View.VISIBLE else View.GONE
        image.visibility = if (isVideo) View.GONE else View.VISIBLE
        info.text = "${index + 1} / ${items.size}"
        if (isVideo) {
            val detail = Media.describe(this, uri)
            info.text = "${index + 1} / ${items.size}   $detail"
            video.setVideoURI(uri)
            video.setOnPreparedListener { video.start() }
        } else {
            val bitmap: Bitmap? = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, i, _ ->
                    d.setTargetSampleSize(maxOf(1, maxOf(i.size.width, i.size.height) / 2048))
                    info.text = "${index + 1} / ${items.size}   ${i.size.width}×${i.size.height}"
                }
            }.getOrNull()
            image.setImageBitmap(bitmap)
        }
    }

    private fun playMotion() {
        val (uri, isVideo) = items.getOrNull(index) ?: return
        if (isVideo) return
        val file = Media.extractMotion(this, uri) ?: return
        video.visibility = View.VISIBLE
        video.setVideoPath(file.path)
        video.setOnPreparedListener { video.start() }
        video.setOnCompletionListener {
            video.visibility = View.GONE
            video.setOnCompletionListener(null)
        }
    }

    private fun share() {
        val (uri, isVideo) = items.getOrNull(index) ?: return
        val intent = Intent(Intent.ACTION_SEND).setType(if (isVideo) "video/mp4" else "image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(intent, "Paylaş"))
    }

    private fun confirmDelete() {
        val (uri, _) = items.getOrNull(index) ?: return
        AlertDialog.Builder(this).setMessage("Bu öğe silinsin mi?")
            .setPositiveButton("Sil") { _, _ ->
                runCatching { contentResolver.delete(uri, null, null) }
                    .onFailure { Toast.makeText(this, "Silinemedi", Toast.LENGTH_SHORT).show() }
                items = Media.list(this)
                show(index)
            }
            .setNegativeButton("Vazgeç", null).show()
    }
}
