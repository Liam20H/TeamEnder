package de.liam.teamender.command;

import de.liam.teamender.TeamEnderPlugin;
import de.liam.teamender.listener.AdminGuiHolder;
import de.liam.teamender.manager.TeamManager;
import de.liam.teamender.model.Team;
import de.liam.teamender.model.TeamRole;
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
import java.util.UUID;

public class TeamChestCommand implements TabExecutor {
    private final TeamEnderPlugin plugin;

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

        if (args.length == 0) {
            if (!player.hasPermission("teamender.use")) {
                player.sendMessage(plugin.getMessageManager().message("no_permission", null));
                return true;
            }
            Team team = plugin.getTeamManager().getTeam(player);
            if (team == null) {
                player.sendMessage(plugin.getMessageManager().message("not_in_team", null));
            } else {
                plugin.getTeamManager().ensureLiveInventory(team);
                player.openInventory(team.getLiveInventory());
            }
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> create(player, args);
            case "invite" -> invite(player, args);
            case "accept" -> accept(player);
            case "deny" -> deny(player);
            case "leave" -> leave(player);
            case "kick" -> kick(player, args);
            case "list" -> list(player);
            case "disband" -> disband(player, args);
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
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc invite <Spieler>").color(NamedTextColor.RED));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            player.sendMessage(plugin.getMessageManager().message("player_not_found", null));
            return;
        }
        if (plugin.getTeamManager().getTeam(target) != null) {
            player.sendMessage(Component.text("Dieser Spieler ist bereits in einem Team.")
                    .color(NamedTextColor.RED));
            return;
        }
        plugin.getTeamManager().invite(player, target);
        player.sendMessage(plugin.getMessageManager().message("invite_sent",
                Map.of("player", target.getName())));
        target.sendMessage(plugin.getMessageManager().message("invite_received",
                Map.of("player", player.getName(), "team", team.getName())));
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
        plugin.getTeamManager().addMember(team, player.getUniqueId(), TeamRole.MEMBER);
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
        if (!team.getOwner().equals(player.getUniqueId())) {
            player.sendMessage(plugin.getMessageManager().message("not_owner", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc kick <Spieler>").color(NamedTextColor.RED));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            player.sendMessage(plugin.getMessageManager().message("player_not_found", null));
            return;
        }
        if (!team.getMembers().containsKey(target.getUniqueId()) || target.getUniqueId().equals(team.getOwner())) {
            player.sendMessage(Component.text("Dieser Spieler kann nicht gekickt werden.")
                    .color(NamedTextColor.RED));
            return;
        }
        plugin.getTeamManager().removeMember(team, target.getUniqueId());
        target.sendMessage(plugin.getMessageManager().message("member_removed",
                Map.of("player", target.getName())));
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
        boolean hasItems = plugin.getTeamManager().inventoryHasItems(team);
        boolean confirm = args.length >= 2 && args[1].equalsIgnoreCase("confirm");
        if (hasItems && !confirm) {
            player.sendMessage(plugin.getMessageManager().message("disband_has_items", null));
            return;
        }
        plugin.getTeamManager().disband(team, confirm && hasItems);
        player.sendMessage(plugin.getMessageManager().message("team_deleted", Map.of("team", team.getName())));
        if (confirm && hasItems) {
            player.sendMessage(plugin.getMessageManager().message("item_dropped", null));
        }
    }

    private void admin(Player player, String[] args) {
        if (!player.hasPermission("teamender.admin")) {
            player.sendMessage(plugin.getMessageManager().message("no_permission", null));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Verwendung: /tc admin <gui|list|view|forceadd|forcekick|setowner|rename|setcolor|setsize|delete|reload>")
                    .color(NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "gui" -> openAdminGui(player);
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
                plugin.getTeamManager().ensureLiveInventory(team);
                player.openInventory(team.getLiveInventory());
            }
            case "forceadd" -> forceAdd(player, args);
            case "forcekick" -> forceKick(player, args);
            case "setowner" -> setOwner(player, args);
            case "rename" -> rename(player, args);
            case "setcolor" -> setColor(player, args);
            case "setsize" -> setSize(player, args);
            case "delete" -> delete(player, args);
            default -> player.sendMessage(Component.text("Unbekannter Admin-Befehl.")
                    .color(NamedTextColor.RED));
        }
    }

    private void openAdminGui(Player player) {
        AdminGuiHolder holder = new AdminGuiHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54,
                plugin.getMessageManager().raw("<dark_gray>TeamEnder Administration"));
        holder.setInventory(inventory);
        int slot = 0;
        for (Team team : plugin.getTeamManager().getTeams()) {
            if (slot >= 54) {
                break;
            }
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
        player.openInventory(inventory);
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
        plugin.getTeamManager().addMember(team, target.getUniqueId(), TeamRole.MEMBER);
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
        UUID previousOwner = team.getOwner();
        team.getMembers().put(previousOwner, TeamRole.MEMBER);
        team.getMembers().put(target.getUniqueId(), TeamRole.OWNER);
        team.setOwner(target.getUniqueId());
        plugin.getTeamManager().saveMemberAsync(team.getId(), previousOwner, TeamRole.MEMBER);
        plugin.getTeamManager().saveMemberAsync(team.getId(), target.getUniqueId(), TeamRole.OWNER);
        plugin.getTeamManager().saveTeamAsync(team);
        plugin.getNametagManager().updateAll();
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
        plugin.getTeamManager().disband(team, false);
        player.sendMessage(plugin.getMessageManager().message("team_deleted",
                Map.of("team", team.getName())));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("create", "invite", "accept", "deny", "leave", "kick", "list", "disband", "admin");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("admin")) {
            return Arrays.asList("gui", "list", "view", "forceadd", "forcekick", "setowner",
                    "rename", "setcolor", "setsize", "delete", "reload");
        }
        return new ArrayList<>();
    }
}
