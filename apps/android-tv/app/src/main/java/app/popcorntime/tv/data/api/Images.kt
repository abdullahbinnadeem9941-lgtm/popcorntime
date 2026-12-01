package app.popcorntime.tv.data.api

/** Image URLs, built the same way as on desktop. */
object Images {
    private const val BASE = "https://img.popcorntime.app/o"

    // The API gives images as a path to the original, like `/ID.jpg`; the image server wants the ID.
    private val PATH = Regex("""/([^/.]+)\.""")

    /** The image ID in [image], which is `/ID.jpg` from the API or already a bare ID. */
    fun id(image: String?): String? {
        if (image.isNullOrBlank()) return null
        PATH.find(image)?.let { return it.groupValues[1] }
        return image.takeIf { '/' !in it && '.' !in it }
    }

    fun card(image: String?): String? = id(image)?.let { "$BASE/$it@300.webp" }
    fun backdrop(image: String?): String? = id(image)?.let { "$BASE/$it@960.webp" }
    fun logo(image: String?): String? = id(image)?.let { "$BASE/$it.webp" }
}
