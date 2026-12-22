package com.ispepelitel.actionscheduler.client;

import com.ispepelitel.actionscheduler.editor.EditorScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** "Configure" button in the Mods list opens the editor (only loaded when Mod Menu is installed). */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new EditorScreen(ActionSchedulerClient.session(), parent);
    }
}
