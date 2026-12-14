package eg.masaad.app.data

/**
 * المدن في مكان واحد، بإحداثيات متحققة من مصادر علنية.
 * اختيار المدينة بيغيّر الحساب فعليًا لأن المواقيت بتتحسب من الإحداثيات دي.
 */
data class City(val id: String, val name: String, val lat: Double, val lon: Double)

object Cities {

    /** الاختيار الرابع: موقع التليفون نفسه */
    const val LOCATION_ID = "location"

    val all: List<City> = listOf(
        City("bilbeis", "بلبيس", 30.42167, 31.55917),
        City("faqus", "فاقوس", 30.72816, 31.79697),
        City("zagazig", "الزقازيق", 30.58768, 31.50200),
        City("cairo", "القاهرة", 30.0444, 31.2357),
        City("alex", "الإسكندرية", 31.2001, 29.9187),
        City("mansoura", "المنصورة", 31.0409, 31.3785)
    )

    fun byId(id: String): City? = all.firstOrNull { it.id == id }

    fun byName(name: String): City? = all.firstOrNull { it.name == name }

    /** أقرب مدينة معروفة لنقطة، لما العنوان مش متاح من غير نت */
    fun nearest(lat: Double, lon: Double): City = all.minByOrNull {
        val dLat = it.lat - lat
        val dLon = it.lon - lon
        dLat * dLat + dLon * dLon
    } ?: all.first()
}
