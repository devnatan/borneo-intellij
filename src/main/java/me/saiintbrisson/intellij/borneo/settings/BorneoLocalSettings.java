package me.saiintbrisson.intellij.borneo.settings;

import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.externalSystem.settings.AbstractExternalSystemLocalSettings;
import com.intellij.openapi.project.Project;
import me.saiintbrisson.intellij.borneo.BorneoConstants;
import org.jetbrains.annotations.NotNull;

@com.intellij.openapi.components.State(name = "BorneoLocalSettings", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public class BorneoLocalSettings extends AbstractExternalSystemLocalSettings<AbstractExternalSystemLocalSettings.State> {
    public BorneoLocalSettings(@NotNull Project project) {
        super(BorneoConstants.SYSTEM_ID, project);
    }
}
