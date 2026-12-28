package industries.angelic.vintageresourcify.gui.pack;

import java.io.File;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Merge repository changes into a screen's draft. All lists use visible order (highest priority first). */
public final class ResourcePackSelection {

    private ResourcePackSelection() {}

    public static Set<File> reconcile(List<File> previous, List<File> draft, List<File> applied, Set<File> present) {
        Set<File> result = new LinkedHashSet<>(applied);
        if (!previous.equals(draft)) {
            Set<File> old = new HashSet<>(previous);
            Set<File> current = new HashSet<>(applied);
            // Browser Enable adds to the top. Keep pending removals, additions and reordering below it.
            result.removeAll(old);
            for (File file : draft) {
                if (!old.contains(file) || current.contains(file)) result.add(file);
            }
        }
        result.retainAll(present);
        return result;
    }
}
