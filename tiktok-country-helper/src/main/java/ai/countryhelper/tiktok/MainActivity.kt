package ai.countryhelper.tiktok

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

private data class Country(
    val code: String,
    val name: String,
    val callingCode: String
)

class MainActivity : Activity() {
    private val preferences by lazy {
        getSharedPreferences("country_helper", MODE_PRIVATE)
    }

    private lateinit var countryRows: LinearLayout
    private lateinit var selectedSummary: TextView
    private lateinit var searchField: EditText
    private var selectedCountryCode: String = "PK"

    private val callingCodes = mapOf(
        "AD" to "+376", "AE" to "+971", "AF" to "+93", "AL" to "+355",
        "AM" to "+374", "AO" to "+244", "AR" to "+54", "AT" to "+43",
        "AU" to "+61", "AZ" to "+994", "BA" to "+387", "BD" to "+880",
        "BE" to "+32", "BG" to "+359", "BH" to "+973", "BR" to "+55",
        "CA" to "+1", "CH" to "+41", "CL" to "+56", "CN" to "+86",
        "CO" to "+57", "CR" to "+506", "CY" to "+357", "CZ" to "+420",
        "DE" to "+49", "DK" to "+45", "DZ" to "+213", "EC" to "+593",
        "EE" to "+372", "EG" to "+20", "ES" to "+34", "ET" to "+251",
        "FI" to "+358", "FR" to "+33", "GB" to "+44", "GE" to "+995",
        "GH" to "+233", "GR" to "+30", "HK" to "+852", "HR" to "+385",
        "HU" to "+36", "ID" to "+62", "IE" to "+353", "IL" to "+972",
        "IN" to "+91", "IQ" to "+964", "IR" to "+98", "IS" to "+354",
        "IT" to "+39", "JM" to "+1", "JP" to "+81", "JO" to "+962",
        "KE" to "+254", "KG" to "+996", "KH" to "+855", "KR" to "+82",
        "KW" to "+965", "KZ" to "+7", "LB" to "+961", "LK" to "+94",
        "LT" to "+370", "LU" to "+352", "LV" to "+371", "MA" to "+212",
        "MD" to "+373", "ME" to "+382", "MG" to "+261", "MK" to "+389",
        "MM" to "+95", "MN" to "+976", "MT" to "+356", "MU" to "+230",
        "MV" to "+960", "MX" to "+52", "MY" to "+60", "MZ" to "+258",
        "NG" to "+234", "NL" to "+31", "NO" to "+47", "NP" to "+977",
        "NZ" to "+64", "OM" to "+968", "PA" to "+507", "PE" to "+51",
        "PH" to "+63", "PK" to "+92", "PL" to "+48", "PT" to "+351",
        "QA" to "+974", "RO" to "+40", "RS" to "+381", "RU" to "+7",
        "SA" to "+966", "SE" to "+46", "SG" to "+65", "SI" to "+386",
        "SK" to "+421", "TH" to "+66", "TN" to "+216", "TR" to "+90",
        "TW" to "+886", "TZ" to "+255", "UA" to "+380", "UG" to "+256",
        "US" to "+1", "UY" to "+598", "UZ" to "+998", "VE" to "+58",
        "VN" to "+84", "ZA" to "+27", "ZW" to "+263"
    )

    private val countries: List<Country> by lazy {
        Locale.getISOCountries()
            .map { code ->
                Country(
                    code = code,
                    name = Locale("", code).getDisplayCountry(Locale.ENGLISH),
                    callingCode = callingCodes[code] ?: ""
                )
            }
            .filter { it.name.isNotBlank() }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.statusBarColor = Color.rgb(247, 247, 247)
        window.navigationBarColor = Color.rgb(247, 247, 247)

        selectedCountryCode = preferences.getString("selected_country", "PK") ?: "PK"
        if (countries.none { it.code == selectedCountryCode }) {
            selectedCountryCode = "PK"
        }

        val countryList = ArrayList(countries.map { "${it.name}|${it.code}|${it.callingCode}" })
        val saved = countries.firstOrNull { it.code == selectedCountryCode } ?: countries.first()
        startActivity(Intent(this, SignupActivity::class.java).apply {
            putExtra(SignupActivity.EXTRA_COUNTRY_NAME, saved.name)
            putExtra(SignupActivity.EXTRA_COUNTRY_CODE, saved.code)
            putExtra(SignupActivity.EXTRA_CALLING_CODE, saved.callingCode.ifBlank { saved.code })
            putStringArrayListExtra(SignupActivity.EXTRA_COUNTRIES, countryList)
        })
        finish()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(247, 247, 247))
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        setContentView(root)

        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "C"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(20, 20, 20), 16)
        }
        brandRow.addView(mark, LinearLayout.LayoutParams(dp(42), dp(42)))

        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brandText.addView(label("COUNTRY HELPER", 12f, Color.DKGRAY, true))
        brandText.addView(label("Independent setup assistant", 14f, Color.GRAY, false))
        brandRow.addView(
            brandText,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(brandRow)
        root.addView(space(20))

        root.addView(label("Select country or region", 24f, Color.BLACK, true))
        root.addView(space(5))
        root.addView(
            label(
                "Choose the country you want to use for the phone country-code step on TikTok. TikTok makes the final selection on its own sign-up screen.",
                14f,
                Color.DKGRAY,
                false
            )
        )
        root.addView(space(16))

        searchField = EditText(this).apply {
            hint = "Search country or region"
            textSize = 16f
            setTextColor(Color.BLACK)
            setHintTextColor(Color.GRAY)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(16), 0, dp(16), 0)
            background = rounded(Color.WHITE, 16, Color.rgb(225, 225, 225))
        }
        root.addView(
            searchField,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            )
        )
        root.addView(space(14))

        root.addView(label("YOUR SELECTION", 11f, Color.GRAY, true))
        root.addView(space(6))
        selectedSummary = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = rounded(Color.WHITE, 16, Color.rgb(225, 225, 225))
        }
        root.addView(
            selectedSummary,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(62)
            )
        )
        root.addView(space(18))
        root.addView(label("ALL COUNTRIES", 11f, Color.GRAY, true))
        root.addView(space(6))

        val listScroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
        }
        countryRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.WHITE, 16, Color.rgb(230, 230, 230))
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        listScroll.addView(
            countryRows,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            listScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        root.addView(space(12))
        val continueButton = TextView(this).apply {
            text = "Continue to TikTok sign-up"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(Color.BLACK, 28)
            isClickable = true
            isFocusable = true
            minHeight = dp(54)
            setOnClickListener { openOfficialSignup() }
        }
        root.addView(
            continueButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(56)
            )
        )
        root.addView(space(9))
        root.addView(
            label(
                "Your choice is saved here. TikTok does not accept a country preselection from this helper, so choose the same country in TikTok's own phone country-code menu. Account region may also depend on TikTok's own location checks. Never enter your TikTok password or verification code in this helper.",
                11f,
                Color.DKGRAY,
                false
            )
        )

        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderCountryRows(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        updateSelectedSummary()
        renderCountryRows("")
    }

    private fun updateSelectedSummary() {
        val country = countries.firstOrNull { it.code == selectedCountryCode } ?: return
        val calling = if (country.callingCode.isBlank()) country.code else country.callingCode
        selectedSummary.text = flag(country.code) + "   " + country.name + "   ·   " + calling
    }

    private fun renderCountryRows(query: String) {
        countryRows.removeAllViews()
        val term = query.trim().lowercase(Locale.ROOT)
        val results = countries.filter { country ->
            term.isEmpty() ||
                country.name.lowercase(Locale.ROOT).contains(term) ||
                country.code.lowercase(Locale.ROOT).contains(term) ||
                country.callingCode.contains(term)
        }

        if (results.isEmpty()) {
            val empty = label("No countries found", 15f, Color.GRAY, false)
            empty.setPadding(dp(14), dp(18), dp(14), dp(18))
            countryRows.addView(empty)
            return
        }

        results.forEachIndexed { index, country ->
            val selected = country.code == selectedCountryCode
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                if (selected) {
                    background = rounded(Color.rgb(244, 244, 244), 12)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedCountryCode = country.code
                    preferences.edit().putString("selected_country", country.code).apply()
                    updateSelectedSummary()
                    renderCountryRows(searchField.text?.toString().orEmpty())
                }
            }

            row.addView(label(flag(country.code), 23f, Color.BLACK, false))
            val nameColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            nameColumn.addView(label(country.name, 15f, Color.BLACK, selected))
            nameColumn.addView(label(country.code, 10f, Color.GRAY, false))
            row.addView(
                nameColumn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )

            val codeText = if (country.callingCode.isBlank()) country.code else country.callingCode
            row.addView(label(codeText, 13f, Color.DKGRAY, false))
            if (selected) {
                row.addView(label("  ✓", 16f, Color.BLACK, true))
            }

            countryRows.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            if (index < results.lastIndex) {
                val divider = View(this).apply {
                    setBackgroundColor(Color.rgb(240, 240, 240))
                }
                countryRows.addView(
                    divider,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                    )
                )
            }
        }
    }

    private fun openOfficialSignup() {
        val country = countries.firstOrNull { it.code == selectedCountryCode }
        if (country == null) {
            Toast.makeText(this, "Please select a country first.", Toast.LENGTH_LONG).show()
            return
        }

        preferences.edit().putString("selected_country", country.code).apply()
        val intent = Intent(this, SignupActivity::class.java).apply {
            putExtra(SignupActivity.EXTRA_COUNTRY_NAME, country.name)
            putExtra(SignupActivity.EXTRA_COUNTRY_CODE, country.code)
            putExtra(SignupActivity.EXTRA_CALLING_CODE, country.callingCode.ifBlank { country.code })
            putStringArrayListExtra(
                SignupActivity.EXTRA_COUNTRIES,
                ArrayList(countries.map { "${it.name}|${it.code}|${it.callingCode}" })
            )
        }
        startActivity(intent)
    }

    private fun flag(countryCode: String): String {
        if (countryCode.length != 2) return countryCode
        val builder = StringBuilder()
        countryCode.uppercase(Locale.ROOT).forEach { character ->
            if (character in 'A'..'Z') {
                builder.appendCodePoint(0x1F1E6 + (character.code - 'A'.code))
            }
        }
        return builder.toString()
    }

    private fun label(
        textValue: String,
        size: Float,
        color: Int,
        bold: Boolean
    ): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
    }

    private fun rounded(
        color: Int,
        radiusDp: Int,
        strokeColor: Int? = null
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != null) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    private fun space(heightDp: Int): Space {
        return Space(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, dp(heightDp))
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
