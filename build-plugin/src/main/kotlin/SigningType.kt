enum class SigningType(
    val app: String,
    val type: String,
    val id: String = "$app.$type",
) {
    TB_RELEASE(app = "tb", type = "release"),
    TB_BETA(app = "tb", type = "beta"),
    TB_DAILY(app = "tb", type = "daily"),
}
