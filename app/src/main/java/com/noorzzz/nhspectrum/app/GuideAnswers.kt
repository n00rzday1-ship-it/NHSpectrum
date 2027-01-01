package com.noorzzz.nhspectrum.app

/** Local definitions remain available on devices without a language model. */
internal object GuideAnswers {
    private val word = Regex("[a-z0-9]+")
    fun builtIn(question: String, scans: String, connected: Boolean): String? {
        val q = question.lowercase()
        val tokens = word.findAll(q).map { it.value }.toSet()
        fun has(vararg keys: String) = keys.any { it in tokens }
        return when {
            has("waterfall","deauth","disassociation","disassoc") ->
                "Red shows deauthentication packets. Amber shows disassociation. The chart uses the last minute of events received from the board. A single frame cannot confirm an attack."
            has("usb","esp","esp32","firmware","huntware","otg") ->
                if (connected) "HUNTWARE is connected. You can keep the working firmware. Firmware opens the web flasher for desktop use."
                else "No firmware handshake yet. Check the OTG adapter, data cable and power. In Hardware, refresh diagnostics and check USB permission."
            has("gps","map","route","gnss","satellite","satellites","wardriving") ->
                "The green pin marks your phone. Wait for GPS accuracy of 25 m or better and tap Start wardriving. The red line starts with your first movement. Keep the app visible."
            has("radar","distance","nearby","seen") ->
                "Now counts fresh readings. Seen counts distinct IDs this session. Log adds sessions until cleared. A stronger signal appears closer to the center. Signal strength cannot establish direction or distance."
            has("channel","channels","spectrum") ->
                "Spectrum shows the channels, advertised widths and strongest readings from the latest Wi-Fi scan. Intervals vary because Android schedules scans."
            has("rssi","dbm","strength") ->
                "RSSI measures received signal strength. For example, −50 dBm is stronger than −80 dBm. Walls, reflections and the way you hold your phone can change it."
            has("security") -> "Scan → Security groups advertised capabilities. Confirm your own router settings in its administration interface."
            has("scan","scanning","status","wifi","ble","cell","bluetooth") || "wi-fi" in q -> scans
            has("apk") -> "APK stands for Android Package. It is an installation file containing an Android app, its resources and its manifest."
            has("ai") || "artificial intelligence" in q ->
                "AI means artificial intelligence. A text model learns patterns from examples to generate replies. This guide can use one on your phone. Its answers can be wrong."
            has("ram") -> "RAM is the temporary working memory used by running apps. A model needs extra RAM beyond its file size."
            has("litertlm","model") -> "Choose a complete .litertlm text model. It is checked on your phone before it replaces an existing model."
            has("android") -> "Android is the operating system that runs this app. It manages permissions, device hardware and battery use."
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
