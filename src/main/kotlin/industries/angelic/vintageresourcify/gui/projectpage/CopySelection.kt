package industries.angelic.vintageresourcify.gui.projectpage

import industries.angelic.vintageresourcify.util.InstalledPackLookup.Install
import java.io.File

/** A release can have several local copies, even two with the same filename and parent name. */
internal class CopySelection(val files: List<Install>, preferred: Install? = null) {
    val labels: List<String>
    var selected = preferred?.takeIf { it in files } ?: files.firstOrNull()
        private set

    init {
        val paths = files.map { it.file.absoluteFile.normalize().toPath() }
        var common = paths.firstOrNull()?.parent
        for (path in paths) {
            while (common != null && !path.startsWith(common)) common = common.parent
        }
        labels = paths.map { (common?.relativize(it) ?: it).toString().replace(File.separatorChar, '/') }
    }

    fun label(copy: Install) = labels[files.indexOf(copy)]
    fun select(copy: Install) {
        require(copy in files)
        selected = copy
    }
}
