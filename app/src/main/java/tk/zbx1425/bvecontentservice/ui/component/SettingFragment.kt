//  This file is part of BVE Content Service Client (BCSC).
//
//  BCSC is free software: you can redistribute it and/or modify
//  it under the terms of the GNU General Public License as published by
//  the Free Software Foundation, either version 3 of the License, or
//  (at your option) any later version.
//
//  BCSC is distributed in the hope that it will be useful,
//  but WITHOUT ANY WARRANTY; without even the implied warranty of
//  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//  GNU General Public License for more details.
//
//  You should have received a copy of the GNU General Public License
//  along with BCSC.  If not, see <https://www.gnu.org/licenses/>.

package tk.zbx1425.bvecontentservice.ui.component

import android.os.Bundle
import android.widget.Toast
import androidx.preference.*
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.io.PackListManager
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.log.L4jConfig
import tk.zbx1425.bvecontentservice.io.network.ImageLoader
import java.io.File

class SettingFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.preferences)
        val popularitySort = findPreference<SwitchPreference>("popSort")!!
        val cacheSizeLimit = findPreference<EditTextPreference>("cacheSize")!!
        cacheSizeLimit.setOnPreferenceChangeListener { _: Preference, any: Any ->
            if (any.toString() != "" && any.toString().matches(Regex("\\d*"))) {
                true
            } else {
                Toast.makeText(
                    ApplicationContext.context, String.format(
                        resources.getString(
                            R.string.pref_disklru_err
                        ), any.toString()
                    ), Toast.LENGTH_SHORT
                ).show()
                false
            }
        }
        popularitySort.setOnPreferenceChangeListener { _: Preference, any: Any ->
            PackListManager.populate(any as Boolean)
            true
        }
        updateElements()
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        when (preference.key) {
            "fontSize" -> {
                val fontSizePref = findPreference<SeekBarPreference>("fontSize")!!
                fontSizePref.value = 100
            }
            /* "useIndexServer", "englishName", "useSourceSpider", "allPacks" -> { */
            "useIndexServer", "englishName" -> {
                updateElements()
            }
            "clearTemp" -> {
                PackLocalManager.flushCache()
                ImageLoader.initCache()
                File(L4jConfig.logFile).delete()
                Toast.makeText(
                    ApplicationContext.context,
                    R.string.info_clear_temp,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        return super.onPreferenceTreeClick(preference)
    }

    fun updateElements() {
        val useIndex = findPreference<SwitchPreference>("useIndexServer")!!
        //val indexServerTextBox = findPreference<EditTextPreference>("indexServers")!!
        //val useSpiderSwitch = findPreference<SwitchPreference>("useSourceSpider")!!
        //val allPacksSwitch = findPreference<SwitchPreference>("allPacks")!!
        val sourceServerTextBox = findPreference<EditTextPreference>("sourceServers")!!
        //val popularitySort = findPreference<SwitchPreference>("popSort")!!
        //indexServerTextBox.isEnabled = useIndex.isChecked
        //useSpiderSwitch.isEnabled = useIndex.isChecked
        sourceServerTextBox.isEnabled = !useIndex.isChecked
        //popularitySort.isEnabled = !allPacksSwitch.isChecked
    }

}