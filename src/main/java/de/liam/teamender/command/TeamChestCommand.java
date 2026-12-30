package de.liam.teamender.command;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.listener.AdminGuiHolder;
import de.liam.teamender.manager.TeamManager;
import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;
import de.liam.teamender.storage.StorageProvider;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public class TeamChestCommand implements TabExecutor {
    private final TeamEnderPlugin plugin;
    private final AtomicBoolean migrationRunning = new AtomicBoolean();

    public TeamChestCommand(TeamEnderPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("admin") && args.length >= 2
                    && args[1].equalsIgnoreCase("reload")) {
                plugin.reloadPlugin();
                sender.sendMessage(plugin.getMessageManager().message("reload_done", null));
                return true;
            }
            sender.sendMessage("Dieser Befehl ist nur für Spieler.");
            return true;
        }

        if (plugin.getTeamManager().isStorageMigrationActive()) {
            player.sendMessage(plugin.getMessageManager().message("migration_in_progress", null));
            return true;
        }

        if (args.length == 0) {
            if (!player.hasPermission("teamender.use")) {
                player.sendMessage(plugin.getMessageManager().message("no_permission", null));
                return true;
            }
            Team team = plugin.getTeamManager().getTeam(player);
            if (team == null) {
                player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            } else {
                plugin.getTeamManager().openTeamInventory(player, team);
            }
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> create(player, args);
            case "invite" -> invite(player, args);
            case "accept" -> accept(player);
            case "deny" -> deny(player);
            case "promote" -> changeMemberRole(player, args, TeamRole.MODERATOR);
            case "demote" -> changeMemberRole(player, args, TeamRole.MEMBER);
            case "leave" -> leave(player);
            case "kick" -> kick(player, args);
            case "list" -> list(player);
            case "disband" -> disband(player, args);
            case "setowner" -> transferOwner(player, args);
            case "chat" -> teamChat(player, args);
            case "admin" -> admin(player, args);
            default -> player.sendMessage(Component.text("Unbekannter Befehl. Nutze /tc.").color(NamedTextColor.RED));
        }
        return true;
    }

    private void create(Player player, String[] args) {
        if (!player.hasPermission("teamender.create")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        if (plugin.getTeamManager().getTeam(player) != null) {
            player.sendMessage(plugin.getMessageManager().message("already_in_team", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc create <Name>").color(NamedTextColor.RED));
            return;
        }
        String name = args[1];
        if (name.length() > plugin.getConfigManager().maxNameLength()
                || !name.matches("[A-Za-z0-9_-]+")) {
            player.sendMessage(Component.text("Ungültiger Teamname.")
                    .color(NamedTextColor.RED));
            return;
        }
        if (!plugin.getTeamManager().nameAvailable(name)) {
            player.sendMessage(Component.text("Dieser Teamname ist bereits vergeben.")
                    .color(NamedTextColor.RED));
            return;
        }
        Team team = plugin.getTeamManager().createTeam(player, name);
        player.sendMessage(plugin.getMessageManager().message("team_created",
                Map.of("team", team.getName())));
        if (plugin.getConfigManager().get().getBoolean("admin.audit-log-console", true)) {
            plugin.getLogger().info(player.getName() + " created team " + team.getName());
        }
    }

    private void invite(Player player, String[] args) {
        if (!player.hasPermission("teamender.invite")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (!plugin.getTeamManager().canManageTeam(team, player.getUniqueId())) {
            player.sendMessage(plugin.getMessageManager().message("not_owner", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc invite <Spieler>").color(NamedTextColor.RED));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        org.bukkit.OfflinePlayer offlineTarget = target == null
                ? Bukkit.getOfflinePlayerIfCached(args[1]) : target;
        if (offlineTarget == null || offlineTarget.getName() == null) {
            player.sendMessage(plugin.getMessageManager().message("player_not_found", null));
            return;
        }
        if (plugin.getTeamManager().getPlayerTeam(offlineTarget.getUniqueId()) != null) {
            player.sendMessage(Component.text("Dieser Spieler ist bereits in einem Team.")
                    .color(NamedTextColor.RED));
            return;
        }
        if (team.getMembers().size() >= plugin.getConfigManager().maxMembers()) {
            player.sendMessage(plugin.getMessageManager().message("team_full", null));
            return;
        }
        plugin.getTeamManager().invite(player.getUniqueId(), offlineTarget.getUniqueId(), team.getId());
        player.sendMessage(plugin.getMessageManager().message("invite_sent",
                Map.of("player", offlineTarget.getName())));
        if (target != null) {
            target.sendMessage(plugin.getMessageManager().message("invite_received",
                    Map.of("player", player.getName(), "team", team.getName())));
        }
    }

    private void accept(Player player) {
        TeamManager.Invite invite = plugin.getTeamManager().getInvite(player);
        if (invite == null) {
            player.sendMessage(plugin.getMessageManager().message("no_invite", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(invite.teamId());
        if (team == null) {
            plugin.getTeamManager().removeInvite(player.getUniqueId());
            player.sendMessage(plugin.getMessageManager().message("no_invite", null));
            return;
        }
        if (plugin.getTeamManager().getTeam(player) != null) {
            player.sendMessage(plugin.getMessageManager().message("already_in_team", null));
            return;
        }
        if (!plugin.getTeamManager().addMember(team, player.getUniqueId(), TeamRole.MEMBER)) {
            player.sendMessage(plugin.getMessageManager().message("team_full", null));
            return;
        }
        plugin.getTeamManager().removeInvite(player.getUniqueId());
        player.sendMessage(plugin.getMessageManager().message("member_added",
                Map.of("player", player.getName())));
    }

    private void deny(Player player) {
        if (plugin.getTeamManager().getInvite(player) == null) {
            player.sendMessage(plugin.getMessageManager().message("no_invite", null));
            return;
        }
        plugin.getTeamManager().removeInvite(player.getUniqueId());
        player.sendMessage(Component.text("Einladung abgelehnt."));
    }

    private void changeMemberRole(Player player, String[] args, TeamRole role) {
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (!team.getOwner().equals(player.getUniqueId())) {
            player.sendMessage(plugin.getMessageManager().message("not_owner", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc " + args[0] + " <Mitglied>"));
            return;
        }
        org.bukkit.OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null || !plugin.getTeamManager().changeRole(team, target.getUniqueId(), role)) {
            player.sendMessage(Component.text("Mitglied nicht gefunden oder Rolle nicht änderbar.")
                    .color(NamedTextColor.RED));
            return;
        }
        Component message = Component.text("Rolle von "
                + (target.getName() == null ? args[1] : target.getName()) + " geändert zu " + role + ".");
        player.sendMessage(message);
        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null) {
            onlineTarget.sendMessage(message);
        }
    }

    private void leave(Player player) {
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (team.getOwner().equals(player.getUniqueId())) {
            player.sendMessage(Component.text("Als Owner musst du das Team übertragen oder auflösen.")
                    .color(NamedTextColor.RED));
            return;
        }
        plugin.getTeamManager().removeMember(team, player.getUniqueId());
        player.sendMessage(plugin.getMessageManager().message("team_left", null));
    }

    private void kick(Player player, String[] args) {
        if (!player.hasPermission("teamender.kick")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (!plugin.getTeamManager().canManageTeam(team, player.getUniqueId())) {
            player.sendMessage(plugin.getMessageManager().message("not_owner", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc kick <Spieler>").color(NamedTextColor.RED));
            return;
        }
        org.bukkit.OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null || target.getName() == null) {
            player.sendMessage(plugin.getMessageManager().message("player_not_found", null));
            return;
        }
        TeamRole targetRole = team.getMembers().get(target.getUniqueId());
        if (targetRole == null || target.getUniqueId().equals(team.getOwner())
                || (team.getMembers().get(player.getUniqueId()) == TeamRole.MODERATOR
                && targetRole != TeamRole.MEMBER)) {
            player.sendMessage(Component.text("Dieser Spieler kann nicht gekickt werden.")
                    .color(NamedTextColor.RED));
            return;
        }
        plugin.getTeamManager().removeMember(team, target.getUniqueId());
        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null) {
            onlineTarget.sendMessage(plugin.getMessageManager().message("member_removed",
                    Map.of("player", target.getName())));
        }
    }

    private void list(Player player) {
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        player.sendMessage(Component.text("Team: " + team.getName()).color(NamedTextColor.AQUA));
        for (Map.Entry<UUID, TeamRole> entry : team.getMembers().entrySet()) {
            org.bukkit.OfflinePlayer member = plugin.getServer().getOfflinePlayer(entry.getKey());
            boolean online = member.isOnline();
            player.sendMessage(Component.text("- " + (member.getName() == null ? entry.getKey() : member.getName())
                    + " [" + entry.getValue() + "] " + (online ? "Online" : "Offline"))
                    .color(online ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        }
    }

    private void transferOwner(Player player, String[] args) {
        if (!player.hasPermission("teamender.owner")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (!team.getOwner().equals(player.getUniqueId())) {
            player.sendMessage(plugin.getMessageManager().message("not_owner", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc setowner <Mitglied>").color(NamedTextColor.RED));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            player.sendMessage(plugin.getMessageManager().message("player_not_found", null));
            return;
        }
        if (!plugin.getTeamManager().transferOwnership(team, target.getUniqueId())) {
            player.sendMessage(Component.text("Der Spieler muss Mitglied deines Teams sein.")
                    .color(NamedTextColor.RED));
            return;
        }
        target.sendMessage(plugin.getMessageManager().message("owner_changed",
                Map.of("player", target.getName())));
        player.sendMessage(plugin.getMessageManager().message("owner_changed",
                Map.of("player", target.getName())));
    }

    private void teamChat(Player player, String[] args) {
        if (!player.hasPermission("teamender.chat")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(plugin.getMessageManager().message("chat_usage", null));
            return;
        }
        plugin.getTeamManager().broadcastTeamChat(team, player,
                String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
    }

    private void disband(Player player, String[] args) {
        if (!player.hasPermission("teamender.disband")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(player);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        if (!team.getOwner().equals(player.getUniqueId())) {
            player.sendMessage(plugin.getMessageManager().message("not_owner", null));
            return;
        }
        if (!plugin.getTeamManager().hasInventoryLease(team.getId())) {
            player.sendMessage(Component.text("Öffne zuerst die Team-Kiste mit /tc."));
            return;
        }
        boolean hasItems = plugin.getTeamManager().inventoryHasItems(team);
        boolean confirm = args.length >= 2 && args[1].equalsIgnoreCase("confirm");
        if (hasItems && !confirm) {
            player.sendMessage(plugin.getMessageManager().message("disband_has_items", null));
            return;
        }
        if (!plugin.getTeamManager().disband(team, confirm && hasItems, deleted -> {
            if (!player.isOnline()) {
                return;
            }
            if (!deleted) {
                player.sendMessage(Component.text("Team konnte nicht gelöscht werden; Datenbankfehler wurden protokolliert.")
                        .color(NamedTextColor.RED));
                return;
            }
            player.sendMessage(plugin.getMessageManager().message("team_deleted", Map.of("team", team.getName())));
            if (confirm && hasItems) {
                player.sendMessage(plugin.getMessageManager().message("item_dropped", null));
            }
        })) {
            player.sendMessage(Component.text("Team konnte nicht sicher aufgelöst werden.")
                    .color(NamedTextColor.RED));
        }
    }

    private void admin(Player player, String[] args) {
        if (!player.hasPermission("teamender.admin")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc admin <gui|list|view|forceadd|forcekick|setowner|rename|setcolor|setsize|delete|backup|backups|restore|migrate-mysql|reload>")
                    .color(NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "gui" -> openAdminGui(player, 0, args.length >= 3 ? args[2] : "");
            case "list" -> {
                for (Team team : plugin.getTeamManager().getTeams()) {
                    player.sendMessage(Component.text("- " + team.getName() + " (" + team.getMembers().size() + " Mitglieder)")
                            .color(NamedTextColor.AQUA));
                }
            }
            case "reload" -> {
                plugin.reloadPlugin();
                player.sendMessage(plugin.getMessageManager().message("reload_done", null));
            }
            case "view" -> {
                Team team = args.length >= 3 ? plugin.getTeamManager().getTeamByName(args[2]) : null;
                if (team == null) {
                    player.sendMessage(Component.text("Team nicht gefunden."));
                    return;
                }
                plugin.getTeamManager().openTeamInventory(player, team);
            }
            case "forceadd" -> forceAdd(player, args);
            case "forcekick" -> forceKick(player, args);
            case "setowner" -> setOwner(player, args);
            case "rename" -> rename(player, args);
            case "setcolor" -> setColor(player, args);
            case "setsize" -> setSize(player, args);
            case "delete" -> delete(player, args);
            case "backup" -> backup(player, args);
            case "backups" -> listBackups(player, args);
            case "restore" -> restoreBackup(player, args);
            case "migrate-mysql" -> migrateToMariaDb(player, args);
            default -> player.sendMessage(Component.text("Unbekannter Admin-Befehl.")
                    .color(NamedTextColor.RED));
        }
    }

    public void openAdminGui(Player player, int page, String filter) {
        String normalizedFilter = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        List<Team> filteredTeams = plugin.getTeamManager().getTeams().stream()
                .filter(team -> normalizedFilter.isBlank()
                        || team.getName().toLowerCase(Locale.ROOT).contains(normalizedFilter))
                .sorted(java.util.Comparator.comparing(Team::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        int maxPage = Math.max(0, (filteredTeams.size() - 1) / 45);
        int selectedPage = Math.max(0, Math.min(page, maxPage));
        AdminGuiHolder holder = new AdminGuiHolder(selectedPage, normalizedFilter);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                plugin.getMessageManager().raw("<dark_gray>Teams (" + (selectedPage + 1)
                        + "/" + (maxPage + 1) + ")"));
        holder.setInventory(inventory);
        int slot = 0;
        int start = selectedPage * 45;
        for (Team team : filteredTeams.subList(start, Math.min(start + 45, filteredTeams.size()))) {
            ItemStack item = new ItemStack(Material.ENDER_CHEST);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(plugin.getMessageManager().raw("<" + team.getColor() + ">" + team.getName()));
                meta.lore(List.of(
                        plugin.getMessageManager().raw("<gray>Members: " + team.getMembers().size()),
                        plugin.getMessageManager().raw("<gray>Left click: open"),
                        plugin.getMessageManager().raw("<gray>Right click: info")));
                meta.getPersistentDataContainer().set(
                        NamespacedKey.fromString("teamender:admin_team"),
                        PersistentDataType.STRING, team.getId().toString());
                item.setItemMeta(meta);
            }
            inventory.setItem(slot++, item);
        }
        if (selectedPage > 0) {
            inventory.setItem(45, navigationItem(Material.ARROW, "<yellow>Vorherige Seite</yellow>", "previous"));
        }
        inventory.setItem(49, navigationItem(Material.PAPER,
                "<gray>Filter: " + (normalizedFilter.isBlank() ? "keiner" : normalizedFilter) + "</gray>", "filter"));
        if (selectedPage < maxPage) {
            inventory.setItem(53, navigationItem(Material.ARROW, "<yellow>Nächste Seite</yellow>", "next"));
        }
        player.openInventory(inventory);
    }

    private ItemStack navigationItem(Material material, String displayName, String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(plugin.getMessageManager().raw(displayName));
            meta.getPersistentDataContainer().set(NamespacedKey.fromString("teamender:admin_action"),
                    PersistentDataType.STRING, action);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void backup(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(Component.text("Verwendung: /tc admin backup <Team>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        if (!plugin.getTeamManager().hasInventoryLease(team.getId())) {
            player.sendMessage(Component.text("Öffne zuerst die Team-Kiste mit /tc admin view " + team.getName() + "."));
            return;
        }
        try {
            String filename = plugin.getTeamBackupManager().createBackup(team);
            player.sendMessage(plugin.getMessageManager().message("backup_created",
                    Map.of("file", filename)));
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("Team-Backup fehlgeschlagen: " + exception.getMessage());
            player.sendMessage(Component.text("Backup konnte nicht erstellt werden.")
                    .color(NamedTextColor.RED));
        }
    }

    private void listBackups(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(Component.text("Verwendung: /tc admin backups <Team>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        try {
            List<String> backups = plugin.getTeamBackupManager().listBackups(team);
            if (backups.isEmpty()) {
                player.sendMessage(Component.text("Für dieses Team gibt es noch keine Backups."));
                return;
            }
            player.sendMessage(Component.text("Backups für " + team.getName() + ":"));
            backups.forEach(name -> player.sendMessage(Component.text("- " + name)));
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("Team-Backups konnten nicht aufgelistet werden: " + exception.getMessage());
            player.sendMessage(Component.text("Backups konnten nicht gelesen werden.")
                    .color(NamedTextColor.RED));
        }
    }

    private void restoreBackup(Player player, String[] args) {
        if (args.length < 5 || !args[4].equalsIgnoreCase("confirm")) {
            player.sendMessage(Component.text("Verwendung: /tc admin restore <Team> <Datei.yml> confirm"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        if (!plugin.getTeamManager().hasInventoryLease(team.getId())) {
            player.sendMessage(Component.text("Öffne zuerst die Team-Kiste mit /tc admin view " + team.getName() + "."));
            return;
        }
        plugin.getTeamManager().ensureLiveInventory(team);
        try {
            if (!plugin.getTeamBackupManager().restoreInventory(team, args[3])) {
                player.sendMessage(plugin.getMessageManager().message("backup_not_found", null));
                return;
            }
            player.sendMessage(plugin.getMessageManager().message("backup_restored", null));
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("Team-Backup konnte nicht wiederhergestellt werden: " + exception.getMessage());
            player.sendMessage(Component.text("Backup konnte nicht wiederhergestellt werden.")
                    .color(NamedTextColor.RED));
        }
    }

    private void migrateToMariaDb(Player player, String[] args) {
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            player.sendMessage(Component.text(
                    "Migration kopiert SQLite nach MariaDB. Vorher Datenbank sichern: /tc admin migrate-mysql confirm")
                    .color(NamedTextColor.YELLOW));
            return;
        }
        if (!plugin.getDatabaseConfig().isSqliteStorage()) {
            player.sendMessage(Component.text("Die aktive Datenbank muss in database.yml auf SQLite stehen.")
                    .color(NamedTextColor.RED));
            return;
        }
        if (!plugin.getTeamManager().getLeasedTeams().isEmpty()) {
            player.sendMessage(Component.text("Schließe alle Team-Kisten, bevor du die Datenbank migrierst.")
                    .color(NamedTextColor.RED));
            return;
        }
        plugin.getTeamManager().saveAllDirtySync();
        if (plugin.getTeamManager().getTeams().stream().anyMatch(Team::isDirty)) {
            player.sendMessage(Component.text("Lokale Änderungen konnten nicht gespeichert werden; Migration abgebrochen.")
                    .color(NamedTextColor.RED));
            return;
        }
        if (!migrationRunning.compareAndSet(false, true)) {
            player.sendMessage(Component.text("Eine Datenbankmigration läuft bereits.")
                    .color(NamedTextColor.RED));
            return;
        }
        if (!plugin.getTeamManager().beginStorageMigration()) {
            migrationRunning.set(false);
            player.sendMessage(Component.text("Eine Datenbankmigration läuft bereits.")
                    .color(NamedTextColor.RED));
            return;
        }
        player.sendMessage(Component.text("SQLite-Migration nach MariaDB gestartet.")
                .color(NamedTextColor.YELLOW));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String result;
            try (StorageProvider target = plugin.getDatabaseConfig().createMariaDbProvider()) {
                target.initialize();
                List<Team> sourceTeams = plugin.getStorage().loadAll();
                List<Team> targetTeams = target.loadAll();
                Set<UUID> sourceIds = sourceTeams.stream().map(Team::getId)
                        .collect(java.util.stream.Collectors.toSet());
                Set<String> sourceNames = new java.util.HashSet<>();
                for (Team sourceTeam : sourceTeams) {
                    if (!sourceNames.add(sourceTeam.getName().toLowerCase(Locale.ROOT))) {
                        throw new IllegalStateException("Teamnamen unterscheiden sich nur in Groß-/Kleinschreibung.");
                    }
                }
                Map<UUID, Team> targetById = new HashMap<>();
                for (Team targetTeam : targetTeams) {
                    if (!sourceIds.contains(targetTeam.getId())) {
                        throw new IllegalStateException("Zieldatenbank enthält fremde Teams; Migration abgebrochen.");
                    }
                    targetById.put(targetTeam.getId(), targetTeam);
                }

                UUID migrationOwner = UUID.randomUUID();
                for (Team sourceTeam : sourceTeams) {
                    Team targetTeam = targetById.get(sourceTeam.getId());
                    if (targetTeam != null && !isSafeMigrationResume(sourceTeam, targetTeam)) {
                        throw new IllegalStateException("Zieldatensatz weicht ab (Team "
                                + sourceTeam.getName() + "); es wurden keine Daten überschrieben.");
                    }
                }
                for (Team sourceTeam : sourceTeams) {
                    target.saveTeam(sourceTeam, null, migrationOwner);
                    long now = System.currentTimeMillis();
                    if (!target.acquireInventoryLease(sourceTeam.getId(), migrationOwner,
                            now, now + 30_000L)) {
                        throw new IllegalStateException("Konnte Migration-Lock für "
                                + sourceTeam.getName() + " nicht beziehen.");
                    }
                    try {
                        target.saveTeam(sourceTeam, sourceTeam.getPersistedInventory(), migrationOwner);
                    } finally {
                        target.releaseInventoryLease(sourceTeam.getId(), migrationOwner);
                    }
                    for (Map.Entry<UUID, TeamRole> member : sourceTeam.getMembers().entrySet()) {
                        target.saveMember(sourceTeam.getId(), member.getKey(), member.getValue(), now);
                    }
                }
                result = "Migration abgeschlossen: " + sourceTeams.size()
                        + " Teams übertragen. Stelle jetzt storage.type in database.yml auf mariadb und starte neu.";
            } catch (Exception exception) {
                plugin.getLogger().warning("SQLite-Migration fehlgeschlagen: " + exception.getMessage());
                result = "Migration fehlgeschlagen: " + exception.getMessage();
            }
            plugin.getTeamManager().finishStorageMigration();
            migrationRunning.set(false);
            String finalResult = result;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(Component.text(finalResult));
                }
            });
        });
    }

    private boolean isSafeMigrationResume(Team source, Team target) {
        if (!source.getName().equals(target.getName())
                || !source.getColor().equals(target.getColor())
                || !source.getOwner().equals(target.getOwner())
                || source.getSlots() != target.getSlots()) {
            return false;
        }
        byte[] sourceInventory = source.getPersistedInventory();
        byte[] targetInventory = target.getPersistedInventory();
        if (targetInventory != null && !Arrays.equals(sourceInventory, targetInventory)) {
            return false;
        }
        return target.getMembers().entrySet().stream()
                .allMatch(member -> source.getMembers().get(member.getKey()) == member.getValue());
    }

    private void forceAdd(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Component.text("Verwendung: /tc admin forceadd <Team> <Spieler>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        Player target = Bukkit.getPlayerExact(args[3]);
        if (team == null || target == null) {
            player.sendMessage(Component.text("Team oder Spieler nicht gefunden."));
            return;
        }
        if (plugin.getTeamManager().getTeam(target) != null) {
            player.sendMessage(Component.text("Der Spieler ist bereits in einem Team."));
            return;
        }
        if (!plugin.getTeamManager().addMember(team, target.getUniqueId(), TeamRole.MEMBER)) {
            player.sendMessage(plugin.getMessageManager().message("team_full", null));
            return;
        }
        player.sendMessage(plugin.getMessageManager().message("member_added",
                Map.of("player", target.getName())));
    }

    private void forceKick(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(Component.text("Verwendung: /tc admin forcekick <Spieler>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            player.sendMessage(plugin.getMessageManager().message("player_not_found", null));
            return;
        }
        Team team = plugin.getTeamManager().getTeam(target);
        if (team == null) {
            player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            return;
        }
        plugin.getTeamManager().removeMember(team, target.getUniqueId());
        player.sendMessage(plugin.getMessageManager().message("member_removed",
                Map.of("player", target.getName())));
    }

    private void setOwner(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Component.text("Verwendung: /tc admin setowner <Team> <Spieler>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        Player target = Bukkit.getPlayerExact(args[3]);
        if (team == null || target == null) {
            player.sendMessage(Component.text("Team oder Spieler nicht gefunden."));
            return;
        }
        if (!team.getMembers().containsKey(target.getUniqueId())) {
            player.sendMessage(Component.text("Der Spieler muss Mitglied des Teams sein."));
            return;
        }
        if (!plugin.getTeamManager().transferOwnership(team, target.getUniqueId())) {
            player.sendMessage(Component.text("Owner-Übertragung fehlgeschlagen."));
            return;
        }
        player.sendMessage(Component.text("Owner geändert."));
    }

    private void rename(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Component.text("Verwendung: /tc admin rename <Team> <NeuerName>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        String name = args[3];
        if (name.length() > plugin.getConfigManager().maxNameLength()
                || !name.matches("[A-Za-z0-9_-]+")
                || (!team.getName().equalsIgnoreCase(name) && !plugin.getTeamManager().nameAvailable(name))) {
            player.sendMessage(Component.text("Ungültiger oder bereits verwendeter Teamname."));
            return;
        }
        plugin.getTeamManager().renameTeam(team, name);
        player.sendMessage(Component.text("Team umbenannt."));
    }

    private void setColor(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Component.text("Verwendung: /tc admin setcolor <Team> <Farbe>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        String color = args[3].toLowerCase(Locale.ROOT);
        if (!plugin.getConfigManager().get().getStringList("team.allowed-colors").contains(color)) {
            player.sendMessage(Component.text("Diese Farbe ist nicht erlaubt."));
            return;
        }
        plugin.getTeamManager().setColor(team, color);
        player.sendMessage(Component.text("Team-Farbe geändert."));
    }

    private void setSize(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(Component.text("Verwendung: /tc admin setsize <Team> <27|54>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        if (!plugin.getTeamManager().hasInventoryLease(team.getId())) {
            player.sendMessage(Component.text("Öffne zuerst die Team-Kiste mit /tc admin view " + team.getName() + "."));
            return;
        }
        int size;
        try {
            size = Integer.parseInt(args[3]);
        } catch (NumberFormatException exception) {
            player.sendMessage(Component.text("Ungültige Größe."));
            return;
        }
        if (!plugin.getTeamManager().resizeTeam(team, size)) {
            player.sendMessage(Component.text("Verkleinerung nicht möglich: Die zu entfernenden Slots sind nicht leer."));
            return;
        }
        player.sendMessage(Component.text("Inventargröße geändert."));
    }

    private void delete(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(Component.text("Verwendung: /tc admin delete <Team>"));
            return;
        }
        Team team = plugin.getTeamManager().getTeamByName(args[2]);
        if (team == null) {
            player.sendMessage(Component.text("Team nicht gefunden."));
            return;
        }
        if (!plugin.getTeamManager().hasInventoryLease(team.getId())) {
            player.sendMessage(Component.text("Öffne zuerst die Team-Kiste mit /tc admin view " + team.getName() + "."));
            return;
        }
        if (plugin.getTeamManager().inventoryHasItems(team)) {
            player.sendMessage(Component.text("Leere zuerst die Team-Kiste, bevor du das Team löschst."));
            return;
        }
        if (!plugin.getTeamManager().disband(team, false, deleted -> {
            if (player.isOnline()) {
                player.sendMessage(deleted
                        ? plugin.getMessageManager().message("team_deleted", Map.of("team", team.getName()))
                        : Component.text("Team konnte nicht gelöscht werden; Datenbankfehler wurden protokolliert.")
                                .color(NamedTextColor.RED));
            }
        })) {
            player.sendMessage(Component.text("Team konnte nicht sicher gelöscht werden.")
                    .color(NamedTextColor.RED));
            return;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("create", "invite", "accept", "deny", "leave", "kick", "list", "disband",
                    "promote", "demote",
                    "setowner", "chat", "admin");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("admin")) {
            return Arrays.asList("gui", "list", "view", "forceadd", "forcekick", "setowner",
                    "rename", "setcolor", "setsize", "delete", "backup", "backups", "restore",
                    "migrate-mysql", "reload");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("invite")
                || args[0].equalsIgnoreCase("kick") || args[0].equalsIgnoreCase("setowner")
                || args[0].equalsIgnoreCase("promote") || args[0].equalsIgnoreCase("demote"))) {
            return Arrays.stream(Bukkit.getOfflinePlayers())
                    .map(org.bukkit.OfflinePlayer::getName)
                    .filter(java.util.Objects::nonNull)
                    .toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("admin")
                && List.of("view", "backup", "backups", "restore", "forceadd", "setowner", "rename",
                "setcolor", "setsize", "delete").contains(args[1].toLowerCase(Locale.ROOT))) {
            return plugin.getTeamManager().getTeams().stream().map(Team::getName).sorted().toList();
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("admin")
                && List.of("forceadd", "setowner").contains(args[1].toLowerCase(Locale.ROOT))) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("admin")
                && args[1].equalsIgnoreCase("restore")) {
            Team team = plugin.getTeamManager().getTeamByName(args[2]);
            if (team != null) {
                try {
                    return plugin.getTeamBackupManager().listBackups(team);
                } catch (java.io.IOException exception) {
                    plugin.getLogger().warning("Team-Backups konnten nicht aufgelistet werden: "
                            + exception.getMessage());
                }
            }
        }
        return new ArrayList<>();
    }
}
