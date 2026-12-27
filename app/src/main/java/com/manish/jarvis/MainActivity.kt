package com.manish.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var tts: TextToSpeech
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        output = TextView(this).apply {
            text = "Jarvis Manish"
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 64)
        }
        val button = Button(this).apply {
            text = "🎤 बोलिए"
            textSize = 24f
            setOnClickListener { listen() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(output)
            addView(button)
        })

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts.language = Locale("hi", "IN")
        }
        requestPermissions(
            arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS), 1
        )
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            // en-IN: contact names usually come out in English letters
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }
        try {
            startActivityForResult(intent, 2)
        } catch (e: Exception) {
            say("इस फ़ोन में आवाज़ पहचानने की सुविधा नहीं मिली")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 2 || resultCode != RESULT_OK) return
        val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (words != null) handle(words.lowercase(Locale.ROOT))
    }

    private fun handle(command: String) {
        val words = command.split(" ").filter { it.isNotBlank() }
        fun has(vararg keys: String) = keys.any { it in words }

        when {
            has("call", "phone", "fone", "फोन", "फ़ोन", "कॉल") -> {
                val filler = setOf(
                    "jarvis", "call", "phone", "fone", "lagao", "lagana", "laga", "do",
                    "karo", "kar", "ko", "please", "फोन", "फ़ोन", "कॉल", "लगाओ", "करो", "को"
                )
                call(words.filter { it !in filler }.joinToString(" "))
            }
            has("time", "samay", "baje", "टाइम", "समय", "बजे") -> {
                val now = Calendar.getInstance()
                val hour = now.get(Calendar.HOUR).let { if (it == 0) 12 else it }
                say("अभी $hour बजकर ${now.get(Calendar.MINUTE)} मिनट हुए हैं")
            }
            has("date", "tarikh", "tareekh", "तारीख", "तारीख़") -> {
                val format = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("hi", "IN"))
                say("आज ${format.format(Date())} है")
            }
            has("battery", "बैटरी") -> {
                val manager = getSystemService(BATTERY_SERVICE) as BatteryManager
                val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                say("बैटरी $level प्रतिशत है")
            }
            else -> say("माफ़ कीजिए, यह काम अभी मुझे नहीं आता: $command")
        }
    }

    private fun call(name: String) {
        if (name.isBlank()) return say("किसको फ़ोन लगाना है? जैसे बोलिए, call Rahul")
        val needed = arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)
        if (needed.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            requestPermissions(needed, 1)
            return say("पहले फ़ोन और कॉन्टैक्ट की अनुमति दीजिए")
        }

        val matches = mutableListOf<Pair<String, String>>()
        contentResolver.query(
            Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val contact = c.getString(0) ?: continue
                val number = c.getString(1) ?: continue
                if (contact.lowercase(Locale.ROOT).contains(name)) matches.add(contact to number)
            }
        }
        if (matches.isEmpty()) return say("$name नाम का कॉन्टैक्ट नहीं मिला")

        val exact = matches.filter { it.first.equals(name, ignoreCase = true) }
        val choices = (exact.ifEmpty { matches })
            .distinctBy { it.second.filter(Char::isDigit).takeLast(10) }

        if (exact.isNotEmpty() && choices.size == 1) {
            dial(choices[0])
        } else {
            // Ask before calling when the name is not an exact, single match
            say("किसको फ़ोन लगाऊँ? स्क्रीन पर चुनिए")
            AlertDialog.Builder(this)
                .setTitle("किसको फ़ोन लगाऊँ?")
                .setItems(choices.map { "${it.first}\n${it.second}" }.toTypedArray()) { _, i ->
                    dial(choices[i])
                }
                .setNegativeButton("रहने दो", null)
                .show()
        }
    }

    private fun dial(contact: Pair<String, String>) {
        say("${contact.first} को फ़ोन लगा रहा हूँ")
        startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", contact.second, null)))
    }

    private fun say(text: String) {
        output.text = text
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
