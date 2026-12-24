import app.adblocker.core.*
import java.io.File

/** Runs the Inshorts rule over every card saved from the real app, against a count made by eye. */
fun main(args: Array<String>) {
    val fullPageAds = mapOf( // banners sit under real stories, so those cards must not be skipped
        "off" to setOf("02", "06", "12", "13", "17", "20", "21", "25", "29", "33", "37", "41", "45", "49"),
        "on" to setOf("02", "10", "16"),
        "check" to setOf("06", "11", "12"),
    )
    // Saved before the card's content reached the layout, so there is nothing to judge.
    val unusable = setOf("off/20", "off/21", "on/17")
    var wrong = 0; var total = 0
    for ((run, ads) in fullPageAds) for (f in File(args[0], run).listFiles()!!.filter { it.extension == "xml" }.sorted()) {
        val items = Regex("<node [^>]*>").findAll(f.readText()).map { n ->
            val a = Regex("([\\w-]+)=\"([^\"]*)\"").findAll(n.value).associate { it.groupValues[1] to it.groupValues[2] }
            val b = Regex("-?\\d+").findAll(a["bounds"]!!).map { it.value.toInt() }.toList()
            ScreenItem(a["resource-id"].orEmpty().substringAfterLast('/'), a["text"].orEmpty(), b[0], b[1], b[2], b[3])
        }.toList()
        val card = f.nameWithoutExtension
        if ("$run/$card" in unusable) continue
        total++
        val expected = card in ads; val got = AdRules.isInshortsAd(items)
        if (got != expected) { wrong++; println("WRONG $run/$card: expected ad=$expected, got $got") }
    }
    println("$total cards checked, $wrong wrong")
    if (wrong > 0) kotlin.system.exitProcess(1)
}
