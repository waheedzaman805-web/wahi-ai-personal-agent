package com.wahi.personalagent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class BackgroundVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var latestText: String = ""
    private val channelId = "wahi_background_voice"
    private val notificationId = 805

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(notificationId, buildNotification("مائیکروفون فعال ہے — اردو یا انگریزی میں بولیں"))
        startRecognition()
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "WAHI AI پس منظر وائس", NotificationManager.IMPORTANCE_LOW)
            channel.description = "اسکرین بند ہونے پر وائس شناخت کے لیے مستقل نوٹیفکیشن"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_RECOGNIZED_TEXT, latestText)
        }
        val pending = PendingIntent.getActivity(this, 805, openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = Intent(this, BackgroundVoiceService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 806, stop,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, channelId) else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("WAHI AI Personal Agent")
            .setContentText(message)
            .setContentIntent(pending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "بند کریں", stopPending)
            .build()
    }

    private fun startRecognition() {
        if (listening) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateNotification("اس فون پر Speech Recognition دستیاب نہیں")
            return
        }
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
                    speech.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            updateNotification("سن رہا ہوں — بند کرنے کے لیے نوٹیفکیشن دبائیں")
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() { listening = false }
                        override fun onError(error: Int) {
                            listening = false
                            handler.postDelayed({ startRecognition() }, 1400)
                        }
                        override fun onResults(results: Bundle?) {
                            listening = false
                            val recognized = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            val wakePhrase = Regex("(?i)^\\s*(?:hey|hi)\\s+wahi\\b|^\\s*(?:ہائے|ہائی|ہے)\\s*واہی")
                            if (recognized.isNotBlank() && wakePhrase.containsMatchIn(recognized)) {
                                latestText = recognized
                                updateNotification("Hey Wahi سنا گیا — حکم چلانے کے لیے نوٹیفکیشن دبائیں")
                            } else {
                                updateNotification("سن رہا ہوں — شروع کرنے کے لیے Hey Wahi کہیں")
                            }
                            handler.postDelayed({ startRecognition() }, 900)
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }
            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ur-PK")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            listening = true
            recognizer?.startListening(speechIntent)
        } catch (_: SecurityException) {
            listening = false
            updateNotification("مائیکروفون کی اجازت نہیں ملی — ایپ میں اجازت دیں")
            stopSelf()
        } catch (_: Exception) {
            listening = false
            handler.postDelayed({ startRecognition() }, 2000)
        }
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(notificationId, buildNotification(message))
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        listening = false
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    companion object {
        const val ACTION_STOP = "com.wahi.personalagent.STOP_BACKGROUND_VOICE"
        const val EXTRA_RECOGNIZED_TEXT = "recognized_voice_text"
    }
}
