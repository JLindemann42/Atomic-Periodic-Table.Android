package com.jlindemann.science.extensions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.Image
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import androidx.annotation.AttrRes
import androidx.core.view.WindowInsetsCompat
import androidx.annotation.DimenRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.AppCompatTextView
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.widget.doAfterTextChanged
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.activities.IsotopesActivityExperimental
import com.jlindemann.science.activities.settings.ProActivity
import com.jlindemann.science.activities.tables.IonActivity
import com.jlindemann.science.ai.cards.EmissionSpectrumUrl
import com.jlindemann.science.model.Achievement
import com.jlindemann.science.model.AchievementModel
import com.jlindemann.science.model.Statistics
import com.jlindemann.science.model.StatisticsModel
import com.jlindemann.science.ai.cards.NfpaLabeller
import com.jlindemann.science.ai.data.FieldRegistry
import com.jlindemann.science.ai.data.FieldValue
import com.jlindemann.science.ai.data.ValueParser
import com.jlindemann.science.preferences.*
import com.jlindemann.science.sync.NotesSyncManager
import com.jlindemann.science.utils.Pasteur
import com.jlindemann.science.utils.ToastUtil
import com.jlindemann.science.utils.Utils
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.ElementText
import com.jlindemann.science.utils.EntitlementManager
import com.squareup.picasso.Picasso
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream

/**
 * Base Activity for element info pages. Handles element data loading, note-taking, achievements, and most UI logic.
 */
abstract class InfoExtension : BaseActivity(), View.OnApplyWindowInsetsListener {
    companion object {
        private const val TAG = "BaseActivity"

        // Element photos are hosted per element, named after the English element name.
        private const val ELEMENT_IMAGE_BASE_URL = "https://jlindemann.se/atomic/element_images/"
        private const val ELEMENT_IMAGE_EXTENSION = ".jpg"
    }

    private var systemUiConfigured = false
    private val mainScope = MainScope()
    private var notesTextWatcher: TextWatcher? = null // Track watcher for note editing
    private var currentElementCode: String? = null // Track current element code
    private var notesEditText: EditText? = null // Track notes EditText
    private var notesSyncStatusView: AppCompatImageView? = null // Track sync status indicator

    // Store the element key used to load data (the value returned from ElementSendAndLoad)
    // so we can send it to the isotopes preference when user navigates to isotopes.
    private var currentElementKeyPref: String? = null

    override fun onDestroy() {
        super.onDestroy()
        // Save notes before destroying
        saveCurrentNotes()
        // Cancel any pending syncs
        NotesSyncManager.cancelPendingSync()
        mainScope.cancel()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onStart() {
        super.onStart()
        val content = findViewById<View>(android.R.id.content)
        content.setOnApplyWindowInsetsListener(this)

        if (!systemUiConfigured) {
            systemUiConfigured = true
        }
    }

    /**
     * Hook for subclasses to handle system window insets.
     */
    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) = Unit
    /**
     * Handles the application of window insets for immersive UI.
     */
    override fun onApplyWindowInsets(v: View, insets: WindowInsets): WindowInsets {
        Pasteur.info(TAG, "height: ${insets.systemWindowInsetBottom}")
        val clear = clearSides(v, WindowInsetsCompat.toWindowInsetsCompat(insets)).toWindowInsets() ?: insets
        onApplySystemInsets(
            clear.systemWindowInsetTop,
            clear.systemWindowInsetBottom,
            clear.systemWindowInsetLeft,
            clear.systemWindowInsetRight
        )
        return clear.consumeSystemWindowInsets()
    }

    /** Whether two elements are shown beside each other. The views can't tell: one that fades out counts as visible until it is gone. */
    protected open val isCompareMode: Boolean get() = false

    /**
     * Reads element JSON data, updates UI, and handles navigation button visibility.
     */
    fun readJson(rootView: View? = null, elementKeyToLoad: String? = null) {
        val targetView = rootView ?: findViewById<View>(android.R.id.content)
        targetView.findViewById<FrameLayout>(R.id.ox_view)?.refreshDrawableState()
        updateAchievementProgress(1)
        updateStats()

        mainScope.launch {
            try {
                val (elementKey, jsonObject, englishName) = withContext(Dispatchers.IO) {
                    val pref = ElementSendAndLoad(this@InfoExtension)
                    val value = elementKeyToLoad ?: pref.getValue()
                    val jsonObject = ElementDataLoader.loadElementData(this@InfoExtension, value ?: "hydrogen")
                    // Load English element name
                    val englishJsonObject = ElementDataLoader.loadElementData(this@InfoExtension, value ?: "hydrogen", "en")
                    val englishName = englishJsonObject?.optString("element", "---") ?: "---"
                    Triple(value, jsonObject, englishName)
                }

                if (rootView == null) {
                    // Save the element key returned from the preference so we can send it to isotopes later
                    currentElementKeyPref = elementKey

                    // Previous/next button visibility - only for main view and NOT in comparison mode
                    findViewById<MaterialButton>(R.id.previous_btn).visibility =
                        if (isCompareMode || elementKey == "hydrogen") View.GONE else View.VISIBLE
                    findViewById<MaterialButton>(R.id.next_btn).visibility =
                        if (isCompareMode || elementKey == "oganesson") View.GONE else View.VISIBLE
                }

                if (jsonObject != null) {
                    updateElementUI(jsonObject, englishName, targetView, elementKey ?: "hydrogen")
                } else {
                    targetView.findViewById<TextView>(R.id.element_title)?.text = getString(R.string.element_load_failed)
                    if (rootView == null) {
                        ToastUtil.showToast(this@InfoExtension, getString(R.string.element_load_failed))
                    }
                }
            } catch (e: IOException) {
                targetView.findViewById<TextView>(R.id.element_title)?.text = getString(R.string.element_load_failed)
                if (rootView == null) {
                    ToastUtil.showToast(this@InfoExtension, getString(R.string.element_load_failed))
                }
            }
        }
    }

    /**
     * Updates the UI with element data from the given JSON object.
     */
    open fun updateElementUI(jsonObject: JSONObject, englishName: String = "---", rootView: View, elementKey: String) {
        val elementCode = jsonObject.optString("element_code", "---")
        val element = englishName
        // The name as spelled in the app language, falling back to English if untranslated
        val localizedName = jsonObject.optString("element", englishName).ifBlank { englishName }
        val description = jsonObject.optString("description", "---")
        val short = jsonObject.optString("short", "---")
        val elementElectrons = jsonObject.optString("element_electrons", "---")
        val elementShellElectrons = jsonObject.optString("element_shells_electrons", "---")
        val elementYear = jsonObject.optString("element_year", "---")
        val elementDiscoveredBy = jsonObject.optString("element_discovered_name", "---")
        val elementProtons = jsonObject.optString("element_protons", "---")
        val elementNeutronsCommon = jsonObject.optString("element_neutron_common", "---")
        val elementGroup = jsonObject.optString("element_group", "---")
        val elementElectronegativity = jsonObject.optString("element_electronegativty", "---")
        val wikipedia = jsonObject.optString("wikilink", "---")
        val elementBoilingKelvin = jsonObject.optString("element_boiling_kelvin", "---")
        val elementBoilingCelsius = jsonObject.optString("element_boiling_celsius", "---")
        val elementBoilingFahrenheit = jsonObject.optString("element_boiling_fahrenheit", "---")
        val elementMeltingKelvin = jsonObject.optString("element_melting_kelvin", "---")
        val elementMeltingCelsius = jsonObject.optString("element_melting_celsius", "---")
        val elementMeltingFahrenheit = jsonObject.optString("element_melting_fahrenheit", "---")
        val elementAtomicNumber = jsonObject.optString("element_atomic_number", "---")
        val elementAtomicWeight = jsonObject.optString("element_atomicmass", "---")
        val elementDensity = jsonObject.optString("element_density", "---")
        val elementModelUrl = jsonObject.optString("element_model", "---")
        val elementAppearance = jsonObject.optString("element_appearance", "---")
        val elementBlock = jsonObject.optString("element_block", "---")
        val fusionHeat = jsonObject.optString("element_fusion_heat", "---")
        val specificHeatCapacity = jsonObject.optString("element_specific_heat_capacity", "---")
        val vaporizationHeat = jsonObject.optString("element_vaporization_heat", "---")
        val phaseText = jsonObject.optString("element_phase", "---")
        val electronConfig = jsonObject.optString("element_electron_config", "---")
        val ionCharge = jsonObject.optString("element_ion_charge", "---")
        val ionizationEnergies = jsonObject.optString("element_ionization_energy1", "---")
        val atomicRadiusE = jsonObject.optString("element_atomic_radius_e", "---")
        val atomicRadius = jsonObject.optString("element_atomic_radius", "---")
        val covalentRadius = jsonObject.optString("element_covalent_radius", "---")
        val vanDerWaalsRadius = jsonObject.optString("element_van_der_waals", "---")
        val oxidationNeg1 = jsonObject.optString("oxidation_state_neg", "---")
        val oxidationPos1 = jsonObject.optString("oxidation_state_pos", "---")
        val electricalType = jsonObject.optString("electrical_type", "---")
        val resistivity = jsonObject.optString("resistivity", "---")
        val rMultiplier = jsonObject.optString("resistivity_mult", "---")
        val magneticType = jsonObject.optString("magnetic_type", "---")
        val superconductingPoint = jsonObject.optString("superconducting_point", "---")
        val isRadioactive = jsonObject.optString("radioactive", "---")
        val neutronCrossSection = jsonObject.optString("neutron_cross_sectional", "---")
        val mohsHardness = jsonObject.optString("mohs_hardness", "---")
        val vickersHardness = jsonObject.optString("vickers_hardness", "---")
        val brinellHardness = jsonObject.optString("brinell_hardness", "---")
        val soundOfSpeedGas = jsonObject.optString("speed_of_sound_gas", "---")
        val soundOfSpeedLiquid = jsonObject.optString("speed_of_sound_liquid", "---")
        val soundOfSpeedSolid = jsonObject.optString("speed_of_sound_solid", "---")
        val youngModulus = jsonObject.optString("young_modulus", "---")
        val shearModulus = jsonObject.optString("shear_modulus", "---")
        val bulkModulus = jsonObject.optString("bulk_modulus", "---")
        val poissonRatio = jsonObject.optString("poisson_ratio", "---")
        val abundanceEarthCrust = abundanceText(jsonObject, "earth_crust")
        val abundanceEarthSoil = abundanceText(jsonObject, "earth_soils")
        val abundanceUrbanSoil = abundanceText(jsonObject, "urban_soils")
        val abundanceCrustalRocks = abundanceText(jsonObject, "crustal_rocks")
        val abundanceSeaWater = abundanceText(jsonObject, "sea_water")
        val abundanceSun = abundanceText(jsonObject, "sun")
        val abundanceSolarSystem = abundanceText(jsonObject, "solar_system")
        val fireHazard = jsonObject.optString("flammability", "---")
        val healthHazard = jsonObject.optString("health", "---")
        val reactivityHazard = jsonObject.optString("instability", "---")
        val specificHazard = jsonObject.optString("special", "---")
        val casNumber = jsonObject.optString("cas_number", "---")
        val egNumber = jsonObject.optString("eg_number", "---")
        
        // New properties from enhancement
        val thermalConductivity = jsonObject.optString("thermal_conductivity", "---")
        val electronAffinity = jsonObject.optString("electron_affinity", "---")
        val molarHeatCapacity = jsonObject.optString("molar_heat_capacity", "---")
        val molarVolume = jsonObject.optString("molar_volume", "---")
        val thermalExpansion = jsonObject.optString("thermal_expansion", "---")
        val electronegativityAllen = jsonObject.optString("electronegativity_allen", "---")
        val workFunction = jsonObject.optString("work_function", "---")
        val spaceGroupName = jsonObject.optString("space_group_name", "---")
        val spaceGroupNumber = jsonObject.optString("space_group_number", "---")
        val refractiveIndex = jsonObject.optString("refractive_index", "---")
        val curiePoint = jsonObject.optString("curie_point", "---")
        val neelPoint = jsonObject.optString("neel_point", "---")
        val abundanceMeteorites = abundanceText(jsonObject, "meteorites")
        val abundanceHumanBody = abundanceText(jsonObject, "human_body")

        rootView.findViewById<TextView>(R.id.element_resistivity).text = resistivity

        rootView.findViewById<TextView>(R.id.description_name).setOnClickListener {
            it as TextView
            it.maxLines = 100
            it.requestLayout()
            rootView.findViewById<TextView>(R.id.dsc_btn).setText(R.string.read_less)
        }
        rootView.findViewById<TextView>(R.id.dsc_btn).setOnClickListener {
            val desc = rootView.findViewById<TextView>(R.id.description_name)
            val btn = rootView.findViewById<TextView>(R.id.dsc_btn)
            if (btn.text == getString(R.string.read_more)) {
                desc.maxLines = 100
                desc.requestLayout()
                btn.setText(R.string.read_less)
            } else {
                desc.maxLines = 4
                desc.requestLayout()
                btn.setText(R.string.read_more)
            }
        }

        // Set elements in UI
        // The title bar shows the name in the app language; element_name below is explicitly
        // labelled "English name", so it keeps the English spelling.
        rootView.findViewById<TextView>(R.id.element_title)?.text = localizedName
        rootView.findViewById<TextView>(R.id.description_name).text = description
        rootView.findViewById<TextView>(R.id.element_name).text = element
        rootView.findViewById<TextView>(R.id.electrons_el).text = elementElectrons
        rootView.findViewById<TextView>(R.id.element_year).text = elementYear
        rootView.findViewById<TextView>(R.id.element_shells_electrons).text = elementShellElectrons
        rootView.findViewById<TextView>(R.id.element_discovered_by).text = elementDiscoveredBy
        rootView.findViewById<TextView>(R.id.element_electrons).text = elementElectrons
        rootView.findViewById<TextView>(R.id.element_protons).text = elementProtons
        rootView.findViewById<TextView>(R.id.element_neutrons_common).text = elementNeutronsCommon
        rootView.findViewById<TextView>(R.id.element_group).text = elementGroup
        rootView.findViewById<TextView>(R.id.element_boiling_kelvin).text = elementBoilingKelvin
        rootView.findViewById<TextView>(R.id.element_boiling_celsius).text = elementBoilingCelsius
        rootView.findViewById<TextView>(R.id.element_boiling_fahrenheit).text = elementBoilingFahrenheit
        rootView.findViewById<TextView>(R.id.element_electronegativty).text = elementElectronegativity
        rootView.findViewById<TextView>(R.id.element_electronegativty_allen).text = electronegativityAllen
        rootView.findViewById<TextView>(R.id.element_melting_kelvin).text = elementMeltingKelvin
        rootView.findViewById<TextView>(R.id.element_melting_celsius).text = elementMeltingCelsius
        rootView.findViewById<TextView>(R.id.element_melting_fahrenheit).text = elementMeltingFahrenheit
        rootView.findViewById<TextView>(R.id.element_atomic_number).text = elementAtomicNumber
        rootView.findViewById<TextView>(R.id.element_atomic_weight).text = elementAtomicWeight
        rootView.findViewById<TextView>(R.id.element_density).text = formatSuperscript(elementDensity)
        rootView.findViewById<TextView>(R.id.element_block).text = elementBlock
        rootView.findViewById<TextView>(R.id.element_appearance).text = elementAppearance

        // Initialize notes sync status view so updates reach the UI
        if (rootView == findViewById<View>(android.R.id.content)) {
            notesSyncStatusView = rootView.findViewById<AppCompatImageView>(R.id.notes_sync_status)

            // Set initial visibility / icon for notes sync indicator:
            // - If user is NOT eligible to sync (not Pro/Pro+ or not signed in) show ic_no_sync (VISIBLE).
            // - If user CAN sync (Pro/Pro+) keep the indicator INVISIBLE until a sync action occurs.
            notesSyncStatusView?.let { v ->
                if (NotesSyncManager.canSyncNotes(this)) {
                    v.visibility = View.INVISIBLE
                } else {
                    v.setBackgroundResource(R.drawable.ic_no_sync)
                    v.visibility = View.VISIBLE
                }
            }
        }

        // Notes setup
        val eText = rootView.findViewById<EditText>(R.id.notes_edit_text)
        if (eText != null) {
            val notesPref = NotesPreference(this)
            val notesPrefValue = notesPref.getValue()
            val str = notesPrefValue
            if (!str.contains("<$elementCode>")) {
                val newString = str + "<$elementCode>" + getString(R.string.notes_placeholder) + "</$elementCode>"
                notesPref.setValue(newString)
                handleNotes(elementCode, eText)
            } else {
                handleNotes(elementCode, eText)
            }
        }

        // Nuclear Properties
        rootView.findViewById<TextView>(R.id.radioactive_text).text = isRadioactive
        rootView.findViewById<TextView>(R.id.neutron_cross_sectional_text).text = neutronCrossSection
        rootView.findViewById<FrameLayout>(R.id.isotopes_frame).setOnClickListener {
            val isoPreference = ElementSendAndLoad(this)

            isoPreference.setValue(elementKey)
            val isoSend = sendIso(this)
            isoSend.setValue("true")
            val intent = Intent(this, IsotopesActivityExperimental::class.java)
            startActivity(intent)
        }
        rootView.findViewById<View>(R.id.isotopes_icon).setOnClickListener {
            val isoPreference = ElementSendAndLoad(this)

            isoPreference.setValue(elementKey)
            val isoSend = sendIso(this)
            isoSend.setValue("true")
            val intent = Intent(this, IsotopesActivityExperimental::class.java)
            startActivity(intent)
        }

        rootView.findViewById<TextView>(R.id.phase_text).text = phaseText
        rootView.findViewById<TextView>(R.id.fusion_heat_text).text = fusionHeat
        rootView.findViewById<TextView>(R.id.specific_heat_text).text = specificHeatCapacity
        rootView.findViewById<TextView>(R.id.vaporization_heat_text).text = vaporizationHeat
        rootView.findViewById<TextView>(R.id.thermal_conductivity_text).text = thermalConductivity
        rootView.findViewById<TextView>(R.id.thermal_expansion_text).text = thermalExpansion
        rootView.findViewById<TextView>(R.id.molar_heat_capacity_text).text = molarHeatCapacity
        rootView.findViewById<TextView>(R.id.molar_volume_text).text = molarVolume

        rootView.findViewById<TextView>(R.id.electron_config_text).text = formatSuperscript(electronConfig)
        rootView.findViewById<TextView>(R.id.ion_charge_text).text = formatSuperscript(ionCharge)
        rootView.findViewById<TextView>(R.id.ionization_energies_text).text = ionizationEnergies
        rootView.findViewById<TextView>(R.id.atomic_radius_text).text = atomicRadius
        rootView.findViewById<TextView>(R.id.atomic_radius_e_text).text = atomicRadiusE
        rootView.findViewById<TextView>(R.id.covalent_radius_text).text = covalentRadius
        rootView.findViewById<TextView>(R.id.van_der_waals_radius_text).text = vanDerWaalsRadius

        // Speed of sound and hardness
        val proPref = ProVersion(this)
        val proPrefValue = proPref.getValue()
        if (proPrefValue == 100) {
            rootView.findViewById<TextView>(R.id.speed_sound_solid_text).text = phaseLine(R.string.ai_phase_solid, soundOfSpeedSolid)
            rootView.findViewById<TextView>(R.id.speed_sound_gas_text).text = phaseLine(R.string.ai_phase_gas, soundOfSpeedGas)
            rootView.findViewById<TextView>(R.id.speed_sound_liquid_text).text = phaseLine(R.string.ai_phase_liquid, soundOfSpeedLiquid)
            rootView.findViewById<TextView>(R.id.poisson_text).text = poissonRatio
            rootView.findViewById<TextView>(R.id.bulk_modulus_text).text = "K: $bulkModulus"
            rootView.findViewById<TextView>(R.id.young_modulus_text).text = "E: $youngModulus"
            rootView.findViewById<TextView>(R.id.shear_modulus_text).text = "G: $shearModulus"
            rootView.findViewById<TextView>(R.id.mohs_hardness_text).text = mohsHardness
            rootView.findViewById<TextView>(R.id.vickers_hardness_text).text = vickersHardness
            rootView.findViewById<TextView>(R.id.brinell_hardness_text).text = brinellHardness
            rootView.findViewById<TextView>(R.id.element_curie_point).text = curiePoint // the data holds the unit: "90.5 K"
            rootView.findViewById<TextView>(R.id.element_neel_point).text = neelPoint
            rootView.findViewById<TextView>(R.id.electron_affinity_text).text = electronAffinity
            rootView.findViewById<TextView>(R.id.space_group_name_text).text = spaceGroupName
            rootView.findViewById<TextView>(R.id.space_group_number_text).text = spaceGroupNumber
            rootView.findViewById<TextView>(R.id.refractive_index_text).text = refractiveIndex

            rootView.findViewById<TextView>(R.id.speed_sound_solid_text).visibility =
                if (soundOfSpeedSolid == "---") View.GONE else View.VISIBLE
            rootView.findViewById<TextView>(R.id.speed_sound_gas_text).visibility =
                if (soundOfSpeedGas == "---") View.GONE else View.VISIBLE
            rootView.findViewById<TextView>(R.id.speed_sound_liquid_text).visibility =
                if (soundOfSpeedLiquid == "---") View.GONE else View.VISIBLE
        } else {
            // Set the "get pro" text
            rootView.findViewById<TextView>(R.id.speed_sound_gas_text).visibility = View.GONE
            rootView.findViewById<TextView>(R.id.speed_sound_liquid_text).visibility = View.GONE
            val proTextRes = R.string.get_pro_element_text
            val proClickableIds = listOf(
                R.id.speed_sound_solid_text,
                R.id.poisson_text,
                R.id.bulk_modulus_text,
                R.id.young_modulus_text,
                R.id.shear_modulus_text,
                R.id.mohs_hardness_text,
                R.id.vickers_hardness_text,
                R.id.brinell_hardness_text,
                R.id.electron_affinity_text,
                R.id.element_curie_point,
                R.id.element_neel_point,
                R.id.space_group_name_text,
                R.id.space_group_number_text,
                R.id.refractive_index_text

            )

            proClickableIds.forEach { id ->
                rootView.findViewById<TextView>(id)?.setLockedText(proTextRes)
                rootView.findViewById<TextView>(id).apply {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        // Use the activity method to go to Pro page
                        goToProPage()
                    }
                }
            }
        }


        // Shell View items
        rootView.findViewById<TextView>(R.id.config_data)?.text = elementShellElectrons
        rootView.findViewById<TextView>(R.id.e_config_data)?.text = formatSuperscript(electronConfig)

        // Electromagnetic Properties
        rootView.findViewById<TextView>(R.id.element_electrical_type).text = electricalType
        rootView.findViewById<TextView>(R.id.element_magnetic_type).text = magneticType
        rootView.findViewById<TextView>(R.id.element_work_function).text = workFunction
        rootView.findViewById<TextView>(R.id.element_superconducting_point).text = if (superconductingPoint != "---") "$superconductingPoint K" else "---"

        val phaseIconView = rootView.findViewById<ImageView>(R.id.phase_icon)
        when (phaseText) {
            "Solid" -> phaseIconView.setImageDrawable(getDrawable(R.drawable.solid))
            "Gas" -> phaseIconView.setImageDrawable(getDrawable(R.drawable.gas))
            "Liquid" -> phaseIconView.setImageDrawable(getDrawable(R.drawable.liquid))
        }

        // Oxidation states
        setOxidationStates(oxidationNeg1, oxidationPos1, rootView)

        // Favorite bar: favoriteBarSetup reads the values it shows from here
        rootView.findViewById<View>(R.id.favorite_items)?.setTag(R.id.favorite_items, jsonObject)

        // Abundance
        rootView.findViewById<TextView>(R.id.abundance_earth_crust_text).text = formatSuperscript(abundanceEarthCrust)
        rootView.findViewById<TextView>(R.id.abundance_earth_soil_text).text = formatSuperscript(abundanceEarthSoil)
        rootView.findViewById<TextView>(R.id.abundance_urban_soil_text).text = formatSuperscript(abundanceUrbanSoil)
        rootView.findViewById<TextView>(R.id.abundance_crustal_rocks_text).text = formatSuperscript(abundanceCrustalRocks)
        rootView.findViewById<TextView>(R.id.abundance_sea_water_text).text = formatSuperscript(abundanceSeaWater)
        rootView.findViewById<TextView>(R.id.abundance_sun_text).text = formatSuperscript(abundanceSun)
        rootView.findViewById<TextView>(R.id.abundance_solar_system_text).text = formatSuperscript(abundanceSolarSystem)
        rootView.findViewById<TextView>(R.id.abundance_meteorites_text).text = formatSuperscript(abundanceMeteorites)
        rootView.findViewById<TextView>(R.id.abundance_human_body_text).text = formatSuperscript(abundanceHumanBody)

        // Uses and sources
        rootView.findViewById<TextView>(R.id.main_uses_text).text = ElementText.of(jsonObject, "main_uses")
        rootView.findViewById<TextView>(R.id.main_source_text).text = ElementText.of(jsonObject, "main_source")
        rootView.findViewById<TextView>(R.id.production_method_text).text = ElementText.of(jsonObject, "production_method")
        rootView.findViewById<TextView>(R.id.top_producer_text).text = ElementText.withYear(
            ElementText.of(jsonObject, "top_producer"), ElementText.of(jsonObject, "top_producer_year")
        )
        rootView.findViewById<TextView>(R.id.biological_role_text).text = ElementText.of(jsonObject, "biological_role")

        // Grid Parameters:
        val crystalStructure = ElementText.of(jsonObject, "crystal_structure")
        val crystalView = rootView.findViewById<CrystalStructureView>(R.id.crystal_view)
        rootView.findViewById<TextView>(R.id.crystal_structure_text).text = crystalStructure
        crystalView?.visibility = if (crystalStructure == ElementText.ABSENT) View.GONE else View.VISIBLE
        // The 3D view goes by the English name, which some languages translate
        crystalView?.crystalSystem = ElementDataLoader.loadElementData(this, elementKey, "en")
            ?.optString("crystal_structure") ?: crystalStructure
        crystalBoxSetup()

        // Lattice constants parsing and formatting
        val latticeConstants = jsonObject.optJSONObject("lattice_constants")
        val latticeString = buildString {
            latticeConstants?.let {
                val a = ElementText.of(it, "a", "")
                val b = ElementText.of(it, "b", "")
                val c = ElementText.of(it, "c", "")
                if (a.isNotEmpty()) append("a: $a ")
                if (b.isNotEmpty()) append("b: $b ")
                if (c.isNotEmpty()) append("c: $c ")
            }
        }.trim()
        rootView.findViewById<TextView>(R.id.grid_parameters_text).text = if (latticeString.isNotEmpty()) latticeString else "---"

        // Debye temperature handling
        val debye = jsonObject.opt("debye_temperature")
        val debyeLowTextView = rootView.findViewById<TextView>(R.id.debye_low_text)
        val debyeRoomTextView = rootView.findViewById<TextView>(R.id.debye_room_text)
        when (debye) {
            is JSONObject -> {
                debyeLowTextView.text = ElementText.of(debye, "low_temperature_limit")
                debyeRoomTextView.text = ElementText.of(debye, "room_temperature")
                if (debyeRoomTextView.text.isBlank()) debyeRoomTextView.visibility = View.GONE else debyeRoomTextView.visibility = View.VISIBLE
            }
            is String -> {
                debyeLowTextView.text = debye
                debyeRoomTextView.text = "---"
            }
            else -> {
                debyeLowTextView.text = "---"
                debyeRoomTextView.text = "---"
            }
        }
        // Hazards
        setHazards(fireHazard, healthHazard, reactivityHazard, specificHazard, proPrefValue, rootView)

        // Others
        rootView.findViewById<TextView>(R.id.cas_text).text = casNumber
        rootView.findViewById<TextView>(R.id.eg_text).text = egNumber

        // Images and model
        loadImage(englishName, rootView)
        loadModelView(elementShellElectrons, short, rootView)
        loadSp(short, rootView)
        wikiListener(wikipedia, rootView)
        favoriteBarSetup(rootView)
        cardOrderSetup(rootView)
    }

    /**
     * Leaves out the box of the 3D view for an element without a known structure, so the rows get all of the width.
     * Beside an element that has one, in a comparison, its room is kept: the cards below stay level with each other.
     */
    private fun crystalBoxSetup() {
        val shown = listOfNotNull(
            findViewById<View>(R.id.main_element_content),
            findViewById<View>(R.id.compare_element_content).takeIf { isCompareMode }
        )
        val withFigure = shown.filter { it.findViewById<View>(R.id.crystal_view)?.visibility == View.VISIBLE }
        for (element in shown) {
            element.findViewById<View>(R.id.grid_visualization_container)?.visibility = when {
                element in withFigure -> View.VISIBLE
                withFigure.isNotEmpty() -> View.INVISIBLE
                else -> View.GONE
            }
        }
    }

    /**
     * Updates oxidation state UI elements.
     */
    private fun setOxidationStates(oxidationNeg1: String, oxidationPos1: String, rootView: View) {
        val negIds = listOf(R.id.ox0, R.id.m1ox, R.id.m2ox, R.id.m3ox, R.id.m4ox, R.id.m5ox)
        val posIds = listOf(
            R.id.p1ox, R.id.p2ox, R.id.p3ox, R.id.p4ox, R.id.p5ox, R.id.p6ox, R.id.p7ox, R.id.p8ox, R.id.p9ox
        )
        val negVals = listOf("0", "1", "2", "3", "4", "5")
        val posVals = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9")
        val negColor = getColor(R.color.noble_gas)
        val posColor = getColor(R.color.alkali_metals)
        val zeroColor = getColor(R.color.non_metals)

        negVals.forEachIndexed { idx, value ->
            if (oxidationNeg1.contains(value)) {
                val tv = rootView.findViewById<TextView>(negIds[idx])
                tv.text = if (value == "0") "0" else "-$value"
                tv.background.setTint(if (value == "0") zeroColor else negColor)
            }
        }
        posVals.forEachIndexed { idx, value ->
            if (oxidationPos1.contains(value)) {
                val tv = rootView.findViewById<TextView>(posIds[idx])
                tv.text = "+$value"
                tv.background.setTint(posColor)
            }
        }
    }

    /** "Solid: 5120 m/s", with the phase in the app's language. */
    private fun phaseLine(@StringRes phase: Int, speed: String): String =
        getString(phase).replaceFirstChar { it.uppercase() } + ": " + speed

    /**
     * Updates hazard labels and descriptions.
     */
    private fun setHazards(
        fireHazard: String,
        healthHazard: String,
        reactivityHazard: String,
        specificHazard: String,
        proPrefValue: Int,
        rootView: View
    ) {
        if (proPrefValue == 100) {
            rootView.findViewById<TextView>(R.id.fire_hazard_txt).text = fireHazard
            rootView.findViewById<TextView>(R.id.reactivity_hazard_txt).text = reactivityHazard
            rootView.findViewById<TextView>(R.id.health_hazard_txt).text = healthHazard
            // The same words as in the assistant's hazard card. Fire keeps the flash points the ratings stand for.
            val fireRating = fireHazard.toIntOrNull()
            val flashPoint = when (fireRating) {
                1 -> " (>\u00A093.3\u00A0°C)"
                2 -> " (≤\u00A093.3\u00A0°C)"
                3 -> " (<\u00A037.8\u00A0°C)"
                4 -> " (<\u00A022.8\u00A0°C)"
                else -> ""
            }
            rootView.findViewById<TextView>(R.id.fire_hazard_text).text =
                fireRating?.let { getString(NfpaLabeller.flammabilityDescription(it)) + flashPoint } ?: "---"
            rootView.findViewById<TextView>(R.id.health_hazard_text).text =
                healthHazard.toIntOrNull()?.let { getString(NfpaLabeller.healthDescription(it)) } ?: "---"
            rootView.findViewById<TextView>(R.id.reactivity_hazard_text).text =
                reactivityHazard.toIntOrNull()?.let { getString(NfpaLabeller.instabilityDescription(it)) } ?: "---"
            val hasSpecific = specificHazard.isNotBlank() && specificHazard != "---"
            rootView.findViewById<TextView>(R.id.specific_hazard_text).text =
                if (hasSpecific) getString(NfpaLabeller.specialDescription(specificHazard)) else "---"
            rootView.findViewById<TextView>(R.id.specific_hazard_txt).text =
                if (hasSpecific) NfpaLabeller.specialCode(specificHazard) else "-"
        }
        else {
            val proTextRes = R.string.get_pro_element_text
            val proClickableHazardIds = listOf(
                R.id.fire_hazard_text,
                R.id.health_hazard_text,
                R.id.reactivity_hazard_text,
                R.id.specific_hazard_text,
            )

            proClickableHazardIds.forEach { id ->
                rootView.findViewById<TextView>(id)?.setLockedText(proTextRes)
                rootView.findViewById<TextView>(id).apply {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        // Use the activity method to go to Pro page
                        goToProPage()
                    }
                }
            }

            rootView.findViewById<TextView>(R.id.fire_hazard_txt).text = getString(R.string.get_pro_short)
            rootView.findViewById<TextView>(R.id.health_hazard_txt).text = getString(R.string.get_pro_short)
            rootView.findViewById<TextView>(R.id.reactivity_hazard_txt).text = getString(R.string.get_pro_short)
            rootView.findViewById<TextView>(R.id.specific_hazard_txt).text = getString(R.string.get_pro_short)

            // Make the "get pro" TextViews clickable and open ProActivity when clicked.
            // Collect the IDs that show "get pro" text in the else branch.
            val proClickableIds = listOf(
                R.id.fire_hazard_text,
                R.id.health_hazard_text,
                R.id.reactivity_hazard_text,
                R.id.specific_hazard_text,
                R.id.fire_hazard_txt,
                R.id.health_hazard_txt,
                R.id.reactivity_hazard_txt,
                R.id.specific_hazard_txt
            )

            for (id in proClickableIds) {
                rootView.findViewById<TextView>(id).apply {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        // Use the activity method to go to Pro page
                        goToProPage()
                    }
                }
            }
        }
    }


    /**
     * Saves the current notes for the current element explicitly.
     * This is called before navigating to ensure notes are persisted.
     */
    private fun saveCurrentNotes() {
        val eText = notesEditText ?: return
        val elementCode = currentElementCode ?: return
        val notesPref = NotesPreference(this)
        val firstDelim = "<$elementCode>"
        val lastDelim = "</$elementCode>"

        val currentNotes = notesPref.getValue()
        val start = currentNotes.indexOf(firstDelim)
        val end = currentNotes.indexOf(lastDelim, start)

        if (start != -1 && end != -1) {
            val newNotes = currentNotes.substring(0, start + firstDelim.length) +
                    eText.text.toString() +
                    currentNotes.substring(end)
            notesPref.setValue(newNotes)
        }
    }

    /**
     * Handles loading and updating notes for the current element.
     *
     * Ensures only one TextWatcher is attached and always operates on the latest notes string.
     */
    private fun handleNotes(elementCode: String, eText: EditText) {
        // Save previous notes before switching to new element
        saveCurrentNotes()

        // Update tracking variables
        currentElementCode = elementCode
        notesEditText = eText

        val notesPref = NotesPreference(this)
        val firstDelim = "<$elementCode>"
        val lastDelim = "</$elementCode>"

        // Remove old watcher before updating text and attaching new one
        notesTextWatcher?.let { eText.removeTextChangedListener(it) }

        val notesPrefValue = notesPref.getValue()
        val p1 = notesPrefValue.indexOf(firstDelim)
        val p2 = notesPrefValue.indexOf(lastDelim, p1)
        val note = if (p1 != -1 && p2 != -1) {
            notesPrefValue.substring(p1 + firstDelim.length, p2)
        } else {
            getString(R.string.notes_placeholder)
        }

        eText.setText(note)

        notesTextWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                // Use latest value each time
                val currentNotes = notesPref.getValue()
                val start = currentNotes.indexOf(firstDelim)
                val end = currentNotes.indexOf(lastDelim, start)
                if (start != -1 && end != -1) {
                    val newNotes = currentNotes.substring(0, start + firstDelim.length) +
                            (s ?: "") +
                            currentNotes.substring(end)
                    notesPref.setValue(newNotes)

                    // Request sync with debouncing
                    NotesSyncManager.requestSync(this@InfoExtension) { status ->
                        updateSyncStatusUI(status)
                    }
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }
        eText.addTextChangedListener(notesTextWatcher)
    }

    /**
     * Update the sync status indicator UI based on current sync status.
     */
    private fun updateSyncStatusUI(status: NotesSyncManager.SyncStatus) {
        // Always post UI work to main thread; find view lazily if not set
        mainScope.launch(Dispatchers.Main) {
            val view = notesSyncStatusView ?: run {
                // attempt to find the view from the current activity layout
                val v = try {
                    findViewById<AppCompatImageView>(R.id.notes_sync_status)
                } catch (e: Exception) {
                    null
                }
                notesSyncStatusView = v
                v
            } ?: return@launch

            when (status) {
                NotesSyncManager.SyncStatus.NOT_ELIGIBLE -> {
                    // Not logged in or no Pro/Pro+ version
                    view.setBackgroundResource(R.drawable.ic_no_sync)
                    view.visibility = View.VISIBLE
                }
                NotesSyncManager.SyncStatus.SYNCING -> {
                    // Currently syncing
                    view.setBackgroundResource(R.drawable.ic_cloud_sync)
                    view.visibility = View.VISIBLE
                }
                NotesSyncManager.SyncStatus.SYNCED -> {
                    // Successfully synced
                    view.setBackgroundResource(R.drawable.ic_cloud_done)
                    view.visibility = View.VISIBLE
                }
                NotesSyncManager.SyncStatus.ERROR -> {
                    // Error during sync - show no sync icon
                    view.setBackgroundResource(R.drawable.ic_no_sync)
                    view.visibility = View.VISIBLE
                }
            }
        }
    }

    /**
     * Loads the element image, which is hosted per element and named after the English element
     * name (e.g. "Aluminium.jpg"). Elements without an image on the server fall back to the
     * "No Image" display.
     */
    private fun loadImage(englishName: String?, rootView: View = findViewById(android.R.id.content)) {
        val imageView = rootView.findViewById<ImageView>(R.id.element_image) ?: return
        val noImage = rootView.findViewById<TextView>(R.id.no_img)
        val progressBar = rootView.findViewById<ProgressBar>(R.id.pro_bar)

        // Reset to the loading state before starting a new request
        rootView.findViewById<TextView>(R.id.ldn_text)?.visibility = View.GONE
        noImage?.visibility = View.GONE
        progressBar?.visibility = View.VISIBLE
        imageView.visibility = View.VISIBLE

        if (englishName.isNullOrBlank() || englishName == "---") {
            showNoImage(imageView, noImage, progressBar)
            return
        }

        // The files are named after the English element name; capitalise defensively since a few
        // entries in elements_en.json are authored lower case (e.g. "tennessine").
        val fileName = englishName.trim().replaceFirstChar { it.uppercase() }
        val imageUrl = ELEMENT_IMAGE_BASE_URL + fileName + ELEMENT_IMAGE_EXTENSION
        Glide.with(this)
            .load(imageUrl)
            .listener(object : RequestListener<Drawable> {
                override fun onLoadFailed(
                    e: GlideException?,
                    model: Any?,
                    target: Target<Drawable>,
                    isFirstResource: Boolean
                ): Boolean {
                    Pasteur.info(TAG, "No element image available at $imageUrl")
                    showNoImage(imageView, noImage, progressBar)
                    return true // We handle the failure state ourselves
                }

                override fun onResourceReady(
                    resource: Drawable,
                    model: Any,
                    target: Target<Drawable>,
                    dataSource: DataSource,
                    isFirstResource: Boolean
                ): Boolean {
                    progressBar?.visibility = View.GONE
                    noImage?.visibility = View.GONE
                    imageView.visibility = View.VISIBLE
                    return false
                }
            })
            .into(imageView)
    }

    /**
     * Shows the "No Image" placeholder in place of the element image.
     */
    private fun showNoImage(imageView: ImageView, noImage: TextView?, progressBar: ProgressBar?) {
        imageView.setImageDrawable(null)
        imageView.visibility = View.GONE
        progressBar?.visibility = View.GONE
        noImage?.let { Utils.fadeInAnim(it, 150) }
    }

    /**
     * Shows the element's emission lines, or says that there are none.
     */
    private fun loadSp(url: String?, rootView: View = findViewById(android.R.id.content)) {
        val symbol = url.orEmpty()
        val hasSpectrum = EmissionSpectrumUrl.exists(this, symbol)
        val lines = rootView.findViewById<ImageView>(R.id.sp_img)
        lines.visibility = if (hasSpectrum) View.VISIBLE else View.GONE
        rootView.findViewById<TextView>(R.id.sp_none).visibility = if (hasSpectrum) View.GONE else View.VISIBLE
        if (!hasSpectrum) return
        Picasso.get().load(EmissionSpectrumUrl.of(symbol)).into(lines)
        rootView.findViewById<ImageView>(R.id.sp_img_detail)?.let {
            Picasso.get().load(EmissionSpectrumUrl.of(symbol)).into(it)
        }
    }

    /**
     * Extension function to convert a String to an Editable.
     */
    fun String.toEditable(): Editable = Editable.Factory.getInstance().newEditable(this)
    /**
     * Loads the atom model into the UI using local drawing.
     */
    private fun loadModelView(shellData: String?, symbol: String?, rootView: View = findViewById(android.R.id.content)) {
        rootView.findViewById<com.jlindemann.science.views.ElectronShellView>(R.id.shell_model_view)?.let {
            it.setShellData(shellData ?: "", symbol ?: "")
        }
    }

    /**
     * Sets up Wikipedia button to open a custom tab with the provided URL.
     */
    fun wikiListener(url: String?, rootView: View = findViewById(android.R.id.content)) {
        val clickListener = View.OnClickListener {
            val PACKAGE_NAME = "com.android.chrome"
            val customTabBuilder = CustomTabsIntent.Builder()
            customTabBuilder.setToolbarColor(ContextCompat.getColor(this, R.color.colorLightPrimary))
            customTabBuilder.setSecondaryToolbarColor(ContextCompat.getColor(this, R.color.colorLightPrimary))
            customTabBuilder.setShowTitle(true)

            val CustomTab = customTabBuilder.build()
            val intent = CustomTab.intent
            intent.data = Uri.parse(url)

            val packageManager = packageManager
            val resolveInfoList = packageManager.queryIntentActivities(
                CustomTab.intent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            for (resolveInfo in resolveInfoList) {
                val packageName = resolveInfo.activityInfo.packageName
                if (TextUtils.equals(packageName, PACKAGE_NAME))
                    CustomTab.intent.setPackage(PACKAGE_NAME)
            }
            try {
                CustomTab.intent.data?.let { it1 -> CustomTab.launchUrl(this, it1) }
            } catch (e: IOException) {
                ToastUtil.showToast(this, "Error Code: 11001")
            }
        }
        rootView.findViewById<MaterialButton>(R.id.wikipedia_btn)?.setOnClickListener(clickListener)
        rootView.findViewById<ImageView>(R.id.wikipedia_description)?.setOnClickListener(clickListener)
    }

    /**
     * Fills the favorite bar with the properties the user has chosen, for the element [rootView] shows.
     */
    fun favoriteBarSetup(rootView: View = findViewById(android.R.id.content)) {
        val items = rootView.findViewById<LinearLayout>(R.id.favorite_items) ?: return
        val element = items.getTag(R.id.favorite_items) as? JSONObject ?: return
        val pro = EntitlementManager.hasAnyPro(this)
        items.removeAllViews()
        FavoriteBar.keys(this).mapNotNull(FavoriteBar::property).forEach { property ->
            val item = layoutInflater.inflate(R.layout.favorite_bar_item, items, false)
            item.findViewById<TextView>(R.id.favorite_label).text = getString(property.label).trimEnd(':', '：', ' ') + ":"
            val value = item.findViewById<TextView>(R.id.favorite_value)
            if (property.pro && !pro) {
                // Chosen while the plan had it, or on another device
                value.setText(R.string.requires_pro)
                item.setOnClickListener { startActivity(Intent(this, ProActivity::class.java)) }
            } else {
                value.text = favoriteValue(property.key, element.optString(property.field, "---"))
            }
            items.addView(item)
        }
    }

    /** A value as its own card shows it. */
    private fun favoriteValue(key: String, value: String): String = when (key) {
        "ElementDensity", "ElectronConfiguration", "IonCharge" -> formatSuperscript(value)
        "SuperconductingPoint" -> if (value == "---") value else "$value K"
        else -> value
    }

    /** Puts the cards below the overview in the order the user has chosen. */
    fun cardOrderSetup(rootView: View = findViewById(android.R.id.content)) {
        val views = CardOrder.cards(this).mapNotNull { rootView.findViewById<View>(it.view) }
        val parent = views.firstOrNull()?.parent as? ViewGroup ?: return
        val first = views.minOf(parent::indexOfChild)
        if (views == List(views.size) { parent.getChildAt(first + it) }) return
        views.forEach(parent::removeView)
        views.forEachIndexed { i, view -> parent.addView(view, first + i) }
    }

    /**
     * One abundance row's text, with its unit.
     *
     * The nine reservoirs are stored inconsistently: most are bare numbers, `meteorites` and
     * `human_body` write their unit into the value, and several elements have no reading at all —
     * as `"---"`, as an absent key, or as a JSON null. Each row used to concatenate a hardcoded
     * unit onto `optString(key, "N/A")` unconditionally, which produced `"8400 mg/kg mg/kg"`,
     * `"N/A mg/kg (ppm)"`, `"--- mg/kg"`, and — because `optString` hands back `"null"` rather
     * than the fallback for `JSONObject.NULL` — `"null (atoms per 10^6 atoms of silicon)"`.
     *
     * The unit now comes from [FieldRegistry], the same table the AI agent answers from, so the
     * two surfaces cannot state different units for the same figure.
     */
    private fun abundanceText(jsonObject: JSONObject, jsonKey: String): String {
        val absent = "---"
        val spec = FieldRegistry.byJsonKey[jsonKey] ?: return absent
        if (jsonObject.isNull(jsonKey)) return absent
        val raw = jsonObject.opt(jsonKey) ?: return absent
        return when (val value = ValueParser.parse(raw, spec)) {
            is FieldValue.Num -> spec.displayWithUnit(value.quantity) { getString(it) }
            is FieldValue.Trace -> getString(R.string.ai_value_trace)
            is FieldValue.Text -> value.raw
            else -> absent
        }
    }

    /**
     * Formats a string with superscript Unicode characters for display.
     */
    fun formatSuperscript(text: String): String {
        val superscriptMap = mapOf(
            '0' to '\u2070',
            '1' to '\u00B9',
            '2' to '\u00B2',
            '3' to '\u00B3',
            '4' to '\u2074',
            '5' to '\u2075',
            '6' to '\u2076',
            '7' to '\u2077',
            '8' to '\u2078',
            '9' to '\u2079',
            '+' to '\u207A',
            '-' to '\u207B'
        )
        val regex = Regex("""\^(\d?)(\+|\-)?""")
        return regex.replace(text) {
            val numberPart = it.groupValues[1]
            val signPart = it.groupValues[2]
            val superscriptNumber =
                numberPart.map { char -> superscriptMap[char] ?: char }.joinToString("")
            val superscriptSign = superscriptMap[signPart.firstOrNull()] ?: ""
            superscriptNumber + superscriptSign
        }
    }

    // resolve an attribute color (returns either resolved color resource or typed value data)
    /**
     * Resolves the color of the given attribute.
     */
    fun resolveAttrColor(context: Context, @AttrRes attr: Int): Int {
        val tv = TypedValue()
        return if (context.theme.resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) ContextCompat.getColor(context, tv.resourceId) else tv.data
        } else {
            Color.TRANSPARENT // fallback
        }
    }

    fun TextView.setLockedText(
        @StringRes textRes: Int,
        @DrawableRes lockDrawableRes: Int = R.drawable.ic_lock,
        @DimenRes paddingRes: Int = R.dimen.padding_small,
        @AttrRes colorAttr: Int = R.attr.colorError
    ) {
        text = context.getString(textRes)

        // get & tint drawable
        val color = resolveAttrColor(context, colorAttr)
        val drawable = ContextCompat.getDrawable(context, lockDrawableRes)
            ?.mutate()
            ?.let { DrawableCompat.wrap(it) }
            ?.also { DrawableCompat.setTint(it, color) }

        // set start compound drawable (RTL-aware)
        setCompoundDrawablesRelativeWithIntrinsicBounds(drawable, null, null, null)

        compoundDrawablePadding = context.resources.getDimensionPixelSize(paddingRes)
    }

    /**
     * Increments achievement progress for the user.
     */
    private fun updateAchievementProgress(increment: Int) {
        val achievements = ArrayList<Achievement>()
        AchievementModel.getList(this, achievements)
        val ids = listOf(1, 2, 3, 4)
        ids.forEach { id ->
            achievements.find { it.id == id }?.incrementProgress(this, increment)
        }
    }

    /**
     * Increments stats for elements viewed.
     */
    private fun updateStats() {
        val statistics = java.util.ArrayList<Statistics>()
        StatisticsModel.getList(this, statistics)
        statistics.find { it.id == 1 }?.incrementProgress(this, 1)
    }
}