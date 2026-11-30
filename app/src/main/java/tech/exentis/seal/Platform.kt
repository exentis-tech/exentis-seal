package tech.exentis.seal

enum class Platform(
    val key: String,
    val pkgs: List<String>,
    val app: String,
    val feature: String
) {
    // Official YouTube plus common modded builds (ReVanced, RVX, Vanced) and YouTube Go.
    YOUTUBE("yt", listOf("com.google.android.youtube", "app.revanced.android.youtube", "app.rvx.android.youtube", "com.vanced.android.youtube", "app.morphe.android.youtube", "com.google.android.apps.youtube.mango"), "YouTube", "Shorts"),
    INSTAGRAM("ig", listOf("com.instagram.android", "com.instagram.lite"), "Instagram", "Reels"),
    FACEBOOK("fb", listOf("com.facebook.katana", "com.facebook.lite"), "Facebook", "Reels");

    val pkg: String get() = pkgs.first()

    companion object {
        fun fromPkg(pkg: String?): Platform? = if (pkg == null) null else entries.firstOrNull { pkg in it.pkgs }
        val allPkgs: Array<String> get() = entries.flatMap { it.pkgs }.toTypedArray()
    }
}
