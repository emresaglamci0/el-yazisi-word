package app.elyazisi.form

private val trMap = mapOf('ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'İ' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u',
    'â' to 'a', 'î' to 'i', 'û' to 'u', 'Â' to 'a', 'Î' to 'i', 'Û' to 'u',
    'Ç' to 'c', 'Ğ' to 'g', 'Ö' to 'o', 'Ş' to 's', 'Ü' to 'u')

fun toVarName(raw: String): String {
    val s = raw.map { trMap[it] ?: it }.joinToString("").lowercase()
        .replace(Regex("[^a-z0-9]+"), "_").trim('_')
    return when {
        s.isEmpty() -> "v"
        s[0].isDigit() -> "v_$s"
        else -> s
    }
}

fun uniqueNames(names: List<String>): List<String> {
    val used = mutableSetOf<String>()
    return names.map { n ->
        var c = n
        var i = 2
        while (!used.add(c)) c = "${n}_${i++}"
        c
    }
}
