package com.example.domain.model

import androidx.annotation.DrawableRes

enum class ReferenceSection(val label: String, val subtitle: String) {
    MEDICAL_AEMT("AEMT Med & Trauma", "14 Meds w/ kg Calc • 6 Procedures"),
    FIRE_HAZMAT("Fire & HazMat Ops", "LCES • Mayday • Hydraulics • ERG"),
    SAR_KNOTS("SAR & Rope Rescue", "8 Knots • 3:1 Z-Rig • Signals"),
    SURVIVAL("Wilderness Survival", "Water • Nav • Plants • Shelter")
}

data class AemtMedication(
    val id: String,
    val subGroup: String,
    val name: String,
    val drugClass: String,
    val adultDose: String,
    val pediatricDoseLabel: String,
    val weightBasedMgPerKg: Double? = null,
    val weightBasedMaxMg: Double? = null,
    val weightBasedUnit: String = "mg",
    val routes: String,
    val indications: String,
    val contraindications: String,
    val criticalNotes: String
)

data class AemtProcedure(
    val id: String,
    val subGroup: String,
    val title: String,
    val category: String,
    val indications: String,
    val equipment: List<String>,
    val steps: List<String>,
    val criticalWarnings: String,
    @DrawableRes val imageResId: Int? = null
)

data class KnotGuide(
    val id: String,
    val subGroup: String,
    val name: String,
    val role: String,
    val strengthRetention: String,
    val primaryUses: String,
    val tieSteps: List<String>,
    val safetyCheck: String,
    @DrawableRes val imageResId: Int? = null
)

data class FieldReferenceEntry(
    val id: String,
    val section: ReferenceSection,
    val subGroup: String,
    val categoryTag: String,
    val title: String,
    val summary: String,
    val keyPoints: List<String>,
    val warningNote: String? = null,
    @DrawableRes val imageResId: Int? = null
)
