package com.samsung.android.health.sdk.sample.healthdiary.utils

import java.text.Normalizer

/**
 * Lista local y curada de medicamentos comunes, usada para autocompletar el
 * campo "Nombre del medicamento" del formulario (paciente y cuidador).
 *
 * Es intencionalmente offline y acotada (nombres genéricos frecuentes en
 * Colombia/LatAm/España) para que el adulto mayor vea pocas sugerencias y muy
 * relevantes, sin depender de una llamada de red por cada tecla. Si más
 * adelante se quiere el catálogo completo (INVIMA/CIMA), se puede exponer un
 * endpoint de búsqueda y reemplazar [suggestions] por una consulta remota.
 */
object CommonMedications {

    /** Nombres mostrados tal cual (con acentuación correcta). */
    val ALL: List<String> = listOf(
        // Analgésicos / antiinflamatorios
        "Acetaminofén", "Ibuprofeno", "Naproxeno", "Diclofenaco", "Aspirina",
        "Ácido acetilsalicílico", "Dipirona", "Tramadol", "Ketorolaco",
        "Celecoxib", "Meloxicam",
        // Presión arterial / corazón
        "Losartán", "Valsartán", "Telmisartán", "Candesartán", "Irbesartán",
        "Enalapril", "Lisinopril", "Captopril", "Amlodipino", "Nifedipino",
        "Hidroclorotiazida", "Furosemida", "Espironolactona", "Metoprolol",
        "Carvedilol", "Atenolol", "Bisoprolol", "Nebivolol", "Propranolol",
        "Verapamilo", "Diltiazem", "Clonidina",
        // Colesterol
        "Atorvastatina", "Rosuvastatina", "Simvastatina", "Pravastatina",
        "Lovastatina", "Ezetimiba", "Gemfibrozilo", "Fenofibrato",
        // Diabetes
        "Metformina", "Glibenclamida", "Glimepirida", "Gliclazida",
        "Sitagliptina", "Linagliptina", "Empagliflozina", "Dapagliflozina",
        "Pioglitazona", "Insulina", "Insulina glargina", "Insulina NPH",
        // Digestivo
        "Omeprazol", "Esomeprazol", "Pantoprazol", "Lansoprazol", "Ranitidina",
        "Metoclopramida", "Domperidona", "Loperamida", "Hioscina", "Lactulosa",
        "Ondansetrón",
        // Anticoagulantes / antiagregantes
        "Warfarina", "Clopidogrel", "Rivaroxabán", "Apixabán", "Dabigatrán",
        "Enoxaparina",
        // Tiroides
        "Levotiroxina", "Metimazol",
        // Respiratorio / alergia
        "Salbutamol", "Budesonida", "Beclometasona", "Fluticasona",
        "Ipratropio", "Montelukast", "Loratadina", "Cetirizina",
        "Desloratadina", "Fexofenadina", "Bromhexina", "Ambroxol",
        "Acetilcisteína",
        // Antibióticos
        "Amoxicilina", "Amoxicilina + Ácido clavulánico", "Ampicilina",
        "Azitromicina", "Claritromicina", "Cefalexina", "Ciprofloxacino",
        "Levofloxacino", "Doxiciclina", "Clindamicina", "Metronidazol",
        "Nitrofurantoína", "Trimetoprim + Sulfametoxazol",
        // Sistema nervioso / psiquiatría
        "Sertralina", "Fluoxetina", "Escitalopram", "Paroxetina",
        "Amitriptilina", "Clonazepam", "Alprazolam", "Diazepam", "Lorazepam",
        "Quetiapina", "Risperidona", "Levetiracetam", "Carbamazepina",
        "Ácido valproico", "Pregabalina", "Gabapentina", "Fenitoína",
        "Donepezilo", "Memantina", "Levodopa + Carbidopa",
        // Hormonas / corticoides
        "Prednisona", "Prednisolona", "Dexametasona", "Betametasona",
        "Hidrocortisona",
        // Otros frecuentes
        "Alopurinol", "Colchicina", "Tamsulosina", "Finasterida",
        "Sildenafil", "Tadalafil", "Diosmina",
        // Vitaminas / suplementos
        "Calcio", "Vitamina D", "Vitamina B12", "Ácido fólico",
        "Sulfato ferroso", "Magnesio", "Complejo B"
    )

    /** Normaliza a minúsculas sin acentos para comparar de forma robusta. */
    private fun norm(s: String): String =
        Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")

    /**
     * Devuelve hasta [limit] sugerencias para [query]. Prioriza las que
     * empiezan por el texto y luego las que lo contienen. Devuelve vacío si el
     * texto es muy corto o ya coincide exactamente con un nombre (para que el
     * desplegable desaparezca una vez elegido).
     */
    fun suggestions(query: String, limit: Int = 6): List<String> {
        val q = norm(query)
        if (q.length < 2) return emptyList()
        return ALL
            .mapNotNull { name ->
                val n = norm(name)
                when {
                    n == q -> null            // ya coincide: no sugerir
                    n.startsWith(q) -> 0 to name
                    n.contains(q) -> 1 to name
                    else -> null
                }
            }
            .sortedBy { it.first }
            .map { it.second }
            .take(limit)
    }
}
