package com.example.data.reference

import com.example.R
import com.example.domain.model.AemtMedication
import com.example.domain.model.AemtProcedure
import com.example.domain.model.FieldReferenceEntry
import com.example.domain.model.KnotGuide
import com.example.domain.model.ReferenceSection

object FieldReferenceData {

    val aemtMedications: List<AemtMedication> = listOf(
        AemtMedication(
            id = "med_epi_cardiac",
            subGroup = "Resuscitation & Shock",
            name = "Epinephrine 1:10,000 (0.1 mg/mL)",
            drugClass = "Vasopressor",
            adultDose = "1 mg (10 mL) IV/IO q3–5 min",
            pediatricDoseLabel = "0.01 mg/kg (0.1 mL/kg) IV/IO q3–5m (max 1 mg)",
            weightBasedMgPerKg = 0.01,
            weightBasedMaxMg = 1.0,
            routes = "IV / IO + 20 mL NS flush",
            indications = "VF, pVT, Asystole, PEA arrest",
            contraindications = "None in cardiac arrest",
            criticalNotes = "Prioritize CPR & defibrillation before/between doses."
        ),
        AemtMedication(
            id = "med_crystalloid",
            subGroup = "Resuscitation & Shock",
            name = "Normal Saline / Lactated Ringer's",
            drugClass = "Isotonic Crystalloid",
            adultDose = "500–1,000 mL bolus (Trauma SBP 80–90; TBI SBP ≥110)",
            pediatricDoseLabel = "20 mL/kg IV/IO bolus; reassess (max 60 mL/kg)",
            weightBasedMgPerKg = 20.0,
            weightBasedMaxMg = 1000.0,
            weightBasedUnit = "mL",
            routes = "IV / IO",
            indications = "Hypovolemic/septic shock, crush hyperK+ (use NS), DKA",
            contraindications = "Pulmonary edema / fluid overload",
            criticalNotes = "Warm fluids in cold SAR; avoid over-diluting uncontrolled bleed."
        ),
        AemtMedication(
            id = "med_txa",
            subGroup = "Resuscitation & Shock",
            name = "Tranexamic Acid (TXA)",
            drugClass = "Antifibrinolytic",
            adultDose = "1,000 mg in 100 mL NS IV/IO over 10 min (<3h from injury)",
            pediatricDoseLabel = "15 mg/kg IV/IO over 10 min (max 1,000 mg)",
            weightBasedMgPerKg = 15.0,
            weightBasedMaxMg = 1000.0,
            routes = "IV / IO slow drip (10 min)",
            indications = "Hemorrhagic shock (SBP <90 or HR >110) within 3h",
            contraindications = ">3h post-injury, active clot, isolated SAH",
            criticalNotes = "Never rapid IV push (causes hypotension)."
        ),
        AemtMedication(
            id = "med_epi_anaphylaxis",
            subGroup = "Airway & Anaphylaxis",
            name = "Epinephrine 1:1,000 (1 mg/mL)",
            drugClass = "Alpha/Beta Agonist",
            adultDose = "0.3–0.5 mg IM lateral thigh q5–15m PRN",
            pediatricDoseLabel = "0.01 mg/kg IM lateral thigh (max 0.3 mg)",
            weightBasedMgPerKg = 0.01,
            weightBasedMaxMg = 0.3,
            routes = "IM (vastus lateralis) / Neb (croup)",
            indications = "Anaphylaxis, refractory severe asthma",
            contraindications = "None in life-threatening anaphylaxis",
            criticalNotes = "NEVER give 1:1,000 IV push."
        ),
        AemtMedication(
            id = "med_albuterol",
            subGroup = "Airway & Anaphylaxis",
            name = "Albuterol + Ipratropium (DuoNeb)",
            drugClass = "Bronchodilator",
            adultDose = "Albuterol 2.5–5 mg + Ipratropium 0.5 mg neb @ 6–8 LPM",
            pediatricDoseLabel = "Albuterol 2.5 mg neb (1.25–2.5 mg <20 kg)",
            routes = "Nebulizer / Inline CPAP",
            indications = "Asthma, COPD, smoke/chemical bronchospasm",
            contraindications = "Severe tachyarrhythmia (caution)",
            criticalNotes = "Inspect soot/stridor in fire victims for early airway swelling."
        ),
        AemtMedication(
            id = "med_diphenhydramine",
            subGroup = "Airway & Anaphylaxis",
            name = "Diphenhydramine (Benadryl)",
            drugClass = "H1 Antihistamine",
            adultDose = "25–50 mg IV / IO / IM / PO",
            pediatricDoseLabel = "1 mg/kg IV / IM / PO (max 50 mg)",
            weightBasedMgPerKg = 1.0,
            weightBasedMaxMg = 50.0,
            routes = "IV / IO / IM / PO",
            indications = "Urticaria, anaphylaxis adjunct, acute dystonia",
            contraindications = "Isolated acute asthma, neonates",
            criticalNotes = "Adjunct only — NEVER delay Epi in anaphylaxis."
        ),
        AemtMedication(
            id = "med_oxygen",
            subGroup = "Airway & Anaphylaxis",
            name = "Medical Oxygen (O2)",
            drugClass = "Medical Gas",
            adultDose = "SpO2 94–99% (COPD 88–92%); 15 LPM NRB for CO/Cyanide/Shock",
            pediatricDoseLabel = "SpO2 94–99%; 10–15 LPM NRB severe distress",
            routes = "NC 1–6 LPM | NRB 10–15 LPM | BVM 15 LPM",
            indications = "Hypoxemia, smoke/CO/CN, shock, dive decompression",
            contraindications = "Paraquat toxicity (relative)",
            criticalNotes = "SpO2 reads falsely normal in CO poisoning — give 15 LPM NRB."
        ),
        AemtMedication(
            id = "med_aspirin",
            subGroup = "Cardiac & Metabolic",
            name = "Aspirin (ASA)",
            drugClass = "Antiplatelet",
            adultDose = "162–324 mg PO chewed (2–4 × 81 mg tabs)",
            pediatricDoseLabel = "Avoid in pediatrics (Reye risk)",
            routes = "PO (chewed)",
            indications = "Suspected ACS / ischemic chest pain",
            contraindications = "Active GI bleed, ASA anaphylaxis, hemorrhagic stroke",
            criticalNotes = "Use non-enteric chewable tablets for rapid absorption."
        ),
        AemtMedication(
            id = "med_nitro",
            subGroup = "Cardiac & Metabolic",
            name = "Nitroglycerin",
            drugClass = "Vasodilator",
            adultDose = "0.4 mg SL q5m × 3 max (if SBP >100 mmHg)",
            pediatricDoseLabel = "Not routine in prehospital peds",
            routes = "Sublingual (tab/spray)",
            indications = "ACS chest pain, cardiogenic pulmonary edema",
            contraindications = "SBP <100, PDE-5 meds (24–48h), RV/inferior MI w/ low BP",
            criticalNotes = "Check BP before EVERY dose; establish IV first if inferior MI."
        ),
        AemtMedication(
            id = "med_dextrose",
            subGroup = "Cardiac & Metabolic",
            name = "Dextrose 10% (D10W) / D50W",
            drugClass = "Hypertonic Glucose",
            adultDose = "D10W 100–250 mL IV/IO over 5–10m (or D50W 12.5–25 g)",
            pediatricDoseLabel = "D10W 2–5 mL/kg IV/IO (200–500 mg/kg)",
            weightBasedMgPerKg = 500.0,
            weightBasedMaxMg = 25000.0,
            weightBasedUnit = "mg (= 5 mL/kg D10W)",
            routes = "IV / IO (confirm patency)",
            indications = "BGL <60 mg/dL symptomatic / AMS w/ low BGL",
            contraindications = "ICH unless hypoglycemic",
            criticalNotes = "D10W cuts vein necrosis & rebound spike; recheck BGL in 5–10m."
        ),
        AemtMedication(
            id = "med_glucagon",
            subGroup = "Cardiac & Metabolic",
            name = "Glucagon",
            drugClass = "Glycogenolytic Hormone",
            adultDose = "1 mg IM / IN (when no IV/IO access)",
            pediatricDoseLabel = "<20 kg: 0.5 mg IM | ≥20 kg: 1 mg IM",
            weightBasedMgPerKg = 0.03,
            weightBasedMaxMg = 1.0,
            routes = "IM / SC / IN",
            indications = "Hypoglycemia without IV/IO; beta-blocker OD (higher dose)",
            contraindications = "Pheochromocytoma",
            criticalNotes = "Needs liver glycogen — fails in starvation or chronic alcoholism."
        ),
        AemtMedication(
            id = "med_naloxone",
            subGroup = "Overdose & Tox",
            name = "Naloxone (Narcan)",
            drugClass = "Opioid Antagonist",
            adultDose = "0.4–2 mg IV/IO/IM or 2–4 mg IN; titrate to breathing",
            pediatricDoseLabel = "0.1 mg/kg IV/IO/IM/IN (max 2 mg)",
            weightBasedMgPerKg = 0.1,
            weightBasedMaxMg = 2.0,
            routes = "IN / IV / IO / IM",
            indications = "Opioid respiratory depression / apnea",
            contraindications = "Known hypersensitivity",
            criticalNotes = "BVM ventilate FIRST; titrate to ~12 breaths/min (avoid combativeness)."
        ),
        AemtMedication(
            id = "med_duodote",
            subGroup = "Overdose & Tox",
            name = "Atropine + 2-PAM (DuoDote)",
            drugClass = "Nerve Agent Antidote",
            adultDose = "Mild: 1 IM | Severe SLUDGE: 3 IM kits fast",
            pediatricDoseLabel = "Atropine 0.05 mg/kg (min 0.1 mg) + 2-PAM 15–25 mg/kg",
            weightBasedMgPerKg = 0.05,
            weightBasedMaxMg = 2.1,
            weightBasedUnit = "mg Atropine",
            routes = "IM (lateral thigh) / IV",
            indications = "Organophosphate / nerve agent crisis (SLUDGE + pinpoint pupils)",
            contraindications = "None in cholinergic crisis",
            criticalNotes = "PPE + Decon first; repeat Atropine until lung secretions dry."
        ),
        AemtMedication(
            id = "med_ondansetron",
            subGroup = "Overdose & Tox",
            name = "Ondansetron (Zofran)",
            drugClass = "Antiemetic (5-HT3)",
            adultDose = "4 mg slow IV/IO (30s–2m) or 4 mg ODT",
            pediatricDoseLabel = "0.1 mg/kg IV/ODT (max 4 mg)",
            weightBasedMgPerKg = 0.1,
            weightBasedMaxMg = 4.0,
            routes = "IV / IO / IM / ODT",
            indications = "Nausea, vomiting, SAR litter motion sickness",
            contraindications = "Long QT syndrome, apomorphine",
            criticalNotes = "Protects airway in immobilized / litter patients."
        )
    )

    val aemtProcedures: List<AemtProcedure> = listOf(
        AemtProcedure(
            id = "proc_airway",
            subGroup = "Airway & Breathing",
            title = "Supraglottic Airway (i-gel / King)",
            category = "Airway",
            indications = "Unresponsive, no gag reflex, BVM inadequate or arrest",
            equipment = listOf("SGA #3/#4/#5", "Lube", "BVM + 15L O2", "EtCO2", "Suction"),
            steps = listOf(
                "PRE-OX: 100% O2 via BVM + OPA/NPA (jaw-thrust if trauma).",
                "SUCTION: Clear airway; lubricate back/sides of SGA.",
                "INSERT: Pull jaw forward; glide along hard palate to tooth mark.",
                "CONFIRM: Attach EtCO2 (goal 35–45 mmHg) + bilateral chest rise; 10 breaths/min."
            ),
            criticalWarnings = "EtCO2 drops? Check DOPE: Dislodgement, Obstruction, Pneumothorax, Equipment.",
            imageResId = R.drawable.img_aemt_airway_decompression_1797365052830
        ),
        AemtProcedure(
            id = "proc_needle_decompression",
            subGroup = "Airway & Breathing",
            title = "Needle Chest Decompression",
            category = "Thoracic Trauma",
            indications = "Severe dyspnea + absent breath sounds + shock (or traumatic PEA)",
            equipment = listOf("14G/10G × 3.25 in (8 cm) catheter", "Antiseptic prep", "Tape"),
            steps = listOf(
                "SITE: 4th/5th ICS Anterior Axillary Line (preferred) OR 2nd ICS Midclavicular.",
                "PREP: Swipe site with antiseptic.",
                "INSERT: 90° JUST ABOVE superior rib border (avoids vessels under rib above).",
                "ADVANCE: Stop at air rush/'pop'; thread catheter, pull needle, secure open."
            ),
            criticalWarnings = "Must use ≥3.25 in (8 cm) catheter in adults. Never insert medial to nipple line.",
            imageResId = R.drawable.img_aemt_airway_decompression_1797365052830
        ),
        AemtProcedure(
            id = "proc_io_access",
            subGroup = "Vascular & Trauma",
            title = "Intraosseous (IO) Access",
            category = "Vascular",
            indications = "Arrest or shock needing meds/fluid if IV fails (>2 tries / >90s)",
            equipment = listOf("IO driver + needle (15mm/25mm/45mm)", "Chlorhexidine", "10 mL NS flush"),
            steps = listOf(
                "SITE: Proximal Tibia (2 cm distal & 1–2 cm medial to tuberosity) OR Proximal Humerus.",
                "DEPTH: Push 90° through skin to bone — verify black depth line still visible.",
                "DRILL: Steady gentle pressure until 'pop'; unscrew & remove stylet.",
                "FLUSH: Aspirate marrow, brisk 10 mL NS flush (20–40 mg Lidocaine IO if awake)."
            ),
            criticalWarnings = "NO IO in fractured bone, <48h prior IO same bone, or prosthetic joint.",
            imageResId = R.drawable.img_aemt_hemorrhage_io_1797365053320
        ),
        AemtProcedure(
            id = "proc_hemorrhage",
            subGroup = "Vascular & Trauma",
            title = "Massive Bleed (MARCH / Tourniquet)",
            category = "Trauma",
            indications = "Arterial spurting, pooling blood, limb amputation",
            equipment = listOf("CAT / SOFTT-W Tourniquet", "Hemostatic gauze", "Marker"),
            steps = listOf(
                "LIMB TQ: Place HIGH & TIGHT (2–3 in above wound, never over joint).",
                "TIGHTEN: Pull strap slack tight BEFORE turning windlass until bleeding + pulse stop.",
                "BACKUP: If still bleeding, place 2nd TQ directly proximal to 1st (mark TIME).",
                "JUNCTIONAL: Pack groin/axilla/neck deep onto vessel; hold firm pressure ≥3 min."
            ),
            criticalWarnings = "NEVER loosen a placed tourniquet in the field or place over joints/pockets.",
            imageResId = R.drawable.img_aemt_hemorrhage_io_1797365053320
        ),
        AemtProcedure(
            id = "proc_burn_parkland",
            subGroup = "Burns & Neuro",
            title = "Burn TBSA & Parkland Fluid Rate",
            category = "Burns",
            indications = "2nd° / 3rd° thermal or electrical burns >10–15% TBSA",
            equipment = listOf("Dry sterile burn sheet", "Warmed LR", "Airway kit"),
            steps = listOf(
                "RULE OF NINES: Head 9% | Arm 9% ea | Front 18% | Back 18% | Leg 18% ea | Palm = 1%.",
                "FORMULA (24h): 2 mL (thermal) or 4 mL (electrical) × kg × %TBSA.",
                "FIRST 8 HRS: Give HALF of 24h total over first 8h from burn time.",
                "EXAMPLE: 80 kg × 30% × 2 mL = 4,800 mL/24h -> 2,400 mL in 8h = 300 mL/hr."
            ),
            criticalWarnings = "NO wet/ice dressings on large burns (hypothermia). Watch for soot/hoarseness."
        ),
        AemtProcedure(
            id = "proc_gcs_neuro",
            subGroup = "Burns & Neuro",
            title = "GCS Score & Neuro Screen",
            category = "Neuro",
            indications = "Head injury, altered mental status, stroke, SAR trending",
            equipment = listOf("Penlight", "Glucometer", "Stroke card"),
            steps = listOf(
                "EYES (1–4): 4 Spont | 3 Speech | 2 Pain | 1 None.",
                "VERBAL (1–5): 5 Oriented | 4 Confused | 3 Words | 2 Sounds | 1 None.",
                "MOTOR (1–6): 6 Obeys | 5 Localizes | 4 Withdraws | 3 Flexion | 2 Extends | 1 None.",
                "CUTOFF: Total 3–15; GCS ≤8 = airway risk. Always check Pupils + BGL."
            ),
            criticalWarnings = "Check fingerstick BGL & SpO2 before blaming AMS on head trauma/stroke."
        )
    )

    val knots: List<KnotGuide> = listOf(
        KnotGuide(
            id = "knot_fig8_follow",
            subGroup = "Anchor Loops",
            name = "Figure-Eight Follow-Through",
            role = "Primary Tie-In Loop",
            strengthRetention = "~75–80% MBS",
            primaryUses = "Harness tie-in; closed anchor loop around trees/columns.",
            tieSteps = listOf(
                "Tie single Figure-Eight ~1.2 m (arm span) from rope end.",
                "Pass working tail through harness tie-in or around anchor.",
                "Retrace tail strictly parallel back through Figure-Eight.",
                "Dress flat (5 parallel pairs), leave ≥15 cm (6 in) tail."
            ),
            safetyCheck = "Verify 5 parallel double-strands & zero crossovers before loading.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_fig8_bight",
            subGroup = "Anchor Loops",
            name = "Figure-Eight on a Bight",
            role = "Terminal / Midline Loop",
            strengthRetention = "~75–80% MBS",
            primaryUses = "Clip-in anchor loop for main/belay lines and litter bridles.",
            tieSteps = listOf(
                "Make a 20–30 cm U-bight in doubled rope.",
                "Treat doubled strand as one: wrap bight over, behind, and down through eye.",
                "Dress strands side-by-side and pull all 4 legs tight."
            ),
            safetyCheck = "After heavy load, 'break the back' of the collar to untie.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_bowline",
            subGroup = "Anchor Loops",
            name = "Bowline (+ Yosemite Lock)",
            role = "Non-Jamming Loop",
            strengthRetention = "~70–75% MBS",
            primaryUses = "Wrap-around anchors or tie-ins needing easy untying after heavy tension.",
            tieSteps = listOf(
                "Form overhand eye; pass tail UP through eye ('rabbit out').",
                "Wrap tail BEHIND standing line ('around tree') & DOWN back into eye.",
                "Pull standing line + loop collar tight.",
                "LOCK: Add Double Overhand stopper or Yosemite tail tuck."
            ),
            safetyCheck = "NEVER run unbacked in SAR — cyclic slack can capsize unstopped Bowline.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_alpine",
            subGroup = "Anchor Loops",
            name = "Alpine Butterfly Loop",
            role = "Multidirectional Midline Loop",
            strengthRetention = "~70–75% MBS",
            primaryUses = "Clip load mid-rope in any direction or isolate damaged rope section.",
            tieSteps = listOf(
                "Wrap rope 3 times around open palm (center coil slightly bigger).",
                "Pull outside-left wrap over center, then tuck it under BOTH remaining wraps.",
                "Pull top loop and both standing ends evenly to set."
            ),
            safetyCheck = "Symmetrical butterfly collar; can be loaded from either main line or loop.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_clove",
            subGroup = "Hitches & Friction",
            name = "Clove Hitch",
            role = "Adjustable Post/Biner Hitch",
            strengthRetention = "~75% MBS",
            primaryUses = "Fast adjustable personal tether or litter bridle leveling on locking carabiner.",
            tieSteps = listOf(
                "Make two identical overhand loops.",
                "Slide 2nd loop BEHIND 1st loop (do not flip).",
                "Clip both into locking HMS carabiner and cinch tight."
            ),
            safetyCheck = "Locking carabiner only; back up if holding solo life load.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_prusik",
            subGroup = "Hitches & Friction",
            name = "Tandem Prusik (3-Wrap)",
            role = "Progress Capture / Belay",
            strengthRetention = "Friction slip ~4–6 kN before cord break",
            primaryUses = "3:1 Z-rig ratchet cam, ascending fixed line, tandem belay.",
            tieSteps = listOf(
                "Use 6–8 mm closed loop (for 11 mm NFPA rope) via Double Fisherman's.",
                "Pass loop over main line and wrap knotted tail through bight 3 full turns (6 coils).",
                "Align 6 coils flat side-by-side without overlapping; keep knot clear of host rope."
            ),
            safetyCheck = "Cord must be 60–75% of main rope diameter to grip reliably when wet/icy.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_munter",
            subGroup = "Hitches & Friction",
            name = "Munter Hitch (HMS)",
            role = "Emergency Lower / Belay",
            strengthRetention = "~250–300 lbf hand-control",
            primaryUses = "Heavy rescue lowering or belay with 1 HMS pear carabiner (no tube device needed).",
            tieSteps = listOf(
                "Twist rope once and fold alongside itself through large pear locking carabiner.",
                "Keep brake strand on the SPINE side away from carabiner gate."
            ),
            safetyCheck = "Always keep brake hand parallel to load strand; watch for gate rub.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        KnotGuide(
            id = "knot_double_fisherman",
            subGroup = "Bends & Webbing",
            name = "Double Fisherman's & Water Knot",
            role = "Rope Join & Webbing Bend",
            strengthRetention = "~75–80% MBS (DF) / ~70% (Webbing)",
            primaryUses = "DF joins equal ropes / Prusik loops; Water Knot joins 1-inch tubular webbing.",
            tieSteps = listOf(
                "DOUBLE FISHERMAN: Overlap ends 50 cm -> wrap Tail A twice toward Tail B & tuck back through both coils; repeat opposite side; slide together.",
                "WATER KNOT (Webbing): Tie overhand in End A -> trace End B backward through exact same path; tighten w/ ≥7.5 cm (3 in) tails."
            ),
            safetyCheck = "Never use Square Knot for rescue. Inspect Water Knot tails before EVERY load.",
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        )
    )

    val fireHazmatEntries: List<FieldReferenceEntry> = listOf(
        FieldReferenceEntry(
            id = "fire_lces",
            section = ReferenceSection.FIRE_HAZMAT,
            subGroup = "Wildland & WUI",
            categoryTag = "Wildland SOP",
            title = "LCES & Watch-Out Red Flags",
            summary = "Pre-engagement survival checklist before working brush/WUI fire.",
            keyPoints = listOf(
                "L — LOOKOUT: Watches fire head/flanks + all crew continuously.",
                "C — COMMS: Confirmed direct radio + relay before moving in.",
                "E — ESCAPE: Minimum 2 pre-walked routes (NEVER uphill ahead of fire).",
                "S — SAFETY ZONE: Black/bare area ≥ 4× flame height radius (no shelter needed).",
                "RED FLAGS: Unburned fuel below you • Slope + wind alignment • Afternoon thermal shift • Spot fires across line."
            ),
            warningNote = "RH <25% + Gusts >30 km/h = extreme spotting & crown-fire runs."
        ),
        FieldReferenceEntry(
            id = "fire_mayday",
            section = ReferenceSection.FIRE_HAZMAT,
            subGroup = "Structure & Command",
            categoryTag = "Firefighter Survival",
            title = "MAYDAY (LUNAR) & Collapse Clues",
            summary = "Immediate self-rescue radio format and structural failure signs.",
            keyPoints = listOf(
                "TRANSMIT: 'MAYDAY × 3' -> switch/hold channel, trigger PASS alarm once acknowledged.",
                "L — LOCATION: Floor, quadrant (A/B/C/D), nearest landmark.",
                "U — UNIT: Engine/Truck & crew ID.",
                "N — NAME: Your name & rank.",
                "A — ASSIGNMENT: Search, hoseline, roof vent + exact trouble (trapped/low air/lost).",
                "R — RESOURCES & AIR: Remaining PSI + tools needed.",
                "COLLAPSE SIGNS: Bowing/cracking masonry • Sagging truss roof • Heavy smoke pushing from mortar joints • Sudden silence/water pooling."
            ),
            warningNote = "NEVER remove SCBA facepiece in smoke; follow hoseline OUT (couplings: male=to nozzle, female=to pump)."
        ),
        FieldReferenceEntry(
            id = "fire_tactics",
            section = ReferenceSection.FIRE_HAZMAT,
            subGroup = "Structure & Command",
            categoryTag = "Tactical Priorities",
            title = "RECEO-VS & Smoke Reading",
            summary = "Structure fire action order + Volume-Velocity-Density-Color cues.",
            keyPoints = listOf(
                "ORDER: Rescue -> Exposures -> Confinement -> Extinguishment -> Overhaul (Ventilation + Salvage throughout).",
                "BLACKOUT / ROLLOVER SIGN: Turbulent, thick, pressurized dark smoke pushing from eaves/floors = flashover imminent (<60s).",
                "BACKDRAFT SIGN: Sealed building, stained glass, puffing smoke pulses at cracks, little/no visible flame -> vent HIGH before entry."
            )
        ),
        FieldReferenceEntry(
            id = "fire_hydraulics",
            section = ReferenceSection.FIRE_HAZMAT,
            subGroup = "Pump & Hydraulics",
            categoryTag = "Apparatus Cheatsheet",
            title = "Pump PDP, Friction Loss & Hydrants",
            summary = "Quick engine pressure math & NFPA 291 hydrant GPM bands.",
            keyPoints = listOf(
                "PUMP PRESSURE: PDP = NP + FL + Elevation (±5 psi per 10 ft / floor) + Appliance (10–25 psi).",
                "NOZZLE (NP): Smooth bore handline 50 psi (master 80 psi) | Fog 100 psi (low-p 75/50 psi).",
                "FRICTION LOSS: FL = C × (Q/100)² × (L/100)  [C values: 1¾\" = 15.5 | 2½\" = 2 | 5\" LDH = 0.08].",
                "RULE OF THUMB (1¾\" @ 150 GPM): ~35 psi FL per 100 ft -> 200 ft fog = ~170 psi PDP.",
                "HYDRANT TOPS (NFPA 291): Blue ≥1,500 GPM | Green 1,000–1,499 | Orange 500–999 | Red <500 GPM."
            ),
            warningNote = "Monitor intake gauge: keep residual hydrant pressure ≥20 psi to prevent collapsing mains."
        ),
        FieldReferenceEntry(
            id = "fire_hazmat_erg",
            section = ReferenceSection.FIRE_HAZMAT,
            subGroup = "HazMat & CBRN",
            categoryTag = "ERG / Decon",
            title = "HazMat Isolation & Toxidromes",
            summary = "Initial upwind standoff, decon order, and chemical toxidrome cues.",
            keyPoints = listOf(
                "STAGING: Approach UPWIND & UPHILL; Rule of Thumb = hold thumb up — if incident isn't covered, you're too close.",
                "ERG STICKS: Unknown HazMat initial standoff ≥330 ft (100 m); BLEVE/LPG railcar ≥0.5–1 mile (800–1,600 m).",
                "DECON ORDER: Strip outer clothing (removes ~80% contamination) -> brush dry powders -> copious water flush.",
                "CHOLINERGIC (Nerve/OP): SLUDGE + pinpoint pupils + fasciculations -> DuoDote IM.",
                "CYANIDE (Smoke/Industrial): Severe AMS/arrest + lactic acidosis + normal SpO2 -> Hydroxocobalamin + 15L O2."
            ),
            warningNote = "NEVER enter Hot Zone without SCBA + chemical suit rated for placard class."
        )
    )

    val sarOpsEntries: List<FieldReferenceEntry> = listOf(
        FieldReferenceEntry(
            id = "sar_zrig",
            section = ReferenceSection.SAR_KNOTS,
            subGroup = "Rigging & Anchors",
            categoryTag = "Rope Rescue",
            title = "3:1 Z-Rig & SERENE Anchors",
            summary = "Mechanical advantage haul setup and bombproof anchor checklist.",
            keyPoints = listOf(
                "SERENE: Solid • Equalized • Redundant • Efficient • No Extension.",
                "ANCHOR ANGLE: Keep V-angle ≤60° (90° = 71% leg force; 120° = 100% per leg!).",
                "3:1 Z-RIG: Main line -> Anchored Progress-Capture Pulley (Tandem Prusik + pulley) -> Traveling Prusik & Pulley on load line -> Haul back toward anchor.",
                "EDGE PROTECTION: Pad every 90° rock/concrete lip; run dedicated Belay line (10:1 safety factor)."
            ),
            imageResId = R.drawable.img_sar_knots_rigging_1797365178118
        ),
        FieldReferenceEntry(
            id = "sar_search",
            section = ReferenceSection.SAR_KNOTS,
            subGroup = "Search & Air Signals",
            categoryTag = "Search Tactics",
            title = "SAR Containment, Hasty & Grid",
            summary = "Incident search sequence from PLS/LKP protection to grid POD.",
            keyPoints = listOf(
                "PLS / LKP: Flag & tape off Point Last Seen / Last Known Point (preserve tracks/scent).",
                "1. CONTAIN: Block trailheads, saddles, drainages out to Theoretical Travel Radius.",
                "2. HASTY: Fast 2–3 person teams sweep trails, ridges, water, attracting features.",
                "3. GRID LINE: Space searchers by visual reach (5–15 m in brush); look back frequently to lift POD."
            )
        ),
        FieldReferenceEntry(
            id = "sar_signals",
            section = ReferenceSection.SAR_KNOTS,
            subGroup = "Search & Air Signals",
            categoryTag = "Aviation Comms",
            title = "Ground-to-Air & Distress Signals",
            summary = "Standard aerial rescue symbols & Universal Rule of Three.",
            keyPoints = listOf(
                "V (≥10 ft high-contrast): Require Assistance.",
                "X: Require MEDICAL Assistance (Priority).",
                "N = No / Negative   |   Y = Yes / Affirmative   |   → = Proceeding this way.",
                "RULE OF THREE: 3 whistle blasts • 3 triangle fires • 3 mirror flashes • 3 pings = Distress."
            )
        )
    )

    val survivalEntries: List<FieldReferenceEntry> = listOf(
        FieldReferenceEntry(
            id = "surv_water_find",
            section = ReferenceSection.SURVIVAL,
            subGroup = "Water: Find & Purify",
            categoryTag = "Water Sourcing",
            title = "Locating Subsurface & Dew Water",
            summary = "Where terrain traps moisture + zero-stream collection setups.",
            keyPoints = listOf(
                "TERRAIN: Follow valleys downhill; watch for willow, cottonwood, cattail, sycamore.",
                "DRY STREAMBED: Dig on OUTSIDE bends where current scours deepest; let water seep.",
                "SOLAR STILL: 1 m pit + catch cup in center + crushed green leaves + clear plastic sealed at edges + center pebble over cup.",
                "TRANSPIRATION: Seal clear bag over sunlit non-toxic leafy branch (avoid milky sap)."
            ),
            imageResId = R.drawable.img_survival_nav_water_1797365053998
        ),
        FieldReferenceEntry(
            id = "surv_water_purify",
            section = ReferenceSection.SURVIVAL,
            subGroup = "Water: Find & Purify",
            categoryTag = "Purification Chart",
            title = "Boil Time & Bleach Drop Dosing",
            summary = "Exact field disinfection metrics for clear and turbid water.",
            keyPoints = listOf(
                "PRE-FILTER: Strain mud/silt through bandana or gravel -> sand -> hardwood charcoal bottle.",
                "BOIL (BEST): Full rolling boil 1 min (3 min above 6,500 ft / 2,000 m).",
                "BLEACH (5–6% UNSCENTED): Clear = 2 drops/L (8 drops/gal) | Cloudy = 4 drops/L (16 drops/gal) -> wait 30 min.",
                "NEVER DRINK: Urine, seawater, or antifreeze."
            ),
            warningNote = "Bleach kills bacteria/viruses, NOT Cryptosporidium cysts — boil or ≤1 µm filter when possible."
        ),
        FieldReferenceEntry(
            id = "surv_navigation",
            section = ReferenceSection.SURVIVAL,
            subGroup = "Signal-Free Navigation",
            categoryTag = "Dead Reckoning",
            title = "Shadow-Stick, Watch, Polaris & Contours",
            summary = "Find true cardinal bearings and terrain slope with zero electronics.",
            keyPoints = listOf(
                "SHADOW STICK: 1 m upright stick -> mark shadow tip (#1) -> wait 20–30 min -> mark tip (#2). Line #1 -> #2 ALWAYS points EAST.",
                "WATCH (N. HEMISPHERE): Point hour hand at Sun -> halfway between hour hand & 12 points SOUTH.",
                "POLARIS: Big Dipper outer cup stars (Dubhe–Merak) extended 5× = True North (±1°).",
                "TOPO CONTOURS: Tight lines = cliff | V pointing UPHILL = creek/draw | U pointing DOWNHILL = ridge/spur."
            ),
            imageResId = R.drawable.img_survival_nav_water_1797365053998
        ),
        FieldReferenceEntry(
            id = "surv_plants_edible",
            section = ReferenceSection.SURVIVAL,
            subGroup = "Wild Plants & Hazards",
            categoryTag = "Safe Staples",
            title = "4 Reliable Wild Survival Edibles",
            summary = "High-yield temperate plants with clear positive ID traits.",
            keyPoints = listOf(
                "DANDELION: Deeply toothed basal rosette + single hollow stem + milky sap + yellow flower -> all parts edible.",
                "CATTAIL: Flat sword leaves + brown cigar spike -> young shoots, pollen, peeled starchy roots.",
                "BROADLEAF PLANTAIN: Basal oval leaves w/ 5–7 parallel stringy veins -> young greens + poultice.",
                "PINE: Needles in bundles of 2–5 -> steep chopped needles (Vit C tea) + white inner cambium bark."
            ),
            imageResId = R.drawable.img_survival_edible_plants_1797365053142
        ),
        FieldReferenceEntry(
            id = "surv_plants_toxic",
            section = ReferenceSection.SURVIVAL,
            subGroup = "Wild Plants & Hazards",
            categoryTag = "Deadly Lookalikes",
            title = "Lethal Plants & 24h Edibility Test",
            summary = "Immediate 'do-not-touch' botanical red flags + field test order.",
            keyPoints = listOf(
                "DEADLY: Water/Poison Hemlock (white umbrella flowers, purple-spotted hollow hairless stem) • White Death Cap mushrooms • Foxglove.",
                "RED FLAGS: Milky sap (except dandelion) • Umbrella/parsley flowers • White/yellow berries • 3 glossy leaves • Almond odor.",
                "EDIBILITY TEST (1 part, NEVER mushrooms): 1) Wrist rub 15m -> 2) Lip touch 15m -> 3) Tongue 15m -> 4) Chew & spit 15m -> 5) Swallow pinch, wait 8h."
            ),
            warningNote = "NEVER test mushrooms — deadly amatoxins cause irreversible liver failure 12–24h later.",
            imageResId = R.drawable.img_survival_edible_plants_1797365053142
        ),
        FieldReferenceEntry(
            id = "surv_shelter_fire",
            section = ReferenceSection.SURVIVAL,
            subGroup = "Shelter & Cold Survival",
            categoryTag = "Thermoregulation",
            title = "Rule of 3s, Bed Insulation & Fire",
            summary = "Hypothermia prevention priorities and cold-ground barrier rules.",
            keyPoints = listOf(
                "RULE OF 3s: 3m air/bleed • 3h severe exposure • 3d water • 3w food.",
                "GROUND FIRST: Build 15–20 cm (6–8 in) compressed dry leaf/bough mattress BEFORE roof (ground steals heat 25× faster).",
                "DEBRIS HUT: Keep interior tight to body size + pile 60–90 cm (2–3 ft) dry leaves outside.",
                "FIRE 3× RULE: Gather 3× more tinder (birch/fatwood/dry grass) & pencil kindling before lighting."
            )
        )
    )
}
