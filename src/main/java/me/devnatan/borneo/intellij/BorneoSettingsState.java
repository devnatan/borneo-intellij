package me.devnatan.borneo.intellij;

import com.intellij.openapi.externalSystem.settings.AbstractExternalSystemSettings;
import com.intellij.util.xmlb.annotations.XCollection;
import me.devnatan.borneo.intellij.settings.BorneoProjectSettings;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashSet;
import java.util.Set;

public class BorneoSettingsState implements AbstractExternalSystemSettings.State<BorneoProjectSettings> {
    private Set<BorneoProjectSettings> projectSettings = new LinkedHashSet<>();

    @Override
    @XCollection(elementTypes = BorneoProjectSettings.class)
    public @NotNull Set<BorneoProjectSettings> getLinkedExternalProjectsSettings() {
        return projectSettings;
    }

    @Override
    public void setLinkedExternalProjectsSettings(@NotNull Set<BorneoProjectSettings> settings) {
        projectSettings = new LinkedHashSet<>(settings);
    }
}
