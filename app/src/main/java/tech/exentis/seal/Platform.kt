package tech.exentis.seal

enum class Platform(
    val key: String,
    val pkg: String,
    val app: String,
    val feature: String
) {
    YOUTUBE("yt", "com.google.android.youtube", "YouTube", "Shorts"),
    INSTAGRAM("ig", "com.instagram.android", "Instagram", "Reels"),
    FACEBOOK("fb", "com.facebook.katana", "Facebook", "Reels");

    companion object {
        fun fromPkg(pkg: String?): Platform? = entries.firstOrNull { it.pkg == pkg }
    }
}
