package com.noorzzz.nhspectrum.app

/** Local definitions and diagnostics. Only direct status requests read the phone's scan summary. */
internal object GuideAnswers {
    private val spaces = Regex("\\s+")
    private val word = Regex("[a-z0-9]+")
    private val typo = Regex("\\b(blutooth|bluetoth|bluetooh|bluetoot|blue tooth|blutoth|blutooh)\\b")
    private val wifi = Regex("\\bwi[ ‐‑-]?fi\\b")
    private fun clean(text: String) = text.lowercase().trim().replace(spaces," ")
        .replace(typo,"bluetooth").replace(wifi,"wifi").replace("cyber security","cybersecurity")
        .replace("fullform","full form").trimEnd('?', '.', '!')

    fun contextual(question: String, previous: String?): String {
        val q = clean(question)
        val before = clean(previous.orEmpty())
        if (q in listOf("who invented it","who made it","who created this","who created it","who invented this",
                "aaranu undakkiyath","ആരാണ് കണ്ടുപിടിച്ചത്") && "bluetooth" in before)
            return "Who invented Bluetooth?"
        return question
    }

    fun builtIn(question: String, scans: String, connected: Boolean): String? {
        val q = clean(question)
        val tokens = word.findAll(q).map { it.value }.toSet()
        fun has(vararg keys: String) = keys.any { it in tokens }
        val malayalam = q.any { it in '\u0D00'..'\u0D7F' }
        val define = q.startsWith("what is ") || q.startsWith("what's ") || has("explain","define","meaning","entha","enthaan","enthaanu","enthan","enthanu") || "എന്ത" in q
        val expansion = "full form" in q || "stand for" in q || "stands for" in q || has("abbreviation","expand")
        val bluetooth = has("bluetooth") || "ബ്ലൂടൂത്ത്" in q
        val wireless = has("wifi") || "വൈഫൈ" in q
        val history = has("invented","inventor","created","developed","founded","creator","history","made","aaranu") || "ആര" in q
        val improve = has("stabilize","stable","stability","unstable","better","improve","weak","strong","slow","faster",
            "drops","dropping","disconnecting","disconnects","boost","range","speed","lag","fix","kurav","kootan","koottan") || "കൂട്ട" in q
        val status = q in setOf("status","scan","scan status","scanning status","phone scans","scan results","wifi status",
            "ble status","cell status","bluetooth status","show scan status","show my scan status","is scanning on",
            "is scanning enabled","what is my scan status","what is the scan status","am i scanning","scan nadakkunnundo")
        if (status) return scans
        if (malayalam) when {
            has("apk") || "എപികെ" in q -> return "APK ഒരു Android ആപ്പ് ഇൻസ്റ്റാൾ ചെയ്യാനുള്ള ഫയലാണ്. ആപ്പിന്റെ കോഡും റിസോഴ്‌സുകളും അതിലുണ്ട്."
            has("ai") || "എഐ" in q.replace(" ", "") -> return "AI എന്നത് നിർമിത ബുദ്ധിയാണ്. ഈ ആപ്പിൽ ഫോണിലുള്ള മോഡൽ ചോദ്യങ്ങൾക്ക് ഉത്തരം നൽകും. സ്കാൻ നിയന്ത്രിക്കുന്നത് ആപ്പാണ്."
            has("phishing") || "ഫിഷിങ്" in q -> return "വ്യാജ സന്ദേശം വഴി പാസ്‌വേഡോ പണമോ കൈക്കലാക്കാനുള്ള ശ്രമമാണ് phishing. ലിങ്ക് തുറക്കാതെ ഔദ്യോഗിക ആപ്പ് വഴി വിവരം പരിശോധിക്കൂ. OTP പങ്കിടരുത്."
            has("cybersecurity") || "സൈബർ" in q -> return "അക്കൗണ്ടുകളും ഉപകരണങ്ങളും വിവരങ്ങളും സംരക്ഷിക്കുന്ന രീതികളാണ് സൈബർ സുരക്ഷ. ഓരോ അക്കൗണ്ടിനും വേറെ പാസ്‌വേഡ് ഉപയോഗിക്കുക. രണ്ടാമത്തെ സ്ഥിരീകരണം ഓൺ ചെയ്യുക."
            wireless && improve -> return "ആദ്യം റൗട്ടറിനടുത്ത് പരീക്ഷിക്കൂ. അവിടെ വേഗം കൂടുന്നെങ്കിൽ റൗട്ടർ തുറന്ന സ്ഥലത്തേക്ക് മാറ്റൂ. ഭിത്തികൾ കൂടുതലുണ്ടെങ്കിൽ 2.4 GHz പരീക്ഷിക്കാം. അടുത്താണെങ്കിൽ 5 GHz നോക്കൂ."
            wireless && (expansion || define) -> return "Wi-Fi ഒരു ബ്രാൻഡ് പേരാണ്. അതിന് ഔദ്യോഗികമായൊരു പൂർണ്ണരൂപമില്ല. കേബിളില്ലാതെ ഉപകരണങ്ങളെ ലോക്കൽ നെറ്റ്‌വർക്കിൽ ബന്ധിപ്പിക്കാൻ ഇത് ഉപയോഗിക്കുന്നു."
            bluetooth && (history || define) -> return "അടുത്തുള്ള ഉപകരണങ്ങളെ വയറില്ലാതെ ബന്ധിപ്പിക്കുന്ന സാങ്കേതികവിദ്യയാണ് Bluetooth. Ericsson-ൽ Jaap Haartsen ഉൾപ്പെട്ട സംഘമാണ് ഇത് വികസിപ്പിച്ചത്."
            has("gps","route","map") || "മാപ്പ്" in q -> return "പച്ച കൈ നിങ്ങളുടെ ഫോണിന്റെ സ്ഥാനമാണ്. GPS കൃത്യത 25 മീറ്ററോ അതിലും മെച്ചമോ ആയാൽ Start wardriving അമർത്തുക. ചുവന്ന വര നിങ്ങളുടെ യാത്ര കാണിക്കും."
            has("radar","seen","now") || "റഡാർ" in q -> return "റഡാറിൽ അടുത്തിടെ കിട്ടിയ റീഡിങ്ങുകളാണ്. ഈ സെഷനിലെ ആകെ എണ്ണം Map അല്ലെങ്കിൽ Settings തുറന്ന് Scan log-ൽ കാണാം."
            has("rssi","dbm") -> return "ഫോണിൽ ലഭിക്കുന്ന സിഗ്നലിന്റെ ശക്തിയാണ് RSSI. −80 dBm നെക്കാൾ ശക്തമാണ് −50 dBm. ഇതിൽ നിന്ന് കൃത്യമായ ദിശയോ ദൂരമോ അറിയാനാവില്ല."
        }
        return when {
            q in setOf("hello","hi","hey","hai","namaskaram","ഹായ്") ->
                "Hi! Ask me about a reading, a connection problem or online safety. You can also ask in Malayalam."
            q in setOf("thanks","thank you","thank you so much") -> "You’re welcome! What else would you like to check?"
            has("ai","model") && has("automatic","automatically","control","scan","scanning") ->
                "AI answers questions. The app manages scanning separately. Use the scan controls and grant the required Android permissions."
            has("phishing","smishing","scam","scams") ->
                "Phishing is an attempt to trick you into sharing secrets or sending money. If a message pressures you, open the official app yourself. Never share a verification code. If you entered a password, change it on a trusted device and review active sessions."
            has("mfa","2fa","otp") || "two factor" in q ->
                "Multi-factor authentication asks for more than a password. Use a passkey or security key where available. Keep recovery codes offline and reject sign-in prompts you didn't start."
            has("malware","ransomware","virus") ->
                "Malware is software that harms a device or misuses data. Ransomware can lock files and demand payment. If you suspect infection, disconnect the device from the network and contact trusted support. Keep separate, tested backups."
            has("vpn") -> "A VPN creates an encrypted connection to a VPN server. The provider becomes a party you trust. Keep using HTTPS and check site names carefully because a VPN cannot prevent phishing."
            has("firewall") -> "A firewall applies rules to network traffic. For home use, keep it enabled and review any exceptions you no longer need."
            has("ddos","dos") -> "A denial of service disrupts availability. A distributed denial of service comes from many sources. If you run an affected service, check provider alerts and contact your hosting provider for filtering support."
            has("wpa2","wpa3") || (has("secure","security","protect","safe") && has("router","wifi","network")) ->
                "For a home router, choose WPA3-Personal if all devices support it, or WPA2 with AES for older devices. Update the firmware, use a unique passphrase and disable WPS. Check the settings on your router."
            has("password","passwords","passphrase") && has("secure","safe","strong","protect","manager","good") ->
                "Let a password manager generate a long, unique password for each account. Turn on multi-factor authentication and keep recovery codes somewhere safe."
            has("cybersecurity") && (define || q == "cybersecurity" || has("learn","start","beginner","basics")) ->
                "Cybersecurity means protecting systems, accounts and information from misuse or disruption. Start with updates, unique passwords, multi-factor authentication and tested backups. Which would you like to explore?"
            has("jamming","jammer","interference","spam","flood","alerts") ->
                "A red alert flags an unusual pattern, such as many strong names or a repeated drop in reception. Crowds, obstruction and movement can produce similar readings. Check Hardware → Wi-Fi & BLE activity and compare your own connection over time. These readings cannot prove jamming."
            has("waterfall","deauth","deauthentication","disassociation","disassoc") ->
                "Deauthentication ends a Wi-Fi authentication relationship. The ESP32 waterfall shows received deauth and disassociation frames. Reconnection and roaming can also produce these events. The phone activity chart shows separate Wi-Fi and BLE measurements."
            wireless && (expansion || q == "wifi") ->
                "Wi-Fi has no official full form. It is a brand name for wireless networking based on IEEE 802.11. “Wireless Fidelity” appeared in early marketing."
            wireless && improve ->
                "First, test beside your router and again in the problem room. If only the second test is poor, move the router higher into an open, central spot. Try 2.4 GHz through walls or 5 GHz nearby. If both are slow, compare another device and check your internet service."
            bluetooth && history ->
                "Bluetooth is a short-range wireless technology for devices such as phones, earbuds and keyboards. Jaap Haartsen and colleagues at Ericsson developed the original technology in the 1990s."
            has("ble") && (define || expansion || q == "ble" || bluetooth) ->
                "BLE stands for Bluetooth Low Energy. Sensors and watches use it to exchange short messages while saving battery. A connected accessory may stop advertising."
            bluetooth && (q == "bluetooth" || define || expansion) ->
                "Bluetooth is a short-range wireless technology that lets devices exchange data or audio. For example, your phone can play music through paired earbuds without a cable or an internet connection."
            wireless && define && !has("security","rssi","channel","channels","spectrum") ->
                "Wi-Fi connects devices to a local wireless network. You can use that network even when the internet connection is down."
            has("gps","gnss") && (define || expansion) -> "GPS stands for Global Positioning System. GNSS covers GPS and other satellite navigation systems. The ± value estimates your phone’s horizontal uncertainty."
            has("usb","otg") && (define || expansion) -> "USB stands for Universal Serial Bus. With USB OTG the phone can act as a host for a connected device such as the ESP32 serial adapter."
            define && has("esp32") -> "ESP32 is a family of microcontrollers. NHSpectrum uses a compatible HUNTWARE board as a separate USB companion."
            q in setOf("usb","esp","esp32","firmware","huntware","otg","usb status") || has("otg") && has("problem","working") ->
                if (connected) "HUNTWARE is connected. You can keep the working firmware. Firmware opens the web flasher for desktop use."
                else "No firmware handshake yet. Check the OTG adapter, data cable and power. In Hardware, refresh diagnostics and check USB permission."
            has("gps","map","route","gnss","satellite","satellites","wardriving") ->
                "The green pin marks your phone. Wait for GPS accuracy of 25 m or better and tap Start wardriving. Keep the app visible. The solid red line joins saved points. A lighter tip previews the latest fix."
            has("radar","nearby","seen") || "scan log" in q ->
                "Radar counts recent readings. Open Map or Settings → Scan log for session and saved totals. Stronger readings appear closer to the center. The angles just keep icons apart."
            has("channel","channels","spectrum") ->
                "Spectrum shows the channels, advertised widths and strongest readings from the latest Wi-Fi scan. Android schedules scans, so updates can vary."
            has("rssi","dbm","strength") ->
                "RSSI measures received signal strength. For example, −50 dBm is stronger than −80 dBm. Walls, reflections and the way you hold your phone can change it."
            q == "security" -> "Scan → Security groups advertised capabilities. Ask me about WPA3, phishing or securing your home router."
            has("apk") && (define || expansion || q == "apk") -> "APK stands for Android Package. It is an installation file containing an Android app, its resources and its manifest."
            (has("ai") || "artificial intelligence" in q) && (define || expansion || q == "ai") ->
                "AI means artificial intelligence. A text model learns patterns from examples to generate replies. This guide can use one on your phone. Its answers can be wrong."
            has("ram") && (define || expansion || q == "ram") -> "RAM means random access memory. A model needs extra working memory beyond its file size."
            has("litertlm") || q == "model" -> "Choose a complete .litertlm text model. It is checked on your phone before it replaces an existing model."
            q == "android" || q == "what is android" -> "Android is the operating system that runs this app. It manages permissions, device hardware and battery use."
            else -> null
        }
    }
}

internal object GuideFile {
    const val QWEN = "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm"
    const val LINK = "https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/main/$QWEN?download=true"
    const val DIGEST = "2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139"
    fun checkHeader(prefix: ByteArray, size: Long) {
        val start = String(prefix, Charsets.US_ASCII)
        if (start.contains("restricted",true) || start.contains("authorized",true) ||
            start.trimStart().startsWith("<") || start.startsWith("version https://git-lfs")) {
            throw GuideProblem("This is a web page, access error or file pointer. Download the complete model first.")
        }
        if (!start.startsWith("LITERTLM") || size < 1024L * 1024L)
            throw GuideProblem("Invalid or incomplete model. Choose the full LiteRT-LM file from Downloads.")
    }
}
internal class GuideProblem(message: String) : Exception(message)
