package info.xcharlottex.sentinelanticheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import io.papermc.paper.ban.BanListType;
import org.bukkit.BanEntry;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class SentinelAnticheat extends JavaPlugin implements Listener {

    private static final long JOIN_MESSAGE_DELAY = 40L;

    private Settings settings;
    private Flags flags;
    private Punishments punishments;
    private Discord discord;
    private Database database;
    private Evidence evidence;
    private Lag lag;
    private Bedrock bedrock;
    private AntiXray antiXray;
    private Setbacks setbacks;
    private StaffTools staffTools;
    private Replays replays;
    private ReplayViewer replayViewer;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
        discord = new Discord(this);
        database = new Database(this);
        evidence = new Evidence(this);
        bedrock = new Bedrock(this);
        getServer().getPluginManager().registerEvents(bedrock, this);
        bedrock.start();
        setbacks = new Setbacks(this);
        staffTools = new StaffTools(this);
        replays = new Replays(this);
        replayViewer = new ReplayViewer(this);
        UpdateChecker updates = new UpdateChecker(this);
        for (Listener listener : List.of(staffTools, replays, replayViewer, updates)) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
        staffTools.start();
        replays.start();
        updates.start();
        antiXray = new AntiXray(this);
        antiXray.start();
        lag = new Lag(this);
        getServer().getPluginManager().registerEvents(lag, this);
        lag.start();
        punishments = new Punishments(this);
        flags = new Flags(this, punishments);
        MovementChecks movement = new MovementChecks(this, flags);
        getServer().getPluginManager().registerEvents(new Checks(this, flags), this);
        getServer().getPluginManager().registerEvents(movement, this);
        getServer().getPluginManager().registerEvents(new CombatChecks(this, flags), this);
        getServer().getPluginManager().registerEvents(new CriticalsCheck(this, flags), this);
        ExtraMovementChecks extra = new ExtraMovementChecks(this, flags);
        getServer().getPluginManager().registerEvents(extra, this);
        getServer().getPluginManager().registerEvents(new ActionChecks(this, flags), this);
        getServer().getPluginManager().registerEvents(new AdvancedMovement(this, flags), this);
        getServer().getPluginManager().registerEvents(new ItemChecks(this, flags), this);
        getServer().getPluginManager().registerEvents(new WorldChecks(this, flags), this);
        VehicleChecks vehicles = new VehicleChecks(this, flags);
        getServer().getPluginManager().registerEvents(vehicles, this);
        vehicles.start();
        DamageChecks damage = new DamageChecks(this, flags);
        getServer().getPluginManager().registerEvents(damage, this);
        damage.start();
        movement.start();
        extra.start();
        // after the checks, so a move that gets caught isn't saved as a safe spot
        getServer().getPluginManager().registerEvents(setbacks, this);
        getCommand("sentinel").setExecutor(new SentinelCommand(this));
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getLogger().info(status());
        database.connect();
    }

    Settings settings() {
        return settings;
    }

    Flags flags() {
        return flags;
    }

    Punishments punishments() {
        return punishments;
    }

    Discord discord() {
        return discord;
    }

    Database database() {
        return database;
    }

    Evidence evidence() {
        return evidence;
    }

    Lag lag() {
        return lag;
    }

    Bedrock bedrock() {
        return bedrock;
    }

    AntiXray antiXray() {
        return antiXray;
    }

    Setbacks setbacks() {
        return setbacks;
    }

    StaffTools staffTools() {
        return staffTools;
    }

    Replays replays() {
        return replays;
    }

    ReplayViewer replayViewer() {
        return replayViewer;
    }

    /** Drops a player's detection log if they stay away for 10 minutes. */
    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        java.util.UUID id = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (Bukkit.getPlayer(id) == null) evidence.forget(id);
        }, 20L * 60 * 10);
    }

    @Override
    public void onDisable() {
        if (discord != null) discord.shutdown();
        if (lag != null) lag.stop();
        if (replayViewer != null) replayViewer.stopAll();
        if (staffTools != null) staffTools.stop();
    }

    /** Changes one setting in config.yml and reloads. */
    void setOption(String path, Object value) {
        reloadConfig();
        getConfig().set(path, value);
        saveConfig();
        load();
    }

    boolean isStaff(Player player) {
        return player.hasPermission("sentinel.staff") || player.getScoreboardTags().contains(settings.staffTag());
    }

    boolean canBypass(Player player) {
        return player.hasPermission("sentinel.bypass") || player.getScoreboardTags().contains(settings.bypassTag());
    }

    void tell(CommandSender to, Component message) {
        to.sendMessage(Component.textOfChildren(settings.tag(), Component.space(), message).colorIfAbsent(NamedTextColor.WHITE));
    }

    void load() {
        reloadConfig();
        // adds settings from newer versions to an older config.yml
        getConfig().options().copyDefaults(true);
        updateOldMessages();
        saveConfig();
        settings = Settings.from(getConfig());
        if (database != null) database.connect();
    }

    /** Saved to config.yml, so it stays that way after a restart. */
    void switchCheck(Check check, boolean on) {
        reloadConfig();
        getConfig().set(check.path + ".enabled", on);
        saveConfig();
        load();
    }

    String status() {
        List<String> running = settings.running();
        return "Sentinel-Anticheat is running. Checks on: " + (running.isEmpty() ? "none" : String.join(", ", running));
    }

    /** Checks the player on Sentinel-Database, and tells staff it's working the first time they join. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        database.checkJoin(player);
        NamespacedKey seen = new NamespacedKey(this, "seen_status");
        if (player.getPersistentDataContainer().has(seen)) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline() || !isStaff(player)) return;
            tell(player, Component.text(status()));
            player.getPersistentDataContainer().set(seen, PersistentDataType.BYTE, (byte) 1);
        }, JOIN_MESSAGE_DELAY);
    }

    /** Paper kicks clients that send impossible movement, which hack clients often do. Count it as a flag. */
    @EventHandler
    public void onServerKick(PlayerKickEvent event) {
        if (event.getCause() != PlayerKickEvent.Cause.INVALID_PLAYER_MOVEMENT) return;
        Player player = event.getPlayer();
        if (!settings.on(Check.INVALID_MOVEMENT) || canBypass(player)) return;
        flags.strike(player, Check.INVALID_MOVEMENT, "kicked by the server for impossible movement, likely a hack client");
    }

    // the old plain messages had the reason in them, the new screen shows it on its own line
    private void updateOldMessages() {
        if ("<white>[<#577BFF>Sentinel-<#CECACA>AC<white>]".equals(getConfig().getString("tag"))) {
            getConfig().set("tag", getConfig().getDefaults().getString("tag"));
        }
        if ("Kicked for suspicious activity ({check}). Keep it fair.".equals(getConfig().getString("punishments.kick-message"))) {
            getConfig().set("punishments.kick-message", getConfig().getDefaults().getString("punishments.kick-message"));
        }
        if ("Banned for suspicious activity ({check}). If this is wrong, contact the staff team.".equals(getConfig().getString("punishments.ban-message"))) {
            getConfig().set("punishments.ban-message", getConfig().getDefaults().getString("punishments.ban-message"));
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGH)
    public void onKnownCheater(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        net.kyori.adventure.text.Component screen = database.checkLogin(event.getName(), event.getUniqueId());
        if (screen != null) event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, screen);
    }

    @EventHandler
    public void onJoinAttempt(AsyncPlayerPreLoginEvent event) {
        ProfileBanList bans = Bukkit.getBanList(BanListType.PROFILE);
        BanEntry<?> entry = bans.getBanEntry(event.getPlayerProfile());
        if (entry == null || !Punishments.SOURCE.equals(entry.getSource())) return;
        if (entry.getExpiration() != null && entry.getExpiration().before(new java.util.Date())) return;
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, punishments.joinScreen(entry));
    }
}
