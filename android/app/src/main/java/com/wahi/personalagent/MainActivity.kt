package com.wahi.personalagent

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var log: TextView
    private lateinit var input: EditText
    private lateinit var tts: TextToSpeech
    private val worker = Executors.newSingleThreadExecutor()
    private val apiUrl = "https://wahi-ai-personal-agent.vercel.app/api/chat"
    private val accent = 0xFF477D62.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        buildScreen()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
        }
        addLine("WAHI AI", "السلام علیکم! میں آپ کا ذاتی اسسٹنٹ ہوں۔ مائیکروفون دبائیں اور بات کریں۔")
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 20)
            setBackgroundColor(0xFFF7F8F4.toInt())
        }
        val title = TextView(this).apply {
            text = "WAHI AI\nPERSONAL AGENT"
            textSize = 23f
            setTextColor(0xFF25332D.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val scroll = ScrollView(this)
        log = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF25332D.toInt())
            setPadding(4, 24, 4, 24)
        }
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        input = EditText(this).apply {
            hint = "اپنا پیغام لکھیں یا مائیکروفون دبائیں"
            textSize = 16f
        }
        root.addView(input, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val mic = Button(this).apply {
            text = "🎙 بولیں"
            setOnClickListener { listen() }
        }
        val send = Button(this).apply {
            text = "پیغام بھیجیں"
            setOnClickListener { val value = input.text.toString().trim(); if (value.isNotEmpty()) handle(value) }
        }
        actions.addView(mic, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(send, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(actions)
        setContentView(root)
    }

    private fun addLine(who: String, text: String) {
        runOnUiThread {
            log.append("\n$who\n$text\n")
        }
    }

    private fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            addLine("WAHI AI", "اس فون پر آواز پہچاننے کی سہولت دستیاب نہیں۔")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "اپنی بات کہیں")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 42)
        } catch (_: Exception) {
            addLine("WAHI AI", "وائس ان پٹ شروع نہیں ہو سکا۔")
        }
    }

    @Deprecated("Deprecated by Android; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                input.setText(spoken)
                handle(spoken)
            }
        }
    }

    private fun handle(command: String) {
        input.setText("")
        addLine("آپ", command)
        val normalized = command.lowercase(Locale.ROOT)
        when {
            normalized.contains("whatsapp") || command.contains("واٹس ایپ") -> openApp("com.whatsapp", "WhatsApp")
            normalized.contains("youtube") || command.contains("یوٹیوب") -> openApp("com.google.android.youtube", "YouTube")
            normalized.contains("chrome") || command.contains("کروم") -> openApp("com.android.chrome", "Chrome")
            normalized.contains("job") || command.contains("نوکری") || command.contains("جاب") -> {
                val search = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=jobs+in+Pakistan"))
                startActivity(search)
                speak("میں نے پاکستان میں نوکریوں کی تلاش کھول دی ہے۔")
            }
            else -> askAi(command)
        }
    }

    private fun openApp(packageName: String, label: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            startActivity(launch)
            speak("$label کھول رہا ہوں۔")
        } else {
            addLine("WAHI AI", "$label اس فون میں انسٹال نہیں یا دستیاب نہیں۔")
            speak("$label نہیں مل سکا۔")
        }
    }

    private fun askAi(message: String) {
        addLine("WAHI AI", "جواب تیار ہو رہا ہے…")
        worker.execute {
            try {
                val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use {
                    it.write(JSONObject().put("message", message).put("history", org.json.JSONArray()).toString().toByteArray())
                }
                val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
                val response = stream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                val answer = if (connection.responseCode in 200..299) json.optString("reply") else json.optString("error", "AI سروس میں مسئلہ ہے۔")
                connection.disconnect()
                addLine("WAHI AI", answer)
                speak(answer)
            } catch (_: Exception) {
                addLine("WAHI AI", "AI سے رابطہ نہیں ہو سکا۔ انٹرنیٹ اور API سیٹنگ چیک کریں۔")
            }
        }
    }

    private fun speak(text: String) {
        runOnUiThread {
            if (::tts.isInitialized) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wahi-reply")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts.language = Locale("ur", "PK")
    }

    override fun onDestroy() {
        if (::tts.isInitialized) tts.shutdown()
        worker.shutdown()
        super.onDestroy()
    }
}
