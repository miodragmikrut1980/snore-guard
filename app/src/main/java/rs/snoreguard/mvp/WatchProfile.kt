package rs.snoreguard.mvp

/**
 * Which watch mirrors SnoreGuard's alarm notification. Every profile uses the same mechanism
 * (a phone notification forwarded by the watch's companion app); only guidance differs.
 * [confirmed] is true only for watches tested on real nights.
 */
enum class WatchProfile(
    val label: String,
    val companionApp: String,
    val packages: List<String>,
    val tip: String,
    val confirmed: Boolean
) {
    HUAWEI("Huawei / Honor", "Huawei Health", listOf("com.huawei.health"),
        "U Huawei Health proveri vezu sa satom, dozvolu pristupa obaveštenjima i da je SnoreGuard na listi aplikacija za obaveštenja. Na satu proveri DND.",
        confirmed = true),
    SAMSUNG("Samsung Galaxy Watch", "Galaxy Wearable", listOf("com.samsung.android.app.watchmanager"),
        "U Galaxy Wearable → Obaveštenja uključi SnoreGuard i isključi opciju da se obaveštenja šalju samo kad telefon nije u upotrebi. Na satu isključi režim spavanja/DND ili dozvoli SnoreGuard.",
        confirmed = false),
    WEAR_OS("Wear OS (Pixel Watch i drugi)", "aplikacija za Wear OS sat",
        listOf("com.google.android.apps.wear.companion", "com.google.android.wearable.app"),
        "U aplikaciji za sat → Obaveštenja dozvoli SnoreGuard. Režim za spavanje (Bedtime) na satu utišava vibracije, pa ga isključi ili dozvoli izuzetak.",
        confirmed = false),
    AMAZFIT("Amazfit", "Zepp", listOf("com.huami.watch.hmwatchmanager"),
        "U Zepp → Profil → sat → Obaveštenja uključi obaveštenja i SnoreGuard. Zepp mora da radi u pozadini bez ograničenja baterije.",
        confirmed = false),
    XIAOMI("Xiaomi / Redmi narukvica ili sat", "Mi Fitness", listOf("com.xiaomi.wearable", "com.mi.health"),
        "U Mi Fitness → Uređaj → Obaveštenja uključi SnoreGuard. Mi Fitness mora da radi u pozadini bez ograničenja baterije.",
        confirmed = false),
    GARMIN("Garmin", "Garmin Connect", listOf("com.garmin.android.apps.connectmobile"),
        "U Garmin Connect → uređaj → Obaveštenja i upozorenja uključi obaveštenja aplikacija. Na satu režim spavanja utišava obaveštenja, pa ga podesi da dozvoli vibraciju.",
        confirmed = false),
    OTHER("Drugi sat ili narukvica", "aplikacija sata", emptyList(),
        "U aplikaciji koja povezuje sat sa telefonom dozvoli obaveštenja za SnoreGuard i proveri da sat noću ne utišava vibracije.",
        confirmed = false);

    /** Short status line shown next to the watch choice. */
    val statusNote: String get() = if (confirmed) "proveren na pravim noćima"
        else "treba proveriti: pokreni test vibracije pre prve noći"

    companion object {
        fun fromStored(value: String?): WatchProfile? = values().firstOrNull { it.name == value }
    }
}
