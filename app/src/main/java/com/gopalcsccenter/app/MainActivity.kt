package com.gopalcsccenter.app

import android.os.Bundle
import android.provider.OpenableColumns
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Paint
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.FirebaseException

class MainActivity : AppCompatActivity() {

    private val services: MutableList<String> by lazy {
        val defaults = listOf(
            "आधार कार्ड सेवा",
            "पॅन कार्ड सेवा",
            "MahaDBT अर्ज",
            "जात प्रमाणपत्र",
            "उत्पन्न प्रमाणपत्र",
            "रहिवासी प्रमाणपत्र",
            "रेल्वे तिकीट बुकिंग",
            "बस तिकीट बुकिंग",
            "विमान तिकीट बुकिंग",
            "ऑनलाइन फॉर्म",
            "प्रिंट आणि झेरॉक्स"
        )
        val prefs = getSharedPreferences("gopal_csc_services", MODE_PRIVATE)
        val saved = prefs.getString("service_list", null) ?: return@lazy defaults.toMutableList()
        try {
            val array = JSONArray(saved)
            val loaded = MutableList(array.length()) { index -> array.optString(index).trim() }
                .filter { it.isNotBlank() }.toMutableList()
            if (loaded.isEmpty()) defaults.toMutableList() else loaded
        } catch (_: Exception) {
            defaults.toMutableList()
        }
    }

    private fun saveServiceList() {
        val array = JSONArray()
        services.forEach { array.put(it) }
        getSharedPreferences("gopal_csc_services", MODE_PRIVATE)
            .edit().putString("service_list", array.toString()).apply()
    }

    private lateinit var layout: LinearLayout
    private var pendingPdfFile: File? = null
    private val createPdfRequest = 701
    private val selectedApplicationDocuments = mutableListOf<android.net.Uri>()
    private var applicationDocumentsContainer: LinearLayout? = null
    private val chooseApplicationDocumentsRequest = 704
    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private var adminVerificationId: String? = null
    private var cloudBillsListener: ListenerRegistration? = null
    private var cloudApplicationsListener: ListenerRegistration? = null
    private val screenHistory = mutableListOf<android.view.View>()
    private var restoringPreviousScreen = false
    private var skipHistoryForNextScreen = false

    private fun showScreen(view: android.view.View) {
        if (skipHistoryForNextScreen) {
            skipHistoryForNextScreen = false
        } else {
            val content = window.decorView.findViewById<android.view.ViewGroup>(android.R.id.content)
            val currentScreen = content?.getChildAt(0)
            if (currentScreen != null && currentScreen !== view) {
                screenHistory.add(currentScreen)
            }
        }
        setContentView(view)
    }

    override fun onBackPressed() {
        if (screenHistory.isNotEmpty()) {
            val previousScreen = screenHistory.removeAt(screenHistory.lastIndex)
            restoringPreviousScreen = true
            try {
                setContentView(previousScreen)
            } finally {
                restoringPreviousScreen = false
            }
        } else {
            super.onBackPressed()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun createLayout(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 24, 20, 24)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(238, 250, 244), Color.rgb(239, 247, 255))
            )
        }
    }

    private fun addBrandHeader(parent: LinearLayout) {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 16, 16, 16)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(0, 130, 76), Color.rgb(0, 83, 160))
            ).apply { cornerRadius = 24f }
        }
        val mark = TextView(this).apply {
            text = "G"
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(255, 255, 255))
                setStroke(4, Color.rgb(255, 190, 30))
            }
        }
        header.addView(mark, LinearLayout.LayoutParams(58, 58))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 0, 0, 0)
        }
        brandText.addView(TextView(this).apply {
            text = "Gopal CSC Center"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        brandText.addView(TextView(this).apply {
            text = "Digital India • Digital Seva"
            textSize = 13f
            setTextColor(Color.WHITE)
        })
        header.addView(brandText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = 18
        })
    }

    private fun addButton(parent: LinearLayout, text: String, action: () -> Unit) {
        val button = Button(this).apply {
            this.text = text
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(0, 125, 83))
            setOnClickListener { action() }
        }
        parent.addView(
            button,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 10) }
        )
    }

    private fun addTitle(parent: LinearLayout, text: String) {
        val title = TextView(this).apply {
            this.text = text
            textSize = 25f
            setTextColor(Color.rgb(20, 80, 160))
            gravity = Gravity.CENTER
            setPadding(0, 15, 0, 20)
        }
        parent.addView(title)
    }

    private fun addField(parent: LinearLayout, hintText: String, fieldInputType: Int = InputType.TYPE_CLASS_TEXT): EditText {
        val field = EditText(this).apply {
            hint = hintText
            textSize = 17f
            inputType = if (fieldInputType == InputType.TYPE_CLASS_PHONE) {
                InputType.TYPE_CLASS_NUMBER
            } else {
                fieldInputType
            }
            if (fieldInputType == InputType.TYPE_CLASS_PHONE) {
                filters = arrayOf(android.text.InputFilter.LengthFilter(10))
            }
            setSingleLine(true)
            setPadding(14, 12, 14, 12)
        }
        parent.addView(
            field,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 6, 0, 6) }
        )
        return field
    }

    private fun showHome() {
        screenHistory.clear()
        skipHistoryForNextScreen = true
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(28), dp(22), dp(28))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(232, 243, 255), Color.rgb(239, 250, 244), Color.WHITE)
            )
        }

        val brandCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(0, 91, 172), Color.rgb(0, 139, 104))
            ).apply { cornerRadius = dp(26).toFloat() }
            elevation = dp(7).toFloat()
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.gopal_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Gopal CSC Center Logo"
        }
        brandCard.addView(logo, LinearLayout.LayoutParams(dp(112), dp(112)))
        brandCard.addView(TextView(this).apply {
            text = "Gopal CSC Center"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(3))
        })
        brandCard.addView(TextView(this).apply {
            text = "Digital Services • आपल्या सेवेत सदैव"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        page.addView(brandCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(22) })

        page.addView(TextView(this).apply {
            text = "आपले स्वागत आहे!"
            textSize = 24f
            setTextColor(Color.rgb(25, 53, 83))
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        page.addView(TextView(this).apply {
            text = "पुढे जाण्यासाठी आपला लॉगिन पर्याय निवडा"
            textSize = 14f
            setTextColor(Color.rgb(92, 108, 124))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(22))
        })

        fun addLoginCard(
            symbol: String,
            heading: String,
            description: String,
            startColor: Int,
            endColor: Int,
            action: () -> Unit
        ) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(18), dp(16), dp(18))
                background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(startColor, endColor)
                ).apply { cornerRadius = dp(22).toFloat() }
                elevation = dp(6).toFloat()
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            val icon = TextView(this).apply {
                text = symbol
                textSize = 31f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.argb(42, 255, 255, 255))
                    setStroke(dp(1), Color.argb(130, 255, 255, 255))
                }
            }
            card.addView(icon, LinearLayout.LayoutParams(dp(62), dp(62)))
            val labels = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, 0, 0)
            }
            labels.addView(TextView(this).apply {
                text = heading
                textSize = 20f
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            labels.addView(TextView(this).apply {
                text = description
                textSize = 12f
                setTextColor(Color.WHITE)
                setPadding(0, dp(4), 0, 0)
            })
            card.addView(labels, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(TextView(this).apply {
                text = "›"
                textSize = 34f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            page.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) })
        }

        addLoginCard(
            "🛡️", "Admin Login", "प्रशासक प्रवेश • सेवा व बिल व्यवस्थापन",
            Color.rgb(15, 91, 190), Color.rgb(38, 139, 224)
        ) { showAdminInfo() }

        addLoginCard(
            "👤", "ग्राहक Login", "उपलब्ध डिजिटल सेवा पाहा व अर्ज करा",
            Color.rgb(0, 133, 91), Color.rgb(30, 174, 119)
        ) { showCustomerLogin() }

        page.addView(TextView(this).apply {
            text = "विश्वासार्ह • जलद • सुरक्षित सेवा"
            textSize = 13f
            setTextColor(Color.rgb(92, 108, 124))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
        })
        showScreen(ScrollView(this).apply {
            isFillViewport = true
            addView(page, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        })
    }

    private fun customerAuthEmail(phone: String): String =
        "customer-$phone@gopalcsccenter.app"

    private fun showCustomerLogin() {
        if (firebaseAuth.currentUser?.email?.startsWith("customer-") == true) {
            showServices()
            return
        }
        val page = createLayout()
        addTitle(page, "ग्राहक लॉगिन")
        val phone = addField(page, "10 अंकी मोबाईल नंबर", InputType.TYPE_CLASS_PHONE)
        val password = addField(page, "पासवर्ड", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        password.transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()

        addButton(page, "लॉगिन करा") {
            val mobile = phone.text.toString().trim()
            val pass = password.text.toString()
            if (!mobile.matches(Regex("^[0-9]{10}$"))) {
                phone.error = "मोबाईल नंबर 10 अंकी असावा"
                return@addButton
            }
            if (pass.isBlank()) {
                password.error = "पासवर्ड टाका"
                return@addButton
            }
            firebaseAuth.signInWithEmailAndPassword(customerAuthEmail(mobile), pass)
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful && firebaseAuth.currentUser?.email == customerAuthEmail(mobile)) {
                        showMessage("ग्राहक लॉगिन यशस्वी.")
                        showServices()
                    } else {
                        firebaseAuth.signOut()
                        showMessage("लॉगिन अयशस्वी. मोबाईल नंबर आणि पासवर्ड तपासा.")
                    }
                }
        }
        addButton(page, "नवीन खाते तयार करा") { showCustomerRegistration() }
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(ScrollView(this).apply { isFillViewport = true; addView(page) })
    }

    private fun showCustomerRegistration() {
        val page = createLayout()
        addTitle(page, "नवीन ग्राहक खाते")
        val name = addField(page, "ग्राहकाचे पूर्ण नाव")
        val phone = addField(page, "10 अंकी मोबाईल नंबर", InputType.TYPE_CLASS_PHONE)
        val password = addField(page, "नवीन पासवर्ड (किमान 6 अक्षरे)")
        password.transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()
        val confirm = addField(page, "पासवर्ड पुन्हा टाका")
        confirm.transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()

        addButton(page, "खाते तयार करा") {
            val fullName = name.text.toString().trim()
            val mobile = phone.text.toString().trim()
            val pass = password.text.toString()
            val confirmPass = confirm.text.toString()
            if (fullName.isBlank()) {
                name.error = "पूर्ण नाव टाका"
                return@addButton
            }
            if (!mobile.matches(Regex("^[0-9]{10}$"))) {
                phone.error = "मोबाईल नंबर नेमका 10 अंकी असावा"
                return@addButton
            }
            if (pass.length < 6) {
                password.error = "पासवर्ड किमान 6 अक्षरांचा असावा"
                return@addButton
            }
            if (pass != confirmPass) {
                confirm.error = "दोन्ही पासवर्ड जुळत नाहीत"
                return@addButton
            }
            firebaseAuth.createUserWithEmailAndPassword(customerAuthEmail(mobile), pass)
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        val profile = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                            .setDisplayName(fullName).build()
                        firebaseAuth.currentUser?.updateProfile(profile)?.addOnCompleteListener {
                            showMessage("नवीन ग्राहक खाते तयार झाले.")
                            showServices()
                        } ?: run {
                            showMessage("खाते तयार झाले; पुन्हा लॉगिन करा.")
                            showCustomerLogin()
                        }
                    } else {
                        showMessage("खाते तयार झाले नाही. हा मोबाईल नंबर आधी नोंदवलेला असू शकतो किंवा इंटरनेट तपासा.")
                    }
                }
        }
        addButton(page, "लॉगिन पानावर जा") { showCustomerLogin() }
        showScreen(ScrollView(this).apply { isFillViewport = true; addView(page) })
    }

    private fun showServices() {
        val page = createLayout()
        addTitle(page, "उपलब्ध सेवा")

        val intro = TextView(this).apply {
            text = "आपल्यासाठी उपलब्ध ${services.size} डिजिटल सेवा"
            textSize = 15f
            setTextColor(Color.rgb(90, 100, 115))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 14)
        }
        page.addView(intro)

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(2, 2, 2, 10)
        }

        fun serviceIconFor(service: String): String {
            val name = service.lowercase(Locale.ROOT).replace(" ", "")
            val iconRules = listOf(
                listOf("आधार", "aadhaar", "aadhar") to "🪪",
                listOf("पॅन", "pan card", "pancard") to "💳",
                listOf("महाडिबीटी", "mahadbt", "शेतकरी", "कृषी", "बियाणे", "पीक", "farmer", "crop", "agri", "कापूस", "cci", "pmkisan", "पीएमकिसान") to "🌾",
                listOf("जात", "उत्पन्न", "रहिवासी", "प्रमाणपत्र", "certificate", "caste", "income", "domicile", "अधिवास") to "📜",
                listOf("lic", "विमा", "इन्शुरन्स", "पेन्शन", "प्रीमियम", "insurance", "pension", "nps") to "💰",
                listOf("घर", "मालमत्ता", "property", "housing") to "🏠",
                listOf("रेल्वे", "ट्रेन", "railway", "train", "irctc") to "🚆",
                listOf("बस", "bus") to "🚌",
                listOf("विमान", "flight", "airticket") to "✈️",
                listOf("फॉर्म", "अर्ज", "form", "application", "नोंदणी", "registration") to "📝",
                listOf("प्रिंट", "झेरॉक्स", "xerox", "print", "फोटो", "photo") to "🖨️",
                listOf("बँक", "बँकिंग", "bank", "payment", "पेमेंट", "upi") to "🏦",
                listOf("रेशन", "शिधापत्रिका", "ration") to "🛒",
                listOf("मतदार", "voter", "election") to "🗳️",
                listOf("ड्रायव्हिंग", "वाहन", "driving", "licence", "license", "rcbook") to "🚗",
                listOf("पासपोर्ट", "passport") to "🛂",
                listOf("जन्म", "मृत्यू", "birth", "death") to "👶",
                listOf("वीज", "लाईट", "electricity", "बिलभरणा") to "💡",
                listOf("मोबाईल", "रिचार्ज", "recharge", "mobile") to "📱",
                listOf("शिक्षण", "विद्यार्थी", "scholarship", "शिष्यवृत्ती", "education") to "🎓",
                listOf("आरोग्य", "health", "आयुष्मान", "आभा") to "🏥",
                listOf("पोलीस", "police", "चरित्र") to "👮"
            )
            iconRules.firstOrNull { (keywords, _) -> keywords.any { name.contains(it) } }?.let {
                return it.second
            }
            // Unknown service names still receive a stable, varied icon instead of one repeated placeholder.
            val fallbackIcons = listOf("🧩", "📂", "🌐", "⭐", "🔧", "📋", "🔔", "🗂️", "📌", "🔑", "🧾", "📡")
            return fallbackIcons[(service.trim().lowercase(Locale.ROOT).hashCode() and Int.MAX_VALUE) % fallbackIcons.size]
        }
        val cardColors = listOf(
            Color.rgb(232, 242, 255), Color.rgb(238, 246, 255),
            Color.rgb(235, 248, 239), Color.rgb(250, 241, 255),
            Color.rgb(255, 247, 230), Color.rgb(232, 248, 247),
            Color.rgb(239, 243, 255), Color.rgb(255, 241, 235),
            Color.rgb(235, 246, 255), Color.rgb(246, 242, 255),
            Color.rgb(242, 246, 248)
        )
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        var index = 0
        while (index < services.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (column in 0..1) {
                val serviceIndex = index + column
                if (serviceIndex < services.size) {
                    val service = services[serviceIndex]
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(10), dp(12), dp(10), dp(12))
                        background = android.graphics.drawable.GradientDrawable().apply {
                            setColor(cardColors[serviceIndex % cardColors.size])
                            cornerRadius = dp(16).toFloat()
                            setStroke(dp(1), Color.rgb(225, 232, 240))
                        }
                        elevation = dp(3).toFloat()
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { showCustomerForm(service) }
                    }

                    val icon = TextView(this).apply {
                        text = serviceIconFor(service)
                        textSize = 29f
                        gravity = Gravity.CENTER
                    }
                    card.addView(icon, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(42)
                    ))

                    val name = TextView(this).apply {
                        text = service
                        textSize = 15f
                        setTextColor(Color.rgb(35, 48, 65))
                        gravity = Gravity.CENTER
                        setPadding(0, dp(7), 0, dp(5))
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }
                    card.addView(name, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                    ))

                    val hint = TextView(this).apply {
                        text = "सेवा निवडा  ›"
                        textSize = 12f
                        setTextColor(Color.rgb(35, 105, 175))
                        gravity = Gravity.CENTER
                    }
                    card.addView(hint)

                    row.addView(card, LinearLayout.LayoutParams(
                        0, dp(132), 1f
                    ).apply {
                        setMargins(dp(5), dp(5), dp(5), dp(5))
                    })
                } else {
                    row.addView(android.view.View(this), LinearLayout.LayoutParams(0, dp(132), 1f))
                }
            }
            list.addView(row)
            index += 2
        }

        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        addButton(page, "ग्राहक लॉगआउट") {
            firebaseAuth.signOut()
            showMessage("ग्राहक लॉगआउट झाले.")
            showHome()
        }
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }

    private fun getRequiredDocumentsForService(service: String): List<String> {
        val defaults = mapOf(
            "आधार कार्ड सेवा" to listOf("आधार कार्ड (असल्यास)", "जन्म प्रमाणपत्र (बाल आधारसाठी)", "मोबाईल नंबर", "पत्ता / ओळख पुरावा (सेवेनुसार)"),
            "पॅन कार्ड सेवा" to listOf("आधार कार्ड", "मोबाईल नंबर", "ई-मेल आयडी", "फोटो व स्वाक्षरी (लागू असल्यास)"),
            "MahaDBT अर्ज" to listOf("आधार कार्ड", "बँक पासबुक", "7/12 उतारा (लागू असल्यास)", "8-A उतारा (लागू असल्यास)", "Farmer ID / जात प्रमाणपत्र (योजनेनुसार)"),
            "जात प्रमाणपत्र" to listOf("आधार कार्ड", "रहिवासी / पत्ता पुरावा", "शाळा सोडल्याचा दाखला (लागू असल्यास)", "वडिलांचे / नातेवाईकांचे जात प्रमाणपत्र (लागू असल्यास)", "पासपोर्ट फोटो"),
            "उत्पन्न प्रमाणपत्र" to listOf("आधार कार्ड", "रहिवासी पुरावा", "उत्पन्नाचा पुरावा", "रेशन कार्ड (लागू असल्यास)", "पासपोर्ट फोटो"),
            "रहिवासी प्रमाणपत्र" to listOf("आधार कार्ड", "पत्ता पुरावा", "रेशन कार्ड / वीज बिल (लागू असल्यास)", "पासपोर्ट फोटो"),
            "रेल्वे तिकीट बुकिंग" to listOf("प्रवाशाचे पूर्ण नाव", "प्रवाशाचे वय", "प्रवासाची तारीख", "प्रवासाचे ठिकाण व वेळ", "मोबाईल नंबर"),
            "बस तिकीट बुकिंग" to listOf("प्रवाशाचे पूर्ण नाव", "प्रवासाची तारीख", "प्रवासाचे ठिकाण", "मोबाईल नंबर"),
            "विमान तिकीट बुकिंग" to listOf("ओळखपत्रानुसार पूर्ण नाव", "प्रवासाची तारीख", "प्रस्थान व गंतव्य ठिकाण", "मोबाईल नंबर", "ई-मेल आयडी"),
            "ऑनलाइन फॉर्म" to listOf("आधार कार्ड (लागू असल्यास)", "मोबाईल नंबर", "ई-मेल आयडी", "संबंधित अर्जासाठी आवश्यक कागदपत्रे"),
            "प्रिंट आणि झेरॉक्स" to listOf("मूळ कागदपत्रे किंवा स्पष्ट PDF / फोटो", "प्रिंटसाठी आवश्यक पानांची माहिती")
        )
        val prefs = getSharedPreferences("gopal_csc_checklists", MODE_PRIVATE)
        val key = "documents_" + service.hashCode()
        val saved = prefs.getString(key, null) ?: return defaults[service] ?: listOf("संबंधित सेवेसाठी आवश्यक कागदपत्रे")
        return try {
            val array = JSONArray(saved)
            List(array.length()) { index -> array.optString(index) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            defaults[service] ?: listOf("संबंधित सेवेसाठी आवश्यक कागदपत्रे")
        }
    }

    private fun showCustomerForm(service: String) {
        val page = createLayout()
        addTitle(page, "ग्राहक माहिती")

        val selected = TextView(this).apply {
            text = "निवडलेली सेवा: $service"
            textSize = 18f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(0, 8, 0, 12)
        }
        page.addView(selected)

        val scroll = ScrollView(this)
        val fields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val customerName = addField(fields, "ग्राहकाचे पूर्ण नाव")
        val phone = addField(fields, "मोबाईल नंबर", InputType.TYPE_CLASS_PHONE)
        val signedInCustomer = firebaseAuth.currentUser
        if (signedInCustomer?.email?.startsWith("customer-") == true) {
            customerName.setText(signedInCustomer.displayName.orEmpty())
            phone.setText(signedInCustomer.email!!.removePrefix("customer-").substringBefore("@"))
            phone.isEnabled = false
            phone.isFocusable = false
        }
        val fee = addField(fields, "सेवा शुल्क (₹) — Admin ने निश्चित केलेले", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        fee.setText(String.format(Locale.US, "%.2f", getServiceFee(service)))
        fee.isEnabled = false
        fee.isFocusable = false
        val reference = addField(fields, "अर्ज / संदर्भ क्रमांक (ऐच्छिक)")

        val requiredDocuments = getRequiredDocumentsForService(service)
        val requiredHeading = TextView(this).apply {
            text = "या सेवेसाठी आवश्यक कागदपत्रे"
            textSize = 17f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(4, 14, 4, 4)
        }
        fields.addView(requiredHeading)
        if (requiredDocuments.isEmpty()) {
            fields.addView(TextView(this).apply {
                text = "या सेवेसाठी आवश्यक कागदपत्रांची यादी Admin ने अद्याप दिलेली नाही."
                textSize = 14f
                setTextColor(Color.DKGRAY)
                setPadding(8, 6, 8, 10)
            })
        } else {
            requiredDocuments.forEachIndexed { index, document ->
                fields.addView(TextView(this).apply {
                    text = "• $document"
                    textSize = 15f
                    setTextColor(Color.DKGRAY)
                    setPadding(8, 5, 8, 5)
                })
            }
        }
        fields.addView(TextView(this).apply {
            text = "वरील कागदपत्रांची यादी Admin मधील Document Checklist मधून बदलता येते. आवश्यक फाइल्स खाली जोडा."
            textSize = 12f
            setTextColor(Color.GRAY)
            setPadding(8, 2, 8, 8)
        })

        selectedApplicationDocuments.clear()
        applicationDocumentsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 6, 4, 6)
        }
        fields.addView(applicationDocumentsContainer)
        refreshApplicationDocumentsList()
        addButton(fields, "＋ कागदपत्र जोडा (PDF / फोटो)") {
            if (selectedApplicationDocuments.size >= 10) {
                showMessage("जास्तीत जास्त 10 कागदपत्रे जोडता येतील.")
            } else {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                @Suppress("DEPRECATION")
                startActivityForResult(intent, chooseApplicationDocumentsRequest)
            }
        }

        val paymentLabel = TextView(this).apply {
            text = "पेमेंट स्थिती"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(0, 12, 0, 4)
        }
        fields.addView(paymentLabel)
        val paymentStatus = Spinner(this)
        val statuses = listOf("बाकी", "रोख भरले", "UPI भरले")
        paymentStatus.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, statuses
        )
        fields.addView(paymentStatus)

        scroll.addView(fields)
        page.addView(
            scroll,            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )

        addButton(page, "कोटेशन जनरेट PDF") {
            val name = customerName.text.toString().trim()
            val mobile = phone.text.toString().trim()
            val amountText = fee.text.toString().trim()
            val amount = amountText.toDoubleOrNull()

            if (name.isEmpty()) {
                customerName.error = "ग्राहकाचे नाव भरा"
                return@addButton
            }
            if (!mobile.matches(Regex("[0-9]{10}"))) {
                phone.error = "10 अंकी मोबाईल नंबर भरा"
                return@addButton
            }
            if (amount == null || amount < 0) {
                fee.error = "योग्य सेवा शुल्क भरा"
                return@addButton
            }

            showBill(
                service,
                name,
                mobile,
                amount,
                reference.text.toString().trim(),
                paymentStatus.selectedItem.toString(),
                selectedApplicationDocuments.toList()
            )
        }
        addButton(page, "मागे जा") { showServices() }
        showScreen(page)
    }

    private fun showBill(service: String, customerName: String, phone: String, amount: Double, reference: String, paymentStatus: String, documentUris: List<android.net.Uri>) {
        val billNumber = "GCSC" + System.currentTimeMillis().toString().takeLast(8)
        val date = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale("mr", "IN")).format(Date())
        val amountText = String.format(Locale.US, "%.2f", amount)
        val receipt = """
            GOPAL CSC CENTER
            ------------------------------
            कोटेशन क्रमांक: $billNumber
            अर्ज क्रमांक: GAPP${billNumber.takeLast(8)}
            अर्ज स्थिती: अर्ज प्राप्त
            दिनांक: $date
            ग्राहक: $customerName
            मोबाईल: $phone
            सेवा: $service
            संदर्भ क्रमांक: ${reference.ifBlank { "नाही" }}
            अंदाजित सेवा शुल्क: ₹$amountText
            पेमेंट स्थिती: $paymentStatus
            संचालक: Suresh Jadhav
            मोबाईल: 7875277904
            UPI: 7875277904@ybl
            ------------------------------
            धन्यवाद!
        """.trimIndent()
        val savedDocuments = persistApplicationDocuments(billNumber, documentUris)
        saveBillRecord(billNumber, date, customerName, phone, service, amount, reference, paymentStatus, receipt, savedDocuments)
        val pdf = createQuotationPdf(billNumber, date, customerName, phone, service, reference, amount, paymentStatus)
        AlertDialog.Builder(this).setTitle("कोटेशन PDF तयार झाले")
            .setMessage("तुमचे कोटेशन आता बॉक्स फॉरमॅट PDF मध्ये तयार आहे. PDF पाहण्यासाठी खालील पर्याय निवडा.")
            .setPositiveButton("PDF पाहा") { _, _ -> openPdf(pdf) }
            .setNeutralButton("WhatsApp Share") { _, _ -> sharePdf(pdf) }
            .setNegativeButton("PDF सेव्ह") { _, _ -> savePdf(pdf, billNumber) }
            .show()
    }

    private fun saveBillRecord(billNumber: String, date: String, customerName: String, phone: String, service: String, amount: Double, reference: String, paymentStatus: String, receipt: String, documents: JSONArray) {
        val prefs = getSharedPreferences("gopal_csc_records", MODE_PRIVATE)
        val records = try { JSONArray(prefs.getString("bills", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val record = JSONObject()
        record.put("billNumber", billNumber)
        record.put("applicationNo", "GAPP" + billNumber.takeLast(8))
        record.put("applicationStatus", "अर्ज प्राप्त")
        record.put("date", date)
        record.put("createdAt", System.currentTimeMillis())
        record.put("customerName", customerName)
        record.put("phone", phone)
        record.put("service", service)
        record.put("amount", amount)
        record.put("reference", reference)
        record.put("paymentStatus", paymentStatus)
        record.put("receipt", receipt)
        record.put("documents", documents)
        records.put(record)
        prefs.edit().putString("bills", records.toString()).apply()

        // Keep the existing local record and also save a cloud copy for cross-device billing.
        val cloudBill = hashMapOf<String, Any>(
            "billNumber" to billNumber,
            "applicationNo" to ("GAPP" + billNumber.takeLast(8)),
            "applicationStatus" to "अर्ज प्राप्त",
            "date" to date,
            "createdAt" to System.currentTimeMillis(),
            "customerName" to customerName,
            "phone" to phone,
            "service" to service,
            "amount" to amount,
            "reference" to reference,
            "paymentStatus" to paymentStatus,
            "receipt" to receipt,
            "documents" to documents.toString(),
            "createdBy" to (firebaseAuth.currentUser?.uid ?: "")
        )
        BillingRepository.saveBill(cloudBill) { success, error ->
            runOnUiThread {
                if (!success) {
                    Toast.makeText(
                        this,
                        "बिल मोबाईलमध्ये सेव्ह झाले; Cloud Sync अयशस्वी: ${error ?: "त्रुटी"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun loadBillRecords(): JSONArray {
        val raw = getSharedPreferences("gopal_csc_records", MODE_PRIVATE).getString("bills", "[]")
        return try { JSONArray(raw ?: "[]") } catch (_: Exception) { JSONArray() }
    }

    private fun showCustomerDirectory() {
        val page = createLayout()
        addTitle(page, "ग्राहक यादी / संपूर्ण इतिहास")
        val search = addField(page, "ग्राहकाचे नाव किंवा मोबाईल नंबर शोधा")
        val summary = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(4, 8, 4, 12)
        }
        page.addView(summary)
        val scroll = ScrollView(this)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        fun renderCustomers() {
            results.removeAllViews()
            val records = loadBillRecords()
            val grouped = linkedMapOf<String, MutableList<JSONObject>>()
            for (i in 0 until records.length()) {
                val item = records.optJSONObject(i) ?: continue
                val phone = item.optString("phone").trim()
                if (phone.isBlank()) continue
                grouped.getOrPut(phone) { mutableListOf() }.add(item)
            }

            val query = search.text.toString().trim()
            val customers = grouped.entries.filter { entry ->
                val latest = entry.value.maxByOrNull { it.optLong("createdAt", 0L) }
                val name = latest?.optString("customerName") ?: ""
                query.isEmpty() || name.contains(query, ignoreCase = true) || entry.key.contains(query)
            }.sortedByDescending { entry ->
                entry.value.maxOfOrNull { it.optLong("createdAt", 0L) } ?: 0L
            }

            val allBills = customers.sumOf { it.value.size }
            val totalAmount = customers.sumOf { entry ->
                entry.value.sumOf { it.optDouble("amount", 0.0) }
            }
            summary.text = "ग्राहक: ${customers.size}  •  बिले: $allBills\nएकूण सेवा शुल्क: ₹" +
                String.format(Locale.US, "%.2f", totalAmount)

            if (customers.isEmpty()) {
                val empty = TextView(this).apply {
                    text = "ग्राहक नोंदी उपलब्ध नाहीत किंवा शोध जुळत नाही."
                    textSize = 16f
                    setTextColor(Color.DKGRAY)
                    gravity = Gravity.CENTER
                    setPadding(12, 24, 12, 24)
                }
                results.addView(empty)
                return
            }

            customers.forEach { entry ->
                val phone = entry.key
                val bills = entry.value
                val latest = bills.maxByOrNull { it.optLong("createdAt", 0L) }!!
                val name = latest.optString("customerName", "ग्राहक")
                val total = bills.sumOf { it.optDouble("amount", 0.0) }
                val received = bills.filter {
                    val status = it.optString("paymentStatus")
                    status == "रोख भरले" || status == "UPI भरले"
                }.sumOf { it.optDouble("amount", 0.0) }
                val pending = bills.filter { it.optString("paymentStatus") == "बाकी" }
                    .sumOf { it.optDouble("amount", 0.0) }
                val latestService = latest.optString("service")
                val row = TextView(this).apply {
                    text = "$name\nमोबाईल: $phone\nएकूण बिले: ${bills.size}  |  एकूण: ₹" +
                        String.format(Locale.US, "%.2f", total) +
                        "\nजमा: ₹" + String.format(Locale.US, "%.2f", received) +
                        "  |  बाकी: ₹" + String.format(Locale.US, "%.2f", pending) +
                        "\nशेवटची सेवा: $latestService\nतपशील पाहण्यासाठी येथे टॅप करा"
                    textSize = 15f
                    setTextColor(Color.BLACK)
                    setPadding(14, 14, 14, 14)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val details = bills.sortedByDescending { it.optLong("createdAt", 0L) }
                            .joinToString("\n\n") { bill ->
                                "बिल: ${bill.optString("billNumber")}\nदिनांक: ${bill.optString("date")}" +
                                    "\nसेवा: ${bill.optString("service")}\nरक्कम: ₹" +
                                    String.format(Locale.US, "%.2f", bill.optDouble("amount", 0.0)) +
                                    "\nपेमेंट: ${bill.optString("paymentStatus")}" +
                                    "\nअर्ज क्रमांक: ${bill.optString("applicationNo")}"
                            }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("$name - ग्राहक इतिहास")
                            .setMessage("मोबाईल: $phone\nएकूण बिले: ${bills.size}\nएकूण: ₹" +
                                String.format(Locale.US, "%.2f", total) +
                                "\nजमा: ₹" + String.format(Locale.US, "%.2f", received) +
                                "\nबाकी: ₹" + String.format(Locale.US, "%.2f", pending) +
                                "\n\n$details")
                            .setPositiveButton("बंद", null).show()
                    }
                }
                results.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 5, 0, 5) })
            }
        }

        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderCustomers() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        renderCustomers()
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }

    private fun showCustomerLedger() {
        val page = createLayout()
        addTitle(page, "ग्राहक खाते उतारा")
        val search = addField(page, "ग्राहकाचे नाव किंवा मोबाईल नंबर शोधा")
        val summary = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(4, 8, 4, 12)
        }
        page.addView(summary)
        val scroll = ScrollView(this)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        fun renderLedgerCustomers() {
            results.removeAllViews()
            val records = loadBillRecords()
            val grouped = linkedMapOf<String, MutableList<JSONObject>>()
            for (i in 0 until records.length()) {
                val item = records.optJSONObject(i) ?: continue
                val phone = item.optString("phone").trim()
                if (phone.isNotBlank()) grouped.getOrPut(phone) { mutableListOf() }.add(item)
            }
            val query = search.text.toString().trim()
            val customers = grouped.entries.filter { entry ->
                val latest = entry.value.maxByOrNull { it.optLong("createdAt", 0L) }
                val name = latest?.optString("customerName") ?: ""
                query.isBlank() || name.contains(query, ignoreCase = true) || entry.key.contains(query)
            }.sortedByDescending { entry ->
                entry.value.maxOfOrNull { it.optLong("createdAt", 0L) } ?: 0L
            }
            summary.text = "एकूण ग्राहक: ${customers.size}"
            if (customers.isEmpty()) {
                results.addView(TextView(this).apply {
                    text = "ग्राहक नोंदी उपलब्ध नाहीत किंवा शोध जुळत नाही."
                    textSize = 16f
                    setTextColor(Color.DKGRAY)
                    gravity = Gravity.CENTER
                    setPadding(12, 24, 12, 24)
                })
                return
            }
            customers.forEach { entry ->
                val bills = entry.value.sortedBy { it.optLong("createdAt", 0L) }
                val latest = bills.last()
                val name = latest.optString("customerName", "ग्राहक")
                val total = bills.sumOf { it.optDouble("amount", 0.0) }
                val received = bills.filter {
                    it.optString("paymentStatus") == "रोख भरले" ||
                        it.optString("paymentStatus") == "UPI भरले"
                }.sumOf { it.optDouble("amount", 0.0) }
                val pending = bills.filter { it.optString("paymentStatus") == "बाकी" }
                    .sumOf { it.optDouble("amount", 0.0) }
                val row = TextView(this).apply {
                    text = "$name\nमोबाईल: ${entry.key}\nबिले: ${bills.size}  |  एकूण: ₹" +
                        String.format(Locale.US, "%.2f", total) +
                        "\nजमा: ₹" + String.format(Locale.US, "%.2f", received) +
                        "  |  बाकी: ₹" + String.format(Locale.US, "%.2f", pending) +
                        "\nखाते उतारा पाहण्यासाठी टॅप करा"
                    textSize = 15f
                    setTextColor(Color.BLACK)
                    setPadding(14, 14, 14, 14)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val ledgerLines = mutableListOf<String>()
                        ledgerLines.add("GOPAL CSC CENTER")
                        ledgerLines.add("CUSTOMER ACCOUNT STATEMENT")
                        ledgerLines.add("ग्राहकाचे नाव: $name")
                        ledgerLines.add("मोबाईल नंबर: ${entry.key}")
                        ledgerLines.add("अहवाल दिनांक: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date()))
                        ledgerLines.add("----------------------------------------------")
                        ledgerLines.add("एकूण बिले: ${bills.size}")
                        ledgerLines.add("एकूण बिल रक्कम: ₹" + String.format(Locale.US, "%.2f", total))
                        ledgerLines.add("जमा रक्कम: ₹" + String.format(Locale.US, "%.2f", received))
                        ledgerLines.add("बाकी रक्कम: ₹" + String.format(Locale.US, "%.2f", pending))
                        ledgerLines.add("----------------------------------------------")
                        ledgerLines.add("बिलनिहाय व्यवहार तपशील:")
                        bills.forEachIndexed { index, bill ->
                            ledgerLines.add("${index + 1}. बिल क्रमांक: ${bill.optString("billNumber")}")
                            ledgerLines.add("दिनांक: ${bill.optString("date")}")
                            ledgerLines.add("सेवा: ${bill.optString("service")}")
                            ledgerLines.add("रक्कम: ₹" + String.format(Locale.US, "%.2f", bill.optDouble("amount", 0.0)))
                            ledgerLines.add("पेमेंट स्थिती: ${bill.optString("paymentStatus")}")
                            ledgerLines.add("----------------------------------------------")
                        }
                        ledgerLines.add("Gopal CSC Center | धन्यवाद!")
                        val detailText = ledgerLines.joinToString("\n")
                        val content = TextView(this@MainActivity).apply {
                            text = detailText
                            textSize = 15f
                            setTextColor(Color.BLACK)
                            setPadding(24, 12, 24, 12)
                        }
                        val detailScroll = ScrollView(this@MainActivity).apply { addView(content) }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("$name - खाते उतारा")
                            .setView(detailScroll)
                            .setPositiveButton("PDF डाउनलोड") { _, _ ->
                                val pdf = createCustomerLedgerPdf(ledgerLines)
                                savePdf(pdf, "Ledger-${entry.key}")
                            }
                            .setNeutralButton("प्रिंट") { _, _ ->
                                val pdf = createCustomerLedgerPdf(ledgerLines)
                                openPdf(pdf)
                            }
                            .setNegativeButton("बंद", null)
                            .show()
                    }
                }
                results.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 5, 0, 5) })
            }
        }

        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderLedgerCustomers() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        renderLedgerCustomers()
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }

    private fun showBillHistory() {
        val page = createLayout()
        addTitle(page, "ग्राहक / बिल इतिहास")

        val search = addField(page, "ग्राहकाचे नाव किंवा मोबाईल नंबर शोधा")
        val dateLabel = TextView(this).apply {
            text = "निवडलेली तारीख: सर्व दिवस"
            textSize = 15f
            setTextColor(Color.DKGRAY)
            setPadding(4, 8, 4, 8)
        }
        page.addView(dateLabel)
        var selectedDate = ""

        val dateButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val chooseDate = Button(this).apply {
            text = "तारीख निवडा"
            isAllCaps = false
        }
        val clearDate = Button(this).apply {
            text = "तारीख काढा"
            isAllCaps = false
        }
        dateButtons.addView(chooseDate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dateButtons.addView(clearDate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(dateButtons)

        val scroll = ScrollView(this)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        fun renderResults() {
            results.removeAllViews()
            val records = loadBillRecords()
            val query = search.text.toString().trim()
            var count = 0
            for (i in records.length() - 1 downTo 0) {
                val item = records.optJSONObject(i) ?: continue
                val name = item.optString("customerName")
                val phone = item.optString("phone")
                val matchesText = query.isEmpty() || name.contains(query, ignoreCase = true) || phone.contains(query)
                val matchesDate = selectedDate.isEmpty() ||
                    SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(item.optLong("createdAt", 0L))) == selectedDate
                if (!matchesText || !matchesDate) continue
                count++
                val receipt = item.optString("receipt")
                val row = TextView(this).apply {
                    text = name + " | " + phone + "\n" +
                        item.optString("billNumber") + " | ₹" + item.optString("amount") +
                        "\n" + item.optString("date") + " | " + item.optString("paymentStatus")
                    textSize = 16f
                    setTextColor(Color.BLACK)
                    setPadding(14, 14, 14, 14)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity).setTitle("बिल तपशील")
                            .setMessage(receipt)
                            .setPositiveButton("पेमेंट स्थिती बदला") { _, _ ->
                                val choices = arrayOf("बाकी", "रोख भरले", "UPI भरले")
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("नवीन पेमेंट स्थिती निवडा")
                                    .setItems(choices) { _, which ->
                                        val recordsToUpdate = loadBillRecords()
                                        for (recordIndex in 0 until recordsToUpdate.length()) {
                                            val record = recordsToUpdate.optJSONObject(recordIndex) ?: continue
                                            if (record.optString("billNumber") == item.optString("billNumber")) {
                                                val oldStatus = record.optString("paymentStatus")
                                                val newStatus = choices[which]
                                                record.put("paymentStatus", newStatus)
                                                val oldReceipt = record.optString("receipt")
                                                record.put("receipt", oldReceipt.replace(
                                                    "पेमेंट स्थिती: $oldStatus",
                                                    "पेमेंट स्थिती: $newStatus"
                                                ))
                                                break
                                            }
                                        }
                                        getSharedPreferences("gopal_csc_records", MODE_PRIVATE)
                                            .edit().putString("bills", recordsToUpdate.toString()).apply()
                                        showMessage("पेमेंट स्थिती अपडेट झाली.")
                                        renderResults()
                                    }.setNegativeButton("रद्द", null).show()
                            }
                            .setNegativeButton("बंद", null).show()
                    }
                }
                results.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 5, 0, 5) })
            }
            if (count == 0) {
                val empty = TextView(this).apply {
                    text = "या शोधासाठी कोणतेही बिल सापडले नाही."
                    textSize = 16f
                    setTextColor(Color.DKGRAY)
                    gravity = Gravity.CENTER
                    setPadding(12, 24, 12, 24)
                }
                results.addView(empty)
            }
            dateLabel.text = if (selectedDate.isEmpty()) "निवडलेली तारीख: सर्व दिवस"
                else "निवडलेली तारीख: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(
                    SimpleDateFormat("yyyyMMdd", Locale.US).parse(selectedDate)!!
                )
            page.contentDescription = "एकूण सापडलेली बिले: $count"
        }

        chooseDate.setOnClickListener {
            val calendar = java.util.Calendar.getInstance()
            DatePickerDialog(this, { _, year, month, day ->
                val selected = java.util.Calendar.getInstance().apply {
                    set(year, month, day, 12, 0, 0)
                }
                selectedDate = SimpleDateFormat("yyyyMMdd", Locale.US).format(selected.time)
                renderResults()
            }, calendar.get(java.util.Calendar.YEAR), calendar.get(java.util.Calendar.MONTH),
                calendar.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }
        clearDate.setOnClickListener {
            selectedDate = ""
            renderResults()
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderResults() }
            override fun afterTextChanged(s: android.text.Editable?) {}        })

        renderResults()
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }


    private fun showPaymentReminders() {
        val page = createLayout()
        addTitle(page, "ग्राहक पेमेंट रिमाइंडर")
        val search = addField(page, "ग्राहकाचे नाव किंवा मोबाईल नंबर शोधा")
        val summary = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(4, 8, 4, 12)
        }
        page.addView(summary)
        val scroll = ScrollView(this)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        fun renderPendingCustomers() {
            results.removeAllViews()
            val records = loadBillRecords()
            val grouped = linkedMapOf<String, MutableList<JSONObject>>()
            for (i in 0 until records.length()) {
                val item = records.optJSONObject(i) ?: continue
                if (item.optString("paymentStatus") != "बाकी") continue
                val phone = item.optString("phone").filter { it.isDigit() }
                if (phone.length != 10) continue
                grouped.getOrPut(phone) { mutableListOf() }.add(item)
            }

            val query = search.text.toString().trim()
            val customers = grouped.entries.mapNotNull { entry ->
                val bills = entry.value
                val latest = bills.maxByOrNull { it.optLong("createdAt", 0L) } ?: return@mapNotNull null
                val name = latest.optString("customerName", "ग्राहक")
                if (query.isNotEmpty() &&
                    !name.contains(query, ignoreCase = true) &&
                    !entry.key.contains(query)) return@mapNotNull null
                Triple(entry.key, bills, latest)
            }.sortedByDescending { it.second.maxOfOrNull { bill -> bill.optLong("createdAt", 0L) } ?: 0L }

            val totalPending = customers.sumOf { customer ->
                customer.second.sumOf { it.optDouble("amount", 0.0) }
            }
            summary.text = "बाकी असलेले ग्राहक: ${customers.size}\nएकूण बाकी रक्कम: ₹" +
                String.format(Locale.US, "%.2f", totalPending)

            if (customers.isEmpty()) {
                results.addView(TextView(this).apply {
                    text = if (query.isBlank()) "सध्या कोणत्याही ग्राहकाचे पेमेंट बाकी नाही."
                        else "या शोधासाठी बाकी पेमेंट सापडले नाही."
                    textSize = 16f
                    setTextColor(Color.DKGRAY)
                    gravity = Gravity.CENTER
                    setPadding(12, 24, 12, 24)
                })
                return
            }

            customers.forEach { customer ->
                val phone = customer.first
                val bills = customer.second
                val latest = customer.third
                val name = latest.optString("customerName", "ग्राहक")
                val pendingAmount = bills.sumOf { it.optDouble("amount", 0.0) }
                val billNumbers = bills.joinToString(", ") { it.optString("billNumber") }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(12, 10, 12, 10)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                }
                card.addView(TextView(this).apply {
                    text = "$name\nमोबाईल: $phone\nबाकी बिले: ${bills.size}\nबाकी रक्कम: ₹" +
                        String.format(Locale.US, "%.2f", pendingAmount) +
                        "\nबिल क्रमांक: $billNumbers"
                    textSize = 16f
                    setTextColor(Color.BLACK)
                    setPadding(4, 4, 4, 8)
                })
                val smsButton = Button(this).apply {
                    text = "SMS रिमाइंडर तयार करा"
                    isAllCaps = false
                    setOnClickListener {
                        val message = "नमस्कार $name, Gopal CSC Center येथे आपल्या " +
                            "${bills.size} बिलांची एकूण ₹" +
                            String.format(Locale.US, "%.2f", pendingAmount) +
                            " रक्कम बाकी आहे. बिल क्रमांक: $billNumbers. कृपया पेमेंट करावे. " +
                            "धन्यवाद! - Gopal CSC Center"
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("SMS तपासा")
                            .setMessage("प्रति: $phone\n\n$message\n\nSMS अॅप उघडून तुम्ही स्वतः पाठवू शकता.")
                            .setPositiveButton("SMS अॅप उघडा") { _, _ ->
                                openSmsComposer(phone, message)
                            }
                            .setNegativeButton("रद्द", null)
                            .show()
                    }
                }
                card.addView(smsButton)
                results.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 5, 0, 6) })
            }
        }

        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderPendingCustomers() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        renderPendingCustomers()
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }

    private fun showApplicationTracking() {
        val isAdmin = firebaseAuth.currentUser?.email == authorizedAdminEmail
        val page = createLayout()
        addTitle(page, "अर्ज ट्रॅकिंग")
        val note = TextView(this).apply {
            text = if (isAdmin) {
                "अर्ज क्रमांक किंवा ग्राहकाचा मोबाईल नंबर टाकून अर्ज शोधा. अर्जावर टॅप करून स्थिती बदला.\n\nटीप: सध्या नोंदी या फोनमध्येच सेव्ह होतात."
            } else {
                "अर्ज क्रमांक किंवा ग्राहकाचा मोबाईल नंबर टाकून अर्ज शोधा. येथे अर्जाची स्थिती पाहता येईल. स्थिती बदलण्याचा अधिकार फक्त Admin कडे आहे."
            }
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(4, 4, 4, 12)
        }
        page.addView(note)
        val search = addField(page, "अर्ज क्रमांक / मोबाईल नंबर")
        var selectedDate = ""
        val dateLabel = TextView(this).apply {
            text = "निवडलेली तारीख: सर्व दिवस"
            textSize = 15f
            setTextColor(Color.DKGRAY)
            setPadding(4, 6, 4, 6)
        }
        page.addView(dateLabel)
        val dateButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val chooseDate = Button(this).apply { text = "तारीख निवडा"; isAllCaps = false }
        val clearDate = Button(this).apply { text = "तारीख काढा"; isAllCaps = false }
        dateButtons.addView(chooseDate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dateButtons.addView(clearDate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(dateButtons)
        val scroll = ScrollView(this)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        page.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val statuses = arrayOf("अर्ज प्राप्त", "प्रक्रियेत", "पूर्ण")
        var cloudApplications: List<Map<String, Any>> = emptyList()
        fun render() {
            results.removeAllViews()
            val records = loadBillRecords()
            // Merge cross-device Cloud submissions with this phone's local records.
            cloudApplications.forEach { cloud ->
                val cloudBillNo = cloud["billNumber"]?.toString().orEmpty()
                if (cloudBillNo.isBlank()) return@forEach
                val cloudItem = JSONObject()
                cloud.forEach { (key, value) ->
                    when (value) {
                        is Map<*, *> -> cloudItem.put(key, JSONObject(value))
                        is List<*> -> cloudItem.put(key, JSONArray(value))
                        else -> cloudItem.put(key, value)
                    }
                }
                val rawDocuments = cloud["documents"]
                if (rawDocuments is String) {
                    try { cloudItem.put("documents", JSONArray(rawDocuments)) } catch (_: Exception) {}
                }
                var replaced = false
                for (index in 0 until records.length()) {
                    val existing = records.optJSONObject(index) ?: continue
                    if (existing.optString("billNumber") == cloudBillNo) {
                        records.put(index, cloudItem)
                        replaced = true
                        break
                    }
                }
                if (!replaced) records.put(cloudItem)
            }
            val query = search.text.toString().trim()
            var count = 0
            for (i in records.length() - 1 downTo 0) {
                val item = records.optJSONObject(i) ?: continue
                val appNo = item.optString("applicationNo", "GAPP" + item.optString("billNumber").takeLast(8))
                val phone = item.optString("phone")
                val name = item.optString("customerName")
                val matchesQuery = query.isEmpty() || appNo.contains(query, true) || phone.contains(query) || name.contains(query, true)
                val matchesDate = selectedDate.isEmpty() || SimpleDateFormat("yyyyMMdd", Locale.US)
                    .format(Date(item.optLong("createdAt", 0L))) == selectedDate
                if (!matchesQuery || !matchesDate) continue
                count++
                val billNo = item.optString("billNumber")
                val status = item.optString("applicationStatus", "अर्ज प्राप्त")
                val row = TextView(this).apply {
                    text = "अर्ज क्र.: " + appNo + "\nग्राहक: " + name + "\nमोबाईल: " + phone + "\nसेवा: " + item.optString("service") + "\nस्थिती: " + status
                    textSize = 16f
                    setTextColor(Color.BLACK)
                    setPadding(14, 14, 14, 14)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val options = if (isAdmin) {
                            arrayOf("अर्जाची स्थिती बदला", "अर्ज पावती PDF / WhatsApp", "जोडलेली कागदपत्रे पाहा")
                        } else {
                            arrayOf("अर्ज पावती PDF / WhatsApp", "जोडलेली कागदपत्रे पाहा")
                        }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("अर्ज पर्याय")
                            .setItems(options) { _, choice ->
                                if (isAdmin && choice == 0) {
                                    val selected = statuses.indexOf(status).let { if (it < 0) 0 else it }
                                    AlertDialog.Builder(this@MainActivity).setTitle("अर्ज स्थिती बदला")
                                        .setSingleChoiceItems(statuses, selected) { dialog, which ->
                                            updateApplicationStatus(billNo, statuses[which])
                                            dialog.dismiss()
                                            render()
                                        }.setNegativeButton("रद्द", null).show()
                                } else {
                                    val action = if (isAdmin) choice else choice + 1
                                    if (action == 1) showApplicationReceipt(item)
                                    else showApplicationDocuments(item)
                                }
                            }.setNegativeButton("बंद", null).show()
                    }
                }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(6, 4, 6, 4)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                }
                card.addView(row, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (isAdmin) {
                    val deleteButton = Button(this).apply {
                        text = "डिलीट"
                        isAllCaps = false
                        setTextColor(Color.WHITE)
                        setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(190, 45, 45)))
                        setOnClickListener {
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("अर्ज डिलीट करायचा?")
                                .setMessage("ग्राहक: $name\\nअर्ज क्र.: $appNo\\nहा अर्ज आणि त्याची जोडलेली कागदपत्रे हटवली जातील. ही कृती परत करता येणार नाही.")
                                .setPositiveButton("हो, डिलीट करा") { _, _ ->
                                    val currentRecords = loadBillRecords()
                                    val updatedRecords = JSONArray()
                                    for (recordIndex in 0 until currentRecords.length()) {
                                        val record = currentRecords.optJSONObject(recordIndex) ?: continue
                                        if (record.optString("billNumber") != billNo) updatedRecords.put(record)
                                    }
                                    getSharedPreferences("gopal_csc_records", MODE_PRIVATE)
                                        .edit().putString("bills", updatedRecords.toString()).apply()
                                    File(filesDir, "application_documents/$billNo").deleteRecursively()
                                    BillingRepository.deleteBill(billNo) { success, error ->
                                        runOnUiThread {
                                            if (!success) Toast.makeText(this@MainActivity,
                                                "फोनमधून अर्ज डिलीट झाला; Cloud मधून डिलीट करताना त्रुटी: ${error ?: "त्रुटी"}",
                                                Toast.LENGTH_LONG).show()
                                            else Toast.makeText(this@MainActivity, "अर्ज डिलीट झाला.", Toast.LENGTH_SHORT).show()
                                            render()
                                        }
                                    }
                                }
                                .setNegativeButton("रद्द", null)
                                .show()
                        }
                    }
                    card.addView(deleteButton, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ))
                }
                results.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 5, 0, 5) })
            }
            if (count == 0) results.addView(TextView(this).apply { text = "अर्ज सापडला नाही."; textSize = 16f; setTextColor(Color.DKGRAY); gravity = Gravity.CENTER; setPadding(12, 24, 12, 24) })
            dateLabel.text = if (selectedDate.isEmpty()) "निवडलेली तारीख: सर्व दिवस" else
                "निवडलेली तारीख: " + SimpleDateFormat("dd-MM-yyyy", Locale.US)
                    .format(SimpleDateFormat("yyyyMMdd", Locale.US).parse(selectedDate)!!)
        }
        chooseDate.setOnClickListener {
            val calendar = java.util.Calendar.getInstance()
            DatePickerDialog(this, { _, year, month, day ->
                val chosen = java.util.Calendar.getInstance().apply { set(year, month, day, 12, 0, 0) }
                selectedDate = SimpleDateFormat("yyyyMMdd", Locale.US).format(chosen.time)
                render()
            }, calendar.get(java.util.Calendar.YEAR), calendar.get(java.util.Calendar.MONTH),
                calendar.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }
        clearDate.setOnClickListener { selectedDate = ""; render() }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        render()
        addButton(page, "मुख्य पानावर जा") {
            cloudApplicationsListener?.remove()
            cloudApplicationsListener = null
            showHome()
        }
        showScreen(page)
        cloudApplicationsListener?.remove()
        cloudApplicationsListener = null
        if (isAdmin) {
            cloudApplicationsListener = BillingRepository.listenToApplications(
                onChanged = { applications ->
                    runOnUiThread {
                        cloudApplications = applications
                        render()
                    }
                },
                onError = { error ->
                    runOnUiThread {
                        note.text = "Cloud अर्ज Sync त्रुटी: $error"
                    }
                }
            )
        }
    }

    private fun getApplicationDocumentName(uri: android.net.Uri): String {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "कागदपत्र"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) name = cursor.getString(index) ?: name
        }
        return name
    }

    private fun refreshApplicationDocumentsList() {
        val container = applicationDocumentsContainer ?: return
        container.removeAllViews()
        if (selectedApplicationDocuments.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "अद्याप कोणतेही कागदपत्र जोडलेले नाही."
                textSize = 14f
                setTextColor(Color.DKGRAY)
                setPadding(4, 6, 4, 6)
            })
            return
        }
        container.addView(TextView(this).apply {
            text = "निवडलेली कागदपत्रे (${selectedApplicationDocuments.size}/10)"
            textSize = 15f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(4, 8, 4, 4)
        })
        selectedApplicationDocuments.toList().forEachIndexed { index, uri ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(2, 2, 2, 2)
            }
            row.addView(TextView(this).apply {
                text = "${index + 1}. ${getApplicationDocumentName(uri)}"
                textSize = 13f
                setTextColor(Color.DKGRAY)
                maxLines = 2
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "हटवा"
                textSize = 12f
                isAllCaps = false
                setOnClickListener {
                    selectedApplicationDocuments.remove(uri)
                    refreshApplicationDocumentsList()
                }
            })
            row.addView(Button(this).apply {
                text = "पहा"
                textSize = 12f
                isAllCaps = false
                setOnClickListener { openApplicationDocument(uri) }
            })
            container.addView(row)
        }
    }

    private fun openApplicationDocument(uri: android.net.Uri) {
        try {
            val mimeType = contentResolver.getType(uri) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "कागदपत्र पाहण्यासाठी अॅप निवडा"))
        } catch (_: Exception) {
            showMessage("हे कागदपत्र उघडण्यासाठी योग्य अॅप उपलब्ध नाही.")
        }
    }

    private fun persistApplicationDocuments(billNumber: String, uris: List<android.net.Uri>): JSONArray {
        val saved = JSONArray()
        if (uris.isEmpty()) return saved
        val folder = File(filesDir, "application_documents/$billNumber")
        if (!folder.exists() && !folder.mkdirs()) {
            showMessage("कागदपत्रांसाठी फोल्डर तयार झाले नाही.")
            return saved
        }
        var failed = 0
        uris.take(10).forEachIndexed { index, uri ->
            try {
                var displayName = "document_${index + 1}"
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && nameIndex >= 0) displayName = cursor.getString(nameIndex) ?: displayName
                }
                val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "document_${index + 1}" }
                val destination = File(folder, "${index + 1}_$safeName")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count <= 0) break
                            total += count
                            if (total > 15L * 1024L * 1024L) throw IllegalArgumentException("फाइल 15 MB पेक्षा मोठी आहे")
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: throw IllegalStateException("फाइल वाचता आली नाही")
                saved.put(JSONObject().put("name", displayName).put("path", "application_documents/$billNumber/${destination.name}")
                    .put("mimeType", contentResolver.getType(uri) ?: "*/*"))
            } catch (_: Exception) {
                failed++
            }
        }
        if (uris.size > 10) failed += uris.size - 10
        if (failed > 0) showMessage("$failed कागदपत्रे जोडता आली नाहीत. प्रत्येक फाइल 15 MB पर्यंत आणि जास्तीत जास्त 10 फाइल निवडा.")
        return saved
    }

    private fun showApplicationDocuments(item: JSONObject) {
        val documents = item.optJSONArray("documents") ?: JSONArray()
        if (documents.length() == 0) {
            showMessage("या अर्जासोबत कागदपत्रे जोडलेली नाहीत.")
            return
        }
        val labels = Array(documents.length()) { index -> documents.optJSONObject(index)?.optString("name", "कागदपत्र ${index + 1}") ?: "कागदपत्र ${index + 1}" }
        AlertDialog.Builder(this)
            .setTitle("जोडलेली कागदपत्रे")
            .setItems(labels) { _, which ->
                val document = documents.optJSONObject(which) ?: return@setItems
                val file = File(filesDir, document.optString("path"))
                if (!file.exists()) {
                    showMessage("कागदपत्र या फोनमध्ये उपलब्ध नाही. कदाचित अॅप डेटा बदलला किंवा Restore केला आहे.")
                    return@setItems
                }
                try {
                    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, document.optString("mimeType", "*/*"))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(viewIntent)
                } catch (_: Exception) {
                    showMessage("ही फाइल उघडण्यासाठी योग्य अॅप उपलब्ध नाही.")
                }
            }
            .setNegativeButton("बंद", null)
            .show()
    }

    private fun createApplicationReceiptPdf(item: JSONObject, appNo: String, billNo: String, date: String): File {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 78, 130)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val thinLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(190, 205, 220)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 67, 120)
            textSize = 23f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(70, 85, 100)
            textSize = 11f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 67, 120)
            textSize = 19f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 75, 90)
            textSize = 12f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 14f
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 105, 75)
            textSize = 21f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val sectionFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(235, 242, 250)
            style = Paint.Style.FILL
        }

        canvas.drawRoundRect(24f, 24f, 571f, 818f, 12f, 12f, borderPaint)
        try {
            val logo = BitmapFactory.decodeResource(resources, R.drawable.gopal_logo)
            if (logo != null) {
                canvas.drawBitmap(logo, null, android.graphics.Rect(42, 42, 100, 100), Paint(Paint.ANTI_ALIAS_FLAG))
                logo.recycle()
            }
        } catch (_: Exception) { }

        canvas.drawText("GOPAL CSC CENTER", 112f, 62f, headerPaint)
        canvas.drawText("Online Government & Digital Services", 112f, 82f, subPaint)
        canvas.drawText("संचालक: Suresh Jadhav  |  मोबाईल: 7875277904", 112f, 101f, subPaint)
        canvas.drawLine(40f, 118f, 555f, 118f, borderPaint)
        canvas.drawText("अर्ज प्राप्ती पावती / APPLICATION RECEIPT", 95f, 151f, titlePaint)

        canvas.drawRoundRect(40f, 169f, 555f, 238f, 7f, 7f, thinLine)
        canvas.drawRoundRect(40f, 169f, 555f, 202f, 7f, 7f, sectionFill)
        canvas.drawText("अर्ज क्रमांक", 55f, 191f, labelPaint)
        canvas.drawText(appNo.take(28), 170f, 191f, valuePaint)
        canvas.drawText("दिनांक", 380f, 191f, labelPaint)
        canvas.drawText(date.take(22), 430f, 191f, smallPaint)
        canvas.drawText("बिल क्रमांक", 55f, 225f, labelPaint)
        canvas.drawText(billNo.take(30), 170f, 225f, valuePaint)

        canvas.drawRoundRect(40f, 252f, 555f, 375f, 7f, 7f, thinLine)
        canvas.drawRoundRect(40f, 252f, 555f, 286f, 7f, 7f, sectionFill)
        canvas.drawText("ग्राहकाची माहिती", 55f, 275f, labelPaint)
        canvas.drawText("ग्राहकाचे पूर्ण नाव", 55f, 312f, labelPaint)
        canvas.drawText(item.optString("customerName").take(42), 220f, 312f, valuePaint)
        canvas.drawLine(55f, 324f, 540f, 324f, thinLine)
        canvas.drawText("मोबाईल नंबर", 55f, 350f, labelPaint)
        canvas.drawText(item.optString("phone").take(20), 220f, 350f, valuePaint)

        canvas.drawRoundRect(40f, 390f, 555f, 568f, 7f, 7f, thinLine)
        canvas.drawRoundRect(40f, 390f, 555f, 424f, 7f, 7f, sectionFill)
        canvas.drawText("अर्ज / सेवा तपशील", 55f, 413f, labelPaint)
        canvas.drawText("सेवेचे नाव", 55f, 452f, labelPaint)
        canvas.drawText(item.optString("service").take(45), 190f, 452f, valuePaint)
        canvas.drawLine(55f, 465f, 540f, 465f, thinLine)
        canvas.drawText("संदर्भ क्रमांक", 55f, 492f, labelPaint)
        canvas.drawText(item.optString("reference").ifBlank { "नमूद नाही" }.take(42), 190f, 492f, valuePaint)
        canvas.drawLine(55f, 505f, 540f, 505f, thinLine)
        canvas.drawText("अर्जाची स्थिती", 55f, 535f, labelPaint)
        canvas.drawText(item.optString("applicationStatus", "अर्ज प्राप्त").take(28), 190f, 535f, valuePaint)
        canvas.drawText("पेमेंट स्थिती: " + item.optString("paymentStatus").take(28), 55f, 557f, smallPaint)

        canvas.drawRoundRect(40f, 584f, 555f, 652f, 7f, 7f, thinLine)
        canvas.drawText("सेवा शुल्क", 58f, 612f, labelPaint)
        canvas.drawText("₹ " + String.format(Locale.US, "%.2f", item.optDouble("amount", 0.0)), 365f, 625f, amountPaint)
        canvas.drawText("ही अर्ज प्राप्ती पावती आहे.", 58f, 638f, smallPaint)

        canvas.drawText("ग्राहकांसाठी सूचना", 48f, 684f, labelPaint)
        canvas.drawText("अर्जाची सद्यस्थिती जाणून घेण्यासाठी Gopal CSC Center येथे संपर्क साधा.", 48f, 706f, smallPaint)
        val signaturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 67, 120)
            textSize = 21f
            typeface = android.graphics.Typeface.create("cursive", android.graphics.Typeface.BOLD_ITALIC)
        }
        canvas.drawText("Suresh Jadhav", 315f, 738f, signaturePaint)
        canvas.drawLine(310f, 752f, 445f, 752f, thinLine)
        canvas.drawText("अधिकृत स्वाक्षरी", 333f, 771f, labelPaint)
        val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 105, 78)
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        canvas.drawCircle(500f, 731f, 39f, stampPaint)
        canvas.drawCircle(500f, 731f, 33f, stampPaint)
        val stampCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 105, 78)
            textSize = 16f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("CSC", 500f, 736f, stampCenter)
        canvas.drawText("धन्यवाद! आपली सेवा करण्याची संधी दिल्याबद्दल आभारी आहोत.", 48f, 800f, smallPaint)

        document.finishPage(page)
        val safeName = appNo.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(cacheDir, "Gopal-CSC-Application-$safeName.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun showApplicationReceipt(item: JSONObject) {
        val appNo = item.optString("applicationNo", "GAPP" + item.optString("billNumber").takeLast(8))
        val billNo = item.optString("billNumber")
        val date = item.optString("date")
        val receipt = """
            GOPAL CSC CENTER
            ==============================
                 अर्ज प्राप्ती पावती
            ==============================
            अर्ज क्रमांक: $appNo
            बिल क्रमांक: $billNo
            दिनांक: $date

            ग्राहकाचे नाव: ${item.optString("customerName")}
            मोबाईल नंबर: ${item.optString("phone")}
            सेवा: ${item.optString("service")}
            संदर्भ क्रमांक: ${item.optString("reference").ifBlank { "नाही" }}

            अर्जाची सद्यस्थिती:
            ${item.optString("applicationStatus", "अर्ज प्राप्त")}

            सेवा शुल्क: Rs. ${String.format(Locale.US, "%.2f", item.optDouble("amount", 0.0))}
            पेमेंट स्थिती: ${item.optString("paymentStatus")}

            संचालक: Suresh Jadhav
            संपर्क: 7875277904
            UPI: 7875277904@ybl
            ==============================
                 धन्यवाद!
        """.trimIndent()
        val safeName = appNo.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val pdf = createApplicationReceiptPdf(item, appNo, billNo, date)
        AlertDialog.Builder(this).setTitle("अर्ज पावती")
            .setMessage(receipt)
            .setItems(arrayOf("PDF डाउनलोड", "प्रिंट", "WhatsApp शेअर")) { _, choice ->
                when (choice) {
                    0 -> savePdf(pdf, "Arj-Pavati-$safeName")
                    1 -> openPdf(pdf)
                    2 -> sharePdf(pdf)
                }
            }
            .setNegativeButton("बंद", null).show()
    }

    private fun updateApplicationStatus(billNumber: String, status: String) {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            showMessage("अर्जाची स्थिती बदलण्याचा अधिकार फक्त Admin कडे आहे.")
            return
        }
        val records = loadBillRecords()
        var found = false
        var alreadyPrepared = false
        for (i in 0 until records.length()) {
            val item = records.optJSONObject(i) ?: continue
            if (item.optString("billNumber") == billNumber) {
                found = true
                alreadyPrepared = item.optString("lastSmsPreparedStatus") == status
                if (item.optString("applicationStatus", "अर्ज प्राप्त") != status) {
                    item.put("applicationStatus", status)
                }
                break
            }
        }
        if (found) {
            getSharedPreferences("gopal_csc_records", MODE_PRIVATE).edit()
                .putString("bills", records.toString()).apply()
        }
        BillingRepository.updateApplicationStatus(billNumber, status) { success, error ->
            runOnUiThread {
                if (!success) showMessage("Cloud स्थिती अपडेट झाली नाही: ${error ?: "त्रुटी"}")
            }
        }
        if (!found) {
            showMessage("Cloud अर्जाची स्थिती अपडेट करण्यासाठी पाठवली.")
            return
        }
        if (alreadyPrepared) {
            showMessage("या स्थितीसाठी SMS मजकूर आधीच तयार केला आहे.")
            return
        }
        prepareApplicationStatusSms(billNumber, status)
    }

    private fun prepareApplicationStatusSms(billNumber: String, status: String) {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            showMessage("SMS तयार करण्याचा अधिकार फक्त Admin कडे आहे.")
            return
        }
        val records = loadBillRecords()
        var target: JSONObject? = null
        for (i in 0 until records.length()) {
            val item = records.optJSONObject(i) ?: continue
            if (item.optString("billNumber") == billNumber) {
                target = item
                break
            }
        }
        val item = target ?: run {
            showMessage("अर्ज नोंद सापडली नाही.")
            return
        }
        val phoneDigits = item.optString("phone").filter { it.isDigit() }
        val destination = when {
            phoneDigits.length == 10 -> "+91$phoneDigits"
            phoneDigits.length == 12 && phoneDigits.startsWith("91") -> "+$phoneDigits"
            else -> {
                showMessage("ग्राहकाचा मोबाईल नंबर योग्य नाही. अर्ज स्थिती सेव्ह झाली.")
                return
            }
        }
        val appNo = item.optString("applicationNo", "GAPP" + billNumber.takeLast(8))
        val customerName = item.optString("customerName", "ग्राहक")
        val service = item.optString("service", "")
        val message = "Gopal CSC Center: प्रिय $customerName, तुमच्या अर्ज क्र. $appNo ($service) ची स्थिती '$status' झाली आहे."
        try {
            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = android.net.Uri.parse("smsto:$destination")
                putExtra("sms_body", message)
            }
            // Do not pre-check resolveActivity: Android 11+ package visibility can
            // hide SMS handlers from queries even when a default Messages app exists.
            item.put("lastSmsPreparedStatus", status)
            getSharedPreferences("gopal_csc_records", MODE_PRIVATE).edit()
                .putString("bills", records.toString()).apply()
            startActivity(smsIntent)
            showMessage("SMS मजकूर तयार आहे. Messages अॅपमध्ये तपासून Send दाबा.")
        } catch (e: android.content.ActivityNotFoundException) {
            showMessage("SMS अॅप उघडता आले नाही. Messages अॅपचे Default SMS सेटिंग तपासा. अर्ज स्थिती सेव्ह झाली.")
        } catch (e: Exception) {
            showMessage("अर्ज स्थिती सेव्ह झाली; SMS उघडताना त्रुटी आली.")
        }
    }


    private var pendingBackupJson: String? = null

    private fun showBackupRestore() {
        AlertDialog.Builder(this)
            .setTitle("डेटा बॅकअप / Restore")
            .setMessage("बिलांची आणि Document Checklist मधील माहितीचा JSON बॅकअप तयार करा. Restore केल्यास बॅकअपमधील माहिती या फोनवर परत येईल.")
            .setPositiveButton("बॅकअप तयार करा") { _, _ -> createBackupFile() }
            .setNeutralButton("बॅकअप Restore") { _, _ -> chooseBackupFile() }
            .setNegativeButton("बंद", null)
            .show()
    }

    private fun createBackupFile() {
        val root = JSONObject()
        root.put("app", "Gopal CSC Center")
        root.put("backupVersion", 1)
        root.put("createdAt", System.currentTimeMillis())
        val records = JSONObject()
        records.put("bills", getSharedPreferences("gopal_csc_records", MODE_PRIVATE).getString("bills", "[]") ?: "[]")
        root.put("records", records)

        val checklistPrefs = getSharedPreferences("gopal_csc_checklists", MODE_PRIVATE)
        val checklist = JSONObject()
        checklistPrefs.all.forEach { (key, value) ->
            when (value) {
                is String -> checklist.put(key, JSONObject().put("type", "string").put("value", value))
                is Set<*> -> {
                    val values = JSONArray()
                    value.filterIsInstance<String>().forEach { values.put(it) }
                    checklist.put(key, JSONObject().put("type", "set").put("value", values))
                }
            }
        }
        root.put("checklists", checklist)
        pendingBackupJson = root.toString(2)

        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "Gopal-CSC-Backup.json")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, 702)
    }

    private fun chooseBackupFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, 703)
    }

    private fun restoreBackup(uri: android.net.Uri) {
        try {
            val jsonText = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw Exception("फाइल वाचता आली नाही")
            val root = JSONObject(jsonText)
            if (root.optString("app") != "Gopal CSC Center" || !root.has("records") || !root.has("checklists")) {
                throw Exception("ही Gopal CSC Center ची वैध बॅकअप फाइल नाही.")
            }
            val bills = root.getJSONObject("records").optString("bills", "[]")
            JSONArray(bills)
            val checklist = root.getJSONObject("checklists")
            val recordsPrefs = getSharedPreferences("gopal_csc_records", MODE_PRIVATE)
            val checklistPrefs = getSharedPreferences("gopal_csc_checklists", MODE_PRIVATE)
            val checklistEditor = checklistPrefs.edit().clear()
            val keys = checklist.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = checklist.getJSONObject(key)
                when (entry.optString("type")) {
                    "string" -> checklistEditor.putString(key, entry.optString("value"))
                    "set" -> {
                        val values = entry.optJSONArray("value") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until values.length()) set.add(values.optString(i))
                        checklistEditor.putStringSet(key, set)
                    }
                }
            }
            recordsPrefs.edit().putString("bills", bills).apply()
            checklistEditor.apply()
            showMessage("बॅकअप Restore यशस्वी झाले.")
            showHome()
        } catch (e: Exception) {
            showMessage("Restore अयशस्वी: " + (e.message ?: "फाइल तपासा"))
        }
    }

    private fun showDocumentChecklist() {
        val page = createLayout()
        addTitle(page, "आवश्यक कागदपत्रांची यादी")

        val serviceLabel = TextView(this).apply {
            text = "सेवा निवडा"
            textSize = 16f
            setTextColor(Color.DKGRAY)
        }
        page.addView(serviceLabel)
        val serviceSpinner = Spinner(this)
        serviceSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, services
        )
        page.addView(serviceSpinner)

        val hint = TextView(this).apply {
            text = "कागदपत्रे टिकमार्क करा. नवीन कागदपत्र Add करा किंवा नको असलेले Delete करा."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, 10, 0, 10)
        }
        page.addView(hint)

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val newDocument = EditText(this).apply {
            setHint("नवीन कागदपत्राचे नाव")
            textSize = 16f
            setSingleLine(true)
            setPadding(10, 8, 10, 8)
        }
        addRow.addView(newDocument, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val addDocument = Button(this).apply {
            text = "Add"
            isAllCaps = false        }
        addRow.addView(addDocument)
        page.addView(addRow)

        val scroll = ScrollView(this)
        val checklistLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(checklistLayout)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val defaultChecklist = mapOf(
            "आधार कार्ड सेवा" to listOf("आधार कार्ड (असल्यास)", "जन्म प्रमाणपत्र (बाल आधारसाठी)", "मोबाईल नंबर", "पत्ता / ओळख पुरावा (सेवेनुसार)"),
            "पॅन कार्ड सेवा" to listOf("आधार कार्ड", "मोबाईल नंबर", "ई-मेल आयडी", "फोटो व स्वाक्षरी (लागू असल्यास)"),
            "MahaDBT अर्ज" to listOf("आधार कार्ड", "बँक पासबुक", "7/12 उतारा (लागू असल्यास)", "8-A उतारा (लागू असल्यास)", "Farmer ID / जात प्रमाणपत्र (योजनेनुसार)"),
            "जात प्रमाणपत्र" to listOf("आधार कार्ड", "रहिवासी / पत्ता पुरावा", "शाळा सोडल्याचा दाखला (लागू असल्यास)", "वडिलांचे / नातेवाईकांचे जात प्रमाणपत्र (लागू असल्यास)", "पासपोर्ट फोटो"),
            "उत्पन्न प्रमाणपत्र" to listOf("आधार कार्ड", "रहिवासी पुरावा", "उत्पन्नाचा पुरावा", "रेशन कार्ड (लागू असल्यास)", "पासपोर्ट फोटो"),
            "रहिवासी प्रमाणपत्र" to listOf("आधार कार्ड", "पत्ता पुरावा", "रेशन कार्ड / वीज बिल (लागू असल्यास)", "पासपोर्ट फोटो"),
            "रेल्वे तिकीट बुकिंग" to listOf("प्रवाशाचे पूर्ण नाव", "प्रवाशाचे वय", "प्रवासाची तारीख", "प्रवासाचे ठिकाण व वेळ", "मोबाईल नंबर"),
            "बस तिकीट बुकिंग" to listOf("प्रवाशाचे पूर्ण नाव", "प्रवासाची तारीख", "प्रवासाचे ठिकाण", "मोबाईल नंबर"),
            "विमान तिकीट बुकिंग" to listOf("ओळखपत्रानुसार पूर्ण नाव", "प्रवासाची तारीख", "प्रस्थान व गंतव्य ठिकाण", "मोबाईल नंबर", "ई-मेल आयडी"),
            "ऑनलाइन फॉर्म" to listOf("आधार कार्ड (लागू असल्यास)", "मोबाईल नंबर", "ई-मेल आयडी", "संबंधित अर्जासाठी आवश्यक कागदपत्रे"),
            "प्रिंट आणि झेरॉक्स" to listOf("मूळ कागदपत्रे किंवा स्पष्ट PDF / फोटो", "प्रिंटसाठी आवश्यक पानांची माहिती")
        )

        val prefs = getSharedPreferences("gopal_csc_checklists", MODE_PRIVATE)
        var currentService = services.first()

        fun documentKey(service: String) = "documents_" + service.hashCode()
        fun checkedKey(service: String) = "checked_" + service.hashCode()

        fun loadDocuments(service: String): MutableList<String> {
            val savedJson = prefs.getString(documentKey(service), null)
            if (savedJson != null) {
                return try {
                    val array = JSONArray(savedJson)
                    MutableList(array.length()) { index -> array.optString(index) }
                        .filter { it.isNotBlank() }.toMutableList()
                } catch (_: Exception) {
                    (defaultChecklist[service] ?: listOf("संबंधित सेवेसाठी आवश्यक कागदपत्रे")).toMutableList()
                }
            }
            return (defaultChecklist[service] ?: listOf("संबंधित सेवेसाठी आवश्यक कागदपत्रे")).toMutableList()
        }

        fun saveDocuments(service: String, documents: List<String>) {
            val array = JSONArray()
            documents.forEach { array.put(it) }
            prefs.edit().putString(documentKey(service), array.toString()).apply()
        }

        fun renderChecklist(service: String) {
            currentService = service
            checklistLayout.removeAllViews()
            val documents = loadDocuments(service)
            val checked = prefs.getStringSet(checkedKey(service), emptySet())?.toMutableSet() ?: mutableSetOf()

            documents.forEach { document ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(4, 2, 4, 2)
                }
                val check = CheckBox(this).apply {
                    text = document
                    textSize = 16f
                    isChecked = checked.contains(document)
                    setPadding(8, 8, 8, 8)
                    setOnCheckedChangeListener { _, isChecked ->
                        if (isChecked) checked.add(document) else checked.remove(document)
                        prefs.edit().putStringSet(checkedKey(service), HashSet(checked)).apply()
                    }
                }
                row.addView(check, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val delete = Button(this).apply {
                    text = "Delete"
                    textSize = 12f
                    isAllCaps = false
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("कागदपत्र Delete करायचे?")
                            .setMessage(document)
                            .setPositiveButton("Delete") { _, _ ->
                                val updated = loadDocuments(service).filterNot { it == document }
                                saveDocuments(service, updated)
                                checked.remove(document)
                                prefs.edit().putStringSet(checkedKey(service), HashSet(checked)).apply()
                                renderChecklist(service)
                                showMessage("कागदपत्र Delete झाले.")
                            }
                            .setNegativeButton("रद्द", null)
                            .show()
                    }
                }
                row.addView(delete)
                checklistLayout.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            }

            val clear = Button(this).apply {
                text = "या सेवेची टिकमार्क यादी रीसेट करा"
                isAllCaps = false
                setOnClickListener {
                    prefs.edit().remove(checkedKey(service)).apply()
                    renderChecklist(service)
                }
            }
            checklistLayout.addView(clear)
        }

        addDocument.setOnClickListener {
            val name = newDocument.text.toString().trim()
            if (name.isEmpty()) {
                newDocument.error = "कागदपत्राचे नाव टाका"
                return@setOnClickListener
            }
            val documents = loadDocuments(currentService)
            if (documents.any { it.equals(name, ignoreCase = true) }) {
                newDocument.error = "हे कागदपत्र आधीच आहे"
                return@setOnClickListener
            }
            documents.add(name)
            saveDocuments(currentService, documents)
            newDocument.text.clear()
            renderChecklist(currentService)
            showMessage("नवीन कागदपत्र Add झाले.")
        }

        serviceSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                renderChecklist(services[position])
            }
        }

        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }


    private fun openSmsComposer(phone: String, message: String) {
        val mobile = phone.filter { it.isDigit() }
        if (mobile.length != 10) {
            showMessage("ग्राहकाचा योग्य 10 अंकी मोबाईल नंबर उपलब्ध नाही.")
            return
        }
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = android.net.Uri.parse("smsto:$mobile")
            putExtra("sms_body", message)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            showMessage("या फोनमध्ये SMS अॅप उपलब्ध नाही.")
        }
    }

    private fun showNotificationCenter() {
        val page = createLayout()
        addTitle(page, "सूचना केंद्र")
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        val records = loadBillRecords()
        val unpaid = mutableListOf<JSONObject>()
        val pendingApps = mutableListOf<JSONObject>()
        var unpaidTotal = 0.0
        for (i in records.length() - 1 downTo 0) {
            val item = records.optJSONObject(i) ?: continue
            if (item.optString("paymentStatus") == "बाकी") {
                unpaid.add(item)
                unpaidTotal += item.optDouble("amount", 0.0)
            }
            val status = item.optString("applicationStatus", "अर्ज प्राप्त")
            if (status !in listOf("पूर्ण", "मंजूर", "नामंजूर")) pendingApps.add(item)
        }
        fun addSection(title: String) {
            list.addView(TextView(this).apply {
                text = title
                textSize = 18f
                setTextColor(Color.rgb(20, 80, 160))
                setPadding(4, 18, 4, 8)
            })
        }
        fun addNotice(item: JSONObject, detail: String, smsMessage: String) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(10, 8, 10, 8)
                setBackgroundColor(Color.rgb(240, 245, 250))
            }
            val row = TextView(this).apply {
                text = detail
                textSize = 15f
                setTextColor(Color.BLACK)
                setPadding(4, 6, 4, 8)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("नोंदीचा तपशील")
                        .setMessage(
                            "ग्राहक: " + item.optString("customerName") +
                            "\nमोबाईल: " + item.optString("phone") +
                            "\nसेवा: " + item.optString("service") +
                            "\nबिल: " + item.optString("billNumber") +
                            "\nअर्ज: " + item.optString("applicationNo") +
                            "\nअर्ज स्थिती: " + item.optString("applicationStatus", "अर्ज प्राप्त") +
                            "\nपेमेंट: " + item.optString("paymentStatus") +
                            "\nरक्कम: ₹" + String.format(Locale.US, "%.2f", item.optDouble("amount", 0.0))
                        )
                        .setPositiveButton("ठीक आहे", null).show()
                }
            }
            card.addView(row)
            val smsButton = Button(this).apply {
                text = "SMS पाठवा"
                isAllCaps = false
                setOnClickListener {
                    openSmsComposer(item.optString("phone"), smsMessage)
                }
            }
            card.addView(smsButton)
            list.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 4, 0, 6) })
        }
        addSection("बाकी पेमेंट: " + unpaid.size + "  •  एकूण बाकी: ₹" +
            String.format(Locale.US, "%.2f", unpaidTotal))
        if (unpaid.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "सर्व पेमेंट जमा आहेत."
                textSize = 15f
                setTextColor(Color.DKGRAY)
                setPadding(8, 8, 8, 14)
            })
        } else {
            unpaid.forEach { item ->
                addNotice(item,
                    "बाकी पेमेंट: " + item.optString("customerName") +
                    "\nमोबाईल: " + item.optString("phone") +
                    "\nबाकी रक्कम: ₹" + String.format(Locale.US, "%.2f", item.optDouble("amount", 0.0)) +
                    "\nबिल: " + item.optString("billNumber"),
                    "नमस्कार " + item.optString("customerName") + ", Gopal CSC Center येथे आपल्या बिल क्रमांक " +
                    item.optString("billNumber") + " ची ₹" +
                    String.format(Locale.US, "%.2f", item.optDouble("amount", 0.0)) +
                    " रक्कम बाकी आहे. कृपया पेमेंट करावे. धन्यवाद! - Gopal CSC Center")
            }
        }
        addSection("प्रलंबित अर्ज: " + pendingApps.size)
        if (pendingApps.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "सर्व अर्ज पूर्ण झाले आहेत."
                textSize = 15f
                setTextColor(Color.DKGRAY)
                setPadding(8, 8, 8, 14)
            })
        } else {
            pendingApps.forEach { item ->
                addNotice(item,
                    "प्रलंबित अर्ज: " + item.optString("customerName") +
                    "\nअर्ज क्र.: " + item.optString("applicationNo") +
                    "\nसेवा: " + item.optString("service") +
                    "\nस्थिती: " + item.optString("applicationStatus", "अर्ज प्राप्त"),
                    "नमस्कार " + item.optString("customerName") + ", Gopal CSC Center मधील आपल्या " +
                    item.optString("service") + " अर्जाची स्थिती: " +
                    item.optString("applicationStatus", "अर्ज प्राप्त") +
                    ". अर्ज क्र.: " + item.optString("applicationNo") + ". अधिक माहितीसाठी संपर्क करा. धन्यवाद!")
            }
        }
        addButton(page, "अर्ज ट्रॅकिंग उघडा") { showApplicationTracking() }
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }



    private fun showDailyIncomeReport() {
        val records = loadBillRecords()
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        var totalBills = 0
        var paidBills = 0
        var pendingBills = 0
        var received = 0.0
        var pending = 0.0
        for (i in 0 until records.length()) {
            val item = records.optJSONObject(i) ?: continue
            if (SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(item.optLong("createdAt", 0L))) != today) continue
            totalBills++
            val amount = item.optDouble("amount", 0.0)
            val status = item.optString("paymentStatus")
            if (status == "रोख भरले" || status == "UPI भरले") { paidBills++; received += amount }
            else { pendingBills++; pending += amount }
        }
        val report = "आजची बिले: " + totalBills + "\nपेमेंट मिळाले: " + paidBills + "\nपेमेंट बाकी: " + pendingBills + "\n\nजमा उत्पन्न: Rs." + String.format(Locale.US, "%.2f", received) + "\nबाकी रक्कम: Rs." + String.format(Locale.US, "%.2f", pending) + "\nएकूण बिल रक्कम: Rs." + String.format(Locale.US, "%.2f", received + pending)
        AlertDialog.Builder(this).setTitle("दैनिक उत्पन्न अहवाल").setMessage(report).setPositiveButton("ठीक आहे", null).show()
    }
    private fun showServiceIncomeReport() {
        val records = loadBillRecords()
        val totals = linkedMapOf<String, DoubleArray>()
        var allBills = 0
        var allReceived = 0.0
        var allPending = 0.0

        for (i in 0 until records.length()) {
            val item = records.optJSONObject(i) ?: continue
            val service = item.optString("service", "इतर सेवा")
            val amount = item.optDouble("amount", 0.0)
            val status = item.optString("paymentStatus")
            val values = totals.getOrPut(service) { doubleArrayOf(0.0, 0.0, 0.0) }
            values[0] += 1.0
            allBills++
            if (status == "रोख भरले" || status == "UPI भरले") {
                values[1] += amount
                allReceived += amount
            } else {
                values[2] += amount
                allPending += amount
            }
        }

        val report = StringBuilder()
        report.append("एकूण बिले: ").append(allBills).append("\n")
        report.append("एकूण जमा: ₹").append(String.format(Locale.US, "%.2f", allReceived)).append("\n")
        report.append("एकूण बाकी: ₹").append(String.format(Locale.US, "%.2f", allPending)).append("\n")
        report.append("एकूण रक्कम: ₹").append(String.format(Locale.US, "%.2f", allReceived + allPending))
        report.append("\n\nसेवानुसार तपशील\n------------------------------")
        val orderedServices = services.filter { totals.containsKey(it) } + totals.keys.filter { it !in services }
        orderedServices.forEach { service ->
            val values = totals[service] ?: return@forEach
            report.append("\n\n").append(service)
            report.append("\nबिले: ").append(values[0].toInt())
            report.append("\nजमा: ₹").append(String.format(Locale.US, "%.2f", values[1]))
            report.append("\nबाकी: ₹").append(String.format(Locale.US, "%.2f", values[2]))
        }
        if (allBills == 0) report.append("\n\nअद्याप कोणतेही बिल तयार झालेले नाही.")

        val content = TextView(this).apply {
            text = report.toString()
            textSize = 16f
            setTextColor(Color.BLACK)
            setPadding(28, 16, 28, 16)
        }
        val scroll = ScrollView(this).apply { addView(content) }
        AlertDialog.Builder(this)
            .setTitle("सेवानुसार उत्पन्न अहवाल")
            .setView(scroll)
            .setPositiveButton("ठीक आहे", null)
            .show()
    }

    private fun showMonthlyIncomeReport() {
        val now = java.util.Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, _ ->
                val selectedMonth = String.format(Locale.US, "%04d%02d", year, month + 1)
                val monthLabel = SimpleDateFormat("MMMM yyyy", Locale("mr", "IN")).format(
                    java.util.Calendar.getInstance().apply {
                        set(java.util.Calendar.YEAR, year)
                        set(java.util.Calendar.MONTH, month)
                        set(java.util.Calendar.DAY_OF_MONTH, 1)
                    }.time
                )
                val records = loadBillRecords()
                var billCount = 0
                var paidCount = 0
                var pendingCount = 0
                var received = 0.0
                var pending = 0.0
                val serviceTotals = linkedMapOf<String, DoubleArray>()

                for (i in 0 until records.length()) {
                    val item = records.optJSONObject(i) ?: continue
                    val createdAt = item.optLong("createdAt", 0L)
                    if (createdAt <= 0L ||
                        SimpleDateFormat("yyyyMM", Locale.US).format(Date(createdAt)) != selectedMonth
                    ) continue

                    billCount++
                    val amount = item.optDouble("amount", 0.0)
                    val status = item.optString("paymentStatus")
                    val values = serviceTotals.getOrPut(item.optString("service", "इतर सेवा")) {
                        doubleArrayOf(0.0, 0.0, 0.0)
                    }
                    values[0] += 1.0
                    if (status == "रोख भरले" || status == "UPI भरले") {
                        paidCount++
                        received += amount
                        values[1] += amount
                    } else {
                        pendingCount++
                        pending += amount
                        values[2] += amount
                    }
                }

                val report = StringBuilder()
                report.append("महिना: ").append(monthLabel).append("\n")
                report.append("एकूण बिले: ").append(billCount).append("\n")
                report.append("पेमेंट जमा: ").append(paidCount).append(" बिले\n")
                report.append("पेमेंट बाकी: ").append(pendingCount).append(" बिले\n\n")
                report.append("जमा उत्पन्न: ₹").append(String.format(Locale.US, "%.2f", received)).append("\n")
                report.append("बाकी रक्कम: ₹").append(String.format(Locale.US, "%.2f", pending)).append("\n")
                report.append("एकूण बिल रक्कम: ₹").append(String.format(Locale.US, "%.2f", received + pending))
                if (serviceTotals.isNotEmpty()) {
                    report.append("\n\nसेवानुसार तपशील\n------------------------------")
                    serviceTotals.forEach { (service, values) ->
                        report.append("\n\n").append(service)
                        report.append("\nबिले: ").append(values[0].toInt())
                        report.append("\nजमा: ₹").append(String.format(Locale.US, "%.2f", values[1]))
                        report.append("\nबाकी: ₹").append(String.format(Locale.US, "%.2f", values[2]))
                    }
                } else {
                    report.append("\n\nया महिन्यात कोणतेही बिल नाही.")
                }

                val message = TextView(this).apply {
                    text = report.toString()
                    textSize = 16f
                    setTextColor(Color.BLACK)
                    setPadding(28, 16, 28, 16)
                }
                val scroll = ScrollView(this).apply { addView(message) }
                AlertDialog.Builder(this)
                    .setTitle("मासिक उत्पन्न अहवाल")
                    .setView(scroll)
                    .setPositiveButton("ठीक आहे", null)
                    .show()
            },
            now.get(java.util.Calendar.YEAR),
            now.get(java.util.Calendar.MONTH),
            now.get(java.util.Calendar.DAY_OF_MONTH)
        ).show()
    }


    private fun createQuotationPdf(
        billNumber: String,
        date: String,
        customerName: String,
        phone: String,
        service: String,
        reference: String,
        amount: Double,
        paymentStatus: String
    ): File {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 78, 130)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val thinLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(190, 205, 220)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 67, 120)
            textSize = 23f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(70, 85, 100)
            textSize = 11f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 75, 90)
            textSize = 12f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 14f
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 105, 75)
            textSize = 21f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }

        // Outer page frame and branded heading
        canvas.drawRoundRect(24f, 24f, 571f, 818f, 12f, 12f, borderPaint)
        try {
            val logo = BitmapFactory.decodeResource(resources, R.drawable.gopal_logo)
            if (logo != null) {
                val dst = android.graphics.Rect(42, 42, 100, 100)
                canvas.drawBitmap(logo, null, dst, Paint(Paint.ANTI_ALIAS_FLAG))
                logo.recycle()
            }
        } catch (_: Exception) { }

        canvas.drawText("GOPAL CSC CENTER", 112f, 62f, headerPaint)
        canvas.drawText("Online Government & Digital Services", 112f, 82f, subPaint)
        canvas.drawText("संचालक: Suresh Jadhav  |  मोबाईल: 7875277904", 112f, 101f, subPaint)
        canvas.drawLine(40f, 118f, 555f, 118f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 67, 120)
            textSize = 19f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        canvas.drawText("सेवा शुल्क कोटेशन / QUOTATION", 150f, 151f, titlePaint)

        // Quotation metadata panel
        canvas.drawRoundRect(40f, 169f, 555f, 235f, 7f, 7f, thinLine)
        canvas.drawText("कोटेशन क्रमांक", 55f, 191f, labelPaint)
        canvas.drawText(billNumber, 55f, 211f, valuePaint)
        canvas.drawText("दिनांक", 355f, 191f, labelPaint)
        canvas.drawText(date, 355f, 211f, valuePaint)

        // Customer information box
        canvas.drawRoundRect(40f, 250f, 555f, 365f, 7f, 7f, thinLine)
        canvas.drawText("ग्राहकाची माहिती", 55f, 275f, labelPaint)
        canvas.drawLine(55f, 285f, 540f, 285f, thinLine)
        canvas.drawText("ग्राहकाचे पूर्ण नाव", 55f, 310f, labelPaint)
        canvas.drawText(customerName.take(42), 220f, 310f, valuePaint)
        canvas.drawText("मोबाईल नंबर", 55f, 340f, labelPaint)
        canvas.drawText(phone, 220f, 340f, valuePaint)

        // Service details table
        canvas.drawRoundRect(40f, 380f, 555f, 535f, 7f, 7f, thinLine)
        canvas.drawRoundRect(40f, 380f, 555f, 414f, 7f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(235, 242, 250)
            style = Paint.Style.FILL
        })
        canvas.drawText("सेवा तपशील", 55f, 402f, labelPaint)
        canvas.drawText("सेवेचे नाव", 55f, 442f, labelPaint)
        canvas.drawText(service.take(48), 190f, 442f, valuePaint)
        canvas.drawLine(55f, 455f, 540f, 455f, thinLine)
        canvas.drawText("अर्ज / संदर्भ क्रमांक", 55f, 482f, labelPaint)
        canvas.drawText(reference.ifBlank { "नमूद नाही" }.take(42), 220f, 482f, valuePaint)
        canvas.drawLine(55f, 495f, 540f, 495f, thinLine)
        canvas.drawText("पेमेंट स्थिती", 55f, 520f, labelPaint)
        canvas.drawText(paymentStatus, 220f, 520f, valuePaint)

        // Amount summary panel
        canvas.drawRoundRect(40f, 550f, 555f, 630f, 7f, 7f, thinLine)
        canvas.drawText("एकूण अंदाजित सेवा शुल्क", 58f, 580f, labelPaint)
        canvas.drawText("₹ " + String.format(Locale.US, "%.2f", amount), 365f, 594f, amountPaint)
        canvas.drawText("टीप: हे कोटेशन आहे. प्रत्यक्ष शुल्क सेवेनुसार बदलू शकते.", 58f, 614f, smallPaint)

        // Footer note and signature area
        canvas.drawText("ग्राहकांसाठी सूचना", 48f, 666f, labelPaint)
        canvas.drawText("वरील शुल्क हे निवडलेल्या सेवेचे अंदाजित शुल्क आहे.", 48f, 688f, smallPaint)
        canvas.drawText("अधिक माहितीसाठी Gopal CSC Center येथे संपर्क साधा.", 48f, 707f, smallPaint)
        // Authorized digital-style signature and circular center stamp
        val signaturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 67, 120)
            textSize = 21f
            typeface = android.graphics.Typeface.create("cursive", android.graphics.Typeface.BOLD_ITALIC)
        }
        canvas.drawText("Suresh Jadhav", 315f, 724f, signaturePaint)
        canvas.drawLine(310f, 739f, 445f, 739f, thinLine)
        canvas.drawText("अधिकृत स्वाक्षरी", 333f, 759f, labelPaint)

        val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 105, 78)
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        val stampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 105, 78)
            textSize = 8.5f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val stampCx = 500f
        val stampCy = 718f
        canvas.drawCircle(stampCx, stampCy, 43f, stampPaint)
        canvas.drawCircle(stampCx, stampCy, 37f, stampPaint)
        val stampArc = android.graphics.Path().apply {
            addArc(stampCx - 33f, stampCy - 33f, stampCx + 33f, stampCy + 33f, 205f, 130f)
        }
        canvas.drawTextOnPath("GOPAL CSC CENTER", stampArc, 0f, 0f, stampTextPaint)
        val stampCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 105, 78)
            textSize = 17f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("CSC", stampCx, stampCy + 5f, stampCenterPaint)
        canvas.drawText("AUTHORIZED", stampCx, stampCy + 20f, stampTextPaint)
        canvas.drawText("धन्यवाद! आपली सेवा करण्याची संधी दिल्याबद्दल आभारी आहोत.", 48f, 795f, smallPaint)

        document.finishPage(page)
        val file = File(cacheDir, "Gopal-CSC-Quotation-$billNumber.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun createReceiptPdf(receipt: String, billNumber: String): File {
        val document = PdfDocument()
        val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 16f }
        var y = 65f
        receipt.lines().forEach { line -> page.canvas.drawText(line, 40f, y, paint); y += 30f }
        document.finishPage(page)
        val file = File(cacheDir, "Gopal-CSC-$billNumber.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun createCustomerLedgerPdf(lines: List<String>): File {
        val document = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 13f
        }
        val pageWidth = 595
        val pageHeight = 842
        val left = 40f
        val maxWidth = pageWidth - 80f
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 55f

        fun startNewPage() {
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            y = 55f
        }

        fun finishCurrentPage() {
            val current = page ?: return
            document.finishPage(current)
            page = null
        }

        startNewPage()
        lines.forEach { original ->
            val words = original.split(" ")
            var currentLine = ""
            val wrapped = mutableListOf<String>()
            words.forEach { word ->
                val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                if (paint.measureText(candidate) > maxWidth && currentLine.isNotEmpty()) {
                    wrapped.add(currentLine)
                    currentLine = word
                } else {
                    currentLine = candidate
                }
            }
            if (currentLine.isNotEmpty()) wrapped.add(currentLine)
            if (wrapped.isEmpty()) wrapped.add("")
            wrapped.forEach { line ->
                if (y > pageHeight - 55f) {
                    finishCurrentPage()
                    startNewPage()
                }
                page?.canvas?.drawText(line, left, y, paint)
                y += 22f
            }
        }
        finishCurrentPage()
        val file = File(cacheDir, "Gopal-CSC-Customer-Ledger.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun savePdf(file: File, billNumber: String) {
        pendingPdfFile = file
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"
            putExtra(Intent.EXTRA_TITLE, "Gopal-CSC-Quotation-$billNumber.pdf")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, createPdfRequest)
    }

    @Deprecated("Compatibility with minimum SDK")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == chooseApplicationDocumentsRequest && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                if (selectedApplicationDocuments.size < 10) {
                    if (!selectedApplicationDocuments.contains(uri)) {
                        selectedApplicationDocuments.add(uri)
                        try {
                            val readFlag = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                            contentResolver.takePersistableUriPermission(uri, readFlag)
                        } catch (_: Exception) { }
                    }
                    refreshApplicationDocumentsList()
                    showMessage("कागदपत्र जोडले. आणखी कागदपत्रांसाठी “कागदपत्र जोडा” दाबा.")
                } else {
                    showMessage("जास्तीत जास्त 10 कागदपत्रे जोडता येतील.")
                }
            }
        }
        if (requestCode == createPdfRequest && resultCode == RESULT_OK) {
            val source = pendingPdfFile ?: return
            val uri = data?.data ?: return
            contentResolver.openOutputStream(uri)?.use { out -> FileInputStream(source).use { it.copyTo(out) } }
            showMessage("बिल PDF सेव्ह झाले.")
        }
        if (requestCode == 702 && resultCode == RESULT_OK) {
            val uri = data?.data
            val json = pendingBackupJson
            if (uri != null && json != null) {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                showMessage("डेटा बॅकअप सेव्ह झाला.")
            }
            pendingBackupJson = null
        }
        if (requestCode == 703 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            AlertDialog.Builder(this)
                .setTitle("बॅकअप Restore करायचा?")
                .setMessage("Restore केल्यास या फोनवरील सध्याची बिले आणि Document Checklist बॅकअपमधील माहितीद्वारे बदलली जातील.")
                .setPositiveButton("Restore करा") { _, _ -> restoreBackup(uri) }
                .setNegativeButton("रद्द", null)
                .show()
        }
    }

    private fun sharePdf(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "PDF कोटेशन शेअर करा"))
    }

    private fun openPdf(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf"); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { startActivity(intent) } catch (e: Exception) { showMessage("PDF viewer उपलब्ध नाही. WhatsApp शेअर वापरा.") }
    }
    private val authorizedAdminId = "636657750019"
    private val authorizedAdminEmail = "636657750019@gopalcsccenter.app"

    private fun getServiceFee(service: String): Double {
        return getSharedPreferences("gopal_csc_fees", MODE_PRIVATE)
            .getFloat("fee_" + service.hashCode(), 0f).toDouble()
    }

    private fun showAdminInfo() {
        if (firebaseAuth.currentUser?.email == authorizedAdminEmail) {
            showAdminDashboard()
            return
        }
        val page = createLayout()
        addTitle(page, "Admin Login")
        val idInput = addField(page, "Admin ID", InputType.TYPE_CLASS_NUMBER)
        idInput.setText(authorizedAdminId)
        val passwordInput = addField(page, "Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        passwordInput.transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()
        addButton(page, "Login") {
            val enteredId = idInput.text.toString().trim()
            val password = passwordInput.text.toString()
            if (enteredId != authorizedAdminId) {
                idInput.error = "चुकीचा Admin ID"
                return@addButton
            }
            if (password.isBlank()) {
                passwordInput.error = "Password टाका"
                return@addButton
            }
            firebaseAuth.signInWithEmailAndPassword(authorizedAdminEmail, password)
                .addOnCompleteListener(this) { task ->
                    if (!task.isSuccessful || firebaseAuth.currentUser?.email != authorizedAdminEmail) {
                        firebaseAuth.signOut()
                        showMessage("Login अयशस्वी. ID / Password तपासा.")
                    } else {
                        showMessage("Admin Login यशस्वी.")
                        showAdminDashboard()
                    }
                }
        }
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }


    private fun showAdminDashboard() {
        cloudBillsListener?.remove()
        cloudBillsListener = null
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            firebaseAuth.signOut()
            showMessage("Admin प्रवेश नाकारला.")
            showHome()
            return
        }

        val records = loadBillRecords()
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        var todayBills = 0
        var todayIncome = 0.0
        var pendingApplications = 0

        for (i in 0 until records.length()) {
            val item = records.optJSONObject(i) ?: continue
            val status = item.optString("applicationStatus", "अर्ज प्राप्त")
            if (status != "पूर्ण") pendingApplications++

            val createdAt = item.optLong("createdAt", 0L)
            if (createdAt > 0L &&
                SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(createdAt)) == today
            ) {
                todayBills++
                val paymentStatus = item.optString("paymentStatus")
                if (paymentStatus == "रोख भरले" || paymentStatus == "UPI भरले") {
                    todayIncome += item.optDouble("amount", 0.0)
                }
            }
        }

        val page = createLayout()
        addTitle(page, "Admin Dashboard")
        val subtitle = TextView(this).apply {
            text = "आजचा व्यवसाय आणि अर्जांची स्थिती"
            textSize = 15f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            setPadding(4, 0, 4, 14)
        }
        page.addView(subtitle)

        fun addDashboardCard(title: String, value: String, description: String) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(18, 16, 18, 16)
                setBackgroundColor(Color.rgb(240, 245, 250))
            }
            card.addView(TextView(this).apply {
                text = title
                textSize = 16f
                setTextColor(Color.DKGRAY)
            })
            card.addView(TextView(this).apply {
                text = value
                textSize = 27f
                setTextColor(Color.rgb(20, 80, 160))
                setPadding(0, 6, 0, 4)
            })
            card.addView(TextView(this).apply {
                text = description
                textSize = 12f
                setTextColor(Color.GRAY)
            })
            page.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 7, 0, 7) })
        }

        addDashboardCard(
            "आजचे एकूण उत्पन्न",
            "₹" + String.format(Locale.US, "%.2f", todayIncome),
            "आज प्रत्यक्ष जमा झालेले रोख + UPI पेमेंट"
        )
        addDashboardCard(
            "आजची एकूण बिले",
            todayBills.toString(),
            "आज तयार केलेली सर्व बिले"
        )
        addDashboardCard(
            "प्रलंबित अर्ज",
            pendingApplications.toString(),
            "पूर्ण स्थितीत नसलेले सर्व अर्ज"
        )

        addButton(page, "अर्ज व्यवस्थापन / स्थिती बदला") { showApplicationTracking() }
        addButton(page, "Cloud बिल रेकॉर्ड / Live Sync") { showCloudBillingRecords() }
        addButton(page, "नवीन बिल तयार करा") { showAdminCreateBill() }
        addButton(page, "सेवा शुल्क व्यवस्थापन") { showAdminFeePanel() }
        addButton(page, "उपलब्ध सेवा व्यवस्थापन") { showAdminServiceManagement() }
        addButton(page, "Logout") {
            firebaseAuth.signOut()
            showMessage("Admin Logout झाले.")
            showHome()
        }
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(ScrollView(this).apply {
            isFillViewport = true
            addView(page, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        })
    }

    private fun showAdminServiceManagement() {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            firebaseAuth.signOut()
            showMessage("Admin प्रवेश नाकारला.")
            showHome()
            return
        }

        val page = createLayout()
        addTitle(page, "उपलब्ध सेवा व्यवस्थापन")
        val note = TextView(this).apply {
            text = "येथून नवीन सेवा जोडा किंवा नको असलेली सेवा Delete करा. बदल ग्राहकांच्या उपलब्ध सेवा यादीत आणि नवीन बिलाच्या सेवा यादीत दिसतील."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(4, 4, 4, 12)
        }
        page.addView(note)

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val serviceName = EditText(this).apply {
            hint = "नवीन सेवेचे नाव"
            textSize = 16f
            setSingleLine(true)
            setPadding(12, 8, 12, 8)
        }
        addRow.addView(serviceName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val addService = Button(this).apply {
            text = "सेवा जोडा"
            isAllCaps = false
        }
        addRow.addView(addService)
        page.addView(addRow)

        val listScroll = ScrollView(this)
        val serviceList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(serviceList)
        page.addView(listScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        fun renderServices() {
            serviceList.removeAllViews()
            services.forEach { service ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(10, 8, 10, 8)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                }
                val name = TextView(this).apply {
                    text = service
                    textSize = 16f
                    setTextColor(Color.rgb(35, 48, 65))
                    setPadding(4, 8, 4, 8)
                }
                row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val documentsButton = Button(this).apply {
                    text = "कागदपत्रे"
                    isAllCaps = false
                    setOnClickListener { showServiceDocumentsManagement(service) }
                }
                row.addView(documentsButton)
                val delete = Button(this).apply {
                    text = "Delete"
                    isAllCaps = false
                    setOnClickListener {
                        if (services.size <= 1) {
                            showMessage("किमान एक सेवा उपलब्ध ठेवणे आवश्यक आहे.")
                            return@setOnClickListener
                        }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("सेवा Delete करायची?")
                            .setMessage(service)
                            .setPositiveButton("Delete") { _, _ ->
                                services.remove(service)
                                saveServiceList()
                                renderServices()
                                showMessage("सेवा Delete झाली.")
                            }
                            .setNegativeButton("रद्द", null)
                            .show()
                    }
                }
                row.addView(delete)
                serviceList.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 4, 0, 6) })
            }
        }

        addService.setOnClickListener {
            val value = serviceName.text.toString().trim()
            if (value.isBlank()) {
                serviceName.error = "सेवेचे नाव टाका"
                return@setOnClickListener
            }
            if (services.any { it.equals(value, ignoreCase = true) }) {
                serviceName.error = "ही सेवा आधीच उपलब्ध आहे"
                return@setOnClickListener
            }
            services.add(value)
            saveServiceList()
            serviceName.text.clear()
            renderServices()
            showMessage("नवीन सेवा जोडली गेली.")
        }

        renderServices()
        addButton(page, "Admin Dashboard") { showAdminDashboard() }
        showScreen(ScrollView(this).apply {
            isFillViewport = true
            addView(page, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        })
    }


    private fun showServiceDocumentsManagement(service: String) {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            firebaseAuth.signOut()
            showMessage("Admin प्रवेश नाकारला.")
            showHome()
            return
        }

        val page = createLayout()
        addTitle(page, "आवश्यक कागदपत्रे")
        page.addView(TextView(this).apply {
            text = "सेवा: $service"
            textSize = 17f
            setTextColor(Color.rgb(20, 80, 160))
            setPadding(4, 4, 4, 12)
        })

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val documentName = EditText(this).apply {
            hint = "कागदपत्राचे नाव"
            textSize = 16f
            setSingleLine(true)
            setPadding(12, 8, 12, 8)
        }
        addRow.addView(documentName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val addDocument = Button(this).apply {
            text = "जोडा"
            isAllCaps = false
        }
        addRow.addView(addDocument)
        page.addView(addRow)

        val scroll = ScrollView(this)
        val documentList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(documentList)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val prefs = getSharedPreferences("gopal_csc_checklists", MODE_PRIVATE)
        val key = "documents_" + service.hashCode()

        fun saveDocuments(items: List<String>) {
            val array = JSONArray()
            items.forEach { array.put(it) }
            prefs.edit().putString(key, array.toString()).apply()
        }

        fun renderDocuments() {
            documentList.removeAllViews()
            val documents = getRequiredDocumentsForService(service)
            if (documents.isEmpty()) {
                documentList.addView(TextView(this).apply {
                    text = "या सेवेसाठी अजून कागदपत्रे जोडलेली नाहीत."
                    textSize = 14f
                    setTextColor(Color.DKGRAY)
                    setPadding(8, 12, 8, 12)
                })
            }
            documents.forEach { document ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(8, 4, 8, 4)
                    setBackgroundColor(Color.rgb(240, 245, 250))
                }
                row.addView(TextView(this).apply {
                    text = "• $document"
                    textSize = 15f
                    setTextColor(Color.DKGRAY)
                    setPadding(4, 8, 4, 8)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(Button(this).apply {
                    text = "काढा"
                    isAllCaps = false
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("कागदपत्र काढायचे?")
                            .setMessage(document)
                            .setPositiveButton("काढा") { _, _ ->
                                saveDocuments(getRequiredDocumentsForService(service).filterNot { it == document })
                                renderDocuments()
                                showMessage("कागदपत्र काढले.")
                            }
                            .setNegativeButton("रद्द", null)
                            .show()
                    }
                })
                documentList.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 4, 0, 6) })
            }
        }

        addDocument.setOnClickListener {
            val value = documentName.text.toString().trim()
            if (value.isBlank()) {
                documentName.error = "कागदपत्राचे नाव टाका"
                return@setOnClickListener
            }
            val current = getRequiredDocumentsForService(service)
            if (current.any { it.equals(value, ignoreCase = true) }) {
                documentName.error = "हे कागदपत्र आधीच जोडले आहे"
                return@setOnClickListener
            }
            saveDocuments(current + value)
            documentName.text.clear()
            renderDocuments()
            showMessage("कागदपत्र जोडले.")
        }

        renderDocuments()
        addButton(page, "मागे जा") { showAdminServiceManagement() }
        showScreen(ScrollView(this).apply {
            isFillViewport = true
            addView(page, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        })
    }

    private fun showAdminCreateBill() {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            showMessage("फक्त Admin बिल तयार करू शकतो.")
            showHome()
            return
        }
        val page = createLayout()
        addTitle(page, "नवीन बिल / Create Bill")
        val name = addField(page, "ग्राहकाचे नाव / Customer name")
        val mobile = addField(page, "मोबाईल नंबर / Mobile", InputType.TYPE_CLASS_PHONE)
        val service = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, services)
        }
        page.addView(TextView(this).apply {
            text = "सेवा निवडा / Select service"
            textSize = 15f
            setTextColor(Color.DKGRAY)
        })
        page.addView(service)
        val amount = addField(page, "रक्कम / Amount (₹)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val reference = addField(page, "संदर्भ क्रमांक (ऐच्छिक)")
        val payment = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("बाकी", "रोख भरले", "UPI भरले"))
        }
        page.addView(TextView(this).apply {
            text = "पेमेंट स्थिती / Payment status"
            textSize = 15f
            setTextColor(Color.DKGRAY)
        })
        page.addView(payment)
        addButton(page, "बिल तयार करा / Create Bill") {
            val customer = name.text.toString().trim()
            val phone = mobile.text.toString().trim()
            val fee = amount.text.toString().trim().toDoubleOrNull()
            if (customer.isBlank()) {
                name.error = "ग्राहकाचे नाव भरा"
                return@addButton
            }
            if (!phone.matches(Regex("[0-9]{10}"))) {
                mobile.error = "10 अंकी मोबाईल नंबर भरा"
                return@addButton
            }
            if (fee == null || fee < 0) {
                amount.error = "योग्य रक्कम भरा"
                return@addButton
            }
            showBill(service.selectedItem.toString(), customer, phone, fee,
                reference.text.toString().trim(), payment.selectedItem.toString(), emptyList())
        }
        addButton(page, "Admin Dashboard") { showAdminDashboard() }
        showScreen(ScrollView(this).apply {
            isFillViewport = true
            addView(page, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        })
    }

    private fun showCloudBillingRecords() {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            firebaseAuth.signOut()
            showMessage("Admin प्रवेश नाकारला.")
            showHome()
            return
        }
        cloudBillsListener?.remove()
        val page = createLayout()
        addTitle(page, "Cloud बिल रेकॉर्ड")
        val status = TextView(this).apply {
            text = "Firebase मधून बिल डेटा घेत आहोत..."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(4, 8, 4, 12)
        }
        page.addView(status)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        addButton(page, "Admin Dashboard") {
            cloudBillsListener?.remove()
            cloudBillsListener = null
            showAdminDashboard()
        }
        showScreen(page)

        cloudBillsListener = BillingRepository.listenToBills(
            onChanged = { bills ->
                runOnUiThread {
                    list.removeAllViews()
                    status.text = "Cloud मध्ये एकूण बिले: ${bills.size} • Live Sync सुरू"
                    if (bills.isEmpty()) {
                        list.addView(TextView(this).apply {
                            text = "अजून Cloud बिल उपलब्ध नाही."
                            textSize = 16f
                            setPadding(8, 20, 8, 20)
                        })
                    }
                    bills.sortedByDescending { (it["createdAt"] as? Number)?.toLong() ?: 0L }
                        .forEach { bill ->
                            val card = LinearLayout(this).apply {
                                orientation = LinearLayout.VERTICAL
                                setPadding(12, 10, 12, 10)
                                setBackgroundColor(Color.rgb(240, 245, 250))
                            }
                            val amount = (bill["amount"] as? Number)?.toDouble() ?: 0.0
                            card.addView(TextView(this).apply {
                                text = "${bill["billNumber"] ?: ""}  •  ₹" +
                                    String.format(Locale.US, "%.2f", amount)
                                textSize = 17f
                                setTextColor(Color.rgb(20, 80, 160))
                            })
                            card.addView(TextView(this).apply {
                                text = "${bill["customerName"] ?: ""}  •  ${bill["phone"] ?: ""}\n" +
                                    "${bill["service"] ?: ""}\n${bill["date"] ?: ""}  •  ${bill["paymentStatus"] ?: ""}"
                                textSize = 14f
                                setTextColor(Color.DKGRAY)
                                setPadding(0, 5, 0, 0)
                            })
                            list.addView(card, LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { setMargins(0, 5, 0, 8) })
                        }
                }
            },
            onError = { error ->
                runOnUiThread { status.text = "Cloud Sync त्रुटी: $error" }
            }
        )
    }

    override fun onDestroy() {
        cloudBillsListener?.remove()
        cloudBillsListener = null
        cloudApplicationsListener?.remove()
        cloudApplicationsListener = null
        super.onDestroy()
    }

    private fun showAdminFeePanel() {
        if (firebaseAuth.currentUser?.email != authorizedAdminEmail) {
            firebaseAuth.signOut()
            showMessage("Admin प्रवेश नाकारला.")
            showHome()
            return
        }
        val page = createLayout()
        addTitle(page, "Admin नियंत्रण — सेवा शुल्क")
        addButton(page, "Admin Dashboard") { showAdminDashboard() }
        val note = TextView(this).apply {
            text = "प्रत्येक सेवेचे शुल्क बदला आणि Save करा. ग्राहकांना हे शुल्क फक्त पाहता येईल. नवीन बिलात नवीन शुल्क लागू होईल; जुन्या बिलांची रक्कम बदलणार नाही."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(4, 4, 4, 12)
        }
        page.addView(note)
        val scroll = ScrollView(this)
        val feeList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(feeList)
        services.forEach { service ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(10, 8, 10, 8)
                setBackgroundColor(Color.rgb(240, 245, 250))
            }
            card.addView(TextView(this).apply {
                text = service
                textSize = 16f
                setTextColor(Color.BLACK)
            })
            val amount = addField(card, "शुल्क (₹)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            amount.setText(String.format(Locale.US, "%.2f", getServiceFee(service)))
            addButton(card, "हे शुल्क Save करा") {
                val value = amount.text.toString().trim().toDoubleOrNull()
                if (value == null || value < 0 || value > 1000000) {
                    amount.error = "योग्य शुल्क टाका"
                    return@addButton
                }
                getSharedPreferences("gopal_csc_fees", MODE_PRIVATE).edit()
                    .putFloat("fee_" + service.hashCode(), value.toFloat()).apply()
                showMessage("$service चे शुल्क सेव्ह झाले.")
            }
            feeList.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 5, 0, 8) })
        }
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        addButton(page, "Logout") {
            firebaseAuth.signOut()
            showMessage("Admin Logout झाले.")
            showHome()
        }
        addButton(page, "मुख्य पानावर जा") { showHome() }
        showScreen(page)
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}