package com.pico.theelectricfactory.vibelab

import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.theelectricfactory.vibelab.content.FullSpaceStage
import com.pico.theelectricfactory.vibelab.theme.VibeLabTheme

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // The app's only container, and its default: it opens at launch, so the app starts in full space and
        // never has anything in shared space. Its id and style are set in the manifest.
        DefaultStage { VibeLabTheme { FullSpaceStage() } }
    }
