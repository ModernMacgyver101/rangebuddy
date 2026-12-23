package com.hardcode.rangebuddy.models

import kotlinx.serialization.Serializable

@Serializable
enum class DragModel {
    G1,
    G7
}

@Serializable
data class Optic(
    val name: String,
    val reticleType: String,
    val adjustmentValue: Double = 0.25,
    val isMil: Boolean = false
)

@Serializable
data class Ammunition(
    val name: String,
    val caliber: String,
    val muzzleVelocityFps: Double,
    val ballisticCoefficient: Double,
    val weightGrains: Double,
    val notes: String = "",
    val dragModel: DragModel = DragModel.G1,
    val diameterInches: Double = 0.308,
    val lengthInches: Double = 1.24,
    val referenceBarrelInches: Double = 20.0,
    val fpsPerInchDelta: Double = 25.0,
    val maxRangeMeters: Int = 1000
)

@Serializable
data class Platform(
    val name: String,
    val category: String,
    val barrelLengthInches: Double,
    val twistRate: String,
    val twistRateInches: Double = 10.0,
    val isRightHandTwist: Boolean = true,
    val defaultSightHeightInches: Double = 2.0,
    val defaultZeroMeters: Double = 100.0,
    val compatibleCalibers: List<String> = emptyList()
)

@Serializable
data class TrajectoryPoint(
    val rangeMeters: Int,
    val dropCm: Double,
    val dropMOA: Double,
    val dropMil: Double,
    val windDriftCm5Ms: Double,
    val windMOA5Ms: Double,
    val windMil5Ms: Double,
    val velocityMs: Double,
    val velocityFps: Double,
    val energyJoules: Double,
    val timeOfFlightSec: Double,
    val mach: Double
)

@Serializable
data class SavedLoadout(
    val id: String = "default",
    val profileName: String = "Primary Rifle",
    val platformName: String,
    val caliber: String,
    val ammoName: String,
    val opticName: String,
    val zeroRangeMeters: Double = 100.0,
    val sightHeightMm: Double = 66.0, // ~2.6 inches
    val trajectoryTable: List<TrajectoryPoint> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

object DataRepository {
    val optics = listOf(
        Optic("ACOG TA31RCO (4x32)", "Chevron", 0.5, false),
        Optic("XM157 NGSW-FC (1-8x)", "TMR", 0.1, true),
        Optic("SIG Tango6T (1-6x)", "TMR", 0.2, true),
        Optic("Vortex Razor HD Gen III (1-10x)", "TMR", 0.1, true),
        Optic("Vortex Razor HD Gen III (6-36x)", "TMR", 0.1, true),
        Optic("Vortex Viper PST Gen II (MOA)", "EBR-7C (MOA)", 0.25, false),
        Optic("Leupold Mark 4 (M110)", "TMR", 0.5, false),
        Optic("Leupold Mark 5HD (MOA)", "PR2-MOA", 0.25, false),
        Optic("Leupold Mark 5HD (MIL)", "TMR", 0.1, true),
        Optic("Leupold Mark 6 (3-18x)", "TMR", 0.1, true),
        Optic("Nightforce ATACR (MOA)", "MOAR", 0.25, false),
        Optic("Nightforce ATACR (MIL-XT)", "TMR", 0.1, true),
        Optic("Schmidt & Bender PM II (5-25x)", "TMR", 0.1, true),
        Optic("PSO-1 (4x24 SVD/AK)", "Chevron", 0.5, true),
        Optic("EOTech EXPS3 / Aimpoint Red Dot", "Mil-Dot", 0.5, false),
        Optic("Iron Sights / Generic MOA", "MOAR", 0.5, false),
        Optic("Generic Mil-Dot", "Mil-Dot", 0.1, true)
    )

    val ammunitionMap: Map<String, List<Ammunition>> = linkedMapOf(
        "5.56x45mm NATO" to listOf(
            Ammunition("M193 55gr FMJ Ball", "5.56x45mm NATO", 3165.0, 0.243, 55.0, "High-velocity lead-core FMJ. Standard 20\" M16 load.", DragModel.G1, 0.224, 0.750, 20.0, 35.0, 800),
            Ammunition("M855 62gr Green Tip", "5.56x45mm NATO", 3020.0, 0.304, 62.0, "SS109 steel penetrator tip. 1:7–1:9 twist.", DragModel.G1, 0.224, 0.905, 20.0, 35.0, 800),
            Ammunition("M855A1 62gr EPR", "5.56x45mm NATO", 3035.0, 0.301, 62.0, "Lead-free hardened steel penetrator. US Army standard.", DragModel.G1, 0.224, 0.935, 20.0, 35.0, 800),
            Ammunition("Mk 262 Mod 1 77gr OTM", "5.56x45mm NATO", 2750.0, 0.372, 77.0, "Sierra MatchKing OTM. Precision SOCOM/Mk 12 load.", DragModel.G1, 0.224, 0.994, 18.0, 30.0, 900),
            Ammunition("Mk 318 Mod 0 62gr SOST", "5.56x45mm NATO", 2925.0, 0.290, 62.0, "Barrier-blind open-tip reverse-drawn copper base.", DragModel.G1, 0.224, 0.870, 14.5, 32.0, 800),
            Ammunition("M995 52gr Tungsten AP", "5.56x45mm NATO", 3300.0, 0.220, 52.0, "Tungsten carbide armor-piercing core.", DragModel.G1, 0.224, 0.760, 20.0, 35.0, 700),
            Ammunition("Hornady 75gr BTHP Match", "5.56x45mm NATO", 2790.0, 0.395, 75.0, "Heavy match hollow-point boat-tail for precision ARs.", DragModel.G1, 0.224, 0.985, 20.0, 30.0, 900)
        ),
        "6.8x51mm (.277 Fury / NGSW)" to listOf(
            Ammunition("XM1186 135gr GP (Hybrid)", "6.8x51mm (.277 Fury / NGSW)", 3000.0, 0.245, 135.0, "US Army M7/M250 high-pressure 80,000 psi hybrid case.", DragModel.G7, 0.277, 1.29, 13.0, 28.0, 1200),
            Ammunition("SIG 140gr Hybrid Match", "6.8x51mm (.277 Fury / NGSW)", 2950.0, 0.268, 140.0, "High-BC match projectile for 16\" Spear/M7.", DragModel.G7, 0.277, 1.34, 16.0, 28.0, 1200),
            Ammunition("XM1188 135gr Reduced Range", "6.8x51mm (.277 Fury / NGSW)", 2750.0, 0.230, 135.0, "Training brass-case load at reduced pressure.", DragModel.G7, 0.277, 1.25, 13.0, 25.0, 1000)
        ),
        "7.62x39mm" to listOf(
            Ammunition("M43 / 57-N-231 123gr FMJ", "7.62x39mm", 2350.0, 0.275, 123.0, "Classic AK-47 / AKM military ball load.", DragModel.G1, 0.311, 1.05, 16.3, 22.0, 600),
            Ammunition("M67 123gr Brass FMJ", "7.62x39mm", 2395.0, 0.295, 123.0, "Yugoslavian flat-base lead-core ball; rapid yaw.", DragModel.G1, 0.311, 1.04, 16.3, 22.0, 600),
            Ammunition("Hornady 123gr SST", "7.62x39mm", 2350.0, 0.295, 123.0, "Polymer-tipped hunting/precision 7.62x39.", DragModel.G1, 0.311, 1.03, 16.3, 22.0, 600),
            Ammunition("7N23 122gr AP", "7.62x39mm", 2380.0, 0.280, 122.0, "Hardened steel core armor-piercing AK load.", DragModel.G1, 0.311, 1.06, 16.3, 22.0, 600),
            Ammunition("Subsonic 196gr FMJ", "7.62x39mm", 1050.0, 0.380, 196.0, "Suppressed subsonic AK load.", DragModel.G1, 0.311, 1.32, 16.3, 10.0, 300)
        ),
        "5.45x39mm" to listOf(
            Ammunition("7N6 53gr FMJ", "5.45x39mm", 2900.0, 0.329, 53.0, "Classic AK-74 hollow-cavity steel-core ball.", DragModel.G1, 0.221, 1.00, 16.3, 30.0, 800),
            Ammunition("7N10 56gr Enhanced Penetrator", "5.45x39mm", 2885.0, 0.340, 56.0, "Improved hardened steel penetrator.", DragModel.G1, 0.221, 1.02, 16.3, 30.0, 800),
            Ammunition("Hornady 60gr V-MAX", "5.45x39mm", 2810.0, 0.285, 60.0, "Commercial polymer-tip precision load.", DragModel.G1, 0.221, 0.90, 16.3, 30.0, 700)
        ),
        ".300 AAC Blackout" to listOf(
            Ammunition("110gr V-MAX Supersonic", ".300 AAC Blackout", 2375.0, 0.290, 110.0, "High-velocity supersonic defense/hunting load.", DragModel.G1, 0.308, 0.94, 16.0, 25.0, 500),
            Ammunition("125gr OTM Match Supersonic", ".300 AAC Blackout", 2215.0, 0.338, 125.0, "Supersonic match load (ballistically similar to 7.62x39).", DragModel.G1, 0.308, 1.03, 16.0, 25.0, 500),
            Ammunition("208gr A-MAX Subsonic", ".300 AAC Blackout", 1020.0, 0.325, 208.0, "Suppressed heavy subsonic match load (G7 BC).", DragModel.G7, 0.308, 1.54, 9.0, 8.0, 350),
            Ammunition("220gr Sierra MatchKing Subsonic", ".300 AAC Blackout", 1010.0, 0.310, 220.0, "Classic suppressed 220gr SMK subsonic load (G7 BC).", DragModel.G7, 0.308, 1.49, 9.0, 8.0, 350)
        ),
        "7.62x51mm NATO" to listOf(
            Ammunition("M80 147gr FMJ Ball", "7.62x51mm NATO", 2750.0, 0.398, 147.0, "Standard NATO ball for M240/M14/SCAR-H.", DragModel.G1, 0.308, 1.135, 22.0, 25.0, 1000),
            Ammunition("M80A1 130gr EPR", "7.62x51mm NATO", 2900.0, 0.356, 130.0, "Lead-free hardened steel penetrator.", DragModel.G1, 0.308, 1.24, 22.0, 25.0, 1000),
            Ammunition("M118LR 175gr SMK", "7.62x51mm NATO", 2580.0, 0.243, 175.0, "175gr Sierra MatchKing (G7). US Sniper standard.", DragModel.G7, 0.308, 1.24, 20.0, 25.0, 1200),
            Ammunition("Mk 316 Mod 0 175gr Match", "7.62x51mm NATO", 2600.0, 0.243, 175.0, "Federal Gold Medal Match spec for M110/M24/M40.", DragModel.G7, 0.308, 1.24, 20.0, 25.0, 1200),
            Ammunition("M62 142gr Tracer", "7.62x51mm NATO", 2750.0, 0.390, 142.0, "Orange-tip tracer ballistically matched to M80.", DragModel.G1, 0.308, 1.15, 22.0, 25.0, 900),
            Ammunition("M61 150.5gr Steel AP", "7.62x51mm NATO", 2750.0, 0.405, 150.5, "Black-tip hardened steel core AP.", DragModel.G1, 0.308, 1.18, 22.0, 25.0, 1000),
            Ammunition("M993 126.6gr Tungsten AP", "7.62x51mm NATO", 2985.0, 0.370, 126.6, "High-velocity tungsten carbide AP.", DragModel.G1, 0.308, 1.16, 22.0, 25.0, 1000)
        ),
        ".308 Winchester" to listOf(
            Ammunition("168gr Sierra MatchKing BTHP", ".308 Winchester", 2650.0, 0.218, 168.0, "Gold-standard target match load out to 800m (G7).", DragModel.G7, 0.308, 1.215, 24.0, 25.0, 1000),
            Ammunition("175gr Sierra MatchKing BTHP", ".308 Winchester", 2600.0, 0.243, 175.0, "Long-range supersonic past 900m (G7).", DragModel.G7, 0.308, 1.240, 24.0, 25.0, 1200),
            Ammunition("178gr Hornady ELD Match", ".308 Winchester", 2600.0, 0.275, 178.0, "High-BC heat-shield polymer-tip match load (G7).", DragModel.G7, 0.308, 1.380, 24.0, 25.0, 1200),
            Ammunition("150gr FMJ / Soft Point", ".308 Winchester", 2820.0, 0.410, 150.0, "General-purpose hunting & range ammunition.", DragModel.G1, 0.308, 1.100, 24.0, 25.0, 900)
        ),
        "7.62x54mmR" to listOf(
            Ammunition("7N1 151gr Sniper", "7.62x54mmR", 2723.0, 0.435, 151.0, "Dedicated SVD Dragunov precision sniper cartridge.", DragModel.G1, 0.311, 1.26, 24.4, 22.0, 1100),
            Ammunition("7N14 151gr Sniper AP", "7.62x54mmR", 2723.0, 0.440, 151.0, "Hardened steel-core Dragunov sniper load.", DragModel.G1, 0.311, 1.26, 24.4, 22.0, 1100),
            Ammunition("LPS 148gr Light Ball", "7.62x54mmR", 2755.0, 0.415, 148.0, "Standard mild-steel core military ball.", DragModel.G1, 0.311, 1.24, 24.4, 22.0, 1000),
            Ammunition("182gr Heavy Ball (D)", "7.62x54mmR", 2560.0, 0.460, 182.0, "Heavy machine-gun / long-range lead-core ball.", DragModel.G1, 0.311, 1.31, 24.4, 22.0, 1100)
        ),
        "6.5mm Creedmoor" to listOf(
            Ammunition("140gr Hornady ELD Match", "6.5mm Creedmoor", 2710.0, 0.326, 140.0, "Premier long-range match projectile (G7 BC 0.326).", DragModel.G7, 0.264, 1.385, 24.0, 25.0, 1400),
            Ammunition("147gr Hornady ELD Match", "6.5mm Creedmoor", 2695.0, 0.351, 147.0, "Ultra-high BC ELR 6.5mm projectile (G7 BC 0.351).", DragModel.G7, 0.264, 1.445, 24.0, 25.0, 1500),
            Ammunition("140gr Berger Hybrid Target", "6.5mm Creedmoor", 2730.0, 0.311, 140.0, "Hybrid ogive PRS competition match bullet (G7).", DragModel.G7, 0.264, 1.405, 24.0, 25.0, 1400),
            Ammunition("130gr Berger OTM (SOCOM)", "6.5mm Creedmoor", 2825.0, 0.287, 130.0, "SOCOM MRGG / gas-gun optimized match round (G7).", DragModel.G7, 0.264, 1.320, 22.0, 25.0, 1400)
        ),
        "6mm Creedmoor" to listOf(
            Ammunition("108gr Hornady ELD Match", "6mm Creedmoor", 2960.0, 0.270, 108.0, "Flat-shooting PRS competition load (G7).", DragModel.G7, 0.243, 1.300, 24.0, 28.0, 1300),
            Ammunition("105gr Berger Hybrid Target", "6mm Creedmoor", 3020.0, 0.275, 105.0, "High-velocity match bullet with minimal wind drift (G7).", DragModel.G7, 0.243, 1.250, 26.0, 28.0, 1300)
        ),
        ".30-06 Springfield" to listOf(
            Ammunition("M2 150gr FMJ Ball", ".30-06 Springfield", 2800.0, 0.405, 150.0, "Classic M1 Garand standard service ball.", DragModel.G1, 0.308, 1.11, 24.0, 25.0, 1000),
            Ammunition("M72 173gr Match", ".30-06 Springfield", 2640.0, 0.495, 173.0, "US military match boat-tail round.", DragModel.G1, 0.308, 1.27, 24.0, 25.0, 1100),
            Ammunition("180gr Nosler AccuBond", ".30-06 Springfield", 2700.0, 0.507, 180.0, "Bonded hunting load.", DragModel.G1, 0.308, 1.34, 24.0, 25.0, 1000)
        ),
        ".300 Winchester Magnum" to listOf(
            Ammunition("Mk 248 Mod 0 190gr SMK", ".300 Winchester Magnum", 2950.0, 0.268, 190.0, "SOCOM 190gr Sierra MatchKing (G7).", DragModel.G7, 0.308, 1.35, 24.0, 25.0, 1500),
            Ammunition("Mk 248 Mod 1 220gr SMK", ".300 Winchester Magnum", 2850.0, 0.310, 220.0, "SOCOM heavy ELR sniper load for Mk 13 / M2010 (G7).", DragModel.G7, 0.308, 1.49, 24.0, 25.0, 1600),
            Ammunition("208gr Hornady ELD Match", ".300 Winchester Magnum", 2875.0, 0.337, 208.0, "High-BC long-range match load (G7).", DragModel.G7, 0.308, 1.54, 24.0, 25.0, 1600)
        ),
        ".300 Norma Magnum" to listOf(
            Ammunition("215gr Berger Hybrid Target", ".300 Norma Magnum", 3000.0, 0.354, 215.0, "SOCOM Mk 22 ASR primary ELR precision round (G7).", DragModel.G7, 0.308, 1.59, 26.0, 25.0, 1800),
            Ammunition("230gr Berger Hybrid OTM", ".300 Norma Magnum", 2900.0, 0.368, 230.0, "Heavy wind-bucking ELR projectile (G7).", DragModel.G7, 0.308, 1.63, 26.0, 25.0, 1800)
        ),
        ".338 Lapua Magnum" to listOf(
            Ammunition("250gr Lapua Scenar", ".338 Lapua Magnum", 2950.0, 0.322, 250.0, "High-velocity match bullet supersonic to 1500m (G7).", DragModel.G7, 0.338, 1.58, 26.0, 22.0, 1800),
            Ammunition("300gr Sierra MatchKing", ".338 Lapua Magnum", 2750.0, 0.381, 300.0, "Heavy long-range military sniper standard (G7).", DragModel.G7, 0.338, 1.72, 26.0, 22.0, 1800),
            Ammunition("285gr Hornady ELD Match", ".338 Lapua Magnum", 2795.0, 0.397, 285.0, "Ultra-high BC ELR polymer-tip load (G7).", DragModel.G7, 0.338, 1.76, 26.0, 22.0, 2000)
        ),
        ".338 Norma Magnum" to listOf(
            Ammunition("300gr Sierra MatchKing", ".338 Norma Magnum", 2680.0, 0.381, 300.0, "US SOCOM Mk 22 / LMG-M heavy anti-personnel/materiel (G7).", DragModel.G7, 0.338, 1.72, 26.0, 22.0, 1800),
            Ammunition("285gr Hornady ELD Match", ".338 Norma Magnum", 2740.0, 0.397, 285.0, "High-BC match projectile for MRAD/Mk 22 (G7).", DragModel.G7, 0.338, 1.76, 26.0, 22.0, 1800)
        ),
        ".408 CheyTac" to listOf(
            Ammunition("419gr Balanced Flight Solid", ".408 CheyTac", 2950.0, 0.460, 419.0, "CNC-turned copper-nickel solid; supersonic past 2000m (G7).", DragModel.G7, 0.408, 2.27, 29.0, 20.0, 2000),
            Ammunition("390gr Cutting Edge MTAC", ".408 CheyTac", 3020.0, 0.440, 390.0, "High-BC ELR lathe-turned solid (G7).", DragModel.G7, 0.408, 2.21, 29.0, 20.0, 2000)
        ),
        ".50 BMG (12.7x99mm)" to listOf(
            Ammunition("M33 661gr FMJ Ball", ".50 BMG (12.7x99mm)", 2910.0, 0.670, 661.0, "Standard general-purpose round for M2HB and M107.", DragModel.G1, 0.510, 2.31, 29.0, 20.0, 2000),
            Ammunition("Hornady 750gr A-MAX Match", ".50 BMG (12.7x99mm)", 2820.0, 0.511, 750.0, "ELR precision match projectile (G7 BC 0.511 / G1 1.05).", DragModel.G7, 0.510, 2.45, 29.0, 20.0, 2000),
            Ammunition("M8 622.5gr API", ".50 BMG (12.7x99mm)", 2910.0, 0.650, 622.5, "Silver-tip Armor-Piercing Incendiary.", DragModel.G1, 0.510, 2.31, 29.0, 20.0, 2000),
            Ammunition("M20 619gr API-T", ".50 BMG (12.7x99mm)", 2910.0, 0.650, 619.0, "API with red-tip/silver-ring tracer.", DragModel.G1, 0.510, 2.31, 29.0, 20.0, 2000),
            Ammunition("Mk 211 Mod 0 671gr Raufoss", ".50 BMG (12.7x99mm)", 2800.0, 0.680, 671.0, "HEIAP anti-materiel projectile.", DragModel.G1, 0.510, 2.35, 29.0, 20.0, 2000),
            Ammunition("M903 360gr SLAP", ".50 BMG (12.7x99mm)", 4000.0, 0.550, 360.0, "Saboted tungsten penetrator (M2HB only).", DragModel.G1, 0.308, 1.85, 45.0, 25.0, 2000)
        ),
        "9x19mm Parabellum" to listOf(
            Ammunition("M882 124gr NATO FMJ", "9x19mm Parabellum", 1263.0, 0.145, 124.0, "Standard NATO service 9mm load.", DragModel.G1, 0.355, 0.60, 5.0, 30.0, 200),
            Ammunition("115gr FMJ Range", "9x19mm Parabellum", 1180.0, 0.130, 115.0, "Standard target 115gr FMJ.", DragModel.G1, 0.355, 0.56, 4.5, 30.0, 200),
            Ammunition("147gr Subsonic JHP", "9x19mm Parabellum", 990.0, 0.195, 147.0, "Heavy subsonic defensive/suppressed load.", DragModel.G1, 0.355, 0.66, 4.5, 20.0, 200)
        ),
        ".45 ACP" to listOf(
            Ammunition("M1911 230gr FMJ Ball", ".45 ACP", 835.0, 0.195, 230.0, "Classic subsonic 230gr service ball.", DragModel.G1, 0.451, 0.66, 5.0, 15.0, 150),
            Ammunition("185gr +P JHP", ".45 ACP", 1140.0, 0.148, 185.0, "High-velocity hollow-point defensive load.", DragModel.G1, 0.451, 0.56, 5.0, 20.0, 150)
        ),
        "5.7x28mm" to listOf(
            Ammunition("SS197SR 40gr V-MAX", "5.7x28mm", 1950.0, 0.200, 40.0, "High-velocity polymer-tip PDW load.", DragModel.G1, 0.224, 0.72, 10.4, 45.0, 300),
            Ammunition("SS190 31gr Duty AP", "5.7x28mm", 2350.0, 0.150, 31.0, "Aluminum-core steel-penetrator P90 load.", DragModel.G1, 0.224, 0.85, 10.4, 45.0, 300)
        ),
        "4.6x30mm" to listOf(
            Ammunition("DM11 31gr AP Steel", "4.6x30mm", 2410.0, 0.145, 31.0, "Standard MP7 steel-core penetrator.", DragModel.G1, 0.183, 0.82, 7.1, 40.0, 300)
        )
    )

    val platforms: List<Platform> = listOf(
        // Assault Rifles & Carbines
        Platform("M4 / M4A1 Carbine (14.5\")", "Assault / Carbine", 14.5, "1:7 RH", 7.0, true, 2.6, 100.0, listOf("5.56x45mm NATO")),
        Platform("AR-15 Standard (16\")", "Assault / Carbine", 16.0, "1:7 RH", 7.0, true, 2.6, 100.0, listOf("5.56x45mm NATO", ".300 AAC Blackout")),
        Platform("M16A4 Rifle (20\")", "Assault / Carbine", 20.0, "1:7 RH", 7.0, true, 2.6, 100.0, listOf("5.56x45mm NATO")),
        Platform("M7 / XM7 NGSW Spear (13\")", "Assault / Carbine", 13.0, "1:7 RH", 7.0, true, 2.8, 100.0, listOf("6.8x51mm (.277 Fury / NGSW)")),
        Platform("SIG MCX Spear (16\")", "Assault / Carbine", 16.0, "1:7 RH", 7.0, true, 2.8, 100.0, listOf("6.8x51mm (.277 Fury / NGSW)", "7.62x51mm NATO", "6.5mm Creedmoor")),
        Platform("AK-47 / AKM (16.3\")", "Assault / Carbine", 16.3, "1:9.45 RH", 9.45, true, 2.5, 100.0, listOf("7.62x39mm")),
        Platform("AK-74 / AK-74M (16.3\")", "Assault / Carbine", 16.3, "1:7.87 RH", 7.87, true, 2.5, 100.0, listOf("5.45x39mm")),
        Platform("HK416 (14.5\")", "Assault / Carbine", 14.5, "1:7 RH", 7.0, true, 2.7, 100.0, listOf("5.56x45mm NATO")),
        Platform("M27 IAR (16.5\")", "Assault / Carbine", 16.5, "1:7 RH", 7.0, true, 2.7, 100.0, listOf("5.56x45mm NATO")),
        Platform("Mk 18 CQBR (10.3\")", "Assault / Carbine", 10.3, "1:7 RH", 7.0, true, 2.6, 50.0, listOf("5.56x45mm NATO")),
        Platform("SIG MCX Rattler (5.5\"–9\")", "Assault / Carbine", 9.0, "1:5 RH", 5.0, true, 2.7, 50.0, listOf(".300 AAC Blackout")),
        Platform("FN SCAR-L / Mk 16 (16\")", "Assault / Carbine", 16.0, "1:7 RH", 7.0, true, 2.8, 100.0, listOf("5.56x45mm NATO")),
        Platform("Steyr AUG A3 (16\")", "Assault / Carbine", 16.0, "1:9 RH", 9.0, true, 2.9, 100.0, listOf("5.56x45mm NATO")),
        Platform("IWI Tavor X95 (16.5\")", "Assault / Carbine", 16.5, "1:7 RH", 7.0, true, 3.2, 100.0, listOf("5.56x45mm NATO")),

        // Battle Rifles & DMRs
        Platform("Mk 12 SPR (18\")", "Battle Rifle / DMR", 18.0, "1:7 RH", 7.0, true, 2.6, 100.0, listOf("5.56x45mm NATO")),
        Platform("FN SCAR-H / Mk 17 (16\")", "Battle Rifle / DMR", 16.0, "1:12 RH", 12.0, true, 2.8, 100.0, listOf("7.62x51mm NATO", ".308 Winchester")),
        Platform("FN SCAR-20S (20\")", "Battle Rifle / DMR", 20.0, "1:10 RH", 10.0, true, 2.8, 100.0, listOf("7.62x51mm NATO", ".308 Winchester", "6.5mm Creedmoor")),
        Platform("HK417 / G28 / M110A1 (16.5\")", "Battle Rifle / DMR", 16.5, "1:11 RH", 11.0, true, 2.8, 100.0, listOf("7.62x51mm NATO", ".308 Winchester")),
        Platform("M110 SASS (20\")", "Battle Rifle / DMR", 20.0, "1:11.25 RH", 11.25, true, 2.6, 100.0, listOf("7.62x51mm NATO", ".308 Winchester")),
        Platform("M14 / Mk 14 EBR (18\")", "Battle Rifle / DMR", 18.0, "1:12 RH", 12.0, true, 2.2, 100.0, listOf("7.62x51mm NATO", ".308 Winchester")),
        Platform("FN FAL (21\")", "Battle Rifle / DMR", 21.0, "1:12 RH", 12.0, true, 2.3, 100.0, listOf("7.62x51mm NATO")),
        Platform("HK G3 / HK91 (17.7\")", "Battle Rifle / DMR", 17.7, "1:12 RH", 12.0, true, 2.4, 100.0, listOf("7.62x51mm NATO")),
        Platform("SVD Dragunov (24.4\")", "Battle Rifle / DMR", 24.4, "1:9.45 RH", 9.45, true, 2.6, 100.0, listOf("7.62x54mmR")),
        Platform("M1 Garand (24\")", "Battle Rifle / DMR", 24.0, "1:10 RH", 10.0, true, 1.5, 100.0, listOf(".30-06 Springfield")),

        // Sniper & Precision Bolt-Action
        Platform("M24 SWS / M40A6 (24\")", "Sniper / Precision", 24.0, "1:11.25 RH", 11.25, true, 1.8, 100.0, listOf("7.62x51mm NATO", ".308 Winchester")),
        Platform("Precision Bolt Rifle .308 (24\")", "Sniper / Precision", 24.0, "1:10 RH", 10.0, true, 1.8, 100.0, listOf(".308 Winchester", "7.62x51mm NATO")),
        Platform("Precision Bolt Rifle 6.5 CM (24\")", "Sniper / Precision", 24.0, "1:8 RH", 8.0, true, 1.8, 100.0, listOf("6.5mm Creedmoor")),
        Platform("Precision Bolt Rifle 6mm CM (26\")", "Sniper / Precision", 26.0, "1:7.5 RH", 7.5, true, 1.8, 100.0, listOf("6mm Creedmoor")),
        Platform("M2010 ESR / Mk 13 Mod 7 (24\"–26\")", "Sniper / Precision", 24.0, "1:10 RH", 10.0, true, 2.1, 100.0, listOf(".300 Winchester Magnum")),
        Platform("Barrett MRAD / Mk 22 ASR (26\")", "Sniper / Precision", 26.0, "1:8 RH", 8.0, true, 2.5, 100.0, listOf(".300 Norma Magnum", ".338 Norma Magnum", ".338 Lapua Magnum", "7.62x51mm NATO")),
        Platform("Accuracy Intl AXMC / AWM (26\")", "Sniper / Precision", 26.0, "1:9.35 RH", 9.35, true, 2.2, 100.0, listOf(".338 Lapua Magnum", ".300 Winchester Magnum", ".308 Winchester")),
        Platform("Barrett M82A1 / M107 (29\")", "Sniper / Precision", 29.0, "1:15 RH", 15.0, true, 3.0, 100.0, listOf(".50 BMG (12.7x99mm)")),
        Platform("CheyTac M200 Intervention (29\")", "Sniper / Precision", 29.0, "1:13 RH", 13.0, true, 2.8, 100.0, listOf(".408 CheyTac")),

        // Machine Guns / Support
        Platform("M249 SAW (18.3\")", "Machine Gun", 18.3, "1:7 RH", 7.0, true, 2.8, 100.0, listOf("5.56x45mm NATO")),
        Platform("M250 NGSW (17.5\")", "Machine Gun", 17.5, "1:7 RH", 7.0, true, 2.9, 100.0, listOf("6.8x51mm (.277 Fury / NGSW)")),
        Platform("M240B / M240L (24.8\")", "Machine Gun", 24.8, "1:12 RH", 12.0, true, 2.8, 100.0, listOf("7.62x51mm NATO")),
        Platform("M2HB Browning (45\")", "Machine Gun", 45.0, "1:15 RH", 15.0, true, 3.2, 100.0, listOf(".50 BMG (12.7x99mm)")),

        // SMG / PDW / Pistols
        Platform("HK MP5 (8.9\")", "SMG / PDW / Pistol", 8.9, "1:9.8 RH", 9.8, true, 2.2, 25.0, listOf("9x19mm Parabellum")),
        Platform("HK MP7 (7.1\")", "SMG / PDW / Pistol", 7.1, "1:6.3 RH", 6.3, true, 2.4, 50.0, listOf("4.6x30mm")),
        Platform("FN P90 (10.4\")", "SMG / PDW / Pistol", 10.4, "1:9 RH", 9.0, true, 2.8, 50.0, listOf("5.7x28mm")),
        Platform("SIG M17 / Glock 19 (4\"–4.7\")", "SMG / PDW / Pistol", 4.5, "1:9.84 RH", 9.84, true, 0.8, 25.0, listOf("9x19mm Parabellum")),
        Platform("M1911A1 (5\")", "SMG / PDW / Pistol", 5.0, "1:16 LH", 16.0, false, 0.8, 25.0, listOf(".45 ACP"))
    )

    val platformCategories: List<String> = platforms.map { it.category }.distinct()

    fun findPlatform(name: String): Platform =
        platforms.firstOrNull { it.name == name } ?: platforms.first()

    fun findOptic(name: String): Optic =
        optics.firstOrNull { it.name == name } ?: optics.first()

    fun findAmmo(caliber: String, ammoName: String): Ammunition {
        val list = ammunitionMap[caliber] ?: ammunitionMap.values.first()
        return list.firstOrNull { it.name == ammoName } ?: list.first()
    }

    /**
     * Adjusts catalog muzzle velocity for the selected platform's actual barrel length.
     */
    fun effectiveMuzzleVelocityFps(ammo: Ammunition, platform: Platform): Double {
        val barrelDiff = platform.barrelLengthInches - ammo.referenceBarrelInches
        return (ammo.muzzleVelocityFps + barrelDiff * ammo.fpsPerInchDelta).coerceAtLeast(750.0)
    }
}
