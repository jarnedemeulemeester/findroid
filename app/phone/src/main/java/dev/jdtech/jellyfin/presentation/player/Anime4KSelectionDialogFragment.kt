package dev.jdtech.jellyfin.presentation.player

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.jdtech.jellyfin.R as PhoneR
import dev.jdtech.jellyfin.player.local.R
import dev.jdtech.jellyfin.player.local.mpv.Anime4KMode
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel
import java.lang.IllegalStateException

class Anime4KSelectionDialogFragment(
    private val viewModel: PlayerViewModel,
    private val onSelected: () -> Unit,
) : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val modes = Anime4KMode.entries

        return activity?.let { activity ->
            val builder = MaterialAlertDialogBuilder(activity)
            val adapter =
                object :
                    ArrayAdapter<CharSequence>(
                        builder.context,
                        PhoneR.layout.anime4k_mode_item,
                        modes.map { getText(it.nameRes) },
                    ) {
                    // The list measures its items before they know their layout direction, and then
                    // ignores the width of the radio button. The dialog is too short if that makes
                    // the text wrap.
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup) =
                        super.getView(position, convertView, parent).apply {
                            layoutDirection = parent.layoutDirection
                        }
                }
            builder.setTitle(getString(R.string.select_anime4k_mode)).setSingleChoiceItems(
                adapter,
                modes.indexOf(viewModel.anime4KMode),
            ) { dialog, which ->
                viewModel.selectAnime4KMode(modes[which])
                onSelected()
                dialog.dismiss()
            }
            builder.create()
        } ?: throw IllegalStateException("Activity cannot be null")
    }

    override fun onDestroy() {
        super.onDestroy()
        // Fix for hiding the system bars on API < 30
        activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
