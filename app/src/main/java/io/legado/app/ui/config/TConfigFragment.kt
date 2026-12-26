package io.legado.app.ui.config

import android.os.Bundle
import android.view.View
import io.legado.app.R
import io.legado.app.lib.prefs.fragment.PreferenceFragment
import io.legado.app.lib.theme.primaryColor
import io.legado.app.utils.setEdgeEffectColor

/**
 * T管理：集中放置书架和书脊相关的自定义外观选项。
 */
class TConfigFragment : PreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.pref_config_t)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.setTitle(R.string.t_manage)
        listView.setEdgeEffectColor(primaryColor)
    }

}
