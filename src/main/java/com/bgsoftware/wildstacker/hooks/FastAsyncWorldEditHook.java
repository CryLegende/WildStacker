package com.bgsoftware.wildstacker.hooks;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.fastasyncworldedit.core.configuration.Settings;

/**
 * FastAsyncWorldEdit removes dropped items when too many of them spawn in a tick, stacks included.
 * Only load this class when FastAsyncWorldEdit is enabled.
 */
public final class FastAsyncWorldEditHook {

    private FastAsyncWorldEditHook() {
    }

    public static void disableItemsLimiter() {
        Settings.settings().TICK_LIMITER.ITEMS = Integer.MAX_VALUE;
        WildStackerPlugin.log("");
        WildStackerPlugin.log("Detected FastAsyncWorldEdit - Disabling ticks limiter for items...");
    }

}
