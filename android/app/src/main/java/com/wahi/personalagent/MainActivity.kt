package com.wahi.personalagent

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.ContactsContract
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var log: TextView
    private lateinit var input: EditText
    private lateinit var tts: TextToSpeech
    private lateinit var prefs: android.content.SharedPreferences
    private val appChoices = linkedMapOf(
        "WhatsApp" to "com.whatsapp", "Facebook" to "com.facebook.katana",
        "Messenger" to "com.facebook.orca", "YouTube" to "com.google.android.youtube",
        "Instagram" to "com.instagram.android", "Gmail" to "com.google.android.gm",
        "Chrome" to "com.android.chrome", "Telegram" to "org.telegram.messenger",
        "TikTok" to "com.zhiliaoapp.musically", "Snapchat" to "com.snapchat.android"
    )
    private val worker = Executors.newSingleThreadExecutor()
    private val conversationHistory = mutableListOf<Pair<String, String>>()
    private val apiUrl = "https://wahi-ai-personal-agent.vercel.app/api/chat"
    private var pendingContactSearch = ""
    private var pendingWhatsAppContact = ""
    private var pendingWhatsAppMessage = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        prefs = getSharedPreferences("wahi_agent_settings", MODE_PRIVATE)
        buildScreen()
        log.text = prefs.getString("activity_log", "").orEmpty()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
        }
        addLine("WAHI AI", "السلام علیکم! میں آپ کا ذاتی اسسٹنٹ ہوں۔ مائیکروفون دبائیں اور اردو یا انگریزی میں بات کریں۔\n\nکمانڈز دیکھنے کے لیے مدد دبائیں۔")
        handleRecognizedIntent(intent)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 18)
            setBackgroundColor(0xFFF7F8F4.toInt())
        }
        val title = TextView(this).apply {
            text = "WAHI AI\nPERSONAL AGENT"
            textSize = 23f
            setTextColor(0xFF25332D.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val subtitle = TextView(this).apply {
            text = "آپ کا اردو اور انگریزی وائس اسسٹنٹ"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF64736B.toInt())
        }
        root.addView(subtitle)
        val scroll = ScrollView(this)
        log = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF25332D.toInt())
            setPadding(4, 22, 4, 22)
        }
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        input = EditText(this).apply {
            hint = "اپنا پیغام لکھیں یا مائیکروفون دبائیں"
            textSize = 16f
            setSingleLine(false)
            minLines = 1
            maxLines = 3
        }
        root.addView(input, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val mic = Button(this).apply {
            text = "🎙 بولیں"
            setOnClickListener { listen() }
        }
        val send = Button(this).apply {
            text = "بھیجیں"
            setOnClickListener {
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) handle(value)
            }
        }
        actions.addView(mic, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(send, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(actions)
        val backgroundVoice = Button(this).apply {
            text = "پس منظر وائس موڈ شروع کریں"
            setOnClickListener {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
                    return@setOnClickListener
                }
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 43)
                }
                prefs.edit().putBoolean("agent_enabled", true).apply()
                val serviceIntent = Intent(this@MainActivity, BackgroundVoiceService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
                addLine("WAHI AI", "پس منظر وائس موڈ شروع کیا جا رہا ہے۔ نوٹیفکیشن میں مائیکروفون چلنے کا نشان رہے گا۔")
            }
        }
        root.addView(backgroundVoice, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val stopBackgroundVoice = Button(this).apply {
            text = "پس منظر وائس موڈ بند کریں"
            setOnClickListener {
                prefs.edit().putBoolean("agent_enabled", false).apply()
                stopService(Intent(this@MainActivity, BackgroundVoiceService::class.java))
                addLine("WAHI AI", "پس منظر وائس موڈ بند کر دیا گیا۔")
            }
        }
        root.addView(stopBackgroundVoice, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val connections = Button(this).apply {
            text = "ایپس کنیکٹ / ON-OFF سیٹنگز"
            setOnClickListener { showAppConnections() }
        }
        root.addView(connections, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val masterToggle = Button(this).apply {
            text = if (prefs.getBoolean("agent_enabled", false)) "ایجنٹ ON ہے — بند کریں" else "ایجنٹ OFF ہے — شروع کریں"
            setOnClickListener {
                val enabled = !prefs.getBoolean("agent_enabled", false)
                prefs.edit().putBoolean("agent_enabled", enabled).apply()
                text = if (enabled) "ایجنٹ ON ہے — بند کریں" else "ایجنٹ OFF ہے — شروع کریں"
                if (enabled) {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
                    } else {
                        val serviceIntent = Intent(this@MainActivity, BackgroundVoiceService::class.java)
                        if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
                    }
                    addLine("ایجنٹ کنٹرول", "WAHI AI ایجنٹ ON کیا گیا۔")
                } else {
                    stopService(Intent(this@MainActivity, BackgroundVoiceService::class.java))
                    addLine("ایجنٹ کنٹرول", "WAHI AI ایجنٹ OFF کیا گیا۔")
                }
            }
        }
        root.addView(masterToggle, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val clearHistory = Button(this).apply {
            text = "چیٹ / ہسٹری صاف کریں"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setMessage("محفوظ چیٹ اور ایکٹیویٹی ہسٹری صاف کر دیں؟")
                    .setPositiveButton("صاف کریں") { _, _ ->
                        prefs.edit().remove("activity_log").apply()
                        log.text = ""
                        addLine("WAHI AI", "ہسٹری صاف کر دی گئی۔")
                    }.setNegativeButton("منسوخ", null).show()
            }
        }
        root.addView(clearHistory, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val help = Button(this).apply {
            text = "مدد اور وائس کمانڈز"
            setOnClickListener { showHelp() }
        }
        root.addView(help, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
    }

    private fun addLine(who: String, text: String) {
        val stamp = java.text.SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(java.util.Date())
        val entry = stamp + "  " + who + "\n" + text + "\n\n"
        if (::prefs.isInitialized) {
            val old = prefs.getString("activity_log", "").orEmpty()
            prefs.edit().putString("activity_log", (old + entry).takeLast(16000)).apply()
        }
        runOnUiThread { log.append("\n" + entry) }
    }

    private fun showAppConnections() {
        val labels = appChoices.filter { (_, packageName) -> isAppInstalled(packageName) }.keys.toTypedArray()
        if (labels.isEmpty()) { addLine("WAHI AI", "معاون ایپس انسٹال نہیں ملیں۔"); return }
        val checked = BooleanArray(labels.size) { i -> prefs.getBoolean("app_" + appChoices[labels[i]], false) }
        AlertDialog.Builder(this).setTitle("اپنی ایپس کنیکٹ کریں")
            .setMultiChoiceItems(labels, checked) { _, which, enabled ->
                val packageName = appChoices[labels[which]]!!
                prefs.edit().putBoolean("app_" + packageName, enabled).apply()
                addLine("ایپ سیٹنگ", labels[which] + if (enabled) " ON" else " OFF")
            }
            .setPositiveButton("محفوظ کریں", null)
            .setNeutralButton("تمام ایپس بند کریں") { _, _ ->
                appChoices.values.forEach { prefs.edit().putBoolean("app_" + it, false).apply() }
                addLine("ایپ سیٹنگ", "تمام ایپس OFF کر دی گئیں۔")
            }.show()
    }

    private fun appIsEnabled(packageName: String): Boolean = prefs.getBoolean("app_" + packageName, false)

    private fun isAppInstalled(packageName: String): Boolean {
        return try { packageManager.getApplicationInfo(packageName, 0); true }
        catch (_: PackageManager.NameNotFoundException) { false }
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ur-PK")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "اردو یا انگریزی میں اپنی بات کہیں")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 42)
        } catch (_: Exception) {
            addLine("WAHI AI", "وائس ان پٹ شروع نہیں ہو سکا۔ فون کی Speech Recognition سروس چیک کریں۔")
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

    private fun handle(rawCommand: String) {
        input.setText("")
        addLine("آپ", rawCommand)
        val command = rawCommand
            .replace(Regex("(?i)^\\s*(?:hey|hi)\\s+wahi[, ]*"), "")
            .replace(Regex("^(?:ہائے|ہائی)\\s+واہی[،, ]*"), "")
            .trim()
            .ifBlank { rawCommand }
        val normalized = command.lowercase(Locale.ROOT).trim()
        val requestedPackage = when {
            normalized.contains("whatsapp") || command.contains("واٹس ایپ") -> "com.whatsapp"
            normalized.contains("facebook") || command.contains("فیس بک") -> "com.facebook.katana"
            normalized.contains("youtube") || command.contains("یوٹیوب") -> "com.google.android.youtube"
            normalized.contains("instagram") || command.contains("انسٹاگرام") -> "com.instagram.android"
            normalized.contains("gmail") || command.contains("جی میل") -> "com.google.android.gm"
            normalized.contains("telegram") -> "org.telegram.messenger"
            normalized.contains("messenger") -> "com.facebook.orca"
            normalized.contains("tiktok") -> "com.zhiliaoapp.musically"
            normalized.contains("snapchat") -> "com.snapchat.android"
            normalized.contains("chrome") || normalized.contains("browser") -> "com.android.chrome"
            else -> null
        }
        if (requestedPackage != null && !appIsEnabled(requestedPackage)) {
            addLine("WAHI AI", "یہ ایپ OFF ہے۔ پہلے ایپس کنیکٹ / ON-OFF سیٹنگز میں اسے ON کریں۔")
            return
        }
        when {
            normalized == "help" || normalized == "مدد" || normalized.contains("کیا کر سکتے") || normalized.contains("what can you do") -> showHelp()
            (normalized.contains("whatsapp") || command.contains("واٹس ایپ")) &&
                (normalized.contains("message") || normalized.contains("send") || command.contains("پیغام") || command.contains("بھیج")) -> {
                if (extractPhone(command).isNotBlank()) shareWhatsAppMessage(extractMessage(command), extractPhone(command))
                else findContactForWhatsApp(command)
            }
            normalized.contains("whatsapp") || command.contains("واٹس ایپ") -> openApp("com.whatsapp", "WhatsApp")
            normalized.contains("youtube") || command.contains("یوٹیوب") -> openApp("com.google.android.youtube", "YouTube")
            normalized.contains("facebook") || command.contains("فیس بک") -> openApp("com.facebook.katana", "Facebook")
            normalized.contains("instagram") || command.contains("انسٹاگرام") -> openApp("com.instagram.android", "Instagram")
            normalized.contains("messenger") -> openApp("com.facebook.orca", "Messenger")
            normalized.contains("telegram") -> openApp("org.telegram.messenger", "Telegram")
            normalized.contains("tiktok") -> openApp("com.zhiliaoapp.musically", "TikTok")
            normalized.contains("snapchat") -> openApp("com.snapchat.android", "Snapchat")
            normalized.contains("gmail") || command.contains("جی میل") -> openApp("com.google.android.gm", "Gmail")
            normalized.contains("chrome") || command.contains("کروم") || normalized.contains("browser") || command.contains("براوزر") -> openWeb("https://www.google.com", "Browser")
            normalized.contains("call") || command.contains("کال کرو") || command.contains("فون کرو") || command.contains("کال ملاؤ") -> {
                val number = extractPhone(command)
                if (number.isNotBlank()) dialNumber(number) else findContactForCall(command)
            }
            normalized.contains("sms") || command.contains("ایس ایم ایس") || command.contains("ٹیکسٹ میسج") ->
                composeSms(extractPhone(command), extractMessage(command))
            normalized.contains("map") || command.contains("راستہ") || command.contains("نقشہ") ->
                searchMaps(command)
            normalized.contains("job") || command.contains("نوکری") || command.contains("جاب") || command.contains("ملازمت") ->
                askAi("پاکستان میں تازہ اور تصدیق شدہ نوکریاں تلاش کریں۔ ترجیح: ریموٹ، خیبر پختونخوا اور بنوں۔ صارف کی درخواست: " + command)
            normalized.contains("camera") || command.contains("کیمرہ") ->
                launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE), "کیمرہ")
            normalized.contains("settings") || command.contains("سیٹنگ") ->
                launchIntent(Intent(android.provider.Settings.ACTION_SETTINGS), "Settings")
            normalized.contains("phone") || command.contains("فون کھولو") || command.contains("ڈائلر کھولو") ->
                launchIntent(Intent(Intent.ACTION_DIAL), "فون ڈائلر")
            normalized.contains("messages") || command.contains("میسجز کھولو") ->
                launchIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), "Messages")
            normalized.contains("gmail") || command.contains("جی میل") -> openApp("com.google.android.gm", "Gmail")
            normalized.contains("facebook") || command.contains("فیس بک") -> openApp("com.facebook.katana", "Facebook")
            normalized.contains("instagram") || command.contains("انسٹاگرام") -> openApp("com.instagram.android", "Instagram")
            normalized.contains("date") || normalized.contains("time") || command.contains("وقت") || command.contains("تاریخ") -> {
                val now = java.text.SimpleDateFormat("EEEE, dd MMMM yyyy — hh:mm a", Locale("ur", "PK")).format(java.util.Date())
                addLine("WAHI AI", "ابھی $now ہے۔")
                speak("ابھی $now ہے۔")
            }
            else -> askAi(command)
        }
    }

    private fun extractPhone(command: String): String {
        return Regex("(?:\\+?\\d[\\d\\s-]{6,}\\d)").find(command)?.value?.replace(Regex("[\\s-]"), "") ?: ""
    }

    private fun extractMessage(command: String): String {
        return command
            .replace(Regex("(?i)whatsapp|واٹس ایپ|پیغام|message|send|بھیج دو|بھیجیں|بھیجو|بھیج"), "")
            .replace(Regex("(?:\\+?\\d[\\d\\s-]{6,}\\d)"), "")
            .trim()
            .ifBlank { "السلام علیکم" }
    }

    private fun shareWhatsAppMessage(message: String, phone: String) {
        if (phone.isNotBlank()) {
            val digits = phone.filter { it.isDigit() }.let {
                if (it.startsWith("0")) "92" + it.drop(1) else it
            }
            val url = "https://wa.me/$digits?text=${Uri.encode(message)}"
            openWeb(url, "WhatsApp پیغام")
            addLine("WAHI AI", "WhatsApp میں نمبر اور پیغام تیار کر دیا ہے۔ بھیجنے سے پہلے چیک کرکے خود Send دبائیں۔")
            speak("واٹس ایپ میں پیغام تیار ہے۔ بھیجنے سے پہلے چیک کر لیں۔")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        try {
            startActivity(intent)
            addLine("WAHI AI", "پیغام WhatsApp میں تیار ہے۔ وصول کنندہ منتخب کرکے خود Send دبائیں۔")
            speak("پیغام واٹس ایپ میں تیار ہے۔ بھیجنے سے پہلے چیک کر لیں۔")
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            try {
                startActivity(Intent.createChooser(fallback, "پیغام شیئر کریں"))
            } catch (_: Exception) {
                addLine("WAHI AI", "پیغام شیئر کرنے کے لیے کوئی ایپ دستیاب نہیں۔")
            }
        }
    }


    private fun findContactForWhatsApp(command: String) {
        val english = Regex("(?i)(?:whatsapp\\s+)?(?:message|text)\\s+(?:to|for)\\s+(.+?)\\s+(?:saying|that|with message)\\s+(.+)$").find(command)
        val urdu = Regex("(.+?)\\s+کو\\s+(?:واٹس ایپ\\s+پر\\s+)?(?:یہ\\s+)?(?:پیغام|میسج)\\s+(?:بھیجو|بھیج دو|بھیجیں)\\s*(.*)").find(command)
        val name = (english?.groupValues?.get(1) ?: urdu?.groupValues?.get(1))
            ?.replace(Regex("(?i)whatsapp|واٹس ایپ|please|send|message|پیغام|میسج"), "")
            ?.trim().orEmpty()
        val message = (english?.groupValues?.get(2) ?: urdu?.groupValues?.get(2)).orEmpty().trim()
        if (name.isBlank() || message.isBlank()) {
            addLine("WAHI AI", "نام اور پیغام کہیں: WhatsApp message to Salman saying I will call you later.")
            return
        }
        pendingWhatsAppContact = name
        pendingWhatsAppMessage = message
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 45)
            return
        }
        searchWhatsAppContact(name, message)
    }

    private fun searchWhatsAppContact(name: String, message: String) {
        val matches = mutableListOf<Pair<String, String>>()
        try {
            val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
            contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val ni = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val pi = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val terms = name.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length > 1 }
                while (cursor.moveToNext()) {
                    val contactName = cursor.getString(ni).orEmpty()
                    val number = cursor.getString(pi).orEmpty()
                    val lower = contactName.lowercase(Locale.ROOT)
                    if (number.isNotBlank() && terms.isNotEmpty() && terms.any { lower.contains(it) } &&
                        matches.none { it.second == number }) matches.add(contactName to number)
                }
            }
        } catch (_: Exception) {
            addLine("WAHI AI", "کانٹیکٹس نہیں پڑھ سکا۔ اجازت اور فون کی Contacts ایپ چیک کریں۔")
            return
        }
        if (matches.isEmpty()) {
            addLine("WAHI AI", "'$name' آپ کے کانٹیکٹس میں نہیں ملا۔")
            return
        }
        val choose: (Int) -> Unit = { index ->
            val (contactName, number) = matches[index]
            AlertDialog.Builder(this)
                .setTitle("WhatsApp پیغام کی تصدیق")
                .setMessage("$contactName\n$number\n\n$message\n\nWhatsApp میں پیغام کھول دوں؟")
                .setPositiveButton("کھولیں") { _, _ ->
                    val digits = number.filter { it.isDigit() }.let { if (it.startsWith("0")) "92" + it.drop(1) else it }
                    openWeb("https://wa.me/$digits?text=" + Uri.encode(message), "WhatsApp پیغام")
                    addLine("WAHI AI", "پیغام WhatsApp میں تیار ہے۔ خود چیک کرکے Send دبائیں۔")
                }
                .setNegativeButton("منسوخ", null)
                .show()
        }
        if (matches.size == 1) choose(0) else {
            AlertDialog.Builder(this).setTitle("رابطہ منتخب کریں")
                .setItems(matches.map { it.first + " — " + it.second }.toTypedArray()) { _, which -> choose(which) }
                .setNegativeButton("منسوخ", null).show()
        }
    }

    private fun findContactForCall(command: String) {
        val query = command
            .replace(Regex("(?i)please|can you|could you|call|phone|contact|in my contacts|my contact|\u0628\u0631\u0627\u06c1\u0645\u06c1\u0631\u0628\u0627\u0646\u06cc|\u0645\u06cc\u0631\u06d2|\u06a9\u0627\u0646\u0679\u06cc\u06a9\u0679\u0633|\u0645\u06cc\u0631\u06d2 \u06a9\u0627\u0646\u0679\u06cc\u06a9\u0679\u0633 \u0645\u06cc\u06ba|\u06a9\u0627\u0644|\u0641\u0648\u0646|\u06a9\u0631\u0648|\u0645\u0644\u0627\u0624"), "")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .trim()
        if (query.isBlank()) {
            addLine("WAHI AI", "جس شخص کو کال کرنی ہے، اس کا نام بتائیں۔")
            return
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingContactSearch = query
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 44)
            return
        }
        searchContactsAndOfferCall(query)
    }

    private fun searchContactsAndOfferCall(query: String) {
        val matches = mutableListOf<Pair<String, String>>()
        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val q = query.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length > 1 }
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIndex).orEmpty()
                    val number = cursor.getString(numberIndex).orEmpty()
                    val lower = name.lowercase(Locale.ROOT)
                    if (number.isNotBlank() && q.isNotEmpty() && q.any { lower.contains(it) }) {
                        if (matches.none { it.second == number }) matches.add(name to number)
                    }
                }
            }
        } catch (_: SecurityException) {
            addLine("WAHI AI", "کانٹیکٹس کی اجازت نہیں ملی۔ Android Settings میں اجازت دیں۔")
            return
        } catch (_: Exception) {
            addLine("WAHI AI", "کانٹیکٹس پڑھنے میں مسئلہ آیا۔")
            return
        }
        when (matches.size) {
            0 -> {
                addLine("WAHI AI", "آپ کے کانٹیکٹس میں '$query' سے ملتا ہوا نمبر نہیں ملا۔ نام کی اسپیلنگ چیک کریں۔")
                speak("یہ نام کانٹیکٹس میں نہیں ملا۔")
            }
            1 -> confirmContactCall(matches[0].first, matches[0].second)
            else -> {
                val labels = matches.map { "${it.first} — ${it.second}" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("کس رابطے کو کال کرنی ہے؟")
                    .setItems(labels) { _, which ->
                        val chosen = matches[which]
                        confirmContactCall(chosen.first, chosen.second)
                    }
                    .setNegativeButton("منسوخ", null)
                    .show()
            }
        }
    }

    private fun confirmContactCall(name: String, number: String) {
        AlertDialog.Builder(this)
            .setTitle("کال کی تصدیق")
            .setMessage("$name\n$number\n\nکیا فون ڈائلر کھول دوں؟")
            .setPositiveButton("ہاں، کال کریں") { _, _ ->
                addLine("WAHI AI", "$name کا نمبر ڈائلر میں کھول رہا ہوں۔ کال شروع کرنے کے لیے فون میں Call دبائیں۔")
                launchIntent(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")), "فون ڈائلر")
            }
            .setNegativeButton("نہیں", null)
            .show()
    }

    private fun dialNumber(number: String) {
        if (number.isBlank()) {
            addLine("WAHI AI", "کال کرنے کے لیے نمبر بھی بتائیں، مثلاً کال کرو 03001234567۔")
            speak("براہ کرم فون نمبر بھی بتائیں۔")
            return
        }
        launchIntent(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")), "فون ڈائلر")
    }

    private fun composeSms(number: String, message: String) {
        val uri = if (number.isBlank()) Uri.parse("smsto:") else Uri.parse("smsto:$number")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply { putExtra("sms_body", message) }
        launchIntent(intent, "SMS")
    }

    private fun searchMaps(command: String) {
        val query = Uri.encode(command.replace(Regex("(?i)open|map|maps|راستہ|نقشہ|دکھاؤ"), "").trim().ifBlank { "nearby places" })
        openWeb("https://www.google.com/maps/search/?api=1&query=$query", "Google Maps")
    }

    private fun openApp(packageName: String, label: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            try {
                startActivity(launch)
                speak("$label کھول رہا ہوں۔")
            } catch (_: Exception) {
                addLine("WAHI AI", "$label کھولنے میں مسئلہ آیا۔")
            }
        } else {
            addLine("WAHI AI", "$label اس فون میں انسٹال نہیں یا دستیاب نہیں۔")
            speak("$label نہیں مل سکا۔")
        }
    }

    private fun openWeb(url: String, label: String) {
        launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)), label)
    }

    private fun launchIntent(intent: Intent, label: String) {
        try {
            startActivity(intent)
            speak("$label کھول رہا ہوں۔")
        } catch (_: Exception) {
            addLine("WAHI AI", "$label کھولنے میں مسئلہ آیا یا متعلقہ ایپ دستیاب نہیں۔")
        }
    }

    private fun showHelp() {
        val help = "میں یہ کام کر سکتا ہوں:\n\n• WhatsApp کھولو یا پیغام تیار کرو\n• YouTube، Chrome، Gmail، Facebook، Instagram کھولو\n• پاکستان میں نوکریاں تلاش کرو\n• کسی کانٹیکٹ کے نام سے کال: کال کرو سلمان (اجازت کے بعد نمبر تلاش ہوگا، تصدیق پر ڈائلر کھلے گا)\n• نمبر سے کال: کال کرو 03001234567\n• SMS 03001234567 (بھیجنے سے پہلے تصدیق ہوگی)\n• Google Maps میں جگہ تلاش کرو\n• کیمرہ، Settings، Messages اور فون ڈائلر کھولو\n• وقت اور تاریخ بتاؤ\n• عام سوالات پوچھو (AI کے لیے Vercel پر GEMINI_API_KEY ضروری ہے)\n\nWhatsApp مثال: WhatsApp message to Salman saying I will call you later. پیغام بھیجنے سے پہلے خود Send دبائیں۔\n\nنوٹ: ایپس اور آواز کی دستیابی فون کی سیٹنگز اور انسٹال شدہ ایپس پر منحصر ہے۔"
        addLine("WAHI AI — مدد", help)
        speak("میں آپ کی ایپس کھول سکتا ہوں، نوکریاں تلاش کر سکتا ہوں، کال اور میسج تیار کر سکتا ہوں اور عام سوالات کے جواب دے سکتا ہوں۔")
    }

    private fun askAi(message: String) {
        addLine("WAHI AI", "جواب تیار ہو رہا ہے…")
        worker.execute {
            var connection: HttpURLConnection? = null
            try {
                val historyJson = JSONArray()
                synchronized(conversationHistory) {
                    conversationHistory.takeLast(8).forEach { (userText, assistantText) ->
                        historyJson.put(JSONObject().put("role", "user").put("text", userText))
                        historyJson.put(JSONObject().put("role", "model").put("text", assistantText))
                    }
                }
                connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 45000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val payload = JSONObject().put("message", message).put("history", historyJson).toString()
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = JSONObject(response.ifBlank { "{}" })
                val answer = if (code in 200..299) json.optString("reply") else json.optString("error", "AI سروس میں مسئلہ ہے۔")
                if (code in 200..299 && answer.isNotBlank()) {
                    synchronized(conversationHistory) {
                        conversationHistory.add(message to answer)
                        while (conversationHistory.size > 8) conversationHistory.removeAt(0)
                    }
                }
                addLine("WAHI AI", answer.ifBlank { "خالی جواب موصول ہوا۔ دوبارہ کوشش کریں۔" })
                speak(answer)
            } catch (_: Exception) {
                addLine("WAHI AI", "AI سے رابطہ نہیں ہو سکا۔ انٹرنیٹ یا Vercel کی GEMINI_API_KEY سیٹنگ چیک کریں۔")
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun speak(text: String) {
        runOnUiThread {
            if (::tts.isInitialized && text.isNotBlank()) {
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wahi-reply")
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale("ur", "PK"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.language = Locale("en", "US")
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 44) {
            val query = pendingContactSearch
            pendingContactSearch = ""
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED && query.isNotBlank()) searchContactsAndOfferCall(query)
            else addLine("WAHI AI", "کانٹیکٹس تلاش کرنے کے لیے اجازت ضروری ہے۔")
        }
        if (requestCode == 45) {
            val name = pendingWhatsAppContact
            val message = pendingWhatsAppMessage
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED && name.isNotBlank() && message.isNotBlank()) searchWhatsAppContact(name, message)
            else addLine("WAHI AI", "WhatsApp پر نام سے رابطہ تلاش کرنے کے لیے Contacts کی اجازت ضروری ہے۔")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleRecognizedIntent(intent)
    }

    private fun handleRecognizedIntent(intent: Intent?) {
        val recognized = intent?.getStringExtra(BackgroundVoiceService.EXTRA_RECOGNIZED_TEXT).orEmpty()
        if (recognized.isNotBlank()) {
            input.setText(recognized)
            addLine("پس منظر وائس", "Hey Wahi کا حکم موصول ہوا؛ اب اسے چلایا جا رہا ہے۔")
            intent?.removeExtra(BackgroundVoiceService.EXTRA_RECOGNIZED_TEXT)
            handle(recognized)
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) tts.shutdown()
        worker.shutdown()
        super.onDestroy()
    }
}
