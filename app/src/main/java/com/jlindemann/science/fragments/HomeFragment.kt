package com.jlindemann.science.fragments

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.jlindemann.science.R
import com.jlindemann.science.activities.ElementInfoActivity
import com.jlindemann.science.activities.MainActivity
import com.jlindemann.science.model.Achievement
import com.jlindemann.science.model.AchievementModel
import com.jlindemann.science.model.Element
import com.jlindemann.science.model.ElementModel
import com.jlindemann.science.preferences.ElementSendAndLoad
import com.jlindemann.science.preferences.ProVersion
import com.jlindemann.science.preferences.ThemePreference
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.ToastUtil
import com.jlindemann.science.utils.Utils
import com.jlindemann.science.utils.WideScreen
import com.otaliastudios.zoom.ZoomLayout
import java.io.IOException

class HomeFragment : BaseFragment() {

    private companion object {
        /** The navigation rail beside the table, in dp. */
        const val RAIL_WIDTH = 80
        /** How much larger the text of a smaller table is than the table. */
        const val TABLE_TEXT = 1.1f

        const val STATE_SHOWN = "shown"
        const val SHOWN_NAME = "name"
        const val SHOWN_GROUPS = "groups"
        const val SHOWN_ELECTRO = "electro"
    }

    private var elementList = ArrayList<Element>()

    /** What the tiles show under the symbols: one of the above, or the key of a value in the elements' data. */
    private var shown = SHOWN_NAME
    private var isScrollViewRaised = false
    private val scrollHandler = Handler(Looper.getMainLooper())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return tableInflater(inflater).inflate(R.layout.fragment_home, container, false)
    }

    /**
     * Where the window is wide enough, the whole table is laid out to fit beside the navigation rail: everything in
     * it smaller by the same amount, its text a little less so. Elsewhere it keeps its size and scrolls.
     */
    private fun tableInflater(inflater: LayoutInflater): LayoutInflater {
        val window = resources.configuration
        val rail = if (WideScreen.usesRail(window.screenWidthDp)) RAIL_WIDTH else 0
        val scale = WideScreen.tableScale(window.screenWidthDp - rail)
        if (scale == 1f) return inflater
        val smaller = Configuration(window).apply {
            densityDpi = (window.densityDpi * scale).toInt()
            fontScale = window.fontScale * TABLE_TEXT
        }
        val theme = if (isDarkTheme()) R.style.AppThemeDark else R.style.AppTheme
        return inflater.cloneInContext(ContextThemeWrapper(requireContext().createConfigurationContext(smaller), theme))
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        ElementModel.getList(elementList, requireContext())
        
        setupPeriodicTable(view)
        scrollAdapter(view)
        shown = savedInstanceState?.getString(STATE_SHOWN) ?: SHOWN_NAME
        show(view)

        // Initial refresh
        Handler(Looper.getMainLooper()).postDelayed({
            if (isAdded) show(view)
        }, 250)
    }

    /** What was chosen stays when the device is turned or unfolded. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SHOWN, shown)
    }

    private fun show(view: View) = when (val key = shown) {
        SHOWN_NAME -> initName(view, elementList)
        SHOWN_GROUPS -> initGroups(view, elementList)
        SHOWN_ELECTRO -> initElectro(view, elementList, "element_electronegativty")
        else -> initTableChange(view, elementList, key)
    }

    private fun setupPeriodicTable(view: View) {
        for (item in elementList) {
            val resID = resources.getIdentifier("${item.elementKey}_btn", "id", requireContext().packageName)
            view.findViewById<View>(resID)?.apply {
                foreground = ContextCompat.getDrawable(requireContext(), R.drawable.t_ripple)
                setOnClickListener {
                    ElementSendAndLoad(requireContext()).setValue(item.elementKey)
                    startActivity(Intent(requireContext(), ElementInfoActivity::class.java))
                }
            }
        }
    }

    private fun scrollAdapter(view: View) {
        val zoomLay = view.findViewById<ZoomLayout>(R.id.scrollView)
        val yScroll = view.findViewById<ScrollView>(R.id.leftBar)
        val xScroll = view.findViewById<HorizontalScrollView>(R.id.topBar)
        val raisePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 32f, resources.displayMetrics).toInt()

        val runnable = object : Runnable {
            override fun run() {
                if (!isAdded) return
                
                if (zoomLay.zoom < 1) {
                    yScroll.visibility = View.INVISIBLE
                    xScroll.visibility = View.INVISIBLE
                    if (!isScrollViewRaised) {
                        val params = zoomLay.layoutParams as ViewGroup.MarginLayoutParams
                        params.topMargin = (params.topMargin - raisePx).coerceAtLeast(0)
                        zoomLay.layoutParams = params
                        isScrollViewRaised = true
                    }
                } else {
                    yScroll.visibility = View.VISIBLE
                    xScroll.visibility = View.VISIBLE
                    if (isScrollViewRaised) {
                        val params = zoomLay.layoutParams as ViewGroup.MarginLayoutParams
                        params.topMargin = params.topMargin + raisePx
                        zoomLay.layoutParams = params
                        isScrollViewRaised = false
                    }
                }
                yScroll.scrollTo(0, -zoomLay.panY.toInt())
                xScroll.scrollTo(-zoomLay.panX.toInt(), 0)
                scrollHandler.postDelayed(this, 16)
            }
        }
        scrollHandler.post(runnable)
    }

    fun initName(view: View, list: ArrayList<Element>) {
        shown = SHOWN_NAME
        val themePrefValue = ThemePreference(requireContext()).getValue()
        
        for (item in list) {
            val name = item.elementKey
            val textResId = resources.getIdentifier("${name}_text", "id", requireContext().packageName)
            val btnResId = resources.getIdentifier("${name}_btn", "id", requireContext().packageName)

            val textView = view.findViewById<TextView>(textResId) ?: continue
            val btnView = view.findViewById<TextView>(btnResId) ?: continue
            
            val jsonObject = ElementDataLoader.loadElementData(requireContext(), name)
            textView.text = jsonObject?.optString("element", "---") ?: "---"

            if (themePrefValue == 100) {
                if ((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES) {
                    btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_dark))
                } else {
                    btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_light))
                }
            } else if (themePrefValue == 1) {
                btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_dark))
            } else {
                btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_light))
            }
        }
    }

    fun initElectro(view: View, list: ArrayList<Element>, jsonName: String) {
        shown = SHOWN_ELECTRO
        val themePrefValue = ThemePreference(requireContext()).getValue()

        for (item in list) {
            val name = item.elementKey
            val resID = resources.getIdentifier("${name}_text", "id", requireContext().packageName)
            val iText = view.findViewById<TextView>(resID) ?: continue
            try {
                val jsonObject = ElementDataLoader.loadElementData(requireContext(), name)
                iText.text = jsonObject?.optString(jsonName, "---") ?: "---"
            } catch (e: Exception) { }
            val textResId = resources.getIdentifier("${name}_text", "id", requireContext().packageName)
            val btnResId = resources.getIdentifier("${name}_btn", "id", requireContext().packageName)

            val textView = view.findViewById<TextView>(textResId) ?: continue
            val btnView = view.findViewById<TextView>(btnResId) ?: continue

            val jsonObject = ElementDataLoader.loadElementData(requireContext(), name)
            textView.text = jsonObject?.optString("element", "---") ?: "---"
            if (item.electro == 0.0) {
                iText.text = "---"
            } else {
                iText.text = (item.electro).toString()
            }

            if (item.electro == 0.0) {
                if (themePrefValue == 100) {
                    if ((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES) {
                        btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_dark))
                    } else {
                        btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_light))
                    }
                } else if (themePrefValue == 1) {
                    btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_dark))
                } else {
                    btnView.background.setTint(ContextCompat.getColor(requireContext(), R.color.element_box_light))
                }
            } else {
                if (item.electro > 1) {
                    btnView.background.setTint(Color.argb(255, 255, 225.div(item.electro).toInt(), 0))
                } else {
                    btnView.background.setTint(Color.argb(255, 255, 214, 0))
                }
            }
        }
    }
    
    /** The tile's own colour, in the theme chosen in Settings. */
    private fun tileColor(): Int =
        ContextCompat.getColor(requireContext(), if (isDarkTheme()) R.color.element_box_dark else R.color.element_box_light)

    private fun isDarkTheme(): Boolean = when (ThemePreference(requireContext()).getValue()) {
        100 -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        1 -> true
        else -> false
    }

    /**
     * Element Groups: the group under the symbol and its colour on the tile, mixed with the tile's own as on the
     * website (55 %, in dark mode 45 %) so that the text stays readable.
     */
    fun initGroups(view: View, list: ArrayList<Element>) {
        initTableChange(view, list, "element_group")
        shown = SHOWN_GROUPS
        val tile = tileColor()
        val share = if (isDarkTheme()) 0.45f else 0.55f
        for (item in list) {
            val btnResId = resources.getIdentifier("${item.elementKey}_btn", "id", requireContext().packageName)
            val btnView = view.findViewById<TextView>(btnResId) ?: continue
            btnView.background.setTint(ColorUtils.blendARGB(tile, groupColor(item.number), share))
        }
    }

    /** The colour of an element's group. By number, as the data names the groups in the app's language. */
    private fun groupColor(number: Int): Int = when (number) {
        3, 11, 19, 37, 55, 87 -> Color.rgb(255, 102, 102) // alkali metals
        4, 12, 20, 38, 56, 88 -> Color.rgb(255, 195, 112) // alkaline earth metals
        in 57..71 -> Color.rgb(245, 197, 167) // lanthanoids
        in 89..103 -> Color.rgb(230, 138, 92) // actinoids
        5, 14, 32, 33, 51, 52, 84 -> Color.rgb(184, 184, 136) // metalloids
        9, 17, 35, 53, 85, 117 -> Color.rgb(156, 196, 239) // halogens
        2, 10, 18, 36, 54, 86, 118 -> Color.rgb(97, 193, 193) // noble gases
        1, 6, 7, 8, 15, 16, 34 -> Color.rgb(129, 199, 132) // other nonmetals
        13, 31, 49, 50, 81, 82, 83 -> Color.rgb(174, 174, 174) // post-transition metals
        else -> Color.rgb(225, 168, 166) // transition metals
    }

    fun initTableChange(view: View, list: ArrayList<Element>, jsonName: String) {
        shown = jsonName
        val tile = tileColor()
        for (item in list) {
            val name = item.elementKey
            // Back to the plain tile: Electronegativity and Element Groups colour it.
            val btnResId = resources.getIdentifier("${name}_btn", "id", requireContext().packageName)
            view.findViewById<TextView>(btnResId)?.background?.setTint(tile)
            val resID = resources.getIdentifier("${name}_text", "id", requireContext().packageName)
            val iText = view.findViewById<TextView>(resID) ?: continue
            try {
                val jsonObject = ElementDataLoader.loadElementData(requireContext(), name)
                iText.text = jsonObject?.optString(jsonName, "---") ?: "---"
            } catch (e: Exception) { }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        scrollHandler.removeCallbacksAndMessages(null)
    }
}
