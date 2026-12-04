package dev.infernalwastes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.infernalwastes.Consts.*;

public final class InfernalCommand implements CommandExecutor, TabCompleter {
    private final InfernalWastesPlugin plugin;

    public InfernalCommand(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
    }

    private void msg(CommandSender s, String text, NamedTextColor c) {
        s.sendMessage(Component.text(text, c));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            msg(sender, "/infernal give <player> <item> [amount] | tp | rebuild | crown restore | embrace <seconds>", NamedTextColor.GRAY);
            return true;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                if (a.length < 3) { msg(sender, "Usage: /infernal give <player> <item> [amount]", NamedTextColor.RED); return true; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { msg(sender, "Player not found.", NamedTextColor.RED); return true; }
                Items.Id id;
                try {
                    id = Items.Id.valueOf(a[2].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    msg(sender, "Unknown item. Options: " + String.join(", ", ids()), NamedTextColor.RED);
                    return true;
                }
                int amount = 1;
                if (a.length > 3) {
                    try { amount = Math.max(1, Math.min(64, Integer.parseInt(a[3]))); } catch (NumberFormatException ignored) { }
                }
                ItemStack stack = id == Items.Id.HELLBOUND_LANTERN ? plugin.items().createLantern(0) : plugin.items().create(id, amount);
                t.getInventory().addItem(stack).values().forEach(l -> t.getWorld().dropItemNaturally(t.getLocation(), l));
                msg(sender, "Gave " + amount + "x " + id.plainName() + " to " + t.getName(), NamedTextColor.GREEN);
            }
            case "tp" -> {
                if (!(sender instanceof Player p)) { msg(sender, "Players only.", NamedTextColor.RED); return true; }
                p.teleportAsync(new Location(plugin.world(), ARRIVAL_X + 0.5, ARRIVAL_Y + 1, ARRIVAL_Z + 0.5));
                plugin.embrace().begin(p);
            }
            case "rebuild" -> {
                msg(sender, "Rebuilding arrival platform and throne room (resets the altar puzzle and places a fresh Crown)...", NamedTextColor.YELLOW);
                plugin.data().resetPuzzle();
                plugin.builder().buildAll();
                msg(sender, "Done.", NamedTextColor.GREEN);
            }
            case "crown" -> {
                if (a.length > 1 && a[1].equalsIgnoreCase("restore")) {
                    boolean ok = plugin.builder().restoreCrown();
                    msg(sender, ok ? "A fresh Crown was placed in the sealed chamber chest. Make sure the old one is really gone!"
                            : "Could not restore the crown (is the chamber built?).", ok ? NamedTextColor.GREEN : NamedTextColor.RED);
                } else {
                    msg(sender, "Usage: /infernal crown restore", NamedTextColor.RED);
                }
            }
            case "embrace" -> {
                if (!(sender instanceof Player p) || a.length < 2) { msg(sender, "Usage (player): /infernal embrace <seconds>", NamedTextColor.RED); return true; }
                try {
                    plugin.embrace().setSeconds(p, Integer.parseInt(a[1]));
                    msg(sender, "Hell's Embrace timer set.", NamedTextColor.GREEN);
                } catch (NumberFormatException ex) {
                    msg(sender, "Not a number.", NamedTextColor.RED);
                }
            }
            default -> msg(sender, "Unknown subcommand.", NamedTextColor.RED);
        }
        return true;
    }

    private List<String> ids() {
        List<String> l = new ArrayList<>();
        for (Items.Id id : Items.Id.values()) l.add(id.plainName());
        return l;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            for (String s : List.of("give", "tp", "rebuild", "crown", "embrace")) if (s.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give")) {
            for (String s : ids()) if (s.startsWith(a[2].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("crown")) {
            out.add("restore");
        }
        return out;
    }
}
