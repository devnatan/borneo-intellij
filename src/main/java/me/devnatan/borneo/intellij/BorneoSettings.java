package me.devnatan.borneo.intellij;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.externalSystem.settings.AbstractExternalSystemSettings;
import com.intellij.openapi.externalSystem.settings.ExternalSystemSettingsListener;
import com.intellij.openapi.project.Project;
import me.devnatan.borneo.intellij.settings.BorneoProjectSettings;
import me.devnatan.borneo.intellij.settings.BorneoSettingsListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@State(name = "BorneoSettings", storages = @Storage("borneo.xml"))
public class BorneoSettings
        extends AbstractExternalSystemSettings<BorneoSettings, BorneoProjectSettings, BorneoSettingsListener>
        implements PersistentStateComponent<BorneoSettingsState> {

    public BorneoSettings(@NotNull Project project) {
        super(BorneoSettingsListener.TOPIC, project);
    }

    @Override
    public void subscribe(@NotNull ExternalSystemSettingsListener<BorneoProjectSettings> listener,
                          @NotNull com.intellij.openapi.Disposable parentDisposable) {
        var connection = getProject().getMessageBus().connect(parentDisposable);
        connection.subscribe(BorneoSettingsListener.TOPIC, new BorneoSettingsListener() {
            @Override
            public void onProjectRenamed(@NotNull String oldName, @NotNull String newName) {
                listener.onProjectRenamed(oldName, newName);
            }

            @Override
            public void onProjectsLinked(@NotNull java.util.Collection<BorneoProjectSettings> settings) {
                listener.onProjectsLinked(settings);
            }

            @Override
            public void onProjectsUnlinked(@NotNull java.util.Set<String> linkedProjectPaths) {
                listener.onProjectsUnlinked(linkedProjectPaths);
            }

            @Override
            public void onBulkChangeStart() {
                listener.onBulkChangeStart();
            }

            @Override
            public void onBulkChangeEnd() {
                listener.onBulkChangeEnd();
            }
        });
    }

    @Override
    protected void copyExtraSettingsFrom(@NotNull BorneoSettings settings) {
    }

    @Override
    protected void checkSettings(@NotNull BorneoProjectSettings old, @NotNull BorneoProjectSettings current) {
    }

    @Nullable
    @Override
    public BorneoSettingsState getState() {
        BorneoSettingsState state = new BorneoSettingsState();
        fillState(state);
        return state;
    }

    @Override
    public void loadState(@NotNull BorneoSettingsState state) {
        super.loadState(state);
    }
}
