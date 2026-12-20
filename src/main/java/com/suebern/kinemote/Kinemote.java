package com.suebern.kinemote;

import com.suebern.kinemote.command.KinemoteCommand;
import com.suebern.kinemote.emote.EmoteRegistry;
import com.suebern.kinemote.sched.Sched;
import com.suebern.kinemote.lang.Lang;
import org.bukkit.plugin.java.JavaPlugin;

public final class Kinemote extends JavaPlugin {
    @Override
    public void onEnable() {
        Sched.init(this);
        saveDefaultConfig();
        Lang.load(getConfig().getString("language", "en"), getDataFolder(), getLogger());
        EmoteRegistry.start(this);
        EmoteRegistry.get().reload();
        KinemoteCommand.register(this);
        getLogger().info("Kinemote " + getPluginMeta().getVersion() + " ready.");
    }

    @Override
    public void onDisable() {
        EmoteRegistry.shutdown();
    }
}
