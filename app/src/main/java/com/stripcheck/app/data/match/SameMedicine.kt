package com.stripcheck.app.data.match

import java.util.Locale

/** One [ingredients] text, such as "paracetamol", that is inside every medicine in [names]. */
data class Repeat(val ingredients: String, val names: List<String>)

/**
 * Finds a medicine that one person has twice under two names, such as two brands of paracetamol. It reads the printed
 * names only, and stays silent when a name does not say what is inside. Whether both are meant is for the doctor to say.
 */
object SameMedicine {
    /** [medicines] are pairs of what the family calls it and its full printed name. Two strips of the same name do not count. */
    fun find(medicines: List<Pair<String, String>>): List<Repeat> {
        val names = medicines.distinctBy { (label, _) -> label.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit) }
        return names.flatMap { (label, full) -> ingredients(full).map { it to label } }
            .groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }.entries
            .groupBy({ it.value }, { it.key }).map { (labels, shared) -> Repeat(shared.sorted().joinToString(" + "), labels) }
    }

    fun ingredients(name: String): Set<String> =
        name.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).mapNotNullTo(mutableSetOf()) { OTHER_NAMES[it] ?: it.takeIf(KNOWN::contains) }

    // The same ingredient, spelled or called another way on Indian packs.
    private val OTHER_NAMES = mapOf(
        "acetaminophen" to "paracetamol", "amoxycillin" to "amoxicillin", "clavulanate" to "clavulanic acid", "clavulanic" to "clavulanic acid",
        "frusemide" to "furosemide", "thyroxine" to "levothyroxine", "albuterol" to "salbutamol",
        "mecobalamin" to "methylcobalamin", "acetylsalicylic" to "aspirin", "valproate" to "valproic acid", "valproic" to "valproic acid",
        "divalproex" to "valproic acid", "guaifenesin" to "guaiphenesin", "chlorphenamine" to "chlorpheniramine",
    )

    // Ingredients that are common in Indian homes. Only an exact name counts, because many names look alike and are not the same.
    private val KNOWN = """
        paracetamol ibuprofen aceclofenac diclofenac aspirin naproxen nimesulide etoricoxib mefenamic ketorolac piroxicam meloxicam tramadol
        pantoprazole rabeprazole omeprazole esomeprazole lansoprazole ranitidine famotidine domperidone ondansetron metoclopramide sucralfate
        telmisartan losartan olmesartan valsartan amlodipine cilnidipine nifedipine ramipril enalapril lisinopril perindopril atenolol metoprolol
        bisoprolol carvedilol nebivolol propranolol hydrochlorothiazide chlorthalidone furosemide torsemide spironolactone indapamide
        atorvastatin rosuvastatin simvastatin fenofibrate clopidogrel ticagrelor prasugrel warfarin rivaroxaban apixaban dabigatran nicorandil
        isosorbide trimetazidine ivabradine digoxin
        metformin glimepiride gliclazide glipizide glibenclamide sitagliptin vildagliptin teneligliptin linagliptin saxagliptin dapagliflozin
        empagliflozin canagliflozin pioglitazone voglibose acarbose
        levothyroxine carbimazole prednisolone methylprednisolone dexamethasone betamethasone deflazacort hydrocortisone
        montelukast levocetirizine cetirizine fexofenadine loratadine desloratadine bilastine chlorpheniramine ebastine hydroxyzine promethazine
        ambroxol bromhexine guaiphenesin dextromethorphan phenylephrine salbutamol levosalbutamol theophylline doxofylline acebrophylline
        amoxicillin azithromycin cefixime cefpodoxime cefuroxime cephalexin cefadroxil ciprofloxacin levofloxacin ofloxacin norfloxacin
        doxycycline metronidazole ornidazole tinidazole nitrofurantoin linezolid clarithromycin fluconazole itraconazole terbinafine
        albendazole ivermectin acyclovir
        alprazolam clonazepam lorazepam diazepam etizolam zolpidem escitalopram citalopram sertraline fluoxetine paroxetine amitriptyline
        nortriptyline duloxetine venlafaxine mirtazapine olanzapine quetiapine risperidone
        pregabalin gabapentin levetiracetam phenytoin carbamazepine oxcarbazepine lamotrigine topiramate methylcobalamin cholecalciferol
        tamsulosin finasteride dutasteride solifenacin febuxostat allopurinol colchicine methotrexate hydroxychloroquine leflunomide
        thiocolchicoside chlorzoxazone baclofen tizanidine dicyclomine drotaverine hyoscine loperamide racecadotril bisacodyl lactulose
        serratiopeptidase tranexamic betahistine cinnarizine donepezil levodopa
    """.split(Regex("\\s+")).filterTo(mutableSetOf()) { it.isNotEmpty() }
}
