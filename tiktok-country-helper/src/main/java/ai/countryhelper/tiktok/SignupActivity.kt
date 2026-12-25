package ai.countryhelper.tiktok

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.ImageView
import android.content.ActivityNotFoundException
import java.text.SimpleDateFormat
import java.util.Date
import android.text.Editable
import android.text.TextWatcher
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import org.json.JSONObject
import java.util.concurrent.Executors
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64
import java.net.URLEncoder

private data class SignupCountry(val name: String, val code: String, val callingCode: String)

class SignupActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var statusTitle: TextView
    private lateinit var statusCountry: TextView
    private lateinit var chooseButton: TextView
    private lateinit var pageRoot: FrameLayout
    private lateinit var topPanel: LinearLayout
    private lateinit var footerAction: TextView
    private lateinit var profilePanel: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private var countries: List<SignupCountry> = emptyList()
    private var selectedCountry: SignupCountry = SignupCountry("Pakistan", "PK", "+92")
    private var pageLoaded = false
    private var emailSignupPending = false
    private var countryPickerOverlay: View? = null
    private var phoneSelectedCountry: SignupCountry? = null
    private var emailSelectedCountry: SignupCountry? = null
    private var activeSignupMode = "phone"
    private var tikTokCountryListOpen = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedCountry = SignupCountry(
            intent.getStringExtra(EXTRA_COUNTRY_NAME) ?: "Pakistan",
            intent.getStringExtra(EXTRA_COUNTRY_CODE) ?: "PK",
            intent.getStringExtra(EXTRA_CALLING_CODE) ?: "+92"
        )
        countries = (intent.getStringArrayListExtra(EXTRA_COUNTRIES) ?: arrayListOf())
            .mapNotNull { raw ->
                val p = raw.split("|", limit = 3)
                if (p.size == 3) SignupCountry(p[0], p[1], p[2]) else null
            }.ifEmpty { listOf(selectedCountry) }.sortedBy { it.name.lowercase(Locale.ROOT) }

        pageRoot = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    pageLoaded = true
                    applyEmailOnlyMode()
                    installEmailSignupGate()
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme?.lowercase()
                    return scheme != "http" && scheme != "https"
                }
            }
        }
        webView.addJavascriptInterface(EmailSignupBridge(), "AttaSignupBridge")
        pageRoot.addView(webView, FrameLayout.LayoutParams(-1, -1))

        topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
        }
        statusTitle = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.rgb(20, 120, 65))
            setTypeface(null, Typeface.BOLD)
        }
        statusCountry = TextView(this).apply {
            textSize = 20f
            setTextColor(Color.BLACK)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(3), 0, dp(8))
        }
        chooseButton = TextView(this).apply {
            text = "CHANGE COUNTRY"
            textSize = 15f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(Color.BLACK, 14)
            setOnClickListener {
                if (tikTokCountryListOpen) clickTikTokOriginalDone() else openActiveTikTokCountryPicker()
            }
        }
        topPanel.addView(statusTitle)
        topPanel.addView(statusCountry)
        topPanel.addView(chooseButton)
        pageRoot.addView(topPanel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(132) })

        // The old black "OPEN TIKTOK ACCOUNT COUNTRY LIST" bar covered TikTok's
        // own account-location control. Keep the legacy view reference hidden,
        // but do not add that bar to the screen.
        footerAction = TextView(this).apply { visibility = View.GONE }
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(12), dp(7), dp(12), dp(7)); setBackgroundColor(Color.WHITE); elevation = dp(12).toFloat()
        }
        bottomBar.addView(navItem("＋", "CREATE ACCOUNT", true) { showCreateTab() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        bottomBar.addView(navItem("●", "ME", false) { showProfile() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        pageRoot.addView(bottomBar, FrameLayout.LayoutParams(-1, dp(66), Gravity.BOTTOM))
        profilePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(22), dp(22), dp(18))
            setBackgroundColor(Color.rgb(248, 249, 252)); visibility = View.GONE
        }
        pageRoot.addView(profilePanel, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = dp(66) })
        setContentView(pageRoot)
        updateSelectedState()
        if (intent?.data?.scheme == "attaabroad") handleGoogleCallback(intent.data!!)
                webView.loadUrl("https://www.tiktok.com/signup")
    }

    private fun showCountryPicker() {
        if (countryPickerOverlay != null) return
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(155, 0, 0, 0))
            isClickable = true
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = rounded(Color.WHITE, 22)
            elevation = dp(20).toFloat()
        }
        val heading = TextView(this).apply {
            text = "SELECT A COUNTRY"
            textSize = 22f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
        }
        val subheading = TextView(this).apply {
            text = "Choose the country you want to use for your TikTok account."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(5), 0, dp(12))
        }
        val search = EditText(this).apply {
            hint = "Search country"
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.rgb(245,245,245), 10)
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isFillViewport = false }
        scroll.addView(list)
        val done = TextView(this).apply {
            text = "DONE"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(14), dp(12), dp(14))
            background = rounded(Color.BLACK, 14)
            setOnClickListener {
                pageRoot.removeView(overlay)
                countryPickerOverlay = null
                if (Build.VERSION.SDK_INT >= 31) webView.setRenderEffect(null)
                updateSelectedState()
                if (emailSignupPending) {
                    emailSignupPending = false
                    webView.evaluateJavascript("window.__attaResumeEmailSignup && window.__attaResumeEmailSignup()", null)
                }
            }
        }
        card.addView(heading)
        card.addView(subheading)
        card.addView(search)
        card.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(10); bottomMargin = dp(12)
        })
        card.addView(done)
        // Keep the modal in the clear area above the persistent Change Country panel.
        // The list scrolls inside the card so DONE is never hidden behind the panel.
        overlay.addView(card, FrameLayout.LayoutParams(-1, dp(420), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = dp(18); rightMargin = dp(18); topMargin = dp(48)
        })
        countryPickerOverlay = overlay
        pageRoot.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        if (Build.VERSION.SDK_INT >= 31) {
            webView.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(14f, 14f, android.graphics.Shader.TileMode.CLAMP))
        }
        overlay.bringToFront()

        fun render(query: String) {
            list.removeAllViews()
            countries.filter { it.name.contains(query, true) || it.code.contains(query, true) }
                .forEach { country ->
                    val row = TextView(this).apply {
                        val code = country.callingCode.ifBlank { country.code }
                        text = countryFlag(country.code) + "  " +
                            (if (country.code == selectedCountry.code) "✓  " else "") +
                            country.name + "   $code"
                        textSize = 15f
                        setTextColor(Color.BLACK)
                        setPadding(dp(12), dp(13), dp(12), dp(13))
                        setOnClickListener {
                            selectedCountry = country
                            render(search.text?.toString().orEmpty())
                        }
                    }
                    list.addView(row)
                    val line = View(this).apply { setBackgroundColor(Color.rgb(235,235,235)) }
                    list.addView(line, LinearLayout.LayoutParams(-1, dp(1)))
                }
        }
        render("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        overlay.setOnClickListener { /* Keep modal open; outside tap does not dismiss */ }
    }

    private inner class EmailSignupBridge {
        @JavascriptInterface
        fun onEmailSignupRequested() {
            runOnUiThread { emailSignupPending = true }
        }

        @JavascriptInterface
        fun onTikTokSignupFormReady(mode: String, countryName: String) {
            runOnUiThread {
                activeSignupMode = if (mode == "email") "email" else "phone"
                val match = countries.firstOrNull { it.name.equals(countryName.trim(), true) }
                if (match != null) {
                    if (activeSignupMode == "email") emailSelectedCountry = match else phoneSelectedCountry = match
                    selectedCountry = match
                }
                updateSelectedState()
            }
        }

        @JavascriptInterface
        fun onTikTokAccountLocation(mode: String, countryName: String) {
            runOnUiThread {
                activeSignupMode = if (mode == "email") "email" else "phone"
                val match = countries.firstOrNull { it.name.equals(countryName.trim(), true) }
                if (match != null) {
                    if (activeSignupMode == "email") emailSelectedCountry = match
                    else phoneSelectedCountry = match
                }
                updateSelectedState()
            }
        }

        @JavascriptInterface
        fun onTikTokCountrySelected(mode: String, countryName: String) {
            runOnUiThread {
                activeSignupMode = if (mode == "email") "email" else "phone"
                val match = countries.firstOrNull { it.name.equals(countryName.trim(), true) }
                if (match != null) {
                    if (activeSignupMode == "email") emailSelectedCountry = match else phoneSelectedCountry = match
                    selectedCountry = match
                    updateSelectedState()
                }
            }
        }

        @JavascriptInterface
        fun onTikTokCountryListVisibility(visible: Boolean) {
            runOnUiThread {
                tikTokCountryListOpen = visible
                topPanel.visibility = View.VISIBLE
                footerAction.visibility = if (visible) View.GONE else View.VISIBLE
                chooseButton.text = if (visible) "DONE" else "CHANGE COUNTRY"
                statusTitle.visibility = if (visible) View.GONE else View.VISIBLE
                statusCountry.visibility = if (visible) View.GONE else View.VISIBLE
            }
        }
    }
    // Wait until the user chooses TikTok's email signup route before showing
    // the country picker. The original TikTok click is resumed after selection.
    // Let TikTok complete its DOB step normally. When the actual phone/email
    // signup form appears, open the native phone-country selector automatically.
    private fun installEmailSignupGate() {
        val js = """
          (function(){
            if(window.__attaCountryFlowInstalled) return;
            window.__attaCountryFlowInstalled=true;
            const norm=s=>(s||'').replace(/\s+/g,' ').trim();
            const visible=e=>!!(e&&(e.offsetWidth||e.offsetHeight||e.getClientRects().length));
            const modeOf=input=>/email/i.test((input.type||'')+' '+(input.name||'')+' '+(input.placeholder||''))?'email':'phone';
            window.__attaFindSignupInput=function(){
              return Array.from(document.querySelectorAll('input')).find(e=>visible(e) &&
                (/email|tel|phone/i.test((e.type||'')+' '+(e.name||'')+' '+(e.placeholder||'')+' '+(e.getAttribute('aria-label')||''))));
            };
            window.__attaFindSignupCountry=function(input){
              if(!input) return null;
              let scope=input;
              for(let depth=0;depth<6&&scope;depth++,scope=scope.parentElement){
                const found=Array.from(scope.querySelectorAll('button,[role="button"],[aria-haspopup],div,span')).filter(visible)
                  .filter(e=>/\+\d{1,4}/.test(norm(e.innerText||e.getAttribute('aria-label')||'')))
                  .sort((a,b)=>norm(a.innerText||a.getAttribute('aria-label')).length-norm(b.innerText||b.getAttribute('aria-label')).length);
                if(found.length) return found[0];
              }
              return Array.from(document.querySelectorAll('button,[role="button"],[aria-haspopup]')).filter(visible)
                .find(e=>/\+\d{1,4}/.test(norm(e.innerText||e.getAttribute('aria-label')||'')) && norm(e.innerText).length<35);
            };
            window.__attaOpenActiveCountry=function(){
              // Also support TikTok's first signup screen, before phone/email input exists.
              const candidates=Array.from(document.querySelectorAll('body *')).filter(visible)
                .filter(e=>/(?:account\s+)?located\s+in/i.test(norm(e.innerText))&&norm(e.innerText).length<260)
                .sort((a,b)=>norm(a.innerText).length-norm(b.innerText).length);
              const sentence=candidates[0];
              if(!sentence) return 'no-account-location-text';
              const match=norm(sentence.innerText).match(/(?:account\s+)?located\s+in\s+([^,.;]+)/i);
              if(!match) return 'account-country-name-not-found';
              const country=norm(match[1]);
              const walker=document.createTreeWalker(sentence,NodeFilter.SHOW_TEXT);
              let node=null, start=-1;
              while((node=walker.nextNode())){
                start=node.textContent.toLowerCase().indexOf(country.toLowerCase());
                if(start>=0) break;
              }
              if(!node||start<0) return 'account-country-text-not-found';
              const range=document.createRange();
              range.setStart(node,start);
              range.setEnd(node,start+country.length);
              const rect=range.getBoundingClientRect();
              if(!rect||(!rect.width&&!rect.height)) return 'account-country-no-position';
              const x=rect.left+rect.width/2, y=rect.top+rect.height/2;
              const target=document.elementFromPoint(x,y);
              if(!target) return 'account-country-no-target';
              const clickable=target.closest('a,button,[role="button"],[tabindex]')||target;
              clickable.click();
              return 'tapped-exact-account-country-name';
            };
            let lastMode='';
            let pendingMode='';
            let lastPhoneCountry='';
            let lastEmailLocation='';
            const readAccountLocation=()=>{
              const els=Array.from(document.querySelectorAll('body *')).filter(visible)
                .filter(e=>/(?:account\\s+)?located\\s+in/i.test(norm(e.innerText))&&norm(e.innerText).length<220)
                .sort((a,b)=>norm(a.innerText).length-norm(b.innerText).length);
              if(!els.length) return '';
              const text=norm(els[0].innerText);
              const m=text.match(/(?:account\\s+)?located\\s+in\\s+([A-Za-z][A-Za-z .'-]*?)(?=,|\\s+you\\s+agree|\\s+to\\s+our|$)/i);
              return m?m[1].trim():'';
            };
            const report=()=>{
              const input=window.__attaFindSignupInput();
              const mode=input?modeOf(input):(lastMode||'phone');
              if(mode!==lastMode){ lastMode=mode; lastEmailLocation=''; }
              // Read TikTok's account-location sentence on every signup screen, including after country selection.
              const loc=readAccountLocation();
              if(loc && loc!==lastEmailLocation){
                lastEmailLocation=loc;
                if(window.AttaSignupBridge) window.AttaSignupBridge.onTikTokAccountLocation(mode,loc);
              }
            };
            window.__attaLastSignupMode=()=>lastMode;
            let countryListVisible=false;
            const detectCountryList=()=>{
              const title=norm(document.body?document.body.innerText:'');
              const visible=/select country or region/i.test(title);
              if(visible!==countryListVisible){
                countryListVisible=visible;
                if(window.AttaSignupBridge) window.AttaSignupBridge.onTikTokCountryListVisibility(visible);
              }
            };
            const observer=new MutationObserver(()=>{
              clearTimeout(window.__attaCountryInspectTimer);
              window.__attaCountryInspectTimer=setTimeout(()=>{report();detectCountryList();},250);
            });
            observer.observe(document.documentElement,{childList:true,subtree:true,attributes:true,characterData:true});
            window.__attaCountryObserver=observer;
            report();
            detectCountryList();
          })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    // Keep TikTok's official email and phone signup routes; hide other providers.
    private fun applyEmailOnlyMode() {
        val js = """
          (function(){
            const hideUnwantedProviders = () => {
              const nodes = Array.from(document.querySelectorAll('button,[role="button"],a,[data-e2e]'));
              nodes.forEach(el => {
                const label = (el.innerText || el.getAttribute('aria-label') || el.getAttribute('data-e2e') || '').trim().toLowerCase();
                if (!label || label.length > 120) return;
                // Preserve TikTok's email/Gmail-address and phone-number routes.
                // Hide only third-party providers and QR-based signup.
                const unwanted = /google|facebook|apple|qr\\s*code|scan\\s*qr|continue\\s*with\\s*qr/.test(label);
                if (unwanted) {
                  const wrapper = el.closest('button,[role="button"],a') || el;
                  wrapper.style.setProperty('display','none','important');
                }
              });
            };
            hideUnwantedProviders();
            if (!window.__attaSignupFilter) {
              window.__attaSignupFilter = new MutationObserver(hideUnwantedProviders);
              window.__attaSignupFilter.observe(document.documentElement,{childList:true,subtree:true});
            }
          })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    // Keep TikTok's phone-country selector aligned with the country chosen in this app.
    // TikTok renders this control dynamically, so observe DOM changes and select the
    // matching country whenever its signup form or country menu appears.
    private fun syncTikTokPhoneCountry() {
        if (!pageLoaded) return
        val wantedName = JSONObject.quote(selectedCountry.name)
        val wantedCode = JSONObject.quote(selectedCountry.callingCode)
        val js = """
          (function(){
            const wantedName = $wantedName;
            const wantedCode = $wantedCode;
            const norm = s => (s || '').replace(/\s+/g,' ').trim().toLowerCase();
            const visible = e => !!(e && (e.offsetWidth || e.offsetHeight || e.getClientRects().length));
            const choose = () => {
              const name = norm(wantedName);
              const code = norm(wantedCode);
              const controls = Array.from(document.querySelectorAll('button,[role="button"],[aria-haspopup],input'))
                .filter(visible);
              const selector = controls.find(e => {
                const t = norm((e.innerText || e.value || '') + ' ' +
                  (e.getAttribute('aria-label') || '') + ' ' +
                  (e.getAttribute('title') || ''));
                return (/\\+\\d{1,4}/.test(t) || /united states|india|pakistan|country\\/region|select country/.test(t))
                  && !/account located in/.test(t);
              });
              if (selector && !norm(selector.innerText || selector.value || '').includes(name)
                  && !norm(selector.innerText || selector.value || '').includes(code)) {
                selector.click();
                setTimeout(() => {
                  const options = Array.from(document.querySelectorAll(
                    '[role="option"],[role="menuitem"],li,button,[role="button"],div'
                  )).filter(visible);
                  const match = options
                    .filter(e => {
                      const t = norm(e.innerText || e.getAttribute('aria-label') || '');
                      return t && t.length < 100 &&
                        (t === name || t.startsWith(name + ' ') || t.includes(name + ' ' + code) ||
                         (t.includes(name) && t.includes(code)));
                    })
                    .sort((a,b) => (a.innerText || '').length - (b.innerText || '').length)[0];
                  if (match) match.click();
                }, 350);
              }
            };
            choose();
            if (!window.__attaPhoneCountryObserver) {
              window.__attaPhoneCountryObserver = new MutationObserver(() => {
                if (window.__attaPhoneCountryTimer) clearTimeout(window.__attaPhoneCountryTimer);
                window.__attaPhoneCountryTimer = setTimeout(choose, 250);
              });
              window.__attaPhoneCountryObserver.observe(document.documentElement,{childList:true,subtree:true});
            }
            return 'country-sync-installed';
          })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun updateSelectedState() {
        val shown = if (activeSignupMode == "email") emailSelectedCountry ?: selectedCountry
                    else phoneSelectedCountry ?: selectedCountry
        val code = shown.callingCode.ifBlank { shown.code }
        statusTitle.text = if (activeSignupMode == "email") "EMAIL COUNTRY SELECTED IN TIKTOK" else "PHONE COUNTRY SELECTED IN TIKTOK"
        statusCountry.text = "${countryFlag(shown.code)}  ${shown.name}  ·  $code"
        getSharedPreferences("country_helper", MODE_PRIVATE).edit()
            .putString("selected_country", shown.code).apply()
    }

    private fun openActiveTikTokCountryPicker() {
        if (!pageLoaded) return
        webView.evaluateJavascript("window.__attaOpenActiveCountry && window.__attaOpenActiveCountry()") { result ->
            if (result == "\"no-input\"" || result == "\"no-account-location-text\"" ||
                result == "\"account-country-name-not-found\"" || result == "\"account-country-text-not-found\"" ||
                result == "\"account-country-no-position\"" || result == "\"account-country-no-target\"") {
                Toast.makeText(this, "TikTok country name could not be located on this page.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun clickTikTokOriginalDone() {
        if (!pageLoaded) return
        webView.evaluateJavascript("""
            (function(){
              const visible=e=>!!(e&&(e.offsetWidth||e.offsetHeight||e.getClientRects().length));
              const norm=s=>(s||'').replace(/\\s+/g,' ').trim().toLowerCase();
              const candidates=Array.from(document.querySelectorAll('button,[role="button"],[tabindex]'))
                .filter(visible)
                .filter(e=>norm(e.innerText||e.textContent)==='done')
                .sort((a,b)=>(a.tagName==='BUTTON'?-1:0)-(b.tagName==='BUTTON'?-1:0));
              if(!candidates.length) return 'original-done-not-found';
              candidates[0].click();
              return 'original-done-clicked';
            })();
        """.trimIndent()) { result ->
            if (result == "\"original-done-not-found\"") {
                Toast.makeText(this, "TikTok کا اصل Done بٹن ابھی نظر نہیں آ رہا۔", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun countryFlag(countryCode: String): String {
        val code = countryCode.uppercase(Locale.ROOT)
        if (code.length != 2 || code.any { it !in 'A'..'Z' }) return "🌐"
        return String(Character.toChars(
            0x1F1E6 + (code[0] - 'A')
        )) + String(Character.toChars(
            0x1F1E6 + (code[1] - 'A')
        ))
    }

    // This updates only the visible signup-page wording; TikTok remains responsible
    // for determining and accepting the account's actual region.
    private fun updateTikTokCountryLabel() {
        if (!pageLoaded) return
        val countryName = org.json.JSONObject.quote(selectedCountry.name)
        val js = """
          (function(){
            const wanted = $countryName;
            const all = Array.from(document.querySelectorAll('body *'));
            const candidates = all.filter(e => {
              const t = (e.innerText || '').replace(/\\s+/g, ' ').trim();
              return /account located in/i.test(t) && t.length < 180;
            }).sort((a,b) => (a.innerText || '').length - (b.innerText || '').length);
            if (!candidates.length) return 'not-found';
            const target = candidates[0];
            const walker = document.createTreeWalker(target, NodeFilter.SHOW_TEXT);
            let node, changed = false;
            while ((node = walker.nextNode())) {
              if (/Pakistan/i.test(node.nodeValue || '')) {
                node.nodeValue = node.nodeValue.replace(/Pakistan/ig, wanted);
                changed = true;
              }
            }
            return changed ? 'updated' : 'not-found';
          })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun navItem(symbol: String, title: String, selected: Boolean, action: () -> Unit): TextView =
        TextView(this).apply {
            text = "$symbol\n$title"; gravity = Gravity.CENTER; textSize = 12f
            setTextColor(if (selected) Color.rgb(20, 105, 220) else Color.DKGRAY)
            typeface = Typeface.DEFAULT_BOLD; setOnClickListener { action() }
        }

    private fun showCreateTab() {
        profilePanel.visibility = View.GONE; webView.visibility = View.VISIBLE
        topPanel.visibility = View.VISIBLE; footerAction.visibility = View.VISIBLE
        bottomBar.visibility = View.VISIBLE
        if (Build.VERSION.SDK_INT >= 31 && pageLoaded) webView.setRenderEffect(null)
    }

    private fun showProfile() {
        webView.visibility = View.GONE; topPanel.visibility = View.GONE
        footerAction.visibility = View.GONE; profilePanel.visibility = View.VISIBLE
        profilePanel.removeAllViews()
        profilePanel.addView(TextView(this).apply {
            text = "♪  ATTA ABROAD  /  ACCOUNT HUB"; textSize = 21f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(20, 28, 48))
            setPadding(0, 0, 0, dp(20))
        })
        val avatar = ImageView(this).apply {
            val uri = getSharedPreferences("country_helper", MODE_PRIVATE).getString("profile_photo", null)
            if (uri != null) try { setImageURI(Uri.parse(uri)) } catch (_: Exception) { setImageResource(android.R.drawable.sym_def_app_icon) }
            else setImageResource(android.R.drawable.sym_def_app_icon)
            scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(Color.WHITE, 60); clipToOutline = true
            setOnClickListener { chooseProfilePhoto() }
        }
        profilePanel.addView(avatar, LinearLayout.LayoutParams(dp(92), dp(92)))
        profilePanel.addView(TextView(this).apply {
            text = "TAP PHOTO TO CHANGE PROFILE PICTURE"; textSize = 11f
            setTextColor(Color.GRAY); setPadding(0, dp(8), 0, dp(18))
        })
        val prefs = getSharedPreferences("country_helper", MODE_PRIVATE)
        val records = prefs.getStringSet("created_accounts", emptySet())?.toList().orEmpty().sortedDescending()
        val countryCounts = records.mapNotNull { it.split("|").firstOrNull() }.distinct()
        val selected = prefs.getString("selected_country", "PK") ?: "PK"
        profilePanel.addView(TextView(this).apply {
            val signedEmail = prefs.getString("atta_email", null)
            text = if (signedEmail.isNullOrBlank()) "✉  CREATE ACCOUNT / EMAIL LOGIN" else "SIGNED IN: $signedEmail"
            textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setPadding(dp(12), dp(14), dp(12), dp(14)); background = rounded(Color.rgb(20, 105, 220), 14)
            setOnClickListener { showEmailAuthDialog() }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(10) })
        profilePanel.addView(TextView(this).apply {
            text = "G  SIGN IN WITH GOOGLE"; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(Color.rgb(30, 70, 140))
            setPadding(dp(12), dp(14), dp(12), dp(14)); background = rounded(Color.WHITE, 14)
            setOnClickListener { beginGoogleLogin() }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(10) })
        profilePanel.addView(profileCard("YOUR PROFILE", "Karaboz Account Hub"))
        profilePanel.addView(profileCard("ACCOUNTS YOU LOGGED", records.size.toString()))
        profilePanel.addView(profileCard("COUNTRIES USED", countryCounts.ifEmpty { listOf("No records yet") }.joinToString(", ")))
        profilePanel.addView(profileCard("CURRENT COUNTRY", "$selected  ${countryFlag(selected)}"))
        profilePanel.addView(TextView(this).apply {
            text = "＋  I CREATED A TIKTOK ACCOUNT"; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(Color.WHITE); setPadding(dp(12), dp(15), dp(12), dp(15))
            background = rounded(Color.rgb(20, 105, 220), 14)
            setOnClickListener {
                val code = prefs.getString("selected_country", "PK") ?: "PK"
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                val updated = (prefs.getStringSet("created_accounts", emptySet()) ?: emptySet()).toMutableSet()
                updated.add("$code|$stamp")
                prefs.edit().putStringSet("created_accounts", updated).apply()
                showProfile()
                Toast.makeText(this@SignupActivity, "Account record saved on this device.", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(12) })
        profilePanel.addView(TextView(this).apply {
            text = "ACCOUNT HISTORY"; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.GRAY); setPadding(0, dp(18), 0, dp(8))
        })
        val history = ScrollView(this)
        val items = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        records.forEach { record ->
            val parts = record.split("|", limit = 2)
            items.addView(profileCard(parts.getOrElse(0) { "?" }, parts.getOrElse(1) { "" }))
        }
        if (records.isEmpty()) items.addView(profileCard("No records yet", "Tap the button above after creating an account."))
        history.addView(items); profilePanel.addView(history, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun beginGoogleLogin() {
        try {
            val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            val challenge = Base64.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
            )
            val stateBytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
            val state = Base64.encodeToString(stateBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            getSharedPreferences("country_helper", MODE_PRIVATE).edit()
                .putString("google_pkce_verifier", verifier)
                .putString("google_oauth_state", state).apply()
            val callback = "attaabroad://auth/callback"
            val url = "https://ygjpecqyrmdbtfbynhee.supabase.co/auth/v1/authorize" +
                "?provider=google&redirect_to=" + URLEncoder.encode(callback, "UTF-8") +
                "&code_challenge=" + URLEncoder.encode(challenge, "UTF-8") +
                "&code_challenge_method=s256&state=" + URLEncoder.encode(state, "UTF-8")
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            AlertDialog.Builder(this).setTitle("Google sign-in")
                .setMessage(e.message ?: "Could not start Google sign-in.")
                .setPositiveButton("OK", null).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { handleGoogleCallback(it) }
    }

    private fun handleGoogleCallback(uri: Uri) {
        if (uri.scheme != "attaabroad" || uri.host != "auth" || uri.path != "/callback") return
        val prefs = getSharedPreferences("country_helper", MODE_PRIVATE)
        val returnedState = uri.getQueryParameter("state")
        val savedState = prefs.getString("google_oauth_state", null)
        val code = uri.getQueryParameter("code")
        if (returnedState != savedState || code.isNullOrBlank()) {
            val error = uri.getQueryParameter("error_description") ?: "Google sign-in was cancelled or could not be verified."
            runOnUiThread { AlertDialog.Builder(this).setTitle("Google sign-in").setMessage(error).setPositiveButton("OK", null).show() }
            return
        }
        val verifier = prefs.getString("google_pkce_verifier", null) ?: run {
            Toast.makeText(this, "Please try Google sign-in again.", Toast.LENGTH_LONG).show()
            return
        }
        prefs.edit().remove("google_pkce_verifier").remove("google_oauth_state").apply()
        Executors.newSingleThreadExecutor().execute {
            try {
                val apiKey = "sb_publishable_jorjRkSFiZsvejzI365VgA_dBifQpgg"
                val body = JSONObject().put("auth_code", code).put("code_verifier", verifier)
                val session = JSONObject(httpJson(
                    "https://ygjpecqyrmdbtfbynhee.supabase.co/auth/v1/token?grant_type=pkce",
                    apiKey, null, body.toString(), "POST"
                ))
                val accessToken = session.optString("access_token")
                val user = session.optJSONObject("user") ?: throw IllegalStateException("Google did not return a user profile.")
                val userId = user.optString("id")
                val email = user.optString("email")
                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                val fullName = metadata.optString("full_name", metadata.optString("name", ""))
                if (accessToken.isBlank() || userId.isBlank()) throw IllegalStateException("Google login did not return a valid session.")
                prefs.edit()
                    .putString("atta_access_token", accessToken)
                    .putString("atta_refresh_token", session.optString("refresh_token"))
                    .putString("atta_user_id", userId)
                    .putString("atta_email", email)
                    .putString("atta_full_name", fullName)
                    .apply()
                val profile = JSONObject().put("id", userId).put("email", email).put("full_name", fullName)
                httpJson(
                    "https://ygjpecqyrmdbtfbynhee.supabase.co/rest/v1/atta_profiles?on_conflict=id",
                    apiKey, accessToken, profile.toString(), "POST",
                    "resolution=merge-duplicates,return=minimal"
                )
                runOnUiThread {
                    Toast.makeText(this, "Google login successful!", Toast.LENGTH_LONG).show()
                    showProfile()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Google sign-in failed")
                        .setMessage(e.message ?: "Could not complete Google sign-in.")
                        .setPositiveButton("OK", null).show()
                }
            }
        }
    }

    private fun showEmailAuthDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = EditText(this).apply { hint = "Full name (for new account)"; setSingleLine(true) }
        val email = EditText(this).apply {
            hint = "Email address"; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val password = EditText(this).apply {
            hint = "Password"; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        form.addView(name); form.addView(email); form.addView(password)
        AlertDialog.Builder(this)
            .setTitle("ATTA Abroad account")
            .setMessage("Create a new account or sign in with your email.")
            .setView(form)
            .setPositiveButton("CREATE ACCOUNT") { _, _ ->
                submitEmailAuth(email.text.toString(), password.text.toString(), name.text.toString(), true)
            }
            .setNegativeButton("LOGIN") { _, _ ->
                submitEmailAuth(email.text.toString(), password.text.toString(), name.text.toString(), false)
            }
            .setNeutralButton("CANCEL", null)
            .show()
    }

    private fun submitEmailAuth(emailRaw: String, passwordRaw: String, nameRaw: String, create: Boolean) {
        val email = emailRaw.trim()
        val password = passwordRaw
        if (email.isBlank() || password.length < 6 || (create && nameRaw.isBlank())) {
            Toast.makeText(this, "Enter your name (for signup), valid email and password (6+ characters).", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Connecting securely…", Toast.LENGTH_SHORT).show()
        Executors.newSingleThreadExecutor().execute {
            try {
                val base = "https://ygjpecqyrmdbtfbynhee.supabase.co"
                val apiKey = "sb_publishable_jorjRkSFiZsvejzI365VgA_dBifQpgg"
                val payload = JSONObject().put("email", email).put("password", password)
                if (create) payload.put("data", JSONObject().put("full_name", nameRaw.trim()))
                val endpoint = if (create) "$base/auth/v1/signup" else "$base/auth/v1/token?grant_type=password"
                val auth = JSONObject(httpJson(endpoint, apiKey, null, payload.toString(), "POST"))
                val token = auth.optString("access_token")
                val user = auth.optJSONObject("user") ?: auth
                val userId = user.optString("id")
                if (token.isNotBlank() && userId.isNotBlank()) {
                    getSharedPreferences("country_helper", MODE_PRIVATE).edit()
                        .putString("atta_access_token", token)
                        .putString("atta_refresh_token", auth.optString("refresh_token"))
                        .putString("atta_user_id", userId)
                        .putString("atta_email", email)
                        .putString("atta_full_name", nameRaw.trim())
                        .apply()
                    val profile = JSONObject().put("id", userId).put("email", email)
                        .put("full_name", nameRaw.trim())
                    httpJson("$base/rest/v1/atta_profiles?on_conflict=id", apiKey, token, profile.toString(), "POST",
                        "resolution=merge-duplicates,return=minimal")
                    runOnUiThread {
                        Toast.makeText(this, if (create) "ATTA Abroad account created!" else "Login successful!", Toast.LENGTH_LONG).show()
                        showProfile()
                    }
                } else {
                    runOnUiThread {
                        val message = if (create) "Signup request sent. Check your email to confirm, then log in." else "Login response did not include a session."
                        AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK", null).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Account error")
                        .setMessage(e.message ?: "Could not connect to account service.")
                        .setPositiveButton("OK", null).show()
                }
            }
        }
    }

    private fun httpJson(
        endpoint: String, apiKey: String, accessToken: String?, body: String, method: String,
        prefer: String? = null
    ): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer ${accessToken ?: apiKey}")
            if (prefer != null) setRequestProperty("Prefer", prefer)
        }
        OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { it.write(body) }
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        if (connection.responseCode !in 200..299) throw IllegalStateException(response)
        connection.disconnect()
        return response
    }

    private fun profileCard(title: String, value: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(15), dp(12), dp(15), dp(12))
            background = rounded(Color.WHITE, 14); elevation = dp(1).toFloat()
            addView(TextView(this@SignupActivity).apply {
                text = title; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.GRAY)
            })
            addView(TextView(this@SignupActivity).apply {
                text = value; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(25, 32, 45)); setPadding(0, dp(4), 0, 0)
            })
        }.also { it.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) } }

    private fun chooseProfilePhoto() {
        try { startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }, "Choose profile photo"), 701) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "No photo picker available.", Toast.LENGTH_SHORT).show() }
    }

    @Deprecated("Legacy result API used for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 701 && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            getSharedPreferences("country_helper", MODE_PRIVATE).edit().putString("profile_photo", uri.toString()).apply()
            if (profilePanel.visibility == View.VISIBLE) showProfile()
        }
    }

    private fun tapTikTokAccountLocation() {
        if (!pageLoaded) {
            Toast.makeText(this, "TikTok is still loading.", Toast.LENGTH_SHORT).show()
            return
        }
        val js = """
          (function(){
            const norm=s=>(s||'').replace(/\\s+/g,' ').trim();
            const findCountry=()=>{
              const nodes=Array.from(document.querySelectorAll('body *')).filter(e=>{
                const t=norm(e.innerText||e.textContent);
                return /account located in/i.test(t) && t.length<500;
              }).sort((a,b)=>(a.innerText||a.textContent).length-(b.innerText||b.textContent).length);
              if(!nodes.length) return '';
              const text=norm(nodes[0].innerText||nodes[0].textContent);
              const m=text.match(/account located in\\s+(.+?)(?:,|\\.|\\s+you agree|$)/i);
              return m ? m[1].trim() : '';
            };
            const before=findCountry();
            if(window.__attaCountryWatch) window.__attaCountryWatch.disconnect();
            let changed=false, timer=null;
            window.__attaCountryWatch=new MutationObserver(()=>{
              if(timer) clearTimeout(timer);
              timer=setTimeout(()=>{
                const current=findCountry();
                if(current && current.toLowerCase()!==before.toLowerCase() && !changed){
                  changed=true;
                  window.__attaCountryWatch.disconnect();
                  if(window.AttaSignupBridge) window.AttaSignupBridge.onTikTokCountrySelected(current);
                }
              },700);
            });
            window.__attaCountryWatch.observe(document.body,{childList:true,subtree:true,characterData:true,attributes:true});
            const nodes=Array.from(document.querySelectorAll('body *')).filter(e=>{
              const t=(e.innerText||e.textContent||'').toLowerCase();
              return t.includes('account located in') && t.length<500;
            }).sort((a,b)=>(a.innerText||a.textContent).length-(b.innerText||b.textContent).length);
            if(!nodes.length){window.scrollTo({top:document.documentElement.scrollHeight,behavior:'smooth'});return 'not-found';}
            const block=nodes[0]; block.scrollIntoView({behavior:'smooth',block:'center'});
            let n=block;
            for(let i=0;i<8&&n;i++,n=n.parentElement){
              const tag=n.tagName.toLowerCase(), role=(n.getAttribute('role')||'').toLowerCase();
              if(tag==='button'||tag==='a'||role==='button'||n.onclick||getComputedStyle(n).cursor==='pointer'){n.click();return 'clicked';}
            }
            block.click(); return 'clicked';
          })();
        """.trimIndent()
        webView.evaluateJavascript(js) { result ->
            if (result?.contains("clicked") != true) {
                Toast.makeText(this, "TikTok's country control could not be detected. Tap the country text on the page.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated for broad Android compatibility")
    override fun onBackPressed() {
        val picker = countryPickerOverlay
        if (picker != null) {
            pageRoot.removeView(picker)
            countryPickerOverlay = null
            emailSignupPending = false
            if (Build.VERSION.SDK_INT >= 31 && ::webView.isInitialized) webView.setRenderEffect(null)
            return
        }
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            if (Build.VERSION.SDK_INT >= 31) webView.setRenderEffect(null)
            webView.stopLoading()
            webView.removeJavascriptInterface("AttaSignupBridge")
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_COUNTRY_NAME = "country_name"
        const val EXTRA_COUNTRY_CODE = "country_code"
        const val EXTRA_CALLING_CODE = "calling_code"
        const val EXTRA_COUNTRIES = "countries"
    }
}
